package etl.fontes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.CustoDoMandato;
import etl.DestinoDoProjeto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Meta;
import etl.Orientacao;
import etl.Registros.Autor;
import etl.Registros.Autoria;
import etl.Registros.DadosDaVotacao;
import etl.Registros.Despesa;
import etl.Registros.Discurso;
import etl.Registros.Evento;
import etl.Registros.FonteUsada;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.Materia;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Participacao;
import etl.Registros.Pessoa;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Registros.Temas;
import etl.Registros.Voto;
import etl.Texto;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Câmara dos Deputados: API v2, arquivos anuais e cota parlamentar (docs/FONTES.md). */
public final class Camara implements Fonte {

    /** Primeira legislatura coberta, a mesma para Câmara e Senado (ADR-0006): a 56ª, inteira desde o ADR-0135. */
    public static final int PRIMEIRA_LEGISLATURA = 56;
    /**
     * Início da cobertura federal: a 56ª legislatura inteira, a partir de 2019-02-01, e o mandato presidencial de 2019
     * (ADR-0135). A cobertura só cresce.
     */
    public static final LocalDate INICIO_DA_COBERTURA_FEDERAL = LocalDate.of(2019, 1, 1);
    /** Início da cobertura nos municípios e na agenda da Presidência (ADR-0009 e ADR-0135). */
    public static final LocalDate INICIO_DA_COBERTURA = LocalDate.of(2022, 1, 1);
    private static final int CADEIRAS = 513;

    static final String API = "https://dadosabertos.camara.leg.br/api/v2";
    static final String ARQUIVOS = "https://dadosabertos.camara.leg.br/arquivos";
    static final String COTAS = "https://www.camara.leg.br/cotas";
    static final String PAGINA = "https://www.camara.leg.br/deputados/";
    /** Serviço antigo da Câmara. É o único que dá a data de entrada e de saída de cada partido no bloco (ADR-0146). */
    static final String BLOCOS = "https://www.camara.leg.br/SitCamaraWS/Deputados.asmx/ObterPartidosBlocoCD?idBloco=&numLegislatura=";
    /** Página da matéria no portal da Câmara, pelo id da proposição. */
    static final String MATERIAS = "https://www.camara.leg.br/propostas-legislativas/";
    /** Limite de proposições por consulta na API. */
    private static final int MATERIAS_POR_CONSULTA = 100;
    private static final String JSON = "application/json";
    private static final List<String> ANUAIS = List.of("votacoes", "votacoesVotos", "votacoesOrientacoes",
            "votacoesObjetos", "proposicoes", "proposicoesAutores", "proposicoesTemas", "eventos", "eventosOrgaos",
            "eventosPresencaDeputados");
    /** A situação das proposições muda com a tramitação: esses arquivos são baixados de novo todo dia. */
    private static final Set<String> SEMPRE_ATUAIS = Set.of("proposicoes", "proposicoesTemas");
    private static final Set<String> VOTO_REGISTRADO = Set.of("Sim", "Não", "Abstenção", "Obstrução");
    /** Subcotas das passagens que a Câmara emite. Só nelas o valor negativo é devolução: o bilhete que não foi usado. */
    private static final Set<String> PASSAGENS_DA_CASA = Set.of("998", "999");
    /** O arquivo da cota com menos que esta parte dos registros da cópia anterior veio incompleto. */
    static final int MINIMO_DA_COPIA_ANTERIOR = 99;

    record Legislatura(int id, LocalDate inicio, LocalDate fim) {
    }

    /** Legislaturas cobertas, da primeira (ADR-0006) até a vigente. */
    record Cobertura(List<Legislatura> legislaturas) {
        /** Início da cobertura: o da primeira legislatura, nunca antes de INICIO_DA_COBERTURA_FEDERAL. */
        LocalDate inicio() {
            LocalDate primeira = legislaturas.getFirst().inicio();
            return primeira.isBefore(INICIO_DA_COBERTURA_FEDERAL) ? INICIO_DA_COBERTURA_FEDERAL : primeira;
        }

        Legislatura atual() {
            return legislaturas.getLast();
        }

        boolean contem(Integer idLegislatura) {
            return idLegislatura != null && legislaturas.stream().anyMatch(l -> l.id() == idLegislatura);
        }
    }

    @Override
    public String nome() {
        return "camara";
    }

    // ---------------------------------------------------------------- fetch

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        // A busca pela data da posse vem vazia enquanto a API não conhece a legislatura nova (ADR-0105). Vale a anterior.
        Coleta.Arquivo arquivoLeg = coleta.obterDerivado(API + "/legislaturas?data=" + ctx.hoje(), "legislatura.json", JSON,
                Politica.SEMPRE, Coleta.comAoMenos(1, "legislatura em " + ctx.hoje(), r -> r.path("dados").size()));
        if (arquivoLeg == null) {
            arquivoLeg = arquivo(ctx, "legislatura.json");
        }
        Legislatura atual = legislatura(Json.ler(Coleta.caminho(ctx, arquivoLeg)));
        Coleta.Arquivo lista = coleta.obterDerivado(API + "/deputados?itens=1000", "deputados.json", JSON, Politica.SEMPRE,
                Coleta.comAoMenos(CADEIRAS / 2, "deputados em exercício", r -> r.path("dados").size()));
        if (lista == null) {
            lista = arquivo(ctx, "deputados.json");
        }
        Set<String> emExercicio = new LinkedHashSet<>();
        for (JsonNode d : Json.ler(Coleta.caminho(ctx, lista)).path("dados")) {
            emExercicio.add(Json.texto(d, "id"));
        }
        // Quem exerceu mandato desde a primeira legislatura coberta continua no arquivo (ADR-0006).
        List<Legislatura> legislaturas = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>(emExercicio);
        Set<String> daAtual = new HashSet<>();
        for (int numero = PRIMEIRA_LEGISLATURA; numero <= atual.id(); numero++) {
            Politica politica = numero == atual.id() ? Politica.SEMPRE : Politica.SE_AUSENTE;
            if (numero == atual.id()) {
                legislaturas.add(atual);
            } else {
                Coleta.Arquivo arq = coleta.obter(API + "/legislaturas/" + numero, "legislaturas/" + numero + ".json", JSON, politica);
                legislaturas.add(legislatura(Json.ler(Coleta.caminho(ctx, arq))));
            }
            String url = API + "/deputados?idLegislatura=" + numero + "&itens=1000";
            for (int pagina = 1; url != null; pagina++) {
                Coleta.Arquivo arq = coleta.obter(url, membrosDaLegislatura(numero, pagina), JSON, politica);
                JsonNode resposta = Json.ler(Coleta.caminho(ctx, arq));
                boolean vigente = numero == atual.id();
                resposta.path("dados").forEach(d -> {
                    ids.add(Json.texto(d, "id"));
                    if (vigente) {
                        daAtual.add(Json.texto(d, "id"));
                    }
                });
                url = proxima(resposta);
            }
        }
        Cobertura cobertura = new Cobertura(legislaturas);
        coleta.contar("deputados", emExercicio.size());
        coleta.contar("deputados_fora_de_exercicio", ids.size() - emExercicio.size());

