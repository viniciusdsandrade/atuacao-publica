package etl.fontes;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
 * Poder Executivo do Estado de Rondônia (ADR-0125): decretos numerados no Consulegis, o sistema de consulta à legislação
 * da Casa Civil. Uma página por ano traz a lista inteira, e o cache guarda só a tabela dela. A data é a do título. Os
 * decretos de pessoal ficam de fora, pela ementa.
 */
public final class ExecutivoRo implements Fonte {

    public static final String FONTE_DECRETOS = "ro-consulegis";
    public static final String SITE = "https://ditel.casacivil.ro.gov.br/cotel/Livros/";
    public static final String UF = "RO";
    static final int ANO_INICIAL = 2022;

    private static final Pattern LISTA = Pattern.compile("(?s)<table id=\"ContentPlaceHolder1_DataList1\".*?</table>");
    /** "1149 resultado(s) encontrado(s)", acima da lista. */
    private static final Pattern TOTAL = Pattern.compile("id=\"ContentPlaceHolder1_Label1\"[^>]*>\\s*(\\d+)\\s+resultado");
    /** A lista sem decreto traz o aviso "Não foi encontrado nenhum registro". */
    private static final String SEM_REGISTRO = "id=\"ContentPlaceHolder1_DataList1_lblEmptyData\"";
    private static final String ITEM = "<a id=\"ContentPlaceHolder1_DataList1_hlnk0_";
    private static final Pattern TITULO_DO_ITEM = Pattern.compile("(?s)^\\d+\" href=\"[^\"]*detalhes\\.aspx\\?coddoc=(\\d+)\"[^>]*>(.*?)</a>");
    private static final Pattern EMENTA_DO_ITEM = Pattern.compile("(?s)<span id=\"ContentPlaceHolder1_DataList1_ementadoc1_\\d+\"[^>]*>(.*?)</span>");
    /** "Decreto n. 32330, de 26-11-2026". O registro de teste da fonte vem sem "Decreto n." e fica de fora. */
    private static final Pattern TITULO = Pattern.compile("^Decreto n\\. ?(\\d[\\d.]*) ?, de (\\d{2})-(\\d{2})-(\\d{4})$");
    private static final Pattern TITULO_DA_PAGINA = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");
    private static final Pattern PONTUACAO = Pattern.compile("[^A-Z0-9]+");

    /** Quem o decreto de pessoal movimenta: o militar, o servidor, o candidato ou o membro de colegiado. */
    private static final String PESSOA = "(PRACAS?|OFICIAL|OFICIAIS|POLICIAL|POLICIAIS|MILITARES|SERVIDOR(A|ES|AS)?|CANDIDAT[OA]S?|MEMBROS?"
            + "|DELEGAD[OA]S?|PERIT[OA]S?|CADETES?|SOLDADOS?|INTEGRANTES?|REPRESENTANTES?|JULGADOR(ES)?)";
    /**
     * Decreto de pessoal, pela ementa sem acento e sem pontuação. A ementa da fonte não traz o nome da pessoa, e por isso
     * a regra é uma lista do que sai, e não do que entra (ADR-0125):
     * o ato que só existe para pessoa; o verbo que também serve a coisas, quando a pessoa vem logo depois; e as fórmulas
     * de cedência, avaliação de desempenho, vacância e nomeação.
     */
    private static final Pattern PESSOAL = Pattern.compile(
            "^(PROMOVE|NOMEIA|RECONDUZ|EXONERA|DEMITE|ABSOLVE|AGREGA|DISPENSA|NEGA)\\b"
                    + "|^(PRORROGA|CESSA|REVERTE|CEDE|DISPONIBILIZA|REFORMA|CONVOCA|DESIGNA|DESTITUI|AFASTA|INCLUI|EXCLUI|TRANSFERE|INDICA"
                    + "|ENQUADRA|DESENQUADRA|RETIFICA|CORRIGE|REFERENDA|DISPOE SOBRE (A |O )?(NOMEACAO|DISPONIBILIZACAO|INCLUSAO|ANULACAO))\\b"
                    + "( \\w+){0,7}? " + PESSOA + "\\b"
                    + "|^PRORROGA(CAO)? (EXCEPCIONALMENTE )?(A |AS )?(CEDENCIAS?|DISPONIBILIZAC(AO|OES)|CONVOCAC(AO|OES))\\b"
                    + "|^HOMOLOGA (A|O RESULTADO DAS) AVALIAC(AO|OES) DE DESEMPENHO\\b"
                    + "|^DECLARA (A PEDIDO )?A VACANCIA\\b"
                    + "|^(TORNA SEM EFEITO|ANULA) (A |AS )?NOMEAC(AO|OES)\\b");

    @Override
    public String nome() {
        return "executivoro";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        coletar(ctx, coleta, SITE);
    }

