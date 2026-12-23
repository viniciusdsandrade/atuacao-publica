package etl.fontes;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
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

/**
 * Poder Executivo do Estado do Rio Grande do Norte (ADR-0110 e ADR-0176): decretos normativos na área de documentos do
 * Gabinete Civil, uma pasta por ano, 25 por página. O portal só aceita conexão do país: a fonte vem da coleta local.
 */
public final class ExecutivoRn implements Fonte {

    public static final String FONTE_DECRETOS = "rn-gabinete-civil";
    public static final String SITE = "https://www.gabinetecivil.rn.gov.br/documentos/Decretos%20Normativos/";
    public static final String UF = "RN";
    static final int ANO_INICIAL = 2022;
    static final int MAX_PAGINAS = 100;
    /** O portal leva de um a dois segundos por página e fica mais lento com pedidos seguidos. */
    static final Duration INTERVALO = Duration.ofSeconds(1);
    /**
     * A numeração segue a ordem dos atos: a data do título vale se fica perto da dos decretos de número vizinho. Distância
     * maior é erro de digitação, em geral no mês.
     */
    static final int VIZINHOS = 10;
    static final int DIAS_DOS_VIZINHOS = 15;

    private static final Pattern ITEM = Pattern.compile("(?s)<a\\s+class=\"h5 document-link\"\\s+href=\"([^\"]+)\"[^>]*>(.*?)</a>"
            + "(?:\\s*<p>(.*?)</p>)?\\s*<p class=\"small\">\\s*(\\d{2})/(\\d{2})/(\\d{4})\\b");
    private static final Pattern PAGINA = Pattern.compile("\\?pagina=(\\d+)");
    /** "Decreto Normativo 32.388 de 30.12.2022", com as variações de grafia da fonte. Anexo e edição avulsa ficam de fora. */
    private static final Pattern TITULO = Pattern.compile("(?iu)^De\\p{L}*to\\b\\D*(\\d{1,2}\\.\\d{3}|\\d{4,5})\\b(.*)$");
    /** Dia e mês do título e, quando tem quatro algarismos, o ano. */
    private static final Pattern DATA = Pattern.compile("(\\d{1,2})\\s*[.,-]+\\s*(\\d{1,2})(?:\\D+(\\d{4})(?!\\d))?");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");

    /** Cópia do acervo antigo (ADR-0110), coletada até 2026-12-23. Fica no cache e não é pedida de novo. */
    private static final Pattern ITEM_ANTIGO = Pattern.compile("(?s)<dd class=\"hora2\">(.*?)</dd>\\s*<dd class=\"titulo14\"><a href=\"?(?:https?:)?//"
            + "(?:www\\.)?(adcon\\.rn\\.gov\\.br/ACERVO/gac/DOC/DOC\\d+\\.[A-Za-z]+)\"?[^>]*>(.*?)</a></dd>(?:\\s*<dd class=\"resumo\">(.*?)</dd>)?");
    /** "Sábado, 31 de Dezembro de 2022". */
    private static final Pattern PUBLICACAO = Pattern.compile("(\\d{1,2}) de (\\p{L}+) de (\\d{4})");
    private static final List<String> MESES = List.of("JANEIRO", "FEVEREIRO", "MARCO", "ABRIL", "MAIO", "JUNHO", "JULHO", "AGOSTO",
            "SETEMBRO", "OUTUBRO", "NOVEMBRO", "DEZEMBRO");

    /** Documento da pasta de um ano, como a fonte publica. O dia é o do envio ao portal, que pode ser meses depois do ato. */
    record Envio(int ano, String numero, String fimDoTitulo, String ementa, LocalDate dia, boolean retificacao, Prov prov) {
    }

