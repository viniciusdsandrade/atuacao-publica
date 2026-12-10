package etl.fontes;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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
import etl.Http;
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;

/**
 * Poder Executivo do Estado do Tocantins (ADR-0126): decretos numerados no Acervo Digital de Decretos, da Casa Civil.
 * A pesquisa por período devolve a lista de um ano inteiro. Ela é um formulário com estado na sessão: a coleta abre a
 * página, como um navegador, e pesquisa ano a ano na mesma sessão. O cache guarda só a lista.
 * A série começa em 2023: os decretos de 2022 não trazem a assinatura do governador que o site tem naquele período.
 */
public final class ExecutivoTo implements Fonte {

    public static final String FONTE_DECRETOS = "to-acervo-decretos";
    public static final String SITE = "https://servicos.casacivil.to.gov.br/decretos/";
    public static final String UF = "TO";
    static final int ANO_INICIAL = 2023;
    /** Com menos decretos que isso, o ano não serve de referência para conferir os números dos anos vizinhos. */
    static final int MINIMO_PARA_CONFERIR = 20;

    private static final String DATA_INICIAL = "formulario:tabFiltro:dataInicial_input";
    private static final String DATA_FINAL = "formulario:tabFiltro:dataFinal_input";
    private static final Pattern FORMULARIO = Pattern.compile("(?s)<form id=\"formulario\".*?</form>");
    private static final Pattern ESTADO = Pattern.compile("name=\"javax\\.faces\\.ViewState\"[^>]*value=\"([^\"]*)\"");
    /** O nome do botão é gerado pela página e muda com ela ("formulario:tabFiltro:j_idt41"). */
    private static final Pattern BOTAO = Pattern.compile("<input[^>]*type=\"submit\"[^>]*name=\"([^\"]+)\"");

    private static final Pattern LISTA = Pattern.compile("(?s)<form id=\"listaDecretos\".*?</form>");
    /** Os campos ocultos da lista trazem o estado da sessão, que muda a cada resposta. */
    private static final Pattern OCULTO = Pattern.compile("<input type=\"hidden\"[^>]*>\\s*");
    /** "182 decretos encontrados!", acima da lista. */
    private static final Pattern TOTAL = Pattern.compile("(\\d+) decretos? encontrados?!");
    private static final String SEM_DECRETO = "Nem um decreto encontrado!";
    private static final String ITEM = "<a href=\"/decretos/decreto/";
    private static final Pattern DADOS_DO_ITEM = Pattern.compile("(?s)^(\\d+)\"[^>]*>(.*?)</a>(.*?)</div>");
    /** "Decreto Nº 7.282, de 02/12/2026". */
    private static final Pattern TITULO = Pattern.compile("^Decreto N[ºo°] ?(\\d[\\d.]*) ?, de (\\d{2})/(\\d{2})/(\\d{4})$");
    private static final Pattern DE_PESSOA = Pattern.compile(
            "^(NOMEIA|EXONERA|DEMITE|REINTEGRA|RELEVA A PENALIDADE|CASSA A APOSENTADORIA|CONCEDE PENSAO)\\b");
    private static final Pattern TITULO_DA_PAGINA = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern MARCACAO = Pattern.compile("<[^>]+>");

    @Override
    public String nome() {
        return "executivoto";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        coletar(ctx, coleta, SITE);
    }

