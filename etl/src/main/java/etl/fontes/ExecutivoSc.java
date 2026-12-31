package etl.fontes;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Csv;
import etl.EnderecoQueResponde;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import etl.fontes.ExecutivoSp.Agregado;
import etl.fontes.ExecutivoSp.Ato;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/**
 * Poder Executivo do Estado de Santa Catarina (ADR-0093): decretos do Executivo no sistema de legislação da ALESC,
 * pela pesquisa por tipo e ano, 50 por página. A página traz o resultado em JSON, dentro dos dados que o site
 * entrega ao navegador. A data é a do ato.
 * Despesa (ADR-0137): o valor pago do Executivo por mês e órgão, dos arquivos mensais de despesa do Portal da
 * Transparência. Cada arquivo traz uma linha por combinação de classificações, com o credor: a coleta soma o arquivo
 * assim que baixa e guarda só a soma. O credor nunca é lido.
 */
public final class ExecutivoSc implements Fonte {

    public static final String FONTE_DECRETOS = "alesc-legislacao";
    public static final String SITE = "https://leis.alesc.sc.gov.br/";
    static final String HOST = "leis.alesc.sc.gov.br";
    public static final String UF = "SC";
    static final int ANO_INICIAL = 2022;
    static final int POR_PAGINA = 50;
    static final int MAX_PAGINAS = 100;
    static final String TIPO = "Decreto Executivo";

    public static final String FONTE_DESPESA = "sc-despesa-dados-abertos";
    public static final String ARQUIVOS = "https://arquivos.transparencia.sc.gov.br/transparenciasc/dados-abertos/despesa/";
    /**
     * O nome do órgão leva o histórico ("2009, 2010: Nome antigo; 2011, ...: Nome novo") numa coluna de 150 posições.
     * O que passa disso some. Sem os espaços do fim, o nome cortado tem de 140 a 150 caracteres.
     */
    static final int NOME_TALVEZ_CORTADO = 140;
    private static final Pattern ANOS = Pattern.compile("^(\\d{4}(?:, \\d{4})*): (.*)$", Pattern.DOTALL);

    private static final String PEDACO = "self.__next_f.push([1,\"";
    private static final String RESULTADO = "\"resultadoPesquisa\":";

