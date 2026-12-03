package etl.fontes;

import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
 * Poder Executivo do Estado do Rio Grande do Norte (ADR-0110): decretos normativos no acervo do Gabinete Civil, uma pasta
 * por ano, 50 por página. O acervo responde só por HTTP, sem cifra, e só a conexões do país: a fonte vem da coleta local.
 */
public final class ExecutivoRn implements Fonte {

    public static final String FONTE_DECRETOS = "rn-gabinete-civil";
    public static final String SITE = "http://adcon.rn.gov.br/ACERVO/gac/";
    public static final String UF = "RN";
    static final int ANO_INICIAL = 2022;
    static final int POR_PAGINA = 50;
    static final int MAX_PAGINAS = 60;
    /** A publicação sai até três dias depois do ato. Distância de semanas é erro de digitação no título, em geral no mês. */
    static final int DIAS_ATE_PUBLICAR = 15;
    /** Página do menu "Decretos Normativos": o número da pasta de cada ano. */
    static final String URL_CATALOGO = SITE + "Conteudo.asp?TRAN=CATALG&TARG=111&ACT=&PAGE=0&PARM=&LBL=";
    static final String ARQ_CATALOGO = "catalogo/decretos.html";
    /** As páginas declaram ISO-8859-1, mas trazem travessão e aspas do Windows-1252. */
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private static final Pattern PASTA = Pattern.compile("'PASTAC','(\\d+)'[^>]*>\\s*Decretos Normativos em (\\d{4})");
    private static final Pattern ITEM = Pattern.compile("(?s)<dd class=\"hora2\">(.*?)</dd>\\s*<dd class=\"titulo14\"><a href=\"?(?:https?:)?//"
            + "(?:www\\.)?adcon\\.rn\\.gov\\.br/ACERVO/gac/DOC/(DOC(\\d+)\\.[A-Za-z]+)\"?[^>]*>(.*?)</a></dd>(?:\\s*<dd class=\"resumo\">(.*?)</dd>)?");
    /** "Sábado, 31 de Dezembro de 2022". */
    private static final Pattern PUBLICACAO = Pattern.compile("(\\d{1,2}) de (\\p{L}+) de (\\d{4})");
    /** "Decreto Normativo 32.388 de 30.12.2022", com as variações de grafia da fonte. Anexo e edição avulsa ficam de fora. */
    private static final Pattern TITULO = Pattern.compile("(?iu)^De\\p{L}*to\\b\\D*(\\d{1,2}\\.\\d{3}|\\d{4,5})\\b(.*)$");
    private static final Pattern DATA = Pattern.compile("(\\d{1,2})\\s*[.,]\\s*(\\d{1,2})\\s*[.,]\\s*(\\d{4})(?!\\d)");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");
    private static final List<String> MESES = List.of("JANEIRO", "FEVEREIRO", "MARCO", "ABRIL", "MAIO", "JUNHO", "JULHO", "AGOSTO",
            "SETEMBRO", "OUTUBRO", "NOVEMBRO", "DEZEMBRO");

    /** Documento da pasta. A retificação repete o número do decreto que corrige. */
    record Documento(Ato ato, boolean retificacao) {
    }

