package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
 * Poder Executivo do Estado de Mato Grosso do Sul (ADR-0095): decretos na base de legislação do Governo do Estado.
 * A base lista os decretos por ano, em duas séries: a dos decretos numerados em sequência e a dos decretos "E", de
 * efeito concreto, numerados a cada ano. A data é a do ato, que vem no título.
 */
public final class ExecutivoMs implements Fonte {

    public static final String FONTE_DECRETOS = "ms-legislacao";
    public static final String BASE = "https://aacpdappls.net.ms.gov.br/appls/legislacao/secoge/govato.nsf/";
    public static final String UF = "MS";
    static final int ANO_INICIAL = 2022;
    private static final String XML = "text/xml";

    /** Série de decretos: a visão da base, o prefixo do identificador e o rótulo do nome. */
    record Serie(String visao, String prefixo, String rotulo, boolean numeroPorAno) {
    }

    static final Serie NUMERADOS = new Serie("Decreto", "ms-dec-", "Decreto nº ", false);
    static final Serie DECRETOS_E = new Serie("DecretoE", "ms-dece-", "Decreto \"E\" nº ", true);
    static final List<Serie> SERIES = List.of(NUMERADOS, DECRETOS_E);

    /** Ano na visão sem expandir: a posição da linha e o total de decretos dele. */
    record Ano(int ano, String posicao, int total) {
    }

    private static final Pattern ENTRADA = Pattern.compile("(?s)<viewentry\\s([^>]*)>(.*?)</viewentry>");
    private static final Pattern COLUNA = Pattern.compile("(?s)<entrydata[^>]*\\sname=\"(\\w+)\"[^>]*>\\s*<(?:text|number)>(.*?)</(?:text|number)>");
    private static final Pattern ATRIBUTO = Pattern.compile("(\\w+)=\"([^\"]*)\"");
    /** "DECRETO Nº 16.814, DE 17 DE NOVEMBRO DE 2026." ou "DECRETO "E" Nº 93, DE 26 DE NOVEMBRO DE 2026." */
    private static final Pattern TITULO = Pattern.compile(
            "(?iu)^DECRETO\\s+(?:[\"“”]E[\"“”]\\s+)?N[ºo°]\\s*([\\d.]+)(-[A-Z])?\\s*,\\s*DE\\s+(\\d{1,2})[º°]?\\s+DE\\s+(\\p{L}+)\\s+DE\\s+(\\d{4})");
    private static final List<String> MESES = List.of("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro");

