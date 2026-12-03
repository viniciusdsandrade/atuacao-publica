package etl.fontes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import etl.Xml;

/**
 * Poder Executivo do Estado de São Paulo (ADR-0014): atos normativos, da base de legislação da ALESP.
 * A agenda e as despesas saíram em 2026-12-03: a SP-Agendas não traz o governador, e as despesas nunca tiveram coleta
 * (ADR-0115).
 */
public final class ExecutivoSp implements Fonte {

    public static final String FONTE_LEGISLACAO = "sp-legislacao";

    /** Normas da base de legislação da ALESP, no portal de dados abertos (ADR-0094). Os nomes dos elementos mudaram. */
    public static final String URL_NORMAS = "https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/normas.xml";
    static final String ARQ_NORMAS = "dados-abertos/normas.xml.gz";
    /** Tipos de norma que entram, pelo código da fonte (tipos-normas.xml): decreto, lei e lei complementar. */
    private static final Map<String, String> TIPOS = Map.of("3", "DEC", "9", "LEI", "2", "LCP");
    public static final String UF = "SP";
    private static final LocalDate INICIO = LocalDate.of(2022, 1, 1);

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Compromisso(String ente, String data, String hora, String textoOficial, String local,
                              List<String> participantes, String snapshotUrl, @JsonUnwrapped Prov prov) {
    }

    public record Agregado(String ente, int ano, int mes, String orgao, String categoria, BigDecimal valor,
                           int quantidade, @JsonUnwrapped Prov prov) {
    }

    public record Ato(String ente, String idFonte, String tipo, String numero, String data,
                      String nome, String ementa, @JsonUnwrapped Prov prov) {
    }

    @Override
    public String nome() {
        return "executivosp";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        // Normas do Estado: um arquivo de 113 MB, com tudo desde 1835. O cache guarda o recorte dos atos do Executivo
        // de 2022 em diante, compactado.
        coleta.obterDerivado(URL_NORMAS, ARQ_NORMAS, "application/xml", Politica.SEMANAL, (baixado, destino) ->
                Xml.recortar(baixado, destino, "normas", "norma", n -> doExecutivo(n) ? n : null));
        coleta.periodo(new Meta.Periodo(INICIO, ctx.hoje()));
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        List<Ato> atos = new ArrayList<>();
        Coleta.Arquivo arqNormas = Coleta.metadados(ctx, nome(), ARQ_NORMAS);
        if (arqNormas != null && Files.exists(Coleta.caminho(ctx, arqNormas))) {
            atos.addAll(atosDoPortal(Coleta.caminho(ctx, arqNormas), arqNormas));
        }
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivosp: " + atos.size() + " atos normalizados");
    }

    /** Norma promulgada pelo Executivo (promulg "E"), de um dos tipos que entram, de 2022 em diante. */
    static boolean doExecutivo(Map<String, String> norma) {
        String data = norma.get("data");
        return "E".equalsIgnoreCase(norma.get("promulg")) && TIPOS.containsKey(norma.get("idTipo"))
                && data != null && data.length() >= 10 && data.compareTo(INICIO.toString()) >= 0;
    }

    /** Atos do Executivo no arquivo de normas do portal de dados abertos, do mais recente para o mais antigo. */
    static List<Ato> atosDoPortal(Path arquivo, Coleta.Arquivo arq) throws IOException {
        // O arquivo anterior repetia a mesma norma em registros iguais: cada norma entra uma vez.
        Map<String, Ato> porId = new LinkedHashMap<>();
        Xml.paraCada(arquivo, "norma", n -> {
            Ato ato = ato(n, arq);
            if (ato != null) {
                porId.putIfAbsent(ato.idFonte(), ato);
            }
        });
        List<Ato> atos = new ArrayList<>(porId.values());
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        return atos;
    }

    static Ato ato(Map<String, String> norma, Coleta.Arquivo arq) {
        if (!doExecutivo(norma)) {
            return null;
        }
        String tipo = TIPOS.get(norma.get("idTipo"));
        String rotulo = switch (tipo) {
            case "DEC" -> "Decreto nº ";
            case "LEI" -> "Lei nº ";
            default -> "Lei Complementar nº ";
        };
        String numero = Texto.vazioParaNulo(norma.get("numero"));
        String idNorma = Texto.vazioParaNulo(norma.get("idNorma"));
        if (numero == null && idNorma == null) {
            return null;
        }
        String urlFicha = Texto.vazioParaNulo(norma.get("urlFicha"));
        Prov prov = Prov.de(FONTE_LEGISLACAO, urlFicha != null ? urlFicha : URL_NORMAS, arq);
        return new Ato(UF, "sp-" + tipo.toLowerCase() + "-" + (numero != null ? numero : idNorma), tipo, numero,
                norma.get("data").substring(0, 10), rotulo + (numero != null ? numero : idNorma),
                Guarda.semCpf(norma.get("ementa")), prov);
    }
}
