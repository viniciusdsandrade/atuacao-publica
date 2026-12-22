package etl.fontes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Registros;
import etl.Registros.Autor;
import etl.Registros.Autoria;
import etl.Registros.DadosDaVotacao;
import etl.Registros.Despesa;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.Materia;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Pessoa;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Registros.Voto;
import etl.Texto;

/**
 * Adaptador da Assembleia Legislativa do Estado do Rio Grande do Sul (ALRS) (ADR-0019).
 * Coleta os 55 deputados estaduais em exercício na 56ª legislatura (2023–2027),
 * dados de mandato, fotografias oficiais em alta resolução e links institucionais.
 */
public final class Alrs implements Fonte {

    public static final String FONTE_DEPUTADOS = "alrs-deputados";
    public static final String FONTE_DETALHES = "alrs-deputados-detalhes";
    public static final String FONTE_PORTAL = "alrs-portal";
    public static final String FONTE_VOTOS = "alrs-votos-plenario";
    public static final String FONTE_PROPOSICOES = "alrs-proposicoes";
    public static final String FONTE_GASTOS = "alrs-gastos";

    public static final String URL_GASTOS = "https://transparencia.al.rs.gov.br/parlamentares/gastos/pesquisa";
    static final int PRIMEIRO_ANO_GASTOS = 2022;
    private static final String SEM_OCORRENCIAS = "Não foram encontradas ocorrências";
    static final int PRIMEIRO_ANO_PROPOSICOES = 2022;
    private static final Pattern PROPONENTE = Pattern.compile("Deputado\\(a\\) (.+?)(?: \\+ (\\d+) Deputado\\(s\\))?");
    private static final Pattern LINHA_DA_TABELA = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.DOTALL);
    private static final Pattern CELULA = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL);
    private static final Pattern LINK_DA_PROPOSICAO = Pattern.compile(
            "href=\"(/proposicao/([A-Za-z]+)/([0-9]+)/([0-9]{4})/([^\"/]+))\"");
    /** Categoria e valor do bloco de despesas do mês: o texto aparece também na versão larga, sem o ":" no fim. */
    private static final Pattern CATEGORIA_E_VALOR = Pattern.compile(
            "responsive-value[^>]*>\\s*([^<]+?):\\s*</span><br>\\s*<span[^>]*responsive-value[^>]*>\\s*-\\s*R\\$\\s*([0-9.]+,[0-9]{2})\\s*</span>");

    public static final String URL_VOTOS = "https://transparencia.al.rs.gov.br/parlamentares/votos-plenario/pesquisa";
    static final int PRIMEIRO_ANO_VOTOS = 2022;
    /** Cada voto da página é um JSON no atributo data-item, com as entidades HTML do atributo. */
    private static final Pattern ITEM_DE_VOTO = Pattern.compile("data-item='([^']*)'");

    public static final String SITE = "https://ww4.al.rs.gov.br";
    public static final String API_DEPUTADOS = "https://ww4.al.rs.gov.br:5000/listarDestaqueDeputados";
    public static final String UF = "RS";

    public static final LocalDate INICIO_LEG_56 = LocalDate.of(2023, 2, 1);
    public static final LocalDate FIM_LEG_56 = LocalDate.of(2027, 1, 31);
    public static final int LEGISLATURA_56 = 56;

    public static final Pattern DRUPAL_SETTINGS_PATTERN = Pattern.compile(
            "data-drupal-selector=\"drupal-settings-json\">\\s*(\\{.*?\\})\\s*</script>", Pattern.DOTALL);

    private static final Set<String> PREPOSICOES = Set.of("de", "da", "do", "das", "dos", "del", "e");

    @Override
    public String nome() {
        return "alrs";
    }

    public record DeputadoBruto(String id, String nome, String partido, String fotoUrl) {
    }

    private static HistoricoDeputados.Snapshot paraSnapshot(DeputadoBruto d) {
        return HistoricoDeputados.Snapshot.de(d.id(), d.nome(), d.partido(), d.fotoUrl(), null, null);
    }

    private Prov provDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "deputados.json");
        return arq != null ? Prov.de(FONTE_DEPUTADOS, API_DEPUTADOS, arq) : null;
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        System.out.println("alrs: coleta iniciada");
        HistoricoDeputados.registrar(ctx, nome(), extrairDeputados(ctx), provDeputados(ctx), Alrs::paraSnapshot);
        // Todo dia: quem sai do cargo some dos gastos e dos votos do portal, e a coleta precisa saber logo (ADR-0114).
        coleta.obter(API_DEPUTADOS, "deputados.json", "application/json", Politica.SEMPRE);

        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, coleta, nome(), extrairDeputados(ctx), provDeputados(ctx), Alrs::paraSnapshot);
        for (HistoricoDeputados.Entrada ent : entradas) {
            Politica pol = ent.emExercicio() ? Politica.SEMANAL : Politica.SE_AUSENTE;
            String urlPerfil = SITE + "/deputados/" + ent.id();
            coleta.obterOuVazio(urlPerfil, "perfis/" + ent.id() + ".html", "text/html", pol);
            String urlComissoes = SITE + "/deputados/" + ent.id() + "/comissoes";
            coleta.obterOuVazio(urlComissoes, "comissoes/" + ent.id() + ".html", "text/html", pol);
        }

        // Votos em plenário: uma página por deputado e ano no portal da transparência, pelo mesmo id do perfil.
        for (HistoricoDeputados.Entrada ent : entradas) {
            for (int ano = PRIMEIRO_ANO_VOTOS; ano <= ctx.hoje().getYear(); ano++) {
                Politica pol = ent.emExercicio() ? Politica.porAnoSemanal(ano, ctx.hoje()) : Politica.SE_AUSENTE;
                coleta.obterSemPerder(urlVotos(ent.id(), ano), arquivoDeVotos(ent.id(), ano), "text/html", pol, Alrs::semOcorrencias);
            }
        }

        // Proposições (uma página por deputado, com todas as da legislatura) e gastos da cota (uma página por deputado
        // e mês, no portal da transparência). Os deputados em paralelo, no limite de concorrência do cliente HTTP.
        List<String> ids = new ArrayList<>();
        Set<String> idsEmExercicio = new HashSet<>();
        for (HistoricoDeputados.Entrada ent : entradas) {
            ids.add(ent.id());
            if (ent.emExercicio()) {
                idsEmExercicio.add(ent.id());
            }
        }
        for (String falha : Camara.paraCadaDeputado(ids, id -> coletarAtuacao(ctx, coleta, id, idsEmExercicio.contains(id)))) {
            coleta.falhaParcial("atuacao", falha);
        }
        // A página da matéria abre pelo tipo, número e ano, os mesmos do voto. Autor e ementa não mudam: uma consulta por matéria (ADR-0163).
        for (String materia : materiasVotadas(ctx, ids)) {
            if (coleta.orcamentoExaurido()) {
                break;
            }
            coleta.obterDerivado(urlDaMateria(materia), arquivoDaMateria(materia), "text/html", Politica.SE_AUSENTE, Alrs::derivarMateria);
        }
    }

    /** As matérias dos votos em cache, como "PL 321/2025", da mais nova para a mais velha. */
    private List<String> materiasVotadas(Contexto ctx, List<String> ids) {
        Map<String, String> ultimaVotacao = new HashMap<>();
        for (String id : ids) {
            for (Voto voto : votosDoDeputado(ctx, id)) {
                ultimaVotacao.merge(voto.proposicao(), voto.data(), (a, b) -> a.compareTo(b) >= 0 ? a : b);
            }
        }
        List<String> materias = new ArrayList<>(ultimaVotacao.keySet());
        materias.sort(Comparator.comparing((String m) -> ultimaVotacao.get(m)).reversed().thenComparing(m -> m));
        return materias;
    }

    static String urlDaMateria(String materia) {
        return SITE + "/proposicao/" + materia.replace(' ', '/');
    }

    private static String arquivoDaMateria(String materia) {
        return "materias/" + materia.replaceAll("[^A-Za-z0-9]+", "-") + ".json";
    }

    /** Da página de 150 KB ficam o id, o proponente e a ementa. A página de matéria que não existe responde 200, sem os dados. */
    private static void derivarMateria(Path baixado, Path destino) throws IOException {
        MateriaDaPagina materia = materiaDaPagina(Texto.lerArquivo(baixado));
        if (materia == null) {
            throw new IOException("a página não traz a matéria");
        }
        Json.gravar(destino, materia);
    }

    record MateriaDaPagina(String id, String proponente, String ementa) {
    }

    static MateriaDaPagina materiaDaPagina(String html) {
        Matcher m = DRUPAL_SETTINGS_PATTERN.matcher(html);
        if (!m.find()) {
            return null;
        }
        JsonNode pagina = Json.FONTE.readTree(m.group(1));
        JsonNode dados = pagina.path("#proposicao").path("dados");
        String id = Json.texto(pagina, "proposicaoId");
        return id == null || !dados.isObject() ? null
                : new MateriaDaPagina(id, Json.texto(dados, "proponente"), Guarda.semCpf(Json.texto(dados, "ementa")));
    }

    /** Matéria e autoria de cada votação, pelas páginas em cache. A que ainda não veio fica sem as duas. */
    private static List<DadosDaVotacao> dadosDasVotacoes(Contexto ctx, Map<String, String> materiaPorVotacao, AutoriaPorNome autores) {
        List<DadosDaVotacao> dados = new ArrayList<>();
        materiaPorVotacao.forEach((votacao, materia) -> {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alrs", arquivoDaMateria(materia));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                return;
            }
            MateriaDaPagina pagina = Json.ler(Coleta.caminho(ctx, arq), MateriaDaPagina.class);
            Prov prov = Prov.de(FONTE_PROPOSICOES, arq.url(), arq);
            dados.add(new DadosDaVotacao(votacao, Materia.de(pagina.id(), pagina.ementa(), prov), autoria(pagina.proponente(), autores, prov)));
        });
        return dados;
    }

    /** "Deputado(a) Fulano + 18 Deputado(s)": a fonte dá o nome do primeiro e conta os demais. */
    static Autoria autoria(String proponente, AutoriaPorNome autores, Prov prov) {
        if (proponente == null) {
            return null;
        }
        Matcher m = PROPONENTE.matcher(proponente.strip());
        if (!m.matches()) {
            return Autoria.de(List.of(new Autor(proponente, null)), 0, prov);
        }
        String id = autores.id(m.group(1));
        List<Autor> lista = new ArrayList<>(List.of(new Autor(m.group(1), id == null ? null : "alrs:" + id)));
        if (m.group(2) != null) {
            lista.add(new Autor(m.group(2).equals("1") ? "mais 1 deputado(a)" : "mais " + m.group(2) + " deputados(as)", null));
        }
        return Autoria.de(lista, 0, prov);
    }

    private static void coletarAtuacao(Contexto ctx, Coleta coleta, String id, boolean emExercicio) throws Exception {
        coleta.obterOpcional(urlProposicoes(id), arquivoDeProposicoes(id), "text/html",
                emExercicio ? Politica.SEMANAL : Politica.SE_AUSENTE);
        for (int ano = PRIMEIRO_ANO_GASTOS; ano <= ctx.hoje().getYear(); ano++) {
            int ultimoMes = ano == ctx.hoje().getYear() ? ctx.hoje().getMonthValue() : 12;
            Politica pol = emExercicio ? Politica.porAnoSemanal(ano, ctx.hoje()) : Politica.SE_AUSENTE;
            for (int mes = 1; mes <= ultimoMes; mes++) {
                coleta.obterSemPerder(urlGastos(id, ano, mes), arquivoDeGastos(id, ano, mes), "text/html", pol, Alrs::semOcorrencias);
            }
        }
    }

    /** É o que o portal da transparência responde por quem saiu do cargo, até nos meses em que a pessoa estava nele. */
    static boolean semOcorrencias(Path pagina) throws IOException {
        return Texto.lerArquivo(pagina).contains(SEM_OCORRENCIAS);
    }

    static String urlProposicoes(String id) {
        return SITE + "/deputados/" + id + "/proposicoes";
    }

    private static String arquivoDeProposicoes(String id) {
        return "proposicoes/" + id + ".html";
    }

    static String urlGastos(String id, int ano, int mes) {
        return URL_GASTOS + "?ano=" + ano + "&mes=" + mes + "&solicitante=" + id;
    }

    private static String arquivoDeGastos(String id, int ano, int mes) {
        return String.format(Locale.ROOT, "gastos/%s-%d-%02d.html", id, ano, mes);
    }

    /** Texto de um trecho de HTML: sem marcação, com as entidades trocadas e os espaços simples. */
    private static String semMarcacao(String html) {
        return Texto.semEntidades(html.replaceAll("(?s)<[^>]+>", " "));
    }

    /**
     * Proposições da página do deputado, uma por linha da tabela (proposição, proponente, situação, tramitação e
     * ementa). A página não traz data: o ano da identificação é o ano da apresentação. O tipo é a sigla da fonte (PL,
     * REQ, RAP), e a tramitação, quando existe, é o órgão onde a proposição está.
     */
    static List<Proposicao> proposicoesDaPagina(String html, Prov prov) {
        Map<String, Proposicao> porId = new LinkedHashMap<>();
        Matcher linhas = LINHA_DA_TABELA.matcher(html);
        while (linhas.find()) {
            List<String> celulas = new ArrayList<>();
            Matcher c = CELULA.matcher(linhas.group(1));
            while (c.find()) {
                celulas.add(c.group(1));
            }
            if (celulas.size() < 5) {
                continue;
            }
            Matcher link = LINK_DA_PROPOSICAO.matcher(celulas.get(0));
            if (!link.find()) {
                continue;
            }
            int numero = Integer.parseInt(link.group(3));
            int ano = Integer.parseInt(link.group(4));
            if (ano < PRIMEIRO_ANO_PROPOSICOES) {
                continue;
            }
            String situacao = semMarcacao(celulas.get(2));
            String tramitacao = semMarcacao(celulas.get(3));
            String ementa = semMarcacao(celulas.get(4));
            porId.putIfAbsent(link.group(5), new Proposicao(link.group(5), link.group(2), numero, ano,
                    link.group(2) + " " + numero + "/" + ano, ementa == null ? null : Guarda.semCpf(ementa),
                    situacao == null ? null : tramitacao == null ? situacao : situacao + " (" + tramitacao + ")", null, null, null,
                    null, SITE + link.group(1), prov));
        }
        return new ArrayList<>(porId.values());
    }

    /** Categoria de gasto e valor do mês, como a fonte soma. */
    record Gasto(String categoria, BigDecimal valor) {
    }

    /** Gastos do mês e o total que a página declara, para conferir a soma. */
    record GastosDoMes(List<Gasto> categorias, BigDecimal totalDeclarado) {
    }

    /**
     * Gastos da cota num mês: o total por categoria, sem fornecedor nem nota. Mês anterior ao mandato vem sem o bloco
     * "Despesas do Mês", e a página volta sem categoria.
     */
    static GastosDoMes gastosDoMes(String html) {
        String semScript = html.replaceAll("(?s)<script.*?</script>", "");
        int inicio = semScript.indexOf("4- Despesas do M");
        int fim = semScript.indexOf("5- Outros Cr");
        if (inicio < 0 || fim <= inicio) {
            return new GastosDoMes(List.of(), null);
        }
        List<Gasto> categorias = new ArrayList<>();
        BigDecimal total = null;
        Matcher m = CATEGORIA_E_VALOR.matcher(semScript.substring(inicio, fim));
        while (m.find()) {
            String categoria = Texto.semEntidades(m.group(1));
            BigDecimal valor = Texto.valor(m.group(2));
            if (categoria == null || valor == null) {
                continue;
            }
            if (categoria.equalsIgnoreCase("Total")) {
                total = valor;
            } else {
                categorias.add(new Gasto(categoria, valor));
            }
        }
        return new GastosDoMes(categorias, total);
    }

    /** Proposições do deputado na página em cache. */
    private List<Proposicao> proposicoesDoDeputado(Contexto ctx, String id) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), arquivoDeProposicoes(id));
        if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
            return List.of();
        }
        try {
            return proposicoesDaPagina(Texto.lerArquivo(Coleta.caminho(ctx, arq)), Prov.de(FONTE_PROPOSICOES, arq.url(), arq));
        } catch (Exception e) {
            System.err.println("alrs: erro ao ler proposições do deputado " + id + ": " + e.getMessage());
            return List.of();
        }
    }

    /** Gastos do deputado nas páginas mensais em cache, uma linha por categoria e mês. */
    private List<Despesa> gastosDoDeputado(Contexto ctx, String id, int[] totaisDiferentes) {
        List<Despesa> despesas = new ArrayList<>();
        for (int ano = PRIMEIRO_ANO_GASTOS; ano <= ctx.hoje().getYear(); ano++) {
            for (int mes = 1; mes <= 12; mes++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), arquivoDeGastos(id, ano, mes));
                if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                try {
                    GastosDoMes gastos = gastosDoMes(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
                    BigDecimal soma = BigDecimal.ZERO;
                    for (Gasto g : gastos.categorias()) {
                        soma = soma.add(g.valor());
                        despesas.add(new Despesa(null, ano, mes, g.categoria(), null, null, g.valor(), null, null,
                                Prov.de(FONTE_GASTOS, arq.url(), arq)));
                    }
                    if (gastos.totalDeclarado() != null && soma.compareTo(gastos.totalDeclarado()) != 0) {
                        totaisDiferentes[0]++;
                    }
                } catch (Exception e) {
                    System.err.println("alrs: erro ao ler gastos do deputado " + id + " em " + ano + "-" + mes + ": " + e.getMessage());
                }
            }
        }
        return despesas;
    }

    static String urlVotos(String id, int ano) {
        return URL_VOTOS + "?solicitante=" + id + "&ano=" + ano;
    }

    private static String arquivoDeVotos(String id, int ano) {
        return "votos/" + id + "-" + ano + ".html";
    }

    /** Votos do deputado nas páginas anuais em cache. */
    private List<Voto> votosDoDeputado(Contexto ctx, String id) {
        List<Voto> votos = new ArrayList<>();
        for (int ano = PRIMEIRO_ANO_VOTOS; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), arquivoDeVotos(id, ano));
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            try {
                votos.addAll(votosDaPagina(Texto.lerArquivo(Coleta.caminho(ctx, arq)), Prov.de(FONTE_VOTOS, arq.url(), arq)));
            } catch (Exception e) {
                System.err.println("alrs: erro ao ler votos do deputado " + id + " em " + ano + ": " + e.getMessage());
            }
        }
        return votos;
    }

    /**
     * Votos de uma página anual do deputado. A página só lista o voto dado (Sim ou Não): não informa ausência, e por
     * isso não há bloco de participação. A votação não tem id na fonte: o id junta proposição, data e o resumo da matéria,
     * que separa o requerimento de preferência, a emenda e o texto votados no mesmo dia. A posição na página não serve:
     * quem faltou a uma dessas votações tem as seguintes em outra posição (ADR-0142). Número de processo SEI na matéria
     * ("000005461-01.00/21") tem a forma de CPF: a sequência sai, para a guarda do publish não descartar o voto.
     */
    static List<Voto> votosDaPagina(String html, Prov prov) {
        List<Voto> votos = new ArrayList<>();
        Map<String, Integer> vezes = new HashMap<>();
        Matcher m = ITEM_DE_VOTO.matcher(html);
        while (m.find()) {
            String json = Texto.semEntidades(m.group(1));
            if (json == null) {
                continue;
            }
            JsonNode item = Json.FONTE.readTree(json);
            String tipo = Json.texto(item, "tipoProjeto");
            Integer numero = Json.inteiro(item, "numProposicao");
            Integer ano = Json.inteiro(item, "anoProposicao");
            String data = Texto.dataBr(Json.texto(item, "dataVotacao"));
            if (tipo == null || numero == null || ano == null || data == null) {
                continue;
            }
            String materia = Json.texto(item, "materia");
            String id = tipo + "-" + numero + "-" + ano + "-" + data + (materia == null ? "" : "-" + Texto.resumo(materia));
            int vez = vezes.merge(id, 1, Integer::sum);
            votos.add(new Voto(vez == 1 ? id : id + "-" + vez, data, "PLEN", tipo + " " + numero + "/" + ano,
                    Guarda.semCpf(materia), Json.texto(item, "voto"), null, null, null, null, prov));
        }
        return votos;
    }

    @Override
    public void normalize(Contexto ctx) {
        Prov provDeputados = provDeputados(ctx);
        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, nome(), extrairDeputados(ctx), provDeputados, Alrs::paraSnapshot);
        if (entradas.isEmpty()) {
            System.out.println("alrs: nenhum deputado para normalizar");
            return;
        }

        Path pastaBlocos = ctx.normalizado().resolve("alrs/blocos");
        try {
            Files.createDirectories(pastaBlocos);
        } catch (Exception e) {
            throw new RuntimeException("alrs: erro ao criar pasta de blocos", e);
        }

        List<Pessoa> pessoas = new ArrayList<>();
        int totalDeVotos = 0;
        int totalDeProposicoes = 0;
        int totalDeGastos = 0;
        int[] totaisDiferentes = {0};
        List<String> semProposicao = new ArrayList<>();
        Map<String, String> materiaPorVotacao = new LinkedHashMap<>();
        Map<String, String> nomePorId = new LinkedHashMap<>();

        for (HistoricoDeputados.Entrada ent : entradas) {
            String id = ent.id();
            String nomeFormatado = formatarNome(ent.nome());
            String partido = ent.partido();
            String fotoUrl = ent.fotoUrl();

            String urlPerfil = SITE + "/deputados/" + id;
            Coleta.Arquivo arqPerfil = Coleta.metadados(ctx, nome(), "perfis/" + id + ".html");
            Prov provMandato = ent.provOu(provDeputados);
            Prov provPerfil = arqPerfil != null ? Prov.de(FONTE_DETALHES, urlPerfil, arqPerfil) : provMandato;

            String situacao = ent.situacao("Em exercício");
            List<Mandato> mandatos = new ArrayList<>();
            mandatos.addAll(ent.mandatos(new Mandato("deputado_estadual", "estadual", UF, UF,
                    INICIO_LEG_56, FIM_LEG_56, situacao, null, LEGISLATURA_56, 2022,
                    "Deputado Estadual na 56ª Legislatura (2023–2027)", provMandato)));

            List<LinkOficial> links = provPerfil != null
                    ? List.of(new LinkOficial("Página na ALRS", urlPerfil, provPerfil))
                    : List.of();

            Pessoa pessoa = new Pessoa(
                    "alrs", id, nomeFormatado, "deputado_estadual", "estadual", UF, UF,
                    partido, fotoUrl, situacao, ent.emExercicio(), links);
            pessoas.add(pessoa);

            String urlComissoes = SITE + "/deputados/" + id + "/comissoes";
            Coleta.Arquivo arqComissoes = Coleta.metadados(ctx, nome(), "comissoes/" + id + ".html");
            List<OrgaoOuFrente> orgaos = List.of();
            if (arqComissoes != null && Files.exists(Coleta.caminho(ctx, arqComissoes))) {
                try {
                    String htmlComissoes = Texto.lerArquivo(Coleta.caminho(ctx, arqComissoes));
                    Prov provComissoes = Prov.de(FONTE_DETALHES, urlComissoes, arqComissoes);
                    orgaos = extrairComissoesDoHtml(htmlComissoes, provComissoes);
                } catch (Exception e) {
                    System.err.println("alrs: erro ao ler comissoes do deputado " + id + ": " + e.getMessage());
                }
            }

            var blocosNode = Json.SAIDA.createObjectNode();
            blocosNode.set("mandatos", Json.SAIDA.valueToTree(mandatos));
            blocosNode.set("orgaos_e_frentes", Json.SAIDA.valueToTree(orgaos));
            List<Despesa> gastos = gastosDoDeputado(ctx, id, totaisDiferentes);
            totalDeGastos += gastos.size();
            blocosNode.set("despesas", Json.SAIDA.valueToTree(gastos));
            List<Proposicao> proposicoes = proposicoesDoDeputado(ctx, id);
            totalDeProposicoes += proposicoes.size();
            if (proposicoes.isEmpty()) {
                semProposicao.add(id);
            }
            blocosNode.set("proposicoes", Json.SAIDA.valueToTree(proposicoes));
            List<Voto> votos = votosDoDeputado(ctx, id);
            totalDeVotos += votos.size();
            blocosNode.set("votos", Json.SAIDA.valueToTree(votos));
            votos.forEach(v -> materiaPorVotacao.putIfAbsent(v.votacaoId(), v.proposicao()));
            nomePorId.put(id, ent.nome());
            blocosNode.set("fontes", Json.SAIDA.valueToTree(Registros.fontesDosBlocos(blocosNode)));
            Json.gravar(pastaBlocos.resolve(id + ".json"), blocosNode);
        }
        List<DadosDaVotacao> dados = dadosDasVotacoes(ctx, materiaPorVotacao, new AutoriaPorNome(nomePorId));
        Json.gravar(ctx.normalizado().resolve("alrs/votacoes.json"), dados);
        System.out.println("alrs: " + dados.size() + " de " + materiaPorVotacao.size() + " votações com a página da matéria");
        System.out.println("alrs: " + totalDeVotos + " votos em plenário desde " + PRIMEIRO_ANO_VOTOS);
        System.out.println("alrs: " + totalDeProposicoes + " proposições desde " + PRIMEIRO_ANO_PROPOSICOES + "; "
                + semProposicao.size() + " deputados sem proposição " + semProposicao);
        System.out.println("alrs: " + totalDeGastos + " lançamentos de gasto por categoria e mês; " + totaisDiferentes[0]
                + " meses com total diferente da soma das categorias");

        Json.gravar(ctx.normalizado().resolve("alrs/pessoas.json"), Json.SAIDA.valueToTree(pessoas));
        System.out.println("alrs: " + pessoas.size() + " deputados estaduais normalizados");
    }

    public static List<OrgaoOuFrente> extrairComissoesDoHtml(String html, Prov prov) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        Matcher m = DRUPAL_SETTINGS_PATTERN.matcher(html);
        if (!m.find()) {
            return List.of();
        }
        try {
            JsonNode root = Json.SAIDA.readTree(m.group(1));
            JsonNode comissoes = root.path("alergs_deputados").path("comissoes");
            if (!comissoes.isArray()) {
                return List.of();
            }
            List<OrgaoOuFrente> lista = new ArrayList<>();
            for (JsonNode c : comissoes) {
                String nome = c.path("nomeComissao").asText("").trim();
                if (nome.isEmpty()) continue;
                String tipoStr = c.path("tipoComissao").asText("").toLowerCase(Locale.ROOT);
                String tipo = tipoStr.contains("frente") ? "frente" : (tipoStr.contains("orgao") ? "orgao" : "comissao");
                // A fonte diz se a comissão acabou, e não quando (ADR-0119).
                String papel = "SIM".equalsIgnoreCase(c.path("situacaoComissao").asText()) ? "Membro (comissão encerrada)" : "Membro";
                lista.add(new OrgaoOuFrente(tipo, nome, null, papel, null, null, prov));
            }
            return lista;
        } catch (Exception e) {
            return List.of();
        }
    }

    public static List<DeputadoBruto> extrairDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alrs", "deputados.json");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return List.of();
        }
        try {
            JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
            return extrairDeputadosDoJson(root);
        } catch (Exception e) {
            System.err.println("alrs: erro ao ler deputados.json: " + e.getMessage());
            return List.of();
        }
    }

    public static List<DeputadoBruto> extrairDeputadosDoJson(JsonNode root) {
        if (root == null || !root.has("lista")) {
            return List.of();
        }
        JsonNode listaNode = root.get("lista");
        if (!listaNode.isArray()) {
            return List.of();
        }
        List<DeputadoBruto> deputados = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (JsonNode item : listaNode) {
            long idNum = item.path("idDeputado").asLong(0);
            if (idNum <= 0) {
                continue;
            }
            String id = String.valueOf(idNum);
            if (vistos.add(id)) {
                String nome = item.path("nomeDeputado").asText("").trim();
                String partido = item.path("siglaPartido").asText("").trim();
                String foto = item.path("fotoGrandeDeputado").asText("").trim().replace(" ", "%20");
                deputados.add(new DeputadoBruto(id, nome, partido, foto));
            }
        }
        return deputados;
    }

    public static String formatarNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return nome;
        }
        String[] partes = nome.trim().toLowerCase(Locale.ROOT).split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < partes.length; i++) {
            String p = partes[i];
            if (p.isEmpty()) continue;
            if (i > 0 && PREPOSICOES.contains(p)) {
                sb.append(p);
            } else {
                sb.append(Character.toUpperCase(p.charAt(0)));
                if (p.length() > 1) {
                    sb.append(p.substring(1));
                }
            }
            if (i < partes.length - 1) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }
}