    @Override
    public String nome() {
        return "executivoms";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        for (Serie serie : SERIES) {
            // A visão sem expandir lista os anos, com a posição e o total de decretos de cada um.
            Coleta.Arquivo indice = coleta.obterOpcional(BASE + serie.visao() + "?ReadViewEntries&Count=200",
                    serie.visao() + "/anos.xml", XML, Politica.SEMPRE);
            if (indice == null || !Files.exists(Coleta.caminho(ctx, indice))) {
                continue;
            }
            for (Ano ano : anos(Texto.lerArquivo(Coleta.caminho(ctx, indice)))) {
                if (ano.ano() < ANO_INICIAL || ano.ano() > ctx.hoje().getYear() || coleta.orcamentoExaurido()) {
                    continue;
                }
                // Uma consulta por ano. O ano aberto renova todo dia. O total do ano faz parte da consulta: o ano fechado
                // que ganhar um decreto depois é coletado de novo.
                coleta.obterOpcional(url(serie, ano), caminho(serie, ano.ano()), XML, Politica.porAno(ano.ano(), ctx.hoje()));
            }
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        Map<String, Ato> porId = new LinkedHashMap<>();
        for (Serie serie : SERIES) {
            for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(serie, ano));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                for (Ato a : decretos(Texto.lerArquivo(Coleta.caminho(ctx, arq)), serie, arq)) {
                    porId.putIfAbsent(a.idFonte(), a);
                }
            }
        }
        List<Ato> atos = semRepetidoEntreSeries(new ArrayList<>(porId.values()));
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivoms: " + atos.size() + " decretos normalizados");
    }

    /**
     * A base tem decreto "E" lançado também na visão dos numerados, com o mesmo número, a mesma data e a mesma ementa
     * (o "Decreto nº 68", de 2026-09-25). Ele fica uma vez só, como decreto "E".
     */
    static List<Ato> semRepetidoEntreSeries(List<Ato> atos) {
        Set<String> decretosE = new HashSet<>();
        for (Ato a : atos) {
            if (a.idFonte().startsWith(DECRETOS_E.prefixo())) {
                decretosE.add(a.numero() + "|" + a.data() + "|" + a.ementa());
            }
        }
        List<Ato> lista = new ArrayList<>(atos);
        lista.removeIf(a -> a.idFonte().startsWith(NUMERADOS.prefixo()) && decretosE.contains(a.numero() + "|" + a.data() + "|" + a.ementa()));
        return lista;
    }

    /** Anos da visão sem expandir. A linha de total, sem ano, fica de fora. */
    static List<Ano> anos(String xml) {
        List<Ano> lista = new ArrayList<>();
        Matcher m = ENTRADA.matcher(xml);
        while (m.find()) {
            Map<String, String> atributos = atributos(m.group(1));
            Map<String, String> colunas = colunas(m.group(2));
            Integer ano = inteiro(colunas.get("wano"));
            Integer total = inteiro(atributos.get("children"));
            if (ano != null && total != null && atributos.get("position") != null) {
                lista.add(new Ano(ano, atributos.get("position"), total));
            }
        }
        return lista;
    }

    /** Decretos de um ano. A linha do ano e o título fora do padrão ficam de fora. */
    static List<Ato> decretos(String xml, Serie serie, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        Matcher m = ENTRADA.matcher(xml);
        while (m.find()) {
            String unid = atributos(m.group(1)).get("unid");
            Map<String, String> colunas = colunas(m.group(2));
            String titulo = colunas.get("wnumero");
            Matcher t = titulo == null ? null : TITULO.matcher(titulo);
            if (unid == null || t == null || !t.find()) {
                continue;
            }
            int mes = MESES.indexOf(t.group(4).toLowerCase(Locale.ROOT)) + 1;
            if (mes == 0) {
                continue;
            }
            String sufixo = t.group(2) == null ? "" : t.group(2).toUpperCase(Locale.ROOT);
            String numero = t.group(1).replace(".", "") + sufixo;
            String data = String.format("%s-%02d-%02d", t.group(5), mes, Integer.parseInt(t.group(3)));
            String id = serie.prefixo() + (serie.numeroPorAno() ? t.group(5) + "-" : "") + numero.toLowerCase(Locale.ROOT);
            String ementa = colunas.get("wementa");
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, BASE + serie.visao() + "/" + unid + "?OpenDocument", arq);
            lista.add(new Ato(UF, id, "DEC", numero, data, serie.rotulo() + t.group(1) + sufixo,
                    ementa == null ? null : Guarda.sanitizar(ementa), prov));
        }
        return lista;
    }

    private static Map<String, String> atributos(String texto) {
        Map<String, String> mapa = new LinkedHashMap<>();
        Matcher m = ATRIBUTO.matcher(texto);
        while (m.find()) {
            mapa.put(m.group(1), m.group(2));
        }
        return mapa;
    }

    private static Map<String, String> colunas(String texto) {
        Map<String, String> mapa = new LinkedHashMap<>();
        Matcher m = COLUNA.matcher(texto);
        while (m.find()) {
            mapa.put(m.group(1), Texto.vazioParaNulo(Texto.semEntidades(m.group(2))));
        }
        return mapa;
    }

    private static Integer inteiro(String texto) {
        try {
            return texto == null ? null : Integer.valueOf(texto.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** A linha do ano e os decretos dele: a consulta começa na posição do ano, expande só ele e pede o total mais um. */
    static String url(Serie serie, Ano ano) {
        return BASE + serie.visao() + "?ReadViewEntries&Start=" + ano.posicao() + "&Expand=" + ano.posicao() + "&Count=" + (ano.total() + 1);
    }

    private static String caminho(Serie serie, int ano) {
        return serie.visao() + "/" + ano + ".xml";
    }
}
