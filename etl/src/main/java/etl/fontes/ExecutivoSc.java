package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;
import tools.jackson.databind.JsonNode;

/**
 * Poder Executivo do Estado de Santa Catarina (ADR-0093): decretos do Executivo no sistema de legislação da ALESC,
 * pela pesquisa por tipo e ano, 50 por página. A página traz o resultado em JSON, dentro dos dados que o site
 * entrega ao navegador. A data é a do ato.
 */
public final class ExecutivoSc implements Fonte {

    public static final String FONTE_DECRETOS = "alesc-legislacao";
    public static final String SITE = "https://leis.alesc.sc.gov.br/";
    public static final String UF = "SC";
    static final int ANO_INICIAL = 2022;
    static final int POR_PAGINA = 50;
    static final int MAX_PAGINAS = 100;
    static final String TIPO = "Decreto Executivo";

    private static final String PEDACO = "self.__next_f.push([1,\"";
    private static final String RESULTADO = "\"resultadoPesquisa\":";

    @Override
    public String nome() {
        return "executivosc";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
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
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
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
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivosc: " + atos.size() + " decretos normalizados");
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
