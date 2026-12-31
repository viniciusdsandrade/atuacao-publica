package etl.fontes;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Http;
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;

/**
 * Poder Executivo do Estado do Piauí (ADR-0127): decretos numerados no LEGIBUS, a base de legislação da
 * Procuradoria-Geral do Estado. A pesquisa da página pública devolve a pasta dos decretos, 300 por página, e só
 * responde com o token que a página entrega a cada visita. A ementa dos decretos de pessoal traz o nome do servidor:
 * eles ficam de fora já na coleta, e o cache guarda só as linhas que entram.
 * A série começa em 2022, como nos outros estados: o site tem a sucessão de 2022 no governo do Piauí (ADR-0194).
 */
public final class ExecutivoPi implements Fonte {

    public static final String FONTE_DECRETOS = "pi-legibus";
    public static final String PAGINA = "https://www.pge.pi.gov.br/legislacao/";
    public static final String CONSULTA = "https://www.pge.pi.gov.br/wp-admin/admin-ajax.php";
    public static final String DOCUMENTO = "https://www.pge.pi.gov.br/?alfresco_view=";
    public static final String UF = "PI";
    static final int ANO_INICIAL = 2022;
    /** O maior tamanho de página que o formulário oferece. */
    static final int POR_PAGINA = 300;
    /** Decretos de número logo abaixo e logo acima que dizem a data esperada de um decreto. */
    static final int VIZINHOS = 5;
    /** Dias de diferença para a data dos vizinhos a partir dos quais o registro está errado. O mês trocado dá 28 ou mais. */
    static final int TOLERANCIA = 21;
    private static final Duration INTERVALO = Duration.ofSeconds(1);

    /** Pasta "Decretos (Diários Oficiais)" no formulário da página. */
    private static final String PASTA = "27232893-1202-421c-91df-411efeea5dc3";
    private static final Pattern FORMULARIO = Pattern.compile("(?s)<form id=\"alfresco-search-form\".*?</form>");
    private static final Pattern TOKEN = Pattern.compile("<input[^>]*name=\"_alfresco_search_nonce\"[^>]*value=\"([0-9A-Za-z]{6,64})\"");

    /** "Resultados da Busca (Total de 481)", acima da tabela. A pesquisa sem resultado traz "Total de 0". */
    private static final Pattern TOTAL = Pattern.compile("Resultados da Busca \\(Total de (\\d+)\\)");
    private static final Pattern GUARDADO = Pattern.compile("^<!-- (\\d+) -->");
    private static final String LINHA = "<tr>";
    private static final Pattern ARQUIVO = Pattern.compile("(?s)<td[^>]*>(.*?)</td>");
    private static final Pattern NO = Pattern.compile("data-node-id=\"([0-9a-fA-F-]{36})\"");
    private static final Pattern DESCRICAO = Pattern.compile("data-description=\"([^\"]*)\"");
    /**
     * "024869 - Decreto 24.869, DE 02 DE DEZEMBRI DE 2026.pdf". O nome do arquivo é digitado: o número vem com ou sem
     * ponto e "Nº", e o mês vale pelas três primeiras letras. O número da frente só ordena a pasta.
     */
    private static final Pattern NOME = Pattern.compile("(?i)^\\d+\\s*-?\\s*Decretos?\\s*(?:N[ºo°.]?\\s*)?(\\d[\\d. ]*?)\\s*[,.]?\\s*DE\\s+(\\d{1,2})"
            + "\\s+DE\\s+(\\p{L}+)\\s+DE\\s+(\\d{4})\\s*\\.?\\s*pdf$");
    private static final List<String> MESES = List.of("JAN", "FEV", "MAR", "ABR", "MAI", "JUN", "JUL", "AGO", "SET", "OUT", "NOV", "DEZ");
    private static final Pattern TITULO_DA_PAGINA = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");
    private static final Pattern PONTUACAO = Pattern.compile("[^A-Z0-9]+");

