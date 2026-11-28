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
 * Poder Executivo do Distrito Federal (ADR-0099): decretos no Sistema Integrado de Normas Jurídicas do DF (SINJ-DF),
 * pela pesquisa de normas por tipo e ano de assinatura, 500 por página. A data é a da assinatura.
 */
public final class ExecutivoDf implements Fonte {

    public static final String FONTE_DECRETOS = "df-sinj";
    public static final String SITE = "https://www.sinj.df.gov.br/sinj/";
    public static final String UF = "DF";
    static final int ANO_INICIAL = 2022;
    static final int POR_PAGINA = 500;
    static final int MAX_PAGINAS = 20;
    /** Código do tipo de norma "Decreto" no SINJ-DF. */
    static final String TIPO_DECRETO = "27000000";
    /** Sigla do Gabinete do Governador nas origens da norma. */
    static final String ORIGEM = "GAG";

    @Override
    public String nome() {
        return "executivodf";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            // O ano aberto renova todo dia: até quatro páginas, com a lista inteira na ordem da data. O ano fechado vem do cache.
            Politica politica = Politica.porAno(ano, ctx.hoje());
            for (int p = 0; p < MAX_PAGINAS && !coleta.orcamentoExaurido(); p++) {
                Coleta.Arquivo arq = coleta.obterOpcional(url(ano, p), caminho(ano, p), "application/json", politica);
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                JsonNode pagina = Json.ler(Coleta.caminho(ctx, arq));
                if (pagina.path("aaData").size() < POR_PAGINA || (p + 1) * POR_PAGINA >= pagina.path("iTotalDisplayRecords").asInt()) {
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
            for (int p = 0; p < MAX_PAGINAS; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, p));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                for (Ato a : decretos(Json.ler(Coleta.caminho(ctx, arq)), arq)) {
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
        System.out.println("executivodf: " + atos.size() + " decretos normalizados");
    }

    /**
     * Decretos da página. Só entra o decreto com origem no Gabinete do Governador: em janeiro de 2023, o Gabinete de
     * Intervenção Federal na segurança pública também editou decretos, com numeração própria. Sem número ou sem data
     * de assinatura, fica de fora.
     */
    static List<Ato> decretos(JsonNode pagina, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        for (JsonNode item : pagina.path("aaData")) {
            JsonNode n = item.path("_source");
            String numero = Texto.digitos(Json.texto(n, "nr_norma"));
            String data = Texto.dataBr(Json.texto(n, "dt_assinatura"));
            String chave = Json.texto(n, "ch_norma");
            if (numero.isEmpty() || data == null || chave == null || !doGovernador(n)) {
                continue;
            }
            String ementa = Json.texto(n, "ds_ementa");
            // O sistema acha a norma pela chave; o nome do arquivo no endereço é livre.
            String url = SITE + "Norma/" + chave + "/Decreto_" + numero + "_" + data.substring(8) + "_" + data.substring(5, 7) + "_"
                    + data.substring(0, 4) + ".html";
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, url, arq);
            lista.add(new Ato(UF, "df-dec-" + numero, "DEC", numero, data,
                    "Decreto nº " + NumberFormat.getIntegerInstance(Locale.of("pt", "BR")).format(Long.parseLong(numero)),
                    ementa == null ? null : Guarda.sanitizar(ementa), prov));
        }
        return lista;
    }

    private static boolean doGovernador(JsonNode norma) {
        for (JsonNode origem : norma.path("origens")) {
            if (ORIGEM.equals(Json.texto(origem, "sg_orgao"))) {
                return true;
            }
        }
        return false;
    }

    static String url(int ano, int pagina) {
        return SITE + "ashx/Datatable/ResultadoDePesquisaNormaDatatable.ashx?tipo_pesquisa=norma&ch_tipo_norma=" + TIPO_DECRETO
                + "&nm_tipo_norma=Decreto&ano_assinatura=" + ano + "&iDisplayStart=" + pagina * POR_PAGINA + "&iDisplayLength=" + POR_PAGINA
                + "&sEcho=1";
    }

    private static String caminho(int ano, int pagina) {
        return "decretos/" + ano + "/" + pagina + ".json";
    }
}