    @Override
    public String nome() {
        return "executivosc";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        // O sistema de leis da ALESC resolve para três servidores, e um deles recusa conexão (ADR-0092).
        EnderecoQueResponde.preferir(HOST);
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            // O ano aberto renova todo dia: são menos de dez páginas, e o decreto novo entra no fim da lista.
            Politica politica = Politica.porAno(ano, ctx.hoje());
            for (int p = 1; p <= MAX_PAGINAS && !coleta.orcamentoExaurido(); p++) {
                Coleta.Arquivo arq = coleta.obterOpcional(url(ano, p), caminho(ano, p), "text/html", politica);
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                JsonNode resultado = resultado(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
                if (resultado == null || !resultado.path("pagination").path("hasMoreItems").asBoolean(false)) {
                    break;
                }
            }
        }
        despesa(coleta, YearMonth.from(ctx.hoje()));
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    /**
     * Um ZIP por mês, publicado no começo do mês seguinte (o de outubro de 2026 saiu em 2026-11-07). O mês corrente fica
     * de fora. Os três meses anteriores renovam toda semana, porque a fonte ainda pode corrigir.
     */
    private void despesa(Coleta coleta, YearMonth atual) throws IOException, InterruptedException {
        for (YearMonth mes = YearMonth.of(ANO_INICIAL, 1); mes.isBefore(atual) && !coleta.orcamentoExaurido(); mes = mes.plusMonths(1)) {
            Politica politica = mes.isBefore(atual.minusMonths(3)) ? Politica.SE_AUSENTE : Politica.SEMANAL;
            coleta.obterDerivado(urlDaDespesa(mes), caminhoDaDespesa(mes), "application/zip", politica, ExecutivoSc::somar);
        }
    }

    static String urlDaDespesa(YearMonth mes) {
        return ARQUIVOS + mes.getYear() + "/despesa_" + mes.getYear() + "_" + String.format("%02d", mes.getMonthValue()) + ".zip";
    }

    static String caminhoDaDespesa(YearMonth mes) {
        return "despesa/" + mes + ".json";
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        Map<String, Ato> porId = new LinkedHashMap<>();
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            for (int p = 1; p <= MAX_PAGINAS; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, p));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                for (Ato a : decretos(Texto.lerArquivo(Coleta.caminho(ctx, arq)), arq)) {
                    porId.putIfAbsent(a.idFonte(), a);
                }
            }
        }
        List<Ato> atos = new ArrayList<>(porId.values());
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        List<Agregado> despesas = despesas(ctx);
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.valueToTree(despesas));
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivosc: " + atos.size() + " decretos e " + despesas.size() + " agregados de despesa normalizados");
    }

    /** Nome do órgão como um mês o escreveu. */
    record NomeNoMes(YearMonth mes, String nome) {
    }

    /** Somas de cada mês coletado, com o nome do órgão resolvido pelos nomes de todos os meses. */
    private List<Agregado> despesas(Contexto ctx) {
        List<JsonNode> somas = new ArrayList<>();
        List<Prov> provs = new ArrayList<>();
        Map<String, List<NomeNoMes>> nomesPorCodigo = new TreeMap<>();
        for (YearMonth mes = YearMonth.of(ANO_INICIAL, 1); !mes.isAfter(YearMonth.from(ctx.hoje())); mes = mes.plusMonths(1)) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminhoDaDespesa(mes));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            Prov prov = Prov.de(FONTE_DESPESA, arq.url(), arq);
            for (JsonNode s : Json.ler(Coleta.caminho(ctx, arq))) {
                somas.add(s);
                provs.add(prov);
                nomesPorCodigo.computeIfAbsent(Json.texto(s, "codigo"), k -> new ArrayList<>()).add(new NomeNoMes(mes, Json.texto(s, "orgao")));
            }
        }
        List<Agregado> despesas = new ArrayList<>();
        for (int i = 0; i < somas.size(); i++) {
            JsonNode s = somas.get(i);
            YearMonth mes = YearMonth.of(s.get("ano").asInt(), s.get("mes").asInt());
            String codigo = Json.texto(s, "codigo");
            String orgao = nomeDoOrgao(codigo, mes, nomesPorCodigo.getOrDefault(codigo, List.of()));
            despesas.add(new Agregado(UF, mes.getYear(), mes.getMonthValue(), orgao, orgao, s.get("valor").decimalValue(),
                    s.get("quantidade").asInt(), provs.get(i)));
        }
        despesas.sort(Comparator.comparing(Agregado::ano).thenComparing(Agregado::mes).thenComparing(Agregado::orgao));
        return despesas;
    }

    /**
     * Nome do órgão no mês. Os arquivos de 2022 trazem o nome do momento. Os mais novos escrevem o histórico ("2009,
     * 2010: Nome antigo; 2011, 2012: Nome novo") e o cortam na largura da coluna: o trecho do ano pode faltar ou vir pela
     * metade. Vale o nome inteiro do próprio mês; sem ele, o do mês mais próximo que tenha nome inteiro para o ano. Sem
     * nenhum, o órgão sai pelo código, como a fonte o identifica.
     */
    static String nomeDoOrgao(String codigo, YearMonth mes, List<NomeNoMes> nomes) {
        List<NomeNoMes> porProximidade = new ArrayList<>(nomes);
        porProximidade.sort(Comparator.comparingLong(n -> Math.abs(n.mes().getYear() * 12L + n.mes().getMonthValue()
                - (mes.getYear() * 12L + mes.getMonthValue()))));
        for (NomeNoMes n : porProximidade) {
            String nome = inteiro(n.nome(), mes.getYear());
            if (nome != null) {
                return nome;
            }
        }
        return "Órgão " + codigo;
    }

    /** O nome que o texto dá ao órgão no ano, se ele veio inteiro. Nome sem histórico vale como está. */
    static String inteiro(String nome, int ano) {
        if (nome == null || nome.isBlank()) {
            return null;
        }
        if (!ANOS.matcher(nome).matches()) {
            return nome;
        }
        String[] trechos = nome.split("; (?=\\d{4}[,:])");
        boolean cortado = nome.length() >= NOME_TALVEZ_CORTADO;
        for (int t = 0; t < trechos.length; t++) {
            Matcher m = ANOS.matcher(trechos[t]);
            boolean inteiro = !(cortado && t == trechos.length - 1);
            if (m.matches() && inteiro && List.of(m.group(1).split(", ")).contains(String.valueOf(ano))) {
                return m.group(2).strip();
            }
        }
        return null;
    }

    /** Derivação: soma o valor pago do Executivo por ano, mês e código do órgão. Linha sem valor pago não conta. */
    static void somar(Path zip, Path destino) throws IOException {
        Map<String, BigDecimal> valor = new TreeMap<>();
        Map<String, Integer> linhas = new TreeMap<>();
        Map<String, String> nomes = new TreeMap<>();
        try (InputStream in = Files.newInputStream(zip); ZipInputStream z = new ZipInputStream(in, StandardCharsets.ISO_8859_1)) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                // O nome da entrada usa barra invertida ("dados-abertos\\despesa\\2026\\despesa_2026_10.csv").
                if (!e.getName().toLowerCase().endsWith(".csv")) {
                    continue;
                }
                int descartadas = somar(new NaoFecha(z), valor, linhas, nomes);
                if (descartadas > 0) {
                    System.out.println("executivosc: " + descartadas + " linha(s) com valor ilegível em " + e.getName());
                }
            }
        }
        ArrayNode lista = Json.SAIDA.createArrayNode();
        valor.forEach((chave, v) -> {
            String[] partes = chave.split("\\|", 3);
            lista.addObject().put("ano", Integer.parseInt(partes[0])).put("mes", Integer.parseInt(partes[1])).put("codigo", partes[2])
                    .put("orgao", nomes.get(chave)).put("valor", v).put("quantidade", linhas.get(chave));
        });
        Json.gravar(destino, lista);
    }

    /**
     * Lê o CSV (ISO-8859-1, ponto e vírgula). Texto com ponto e vírgula vem entre aspas, como o nome de subação com o
     * histórico: o leitor respeita as aspas. Os campos de texto vêm com espaços até a largura da coluna.
     */
    static int somar(InputStream csv, Map<String, BigDecimal> valor, Map<String, Integer> linhas, Map<String, String> nomes) {
        int[] descartadas = {0};
        Csv.paraCada(csv, StandardCharsets.ISO_8859_1, 0, c -> {
            String poder = c.get("Poder");
            if (poder == null || !"Executivo".equalsIgnoreCase(poder.strip())) {
                return;
            }
            String ano = limpo(c.get("Ano"));
            String mes = limpo(c.get("Nro Mês"));
            String codigo = limpo(c.get("Código Órgão"));
            String pago = limpo(c.get("Vl Pago Orçamentário"));
            BigDecimal v = pago.isEmpty() ? BigDecimal.ZERO : ExecutivoRs.decimal(pago);
            if (v == null || !ano.matches("\\d{4}") || !mes.matches("\\d{1,2}") || codigo.isEmpty()) {
                descartadas[0]++;
                return;
            }
            if (v.signum() == 0) {
                return;
            }
            String chave = ano + "|" + String.format("%02d", Integer.parseInt(mes)) + "|" + codigo;
            valor.merge(chave, v, BigDecimal::add);
            linhas.merge(chave, 1, Integer::sum);
            nomes.putIfAbsent(chave, limpo(c.get("Órgão")));
        });
        return descartadas[0];
    }

    private static String limpo(String texto) {
        return texto == null ? "" : texto.strip();
    }

    /** O leitor de CSV fecha o fluxo ao terminar; a entrada do ZIP não pode fechar o ZIP inteiro. */
    private static final class NaoFecha extends java.io.FilterInputStream {
        NaoFecha(InputStream in) {
            super(in);
        }

        @Override
        public void close() {
        }
    }

    /**
     * Decretos da página. O número recomeça a cada governo: o de 2022 vai até 2.400, e o de 2023 volta ao 1.
     * Por isso o identificador leva o ano. Ato de outro tipo, sem número ou sem data fica de fora.
     */
    static List<Ato> decretos(String html, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        JsonNode resultado = resultado(html);
        if (resultado == null) {
            return lista;
        }
        for (JsonNode entrada : resultado.path("entries")) {
            JsonNode p = entrada.path("entry").path("properties");
            Integer numero = Json.inteiro(p, "ato-normativo:numero");
            Integer ano = Json.inteiro(p, "ato-normativo:ano");
            String id = Json.texto(p, "ato-normativo:id");
            String data = Json.texto(p, "ato-normativo:data-ato-normativo");
            if (!TIPO.equals(Json.texto(p, "ato-normativo:tipo-ato-normativo")) || numero == null || ano == null || id == null
                    || data == null || data.length() < 10) {
                continue;
            }
            String ementa = Json.texto(p, "cm:description");
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, SITE + "ato-normativo/executivo/" + id, arq);
            lista.add(new Ato(UF, "sc-dec-" + ano + "-" + numero, "DEC", String.valueOf(numero), data.substring(0, 10),
                    "Decreto nº " + NumberFormat.getIntegerInstance(Locale.of("pt", "BR")).format(numero),
                    ementa == null ? null : Guarda.sanitizar(ementa), prov));
        }
        return lista;
    }

    /**
     * Resultado da pesquisa, em JSON. O site (Next.js) entrega os dados da página em pedaços de texto, cada um numa
     * chamada self.__next_f.push([1,"..."]). Juntos, eles trazem o objeto "resultadoPesquisa", com a paginação e os atos.
     * Devolve null quando a página não traz o resultado.
     */
    static JsonNode resultado(String html) {
        StringBuilder carga = new StringBuilder();
        int inicio = html.indexOf(PEDACO);
        while (inicio >= 0) {
            int abre = inicio + PEDACO.length() - 1;
            int fecha = fimDoTexto(html, abre);
            if (fecha < 0) {
                break;
            }
            carga.append(Json.FONTE.readValue(html.substring(abre, fecha + 1), String.class));
            inicio = html.indexOf(PEDACO, fecha);
        }
        int i = carga.indexOf(RESULTADO);
        if (i < 0) {
            return null;
        }
        // O objeto fica no meio da carga: só ele vai para o leitor de JSON.
        int abre = i + RESULTADO.length();
        int fecha = fimDoObjeto(carga, abre);
        return fecha < 0 ? null : Json.FONTE.readTree(carga.substring(abre, fecha + 1));
    }

    /** Posição da chave que fecha o objeto aberto em abre, sem contar as chaves dentro de texto. */
    private static int fimDoObjeto(CharSequence json, int abre) {
        int nivel = 0;
        boolean emTexto = false;
        for (int i = abre; i < json.length(); i++) {
            char c = json.charAt(i);
            if (emTexto) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    emTexto = false;
                }
            } else if (c == '"') {
                emTexto = true;
            } else if (c == '{') {
                nivel++;
            } else if (c == '}' && --nivel == 0) {
                return i;
            }
        }
        return -1;
    }

    /** Posição da aspa que fecha o texto aberto em abre, pulando o caractere depois de cada barra invertida. */
    private static int fimDoTexto(String html, int abre) {
        for (int i = abre + 1; i < html.length(); i++) {
            char c = html.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    static String url(int ano, int pagina) {
        return SITE + "executivo?tipo_ato_normativo=Decreto%20Executivo&ano=" + ano + "&sort=data_asc&pageSize=" + POR_PAGINA
                + "&page=" + pagina;
    }

    private static String caminho(int ano, int pagina) {
        return "decretos/" + ano + "/" + pagina + ".html";
    }
}
