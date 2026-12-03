package etl.fontes;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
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
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;

/**
 * Poder Executivo do Estado do Paraná (ADR-0108): decretos no Sistema Estadual de Legislação, pela lista de um ano
 * fechado ou de um mês do ano aberto. A série é uma só, e 70% dela são decretos de pessoal, com nome e às vezes RG de
 * servidor: eles saem já na coleta, e o cache guarda só os decretos que entram. A data é a do ato, que vem na epígrafe.
 */
public final class ExecutivoPr implements Fonte {

    public static final String FONTE_DECRETOS = "pr-legislacao";
    public static final String SITE = "https://www.legislacao.pr.gov.br/legislacao/";
    public static final String UF = "PR";
    static final int ANO_INICIAL = 2022;
    /** Valor do filtro de mês para o ano inteiro. */
    static final int ANO_INTEIRO = 13;
    /** O portal bloqueia por um tempo quem faz muitas consultas seguidas ("Acesso temporariamente bloqueado"). */
    private static final Duration INTERVALO = Duration.ofSeconds(15);

    /** Marca da página de lista, com ou sem registros. */
    private static final String MARCA = "globalAjaxDivName";
    private static final Pattern ANUNCIADOS = Pattern.compile("(\\d+) registro\\(s\\) listado\\(s\\)");
    private static final Pattern LINHA = Pattern.compile("(?s)<tr class=\"list_cor_[a-z]+\".*?</tr>");
    private static final Pattern CAMPOS = Pattern.compile(
            "(?s)<div id=\"(\\d+)_epigrafeAto\">(.*?)</div>.*?<div id=\"\\d+_descricaoItemAto\">(.*?)</div>");
    /** "Decreto 15959 - 1 de Dezembro de 2026". */
    private static final Pattern EPIGRAFE = Pattern.compile(
            "(?iu)^Decreto\\s+([\\d.]+)\\s*-\\s*(\\d{1,2})[ºo°]?\\s+de\\s+(\\p{L}+)\\s+(?:de\\s+)?(\\d{4})\\b");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");
    private static final List<String> MESES = List.of("JANEIRO", "FEVEREIRO", "MARCO", "ABRIL", "MAIO", "JUNHO", "JULHO", "AGOSTO",
            "SETEMBRO", "OUTUBRO", "NOVEMBRO", "DEZEMBRO");

    /**
     * Primeira palavra da súmula do decreto que entra, sem acento. A lista é fechada: a súmula que começa de outro jeito
     * (nomeação, promoção, cumprimento de decisão judicial, "torna sem efeito") é de pessoal ou não dá para saber.
     */
    private static final Set<String> COMECOS = Set.of("ABRE", "ABERTO", "ACRESCE", "ACRESCENTA", "ADOTA", "ALTERA", "ALTERACAO", "AMPLIA",
            "APROVA", "APROVACAO", "ATIVA", "ATRIBUI", "ATUALIZA", "AUTORIZA", "CANCELA", "CONSOLIDA", "CONSTITUI", "CONVALIDA", "CONVOCA",
            "CORRIGE", "CREDENCIA", "CREDITO", "CRIA", "CRIACAO", "CRIADO", "DA", "DECLARA", "DECLARACAO", "DECRETA", "DEFINE", "DELEGA",
            "DELEGACAO", "DENOMINA", "DETERMINA", "DISCIPLINA", "DISPOE", "DIVULGA", "EFETUA", "EFETUADA", "EFETUADO", "ESTABELECE", "EXCLUI",
            "EXTINGUE", "FICA", "FIXA", "HOMOLOGA", "INCLUI", "INCORPORA", "INSTITUI", "INTERNALIZA", "INTRODUZ", "MUNICIPALIZA", "POSSIBILITA",
            "PROMOVE", "PRORROGA", "PUBLICA", "QUALIFICA", "RATIFICA", "REABRE", "REAJUSTA", "REARTICULA", "RECONHECE", "RECREDENCIA",
            "RECREDENCIAMENTO", "REDUCAO", "REDUZ", "REESTRUTURA", "REGULAMENTA", "REGULAMENTO", "REMANEJA", "REORGANIZA", "REVOGA", "REVOGACAO",
            "SUSPENDE", "TRANSFORMA", "TRANSFORMACAO", "TRANSPOSICAO", "VEDA");
    /** Súmula de decreto de pessoal com começo da lista: "Declara a perda do cargo", "Promove, por antiguidade", "Transforma cargo e nomeia". */
    private static final Pattern PESSOAL = Pattern.compile("NOME(IA|AC|AD|OU)|EXONERA|DESIGNA|DEMISS|DEMIT|INVESTIDURA|APOSENTAD|RESERVA REMUNERADA|PERDA D[OA] |"
            + "RESPECTIVOS? TITULAR|\\bRG\\b|DATA DE PROMOCAO|DATA E PROMOCAO|PROGRESSAO (PARA|FUNCIONAL)|PROGRESSAO E DA PROMOCAO|"
            + "CESSAO DE (MILITAR|SERVIDOR)|^REVOGA (A )?(TRANSFERENCIA|ALTERACAO DE DENOMINACAO)|^ALTERACAO DE (MEMBRO|REPRESENTANTE)|"
            + "^FICA ANULADA|^PROMOVE\\b(?! ALTERAC)");

