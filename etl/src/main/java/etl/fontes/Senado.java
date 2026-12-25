package etl.fontes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.TreeSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.CustoDoMandato;
import etl.Csv;
import etl.DestinoDoProjeto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Ligacao;
import etl.Meta;
import etl.Orientacao;
import etl.Registros.Autor;
import etl.Registros.Autoria;
import etl.Registros.DadosDaVotacao;
import etl.Registros.Despesa;
import etl.Registros.Discurso;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Senado Federal: dados abertos legislativos e CEAPS (docs/FONTES.md). */
public final class Senado implements Fonte {

    static final String API = "https://legis.senado.leg.br/dadosabertos";
    static final String CEAPS = "https://www.senado.leg.br/transparencia/LAI/verba";
    static final String RECURSOS = "https://adm.senado.gov.br/adm-dadosabertos/api/v1/senadores/";
    /** Página da matéria no portal do Senado, pelo código. */
    static final String MATERIAS = "https://www25.senado.leg.br/web/atividade/materias/-/materia/";
    private static final String JSON = "application/json";
    /** Árvore de classes temáticas dos processos (ADR-0154). */
    private static final String CLASSES = "classes.json";
    /** Mensagem, ofício e projeto de decreto legislativo: a casa não os classifica, ou nem sempre, e a lista por classe não os traz. */
    private static final List<String> TIPOS_SEM_CLASSE = List.of("MSF", "OFS", "PDL");
    private static final Pattern ENTRE_AUTORES = Pattern.compile("(?<=\\)), |, (?=Senador)|(?<=\\)) e (?=outros)");
    private static final Pattern SENADOR = Pattern.compile("(?:Senadora? )?(.+) \\([^()]+/[A-Z]{2}\\)");
    private static final int CADEIRAS = 81;
    private static final DateTimeFormatter COMPACTA = DateTimeFormatter.BASIC_ISO_DATE;
    private static final Set<String> VOTO_REGISTRADO = Set.of("Sim", "Não", "Abstenção", "Obstrução", "Votou");

    record Legislatura(int numero, LocalDate inicio, LocalDate fim) {
    }

    @Override
    public String nome() {
        return "senado";
    }

    // ---------------------------------------------------------------- fetch

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        Coleta.Arquivo lista = coleta.obterDerivado(API + "/senador/lista/atual", "senadores.json", JSON, Politica.SEMPRE,
                Coleta.comAoMenos(CADEIRAS / 2, "senadores em exercício", r -> parlamentares(r).size()));
        if (lista == null) {
            lista = arquivo(ctx, "senadores.json");
        }
        List<JsonNode> atuais = parlamentares(Json.ler(Coleta.caminho(ctx, lista)));
        Legislatura leg = legislatura(atuais, ctx.hoje());
        // Quem exerceu mandato desde a primeira legislatura coberta continua no arquivo (ADR-0006).
        List<JsonNode> porLegislatura = new ArrayList<>();
        for (int numero = Camara.PRIMEIRA_LEGISLATURA; numero <= leg.numero(); numero++) {
            String url = API + "/senador/lista/legislatura/" + numero;
            String caminho = "legislaturas/" + numero + ".json";
            if (numero < leg.numero()) {
                Coleta.Arquivo arq = coleta.obter(url, caminho, JSON, Politica.SE_AUSENTE);
                porLegislatura.addAll(daLegislatura(Json.ler(Coleta.caminho(ctx, arq))));
                continue;
            }
            // No dia da posse, a lista da legislatura nova pode não existir (ADR-0105).
            Coleta.Arquivo arq = coleta.obterOuVazio(url, caminho, JSON, Politica.SEMPRE);
            if (arq != null && arq.bytes() > 0) {
                porLegislatura.addAll(daLegislatura(Json.ler(Coleta.caminho(ctx, arq))));
            }
        }
        LocalDate inicio = inicioDaCobertura(porLegislatura);
        Map<String, JsonNode> membros = membros(atuais, porLegislatura, inicio, ctx.hoje());
        Set<String> emExercicio = codigos(atuais);
        coleta.contar("senadores", atuais.size());
        coleta.contar("senadores_fora_de_exercicio", membros.size() - atuais.size());

        YearMonth atual = YearMonth.from(ctx.hoje());
        for (YearMonth mes = YearMonth.from(inicio); !mes.isAfter(atual); mes = mes.plusMonths(1)) {
            Politica politica = mes.isBefore(atual.minusMonths(1)) ? Politica.SE_AUSENTE : Politica.SEMPRE;
            LocalDate de = mes.atDay(1).isBefore(inicio) ? inicio : mes.atDay(1);
            LocalDate ate = mes.equals(atual) ? ctx.hoje() : mes.atEndOfMonth();
            coleta.obter(API + "/votacao?dataInicio=" + de + "&dataFim=" + ate, "votacao/" + mes + ".json", JSON, politica);
            coleta.obter(API + "/plenario/votacao/orientacaoBancada/" + de.format(COMPACTA) + "/" + ate.format(COMPACTA),
                    "orientacao/" + mes + ".json", JSON, politica);
        }
        for (int ano = inicio.getYear(); ano <= atual.getYear(); ano++) {
            String url = CEAPS + "/despesa_ceaps_" + ano + ".csv";
            String caminho = "ceaps/despesa_ceaps_" + ano + ".csv";
            if (ano == atual.getYear()) {
                // O arquivo do ano só aparece depois dos primeiros lançamentos (ADR-0105).
                coleta.obterOuVazio(url, caminho, "*/*", Politica.porAno(ano, ctx.hoje()));
            } else {
                coleta.obter(url, caminho, "*/*", Politica.porAno(ano, ctx.hoje()));
            }
        }