    /** O endereço do acervo é parâmetro para o teste com servidor local. */
    static void coletar(Contexto ctx, Coleta coleta, String site) throws IOException, InterruptedException {
        // O estado do formulário fica na sessão do servidor: o cookie da primeira página vale para as pesquisas.
        ctx.http().manterSessao(URI.create(site).getHost());
        // A página com o formulário da próxima pesquisa, e o motivo para não pesquisar mais nesta coleta.
        String pagina = null;
        String semFormulario = null;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            Politica politica = Politica.porAno(ano, ctx.hoje());
            String caminho = caminho(ano);
            boolean pede = !coleta.emCacheValido(site, caminho, politica) && !coleta.orcamentoExaurido();
            Map<String, String> campos = Map.of();
            if (pede) {
                if (pagina == null && semFormulario == null) {
                    try {
                        pagina = abrir(ctx, site);
                    } catch (IOException e) {
                        semFormulario = e.getMessage();
                    }
                }
                campos = pagina == null ? null : campos(pagina, ano);
                if (campos == null) {
                    // Sem o formulário não há pesquisa, e a coleta não insiste: vale a cópia do ano, e a fonte fica parcial.
                    if (semFormulario == null) {
                        semFormulario = "a página veio como \"" + titulo(pagina) + "\"";
                    }
                    coleta.falhaParcial("decretos", "sem o formulário de pesquisa: " + semFormulario);
                    continue;
                }
            }
            int anoDaLista = ano;
            String[] resposta = new String[1];
            coleta.obterFormularioDerivado(site, campos, caminho, "text/html", politica, (baixado, destino) -> {
                // A resposta traz o formulário com o estado seguinte: a próxima pesquisa parte dela, como no navegador.
                resposta[0] = Texto.lerArquivo(baixado);
                recortar(anoDaLista, resposta[0], destino);
            });
            if (pede) {
                pagina = resposta[0];
                if (pagina == null) {
                    semFormulario = "a pesquisa de " + ano + " não teve resposta";
                }
            }
        }
        coleta.periodo(new Meta.Periodo(LocalDate.of(ANO_INICIAL, 1, 1), ctx.hoje()));
    }

    private static String abrir(Contexto ctx, String site) throws IOException, InterruptedException {
        Http.Resposta resposta = ctx.http().get(site, "text/html");
        if (!resposta.ok()) {
            throw new IOException("HTTP " + resposta.status() + " em " + site);
        }
        return new String(resposta.corpo(), StandardCharsets.UTF_8);
    }

    /** Campos da pesquisa por período, com o estado e o botão que a página traz. Null quando a página não tem o formulário. */
    static Map<String, String> campos(String pagina, int ano) {
        Matcher formulario = FORMULARIO.matcher(pagina);
        if (!formulario.find() || !formulario.group().contains("name=\"" + DATA_INICIAL + "\"")
                || !formulario.group().contains("name=\"" + DATA_FINAL + "\"")) {
            return null;
        }
        Matcher estado = ESTADO.matcher(formulario.group());
        // O formulário tem dois botões "Buscar": o da pesquisa por número e, depois dele, o da pesquisa por conteúdo e período.
        String botao = null;
        Matcher botoes = BOTAO.matcher(formulario.group());
        while (botoes.find()) {
            botao = botoes.group(1);
        }
        if (!estado.find() || botao == null) {
            return null;
        }
        Map<String, String> campos = new LinkedHashMap<>();
        campos.put("formulario", "formulario");
        campos.put("formulario:tabFiltro:numero", "");
        campos.put("formulario:tabFiltro:conteudo", "");
        campos.put(DATA_INICIAL, "01/01/" + ano);
        campos.put(DATA_FINAL, "31/12/" + ano);
        campos.put(botao, "Buscar");
        campos.put("formulario:tabFiltro_activeIndex", "1");
        campos.put("javax.faces.ViewState", estado.group(1));
        return campos;
    }

    /**
     * Grava só a lista, sem o estado da sessão. A página sem a lista, com menos decretos que o total que ela anuncia ou
     * com decreto de outro ano falha, e a cópia anterior fica: à pesquisa com o estado que não vale, o acervo responde
     * 200, com a página de erro dele. A lista vazia só troca a cópia que também não tem decreto: é a do ano que começa.
     */
    static void recortar(int ano, String html, Path destino) throws IOException {
        Matcher lista = LISTA.matcher(html);
        String bloco = lista.find() ? OCULTO.matcher(lista.group()).replaceAll("") : null;
        Matcher total = bloco == null ? null : TOTAL.matcher(bloco);
        boolean comTotal = total != null && total.find();
        if (bloco == null || !comTotal && !bloco.contains(SEM_DECRETO)) {
            throw new IOException("lista de decretos de " + ano + " ausente; a página veio como \"" + titulo(html) + "\"");
        }
        int itens = itens(bloco);
        int anunciados = comTotal ? Integer.parseInt(total.group(1)) : 0;
        if (anunciados != itens) {
            throw new IOException("lista de decretos de " + ano + " incompleta: " + itens + " de " + anunciados);
        }
        for (Ato a : decretos(bloco, null)) {
            if (!a.data().startsWith(ano + "-")) {
                throw new IOException("lista de decretos de " + ano + " com decreto de outro ano: o nº " + a.numero() + ", de " + a.data());
            }
        }
        if (itens == 0 && Files.exists(destino) && itens(Texto.lerArquivo(destino)) > 0) {
            throw new IOException("lista de decretos de " + ano + " vazia no lugar de uma com decretos");
        }
        Files.createDirectories(destino.getParent());
        Path temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        try {
            try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(temporario))) {
                saida.write(bloco.getBytes(StandardCharsets.UTF_8));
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
        int lidos = 0;
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), caminho(ano));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            String bloco = Texto.lerArquivo(Coleta.caminho(ctx, arq));
            lidos += itens(bloco);
            for (Ato a : decretos(bloco, arq)) {
                porId.putIfAbsent(a.idFonte(), a);
            }
        }
        List<Ato> atos = comNumeroDoAno(new ArrayList<>(porId.values()));
        int deOutroAno = porId.size() - atos.size();
        atos.removeIf(a -> dePessoa(a.ementa()));
        int dePessoa = porId.size() - deOutroAno - atos.size();
        atos.removeIf(a -> a.data().compareTo(ANO_INICIAL + "-01-01") < 0 || a.data().compareTo(ctx.hoje().toString()) > 0);
        atos.sort(Comparator.comparing(Ato::data).reversed().thenComparing(Ato::idFonte));
        Json.gravar(saida.resolve("atos.json"), Json.SAIDA.valueToTree(atos));
        Json.gravar(saida.resolve("despesas.json"), Json.SAIDA.createArrayNode());
        Json.gravar(saida.resolve("compromissos.json"), Json.SAIDA.createArrayNode());
        System.out.println("executivoto: " + atos.size() + " decretos normalizados, de " + lidos + " lidos; " + deOutroAno
                + " com número de outro ano e " + dePessoa + " sobre uma pessoa ficam de fora");
    }

    /** Registros da lista, até os que o leitor não reconhece: é o número que a página anuncia. */
    static int itens(String bloco) {
        return bloco.split(Pattern.quote(ITEM), -1).length - 1;
    }

    /** Decretos da lista. O título fora do formato e a data que não existe ficam de fora. */
    static List<Ato> decretos(String bloco, Coleta.Arquivo arq) {
        List<Ato> lista = new ArrayList<>();
        String[] blocos = bloco.split(Pattern.quote(ITEM), -1);
        for (int i = 1; i < blocos.length; i++) {
            Matcher item = DADOS_DO_ITEM.matcher(blocos[i]);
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
            String numero = Texto.digitos(t.group(1));
            // O endereço da página do decreto leva o número dele, sem o ponto.
            Prov prov = arq == null ? null : Prov.de(FONTE_DECRETOS, SITE + "decreto/" + item.group(1), arq);
            lista.add(new Ato(UF, FONTE_DECRETOS + "-" + item.group(1), "DEC", numero, data.toString(),
                    "Decreto nº " + String.format(Locale.of("pt", "BR"), "%,d", Long.parseLong(numero)),
                    Guarda.sanitizar(texto(item.group(3))), prov));
        }
        return lista;
    }

    /**
     * A numeração do Tocantins é uma só e cresce com o tempo: o decreto de um ano não tem número menor que os do ano
     * anterior, nem maior que os do ano seguinte. O acervo repete um decreto com o número digitado errado, e esse registro
     * fica de fora (ADR-0126). A referência é a mediana do ano vizinho, que um registro errado não desloca.
     */
    static List<Ato> comNumeroDoAno(List<Ato> atos) {
        Map<Integer, List<Long>> numeros = new HashMap<>();
        for (Ato a : atos) {
            numeros.computeIfAbsent(ano(a), k -> new ArrayList<>()).add(Long.parseLong(a.numero()));
        }
        Map<Integer, Long> mediana = new HashMap<>();
        numeros.forEach((ano, doAno) -> {
            if (doAno.size() >= MINIMO_PARA_CONFERIR) {
                Collections.sort(doAno);
                mediana.put(ano, doAno.get(doAno.size() / 2));
            }
        });
        List<Ato> certos = new ArrayList<>();
        for (Ato a : atos) {
            long numero = Long.parseLong(a.numero());
            Long anterior = mediana.get(ano(a) - 1);
            Long seguinte = mediana.get(ano(a) + 1);
            if ((anterior == null || numero >= anterior) && (seguinte == null || numero <= seguinte)) {
                certos.add(a);
            }
        }
        return certos;
    }

    private static int ano(Ato a) {
        return Integer.parseInt(a.data().substring(0, 4));
    }

    /** Decreto sobre uma pessoa, e não uma regra, pela ementa. A série quase não tem: são atos do Diário Oficial. */
    static boolean dePessoa(String ementa) {
        return ementa != null && DE_PESSOA.matcher(Texto.normalizarNome(ementa)).find();
    }

    /** Título da página, para dizer o que veio no lugar da pedida. */
    private static String titulo(String html) {
        Matcher pagina = TITULO_DA_PAGINA.matcher(html);
        String titulo = pagina.find() ? texto(pagina.group(1)) : null;
        return titulo == null ? "sem título" : titulo.substring(0, Math.min(80, titulo.length()));
    }

    /** Texto da marcação: sem etiquetas e sem entidades, numa linha. Vazio, null. */
    private static String texto(String html) {
        return Texto.semEntidades(MARCACAO.matcher(html).replaceAll(" "));
    }

    private static String caminho(int ano) {
        return "decretos/" + ano + ".html.gz";
    }
}