    /**
     * Primeira palavra da ementa do decreto que entra, sem acento. A lista é fechada (ADR-0127): a ementa que começa de
     * outro jeito ("Nomeia", "Progressão da servidora", "Cessa a convocação", "Admite na Ordem") é de pessoal, de
     * honraria a pessoas ou não dá para saber.
     */
    private static final Set<String> COMECOS = Set.of("ABRE", "ACRESCE", "ACRESCENTA", "ALTERA", "ANTECIPA", "APROVA", "ATRIBUI", "ATUALIZA",
            "AUTORIZA", "CONCEDE", "CONFERE", "CONSTITUI", "CONVOCA", "CREDENCIA", "CRIA", "DECLARA", "DECRETA", "DEFINE", "DELEGA", "DETERMINA",
            "DISCIPLINA", "DISPOE", "ESTABELECE", "FACULTA", "FICA", "FIXA", "HOMOLOGA", "IMPLEMENTA", "INSTITUI", "PRORROGA", "RECLASSIFICA",
            "RECONHECE", "REDUZ", "REGULAMENTA", "REMANEJA", "RENOMEIA", "RENOVA", "RETIFICA", "REVOGA", "TORNA", "TRANSFORMA");
    /**
     * Ementa de pessoal com começo da lista: "Altera o Decreto que nomeia", "Autoriza a progressão da servidora",
     * "Dispõe sobre a agregação de praça", "Retifica o Decreto que convoca militares da reserva remunerada".
     * A matrícula é a do servidor, com dígito verificador: a do imóvel desapropriado não conta.
     */
    private static final Pattern PESSOAL = Pattern.compile("\\bNOME(IA|AC|AD|OU)|EXONERA|\\bDESIGNA(M|R|NDO|CAO|COES)?\\b|\\bDESIGNOU\\b|DEMISS|DEMIT"
            + "|REINTEGRA|RECONDU|RESERVA REMUNERADA(?! E (OS )?REFORMAD)|SERVICO ATIVO|PROGRESS(AO|OES)\\b|ENQUADRAMENTO|PROMOCOES POR"
            + "|PROMOCAO AO POSTO|PROMOCAO D[AOE]S? (SERVIDOR|MILITAR|POLICIA|PRACA|OFICIA|BOMBEIRO)|D[OA] POLICIAL\\b|AFASTAMENTO|AGREGACAO"
            + "|REVERSAO D[AOE] (APOSENTADORIA|PRACA|SOLDADO|MILITAR|POLICIA)|CONSELHO DE (JUSTIFICACAO|DISCIPLINA)\\b"
            + "|MATRICULA (N )?(\\d{5,7} [\\dX]\\b|\\d{6,8}\\b)|\\bCPF\\b|\\bRG(PM)?\\b|\\bPENSAO\\b|DECISAO JUDICIAL|SUB JUDICE");
    /**
     * "Servidor" ou "servidora" antes de palavra com maiúscula: é o nome da pessoa ("da servidora Fulana de Tal"). Vale a
     * caixa da fonte. "Dia do Servidor Público Estadual" e "férias a servidor público efetivo" não trazem nome.
     */
    private static final Pattern SERVIDOR_COM_NOME = Pattern.compile("(?iu:\\bservidora?(?:\\s+p[úu]blic[oa]\\b)?+(?:\\s+estadual\\b)?+)\\s+\\p{Lu}");
    /** O verbo que quase só serve a pessoas entra com o objeto que não é pessoa: a conferência convocada, o benefício fiscal concedido. */
    private static final Map<String, Pattern> SO_COM = Map.of(
            "CONVOCA", Pattern.compile("CONFERENCIA|ASSEMBLEIA|AUDIENCIA PUBLICA"),
            "CONCEDE", Pattern.compile("\\bICMS\\b|DIFERIMENTO|TRIBUT|FISCA(L|IS)\\b"));

    @Override
    public String nome() {
        return "executivopi";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        ctx.http().respeitar(URI.create(CONSULTA).getHost(), INTERVALO);
        coletar(ctx, coleta, PAGINA, CONSULTA);
    }