    @Override
    public String nome() {
        return "executivorn";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        Coleta.Arquivo catalogo = coleta.obterOpcional(URL_CATALOGO, ARQ_CATALOGO, "text/html", Politica.SEMPRE);
        if (catalogo != null && Files.exists(Coleta.caminho(ctx, catalogo))) {
            for (Map.Entry<Integer, String> pasta : pastas(Texto.lerArquivo(Coleta.caminho(ctx, catalogo), WINDOWS_1252)).entrySet()) {
                int ano = pasta.getKey();
                // O ano aberto renova todo dia: o decreto novo entra no começo da lista e desloca as páginas.
                Politica politica = Politica.porAno(ano, ctx.hoje());
                for (int p = 1; p <= MAX_PAGINAS; p++) {
                    Coleta.Arquivo arq = coleta.obterOpcional(url(pasta.getValue(), p), caminho(ano, p), "text/html", politica);
                    if (arq == null || !Files.exists(Coleta.caminho(ctx, arq)) || itens(Texto.lerArquivo(Coleta.caminho(ctx, arq), WINDOWS_1252)) < POR_PAGINA) {
                        break;
                    }
                }
            }
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        List<Documento> documentos = new ArrayList<>();
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            for (int p = 1; p <= MAX_PAGINAS; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, p));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                documentos.addAll(documentos(Texto.lerArquivo(Coleta.caminho(ctx, arq), WINDOWS_1252), arq));
            }
        }
        List<Ato> atos = atos(documentos);
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivorn: " + atos.size() + " decretos normalizados, de " + documentos.size() + " documentos lidos");
    }

    /** Número da pasta de cada ano coberto. */
    static Map<Integer, String> pastas(String catalogo) {
        Map<Integer, String> porAno = new TreeMap<>();
        Matcher m = PASTA.matcher(catalogo);
        while (m.find()) {
            int ano = Integer.parseInt(m.group(2));
            if (ano >= ANO_INICIAL) {
                porAno.putIfAbsent(ano, m.group(1));
            }
        }
        return porAno;
    }

    /** Documentos da página, até os que o leitor não reconhece: um só não pode encerrar a lista antes da hora. */
    private static int itens(String html) {
        return html.split("<dd class=\"hora2\">", -1).length - 1;
    }

    /** Documentos da página. Título que não é de decreto fica de fora. */
    static List<Documento> documentos(String html, Coleta.Arquivo arq) {
        List<Documento> lista = new ArrayList<>();
        Matcher m = ITEM.matcher(html);
        while (m.find()) {
            String titulo = texto(m.group(4));
            LocalDate publicacao = publicacao(texto(m.group(1)));
            Matcher t = titulo == null ? null : TITULO.matcher(titulo);
            if (t == null || !t.find() || publicacao == null) {
                continue;
            }
            String ementa = m.group(5) == null ? null : texto(m.group(5));
            String numero = Texto.digitos(t.group(1));
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, SITE + "DOC/" + m.group(2), arq);
            Ato ato = new Ato(UF, "rn-gac-" + Long.parseLong(m.group(3)), "DEC", numero, data(t.group(2), publicacao).toString(),
                    "Decreto nº " + String.format(Locale.of("pt", "BR"), "%,d", Long.parseLong(numero)), Guarda.sanitizar(ementa), prov);
            boolean retificacao = Texto.normalizarNome(titulo + " " + (ementa == null ? "" : ementa.substring(0, Math.min(12, ementa.length()))))
                    .contains("RETIFICA");
            lista.add(new Documento(ato, retificacao));
        }
        return lista;
    }

    /**
     * Atos, do mais novo para o mais antigo. O acervo repete alguns envios: fica um documento por número e data, o de ementa
     * mais longa. A retificação só fica quando o decreto que ela corrige não está na pasta.
     */
    static List<Ato> atos(List<Documento> documentos) {
        Map<String, Ato> porNumero = new HashMap<>();
        Set<String> numeros = new HashSet<>();
        for (Documento d : documentos) {
            if (!d.retificacao()) {
                numeros.add(d.ato().numero());
                porNumero.merge(d.ato().numero() + " " + d.ato().data(), d.ato(), ExecutivoRn::maisCompleto);
            }
        }
        for (Documento d : documentos) {
            if (d.retificacao() && numeros.add(d.ato().numero())) {
                porNumero.put(d.ato().numero() + " " + d.ato().data(), d.ato());
            }
        }
        List<Ato> atos = new ArrayList<>(porNumero.values());
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        return atos;
    }

    private static Ato maisCompleto(Ato a, Ato b) {
        int deA = a.ementa() == null ? 0 : a.ementa().length();
        int deB = b.ementa() == null ? 0 : b.ementa().length();
        return deB > deA ? b : a;
    }

    /** Data do ato, pelo fim do título. Incompleta, depois da publicação ou muito antes dela, vale a da publicação. */
    static LocalDate data(String fimDoTitulo, LocalDate publicacao) {
        Matcher m = DATA.matcher(fimDoTitulo);
        if (m.find()) {
            try {
                LocalDate data = LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
                if (!data.isAfter(publicacao) && !data.isBefore(publicacao.minusDays(DIAS_ATE_PUBLICAR))) {
                    return data;
                }
            } catch (DateTimeException e) {
                return publicacao;
            }
        }
        return publicacao;
    }

    private static LocalDate publicacao(String texto) {
        Matcher m = texto == null ? null : PUBLICACAO.matcher(texto);
        if (m == null || !m.find()) {
            return null;
        }
        int mes = MESES.indexOf(Texto.normalizarNome(m.group(2))) + 1;
        try {
            return mes == 0 ? null : LocalDate.of(Integer.parseInt(m.group(3)), mes, Integer.parseInt(m.group(1)));
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Texto da marcação: sem etiquetas e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }

    static String url(String pasta, int pagina) {
        return SITE + "Conteudo.asp?TRAN=PASTAC&TARG=" + pasta + "&ACT=&PAGE=" + pagina + "&PARM=&LBL=";
    }

    private static String caminho(int ano, int pagina) {
        return "decretos/" + ano + "/" + pagina + ".html";
    }
}