    /** O endereço do portal é parâmetro para o teste com servidor local. */
    static void coletar(Contexto ctx, Coleta coleta, String site) throws IOException, InterruptedException {
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            int anoDaLista = ano;
            // A página de um ano tem 2 MB, e mais da metade é o estado do formulário. O cache guarda só a tabela da lista.
            coleta.obterDerivado(url(site, ano), caminho(ano), "text/html", Politica.porAno(ano, ctx.hoje()),
                    (baixado, destino) -> recortar(anoDaLista, baixado, destino));
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    /**
     * Grava só a tabela da lista. A página de outro ano, sem a tabela ou com menos decretos que o total que ela anuncia
     * falha, e a cópia anterior fica. É o caso da página de recusa do portal. A lista vazia só troca a cópia que também não tem decreto: é a do ano que começa.
     */
    static void recortar(int ano, Path baixado, Path destino) throws IOException {
        String html = Texto.lerArquivo(baixado);
        Matcher lista = LISTA.matcher(html);
        if (!html.contains("listdecnum.aspx?ano=" + ano + "\"") || !lista.find()) {
            // O título diz o que veio no lugar: a recusa do portal é uma página "Request Rejected", com status 200.
            Matcher pagina = TITULO_DA_PAGINA.matcher(html);
            String titulo = pagina.find() ? texto(pagina.group(1)) : null;
            throw new IOException("lista de decretos de " + ano + " ausente; a página veio como \""
                    + (titulo == null ? "sem título" : titulo.substring(0, Math.min(80, titulo.length()))) + "\"");
        }
        String tabela = lista.group();
        int itens = itens(tabela);
        Matcher total = TOTAL.matcher(html);
        if (total.find()) {
            if (Integer.parseInt(total.group(1)) != itens) {
                throw new IOException("lista de decretos de " + ano + " incompleta: " + itens + " de " + total.group(1));
            }
        } else if (itens > 0 || !tabela.contains(SEM_REGISTRO)) {
            throw new IOException("lista de decretos de " + ano + " sem o total: a página do Consulegis mudou");
        }
        if (itens == 0 && Files.exists(destino) && itens(Texto.lerArquivo(destino)) > 0) {
            throw new IOException("lista de decretos de " + ano + " vazia no lugar de uma com decretos");
        }
        Files.createDirectories(destino.getParent());
        Path temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        try {
            try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(temporario))) {
                saida.write(tabela.getBytes(StandardCharsets.UTF_8));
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
        // A fonte repete o cadastro de alguns decretos, com o mesmo número e a mesma data, e a ordem deles na lista varia:
        // fica o de menor código.
        Map<String, Ato> porNumero = new LinkedHashMap<>();
        int lidos = 0;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            String tabela = Texto.lerArquivo(Coleta.caminho(ctx, arq));
            lidos += itens(tabela);
            for (Ato a : decretos(tabela, arq)) {
                porNumero.merge(a.numero() + " " + a.data(), a, (antes, novo) -> codigo(antes) <= codigo(novo) ? antes : novo);
            }
        }
        List<Ato> atos = new ArrayList<>(porNumero.values());
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivoro: " + atos.size() + " decretos normalizados, de " + lidos + " lidos; os de pessoal ficam de fora");
    }

    /** Registros da tabela, até os que o leitor não reconhece: é o número que a página anuncia. */
    static int itens(String tabela) {
        return tabela.split(Pattern.quote(ITEM), -1).length - 1;
    }

    /** Decretos da tabela. O título fora do formato, a data que não existe e o decreto de pessoal ficam de fora. */
    static List<Ato> decretos(String tabela, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        String[] blocos = tabela.split(Pattern.quote(ITEM), -1);
        for (int i = 1; i < blocos.length; i++) {
            Matcher item = TITULO_DO_ITEM.matcher(blocos[i]);
            String titulo = item.find() ? texto(item.group(2)) : null;
            Matcher t = titulo == null ? null : TITULO.matcher(titulo);
            if (t == null || !t.matches()) {
                continue;
            }
            LocalDate data;
            try {
                data = LocalDate.of(Integer.parseInt(t.group(4)), Integer.parseInt(t.group(3)), Integer.parseInt(t.group(2)));
            } catch (DateTimeException e) {
                continue;
            }
            Matcher resumo = EMENTA_DO_ITEM.matcher(blocos[i]);
            String ementa = resumo.find() ? texto(resumo.group(1)) : null;
            if (ementa != null && pessoal(ementa)) {
                continue;
            }
            String numero = Texto.digitos(t.group(1));
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, SITE + "detalhes.aspx?coddoc=" + item.group(1), arq);
            lista.add(new Ato(UF, "ro-consulegis-" + item.group(1), "DEC", numero, data.toString(),
                    "Decreto nº " + String.format(Locale.of("pt", "BR"), "%,d", Long.parseLong(numero)), Guarda.sanitizar(ementa), prov));
        }
        return lista;
    }

    /** Código do documento no Consulegis, o fim do identificador. */
    private static long codigo(Ato a) {
        return Long.parseLong(a.idFonte().substring(a.idFonte().lastIndexOf('-') + 1));
    }

    /** Decreto de pessoal, pela ementa. */
    static boolean pessoal(String ementa) {
        return PESSOAL.matcher(PONTUACAO.matcher(Texto.normalizarNome(ementa)).replaceAll(" ").strip()).find();
    }

    /** Texto da marcação: sem etiquetas e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }

    static String url(String site, int ano) {
        return site + "listdecnum.aspx?ano=" + ano;
    }

    private static String caminho(int ano) {
        return "decretos/" + ano + ".html.gz";
    }
}