    /** Os endereços da página e da consulta são parâmetros para o teste com servidor local. */
    static void coletar(Contexto ctx, Coleta coleta, String pagina, String consulta) throws IOException, InterruptedException {
        // O token da pesquisa, lido da página uma vez por coleta, e o motivo para não pesquisar mais nesta coleta.
        String token = null;
        String semPesquisa = null;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            Politica politica = Politica.porAno(ano, ctx.hoje());
            int paginas = 1;
            int daPrimeira = -1;
            for (int p = 1; p <= paginas; p++) {
                String url = url(consulta, ano, p);
                String caminho = caminho(ano, p);
                boolean pede = !coleta.emCacheValido(url, caminho, politica) && !coleta.orcamentoExaurido();
                if (pede && token == null && semPesquisa == null) {
                    try {
                        String aberta = abrir(ctx, pagina);
                        token = token(aberta);
                        if (token == null) {
                            semPesquisa = "a página veio como \"" + comoVeio(aberta) + "\"";
                        }
                    } catch (IOException e) {
                        semPesquisa = e.getMessage();
                    }
                }
                if (pede && token == null) {
                    // Sem o token não há pesquisa, e a coleta não insiste: vale a cópia do ano, e a fonte fica parcial.
                    coleta.falhaParcial("decretos", "sem o token da pesquisa: " + semPesquisa);
                    break;
                }
                int anoDaLista = ano;
                int paginaDaLista = p;
                int anunciadosNaPrimeira = daPrimeira;
                boolean[] semLista = new boolean[1];
                Coleta.Arquivo arq = coleta.obterDerivadoComToken(url, token == null ? "" : "&_alfresco_search_nonce=" + token, caminho,
                        "text/html", politica, (baixado, destino) -> {
                            String resposta = Texto.lerArquivo(baixado);
                            semLista[0] = !TOTAL.matcher(resposta).find();
                            recortar(anoDaLista, paginaDaLista, anunciadosNaPrimeira, resposta, destino);
                        });
                if (semLista[0]) {
                    // A consulta respondeu sem a lista: o token não valeu. A coleta não pede outro nem pesquisa de novo.
                    token = null;
                    semPesquisa = "a consulta de " + ano + " respondeu sem a lista";
                }
                if (p == 1) {
                    if (arq == null) {
                        break;
                    }
                    daPrimeira = anunciados(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
                    paginas = paginas(daPrimeira);
                }
            }
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    private static String abrir(Contexto ctx, String pagina) throws IOException, InterruptedException {
        Http.Resposta resposta = ctx.http().get(pagina, "text/html");
        if (!resposta.ok()) {
            throw new IOException("HTTP " + resposta.status() + " em " + pagina);
        }
        return new String(resposta.corpo(), StandardCharsets.UTF_8);
    }

    /** Token da pesquisa. Null quando a página não tem o formulário, a pasta dos decretos ou o token. */
    static String token(String pagina) {
        Matcher formulario = FORMULARIO.matcher(pagina);
        if (!formulario.find() || !formulario.group().contains("value=\"" + PASTA + "\"")) {
            return null;
        }
        Matcher token = TOKEN.matcher(formulario.group());
        return token.find() ? token.group(1) : null;
    }

    /**
     * Grava só as linhas dos decretos que entram, depois do total que a resposta anuncia. A resposta sem a lista, com
     * menos linhas que o total, com outro total que o da primeira página ou com decreto de outro ano falha, e a cópia
     * anterior fica: ao token que não vale, a consulta responde 200, com um aviso. A lista vazia só troca a cópia que
     * também não tem decreto: é a do ano que começa.
     */
    static void recortar(int ano, int pagina, int daPrimeira, String html, Path destino) throws IOException {
        Matcher total = TOTAL.matcher(html);
        if (!total.find()) {
            throw new IOException("lista de decretos de " + ano + " ausente; a resposta veio como \"" + comoVeio(html) + "\"");
        }
        int anunciados = Integer.parseInt(total.group(1));
        if (pagina > 1 && anunciados != daPrimeira) {
            throw new IOException("lista de decretos de " + ano + " mudou durante a coleta: " + daPrimeira + " na página 1 e " + anunciados
                    + " na página " + pagina);
        }
        List<String> linhas = linhas(html);
        int esperadas = Math.max(0, Math.min(POR_PAGINA, anunciados - POR_PAGINA * (pagina - 1)));
        if (linhas.size() != esperadas) {
            throw new IOException("lista de decretos de " + ano + " incompleta: a página " + pagina + " tem " + linhas.size() + " de " + esperadas);
        }
        StringBuilder guardadas = new StringBuilder("<!-- ").append(anunciados).append(" -->\n");
        for (String linha : linhas) {
            Ato a = decreto(linha, null);
            if (a != null && !a.data().startsWith(ano + "-")) {
                throw new IOException("lista de decretos de " + ano + " com decreto de outro ano: o nº " + a.numero() + ", de " + a.data());
            }
            if (entra(descricao(linha))) {
                guardadas.append(linha).append('\n');
            }
        }
        if (anunciados == 0 && Files.exists(destino) && anunciados(Texto.lerArquivo(destino)) > 0) {
            throw new IOException("lista de decretos de " + ano + " vazia no lugar de uma com decretos");
        }
        Files.createDirectories(destino.getParent());
        Path temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        try {
            try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(temporario))) {
                saida.write(guardadas.toString().getBytes(StandardCharsets.UTF_8));
            }
            Files.move(temporario, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        // A base repete o cadastro de alguns decretos, com o mesmo número e a mesma data: fica o de menor identificador.
        Map<String, Ato> porNumero = new LinkedHashMap<>();
        int anunciados = 0;
        int foraDoPadrao = 0;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            int paginas = 1;
            for (int p = 1; p <= paginas; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, p));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                String guardado = Texto.lerArquivo(Coleta.caminho(ctx, arq));
                if (p == 1) {
                    anunciados += anunciados(guardado);
                    paginas = paginas(anunciados(guardado));
                }
                for (String linha : linhas(guardado)) {
                    Ato a = decreto(linha, arq);
                    if (a == null) {
                        foraDoPadrao++;
                    } else {
                        porNumero.merge(a.numero() + " " + a.data(), a, (antes, novo) -> antes.idFonte().compareTo(novo.idFonte()) <= 0 ? antes : novo);
                    }
                }
            }
        }
        List<Ato> atos = naOrdemDaSerie(new ArrayList<>(porNumero.values()));
        int foraDaOrdem = porNumero.size() - atos.size();
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivopi: " + atos.size() + " decretos normalizados, de " + anunciados + " na lista; os de pessoal ficam de fora, e também "
                + foraDoPadrao + " com o nome fora do padrão e " + foraDaOrdem + " com a data fora da ordem dos números");
    }

    /** Linhas da tabela de resultados, uma por arquivo da pasta. Servem à resposta da consulta e à cópia guardada. */
    static List<String> linhas(String html) {
        List<String> linhas = new ArrayList<>();
        String[] partes = html.split(LINHA, -1);
        for (int i = 1; i < partes.length; i++) {
            int fim = partes[i].indexOf("</tr>");
            if (fim >= 0 && partes[i].contains("data-node-id=\"")) {
                linhas.add(LINHA + partes[i].substring(0, fim + 5));
            }
        }
        return linhas;
    }

    /** Total que a resposta anunciou, na primeira linha da cópia guardada. */
    static int anunciados(String guardado) {
        Matcher total = GUARDADO.matcher(guardado);
        return total.find() ? Integer.parseInt(total.group(1)) : 0;
    }

    private static int paginas(int anunciados) {
        return Math.max(1, (anunciados + POR_PAGINA - 1) / POR_PAGINA);
    }

    /** Decreto da linha. Null com o nome do arquivo fora do padrão, com a data que não existe ou sem o identificador. */
    static Ato decreto(String linha, Coleta.Arquivo arq) {
        Matcher arquivo = ARQUIVO.matcher(linha);
        String nome = arquivo.find() ? texto(arquivo.group(1)) : null;
        Matcher n = nome == null ? null : NOME.matcher(nome);
        Matcher no = NO.matcher(linha);
        if (n == null || !n.matches() || !no.find()) {
            return null;
        }
        String mes = Texto.normalizarNome(n.group(3));
        int indice = mes.length() < 3 ? -1 : MESES.indexOf(mes.substring(0, 3));
        LocalDate data;
        try {
            data = LocalDate.of(Integer.parseInt(n.group(4)), indice + 1, Integer.parseInt(n.group(2)));
        } catch (DateTimeException e) {
            return null;
        }
        String numero = Texto.digitos(n.group(1));
        String id = no.group(1).toLowerCase(Locale.ROOT);
        Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, DOCUMENTO + id, arq);
        return new Ato(UF, FONTE_DECRETOS + "-" + id, "DEC", numero, data.toString(),
                "Decreto nº " + String.format(Locale.of("pt", "BR"), "%,d", Long.parseLong(numero)), Guarda.sanitizar(descricao(linha)), prov);
    }

    /** Ementa do decreto, que a base guarda como descrição do arquivo. */
    static String descricao(String linha) {
        Matcher descricao = DESCRICAO.matcher(linha);
        return descricao.find() ? Texto.semEntidades(descricao.group(1)) : null;
    }

    /** Decreto geral, pela ementa. Sem ementa, fica de fora. */
    static boolean entra(String ementa) {
        String normalizada = ementa == null ? "" : PONTUACAO.matcher(Texto.normalizarNome(ementa)).replaceAll(" ").strip();
        if (normalizada.isEmpty()) {
            return false;
        }
        String primeira = normalizada.split(" ", 2)[0];
        if (!COMECOS.contains(primeira) || PESSOAL.matcher(normalizada).find() || SERVIDOR_COM_NOME.matcher(ementa).find()) {
            return false;
        }
        Pattern objeto = SO_COM.get(primeira);
        return objeto == null || objeto.matcher(normalizada).find();
    }

    /**
     * A numeração do Piauí é uma só e cresce com o tempo. O nome do arquivo é digitado, e o registro com o número, o mês
     * ou o ano errado destoa dos vizinhos: fica de fora o decreto cuja data difere em mais de TOLERANCIA dias da mediana
     * das datas dos VIZINHOS de número logo abaixo e logo acima (ADR-0127). Um vizinho errado não desloca a mediana.
     */
    static List<Ato> naOrdemDaSerie(List<Ato> atos) {
        List<Ato> porNumero = new ArrayList<>(atos);
        porNumero.sort(Comparator.comparingLong((Ato a) -> Long.parseLong(a.numero())).thenComparing(Ato::data).thenComparing(Ato::idFonte));
        long[] dia = new long[porNumero.size()];
        for (int i = 0; i < dia.length; i++) {
            dia[i] = LocalDate.parse(porNumero.get(i).data()).toEpochDay();
        }
        List<Ato> certos = new ArrayList<>();
        for (int i = 0; i < dia.length; i++) {
            List<Long> vizinhos = new ArrayList<>();
            for (int j = Math.max(0, i - VIZINHOS); j < Math.min(dia.length, i + VIZINHOS + 1); j++) {
                if (j != i) {
                    vizinhos.add(dia[j]);
                }
            }
            // Com poucos vizinhos não há referência, e o decreto fica.
            if (vizinhos.size() >= VIZINHOS) {
                Collections.sort(vizinhos);
                if (Math.abs(dia[i] - vizinhos.get(vizinhos.size() / 2)) > TOLERANCIA) {
                    continue;
                }
            }
            certos.add(porNumero.get(i));
        }
        return certos;
    }

    /** O que veio no lugar da página ou da lista: o título, ou o começo do texto. */
    private static String comoVeio(String html) {
        Matcher pagina = TITULO_DA_PAGINA.matcher(html);
        String veio = pagina.find() ? texto(pagina.group(1)) : texto(html);
        return veio == null ? "vazia" : veio.substring(0, Math.min(80, veio.length()));
    }

    /** Texto da marcação: sem etiquetas e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }

    static String url(String consulta, int ano, int pagina) {
        return consulta + "?action=alfresco_search_results&page_id=3278&site=segov&folder=" + PASTA + "&file_type=pdf&submitted=1&page=" + pagina
                + "&search_term=" + URLEncoder.encode("DE " + ano + ".pdf", StandardCharsets.UTF_8) + "&page_size=" + POR_PAGINA;
    }

    private static String caminho(int ano, int pagina) {
        return "decretos/" + ano + "-" + pagina + ".html.gz";
    }
}
