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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
 * Poder Executivo do Estado de Sergipe (ADR-0109): decretos numerados no LegisOn, o portal da legislação do Estado, pela
 * API pública que o portal usa, por ano, 50 por página. A data é a do ato. Os decretos de pessoal ficam de fora.
 */
public final class ExecutivoSe implements Fonte {

    public static final String FONTE_DECRETOS = "se-legison";
    public static final String SITE = "https://legislacao.se.gov.br/";
    static final String API = "https://api.legislacao.se.gov.br/api/v1/public/acts";
    public static final String UF = "SE";
    static final int ANO_INICIAL = 2022;
    /** O máximo que a API devolve por página, mesmo com um pedido maior. */
    static final int POR_PAGINA = 50;
    static final int MAX_PAGINAS = 40;
    /** Código e nome do tipo "Decreto Numerado" no portal. */
    static final int TIPO_DECRETO = 4;
    private static final String NOME_TIPO = "Decreto Numerado";

    /**
     * Decreto de pessoal, pela ementa normalizada: nomeação, exoneração e designação, quase sempre de membro de conselho, e
     * convocação de militar da reserva, que traz o nome da pessoa.
     */
    private static final Pattern PESSOAL = Pattern.compile("^(NOMEIA|EXONERA|DESIGNA|RECONDUZ|REDISTRIBUI)\\b|\\bCONVOCA .*(RESERVA REMUNERADA|R/R)");
    /** "1334" ou "400-A". A série recomeçou em 2022: o número de cinco dígitos é da série anterior, com o ano cadastrado errado. */
    private static final Pattern NUMERO = Pattern.compile("^(\\d{1,4})(-[A-Z])?$");

    @Override
    public String nome() {
        return "executivose";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            // O ano aberto renova todo dia: são menos de dez páginas, e o decreto novo entra no fim da lista.
            Politica politica = Politica.porAno(ano, ctx.hoje());
            for (int p = 1; p <= MAX_PAGINAS; p++) {
                Coleta.Arquivo arq = coleta.obterOpcional(url(ano, p), caminho(ano, p), "application/json", politica);
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))
                        || Json.ler(Coleta.caminho(ctx, arq)).path("data").size() < POR_PAGINA) {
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
        // O portal repete o cadastro de um ou outro decreto: fica o primeiro.
        Map<String, Ato> porNumero = new LinkedHashMap<>();
        int lidos = 0;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            for (int p = 1; p <= MAX_PAGINAS; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, p));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                JsonNode pagina = Json.ler(Coleta.caminho(ctx, arq));
                lidos += pagina.path("data").size();
                for (Ato a : decretos(pagina, arq)) {
                    porNumero.putIfAbsent(a.numero() + " " + a.data(), a);
                }
            }
        }
        List<Ato> atos = new ArrayList<>(porNumero.values());
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivose: " + atos.size() + " decretos normalizados, de " + lidos + " lidos; os de pessoal ficam de fora");
    }

    /** Decretos da página. Ato de outro tipo, de pessoal, da série anterior, sem número ou sem data fica de fora. */
    static List<Ato> decretos(JsonNode pagina, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        for (JsonNode n : pagina.path("data")) {
            String numero = Json.texto(n, "number");
            String data = Json.texto(n, "actDate");
            String ementa = Texto.semEntidades(Json.texto(n, "summary"));
            Matcher m = numero == null ? null : NUMERO.matcher(numero);
            if (m == null || !m.matches() || !NOME_TIPO.equals(Json.texto(n, "actType")) || !n.hasNonNull("id")
                    || data == null || data.length() < 10 || ementa != null && PESSOAL.matcher(Texto.normalizarNome(ementa)).find()) {
                continue;
            }
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, SITE + "decreto-numerado/" + numero, arq);
            lista.add(new Ato(UF, "se-legison-" + n.get("id").asLong(), "DEC", numero, data.substring(0, 10),
                    "Decreto nº " + NumberFormat.getIntegerInstance(Locale.of("pt", "BR")).format(Long.parseLong(m.group(1)))
                            + (m.group(2) == null ? "" : m.group(2)),
                    Guarda.sanitizar(ementa), prov));
        }
        return lista;
    }

    static String url(int ano, int pagina) {
        return API + "?TypeAct=" + TIPO_DECRETO + "&Year=" + ano + "&Order=asc&Page=" + pagina + "&Quantity=" + POR_PAGINA;
    }

    private static String caminho(int ano, int pagina) {
        return "decretos/" + ano + "/" + pagina + ".json";
    }
}