        int anoAtual = ctx.hoje().getYear();
        for (int ano = cobertura.inicio().getYear(); ano <= anoAtual; ano++) {
            Politica doAno = Politica.porAno(ano, ctx.hoje());
            for (String nome : ANUAIS) {
                Politica politica = SEMPRE_ATUAIS.contains(nome) ? Politica.SEMPRE : doAno;
                doPeriodo(coleta, ARQUIVOS + "/" + nome + "/json/" + nome + "-" + ano + ".json",
                        "arquivos/" + nome + "-" + ano + ".json", JSON, politica, ano == anoAtual);
            }
            coletarCota(ctx, coleta, ano, doAno);
        }
        coletarMaterias(ctx, coleta, cobertura);
        coletarTemasAntigos(ctx, coleta, cobertura);
        coletarAutoresAntigos(ctx, coleta, cobertura);
        for (Legislatura leg : legislaturas) {
            doPeriodo(coleta, ARQUIVOS + "/orgaosDeputados/json/orgaosDeputados-L" + leg.id() + ".json",
                    "arquivos/orgaosDeputados-L" + leg.id() + ".json", JSON, leg == atual ? Politica.SEMPRE : Politica.SE_AUSENTE,
                    leg == atual);
            // Dado complementar: sem ele, a orientação do bloco fica nula, e o resto da Câmara segue.
            if (leg == atual) {
                // O 404 é a resposta da legislatura que ainda não tem bloco.
                coleta.obterOuVazioConferido(BLOCOS + leg.id(), blocos(leg), "text/xml", Politica.SEMPRE, BlocosDaCamara::conferir);
            } else {
                coleta.obterConferido(BLOCOS + leg.id(), blocos(leg), "text/xml", Politica.SE_AUSENTE, BlocosDaCamara::conferir);
            }
        }

