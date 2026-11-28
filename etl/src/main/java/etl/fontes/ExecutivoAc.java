package etl.fontes;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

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

/**
 * Poder Executivo do Estado do Acre (ADR-0101): decretos no LEGIS, o portal da legislação do Estado. Uma página traz
 * todas as normas do portal, e o ETL lê a tabela de decretos. O portal publica só os decretos normativos editados ou
 * alterados depois de maio de 2020, sem os de pessoal. A data é a do ato, que vem no título.
 */
public final class ExecutivoAc implements Fonte {

    public static final String FONTE_DECRETOS = "ac-legis";
    public static final String SITE = "https://legis.ac.gov.br/";
    public static final String UF = "AC";
    static final int ANO_INICIAL = 2022;
    /** A página de decretos do menu. Ela traz também as leis, a Constituição e as emendas, em outras tabelas. */
    static final String URL_LISTA = SITE + "principal/3";
    static final String ARQ_DECRETOS = "decretos/decretos.html.gz";

    private static final Pattern TABELA = Pattern.compile("(?s)<tbody id=\"tbody_decretos\">(.*?)</tbody>");
    private static final Pattern LINHA = Pattern.compile("(?s)<tr class=\"visaoQuadrosTr\">(.*?)</tr>");
    private static final Pattern CELULAS = Pattern.compile(
            "(?s)href=\"https://legis\\.ac\\.gov\\.br/detalhar/(\\d+)\">(.*?)</a>.*?</td>\\s*<td>(.*?)</td>");
    /** "Decreto nº 11.975, de 05/11/2026". */
    private static final Pattern TITULO = Pattern.compile("(?iu)^Decreto\\s+n[ºo°]\\s*([\\d.]+)\\s*,\\s*de\\s+(\\d{2})/(\\d{2})/(\\d{4})");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");

    @Override
    public String nome() {
        return "executivoac";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        // A página tem 12 MB. O cache guarda só a tabela de decretos, compactada.
        coleta.obterDerivado(URL_LISTA, ARQ_DECRETOS, "text/html", Politica.SEMPRE, ExecutivoAc::recortar);
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    /**
     * Grava só a tabela de decretos. Sem a tabela, ou com ela vazia, a derivação falha e a cópia anterior fica: é o que
     * acontece se o portal mudar a página.
     */
    static void recortar(Path baixado, Path destino) throws IOException {
        Matcher tabela = TABELA.matcher(Texto.lerArquivo(baixado));
        if (!tabela.find() || !LINHA.matcher(tabela.group(1)).find()) {
            throw new IOException("tabela de decretos ausente ou vazia: a página do LEGIS mudou");
        }
        Files.createDirectories(destino.getParent());
        Path temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        try {
            try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(temporario))) {
                saida.write(("<tbody id=\"tbody_decretos\">" + tabela.group(1) + "</tbody>").getBytes(StandardCharsets.UTF_8));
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
        Map<String, Ato> porId = new LinkedHashMap<>();
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), ARQ_DECRETOS);
        if (arq != null && Files.exists(Coleta.caminho(ctx, arq))) {
            for (Ato a : decretos(Texto.lerArquivo(Coleta.caminho(ctx, arq)), arq)) {
                porId.putIfAbsent(a.idFonte(), a);
            }
        }
        List<Ato> atos = new ArrayList<>(porId.values());
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivoac: " + atos.size() + " decretos normalizados");
    }

    /**
     * Decretos da tabela. O identificador é o da norma no LEGIS: os decretos conjuntos têm numeração própria, que
     * recomeça. O título fora do padrão fica de fora.
     */
    static List<Ato> decretos(String html, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        Matcher tabela = TABELA.matcher(html);
        if (!tabela.find()) {
            return lista;
        }
        Matcher linha = LINHA.matcher(tabela.group(1));
        while (linha.find()) {
            Matcher c = CELULAS.matcher(linha.group(1));
            if (!c.find()) {
                continue;
            }
            String titulo = texto(c.group(2));
            Matcher t = titulo == null ? null : TITULO.matcher(titulo);
            if (t == null || !t.find()) {
                continue;
            }
            String data = t.group(4) + "-" + t.group(3) + "-" + t.group(2);
            String ementa = texto(c.group(3));
            String url = SITE + "detalhar/" + c.group(1);
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, url, arq);
            lista.add(new Ato(UF, "ac-legis-" + c.group(1), "DEC", Texto.digitos(t.group(1)), data, "Decreto nº " + t.group(1),
                    ementa == null ? null : Guarda.sanitizar(ementa), prov));
        }
        return lista;
    }

    /** Texto da célula: sem marcação e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }
}