    @Override
    public String nome() {
        return "executivopr";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        ctx.http().respeitar(java.net.URI.create(SITE).getHost(), INTERVALO);
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            if (Politica.porAno(ano, ctx.hoje()) == Politica.SE_AUSENTE) {
                coleta.obterDerivado(url(ano, ANO_INTEIRO), caminho(ano, ANO_INTEIRO), "text/html", Politica.SE_AUSENTE, ExecutivoPr::recortar);
                continue;
            }
            int ultimo = ano == ctx.hoje().getYear() ? ctx.hoje().getMonthValue() : 12;
            for (int mes = 1; mes <= ultimo; mes++) {
                // Os dois meses mais recentes renovam todo dia. Nos outros, o que muda é a republicação, e basta o rodízio.
                boolean recente = !YearMonth.of(ano, mes).isBefore(YearMonth.from(ctx.hoje()).minusMonths(1));
                coleta.obterDerivado(url(ano, mes), caminho(ano, mes), "text/html", recente ? Politica.SEMPRE : Politica.SEMANAL,
                        ExecutivoPr::recortar);
            }
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    /**
     * Grava só as linhas dos decretos que entram, depois do total anunciado pela página. Página que não é a lista, ou com
     * menos linhas que o total, faz a derivação falhar, e a cópia anterior fica.
     */
    static void recortar(Path baixado, Path destino) throws IOException {
        String html = Texto.lerArquivo(baixado);
        Matcher anunciados = ANUNCIADOS.matcher(html);
        int total = anunciados.find() ? Integer.parseInt(anunciados.group(1)) : 0;
        StringBuilder guardadas = new StringBuilder("<!-- ").append(total).append(" -->\n");
        int linhas = 0;
        Matcher linha = LINHA.matcher(html);
        while (linha.find()) {
            linhas++;
            Matcher c = CAMPOS.matcher(linha.group());
            if (c.find() && entra(texto(c.group(3)))) {
                guardadas.append(linha.group()).append('\n');
            }
        }
        if (!html.contains(MARCA) || linhas != total) {
            throw new IOException("lista de decretos do Paraná fora do padrão: " + linhas + " linhas, " + total + " anunciadas");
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

    /** Decreto geral, pela súmula. Sem súmula, fica de fora. */
    static boolean entra(String sumula) {
        String normalizada = Texto.normalizarNome(sumula);
        if (normalizada == null || normalizada.isEmpty()) {
            return false;
        }
        String primeira = normalizada.split(" ", 2)[0].replaceAll("[^A-Z]", "");
        return COMECOS.contains(primeira) && !PESSOAL.matcher(normalizada).find();
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path saida = ctx.normalizado().resolve(nome());
        Files.createDirectories(saida);
        Map<String, Ato> porId = new LinkedHashMap<>();
        int anunciados = 0;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            for (Coleta.Arquivo arq : arquivos(ctx, ano)) {
                String html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
                anunciados += Integer.parseInt(Texto.digitos(html.lines().findFirst().orElse("0")));
                for (Ato a : decretos(html, arq)) {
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
        System.out.println("executivopr: " + atos.size() + " decretos normalizados, de " + anunciados + " listados; os de pessoal ficam de fora");
    }

    /** A lista do ano inteiro, quando já foi coletada. Senão, as dos meses. */
    private List<Coleta.Arquivo> arquivos(Contexto ctx, int ano) {
        List<Coleta.Arquivo> lista = new ArrayList<>();
        for (int mes = ANO_INTEIRO; mes >= 1; mes--) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano, mes));
            if (arq != null && Files.exists(Coleta.caminho(ctx, arq))) {
                lista.add(arq);
                if (mes == ANO_INTEIRO) {
                    break;
                }
            }
        }
        return lista;
    }

    /** Decretos das linhas guardadas. O número recomeça a cada governo: o identificador é o do ato no sistema. Epígrafe fora do padrão fica de fora. */
    static List<Ato> decretos(String html, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        Matcher linha = LINHA.matcher(html);
        while (linha.find()) {
            Matcher c = CAMPOS.matcher(linha.group());
            if (!c.find()) {
                continue;
            }
            String epigrafe = texto(c.group(2));
            Matcher e = epigrafe == null ? null : EPIGRAFE.matcher(epigrafe);
            String data = e != null && e.find() ? data(e.group(4), e.group(3), e.group(2)) : null;
            if (data == null) {
                continue;
            }
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, SITE + "pesquisarAto.do?action=exibir&codAto=" + c.group(1), arq);
            String numero = Texto.digitos(e.group(1));
            lista.add(new Ato(UF, "pr-legislacao-" + c.group(1), "DEC", numero, data,
                    "Decreto nº " + String.format(java.util.Locale.of("pt", "BR"), "%,d", Long.parseLong(numero)),
                    Guarda.sanitizar(texto(c.group(3))), prov));
        }
        return lista;
    }

    private static String data(String ano, String mes, String dia) {
        int m = MESES.indexOf(Texto.normalizarNome(mes)) + 1;
        try {
            return m == 0 ? null : LocalDate.of(Integer.parseInt(ano), m, Integer.parseInt(dia)).toString();
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Texto da célula: sem marcação e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }

    static String url(int ano, int mes) {
        return SITE + "listarAtosAno.do?action=listarAtos&anoAto=" + ano + "&mesAto=" + mes
                + "&isPaginado=false&codTipoAto=11&codTipoAtoSelecionado=11&codOrgaoUnidade=1100&codOrgaoUnidadeSelecionado=1100&site=1";
    }

    private static String caminho(int ano, int mes) {
        return "decretos/" + ano + "/" + (mes == ANO_INTEIRO ? "ano" : mes) + ".html.gz";
    }
}