        List<String> falhas = paraCadaDeputado(new ArrayList<>(ids),
                id -> coletarDeputado(ctx, coleta, id, cobertura, emExercicio.contains(id) || daAtual.contains(id)));
        coleta.contar("deputados_com_falha", falhas.size());
        // Deputado sem detalhe ou histórico, e sem cópia anterior, fica fora desta publicação. A fonte segue parcial:
        // a falha de poucos não pode descartar a coleta dos outros 600.
        for (String falha : falhas) {
            coleta.falhaParcial("deputados", falha);
        }
        // Por último: se o tempo acabar, só o custo do mandato fica para a próxima execução.
        for (String falha : paraCadaDeputado(new ArrayList<>(ids), id -> coletarCusto(ctx, coleta, id, cobertura))) {
            coleta.falhaParcial("custo", falha);
        }
        coleta.periodo(new Meta.Periodo(cobertura.inicio(), ctx.hoje()));
    }

    /** O arquivo do período corrente pode ainda não existir nos primeiros dias do ano ou da legislatura (ADR-0105). */
    private static void doPeriodo(Coleta coleta, String url, String caminho, String accept, Politica politica, boolean corrente)
            throws IOException, InterruptedException {
        if (corrente) {
            coleta.obterOuVazio(url, caminho, accept, politica);
        } else {
            coleta.obter(url, caminho, accept, politica);
        }
    }

    /**
     * Cota parlamentar de um ano (ADR-0157). A Câmara refaz também os arquivos de ano fechado, que por isso renovam uma vez
     * por semana. Em alguns dias o arquivo vem sem parte das passagens: o que encolheu é recusado, e vale a cópia anterior.
     */
    private static void coletarCota(Contexto ctx, Coleta coleta, int ano, Politica doAno) throws IOException, InterruptedException {
        String url = COTAS + "/Ano-" + ano + ".json.zip";
        Politica politica = doAno == Politica.SEMPRE ? Politica.SEMPRE : Politica.SEMANAL;
        Coleta.Arquivo copia = Coleta.metadados(ctx, "camara", cota(ano));
        Path anterior = copia == null || copia.bytes() == 0 ? null : Coleta.caminho(ctx, copia);
        if (ano == ctx.hoje().getYear()) {
            coleta.obterOuVazioConferido(url, cota(ano), "application/zip", politica, baixado -> conferirCota(baixado, anterior));
        } else {
            coleta.obterConferido(url, cota(ano), "application/zip", politica, baixado -> conferirCota(baixado, anterior));
        }
    }

    private static String cota(int ano) {
        return "cotas/Ano-" + ano + ".json.zip";
    }

    static void conferirCota(Path baixado, Path anterior) throws IOException {
        int registros = registrosDaCota(baixado);
        int antes = anterior != null && Files.exists(anterior) ? registrosDaCota(anterior) : 0;
        if (registros * 100L < antes * (long) MINIMO_DA_COPIA_ANTERIOR) {
            throw new IOException("o arquivo da cota traz " + registros + " registros, e a cópia anterior, " + antes);
        }
    }

    private static int registrosDaCota(Path zip) throws IOException {
        int[] registros = {0};
        try {
            Json.paraCadaNoZip(zip, "dados", d -> registros[0]++);
        } catch (RuntimeException e) {
            throw new IOException("arquivo da cota ilegível: " + e.getMessage(), e);
        }
        return registros[0];
    }

    /**
     * Nome e ementa das matérias com votação nominal (ADR-0150), em consultas de até cem. Dado complementar: a falha não
     * derruba a fonte. A matéria nova muda o endereço da consulta, que é refeita no mesmo dia.
     */
    static void coletarMaterias(Contexto ctx, Coleta coleta, Cobertura cobertura) throws IOException, InterruptedException {
        List<String> ids = materiasComVotacaoNominal(ctx, cobertura);
        for (int i = 0; i * MATERIAS_POR_CONSULTA < ids.size(); i++) {
            List<String> pedidas = ids.subList(i * MATERIAS_POR_CONSULTA, Math.min(ids.size(), (i + 1) * MATERIAS_POR_CONSULTA));
            coleta.obterConferido(API + "/proposicoes?id=" + String.join(",", pedidas) + "&itens=" + MATERIAS_POR_CONSULTA,
                    materias(i + 1), JSON, Politica.SEMANAL, baixado -> {
                        int vieram = Json.ler(baixado).path("dados").size();
                        if (vieram * 2 < pedidas.size()) {
                            throw new IOException("a resposta traz " + vieram + " das " + pedidas.size() + " matérias pedidas");
                        }
                    });
        }
    }

    /**
     * Temas das matérias votadas que são de antes da cobertura (ADR-0154): o arquivo da fonte é por ano da proposição, e os
     * do período coberto já vêm com os anuais. Dado complementar: a falha não derruba a fonte.
     */
    static void coletarTemasAntigos(Contexto ctx, Coleta coleta, Cobertura cobertura) throws IOException, InterruptedException {
        for (int ano : anosDasMaterias(ctx)) {
            if (ano < cobertura.inicio().getYear()) {
                coleta.obterOuVazioConferido(ARQUIVOS + "/proposicoesTemas/json/proposicoesTemas-" + ano + ".json", temas(ano), JSON,
                        Politica.SEMANAL, baixado -> {
                            if (Json.ler(baixado).path("dados").isEmpty()) {
                                throw new IOException("o arquivo de temas de " + ano + " veio sem tema");
                            }
                        });
            }
        }
    }

    /**
     * Autores de cada matéria votada que foi apresentada antes da cobertura (ADR-0155). O arquivo anual deles chega a cem
     * megabytes, e a autoria antiga não muda: a consulta de cada matéria é pedida uma vez. Toda matéria tem autor.
     */
    static void coletarAutoresAntigos(Contexto ctx, Coleta coleta, Cobertura cobertura) throws IOException, InterruptedException {
        List<String> antigas = new ArrayList<>();
        paraCadaMateria(ctx, (p, arquivo) -> {
            String apresentada = Json.texto(p, "dataApresentacao");
            if (apresentada != null && Integer.parseInt(apresentada.substring(0, 4)) < cobertura.inicio().getYear()) {
                antigas.add(Json.texto(p, "id"));
            }
        });
        for (String id : antigas) {
            coleta.obterConferido(API + "/proposicoes/" + id + "/autores", autores(id), JSON, Politica.SE_AUSENTE, baixado -> {
                if (Json.ler(baixado).path("dados").isEmpty()) {
                    throw new IOException("a matéria " + id + " veio sem autor");
                }
            });
        }
    }

    private static String autores(String materia) {
        return "autores/" + materia + ".json";
    }

    /** Id da matéria de cada votação com placar, em ordem crescente. A votação simbólica tem o placar zerado. */
    static List<String> materiasComVotacaoNominal(Contexto ctx, Cobertura cobertura) {
        Set<String> ids = new TreeSet<>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            paraCada(ctx, doAno(ctx, "arquivos/votacoes-" + ano + ".json", ano), v -> {
                if (v.path("votosSim").asInt() + v.path("votosNao").asInt() + v.path("votosOutros").asInt() > 0) {
                    ids.add(MateriaDaVotacao.idDaMateria(Json.texto(v, "id")));
                }
            });
        }
        return List.copyOf(ids);
    }

    private static String materias(int consulta) {
        return "materias/" + consulta + ".json";
    }

    private static String temas(int ano) {
        return "arquivos/proposicoesTemas-" + ano + ".json";
    }

    /** Percorre as matérias votadas que a coleta trouxe, com o arquivo de cada uma. */
    private static void paraCadaMateria(Contexto ctx, BiConsumer<JsonNode, Coleta.Arquivo> acao) {
        for (int i = 1; Coleta.metadados(ctx, "camara", materias(i)) != null; i++) {
            Coleta.Arquivo arquivo = arquivo(ctx, materias(i));
            Json.ler(Coleta.caminho(ctx, arquivo)).path("dados").forEach(p -> acao.accept(p, arquivo));
        }
    }

    /** Anos das matérias votadas. A fonte dá ano 0 a algumas que não são proposição. */
    static Set<Integer> anosDasMaterias(Contexto ctx) {
        Set<Integer> anos = new TreeSet<>();
        paraCadaMateria(ctx, (p, arquivo) -> {
            Integer ano = Json.inteiro(p, "ano");
            if (ano != null && ano > 0) {
                anos.add(ano);
            }
        });
        return anos;
    }

    private static String blocos(Legislatura leg) {
        return "blocos/L" + leg.id() + ".xml";
    }

    private static String membrosDaLegislatura(int numero, int pagina) {
        return "legislaturas/" + numero + "-deputados-p" + pagina + ".json";
    }

    private static void coletarDeputado(Contexto ctx, Coleta coleta, String id, Cobertura cobertura, boolean naLegislaturaAtual)
            throws Exception {
        // Detalhe e frentes mudam pouco. O histórico define os períodos de exercício usados na participação: todo dia
        // para quem é da legislatura vigente, porque suplentes entram e saem; para legislaturas passadas, uma vez por semana.
        coleta.obter(API + "/deputados/" + id, "deputados/" + id + ".json", JSON, Politica.SEMANAL);
        coleta.obter(API + "/deputados/" + id + "/historico", "historico/" + id + ".json", JSON,
                naLegislaturaAtual ? Politica.SEMPRE : Politica.SEMANAL);
        coleta.obterOpcional(API + "/deputados/" + id + "/frentes", "frentes/" + id + ".json", JSON, Politica.SEMANAL);
        int anoAtual = ctx.hoje().getYear();
        LocalDate inicio = cobertura.inicio();
        for (int ano = inicio.getYear(); ano <= anoAtual; ano++) {
            LocalDate de = ano == inicio.getYear() ? inicio : LocalDate.of(ano, 1, 1);
            LocalDate ate = ano == anoAtual ? ctx.hoje() : LocalDate.of(ano, 12, 31);
            Politica politica = Politica.porAno(ano, ctx.hoje());
            // Discursos são complementares: a falha deles não derruba o deputado nem a fonte.
            String url = API + "/deputados/" + id + "/discursos?dataInicio=" + de + "&dataFim=" + ate + "&itens=100";
            for (int pagina = 1; url != null; pagina++) {
                Coleta.Arquivo arquivo = coleta.obterOpcional(url, discursos(id, ano, pagina), JSON, politica);
                url = arquivo == null ? null : proxima(Json.ler(Coleta.caminho(ctx, arquivo)));
            }
        }
    }

    /** Página do deputado em cada ano de exercício: verba de gabinete, pessoal e moradia (ADR-0192). */
    private static void coletarCusto(Contexto ctx, Coleta coleta, String id, Cobertura cobertura) throws Exception {
        Coleta.Arquivo historico = Coleta.metadados(ctx, "camara", "historico/" + id + ".json");
        if (historico == null) {
            return;
        }
        JsonNode mudancas = Json.ler(Coleta.caminho(ctx, historico)).path("dados");
        Set<Integer> anos = new TreeSet<>();
        for (Legislatura leg : cobertura.legislaturas()) {
            for (Intervalo i : intervalos(mudancas, leg)) {
                LocalDate fim = i.fim() != null ? i.fim().toLocalDate() : ctx.hoje().isBefore(leg.fim()) ? ctx.hoje() : leg.fim();
                CustoDoMandato.anos(anos, i.inicio().toLocalDate(), fim, CustoDoMandato.PRIMEIRO_ANO_DA_CAMARA);
            }
        }
        for (int ano : anos) {
            coleta.obterDerivado(PAGINA + id + "?ano=" + ano, custo(id, ano), "text/html", Politica.porAnoSemanal(ano, ctx.hoje()),
                    (baixado, destino) -> CustoDoMandato.derivarDaCamara(baixado, destino, ano));
        }
    }

    private static String custo(String id, int ano) {
        return "custo/" + id + "-" + ano + ".json";
    }

    private static List<ObjectNode> custoDoMandato(Contexto ctx, String id) {
        List<ObjectNode> anos = new ArrayList<>();
        for (int ano = CustoDoMandato.PRIMEIRO_ANO_DA_CAMARA; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "camara", custo(id, ano));
            if (arq != null && arq.bytes() > 0 && Json.ler(Coleta.caminho(ctx, arq)) instanceof ObjectNode lido && lido.has("ano")) {
                anos.add(CustoDoMandato.comProveniencia(lido, "camara", "camara-deputado-pagina", arq));
            }
        }
        return anos;
    }

    interface PorDeputado {
        void executar(String id) throws Exception;
    }

    /** Roda em threads virtuais. A concorrência real fica limitada pelo cliente HTTP. */
    static List<String> paraCadaDeputado(List<String> ids, PorDeputado tarefa) throws InterruptedException {
        List<String> falhas = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Map<String, Future<?>> futuros = new LinkedHashMap<>();
            for (String id : ids) {
                futuros.put(id, executor.submit(() -> {
                    tarefa.executar(id);
                    return null;
                }));
            }
            for (var item : futuros.entrySet()) {
                try {
                    item.getValue().get();
                } catch (java.util.concurrent.ExecutionException e) {
                    falhas.add(item.getKey() + ": " + e.getCause().getMessage());
                }
            }
        }
        return falhas;
    }

    private static String proxima(JsonNode pagina) {
        for (JsonNode link : pagina.path("links")) {
            if ("next".equals(Json.texto(link, "rel"))) {
                return Json.texto(link, "href");
            }
        }
        return null;
    }

    private static String discursos(String id, int ano, int pagina) {
        return "discursos/" + id + "-" + ano + "-p" + pagina + ".json";
    }

    /** /legislaturas?data= devolve uma lista; /legislaturas/{id}, um objeto. */
    private static Legislatura legislatura(JsonNode resposta) {
        JsonNode dados = resposta.path("dados");
        if (dados.isArray()) {
            dados = dados.get(0);
        }
        return new Legislatura(Json.inteiro(dados, "id"), LocalDate.parse(Json.texto(dados, "dataInicio")),
                LocalDate.parse(Json.texto(dados, "dataFim")));
    }

    /** Legislaturas cobertas, lidas do cache bruto na mesma ordem da coleta. */
    private static Cobertura cobertura(Contexto ctx) {
        Legislatura atual = legislatura(Json.ler(caminho(ctx, "legislatura.json")));
        List<Legislatura> legislaturas = new ArrayList<>();
        for (int numero = PRIMEIRA_LEGISLATURA; numero < atual.id(); numero++) {
            legislaturas.add(legislatura(Json.ler(caminho(ctx, "legislaturas/" + numero + ".json"))));
        }
        legislaturas.add(atual);
        return new Cobertura(legislaturas);
    }

    /** Ids de quem exerceu mandato em alguma legislatura coberta, pelas listas da Câmara por legislatura. */
    private static Set<String> membros(Contexto ctx, Cobertura cobertura) {
        Set<String> ids = new LinkedHashSet<>();
        for (Legislatura leg : cobertura.legislaturas()) {
            for (int pagina = 1; Coleta.metadados(ctx, "camara", membrosDaLegislatura(leg.id(), pagina)) != null; pagina++) {
                Json.ler(caminho(ctx, membrosDaLegislatura(leg.id(), pagina))).path("dados").forEach(d -> ids.add(Json.texto(d, "id")));
            }
        }
        return ids;
    }

    // ------------------------------------------------------------ normalize

    /** Blocos de um deputado, antes do vínculo com outras fontes. */
    public record Blocos(List<Mandato> mandatos, List<Participacao> participacaoVotacoes, List<Voto> votos,
                         List<Despesa> despesas, List<Proposicao> proposicoes, List<Discurso> discursos,
                         List<Evento> eventos,
                         // O nome do bloco publicado é orgaos_e_frentes; o snake_case automático daria orgaos_efrentes.
                         @JsonProperty("orgaos_e_frentes") List<OrgaoOuFrente> orgaosEFrentes,
                         Map<String, List<FonteUsada>> fontes) {
    }

    /** Estado mutável de um deputado durante a normalização. */
    private static final class Acumulado {
        final List<Voto> votos = new ArrayList<>();
        final List<Despesa> despesas = new ArrayList<>();
        final List<Proposicao> proposicoes = new ArrayList<>();
        final List<Evento> eventos = new ArrayList<>();
        final List<OrgaoOuFrente> orgaos = new ArrayList<>();
        final Set<String> chavesOrgao = new HashSet<>();
        final Map<String, int[]> participacao = new TreeMap<>();
        final Map<String, Map<String, Integer>> porTipo = new TreeMap<>();
    }

    private record Votacao(String orgao, String dataHora, String descricao) {
    }

    @Override
    public void normalize(Contexto ctx) {
        Cobertura cobertura = cobertura(ctx);
        Map<String, JsonNode> atuais = new LinkedHashMap<>();
        for (JsonNode d : Json.ler(caminho(ctx, "deputados.json")).path("dados")) {
            atuais.put(Json.texto(d, "id"), d);
        }
        Set<String> ids = new LinkedHashSet<>(atuais.keySet());
        ids.addAll(membros(ctx, cobertura));
        Map<String, Acumulado> acumulados = new LinkedHashMap<>();
        List<Pessoa> pessoas = new ArrayList<>();
        Map<String, List<Intervalo>> exercicio = new HashMap<>();
        Map<String, List<Mandato>> mandatos = new HashMap<>();
        Map<String, List<FonteUsada>> fontes = new LinkedHashMap<>();

        int semArquivo = 0;
        int foraDaCobertura = 0;
        for (String id : ids) {
            if (Coleta.metadados(ctx, "camara", "deputados/" + id + ".json") == null
                    || Coleta.metadados(ctx, "camara", "historico/" + id + ".json") == null) {
                // Coleta parcial sem cópia anterior (deputado novo durante instabilidade da API): entra na próxima execução.
                semArquivo++;
                continue;
            }
            JsonNode d = atuais.get(id);
            boolean emExercicio = d != null;
            acumulados.put(id, new Acumulado());
            Coleta.Arquivo detalheArq = arquivo(ctx, "deputados/" + id + ".json");
            JsonNode detalhe = Json.ler(Coleta.caminho(ctx, detalheArq)).path("dados");
            JsonNode status = detalhe.path("ultimoStatus");
            // O detalhe é renovado uma vez por semana; partido e UF de quem está em exercício vêm da lista diária.
            String uf = primeiro(emExercicio ? Json.texto(d, "siglaUf") : null, Json.texto(status, "siglaUf"));
            String partido = primeiro(emExercicio ? Json.texto(d, "siglaPartido") : null, Json.texto(status, "siglaPartido"));
            Prov prov = Prov.de("camara-api", API + "/deputados/" + id, detalheArq);
            List<LinkOficial> links = new ArrayList<>();
            links.add(new LinkOficial("Página na Câmara dos Deputados", "https://www.camara.leg.br/deputados/" + id, prov));
            String site = Json.texto(detalhe, "urlWebsite");
            if (site != null && site.matches("^https?://\\S+$")) {
                links.add(new LinkOficial("Site informado à Câmara", site, prov));
            }

            Coleta.Arquivo historicoArq = arquivo(ctx, "historico/" + id + ".json");
            JsonNode historico = Json.ler(Coleta.caminho(ctx, historicoArq)).path("dados");
            Prov provHistorico = Prov.de("camara-api", API + "/deputados/" + id + "/historico", historicoArq);
            List<Mandato> dele = new ArrayList<>();
            List<Intervalo> todos = new ArrayList<>();
            for (Legislatura leg : cobertura.legislaturas()) {
                List<Intervalo> intervalos = intervalos(historico, leg);
                if (intervalos.isEmpty()) {
                    continue;
                }
                todos.addAll(intervalos);
                String situacao = leg == cobertura.atual() && emExercicio ? Json.texto(status, "situacao")
                        : situacaoNaLegislatura(historico, leg, intervalos.getLast(), ctx.hoje());
                dele.add(new Mandato("deputado_federal", "federal", "BR", uf, intervalos.getFirst().inicio().toLocalDate(),
                        leg.fim(), situacao, primeiro(condicao(historico, leg), Json.texto(status, "condicaoEleitoral")),
                        leg.id(), null, null, provHistorico));
            }
            if (!todos.isEmpty() && !exerceuDesde(todos, INICIO_DA_COBERTURA_FEDERAL)) {
                // Membro da primeira legislatura coberta que saiu antes do início da cobertura (ADR-0009).
                acumulados.remove(id);
                foraDaCobertura++;
                continue;
            }
            exercicio.put(id, todos);
            mandatos.put(id, dele);
            String situacao = emExercicio || dele.isEmpty() ? Json.texto(status, "situacao") : dele.getLast().situacao();
            pessoas.add(new Pessoa("camara", id, primeiro(Json.texto(status, "nomeEleitoral"), Json.texto(status, "nome")),
                    "deputado_federal", "federal", "BR", uf, partido, Json.texto(status, "urlFoto"), situacao, emExercicio, links));
        }
        fontes.put("mandatos", List.of(FonteUsada.de("camara-api", arquivo(ctx, "deputados.json"))));
        if (semArquivo > 0) {
            System.out.println("camara: " + semArquivo + " deputado(s) sem detalhe ou histórico coletado, fora desta publicação");
        }
        if (foraDaCobertura > 0) {
            System.out.println("camara: " + foraDaCobertura + " deputado(s) sem exercício desde " + INICIO_DA_COBERTURA_FEDERAL + ", fora da cobertura");
        }

        proposicoes(ctx, cobertura, acumulados, fontes);
        List<DadosDaVotacao> votacoes = votos(ctx, cobertura, acumulados, exercicio, fontes);
        despesas(ctx, cobertura, acumulados, fontes);
        eventos(ctx, cobertura, acumulados, fontes);
        orgaos(ctx, cobertura, acumulados, fontes);

        Path saida = ctx.normalizado().resolve("camara");
        for (Pessoa pessoa : pessoas) {
            String id = pessoa.idFonte();
            Acumulado a = acumulados.get(id);
            a.orgaos.addAll(frentes(ctx, id, cobertura));
            List<Participacao> participacao = new ArrayList<>();
            for (var ano : a.participacao.entrySet()) {
                int[] n = ano.getValue();
                Coleta.Arquivo arq = arquivo(ctx, "arquivos/votacoesVotos-" + ano.getKey() + ".json");
                participacao.add(new Participacao(ano.getKey(), n[0], n[1], n[2], a.porTipo.get(ano.getKey()),
                        Prov.de("camara-arquivos", arq.url(), arq)));
            }
            Map<String, List<FonteUsada>> fontesDoDeputado = new LinkedHashMap<>(fontes);
            Coleta.Arquivo arqFrentes = Coleta.metadados(ctx, "camara", "frentes/" + id + ".json");
            List<FonteUsada> fontesDeOrgaos = new ArrayList<>(fontes.get("orgaos_e_frentes"));
            if (arqFrentes != null) {
                fontesDeOrgaos.add(FonteUsada.de("camara-api", arqFrentes));
            }
            fontesDoDeputado.put("orgaos_e_frentes", fontesDeOrgaos);
            List<Discurso> discursos = discursos(ctx, id, cobertura, fontesDoDeputado);
            CustoDoMandato.gravar(saida, id, custoDoMandato(ctx, id));
            Json.gravar(saida.resolve("blocos").resolve(id + ".json"), new Blocos(mandatos.get(id), participacao,
                    a.votos, a.despesas, a.proposicoes, discursos, a.eventos, a.orgaos, fontesDoDeputado));
        }
        Json.gravar(saida.resolve("pessoas.json"), pessoas);
        Json.gravar(saida.resolve("votacoes.json"), votacoes);
        System.out.println("camara: " + pessoas.size() + " deputados normalizados");
    }

    record Intervalo(LocalDateTime inicio, LocalDateTime fim) {
        boolean contem(LocalDateTime instante) {
            return !instante.isBefore(inicio) && (fim == null || instante.isBefore(fim));
        }
    }

    /**
     * Situação de um mandato sem exercício hoje. Quem exerceu até o fim da legislatura tem o mandato encerrado. Quem
     * saiu antes tem a data e a descrição da mudança registradas pela Câmara.
     */
    static String situacaoNaLegislatura(JsonNode historico, Legislatura leg, Intervalo ultimo, LocalDate hoje) {
        if (ultimo.fim() == null) {
            // Intervalo aberto numa legislatura vigente: a pessoa saiu da lista de exercício e o histórico ainda não mostra.
            return hoje.isAfter(leg.fim()) ? "Mandato encerrado em " + leg.fim() : "Fora de exercício";
        }
        if (!ultimo.fim().toLocalDate().isBefore(leg.fim())) {
            return "Mandato encerrado em " + leg.fim();
        }
        String descricao = null;
        for (JsonNode h : historico) {
            if (leg.id() == Json.inteiro(h, "idLegislatura") && ultimo.fim().equals(LocalDateTime.parse(Json.texto(h, "dataHora")))
                    && Json.texto(h, "situacao") != null) {
                descricao = primeiro(Json.texto(h, "descricaoStatus"), Json.texto(h, "situacao"));
            }
        }
        return "Fora de exercício desde " + ultimo.fim().toLocalDate() + (descricao == null ? "" : " (" + descricao + ")");
    }

    /** Condição eleitoral (titular ou suplente) na entrada da legislatura. */
    static String condicao(JsonNode historico, Legislatura leg) {
        List<JsonNode> daLegislatura = new ArrayList<>();
        for (JsonNode h : historico) {
            if (leg.id() == Json.inteiro(h, "idLegislatura") && Json.texto(h, "condicaoEleitoral") != null) {
                daLegislatura.add(h);
            }
        }
        daLegislatura.sort(Comparator.comparing(h -> Json.texto(h, "dataHora")));
        return daLegislatura.isEmpty() ? null : Json.texto(daLegislatura.getFirst(), "condicaoEleitoral");
    }

    /** Intervalos com situação "Exercício" na legislatura. Registro de situação nula não muda o intervalo. */
    /** Algum período de exercício termina no início da cobertura ou depois, ou ainda está aberto. */
    static boolean exerceuDesde(List<Intervalo> intervalos, LocalDate inicio) {
        for (Intervalo i : intervalos) {
            if (i.fim() == null || !i.fim().toLocalDate().isBefore(inicio)) {
                return true;
            }
        }
        return false;
    }

    static List<Intervalo> intervalos(JsonNode historico, Legislatura leg) {
        List<JsonNode> mudancas = new ArrayList<>();
        for (JsonNode h : historico) {
            if (leg.id() == Json.inteiro(h, "idLegislatura") && Json.texto(h, "situacao") != null) {
                mudancas.add(h);
            }
        }
        mudancas.sort(Comparator.comparing(h -> Json.texto(h, "dataHora")));
        List<Intervalo> intervalos = new ArrayList<>();
        for (int i = 0; i < mudancas.size(); i++) {
            if ("Exercício".equals(Json.texto(mudancas.get(i), "situacao"))) {
                LocalDateTime inicio = LocalDateTime.parse(Json.texto(mudancas.get(i), "dataHora"));
                LocalDateTime fim = i + 1 < mudancas.size() ? LocalDateTime.parse(Json.texto(mudancas.get(i + 1), "dataHora")) : null;
                intervalos.add(new Intervalo(inicio, fim));
            }
        }
        return intervalos;
    }

    private static List<DadosDaVotacao> votos(Contexto ctx, Cobertura cobertura, Map<String, Acumulado> acumulados,
                                              Map<String, List<Intervalo>> exercicio, Map<String, List<FonteUsada>> fontes) {
        List<FonteUsada> usadas = new ArrayList<>();
        List<DadosDaVotacao> dadosDasVotacoes = new ArrayList<>();
        Map<String, String> nomesDasMaterias = new HashMap<>();
        Map<String, Materia> materiasPorId = new HashMap<>();
        paraCadaMateria(ctx, (p, arquivo) -> {
            String id = Json.texto(p, "id");
            nomesDasMaterias.put(id, identificacao(p));
            materiasPorId.put(id, Materia.de(id, Json.texto(p, "ementa"), Prov.de("camara-api", MATERIAS + id, arquivo)));
        });
        Map<String, Temas> temasPorId = temasDasMaterias(ctx, materiasPorId.keySet());
        Map<String, Autoria> autoriasPorId = autoriasDasMaterias(ctx, cobertura, materiasPorId.keySet());
        List<FonteUsada> arquivosDosBlocos = new ArrayList<>();
        BlocosDaCamara blocos = new BlocosDaCamara();
        for (Legislatura leg : cobertura.legislaturas()) {
            Coleta.Arquivo arquivo = Coleta.doPeriodo(ctx, "camara", blocos(leg), true);
            if (arquivo != null) {
                blocos.ler(Coleta.caminho(ctx, arquivo));
                arquivosDosBlocos.add(FonteUsada.de("camara-blocos", arquivo));
            }
        }
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Map<String, Votacao> votacoes = new HashMap<>();
            Coleta.Arquivo arqVotacoes = doAno(ctx, "arquivos/votacoes-" + ano + ".json", ano);
            Coleta.Arquivo arqVotos = doAno(ctx, "arquivos/votacoesVotos-" + ano + ".json", ano);
            if (arqVotacoes == null || arqVotos == null) {
                continue;
            }
            Json.paraCada(Coleta.caminho(ctx, arqVotacoes), "dados", v -> votacoes.put(Json.texto(v, "id"),
                    new Votacao(Json.texto(v, "siglaOrgao"), primeiro(Json.texto(v, "dataHoraRegistro"), Json.texto(v, "data")),
                            Texto.semEntidades(Json.texto(v, "descricao")))));
            MateriaDaVotacao materias = new MateriaDaVotacao(nomesDasMaterias);
            Coleta.Arquivo arqObjetos = doAno(ctx, "arquivos/votacoesObjetos-" + ano + ".json", ano);
            paraCada(ctx, arqObjetos, o -> materias.objeto(Json.texto(o, "idVotacao"), Json.texto(o.path("proposicao_"), "id"),
                    identificacao(o.path("proposicao_"))));
            Map<String, Map<String, String>> orientacoes = new HashMap<>();
            Coleta.Arquivo arqOrientacoes = doAno(ctx, "arquivos/votacoesOrientacoes-" + ano + ".json", ano);
            paraCada(ctx, arqOrientacoes, o -> orientacoes
                    .computeIfAbsent(Json.texto(o, "idVotacao"), k -> new LinkedHashMap<>())
                    .put(Json.texto(o, "siglaBancada"), primeiro(Json.texto(o, "orientacao"), "")));

            Map<String, Map<String, List<String>>> partidosDosBlocos = new HashMap<>();
            orientacoes.forEach((id, porBancada) -> {
                Votacao votacao = votacoes.get(id);
                if (votacao != null && votacao.dataHora() != null) {
                    LocalDate dia = LocalDate.parse(votacao.dataHora().substring(0, 10));
                    Map<String, List<String>> daVotacao = new LinkedHashMap<>();
                    for (String bancada : porBancada.keySet()) {
                        List<String> partidos = blocos.partidos(bancada, dia);
                        if (!partidos.isEmpty()) {
                            daVotacao.put(bancada, partidos);
                        }
                    }
                    partidosDosBlocos.put(id, daVotacao);
                }
            });

            Map<String, Map<String, String>> votoPorDeputado = new HashMap<>();
            Set<String> nominais = new HashSet<>();
            Json.paraCada(Coleta.caminho(ctx, arqVotos), "dados", registro -> {
                String idVotacao = Json.texto(registro, "idVotacao");
                nominais.add(idVotacao);
                JsonNode deputado = registro.path("deputado_");
                Acumulado a = acumulados.get(Json.texto(deputado, "id"));
                if (a == null) {
                    return;
                }
                Votacao votacao = votacoes.get(idVotacao);
                String voto = Json.texto(registro, "voto");
                String partido = Json.texto(deputado, "siglaPartido");
                Map<String, String> orientacao = orientacoes.getOrDefault(idVotacao, Map.of());
                Orientacao.Casamento doPartido = Orientacao.doPartido(partido, orientacao, partidosDosBlocos.getOrDefault(idVotacao, Map.of()));
                a.votos.add(new Voto(idVotacao, primeiro(Json.texto(registro, "dataHoraVoto"), votacao == null ? null : votacao.dataHora()),
                        votacao == null ? null : votacao.orgao(), materias.de(idVotacao), votacao == null ? null : votacao.descricao(),
                        voto, partido, doPartido == null ? null : doPartido.orientacao(),
                        doPartido == null ? null : doPartido.bancada(), Orientacao.doGoverno(orientacao),
                        Prov.de("camara-arquivos", Json.texto(registro, "uriVotacao"), arqVotos)));
                votoPorDeputado.computeIfAbsent(Json.texto(deputado, "id"), k -> new HashMap<>())
                        .put(idVotacao, voto == null ? "(vazio na fonte)" : voto);
            });

            nominais.stream().sorted().forEach(id -> {
                String materia = MateriaDaVotacao.idDaMateria(id);
                dadosDasVotacoes.add(new DadosDaVotacao(id,
                        Orientacao.bancadas(orientacoes.getOrDefault(id, Map.of()), partidosDosBlocos.getOrDefault(id, Map.of())),
                        materiasPorId.get(materia), temasPorId.get(materia), autoriasPorId.get(materia)));
            });

            String periodo = String.valueOf(ano);
            for (var item : acumulados.entrySet()) {
                Map<String, String> dele = votoPorDeputado.getOrDefault(item.getKey(), Map.of());
                int[] contagem = new int[3];
                Map<String, Integer> porTipo = new TreeMap<>();
                for (String idVotacao : nominais) {
                    Votacao votacao = votacoes.get(idVotacao);
                    if (votacao == null || !"PLEN".equals(votacao.orgao()) || votacao.dataHora() == null) {
                        continue;
                    }
                    LocalDateTime instante = instante(votacao.dataHora());
                    boolean emExercicio = exercicio.get(item.getKey()).stream().anyMatch(i -> i.contem(instante));
                    if (!emExercicio) {
                        continue;
                    }
                    contagem[0]++;
                    String voto = dele.get(idVotacao);
                    if (voto == null) {
                        contagem[2]++;
                    } else {
                        porTipo.merge(voto, 1, Integer::sum);
                        if (VOTO_REGISTRADO.contains(voto)) {
                            contagem[1]++;
                        }
                    }
                }
                if (contagem[0] > 0) {
                    item.getValue().participacao.put(periodo, contagem);
                    item.getValue().porTipo.put(periodo, porTipo);
                }
            }
            usadas.add(FonteUsada.de("camara-arquivos", arqVotos));
            usadas.add(FonteUsada.de("camara-arquivos", arqVotacoes));
            if (arqOrientacoes != null) {
                usadas.add(FonteUsada.de("camara-arquivos", arqOrientacoes));
            }
        }
        fontes.put("participacao_votacoes", usadas);
        List<FonteUsada> dosVotos = new ArrayList<>(usadas);
        dosVotos.addAll(arquivosDosBlocos);
        fontes.put("votos", dosVotos);
        return dadosDasVotacoes;
    }

    /** Assinatura de uma matéria, com o id do deputado quando é de um. */
    private record Assinatura(String nome, String deputado, int ordem, boolean proponente) {
    }

    /** Autoria de cada matéria votada (ADR-0155): do arquivo anual e, para a apresentada antes da cobertura, da consulta dela. */
    static Map<String, Autoria> autoriasDasMaterias(Contexto ctx, Cobertura cobertura, Set<String> materias) {
        Map<String, Autoria> autorias = new HashMap<>();
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arquivo = doAno(ctx, "arquivos/proposicoesAutores-" + ano + ".json", ano);
            Map<String, List<Assinatura>> doAno = new HashMap<>();
            paraCada(ctx, arquivo, a -> {
                String id = Json.texto(a, "idProposicao");
                if (materias.contains(id)) {
                    doAno.computeIfAbsent(id, k -> new ArrayList<>()).add(assinatura(a, "nomeAutor", Json.texto(a, "idDeputadoAutor")));
                }
            });
            doAno.forEach((id, assinaturas) -> autorias.put(id, autoria(assinaturas, Prov.de("camara-arquivos", MATERIAS + id, arquivo))));
        }
        for (String id : materias) {
            Coleta.Arquivo arquivo = autorias.containsKey(id) ? null : Coleta.doPeriodo(ctx, "camara", autores(id), true);
            if (arquivo != null) {
                List<Assinatura> assinaturas = new ArrayList<>();
                for (JsonNode a : Json.ler(Coleta.caminho(ctx, arquivo)).path("dados")) {
                    String uri = String.valueOf(Json.texto(a, "uri"));
                    assinaturas.add(assinatura(a, "nome", uri.contains("/deputados/") ? uri.substring(uri.lastIndexOf('/') + 1) : null));
                }
                autorias.put(id, autoria(assinaturas, Prov.de("camara-api", MATERIAS + id, arquivo)));
            }
        }
        return autorias;
    }

    private static Assinatura assinatura(JsonNode a, String campoDoNome, String deputado) {
        Integer ordem = Json.inteiro(a, "ordemAssinatura");
        return new Assinatura(Json.texto(a, campoDoNome), deputado, ordem == null ? Integer.MAX_VALUE : ordem, "1".equals(Json.texto(a, "proponente")));
    }

    /** Os proponentes, na ordem da assinatura. Os outros são apoiadores. Se a fonte não aponta nenhum proponente, todos são autores. */
    private static Autoria autoria(List<Assinatura> assinaturas, Prov prov) {
        List<Assinatura> emOrdem = assinaturas.stream().sorted(Comparator.comparingInt(Assinatura::ordem)).toList();
        List<Assinatura> proponentes = emOrdem.stream().filter(Assinatura::proponente).toList();
        List<Assinatura> autores = proponentes.isEmpty() ? emOrdem : proponentes;
        return Autoria.de(autores.stream().map(a -> new Autor(a.nome(), a.deputado() == null ? null : "camara:" + a.deputado())).toList(),
                emOrdem.size() - autores.size(), prov);
    }

    /** Temas de cada matéria votada (ADR-0154). A página da matéria não os mostra: o endereço é o da API. */
    static Map<String, Temas> temasDasMaterias(Contexto ctx, Set<String> materias) {
        Map<String, Temas> temas = new HashMap<>();
        for (int ano : anosDasMaterias(ctx)) {
            Coleta.Arquivo arquivo = Coleta.doPeriodo(ctx, "camara", temas(ano), true);
            Map<String, List<String>> doAno = new HashMap<>();
            lerTemas(ctx, arquivo, materias, doAno);
            doAno.forEach((id, nomes) -> temas.put(id,
                    new Temas(nomes, Prov.de("camara-arquivos", API + "/proposicoes/" + id + "/temas", arquivo))));
        }
        return temas;
    }

    /** Junta os temas das proposições pedidas, na ordem do arquivo da fonte. */
    private static void lerTemas(Contexto ctx, Coleta.Arquivo arquivo, Set<String> pedidas, Map<String, List<String>> temas) {
        paraCada(ctx, arquivo, t -> {
            String uri = Json.texto(t, "uriProposicao");
            String id = uri == null ? null : uri.substring(uri.lastIndexOf('/') + 1);
            String tema = Json.texto(t, "tema");
            if (pedidas.contains(id) && tema != null) {
                List<String> daProposicao = temas.computeIfAbsent(id, k -> new ArrayList<>());
                if (!daProposicao.contains(tema)) {
                    daProposicao.add(tema);
                }
            }
        });
    }

    private static void despesas(Contexto ctx, Cobertura cobertura, Map<String, Acumulado> acumulados,
                                 Map<String, List<FonteUsada>> fontes) {
        List<FonteUsada> usadas = new ArrayList<>();
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = doAno(ctx, cota(ano), ano);
            if (arq == null) {
                continue;
            }
            Prov prov = Prov.de("camara-cotas", arq.url(), arq);
            Json.paraCadaNoZip(Coleta.caminho(ctx, arq), "dados", d -> {
                Acumulado a = acumulados.get(Json.texto(d, "idDeputado"));
                if (a == null) {
                    return;
                }
                Despesa despesa = despesa(d, prov);
                if (despesa != null) {
                    a.despesas.add(despesa);
                }
            });
            usadas.add(FonteUsada.de("camara-cotas", arq));
        }
        fontes.put("despesas", usadas);
    }

    /** Registro da cota já sem CPF do deputado, de fornecedor pessoa física e de passageiro. */
    static Despesa despesa(JsonNode d, Prov prov) {
        Integer ano = Json.inteiro(d, "ano");
        Integer mes = Json.inteiro(d, "mes");
        BigDecimal valor = valorDaCota(d);
        if (ano == null || mes == null || mes < 1 || mes > 12 || valor == null) {
            return null;
        }
        String emissao = Json.texto(d, "dataEmissao");
        return new Despesa(emissao == null || emissao.length() < 10 ? null : LocalDate.parse(emissao.substring(0, 10)),
                ano, mes, primeiro(Json.texto(d, "descricao"), "sem categoria na fonte"),
                Guarda.semCpf(Json.texto(d, "fornecedor")), Texto.cnpj(Json.texto(d, "cnpjCPF")), valor,
                Json.texto(d, "numero"), Json.texto(d, "urlDocumento"), prov);
    }

    /**
     * Valor do gasto (ADR-0157). O sinal do arquivo não separa gasto de devolução: em 2026-12-21 a Câmara o trocou em tudo,
     * menos nas passagens que emite. O portal dela soma todos os gastos e só desconta o bilhete devolvido.
     */
    private static BigDecimal valorDaCota(JsonNode d) {
        BigDecimal valor = Texto.valor(Json.texto(d, "valorLiquido"));
        return valor == null || PASSAGENS_DA_CASA.contains(Json.texto(d, "numeroSubCota")) ? valor : valor.abs();
    }

    private static void proposicoes(Contexto ctx, Cobertura cobertura, Map<String, Acumulado> acumulados,
                                    Map<String, List<FonteUsada>> fontes) {
        record Autoria(String deputado, String proposicao, Integer ordem, Boolean proponente) {
        }
        List<Autoria> autorias = new ArrayList<>();
        Set<String> necessarias = new HashSet<>();
        Map<String, Integer> proponentes = new HashMap<>();
        List<FonteUsada> usadas = new ArrayList<>();
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = doAno(ctx, "arquivos/proposicoesAutores-" + ano + ".json", ano);
            if (arq == null) {
                continue;
            }
            Json.paraCada(Coleta.caminho(ctx, arq), "dados", a -> {
                if ("1".equals(Json.texto(a, "proponente"))) {
                    proponentes.merge(Json.texto(a, "idProposicao"), 1, Integer::sum);
                }
                String deputado = Json.texto(a, "idDeputadoAutor");
                if (deputado != null && acumulados.containsKey(deputado)) {
                    String proposicao = Json.texto(a, "idProposicao");
                    String proponente = Json.texto(a, "proponente");
                    autorias.add(new Autoria(deputado, proposicao, Json.inteiro(a, "ordemAssinatura"),
                            proponente == null ? null : "1".equals(proponente)));
                    necessarias.add(proposicao);
                }
            });
            usadas.add(FonteUsada.de("camara-arquivos", arq));
        }
        Map<String, JsonNode> dados = new HashMap<>();
        Map<String, List<String>> temas = new HashMap<>();
        Map<String, Coleta.Arquivo> origem = new HashMap<>();
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = doAno(ctx, "arquivos/proposicoes-" + ano + ".json", ano);
            if (arq == null) {
                continue;
            }
            Json.paraCada(Coleta.caminho(ctx, arq), "dados", p -> {
                String id = Json.texto(p, "id");
                if (necessarias.contains(id)) {
                    dados.put(id, p);
                    origem.put(id, arq);
                }
            });
            Coleta.Arquivo arqTemas = doAno(ctx, temas(ano), ano);
            lerTemas(ctx, arqTemas, necessarias, temas);
            usadas.add(FonteUsada.de("camara-arquivos", arq));
            if (arqTemas != null) {
                usadas.add(FonteUsada.de("camara-arquivos", arqTemas));
            }
        }
        for (Autoria autoria : autorias) {
            JsonNode p = dados.get(autoria.proposicao());
            if (p == null) {
                continue;
            }
            String tipo = Json.texto(p, "siglaTipo");
            Integer numero = Json.inteiro(p, "numero");
            Integer ano = Json.inteiro(p, "ano");
            Acumulado autor = acumulados.get(autoria.deputado());
            if (autor == null) {
                continue;
            }
            JsonNode status = p.path("ultimoStatus");
            String situacao = Json.texto(status, "descricaoSituacao");
            autor.proposicoes.add(new Proposicao(autoria.proposicao(), tipo, numero, ano,
                    tipo + " " + numero + "/" + ano, Texto.semEntidades(Json.texto(p, "ementa")),
                    situacao, temas.getOrDefault(autoria.proposicao(), List.of()),
                    Json.texto(p, "dataApresentacao"), autoria.ordem(), autoria.proponente(),
                    Json.texto(p, "urlInteiroTeor"),
                    Prov.de("camara-arquivos", API + "/proposicoes/" + autoria.proposicao(), origem.get(autoria.proposicao())))
                    .comDestino(DestinoDoProjeto.naCamara(tipo, situacao, Json.texto(status, "despacho"), Json.texto(p, "uriPropPrincipal") != null),
                            proponentes.getOrDefault(autoria.proposicao(), 0)));
        }
        fontes.put("proposicoes", usadas);
    }

    private static void eventos(Contexto ctx, Cobertura cobertura, Map<String, Acumulado> acumulados,
                                Map<String, List<FonteUsada>> fontes) {
        List<FonteUsada> usadas = new ArrayList<>();
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Map<String, JsonNode> eventos = new HashMap<>();
            Coleta.Arquivo arqEventos = doAno(ctx, "arquivos/eventos-" + ano + ".json", ano);
            Coleta.Arquivo arqPresenca = doAno(ctx, "arquivos/eventosPresencaDeputados-" + ano + ".json", ano);
            if (arqEventos == null || arqPresenca == null) {
                continue;
            }
            Json.paraCada(Coleta.caminho(ctx, arqEventos), "dados", e -> eventos.put(Json.texto(e, "id"), e));
            Map<String, String> orgaos = new HashMap<>();
            paraCada(ctx, doAno(ctx, "arquivos/eventosOrgaos-" + ano + ".json", ano),
                    o -> orgaos.putIfAbsent(Json.texto(o, "idEvento"), Json.texto(o, "siglaOrgao")));
            Json.paraCada(Coleta.caminho(ctx, arqPresenca), "dados", p -> {
                Acumulado a = acumulados.get(Json.texto(p, "idDeputado"));
                String idEvento = Json.texto(p, "idEvento");
                if (a == null) {
                    return;
                }
                JsonNode e = eventos.get(idEvento);
                a.eventos.add(new Evento(idEvento, primeiro(Json.texto(p, "dataHoraInicio"), e == null ? null : Json.texto(e, "dataHoraInicio")),
                        e == null ? null : Json.texto(e, "descricaoTipo"), e == null ? null : Texto.semEntidades(Json.texto(e, "descricao")),
                        orgaos.get(idEvento), e == null ? null : Json.texto(e, "situacao"), "registrada",
                        Prov.de("camara-arquivos", API + "/eventos/" + idEvento, arqPresenca)));
            });
            usadas.add(FonteUsada.de("camara-arquivos", arqPresenca));
            usadas.add(FonteUsada.de("camara-arquivos", arqEventos));
        }
        fontes.put("eventos", usadas);
    }

    private static void orgaos(Contexto ctx, Cobertura cobertura, Map<String, Acumulado> acumulados,
                               Map<String, List<FonteUsada>> fontes) {
        List<FonteUsada> usadas = new ArrayList<>();
        for (Legislatura leg : cobertura.legislaturas()) {
            Coleta.Arquivo arq = Coleta.doPeriodo(ctx, "camara", "arquivos/orgaosDeputados-L" + leg.id() + ".json",
                    leg == cobertura.atual());
            if (arq == null) {
                continue;
            }
            Json.paraCada(Coleta.caminho(ctx, arq), "dados", o -> {
                String uri = Json.texto(o, "uriDeputado");
                Acumulado a = uri == null ? null : acumulados.get(uri.substring(uri.lastIndexOf('/') + 1));
                if (a == null || !a.chavesOrgao.add(chaveOrgao(o))) {
                    return;
                }
                a.orgaos.add(new OrgaoOuFrente("orgao", primeiro(Json.texto(o, "nomeOrgao"), Json.texto(o, "siglaOrgao")),
                        Json.texto(o, "siglaOrgao"), Json.texto(o, "cargo"), data(Json.texto(o, "dataInicio")),
                        data(Json.texto(o, "dataFim")), Prov.de("camara-arquivos", Json.texto(o, "uriOrgao"), arq)));
            });
            usadas.add(FonteUsada.de("camara-arquivos", arq));
        }
        fontes.put("orgaos_e_frentes", usadas);
    }

    /**
     * O cargo que atravessa a troca de legislatura vem igual no arquivo das duas (ADR-0068).
     * Mesmo órgão, cargo, início e fim é o mesmo registro.
     */
    static String chaveOrgao(JsonNode o) {
        StringBuilder chave = new StringBuilder();
        for (String campo : List.of("uriOrgao", "siglaOrgao", "cargo", "dataInicio", "dataFim")) {
            chave.append(Json.texto(o, campo)).append('|');
        }
        return chave.toString();
    }

    /** Frentes são dado complementar: sem coleta do deputado, a lista fica vazia (coleta parcial). */
    private static List<OrgaoOuFrente> frentes(Contexto ctx, String id, Cobertura cobertura) {
        List<OrgaoOuFrente> frentes = new ArrayList<>();
        Coleta.Arquivo arq = Coleta.metadados(ctx, "camara", "frentes/" + id + ".json");
        if (arq == null) {
            return frentes;
        }
        for (JsonNode f : Json.ler(Coleta.caminho(ctx, arq)).path("dados")) {
            if (cobertura.contem(Json.inteiro(f, "idLegislatura"))) {
                frentes.add(new OrgaoOuFrente("frente", Json.texto(f, "titulo"), null, null, null, null,
                        Prov.de("camara-api", API + "/frentes/" + Json.texto(f, "id"), arq)));
            }
        }
        return frentes;
    }

    private static List<Discurso> discursos(Contexto ctx, String id, Cobertura cobertura, Map<String, List<FonteUsada>> fontes) {
        List<Discurso> discursos = new ArrayList<>();
        List<FonteUsada> usadas = new ArrayList<>();
        for (int ano = cobertura.inicio().getYear(); ano <= ctx.hoje().getYear(); ano++) {
            for (int pagina = 1; ; pagina++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "camara", discursos(id, ano, pagina));
                if (arq == null) {
                    break;
                }
                JsonNode conteudo = Json.ler(Coleta.caminho(ctx, arq));
                for (JsonNode d : conteudo.path("dados")) {
                    String inicio = Json.texto(d, "dataHoraInicio");
                    String dia = inicio == null ? null : inicio.substring(0, 10);
                    discursos.add(new Discurso(inicio, Json.texto(d, "tipoDiscurso"), Json.texto(d.path("faseEvento"), "titulo"),
                            Texto.semEntidades(Json.texto(d, "sumario")), Json.texto(d, "urlTexto"),
                            Prov.de("camara-api", API + "/deputados/" + id + "/discursos?dataInicio=" + dia + "&dataFim=" + dia, arq)));
                }
                if (pagina == 1) {
                    usadas.add(FonteUsada.de("camara-api", arq));
                }
                if (proxima(conteudo) == null) {
                    break;
                }
            }
        }
        fontes.put("discursos", usadas);
        return discursos;
    }

    private static String identificacao(JsonNode proposicao) {
        String titulo = Json.texto(proposicao, "titulo");
        if (titulo != null) {
            return titulo;
        }
        String sigla = Json.texto(proposicao, "siglaTipo");
        return sigla == null ? null : sigla + " " + Json.texto(proposicao, "numero") + "/" + Json.texto(proposicao, "ano");
    }

    private static LocalDateTime instante(String dataHora) {
        return dataHora.length() == 10 ? LocalDate.parse(dataHora).atStartOfDay() : LocalDateTime.parse(dataHora);
    }

    private static LocalDate data(String texto) {
        return texto == null || texto.length() < 10 ? null : LocalDate.parse(texto.substring(0, 10));
    }

    private static Coleta.Arquivo doAno(Contexto ctx, String relativo, int ano) {
        return Coleta.doPeriodo(ctx, "camara", relativo, ano == ctx.hoje().getYear());
    }

    /** Registros de um arquivo que pode faltar no período corrente. */
    private static void paraCada(Contexto ctx, Coleta.Arquivo arquivo, Consumer<JsonNode> acao) {
        if (arquivo != null) {
            Json.paraCada(Coleta.caminho(ctx, arquivo), "dados", acao);
        }
    }

    private static Path caminho(Contexto ctx, String relativo) {
        return Coleta.caminho(ctx, arquivo(ctx, relativo));
    }

    private static Coleta.Arquivo arquivo(Contexto ctx, String relativo) {
        Coleta.Arquivo arquivo = Coleta.metadados(ctx, "camara", relativo);
        if (arquivo == null) {
            throw new IllegalStateException("arquivo bruto ausente: raw/camara/" + relativo + " (rode fetch camara)");
        }
        return arquivo;
    }

    private static String primeiro(String a, String b) {
        return a != null ? a : b;
    }
}