        List<String> falhas = Camara.paraCadaDeputado(new ArrayList<>(membros.keySet()), codigo -> {
            // Dados de quem saiu mudam pouco: renovação semanal.
            Politica dados = emExercicio.contains(codigo) ? Politica.SEMPRE : Politica.SEMANAL;
            coleta.obter(API + "/senador/" + codigo, "senador/" + codigo + ".json", JSON, dados);
            coleta.obter(API + "/senador/" + codigo + "/mandatos", "mandatos/" + codigo + ".json", JSON, dados);
            coleta.obter(API + "/senador/" + codigo + "/comissoes", "comissoes/" + codigo + ".json", JSON, dados);
            // Sem tramitouLegislaturaAtual: o filtro perde autorias do período e, numa legislatura nova, as da anterior.
            coleta.obter(API + "/processo?codigoParlamentarAutor=" + codigo, "processos/" + codigo + ".json", JSON, dados);
            for (int ano = inicio.getYear(); ano <= atual.getYear(); ano++) {
                LocalDate de = ano == inicio.getYear() ? inicio : LocalDate.of(ano, 1, 1);
                LocalDate ate = ano == atual.getYear() ? ctx.hoje() : LocalDate.of(ano, 12, 31);
                coleta.obter(API + "/senador/" + codigo + "/discursos?dataInicio=" + de.format(COMPACTA) + "&dataFim=" + ate.format(COMPACTA),
                        "discursos/" + codigo + "-" + ano + ".json", JSON, Politica.porAno(ano, ctx.hoje()));
            }
        });
        coleta.contar("senadores_com_falha", falhas.size());
        if (!falhas.isEmpty()) {
            throw new IllegalStateException("coleta incompleta para " + falhas.size() + " senador(es): " + falhas.getFirst());
        }
        coletarClasses(ctx, coleta, inicio);
        coletarSemClasse(coleta, inicio);
        // Por último: se o tempo acabar, só o custo do mandato fica para a próxima execução. A API só responde por quem está
        // em exercício; o que foi coletado de quem saiu continua no cache.
        for (String falha : Camara.paraCadaDeputado(new ArrayList<>(emExercicio), codigo -> coletarCusto(ctx, coleta, codigo, inicio))) {
            coleta.falhaParcial("custo", falha);
        }
        coleta.periodo(new Meta.Periodo(inicio, ctx.hoje()));
    }

    /** Recursos utilizados em cada ano de exercício: pessoal, moradia e gastos fora da cota (ADR-0192). */
    private static void coletarCusto(Contexto ctx, Coleta coleta, String codigo, LocalDate inicio) throws Exception {
        Coleta.Arquivo mandatos = Coleta.metadados(ctx, "senado", "mandatos/" + codigo + ".json");
        if (mandatos == null) {
            return;
        }
        JsonNode parlamentar = Json.ler(Coleta.caminho(ctx, mandatos)).path("MandatoParlamentar").path("Parlamentar");
        Set<Integer> anos = new TreeSet<>();
        for (JsonNode e : exercicios(parlamentar, inicio, ctx.hoje())) {
            String fim = Json.texto(e, "DataFim");
            CustoDoMandato.anos(anos, LocalDate.parse(Json.texto(e, "DataInicio")), fim == null ? ctx.hoje() : LocalDate.parse(fim),
                    Math.max(inicio.getYear(), CustoDoMandato.PRIMEIRO_ANO_DO_SENADO));
        }
        for (int ano : anos) {
            // A API responde 200 com zeros para ano sem mandato, por isso só os de exercício são pedidos.
            coleta.obterOuVazio(RECURSOS + codigo + "/recursos-utilizados?ano=" + ano, custo(codigo, ano), JSON,
                    Politica.porAnoSemanal(ano, ctx.hoje()));
        }
    }

    private static String custo(String codigo, int ano) {
        return "custo/" + codigo + "-" + ano + ".json";
    }

    private static List<ObjectNode> custoDoMandato(Contexto ctx, String codigo) {
        List<ObjectNode> anos = new ArrayList<>();
        for (int ano = CustoDoMandato.PRIMEIRO_ANO_DO_SENADO; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "senado", custo(codigo, ano));
            if (arq != null && arq.bytes() > 0) {
                ObjectNode lido = CustoDoMandato.doSenado(Json.ler(Coleta.caminho(ctx, arq)));
                if (lido != null) {
                    anos.add(CustoDoMandato.comProveniencia(lido, "senado", "senado-recursos", arq));
                }
            }
        }
        return anos;
    }

    /** Classe temática de processo, com o caminho desde a de cima: "Política Social", "Saúde", "Saúde Pública". */
    record Classe(String codigo, List<String> caminho) {

        /** Já deliberados desde o início da cobertura. Na mesma pasta dos que tramitam, para os dois renovarem no mesmo dia. */
        String deliberados() {
            return "classes/" + codigo + "/deliberados.json";
        }

        String tramitando() {
            return "classes/" + codigo + "/tramitando.json";
        }
    }

    /**
     * Processos de cada classe temática (ADR-0154). A lista de processos não diz a classe, e a consulta de uma classe não
     * traz os das de baixo. Dado complementar: a falha não derruba a fonte.
     */
    static void coletarClasses(Contexto ctx, Coleta coleta, LocalDate inicio) throws IOException, InterruptedException {
        Coleta.Arquivo arvore = coleta.obterConferido(API + "/processo/classes", CLASSES, JSON, Politica.SEMANAL, baixado -> {
            if (classes(Json.ler(baixado)).isEmpty()) {
                throw new IOException("a lista de classes de processo veio vazia");
            }
        });
        if (arvore == null) {
            return;
        }
        for (Classe classe : classes(Json.ler(Coleta.caminho(ctx, arvore)))) {
            String consulta = API + "/processo?codigoClasse=" + classe.codigo();
            // A lista dos deliberados só cresce: se vier vazia, vale a cópia que tem processo.
            coleta.obterSemPerder(consulta + "&dataInicioDeliberacao=" + inicio, classe.deliberados(), JSON, Politica.SEMANAL_EM_LISTA,
                    baixado -> Json.lista(Json.ler(baixado)).isEmpty());
            coleta.obterOpcional(consulta + "&tramitando=S", classe.tramitando(), JSON, Politica.SEMANAL_EM_LISTA);
        }
    }

    /** Todas as classes da árvore, cada uma depois da de cima. */
    static List<Classe> classes(JsonNode arvore) {
        List<Classe> classes = new ArrayList<>();
        juntarClasses(arvore, List.of(), classes);
        return classes;
    }

    private static void juntarClasses(JsonNode nos, List<String> acima, List<Classe> classes) {
        for (JsonNode no : Json.lista(nos)) {
            List<String> caminho = new ArrayList<>(acima);
            caminho.add(Json.texto(no, "nome"));
            classes.add(new Classe(Json.texto(no, "codigo"), caminho));
            juntarClasses(no.path("filhos"), caminho, classes);
        }
    }

    /** Temas de um processo e a captura mais antiga entre as listas que os deram. */
    record TemasDoProcesso(Set<String> nomes, Instant capturadoEm) {
    }

    /**
     * Temas de cada processo: as classes dele e as de cima, na ordem da árvore. Sem a árvore no cache, null: não dá para
     * dizer que um processo está sem classe.
     */
    static Map<String, TemasDoProcesso> temasDosProcessos(Contexto ctx) {
        Coleta.Arquivo arvore = Coleta.doPeriodo(ctx, "senado", CLASSES, true);
        if (arvore == null) {
            return null;
        }
        Map<String, TemasDoProcesso> temas = new HashMap<>();
        for (Classe classe : classes(Json.ler(Coleta.caminho(ctx, arvore)))) {
            for (String lista : List.of(classe.deliberados(), classe.tramitando())) {
                Coleta.Arquivo arquivo = Coleta.doPeriodo(ctx, "senado", lista, true);
                for (JsonNode processo : arquivo == null ? List.<JsonNode>of() : Json.lista(Json.ler(Coleta.caminho(ctx, arquivo)))) {
                    temas.merge(Json.texto(processo, "id"), new TemasDoProcesso(new LinkedHashSet<>(classe.caminho()), arquivo.capturadoEm()), (a, b) -> {
                        a.nomes().addAll(b.nomes());
                        return b.capturadoEm().isBefore(a.capturadoEm()) ? new TemasDoProcesso(a.nomes(), b.capturadoEm()) : a;
                    });
                }
            }
        }
        return temas;
    }

    /** Processos deliberados dos tipos que as listas por classe não trazem, pela autoria (ADR-0155). A lista só cresce: a vazia não vale. */
    static void coletarSemClasse(Coleta coleta, LocalDate inicio) throws IOException, InterruptedException {
        for (String tipo : TIPOS_SEM_CLASSE) {
            coleta.obterSemPerder(API + "/processo?sigla=" + tipo + "&dataInicioDeliberacao=" + inicio, deliberados(tipo), JSON, Politica.SEMPRE,
                    baixado -> Json.lista(Json.ler(baixado)).isEmpty());
        }
    }

    private static String deliberados(String tipo) {
        return "deliberados/" + tipo + ".json";
    }

    /**
     * Autoria de cada processo votado (ADR-0155), pelo texto da lista de processos. A lista de cada senador diz de quais ele
     * é autor, e é entre eles que o nome do texto escolhe.
     */
    static Map<String, Autoria> autorias(Contexto ctx, Map<String, Materia> votados, Map<String, String> senadores) {
        Map<String, Autoria> autorias = new HashMap<>();
        Map<String, Map<String, String>> autores = new HashMap<>();
        Map<String, JsonNode> processos = new HashMap<>();
        Map<String, Coleta.Arquivo> origem = new HashMap<>();
        for (Coleta.Arquivo arquivo : listasDeProcessos(ctx, senadores.keySet())) {
            String senador = arquivo.caminho().contains("/processos/") ? arquivo.caminho().replaceFirst(".*/", "").replaceFirst("\\..*", "") : null;
            for (JsonNode processo : Json.lista(Json.ler(Coleta.caminho(ctx, arquivo)))) {
                String id = Json.texto(processo, "id");
                if (votados.containsKey(id)) {
                    processos.put(id, processo);
                    origem.put(id, arquivo);
                    if (senador != null) {
                        autores.computeIfAbsent(id, k -> new LinkedHashMap<>()).put(senador, senadores.get(senador));
                    }
                }
            }
        }
        processos.forEach((id, processo) -> {
            Autoria autoria = autoria(Json.texto(processo, "autoria"), autores.getOrDefault(id, Map.of()),
                    Prov.de("senado-api", votados.get(id).prov().urlOrigem(), origem.get(id)));
            if (autoria != null) {
                autorias.put(id, autoria);
            }
        });
        return autorias;
    }

    /** As listas em cache, da captura mais antiga para a mais nova: do processo que está em duas, vale a cópia mais nova. */
    private static List<Coleta.Arquivo> listasDeProcessos(Contexto ctx, Set<String> senadores) {
        List<String> caminhos = new ArrayList<>();
        TIPOS_SEM_CLASSE.forEach(tipo -> caminhos.add(deliberados(tipo)));
        senadores.forEach(codigo -> caminhos.add("processos/" + codigo + ".json"));
        Coleta.Arquivo arvore = Coleta.doPeriodo(ctx, "senado", CLASSES, true);
        for (Classe classe : arvore == null ? List.<Classe>of() : classes(Json.ler(Coleta.caminho(ctx, arvore)))) {
            caminhos.addAll(List.of(classe.deliberados(), classe.tramitando()));
        }
        return caminhos.stream().map(caminho -> Coleta.doPeriodo(ctx, "senado", caminho, true)).filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(Coleta.Arquivo::capturadoEm)).toList();
    }

    /**
     * Autores do texto da fonte: "Comissão Diretora do Senado Federal, Senador Fulano (PT/SP), Senadora Beltrana (MDB/RJ)" ou
     * "Senador Fulano (PT/SP) e outros.". O nome de comissão pode ter vírgula. O partido fica fora, como nas outras casas.
     */
    static Autoria autoria(String texto, Map<String, String> senadores, Prov prov) {
        if (texto == null || texto.startsWith("Autoria não registrada")) {
            return null;
        }
        Map<String, String> livres = new LinkedHashMap<>(senadores);
        List<Autor> autores = new ArrayList<>();
        for (String parte : ENTRE_AUTORES.split(texto)) {
            Matcher m = SENADOR.matcher(parte.strip());
            String codigo = m.matches() ? senador(m.group(1), livres) : null;
            livres.remove(codigo);
            autores.add(new Autor(m.matches() ? m.group(1) : parte.strip().replaceFirst("\\.$", ""), codigo == null ? null : "senado:" + codigo));
        }
        return Autoria.de(autores, 0, prov);
    }

    /** Quantos assinam o processo. Zero quando o texto termina em "e outros" e não diz quantos são. */
    static int quantosAutores(String autoria) {
        return autoria == null || autoria.startsWith("Autoria não registrada") || autoria.replaceFirst("\\.$", "").endsWith(" e outros") ? 0
                : ENTRE_AUTORES.split(autoria).length;
    }

    /**
     * Código do senador, entre os autores do processo: o de nome igual ou o único em que um nome contém o outro. A fonte
     * escreve "Luiz do Carmo" num lugar e "Luiz Carlos do Carmo" no outro, e "Líder do MDB Eduardo Braga" no texto.
     */
    private static String senador(String nome, Map<String, String> senadores) {
        Set<String> palavras = palavras(nome);
        List<String> parecidos = new ArrayList<>();
        for (var senador : senadores.entrySet()) {
            Set<String> dele = palavras(senador.getValue());
            if (dele.equals(palavras)) {
                return senador.getKey();
            }
            if (dele.containsAll(palavras) || palavras.containsAll(dele)) {
                parecidos.add(senador.getKey());
            }
        }
        return parecidos.size() == 1 ? parecidos.getFirst() : null;
    }

    private static Set<String> palavras(String nome) {
        return Set.copyOf(List.of(Texto.normalizarNome(nome).split("[^A-Z0-9]+")));
    }

    static List<JsonNode> parlamentares(JsonNode lista) {
        return Json.lista(lista.path("ListaParlamentarEmExercicio").path("Parlamentares").path("Parlamentar"));
    }

    static List<JsonNode> daLegislatura(JsonNode lista) {
        return Json.lista(lista.path("ListaParlamentarLegislatura").path("Parlamentares").path("Parlamentar"));
    }

    private static Set<String> codigos(List<JsonNode> parlamentares) {
        Set<String> codigos = new HashSet<>();
        parlamentares.forEach(s -> codigos.add(Json.texto(s.path("IdentificacaoParlamentar"), "CodigoParlamentar")));
        return codigos;
    }

    /**
     * Início da cobertura: o da primeira legislatura coberta, lido dos mandatos da lista daquela legislatura,
     * nunca antes de Camara.INICIO_DA_COBERTURA_FEDERAL (ADR-0135).
     */
    static LocalDate inicioDaCobertura(List<JsonNode> porLegislatura) {
        for (JsonNode p : porLegislatura) {
            for (JsonNode m : Json.lista(p.path("Mandatos").path("Mandato"))) {
                for (String campo : List.of("PrimeiraLegislaturaDoMandato", "SegundaLegislaturaDoMandato")) {
                    JsonNode l = m.path(campo);
                    Integer numero = Json.inteiro(l, "NumeroLegislatura");
                    if (numero != null && numero == Camara.PRIMEIRA_LEGISLATURA && Json.texto(l, "DataInicio") != null) {
                        LocalDate inicio = LocalDate.parse(Json.texto(l, "DataInicio"));
                        return inicio.isBefore(Camara.INICIO_DA_COBERTURA_FEDERAL) ? Camara.INICIO_DA_COBERTURA_FEDERAL : inicio;
                    }
                }
            }
        }
        throw new IllegalStateException("início da legislatura " + Camara.PRIMEIRA_LEGISLATURA + " não encontrado nas listas do Senado");
    }

    /**
     * Senadores em exercício e quem exerceu mandato desde o início da cobertura, inclusive suplente que assumiu.
     * Suplente que nunca assumiu fica de fora. Para quem saiu, vale o registro da legislatura mais recente.
     */
    static Map<String, JsonNode> membros(List<JsonNode> atuais, List<JsonNode> porLegislatura, LocalDate inicio, LocalDate hoje) {
        Map<String, JsonNode> membros = new LinkedHashMap<>();
        for (JsonNode s : atuais) {
            membros.put(Json.texto(s.path("IdentificacaoParlamentar"), "CodigoParlamentar"), s);
        }
        Set<String> emExercicio = Set.copyOf(membros.keySet());
        for (JsonNode p : porLegislatura) {
            String codigo = Json.texto(p.path("IdentificacaoParlamentar"), "CodigoParlamentar");
            if (!emExercicio.contains(codigo) && !exercicios(p, inicio, hoje).isEmpty()) {
                membros.put(codigo, p);
            }
        }
        return membros;
    }

    /** Períodos de exercício que tocam o intervalo coberto, do mais antigo ao mais recente. */
    static List<JsonNode> exercicios(JsonNode parlamentar, LocalDate inicio, LocalDate hoje) {
        List<JsonNode> exercicios = new ArrayList<>();
        for (JsonNode m : Json.lista(parlamentar.path("Mandatos").path("Mandato"))) {
            for (JsonNode e : Json.lista(m.path("Exercicios").path("Exercicio"))) {
                String de = Json.texto(e, "DataInicio");
                String ate = Json.texto(e, "DataFim");
                if (de != null && !LocalDate.parse(de).isAfter(hoje) && (ate == null || !LocalDate.parse(ate).isBefore(inicio))) {
                    exercicios.add(e);
                }
            }
        }
        exercicios.sort(Comparator.comparing(e -> Json.texto(e, "DataInicio")));
        return exercicios;
    }

    /** Situação de quem saiu, pelo último período de exercício: data de saída e causa informadas pelo Senado. */
    static String situacaoDeQuemSaiu(JsonNode parlamentar, LocalDate inicio, LocalDate hoje) {
        List<JsonNode> exercicios = exercicios(parlamentar, inicio, hoje);
        JsonNode ultimo = exercicios.isEmpty() ? null : exercicios.getLast();
        String fim = ultimo == null ? null : Json.texto(ultimo, "DataFim");
        if (fim == null) {
            return "Fora de exercício";
        }
        String causa = Json.texto(ultimo, "DescricaoCausaAfastamento");
        return "Fora de exercício desde " + fim + (causa == null ? "" : " (" + causa + ")");
    }

    /** Legislatura que contém a data, lida dos mandatos dos senadores em exercício. */
    static Legislatura legislatura(List<JsonNode> senadores, LocalDate hoje) {
        for (JsonNode s : senadores) {
            for (String campo : List.of("PrimeiraLegislaturaDoMandato", "SegundaLegislaturaDoMandato")) {
                JsonNode l = s.path("Mandato").path(campo);
                String inicio = Json.texto(l, "DataInicio");
                String fim = Json.texto(l, "DataFim");
                if (inicio != null && fim != null && !hoje.isBefore(LocalDate.parse(inicio)) && !hoje.isAfter(LocalDate.parse(fim))) {
                    return new Legislatura(Json.inteiro(l, "NumeroLegislatura"), LocalDate.parse(inicio), LocalDate.parse(fim));
                }
            }
        }
        throw new IllegalStateException("legislatura vigente não encontrada na lista de senadores");
    }

    // ------------------------------------------------------------ normalize

    private static final class Acumulado {
        final List<Voto> votos = new ArrayList<>();
        final List<Despesa> despesas = new ArrayList<>();
        final Map<String, Map<String, Integer>> porTipo = new TreeMap<>();
        final Map<String, int[]> participacao = new TreeMap<>();
    }

    @Override
    public void normalize(Contexto ctx) {
        Coleta.Arquivo arqLista = arquivo(ctx, "senadores.json");
        List<JsonNode> atuais = parlamentares(Json.ler(Coleta.caminho(ctx, arqLista)));
        Legislatura leg = legislatura(atuais, ctx.hoje());
        List<JsonNode> porLegislatura = new ArrayList<>();
        Map<String, Coleta.Arquivo> arqDaLegislatura = new HashMap<>();
        for (int numero = Camara.PRIMEIRA_LEGISLATURA; numero <= leg.numero(); numero++) {
            Coleta.Arquivo arq = Coleta.doPeriodo(ctx, "senado", "legislaturas/" + numero + ".json", numero == leg.numero());
            if (arq == null) {
                continue;
            }
            for (JsonNode p : daLegislatura(Json.ler(Coleta.caminho(ctx, arq)))) {
                porLegislatura.add(p);
                arqDaLegislatura.put(Json.texto(p.path("IdentificacaoParlamentar"), "CodigoParlamentar"), arq);
            }
        }
        LocalDate inicio = inicioDaCobertura(porLegislatura);
        Map<String, JsonNode> membros = membros(atuais, porLegislatura, inicio, ctx.hoje());
        Set<String> emExercicio = codigos(atuais);
        Map<String, Acumulado> acumulados = new LinkedHashMap<>();
        Map<String, String> porNome = new HashMap<>();
        List<Pessoa> pessoas = new ArrayList<>();
        for (var membro : membros.entrySet()) {
            String codigo = membro.getKey();
            JsonNode s = membro.getValue();
            JsonNode id = s.path("IdentificacaoParlamentar");
            boolean atual = emExercicio.contains(codigo);
            acumulados.put(codigo, new Acumulado());
            porNome.put(Texto.normalizarNome(Json.texto(id, "NomeParlamentar")), codigo);
            Prov prov = Prov.de("senado-api", API + "/senador/" + codigo, atual ? arqLista : arqDaLegislatura.get(codigo));
            List<LinkOficial> links = new ArrayList<>();
            String pagina = https(Json.texto(id, "UrlPaginaParlamentar"));
            if (pagina != null) {
                links.add(new LinkOficial("Página no Senado Federal", pagina, prov));
            }
            String particular = Json.texto(id, "UrlPaginaParticular");
            if (particular != null && particular.matches("^https?://\\S+$")) {
                links.add(new LinkOficial("Site informado ao Senado", particular, prov));
            }
            String ufDoMandato = atual ? Json.texto(s.path("Mandato"), "UfParlamentar")
                    : Json.lista(s.path("Mandatos").path("Mandato")).stream().map(m -> Json.texto(m, "UfParlamentar"))
                            .filter(java.util.Objects::nonNull).findFirst().orElse(null);
            pessoas.add(new Pessoa("senado", codigo, Json.texto(id, "NomeParlamentar"), "senador", "federal", "BR",
                    primeiro(Json.texto(id, "UfParlamentar"), ufDoMandato), Json.texto(id, "SiglaPartidoParlamentar"),
                    https(Json.texto(id, "UrlFotoParlamentar")), atual ? "Exercício" : situacaoDeQuemSaiu(s, inicio, ctx.hoje()),
                    atual, links));
        }

        Map<String, List<FonteUsada>> fontes = new LinkedHashMap<>();
        Map<String, TemasDoProcesso> temas = temasDosProcessos(ctx);
        List<DadosDaVotacao> votacoes = votos(ctx, inicio, acumulados, temas, fontes);
        despesas(ctx, inicio, acumulados, porNome, fontes);

        Path saida = ctx.normalizado().resolve("senado");
        for (Pessoa pessoa : pessoas) {
            String codigo = pessoa.idFonte();
            Acumulado a = acumulados.get(codigo);
            Map<String, List<FonteUsada>> fontesDoSenador = new LinkedHashMap<>(fontes);
            List<Participacao> participacao = new ArrayList<>();
            for (var ano : a.participacao.entrySet()) {
                int[] n = ano.getValue();
                participacao.add(new Participacao(ano.getKey(), n[0], n[1], null, a.porTipo.get(ano.getKey()),
                        new Prov("senado-api", API + "/votacao?dataInicio=" + ano.getKey() + "-01-01&dataFim=" + ano.getKey() + "-12-31",
                                fontes.get("votos").getLast().capturadoEm())));
            }
            CustoDoMandato.gravar(saida, codigo, custoDoMandato(ctx, codigo));
            Json.gravar(saida.resolve("blocos").resolve(codigo + ".json"), new Camara.Blocos(
                    mandatos(ctx, codigo, inicio, pessoa.uf(), pessoa.emExercicio() ? "Exercício" : pessoa.situacao(), fontesDoSenador), participacao, a.votos, a.despesas,
                    proposicoes(ctx, codigo, inicio, temas, fontesDoSenador), discursos(ctx, codigo, inicio, fontesDoSenador), List.of(),
                    comissoes(ctx, codigo, inicio, fontesDoSenador), fontesDoSenador));
        }
        Json.gravar(saida.resolve("pessoas.json"), pessoas);
        Json.gravar(saida.resolve("votacoes.json"), comAutoria(ctx, votacoes, pessoas));
        System.out.println("senado: " + pessoas.size() + " senadores normalizados");
    }

    private static List<DadosDaVotacao> comAutoria(Contexto ctx, List<DadosDaVotacao> votacoes, List<Pessoa> pessoas) {
        Map<String, Materia> votados = new HashMap<>();
        votacoes.stream().map(DadosDaVotacao::materia).filter(java.util.Objects::nonNull).forEach(m -> votados.put(m.idFonte(), m));
        Map<String, String> senadores = new LinkedHashMap<>();
        pessoas.forEach(p -> senadores.put(p.idFonte(), p.nome()));
        Map<String, Autoria> autorias = autorias(ctx, votados, senadores);
        return votacoes.stream().map(v -> v.materia() == null ? v
                : new DadosDaVotacao(v.votacaoId(), v.bancadas(), v.materia(), v.temas(), autorias.get(v.materia().idFonte()))).toList();
    }

    private static List<DadosDaVotacao> votos(Contexto ctx, LocalDate inicio, Map<String, Acumulado> acumulados,
                                              Map<String, TemasDoProcesso> temas, Map<String, List<FonteUsada>> fontes) {
        List<FonteUsada> usadas = new ArrayList<>();
        List<DadosDaVotacao> votacoes = new ArrayList<>();
        YearMonth atual = YearMonth.from(ctx.hoje());
        for (YearMonth mes = YearMonth.from(inicio); !mes.isAfter(atual); mes = mes.plusMonths(1)) {
            Coleta.Arquivo arqVotacao = Coleta.doPeriodo(ctx, "senado", "votacao/" + mes + ".json", mes.equals(atual));
            Coleta.Arquivo arqOrientacao = Coleta.doPeriodo(ctx, "senado", "orientacao/" + mes + ".json", mes.equals(atual));
            if (arqVotacao == null || arqOrientacao == null) {
                continue;
            }
            List<JsonNode> votacoesDoMes = Json.lista(Json.ler(Coleta.caminho(ctx, arqVotacao)));
            List<JsonNode> orientacoesDoMes = Json.lista(Json.ler(Coleta.caminho(ctx, arqOrientacao)).path("votacoes"));
            List<Map<String, String>> orientacoesCasadas = orientacoesDasVotacoes(votacoesDoMes, orientacoesDoMes);
            for (int i = 0; i < votacoesDoMes.size(); i++) {
                JsonNode v = votacoesDoMes.get(i);
                String id = Json.texto(v, "codigoSessao") + "-" + Json.texto(v, "codigoSessaoVotacao");
                String data = Json.texto(v, "dataSessao");
                Map<String, String> orientacao = orientacoesCasadas.get(i);
                String codigoMateria = Json.texto(v, "codigoMateria");
                String idProcesso = Json.texto(v, "idProcesso");
                TemasDoProcesso daMateria = temas == null ? null : temas.get(idProcesso);
                votacoes.add(new DadosDaVotacao(id, Orientacao.bancadas(orientacao, Map.of()),
                        Materia.de(idProcesso, Json.texto(v, "ementa"), Prov.de("senado-api", MATERIAS + codigoMateria, arqVotacao)),
                        daMateria == null ? null : new Temas(List.copyOf(daMateria.nomes()),
                                new Prov("senado-api", ondeVerOsTemas(Json.texto(v, "sigla"), codigoMateria, idProcesso), daMateria.capturadoEm())), null));
                String periodo = data == null ? null : data.substring(0, 4);
                for (JsonNode voto : Json.lista(v.path("votos"))) {
                    Acumulado a = acumulados.get(Json.texto(voto, "codigoParlamentar"));
                    if (a == null) {
                        continue;
                    }
                    String sigla = Json.texto(voto, "siglaVotoParlamentar");
                    String partido = Json.texto(voto, "siglaPartidoParlamentar");
                    Orientacao.Casamento doPartido = Orientacao.doPartido(partido, orientacao);
                    a.votos.add(new Voto(id, data, Json.texto(v, "casaSessao"), Json.texto(v, "identificacao"),
                            Texto.semEntidades(Json.texto(v, "descricaoVotacao")), sigla, partido,
                            doPartido == null ? null : doPartido.orientacao(), doPartido == null ? null : doPartido.bancada(),
                            Orientacao.doGoverno(orientacao), Prov.de("senado-api", API + "/votacao?codigoSessao=" + Json.texto(v, "codigoSessao"), arqVotacao)));
                    if (periodo != null) {
                        int[] n = a.participacao.computeIfAbsent(periodo, k -> new int[2]);
                        n[0]++;
                        if (VOTO_REGISTRADO.contains(sigla)) {
                            n[1]++;
                        }
                        a.porTipo.computeIfAbsent(periodo, k -> new TreeMap<>()).merge(sigla == null ? "(vazio na fonte)" : sigla, 1, Integer::sum);
                    }
                }
            }
            usadas.add(FonteUsada.de("senado-api", arqVotacao));
        }
        fontes.put("votos", usadas);
        fontes.put("participacao_votacoes", usadas);
        return votacoes;
    }

    /**
     * A página da matéria mostra as classes no campo Assunto. A da medida provisória é do portal do Congresso, que não as
     * mostra: para ela, o endereço é o do processo no serviço de dados.
     */
    static String ondeVerOsTemas(String sigla, String codigoMateria, String idProcesso) {
        return "MPV".equals(sigla) ? API + "/processo/" + idProcesso : MATERIAS + codigoMateria;
    }

    /**
     * Liga cada votação do mês à orientação de bancada correspondente. Usa {@code sequencialVotacao} quando a fonte o
     * informa; quando vem nulo (comum em 2021), usa a chave única {@code (data, votos Sim, votos Não)} entre os registros
     * não ligados por sequencial, só quando há correspondência um para um (ADR-0139).
     */
    static List<Map<String, String>> orientacoesDasVotacoes(List<JsonNode> votacoes, List<JsonNode> votacoesOrientacao) {
        Map<String, Map<String, String>> porSequencial = new HashMap<>();
        List<Map<String, String>> mapasOrientacao = new ArrayList<>(votacoesOrientacao.size());
        for (JsonNode ov : votacoesOrientacao) {
            Map<String, String> porPartido = new LinkedHashMap<>();
            for (JsonNode o : Json.lista(ov.path("orientacoesLideranca"))) {
                String partido = Json.texto(o, "partido");
                if (partido != null) {
                    porPartido.put(partido, Json.texto(o, "voto"));
                }
            }
            mapasOrientacao.add(porPartido);
            String seq = Json.texto(ov, "sequencialVotacao");
            if (seq != null) {
                porSequencial.put(seq, porPartido);
            }
        }

        List<Map<String, String>> resultado = new ArrayList<>(votacoes.size());
        Set<String> sequenciaisUsados = new HashSet<>();
        Map<String, Integer> votacoesPorChave = new HashMap<>();
        List<String> chavesDasVotacoes = new ArrayList<>(votacoes.size());
        for (JsonNode v : votacoes) {
            String seq = Json.texto(v, "sequencialVotacao");
            if (seq != null) {
                sequenciaisUsados.add(seq);
                resultado.add(porSequencial.getOrDefault(seq, Map.of()));
                chavesDasVotacoes.add(null);
            } else {
                String chave = chavePorPlacarDaVotacao(v);
                chavesDasVotacoes.add(chave);
                if (chave != null) {
                    votacoesPorChave.merge(chave, 1, Integer::sum);
                }
                resultado.add(Map.of());
            }
        }

        Map<String, Integer> orientacoesPorChave = new HashMap<>();
        Map<String, Map<String, String>> porChaveReserva = new HashMap<>();
        for (int i = 0; i < votacoesOrientacao.size(); i++) {
            JsonNode ov = votacoesOrientacao.get(i);
            String seq = Json.texto(ov, "sequencialVotacao");
            if (seq != null && sequenciaisUsados.contains(seq)) {
                continue;
            }
            String chave = chavePorPlacarDaOrientacao(ov);
            if (chave != null) {
                orientacoesPorChave.merge(chave, 1, Integer::sum);
                porChaveReserva.put(chave, mapasOrientacao.get(i));
            }
        }

        for (int i = 0; i < votacoes.size(); i++) {
            String chave = chavesDasVotacoes.get(i);
            if (chave != null && votacoesPorChave.getOrDefault(chave, 0) == 1
                    && orientacoesPorChave.getOrDefault(chave, 0) == 1) {
                resultado.set(i, porChaveReserva.get(chave));
            }
        }
        return resultado;
    }

    private static String chavePorPlacarDaVotacao(JsonNode v) {
        String data = Json.texto(v, "dataSessao");
        if (data == null || data.length() < 10) {
            return null;
        }
        int sim = 0;
        int nao = 0;
        for (JsonNode voto : Json.lista(v.path("votos"))) {
            String sigla = Texto.normalizarNome(Json.texto(voto, "siglaVotoParlamentar"));
            if ("SIM".equals(sigla)) {
                sim++;
            } else if ("NAO".equals(sigla)) {
                nao++;
            }
        }
        return data.substring(0, 10) + "|" + sim + "|" + nao;
    }

    private static String chavePorPlacarDaOrientacao(JsonNode ov) {
        String data = Json.texto(ov, "dataInicioVotacao");
        Integer sim = Json.inteiro(ov, "qtdVotosSim");
        Integer nao = Json.inteiro(ov, "qtdVotosNao");
        if (data == null || data.length() < 10 || sim == null || nao == null) {
            return null;
        }
        return data.substring(0, 10) + "|" + sim + "|" + nao;
    }

    private static void despesas(Contexto ctx, LocalDate inicio, Map<String, Acumulado> acumulados, Map<String, String> porNome,
                                 Map<String, List<FonteUsada>> fontes) {
        List<FonteUsada> usadas = new ArrayList<>();
        Set<String> semCorrespondencia = new HashSet<>();
        Ligacao ligacao = new Ligacao("senado-ceaps", "despesas");
        for (int ano = inicio.getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.doPeriodo(ctx, "senado", "ceaps/despesa_ceaps_" + ano + ".csv", ano == ctx.hoje().getYear());
            if (arq == null) {
                continue;
            }
            Prov prov = Prov.de("senado-ceaps", arq.url(), arq);
            Set<Map<String, String>> vistas = new HashSet<>();
            try (var entrada = Json.abrir(Coleta.caminho(ctx, arq))) {
                Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 1, linha -> {
                    String nome = Texto.normalizarNome(linha.get("SENADOR"));
                    String codigo = ligacao.contar(anoEMes(linha), porNome.get(nome));
                    if (codigo == null) {
                        semCorrespondencia.add(nome);
                        return;
                    }
                    if (!vistas.add(linha)) {
                        return;
                    }
                    Despesa d = despesa(linha, prov);
                    if (d != null) {
                        acumulados.get(codigo).despesas.add(d);
                    }
                });
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            usadas.add(FonteUsada.de("senado-ceaps", arq));
        }
        fontes.put("despesas", usadas);
        ligacao.gravar(ctx, "senado");
        System.out.println("senado: " + semCorrespondencia.size() + " nome(s) do CEAPS sem senador em exercício (ex-senadores ou suplentes fora de exercício)");
    }

    private static String anoEMes(Map<String, String> linha) {
        Integer ano = inteiro(linha.get("ANO"));
        Integer mes = inteiro(linha.get("MES"));
        return ano == null || mes == null ? null : String.format("%d-%02d", ano, mes);
    }

    static Despesa despesa(Map<String, String> linha, Prov prov) {
        Integer ano = inteiro(linha.get("ANO"));
        Integer mes = inteiro(linha.get("MES"));
        BigDecimal valor = Texto.valor(linha.get("VALOR_REEMBOLSADO"));
        if (ano == null || mes == null || mes < 1 || mes > 12 || valor == null) {
            return null;
        }
        String data = Texto.dataBr(linha.get("DATA"));
        return new Despesa(data == null ? null : LocalDate.parse(data), ano, mes,
                primeiro(Texto.vazioParaNulo(linha.get("TIPO_DESPESA")), "sem categoria na fonte"),
                Guarda.semCpf(linha.get("FORNECEDOR")), Texto.cnpj(linha.get("CNPJ_CPF")), valor,
                Texto.vazioParaNulo(linha.get("DOCUMENTO")), null, prov);
    }

    /** Mandatos que chegam ao período coberto. A legislatura é a primeira do mandato. */
    private static List<Mandato> mandatos(Contexto ctx, String codigo, LocalDate coberturaInicio, String uf, String situacao,
                                          Map<String, List<FonteUsada>> fontes) {
        Coleta.Arquivo arq = arquivo(ctx, "mandatos/" + codigo + ".json");
        List<Mandato> mandatos = new ArrayList<>();
        for (JsonNode m : Json.lista(Json.ler(Coleta.caminho(ctx, arq)).path("MandatoParlamentar").path("Parlamentar").path("Mandatos").path("Mandato"))) {
            String inicio = Json.texto(m.path("PrimeiraLegislaturaDoMandato"), "DataInicio");
            String fim = primeiro(Json.texto(m.path("SegundaLegislaturaDoMandato"), "DataFim"), Json.texto(m.path("PrimeiraLegislaturaDoMandato"), "DataFim"));
            if (fim == null || LocalDate.parse(fim).isBefore(coberturaInicio)) {
                continue;
            }
            mandatos.add(new Mandato("senador", "federal", "BR", primeiro(Json.texto(m, "UfParlamentar"), uf),
                    inicio == null ? null : LocalDate.parse(inicio), LocalDate.parse(fim), situacao,
                    Json.texto(m, "DescricaoParticipacao"), Json.inteiro(m.path("PrimeiraLegislaturaDoMandato"), "NumeroLegislatura"),
                    null, null, Prov.de("senado-api", API + "/senador/" + codigo + "/mandatos", arq)));
        }
        fontes.put("mandatos", List.of(FonteUsada.de("senado-api", arq)));
        return mandatos;
    }

    static List<Proposicao> proposicoes(Contexto ctx, String codigo, LocalDate inicio, Map<String, TemasDoProcesso> temas,
                                                Map<String, List<FonteUsada>> fontes) {
        Coleta.Arquivo arq = arquivo(ctx, "processos/" + codigo + ".json");
        List<Proposicao> lista = new ArrayList<>();
        List<JsonNode> processos = Json.lista(Json.ler(Coleta.caminho(ctx, arq))).stream().filter(p -> {
            String apresentacao = Json.texto(p, "dataApresentacao");
            return apresentacao != null && !LocalDate.parse(apresentacao.substring(0, 10)).isBefore(inicio);
        }).toList();
        Set<String> comNorma = new HashSet<>();
        for (JsonNode p : processos) {
            if (Json.texto(p, "normaGerada") != null) {
                comNorma.add(Json.texto(p, "identificacao"));
            }
        }
        for (JsonNode p : processos) {
            String apresentacao = Json.texto(p, "dataApresentacao");
            String identificacao = Json.texto(p, "identificacao");
            String[] partes = identificacao == null ? new String[0] : identificacao.split("[ /]");
            String tipo = partes.length > 0 ? partes[0] : null;
            // "PL 1/2019 (Substitutivo-CD)" é a volta do PL 1/2019. Com os dois na lista, a mesma lei apareceria duas vezes.
            boolean voltaDeOutro = identificacao != null && identificacao.contains(" (") && comNorma.contains(identificacao.replaceFirst(" \\(.*", ""));
            DestinoDoProjeto destino = voltaDeOutro ? DestinoDoProjeto.SEM_DESTINO
                    : DestinoDoProjeto.noSenado(tipo, Json.texto(p, "situacaoAtual"), Json.texto(p, "normaGerada"),
                            Json.texto(p, "siglaTipoDeliberacao"), "Sim".equals(Json.texto(p, "tramitando")));
            lista.add(new Proposicao(Json.texto(p, "id"), tipo,
                    partes.length > 1 ? inteiro(partes[1]) : null, partes.length > 2 ? inteiro(partes[2]) : null,
                    primeiro(identificacao, "processo " + Json.texto(p, "id")), Texto.semEntidades(Json.texto(p, "ementa")),
                    Json.texto(p, "situacaoAtual"), temasDaProposicao(temas, Json.texto(p, "id")), apresentacao, null, null,
                    Json.texto(p, "urlDocumento"),
                    Prov.de("senado-api", API + "/processo/" + Json.texto(p, "id"), arq)).comDestino(destino, quantosAutores(Json.texto(p, "autoria"))));
        }
        List<FonteUsada> usadas = new ArrayList<>(List.of(FonteUsada.de("senado-api", arq)));
        if (temas != null) {
            usadas.add(FonteUsada.de("senado-api", arquivo(ctx, CLASSES)));
        }
        fontes.put("proposicoes", usadas);
        return lista;
    }

    /** Vazio: o Senado não classifica a proposição. Null: a classificação não foi coletada. */
    private static List<String> temasDaProposicao(Map<String, TemasDoProcesso> temas, String processo) {
        if (temas == null) {
            return null;
        }
        TemasDoProcesso dela = temas.get(processo);
        return dela == null ? List.of() : List.copyOf(dela.nomes());
    }

    private static List<Discurso> discursos(Contexto ctx, String codigo, LocalDate inicio, Map<String, List<FonteUsada>> fontes) {
        List<Discurso> lista = new ArrayList<>();
        List<FonteUsada> usadas = new ArrayList<>();
        for (int ano = inicio.getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.doPeriodo(ctx, "senado", "discursos/" + codigo + "-" + ano + ".json", ano == ctx.hoje().getYear());
            if (arq == null) {
                continue;
            }
            JsonNode raiz = Json.ler(Coleta.caminho(ctx, arq)).path("DiscursosParlamentar").path("Parlamentar");
            for (JsonNode d : Json.lista(raiz.path("Pronunciamentos").path("Pronunciamento"))) {
                String data = Json.texto(d, "DataPronunciamento");
                String compacta = data == null ? "" : data.replace("-", "");
                lista.add(new Discurso(data, Json.texto(d.path("TipoUsoPalavra"), "Descricao"), null,
                        Texto.semEntidades(Json.texto(d, "TextoResumo")), Json.texto(d, "UrlTexto"),
                        Prov.de("senado-api", API + "/senador/" + codigo + "/discursos?dataInicio=" + compacta + "&dataFim=" + compacta, arq)));
            }
            usadas.add(FonteUsada.de("senado-api", arq));
        }
        fontes.put("discursos", usadas);
        return lista;
    }

    private static List<OrgaoOuFrente> comissoes(Contexto ctx, String codigo, LocalDate coberturaInicio, Map<String, List<FonteUsada>> fontes) {
        Coleta.Arquivo arq = arquivo(ctx, "comissoes/" + codigo + ".json");
        List<OrgaoOuFrente> lista = new ArrayList<>();
        JsonNode raiz = Json.ler(Coleta.caminho(ctx, arq)).path("MembroComissaoParlamentar").path("Parlamentar");
        for (JsonNode c : Json.lista(raiz.path("MembroComissoes").path("Comissao"))) {
            String fim = Json.texto(c, "DataFim");
            if (fim != null && LocalDate.parse(fim.substring(0, 10)).isBefore(coberturaInicio)) {
                continue;
            }
            JsonNode id = c.path("IdentificacaoComissao");
            String inicio = Json.texto(c, "DataInicio");
            lista.add(new OrgaoOuFrente("comissao", primeiro(Json.texto(id, "NomeComissao"), Json.texto(id, "SiglaComissao")),
                    Json.texto(id, "SiglaComissao"), Json.texto(c, "DescricaoParticipacao"),
                    inicio == null ? null : LocalDate.parse(inicio.substring(0, 10)), fim == null ? null : LocalDate.parse(fim.substring(0, 10)),
                    Prov.de("senado-api", API + "/senador/" + codigo + "/comissoes", arq)));
        }
        fontes.put("orgaos_e_frentes", List.of(FonteUsada.de("senado-api", arq)));
        return lista;
    }

    /** As URLs de foto e de página vêm em http; o mesmo endereço responde em https (redirecionamento oficial). */
    static String https(String url) {
        return url == null ? null : url.replaceFirst("^http://", "https://");
    }

    private static Integer inteiro(String texto) {
        try {
            return texto == null ? null : Integer.valueOf(texto.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Coleta.Arquivo arquivo(Contexto ctx, String relativo) {
        Coleta.Arquivo arquivo = Coleta.metadados(ctx, "senado", relativo);
        if (arquivo == null) {
            throw new IllegalStateException("arquivo bruto ausente: raw/senado/" + relativo + " (rode fetch senado)");
        }
        return arquivo;
    }

    private static String primeiro(String a, String b) {
        return a != null ? a : b;
    }
}