    @Override
    public String nome() {
        return "executivorn";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        ctx.http().respeitar(URI.create(SITE).getHost(), INTERVALO);
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            // O ano aberto renova todo dia: o decreto novo entra no começo da lista e desloca as páginas.
            Politica politica = Politica.porAno(ano, ctx.hoje());
            // A pasta do ano que ainda não começou a ser usada responde 200, sem documento.
            Coleta.Arquivo primeira = coleta.obterSemPerder(url(ano, 1), caminho(ano, 1), "text/html", politica,
                    baixado -> documentos(Texto.lerArquivo(baixado, StandardCharsets.UTF_8)) == 0);
            if (primeira == null || !Files.exists(Coleta.caminho(ctx, primeira))) {
                continue;
            }
            int ultima = ultimaPagina(Texto.lerArquivo(Coleta.caminho(ctx, primeira), StandardCharsets.UTF_8));
            for (int p = 2; p <= ultima; p++) {
                coleta.obterConferido(url(ano, p), caminho(ano, p), "text/html", politica, baixado -> {
                    if (documentos(Texto.lerArquivo(baixado, StandardCharsets.UTF_8)) == 0) {
                        throw new IOException("página da pasta de decretos sem documento");
                    }
                });
            }
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        List<Envio> doPortal = new ArrayList<>();
        List<Envio> doAcervoAntigo = new ArrayList<>();
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            doPortal.addAll(doPortal(ctx, ano));
            doAcervoAntigo.addAll(doAcervoAntigo(ctx, ano));
        }
        List<Ato> atos = completar(atos(doPortal), atos(doAcervoAntigo));
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivorn: " + atos.size() + " decretos normalizados, de " + doPortal.size() + " documentos do portal e "
                + doAcervoAntigo.size() + " da cópia do acervo antigo");
    }

    private List<Envio> doPortal(Contexto ctx, int ano) throws IOException {
        List<Envio> envios = new ArrayList<>();
        int ultima = 1;
        for (int p = 1; p <= ultima; p++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, p));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            String html = Texto.lerArquivo(Coleta.caminho(ctx, arq), StandardCharsets.UTF_8);
            if (p == 1) {
                ultima = ultimaPagina(html);
            }
            envios.addAll(envios(html, ano, arq));
        }
        return envios;
    }

    private List<Envio> doAcervoAntigo(Contexto ctx, int ano) throws IOException {
        List<Envio> envios = new ArrayList<>();
        for (int p = 1; p <= MAX_PAGINAS; p++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "decretos/" + ano + "/" + p + ".html");
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                break;
            }
            envios.addAll(enviosDoAcervoAntigo(Texto.lerArquivo(Coleta.caminho(ctx, arq), Charset.forName("windows-1252")), ano, arq));
        }
        return envios;
    }

    /** Documentos da página, até os que o leitor não reconhece. */
    private static int documentos(String html) {
        return html.split("class=\"h5 document-link\"", -1).length - 1;
    }

    /** Última página da pasta, pelos links da paginação. */
    static int ultimaPagina(String html) {
        int ultima = 1;
        Matcher m = PAGINA.matcher(html);
        while (m.find()) {
            ultima = Math.max(ultima, Integer.parseInt(m.group(1)));
        }
        return Math.min(ultima, MAX_PAGINAS);
    }

    /** Envios da página. Título que não é de decreto fica de fora. */
    static List<Envio> envios(String html, int ano, Coleta.Arquivo arq) {
        List<Envio> lista = new ArrayList<>();
        Matcher m = ITEM.matcher(html);
        while (m.find()) {
            acrescentar(lista, ano, m.group(2), m.group(3), dia(m.group(6), Integer.parseInt(m.group(5)), m.group(4)), Texto.url(m.group(1)), arq);
        }
        return lista;
    }

    static List<Envio> enviosDoAcervoAntigo(String html, int ano, Coleta.Arquivo arq) {
        List<Envio> lista = new ArrayList<>();
        Matcher m = ITEM_ANTIGO.matcher(html);
        while (m.find()) {
            String publicacao = texto(m.group(1));
            Matcher d = PUBLICACAO.matcher(publicacao == null ? "" : publicacao);
            LocalDate dia = d.find() ? dia(d.group(3), MESES.indexOf(Texto.normalizarNome(d.group(2))) + 1, d.group(1)) : null;
            acrescentar(lista, ano, m.group(3), m.group(4), dia, "http://" + m.group(2), arq);
        }
        return lista;
    }

    private static void acrescentar(List<Envio> lista, int ano, String tituloHtml, String ementaHtml, LocalDate dia, String url, Coleta.Arquivo arq) {
        String titulo = texto(tituloHtml);
        Matcher t = TITULO.matcher(titulo == null ? "" : titulo);
        if (!t.find() || dia == null) {
            return;
        }
        String ementa = ementaHtml == null ? null : texto(ementaHtml);
        boolean retificacao = Texto.normalizarNome(titulo + " " + (ementa == null ? "" : ementa.substring(0, Math.min(12, ementa.length()))))
                .contains("RETIFICA");
        lista.add(new Envio(ano, Texto.digitos(t.group(1)), t.group(2), ementa, dia, retificacao, arq == null ? null : Prov.de(FONTE_DECRETOS, url, arq)));
    }

    /**
     * Atos, do mais novo para o mais antigo. A pasta repete alguns envios: fica um documento por número e data, o de ementa
     * mais longa. A retificação só fica quando o decreto que ela corrige não está na pasta.
     */
    static List<Ato> atos(List<Envio> envios) {
        NavigableMap<Integer, LocalDate> porNumero = new TreeMap<>();
        for (Envio e : envios) {
            for (LocalDate data : datasDoTitulo(e)) {
                if (data.getYear() == e.ano()) {
                    porNumero.putIfAbsent(Integer.parseInt(e.numero()), data);
                }
            }
        }
        Map<String, Ato> atos = new HashMap<>();
        Set<String> numeros = new HashSet<>();
        for (Envio e : envios) {
            if (!e.retificacao()) {
                numeros.add(e.numero());
                Ato ato = ato(e, data(e, porNumero));
                atos.merge(ato.idFonte(), ato, ExecutivoRn::maisCompleto);
            }
        }
        for (Envio e : envios) {
            if (e.retificacao() && numeros.add(e.numero())) {
                Ato ato = ato(e, data(e, porNumero));
                atos.put(ato.idFonte(), ato);
            }
        }
        return ordenados(new ArrayList<>(atos.values()));
    }

    /** O decreto que o portal não traz, ou traz sem ementa, sai como estava no acervo antigo, com o link de lá. */
    static List<Ato> completar(List<Ato> doPortal, List<Ato> doAcervoAntigo) {
        Set<String> noPortal = new HashSet<>();
        Set<String> completos = new HashSet<>();
        for (Ato a : doPortal) {
            noPortal.add(a.numero());
            if (a.ementa() != null) {
                completos.add(a.numero());
            }
        }
        List<Ato> lista = new ArrayList<>();
        Set<String> doAntigo = new HashSet<>();
        for (Ato a : doAcervoAntigo) {
            if (!noPortal.contains(a.numero()) || a.ementa() != null && !completos.contains(a.numero())) {
                lista.add(a);
                doAntigo.add(a.numero());
            }
        }
        for (Ato a : doPortal) {
            if (!doAntigo.contains(a.numero())) {
                lista.add(a);
            }
        }
        return ordenados(lista);
    }

    private static List<Ato> ordenados(List<Ato> atos) {
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        return atos;
    }

    private static Ato ato(Envio e, LocalDate data) {
        return new Ato(UF, "rn-gac-" + e.numero() + "-" + data, "DEC", e.numero(), data.toString(),
                "Decreto nº " + String.format(Locale.of("pt", "BR"), "%,d", Long.parseLong(e.numero())), Guarda.sanitizar(e.ementa()), e.prov());
    }

    private static Ato maisCompleto(Ato a, Ato b) {
        int deA = a.ementa() == null ? 0 : a.ementa().length();
        int deB = b.ementa() == null ? 0 : b.ementa().length();
        return deB > deA ? b : a;
    }

    /** Data do ato: a do título, se combina com a dos decretos de número vizinho. Senão, o dia do envio. */
    static LocalDate data(Envio e, NavigableMap<Integer, LocalDate> porNumero) {
        LocalDate vizinha = dosVizinhos(Integer.parseInt(e.numero()), porNumero);
        for (LocalDate data : datasDoTitulo(e)) {
            if (vizinha == null || Math.abs(ChronoUnit.DAYS.between(data, vizinha)) <= DIAS_DOS_VIZINHOS) {
                return data;
            }
        }
        return e.dia();
    }

    /** Data mediana dos decretos de número vizinho. Sem vizinho, null. */
    private static LocalDate dosVizinhos(int numero, NavigableMap<Integer, LocalDate> porNumero) {
        List<LocalDate> datas = new ArrayList<>(porNumero.subMap(numero - VIZINHOS, true, numero, false).values());
        datas.addAll(porNumero.subMap(numero, false, numero + VIZINHOS, true).values());
        datas.sort(null);
        return datas.isEmpty() ? null : datas.get(datas.size() / 2);
    }

    /**
     * Leituras possíveis da data do título, até o dia do envio: com o ano escrito e, como ele vem com erro de digitação
     * ("24.03.3023"), com o ano da pasta.
     */
    private static List<LocalDate> datasDoTitulo(Envio e) {
        List<LocalDate> datas = new ArrayList<>();
        Matcher m = DATA.matcher(e.fimDoTitulo());
        if (m.find()) {
            for (String ano : new String[] {m.group(3), String.valueOf(e.ano())}) {
                LocalDate data = ano == null ? null : dia(ano, Integer.parseInt(m.group(2)), m.group(1));
                if (data != null && data.getYear() >= ANO_INICIAL && !data.isAfter(e.dia())) {
                    datas.add(data);
                }
            }
        }
        return datas;
    }

    private static LocalDate dia(String ano, int mes, String dia) {
        try {
            return LocalDate.of(Integer.parseInt(ano), mes, Integer.parseInt(dia));
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Texto da marcação: sem etiquetas e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }

    static String url(int ano, int pagina) {
        return SITE + "DECRETOS%20NORMATIVOS%20EM%20" + ano + "/" + (pagina == 1 ? "" : "?pagina=" + pagina);
    }

    private static String caminho(int ano, int pagina) {
        return "documentos/" + ano + "/" + pagina + ".html";
    }
}
