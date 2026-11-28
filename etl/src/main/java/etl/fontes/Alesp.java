package etl.fontes;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Registros.Despesa;
import etl.Registros.Evento;
import etl.Registros.FonteUsada;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Participacao;
import etl.Registros.Pessoa;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Registros.Voto;
import etl.Texto;
import etl.Xml;

/**
 * Adaptador da Assembleia Legislativa do Estado de São Paulo (ALESP) (ADR-0013).
 * Coleta parlamentares da 19ª (2019 a 2023) e 20ª (2023 a 2027) legislaturas,
 * despesas de verba de gabinete, comissões permanentes e votações.
 */
public final class Alesp implements Fonte {

    public static final String FONTE_DEPUTADOS = "alesp-deputados";
    public static final String FONTE_DESPESAS = "alesp-despesas";
    public static final String FONTE_COMISSOES = "alesp-comissoes";
    public static final String FONTE_COMISSOES_REUNIOES = "alesp-comissoes-reunioes";
    public static final String FONTE_COMISSOES_VOTACOES = "alesp-comissoes-votacoes";
    public static final String FONTE_COMISSOES_PRESENCA = "alesp-comissoes-presenca";
    public static final String FONTE_PROPOSITURAS = "alesp-proposituras";

    public static final String UF = "SP";
    public static final String API = "https://legis-api-portal-prd.al.sp.gov.br";
    /** Repositório anterior. Responde 503 desde novembro de 2026; o cache ainda pode ter os arquivos dele (ADR-0094). */
    public static final String REPO = "https://www.al.sp.gov.br/repositorioDados";
    /**
     * Arquivos do portal de dados abertos (ADR-0094). Os nomes dos elementos mudaram em relação ao repositório anterior,
     * e cada arquivo passou a trazer a matrícula do deputado.
     */
    public static final String DADOS = "https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml";
    public static final String SITE = "https://www.al.sp.gov.br";

    static final int MAX_PAGINAS_REUNIOES = 10;
    static final String ARQ_VOTACOES = "dados-abertos/votacoes-comissoes.xml.gz";
    static final String ARQ_PRESENCAS = "dados-abertos/presenca-comissoes.xml.gz";
    static final String ARQ_DESPESAS = "dados-abertos/despesas.xml.gz";
    static final String ARQ_PROPOSITURAS = "dados-abertos/proposituras.xml.gz";
    static final String ARQ_AUTORES = "dados-abertos/autores.xml.gz";
    static final String ARQ_ANDAMENTOS = "dados-abertos/ultimo-andamento.json.gz";
    /** Avisos do sistema na tramitação. Não são andamento e não contam como o último. */
    private static final List<String> AVISOS_DA_TRAMITACAO = List.of("Esta propositura tramita exclusivamente no Alesp Sem Papel",
            "O presente processo foi convertido para o formato digital");
    static final int MAX_SITUACAO = 300;
    private static final String XML = "application/xml";

    private static final int LEGISLATURA_19 = 19;
    private static final int LEGISLATURA_20 = 20;

    /** Início e término oficial das legislaturas da ALESP cobertas. */
    private static final LocalDate INICIO_LEG_19 = LocalDate.of(2019, 3, 15);
    private static final LocalDate FIM_LEG_19 = LocalDate.of(2023, 3, 14);
    private static final LocalDate INICIO_LEG_20 = LocalDate.of(2023, 3, 15);
    private static final LocalDate FIM_LEG_20 = LocalDate.of(2027, 1, 31);

    /** Início do período de cobertura histórico (ADR-0009). */
    private static final LocalDate INICIO_COBERTURA = LocalDate.of(2022, 1, 1);

    @Override
    public String nome() {
        return "alesp";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        coleta.obter(API + "/parlamentar-portal/todos", "parlamentares-todos.json", "application/json", Politica.SEMANAL);
        coleta.obter(API + "/colegiado-ocupacao/todos", "colegiado-ocupacoes.json", "application/json", Politica.SEMANAL);
        // Os arquivos do portal e as reuniões se cruzam pelos identificadores (reunião, processo): ficam na mesma pasta do
        // cache e renovam no mesmo dia da semana.
        // Sem a tramitação, os arquivos somam 483 MB. O cache guarda o recorte usado de cada um, compactado. O recorte que
        // não acha nenhum registro falha e deixa a cópia anterior: é o que acontece se a fonte trocar de novo o nome dos elementos.
        Politica semanal = Politica.SEMANAL_EM_LISTA;
        // Reuniões de comissão, por ano, pela API: ela dá a data e a hora locais. O arquivo de reuniões do portal de
        // dados abertos dá o instante em UTC, sem o fuso, e a reunião da noite sairia com o dia seguinte.
        for (int ano = INICIO_COBERTURA.getYear(); ano <= ctx.hoje().getYear(); ano++) {
            Politica politica = Politica.porAnoSemanalEmLista(ano, ctx.hoje());
            for (int pagina = 0; pagina < MAX_PAGINAS_REUNIOES; pagina++) {
                Coleta.Arquivo arq = coleta.obterOpcional(API + "/colegiado/reunioes?ano=" + ano + "&page=" + pagina + "&size=500",
                        arquivoDasReunioes(ano, pagina), "application/json", politica);
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))
                        || Json.ler(Coleta.caminho(ctx, arq)).path("last").asBoolean(true)) {
                    break;
                }
            }
        }
        coleta.obterDerivado(DADOS + "/votacoes-comissoes.xml", ARQ_VOTACOES, XML, semanal, (baixado, destino) ->
                Xml.recortar(baixado, destino, "reunioesVotacao", "reuniaoVotacao", voto -> voto));
        coleta.obterDerivado(DADOS + "/presenca-comissoes.xml", ARQ_PRESENCAS, XML, semanal, (baixado, destino) ->
                Xml.recortar(baixado, destino, "presencasDeputadoReuniao", "presencaDeputadoReuniao", presenca -> presenca));
        coleta.obterDerivado(DADOS + "/despesas.xml", ARQ_DESPESAS, XML, semanal, (baixado, destino) ->
                Xml.recortar(baixado, destino, "despesas", "despesa", Alesp::recortarDespesa));
        coleta.obterDerivado(DADOS + "/proposituras.xml", ARQ_PROPOSITURAS, XML, semanal, (baixado, destino) ->
                Xml.recortar(baixado, destino, "proposituras", "propositura", Alesp::recortarPropositura));
        coleta.obterDerivado(DADOS + "/autores.xml", ARQ_AUTORES, XML, semanal, (baixado, destino) ->
                Xml.recortar(baixado, destino, "autores", "autor", Alesp::recortarAutor));

        Coleta.Arquivo arqTodos = Coleta.metadados(ctx, "alesp", "parlamentares-todos.json");
        if (arqTodos != null) {
            Path caminhoTodos = Coleta.caminho(ctx, arqTodos);
            if (Files.exists(caminhoTodos)) {
                JsonNode lista = Json.ler(caminhoTodos);
                for (JsonNode p : lista) {
                    if (temLegislaturaDeInteresse(p)) {
                        String mat = Json.texto(p, "nuMatricula");
                        if (mat != null && !mat.isBlank()) {
                            coleta.obter(API + "/parlamentar-portal/detalhes/" + mat,
                                    "detalhes/" + mat + ".json", "application/json", Politica.SEMANAL);
                        }
                    }
                }
            }
        }

        // Tramitação: 603 MB, com todos os andamentos da base. O cache guarda só o último andamento de cada propositura
        // de 2022 em diante. Sem o arquivo de proposituras no cache, não há como saber quais são, e o arquivo não é pedido.
        // É o maior arquivo e fica por último: se demorar, não toma o orçamento dos demais.
        Set<String> desde2022 = propositurasDesde2022(ctx);
        if (!desde2022.isEmpty()) {
            coleta.obterDerivado(DADOS + "/tramitacao.xml", ARQ_ANDAMENTOS, XML, semanal,
                    (baixado, destino) -> ultimosAndamentos(baixado, destino, desde2022));
        }
    }

    private static boolean temLegislaturaDeInteresse(JsonNode parl) {
        JsonNode legs = parl.path("listaLegislaturas");
        if (legs.isArray()) {
            for (JsonNode l : legs) {
                int num = l.asInt();
                if (num == LEGISLATURA_19 || num == LEGISLATURA_20) {
                    return true;
                }
            }
        }
        return false;
    }

    public record Blocos(List<Mandato> mandatos, List<Participacao> participacaoVotacoes, List<Voto> votos,
                         List<Despesa> despesas, List<Proposicao> proposicoes, List<Evento> eventos,
                         @JsonProperty("orgaos_e_frentes") List<OrgaoOuFrente> orgaosEFrentes,
                         Map<String, List<FonteUsada>> fontes) {
    }

    static final class Acumulado {
        final List<Mandato> mandatos = new ArrayList<>();
        final List<Despesa> despesas = new ArrayList<>();
        final Set<String> chavesDespesa = new HashSet<>();
        final List<OrgaoOuFrente> orgaos = new ArrayList<>();
        final List<Voto> votos = new ArrayList<>();
        final List<Proposicao> proposicoes = new ArrayList<>();
        final List<Evento> eventos = new ArrayList<>();
        final Map<String, int[]> participacao = new TreeMap<>();
        final Map<String, List<FonteUsada>> fontes = new LinkedHashMap<>();
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Path pastaRaw = ctx.raw().resolve("alesp");
        if (!Files.exists(pastaRaw)) {
            System.out.println("alesp: sem dados coletados para normalizar");
            return;
        }

        Coleta.Arquivo arqTodos = Coleta.metadados(ctx, "alesp", "parlamentares-todos.json");
        if (arqTodos == null) {
            System.out.println("alesp: parlamentares-todos.json ausente");
            return;
        }

        JsonNode listaTodos = Json.ler(Coleta.caminho(ctx, arqTodos));
        Map<String, Acumulado> acumulados = new LinkedHashMap<>();
        Map<Integer, String> matriculaPorIdParlamentar = new HashMap<>();
        Map<String, String> matriculaPorNome = new HashMap<>();
        Map<Integer, String> matriculaPorIdAutor = new HashMap<>();
        List<Pessoa> pessoas = new ArrayList<>();

        for (JsonNode p : listaTodos) {
            if (!temLegislaturaDeInteresse(p)) {
                continue;
            }
            String matricula = Json.texto(p, "nuMatricula");
            if (matricula == null || matricula.isBlank()) {
                continue;
            }
            Integer idParl = Json.inteiro(p, "idParlamentar");
            if (idParl != null) {
                matriculaPorIdParlamentar.put(idParl, matricula);
            }
            String nomeP = Json.texto(p, "txNomeParlamentar");
            if (nomeP != null && !nomeP.isBlank()) {
                matriculaPorNome.put(Texto.normalizarNome(nomeP), matricula);
            }
            String nomePlen = Json.texto(p, "txNomePlenario");
            if (nomePlen != null && !nomePlen.isBlank()) {
                matriculaPorNome.put(Texto.normalizarNome(nomePlen), matricula);
            }

            Acumulado ac = new Acumulado();
            acumulados.put(matricula, ac);

            Coleta.Arquivo arqDet = Coleta.metadados(ctx, "alesp", "detalhes/" + matricula + ".json");
            JsonNode det = (arqDet != null && Files.exists(Coleta.caminho(ctx, arqDet)))
                    ? Json.ler(Coleta.caminho(ctx, arqDet)) : p;

            int idAutor = det.path("idAutor").asInt(0);
            if (idAutor > 0) {
                matriculaPorIdAutor.put(idAutor, matricula);
            }
            String detNome = Json.texto(det, "txNomeParlamentar");
            if (detNome != null && !detNome.isBlank()) {
                matriculaPorNome.put(Texto.normalizarNome(detNome), matricula);
            }

            String nome = primeiro(Json.texto(det, "txNomeParlamentar"), Json.texto(p, "txNomeParlamentar"));
            String partido = primeiro(Json.texto(det, "txPartido"), Json.texto(p, "txPartido"));
            boolean emExercicio = det.path("isEmExercicio").asBoolean(false);
            String situacao = emExercicio ? "Exercício" : "Fim de mandato";

            String fotoUrl = null;
            JsonNode bio = det.path("biografia");
            if (bio.hasNonNull("txFotoGrande")) {
                fotoUrl = urlAbsoluta(Json.texto(bio, "txFotoGrande"));
            } else if (p.hasNonNull("txFoto")) {
                fotoUrl = urlAbsoluta(Json.texto(p, "txFoto"));
            }

            Prov provDep = Prov.de(FONTE_DEPUTADOS, API + "/parlamentar-portal/detalhes/" + matricula,
                    arqDet != null ? arqDet : arqTodos);

            List<LinkOficial> links = List.of(
                    new LinkOficial("Página na ALESP", SITE + "/deputado/?matricula=" + matricula, provDep));

            pessoas.add(new Pessoa("alesp", matricula, nome, "deputado_estadual", "estadual", UF, UF,
                    partido, fotoUrl, situacao, emExercicio, links));

            // Mandatos
            montarMandatos(det, ac, provDep);
            ac.fontes.computeIfAbsent("mandatos", k -> new ArrayList<>()).add(FonteUsada.de(FONTE_DEPUTADOS, arqTodos));
        }

        // Cada bloco vem do portal de dados abertos quando o cache já tem o arquivo dele. Enquanto não tiver, vale a
        // cópia do repositório anterior, no formato antigo: o bloco não some se o endereço novo falhar na primeira coleta.
        if (noCache(ctx, ARQ_DESPESAS)) {
            despesasDoPortal(ctx, acumulados);
        } else {
            processarDespesas(ctx, acumulados);
        }

        // Comissões permanentes e órgãos
        processarColegiados(ctx, acumulados);

        if (noCache(ctx, ARQ_VOTACOES) && temReunioes(ctx)) {
            votacoesDoPortal(ctx, acumulados);
        } else {
            // No formato antigo, o voto traz o identificador interno do deputado: deputados.xml liga à matrícula.
            Coleta.Arquivo arqDepXml = Coleta.metadados(ctx, "alesp", "deputados.xml");
            if (arqDepXml != null && Files.exists(Coleta.caminho(ctx, arqDepXml))) {
                carregarIndicesDeputadosXml(Coleta.caminho(ctx, arqDepXml), matriculaPorIdParlamentar, matriculaPorNome);
            }
            processarVotacoes(ctx, acumulados, matriculaPorIdParlamentar, matriculaPorNome);
        }

        if (noCache(ctx, ARQ_PROPOSITURAS) && noCache(ctx, ARQ_AUTORES)) {
            proposicoesDoPortal(ctx, acumulados);
        } else {
            processarProposicoes(ctx, acumulados, matriculaPorIdAutor);
        }

        // Presença nas reuniões de comissão: só existe no portal de dados abertos.
        if (noCache(ctx, ARQ_PRESENCAS) && temReunioes(ctx)) {
            presencasDoPortal(ctx, acumulados);
        }

        // Gravação
        Path saida = ctx.normalizado().resolve("alesp");
        Path pastaBlocos = saida.resolve("blocos");
        Files.createDirectories(pastaBlocos);
        Json.gravar(saida.resolve("pessoas.json"), Json.SAIDA.valueToTree(pessoas));

        for (var e : acumulados.entrySet()) {
            String matricula = e.getKey();
            Acumulado ac = e.getValue();
            // Cada registro acrescentava a mesma fonte de novo: fica uma vez por bloco.
            ac.fontes.replaceAll((bloco, lista) -> List.copyOf(new java.util.LinkedHashSet<>(lista)));
            // A participação sai dos mesmos votos: cita o arquivo de votações, com a data de captura dele.
            List<FonteUsada> deVotos = ac.fontes.getOrDefault("votos", List.of());
            List<Participacao> part = participacao(ac.participacao, deVotos.isEmpty() ? null
                    : new Prov(deVotos.getFirst().fonteId(), deVotos.getFirst().urlOrigem(), deVotos.getFirst().capturadoEm()));
            if (!part.isEmpty() && !deVotos.isEmpty()) {
                ac.fontes.put("participacao_votacoes", deVotos);
            }
            Blocos blocos = new Blocos(ac.mandatos, part, ac.votos, ac.despesas, ac.proposicoes, ac.eventos, ac.orgaos, ac.fontes);
            Json.gravar(pastaBlocos.resolve(matricula + ".json"), Json.SAIDA.valueToTree(blocos));
        }

        System.out.println("alesp: " + pessoas.size() + " deputados estaduais normalizados");
    }

    static String urlAbsoluta(String caminho) {
        if (caminho == null || caminho.isBlank()) {
            return null;
        }
        String normalizado = caminho.strip().replace(" ", "%20");
        if (normalizado.startsWith("http://") || normalizado.startsWith("https://")) {
            return normalizado;
        }
        return SITE + (normalizado.startsWith("/") ? "" : "/") + normalizado;
    }

    private static void montarMandatos(JsonNode det, Acumulado ac, Prov prov) {
        JsonNode listaMandatos = det.path("listaMandatos");
        if (listaMandatos.isArray() && !listaMandatos.isEmpty()) {
            for (JsonNode m : listaMandatos) {
                int leg = m.path("idLegislatura").asInt();
                if (leg == LEGISLATURA_19) {
                    ac.mandatos.add(new Mandato("deputado_estadual", "estadual", UF, UF, INICIO_LEG_19, FIM_LEG_19,
                            "Exercício", "Titular", LEGISLATURA_19, 2018, null, prov));
                } else if (leg == LEGISLATURA_20) {
                    ac.mandatos.add(new Mandato("deputado_estadual", "estadual", UF, UF, INICIO_LEG_20, FIM_LEG_20,
                            "Exercício", "Titular", LEGISLATURA_20, 2022, null, prov));
                }
            }
        }
        if (ac.mandatos.isEmpty()) {
            // Fallback pela listaLegislaturas
            JsonNode legs = det.path("listaLegislaturas");
            if (legs.isArray()) {
                for (JsonNode l : legs) {
                    int leg = l.isNumber() ? l.asInt() : l.path("idLegislatura").asInt();
                    if (leg == LEGISLATURA_19) {
                        ac.mandatos.add(new Mandato("deputado_estadual", "estadual", UF, UF, INICIO_LEG_19, FIM_LEG_19,
                                "Exercício", "Titular", LEGISLATURA_19, 2018, null, prov));
                    } else if (leg == LEGISLATURA_20) {
                        ac.mandatos.add(new Mandato("deputado_estadual", "estadual", UF, UF, INICIO_LEG_20, FIM_LEG_20,
                                "Exercício", "Titular", LEGISLATURA_20, 2022, null, prov));
                    }
                }
            }
        }
        ac.mandatos.sort(Comparator.comparing(Mandato::inicio));
    }

    static String arquivoDasReunioes(int ano, int pagina) {
        return "dados-abertos/reunioes-" + ano + "-" + pagina + ".json";
    }

    private static boolean temReunioes(Contexto ctx) {
        for (int ano = INICIO_COBERTURA.getYear(); ano <= ctx.hoje().getYear(); ano++) {
            if (noCache(ctx, arquivoDasReunioes(ano, 0))) {
                return true;
            }
        }
        return false;
    }

    private static boolean noCache(Contexto ctx, String caminho) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", caminho);
        return arq != null && Files.exists(Coleta.caminho(ctx, arq));
    }

    /**
     * Recorte de despesas.xml para o cache: de 2022 em diante, só os campos usados. O CPF do fornecedor pessoa física
     * não vai para o cache, nem no campo dele, nem dentro do nome.
     */
    static Map<String, String> recortarDespesa(Map<String, String> d) {
        Integer ano = inteiro(d.get("ano"));
        if (ano == null || ano < INICIO_COBERTURA.getYear()) {
            return null;
        }
        Map<String, String> fica = new LinkedHashMap<>();
        for (String campo : List.of("id", "ano", "mes", "matricula", "valor", "tipo")) {
            fica.put(campo, d.get(campo));
        }
        fica.put("cnpj", Texto.cnpj(d.get("cnpj")));
        fica.put("fornecedor", Guarda.semCpf(d.get("fornecedor")));
        return fica;
    }

    /**
     * Recorte de proposituras.xml para o cache. A ementa e a data ficam só de 2022 em diante, que é o que vai para o
     * perfil. Da propositura anterior fica a identificação: o voto em comissão de hoje pode ser sobre um projeto antigo.
     */
    static Map<String, String> recortarPropositura(Map<String, String> p) {
        Integer ano = inteiro(p.get("anoLegislativo"));
        if (ano != null && ano >= INICIO_COBERTURA.getYear()) {
            return p;
        }
        Map<String, String> fica = new LinkedHashMap<>();
        for (String campo : List.of("idDocumento", "idNatureza", "nroLegislativo", "anoLegislativo")) {
            fica.put(campo, p.get(campo));
        }
        return fica;
    }

    /** Recorte de autores.xml para o cache: só a autoria de deputado, que traz a matrícula, sem o nome. */
    static Map<String, String> recortarAutor(Map<String, String> a) {
        if (Texto.vazioParaNulo(a.get("idAutor")) == null) {
            return null;
        }
        Map<String, String> fica = new LinkedHashMap<>();
        for (String campo : List.of("idProcesso", "idAutor", "tipoAutoria")) {
            fica.put(campo, a.get(campo));
        }
        return fica;
    }

    /** Identificadores das proposituras de 2022 em diante, pelo arquivo de proposituras do cache. Sem o arquivo, vazio. */
    static Set<String> propositurasDesde2022(Contexto ctx) throws IOException {
        Set<String> ids = new HashSet<>();
        if (noCache(ctx, ARQ_PROPOSITURAS)) {
            Xml.paraCada(Coleta.caminho(ctx, Coleta.metadados(ctx, "alesp", ARQ_PROPOSITURAS)), "propositura", p -> {
                Integer ano = inteiro(p.get("anoLegislativo"));
                if (ano != null && ano >= INICIO_COBERTURA.getYear() && p.get("idDocumento") != null) {
                    ids.add(p.get("idDocumento"));
                }
            });
        }
        return ids;
    }

    /**
     * Recorte de tramitacao.xml para o cache: o último andamento de cada propositura pedida, pelo número de ordem.
     * O texto já sai pronto para a situação. Sem nenhum andamento, a derivação falha e a cópia anterior fica.
     */
    static void ultimosAndamentos(Path baixado, Path destino, Set<String> proposituras) throws IOException {
        Map<String, Integer> ordem = new HashMap<>();
        Map<String, String> ultimo = new TreeMap<>();
        Xml.paraCada(baixado, "tramitacao", t -> {
            String id = t.get("idProcesso");
            if (id == null || !proposituras.contains(id)) {
                return;
            }
            String texto = situacao(t.get("descricao"));
            if (texto == null || aviso(texto)) {
                return;
            }
            Integer n = inteiro(t.get("nrOrdem"));
            if (!ordem.containsKey(id) || (n != null && n >= ordem.get(id))) {
                ordem.put(id, n == null ? 0 : n);
                ultimo.put(id, texto);
            }
        });
        if (ultimo.isEmpty()) {
            throw new IOException("nenhum andamento no recorte da tramitação: arquivo vazio ou em outro formato");
        }
        Json.gravarGz(destino, ultimo);
    }

    private static boolean aviso(String texto) {
        for (String inicio : AVISOS_DA_TRAMITACAO) {
            if (texto.startsWith(inicio)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Texto do andamento para a situação da proposição: numa linha, sem CPF, telefone ou e-mail, com até MAX_SITUACAO
     * caracteres. O texto mais longo é cortado numa palavra e termina em reticências.
     */
    static String situacao(String descricao) {
        String limpo = Guarda.sanitizar(descricao);
        if (limpo == null) {
            return null;
        }
        limpo = limpo.replaceAll("\\s+", " ").strip();
        if (limpo.length() <= MAX_SITUACAO) {
            return limpo;
        }
        int corte = limpo.lastIndexOf(' ', MAX_SITUACAO);
        return limpo.substring(0, corte > 0 ? corte : MAX_SITUACAO).strip() + "…";
    }

    static void despesasDoPortal(Contexto ctx, Map<String, Acumulado> acumulados) throws IOException {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", ARQ_DESPESAS);
        Prov prov = Prov.de(FONTE_DESPESAS, DADOS + "/despesas.xml", arq);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_DESPESAS, arq);
        // O identificador do lançamento é único no arquivo. Se um dia repetir, o valor não soma duas vezes.
        Set<String> lidos = new HashSet<>();
        Xml.paraCada(Coleta.caminho(ctx, arq), "despesa", d -> {
            Acumulado ac = acumulados.get(d.get("matricula"));
            Despesa despesa = ac == null ? null : despesa(d, prov);
            String id = d.get("id");
            if (despesa != null && (id == null || lidos.add(id))) {
                ac.despesas.add(despesa);
                ac.fontes.computeIfAbsent("despesas", k -> new ArrayList<>()).add(fonteUsada);
            }
        });
        for (Acumulado ac : acumulados.values()) {
            ac.despesas.sort(Comparator.comparing(Despesa::ano).thenComparing(Despesa::mes).reversed());
        }
    }

    /** Lançamento de despesa de gabinete de 2022 em diante. Só o CNPJ de 14 dígitos fica; o CPF sai também do nome. */
    static Despesa despesa(Map<String, String> d, Prov prov) {
        Integer ano = inteiro(d.get("ano"));
        Integer mes = inteiro(d.get("mes"));
        BigDecimal valor = Texto.valor(d.get("valor"));
        if (ano == null || mes == null || valor == null || ano < INICIO_COBERTURA.getYear() || mes < 1 || mes > 12) {
            return null;
        }
        return new Despesa(LocalDate.of(ano, mes, 1), ano, mes, primeiro(d.get("tipo"), "sem categoria na fonte"),
                Guarda.semCpf(d.get("fornecedor")), Texto.cnpj(d.get("cnpj")), valor, null, null, prov);
    }

    static void votacoesDoPortal(Contexto ctx, Map<String, Acumulado> acumulados) throws IOException {
        Map<String, Reuniao> reunioes = reunioes(ctx);

        // Identificação da propositura votada ("PL 869/2026"). Sem o arquivo de proposituras, fica o número do documento.
        Map<String, String> identificacao = new HashMap<>();
        if (noCache(ctx, ARQ_PROPOSITURAS)) {
            Xml.paraCada(Coleta.caminho(ctx, Coleta.metadados(ctx, "alesp", ARQ_PROPOSITURAS)), "propositura", p -> {
                String id = Texto.vazioParaNulo(p.get("idDocumento"));
                String nome = identificacao(p);
                if (id != null && nome != null) {
                    identificacao.put(id, nome);
                }
            });
        }

        Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", ARQ_VOTACOES);
        Prov prov = Prov.de(FONTE_COMISSOES_VOTACOES, DADOS + "/votacoes-comissoes.xml", arq);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_COMISSOES_VOTACOES, arq);
        // O arquivo repete o mesmo voto em registros iguais (11 casos desde 2022, na captura de 2026-11-28).
        Set<String> lidos = new HashSet<>();
        Xml.paraCada(Coleta.caminho(ctx, arq), "reuniaoVotacao", v -> {
            // O voto traz a matrícula do deputado no campo idDeputado.
            String matricula = v.get("idDeputado");
            Acumulado ac = matricula == null ? null : acumulados.get(matricula);
            String reuniao = v.get("idReuniao");
            String data = reuniao == null || !reunioes.containsKey(reuniao) ? null : reunioes.get(reuniao).dia();
            if (ac == null || data == null || data.compareTo(INICIO_COBERTURA.toString()) < 0) {
                return;
            }
            String processo = Texto.vazioParaNulo(v.get("idProcesso"));
            String votacaoId = "comissao-" + reuniao + "-" + (processo == null ? "0" : processo);
            if (!lidos.add(matricula + "|" + votacaoId)) {
                return;
            }
            String texto = Texto.vazioParaNulo(v.get("voto"));
            String proposicao = processo == null ? null : identificacao.get(processo);
            ac.votos.add(new Voto(votacaoId, data, "Comissão Permanente",
                    proposicao != null ? proposicao : "Documento " + (processo == null ? "s/n" : processo),
                    texto, votoPadrao(texto), null, null, null, null, prov));
            ac.fontes.computeIfAbsent("votos", k -> new ArrayList<>()).add(fonteUsada);
            int[] cont = ac.participacao.computeIfAbsent(data.substring(0, 4), k -> new int[2]);
            cont[0]++;
            cont[1]++;
        });
        for (Acumulado ac : acumulados.values()) {
            ac.votos.sort(Comparator.comparing(Voto::data).reversed());
        }
    }

    /** Reunião de comissão na API: o dia, o título, a comissão (ou as comissões, na reunião conjunta) e a situação. */
    record Reuniao(String dia, String titulo, String orgao, String situacao) {
    }

    /** Reuniões de comissão pelo identificador. O dia sai da data e hora locais que a API dá em dtReuniao ("2022-12-20T22:40"). */
    static Map<String, Reuniao> reunioes(Contexto ctx) {
        Map<String, Reuniao> reunioes = new HashMap<>();
        for (int ano = INICIO_COBERTURA.getYear(); ano <= ctx.hoje().getYear(); ano++) {
            for (int pagina = 0; pagina < MAX_PAGINAS_REUNIOES; pagina++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", arquivoDasReunioes(ano, pagina));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                for (JsonNode reuniao : Json.ler(Coleta.caminho(ctx, arq)).path("content")) {
                    String id = Json.texto(reuniao, "idReuniao");
                    String data = Json.texto(reuniao, "dtReuniao");
                    if (id == null || data == null || !data.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                        continue;
                    }
                    List<String> comissoes = new ArrayList<>();
                    for (JsonNode colegiado : reuniao.path("colegiadosRelacionados")) {
                        String nome = Json.texto(colegiado, "nome");
                        if (nome != null && !comissoes.contains(nome)) {
                            comissoes.add(nome);
                        }
                    }
                    reunioes.put(id, new Reuniao(data.substring(0, 10), Json.texto(reuniao, "tituloReuniao"),
                            comissoes.isEmpty() ? null : String.join("; ", comissoes), Json.texto(reuniao.path("status"), "txNome")));
                }
            }
        }
        return reunioes;
    }

    /**
     * Presença nas reuniões de comissão, pelo arquivo do portal de dados abertos: a fonte lista só quem esteve presente.
     * Na reunião conjunta, o arquivo repete o deputado em cada comissão: a presença entra uma vez por reunião.
     */
    static void presencasDoPortal(Contexto ctx, Map<String, Acumulado> acumulados) throws IOException {
        Map<String, Reuniao> reunioes = reunioes(ctx);
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", ARQ_PRESENCAS);
        Prov prov = Prov.de(FONTE_COMISSOES_PRESENCA, DADOS + "/presenca-comissoes.xml", arq);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_COMISSOES_PRESENCA, arq);
        Set<String> lidas = new HashSet<>();
        Xml.paraCada(Coleta.caminho(ctx, arq), "presencaDeputadoReuniao", p -> {
            // A presença traz a matrícula do deputado no campo idDeputado.
            String matricula = p.get("idDeputado");
            Acumulado ac = matricula == null ? null : acumulados.get(matricula);
            String id = p.get("idReuniao");
            Reuniao reuniao = id == null ? null : reunioes.get(id);
            if (ac == null || reuniao == null || reuniao.dia().compareTo(INICIO_COBERTURA.toString()) < 0
                    || !lidas.add(matricula + "|" + id)) {
                return;
            }
            ac.eventos.add(new Evento("reuniao-" + id, reuniao.dia(), "Reunião de comissão", reuniao.titulo(), reuniao.orgao(),
                    reuniao.situacao(), "registrada", prov));
            ac.fontes.computeIfAbsent("eventos", k -> new ArrayList<>()).add(fonteUsada);
        });
        for (Acumulado ac : acumulados.values()) {
            ac.eventos.sort(Comparator.comparing(Evento::data).reversed());
        }
    }

    /**
     * Voto padronizado, pelo começo do texto oficial ("Favorável ao voto do relator"): o portal não traz mais o código do
     * tipo de voto. O texto que começa de outro jeito ("Abstenção", "Em branco") sai como a fonte escreveu.
     */
    static String votoPadrao(String texto) {
        if (texto == null) {
            return "Registrado";
        }
        String t = texto.toLowerCase(Locale.ROOT);
        if (t.startsWith("favorável")) {
            return "Favorável";
        }
        if (t.startsWith("contrário")) {
            return "Contrário";
        }
        if (t.startsWith("com o voto em separado") || t.startsWith("com o seu voto em separado")) {
            return "Em separado";
        }
        return texto;
    }

    static void proposicoesDoPortal(Contexto ctx, Map<String, Acumulado> acumulados) throws IOException {
        Coleta.Arquivo arqAutores = Coleta.metadados(ctx, "alesp", ARQ_AUTORES);
        Coleta.Arquivo arqProps = Coleta.metadados(ctx, "alesp", ARQ_PROPOSITURAS);

        // O autor vem com a matrícula no campo idAutor. O apoiador (tipoAutoria "S") não é autor e fica de fora.
        Map<String, Set<String>> matriculasPorDocumento = new HashMap<>();
        Xml.paraCada(Coleta.caminho(ctx, arqAutores), "autor", a -> {
            String matricula = a.get("idAutor");
            String documento = a.get("idProcesso");
            if ("A".equals(a.get("tipoAutoria")) && matricula != null && documento != null && acumulados.containsKey(matricula)) {
                matriculasPorDocumento.computeIfAbsent(documento, k -> new LinkedHashSet<>()).add(matricula);
            }
        });

        // Situação: o último andamento da tramitação. Sem ele no cache, a proposição sai como "Apresentada".
        Coleta.Arquivo arqAndamentos = noCache(ctx, ARQ_ANDAMENTOS) ? Coleta.metadados(ctx, "alesp", ARQ_ANDAMENTOS) : null;
        JsonNode andamentos = arqAndamentos == null ? Json.SAIDA.createObjectNode() : Json.ler(Coleta.caminho(ctx, arqAndamentos));

        Prov prov = Prov.de(FONTE_PROPOSITURAS, DADOS + "/proposituras.xml", arqProps);
        // O bloco cita os três arquivos de que sai: o das proposituras, o dos autores e, com andamento, o da tramitação.
        FonteUsada fonteUsada = FonteUsada.de(FONTE_PROPOSITURAS, arqProps);
        FonteUsada fonteAutores = FonteUsada.de(FONTE_PROPOSITURAS, arqAutores);
        FonteUsada fonteAndamentos = arqAndamentos == null ? null : FonteUsada.de(FONTE_PROPOSITURAS, arqAndamentos);
        Set<String> lidos = new HashSet<>();
        Xml.paraCada(Coleta.caminho(ctx, arqProps), "propositura", p -> {
            String andamento = Json.texto(andamentos, p.getOrDefault("idDocumento", ""));
            Proposicao prop = proposicao(p, andamento, prov);
            Set<String> matriculas = prop == null ? null : matriculasPorDocumento.get(prop.idFonte());
            if (matriculas == null || !lidos.add(prop.idFonte())) {
                return;
            }
            for (String matricula : matriculas) {
                Acumulado ac = acumulados.get(matricula);
                ac.proposicoes.add(prop);
                List<FonteUsada> usadas = ac.fontes.computeIfAbsent("proposicoes", k -> new ArrayList<>());
                usadas.add(fonteUsada);
                usadas.add(fonteAutores);
                if (andamento != null) {
                    usadas.add(fonteAndamentos);
                }
            }
        });
        for (Acumulado ac : acumulados.values()) {
            ac.proposicoes.sort(Comparator.comparing(Proposicao::dataApresentacao, Comparator.nullsLast(Comparator.reverseOrder())));
        }
    }

    /** Identificação da propositura ("PL 869/2026"). Sem número, sem ano ou com natureza fora da tabela, null. */
    static String identificacao(Map<String, String> p) {
        Integer numero = inteiro(p.get("nroLegislativo"));
        Integer ano = inteiro(p.get("anoLegislativo"));
        TipoNatureza nat = natureza(p.get("idNatureza"));
        return numero == null || ano == null || "PROP".equals(nat.sigla()) ? null : nat.sigla() + " " + numero + "/" + ano;
    }

    /**
     * Propositura de 2022 em diante. A data de publicação vem em dd/mm/aaaa. A situação é o último andamento da tramitação;
     * sem andamento, "Apresentada".
     */
    static Proposicao proposicao(Map<String, String> p, String ultimoAndamento, Prov prov) {
        String id = Texto.vazioParaNulo(p.get("idDocumento"));
        Integer ano = inteiro(p.get("anoLegislativo"));
        if (id == null || ano == null || ano < INICIO_COBERTURA.getYear()) {
            return null;
        }
        Integer numero = inteiro(p.get("nroLegislativo"));
        TipoNatureza nat = natureza(p.get("idNatureza"));
        String identificacao = numero != null ? nat.sigla() + " " + numero + "/" + ano : nat.nome() + " " + id;
        return new Proposicao(id, nat.nome(), numero, ano, identificacao, Guarda.semCpf(p.get("ementa")),
                ultimoAndamento == null ? "Apresentada" : ultimoAndamento, null,
                Texto.dataBr(p.get("dtPublicacao")), null, true, SITE + "/propositura/" + id, prov);
    }

    private static Integer inteiro(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(texto.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record DespesaComMatricula(String matricula, Despesa despesa) {
    }

    static void processarDespesas(Contexto ctx, Map<String, Acumulado> acumulados) throws Exception {
        Coleta.Arquivo arqDesp = Coleta.metadados(ctx, "alesp", "despesas_gabinetes.xml");
        if (arqDesp == null) {
            return;
        }
        Path caminho = Coleta.caminho(ctx, arqDesp);
        if (!Files.exists(caminho)) {
            return;
        }

        Prov prov = Prov.de(FONTE_DESPESAS, REPO + "/deputados/despesas_gabinetes.xml", arqDesp);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_DESPESAS, arqDesp);

        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);

        try (InputStream in = Files.newInputStream(caminho)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in, "UTF-8");
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT && "despesa".equals(reader.getLocalName())) {
                    DespesaComMatricula dm = lerDespesa(reader, prov);
                    if (dm != null) {
                        Acumulado ac = acumulados.get(dm.matricula());
                        if (ac != null) {
                            Despesa d = dm.despesa();
                            String chave = d.ano() + "|" + d.mes() + "|" + d.categoria() + "|" + d.valor() + "|" + d.fornecedorNome();
                            if (ac.chavesDespesa.add(chave)) {
                                ac.despesas.add(d);
                                ac.fontes.computeIfAbsent("despesas", k -> new ArrayList<>()).add(fonteUsada);
                            }
                        }
                    }
                }
            }
        }

        for (Acumulado ac : acumulados.values()) {
            ac.despesas.sort(Comparator.comparing(Despesa::ano).thenComparing(Despesa::mes).reversed());
        }
    }

    public static DespesaComMatricula lerDespesa(XMLStreamReader reader, Prov prov) throws Exception {
        String anoStr = null, mat = null, mesStr = null, valorStr = null, cnpjRaw = null, tipo = null, fornRaw = null;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                String tag = reader.getLocalName();
                String text = reader.getElementText();
                if ("Ano".equals(tag)) anoStr = text;
                else if ("Matricula".equals(tag)) mat = text;
                else if ("Mes".equals(tag)) mesStr = text;
                else if ("Valor".equals(tag)) valorStr = text;
                else if ("CNPJ".equals(tag)) cnpjRaw = text;
                else if ("Tipo".equals(tag)) tipo = text;
                else if ("Fornecedor".equals(tag)) fornRaw = text;
            } else if (event == XMLStreamConstants.END_ELEMENT && "despesa".equals(reader.getLocalName())) {
                break;
            }
        }
        if (anoStr == null || mesStr == null || valorStr == null || mat == null) {
            return null;
        }
        int ano;
        int mes;
        try {
            ano = Integer.parseInt(anoStr.strip());
            mes = Integer.parseInt(mesStr.strip());
        } catch (NumberFormatException e) {
            return null;
        }
        if (ano < 2022 || mes < 1 || mes > 12) {
            return null;
        }
        BigDecimal valor = Texto.valor(valorStr);
        if (valor == null) {
            return null;
        }

        // Privacidade: descarta estritamente CPF (11 dígitos) e limpa nome
        String cnpj = Texto.cnpj(cnpjRaw);
        String fornecedor = Guarda.semCpf(fornRaw);
        LocalDate data = LocalDate.of(ano, mes, 1);

        Despesa d = new Despesa(data, ano, mes, primeiro(tipo, "sem categoria na fonte"),
                fornecedor, cnpj, valor, null, null, prov);
        return new DespesaComMatricula(mat.strip(), d);
    }

    static void processarColegiados(Contexto ctx, Map<String, Acumulado> acumulados) throws Exception {
        Coleta.Arquivo arqColegiados = Coleta.metadados(ctx, "alesp", "colegiado-ocupacoes.json");
        if (arqColegiados == null) {
            return;
        }
        Path caminho = Coleta.caminho(ctx, arqColegiados);
        if (!Files.exists(caminho)) {
            return;
        }

        Prov prov = Prov.de(FONTE_COMISSOES, API + "/colegiado-ocupacao/todos", arqColegiados);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_COMISSOES, arqColegiados);

        JsonNode lista = Json.ler(caminho);
        for (JsonNode item : lista) {
            String mat = Json.texto(item, "nuMatriculaParlamentar");
            if (mat == null) {
                mat = Json.texto(item.path("parlamentar"), "nuMatricula");
            }
            if (mat == null) {
                continue;
            }
            Acumulado ac = acumulados.get(mat);
            if (ac == null) {
                continue;
            }

            String nomeColegiado = item.hasNonNull("colegiado")
                    ? (item.get("colegiado").isObject() ? Json.texto(item.path("colegiado"), "nome") : Json.texto(item, "colegiado"))
                    : null;
            if (nomeColegiado == null || nomeColegiado.isBlank()) {
                continue;
            }

            String sigla = item.path("colegiado").hasNonNull("sigla") ? Json.texto(item.path("colegiado"), "sigla") : null;
            String papel = primeiro(Json.texto(item, "ocupacao"), "Membro");

            String dtInicioStr = Json.texto(item, "dtInicio");
            String dtFimStr = Json.texto(item, "dtFim");
            LocalDate inicio = dtInicioStr != null && dtInicioStr.length() >= 10 ? LocalDate.parse(dtInicioStr.substring(0, 10)) : null;
            LocalDate fim = dtFimStr != null && dtFimStr.length() >= 10 ? LocalDate.parse(dtFimStr.substring(0, 10)) : null;

            if (fim != null && fim.isBefore(INICIO_COBERTURA)) {
                continue;
            }

            ac.orgaos.add(new OrgaoOuFrente("comissao", nomeColegiado, sigla, papel, inicio, fim, prov));
            ac.fontes.computeIfAbsent("orgaos_e_frentes", k -> new ArrayList<>()).add(fonteUsada);
        }

        for (Acumulado ac : acumulados.values()) {
            ac.orgaos.sort(Comparator.comparing(OrgaoOuFrente::inicio, Comparator.nullsLast(Comparator.naturalOrder())));
        }
    }

    static void processarVotacoes(Contexto ctx, Map<String, Acumulado> acumulados,
                                 Map<Integer, String> matriculaPorIdParlamentar,
                                 Map<String, String> matriculaPorNome) throws Exception {
        Coleta.Arquivo arqVot = Coleta.metadados(ctx, "alesp", "comissoes_permanentes_votacoes.xml");
        if (arqVot == null) {
            return;
        }
        Path caminho = Coleta.caminho(ctx, arqVot);
        if (!Files.exists(caminho)) {
            return;
        }

        Map<String, String> dataPorIdReuniao = carregarDatasReunioes(ctx);

        Prov prov = Prov.de(FONTE_COMISSOES_VOTACOES,
                REPO + "/processo_legislativo/comissoes_permanentes_votacoes.xml", arqVot);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_COMISSOES_VOTACOES, arqVot);

        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);

        try (InputStream in = Files.newInputStream(caminho)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in, "UTF-8");
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT && "ReuniaoComissaoVotacao".equals(reader.getLocalName())) {
                    String votoTexto = null, tipoVoto = null, idDepStr = null, idDoc = null, idReuniao = null, nomeDep = null;
                    while (reader.hasNext()) {
                        int sub = reader.next();
                        if (sub == XMLStreamConstants.START_ELEMENT) {
                            String tag = reader.getLocalName();
                            String text = reader.getElementText();
                            if ("Voto".equals(tag)) votoTexto = text;
                            else if ("TipoVoto".equals(tag)) tipoVoto = text;
                            else if ("IdDeputado".equals(tag)) idDepStr = text;
                            else if ("Deputado".equals(tag)) nomeDep = text;
                            else if ("IdDocumento".equals(tag)) idDoc = text;
                            else if ("IdReuniao".equals(tag)) idReuniao = text;
                        } else if (sub == XMLStreamConstants.END_ELEMENT && "ReuniaoComissaoVotacao".equals(reader.getLocalName())) {
                            break;
                        }
                    }

                    String mat = null;
                    if (idDepStr != null) {
                        try {
                            mat = matriculaPorIdParlamentar.get(Integer.parseInt(idDepStr.strip()));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    if (mat == null && nomeDep != null && !nomeDep.isBlank()) {
                        mat = matriculaPorNome.get(Texto.normalizarNome(nomeDep));
                    }

                    if (mat != null) {
                        Acumulado ac = acumulados.get(mat);
                        if (ac != null) {
                            String data = idReuniao != null ? dataPorIdReuniao.get(idReuniao.strip()) : null;
                            if (data != null && data.compareTo("2022-01-01") >= 0) {
                                String votoPadrao = converterTipoVoto(tipoVoto, votoTexto);
                                String votacaoId = "comissao-" + idReuniao.strip() + "-" + (idDoc != null ? idDoc.strip() : "0");
                                Voto v = new Voto(votacaoId, data, "Comissão Permanente",
                                        "Documento " + (idDoc != null ? idDoc.strip() : "s/n"),
                                        votoTexto != null && !votoTexto.isBlank() ? votoTexto.strip() : null,
                                        votoPadrao, null, null, null, null, prov);
                                ac.votos.add(v);
                                ac.fontes.computeIfAbsent("votos", k -> new ArrayList<>()).add(fonteUsada);

                                String ano = data.substring(0, 4);
                                int[] cont = ac.participacao.computeIfAbsent(ano, k -> new int[2]);
                                cont[0]++;
                                cont[1]++;
                            }
                        }
                    }
                }
            }
        }

        for (Acumulado ac : acumulados.values()) {
            ac.votos.sort(Comparator.comparing(Voto::data).reversed());
        }
    }

    static void carregarIndicesDeputadosXml(Path caminho, Map<Integer, String> porId, Map<String, String> porNome) {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        try (InputStream in = Files.newInputStream(caminho)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in, "UTF-8");
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT && "Deputado".equals(reader.getLocalName())) {
                    String idDepStr = null, idSplStr = null, matStr = null, nome = null;
                    while (reader.hasNext()) {
                        int sub = reader.next();
                        if (sub == XMLStreamConstants.START_ELEMENT) {
                            String tag = reader.getLocalName();
                            String text = reader.getElementText();
                            if ("IdDeputado".equals(tag)) idDepStr = text;
                            else if ("IdSPL".equals(tag)) idSplStr = text;
                            else if ("Matricula".equals(tag)) matStr = text;
                            else if ("NomeParlamentar".equals(tag)) nome = text;
                        } else if (sub == XMLStreamConstants.END_ELEMENT && "Deputado".equals(reader.getLocalName())) {
                            break;
                        }
                    }
                    if (matStr != null && !matStr.isBlank()) {
                        String mat = matStr.strip();
                        if (idDepStr != null) {
                            try { porId.put(Integer.parseInt(idDepStr.strip()), mat); } catch (NumberFormatException ignored) {}
                        }
                        if (idSplStr != null) {
                            try { porId.put(Integer.parseInt(idSplStr.strip()), mat); } catch (NumberFormatException ignored) {}
                        }
                        if (nome != null && !nome.isBlank()) {
                            porNome.put(Texto.normalizarNome(nome), mat);
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("alesp: erro ao ler deputados.xml: " + e.getMessage());
        }
    }

    static Map<String, String> carregarDatasReunioes(Contexto ctx) {
        Map<String, String> datas = new HashMap<>();
        Coleta.Arquivo arqReunioes = Coleta.metadados(ctx, "alesp", "comissoes_permanentes_reunioes.xml");
        if (arqReunioes == null) {
            return datas;
        }
        Path caminho = Coleta.caminho(ctx, arqReunioes);
        if (!Files.exists(caminho)) {
            return datas;
        }
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        try (InputStream in = Files.newInputStream(caminho)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in, "UTF-8");
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT && "ReuniaoComissao".equals(reader.getLocalName())) {
                    String idReuniao = null;
                    String dataStr = null;
                    while (reader.hasNext()) {
                        int sub = reader.next();
                        if (sub == XMLStreamConstants.START_ELEMENT) {
                            String tag = reader.getLocalName();
                            String text = reader.getElementText();
                            if ("IdReuniao".equals(tag)) idReuniao = text;
                            else if ("Data".equals(tag)) dataStr = text;
                        } else if (sub == XMLStreamConstants.END_ELEMENT && "ReuniaoComissao".equals(reader.getLocalName())) {
                            break;
                        }
                    }
                    if (idReuniao != null && dataStr != null && dataStr.length() >= 10) {
                        datas.put(idReuniao.strip(), dataStr.substring(0, 10));
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("alesp: erro ao ler comissoes_permanentes_reunioes.xml: " + e.getMessage());
        }
        return datas;
    }

    private static String converterTipoVoto(String tipo, String texto) {
        if ("F".equalsIgnoreCase(tipo)) return "Favorável";
        if ("C".equalsIgnoreCase(tipo)) return "Contrário";
        if ("P".equalsIgnoreCase(tipo)) return "Em separado";
        if (texto != null && !texto.isBlank()) {
            return texto.strip();
        }
        return "Registrado";
    }

    static List<Participacao> participacao(Map<String, int[]> contagens, Prov prov) {
        if (prov == null) {
            return List.of();
        }
        List<Participacao> lista = new ArrayList<>();
        contagens.forEach((ano, valores) -> {
            int total = valores[0];
            int votou = valores[1];
            lista.add(new Participacao(ano, total, votou, total - votou, Map.of(), prov));
        });
        lista.sort(Comparator.comparing(Participacao::periodo).reversed());
        return lista;
    }

    public record TipoNatureza(String nome, String sigla) {
    }

    /** Natureza da propositura, com o nome da tabela da fonte (naturezas-documento.xml). A sigla é a do projeto. */
    public static TipoNatureza natureza(String idNat) {
        if (idNat == null) return new TipoNatureza("Proposição", "PROP");
        return switch (idNat.strip()) {
            case "1" -> new TipoNatureza("Projeto de Lei", "PL");
            case "2" -> new TipoNatureza("Projeto de Lei Complementar", "PLC");
            case "3" -> new TipoNatureza("Projeto de Resolução", "PR");
            case "4" -> new TipoNatureza("Projeto de Decreto Legislativo", "PDL");
            case "5" -> new TipoNatureza("Proposta de Emenda à Constituição", "PEC");
            case "6" -> new TipoNatureza("Moção", "MOC");
            // A natureza 7 reúne votos de congratulações, votos de pesar e comissões de representação.
            case "7" -> new TipoNatureza("Requerimento", "REQ");
            case "8" -> new TipoNatureza("Requerimento de Informação", "RIC");
            case "9" -> new TipoNatureza("Indicação", "IND");
            case "1000000003" -> new TipoNatureza("Requerimento de Comissão", "REQ");
            default -> new TipoNatureza("Proposição", "PROP");
        };
    }

    static void processarProposicoes(Contexto ctx, Map<String, Acumulado> acumulados,
                                     Map<Integer, String> matriculaPorIdAutor) throws Exception {
        Coleta.Arquivo arqAutores = Coleta.metadados(ctx, "alesp", "documento_autor.zip");
        Coleta.Arquivo arqProps = Coleta.metadados(ctx, "alesp", "proposituras.zip");
        if (arqAutores == null || arqProps == null) {
            return;
        }
        Path camAutores = Coleta.caminho(ctx, arqAutores);
        Path camProps = Coleta.caminho(ctx, arqProps);
        if (!Files.exists(camAutores) || !Files.exists(camProps)) {
            return;
        }

        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);

        Map<String, List<String>> matriculasPorDocumento = new HashMap<>();

        // 1. Ler documento_autor.xml em streaming do zip
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(camAutores))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("documento_autor.xml".equalsIgnoreCase(entry.getName())) {
                    XMLStreamReader reader = factory.createXMLStreamReader(zis, "UTF-8");
                    while (reader.hasNext()) {
                        int event = reader.next();
                        if (event == XMLStreamConstants.START_ELEMENT && "DocumentoAutor".equals(reader.getLocalName())) {
                            String idAutorStr = null, idDoc = null;
                            while (reader.hasNext()) {
                                int sub = reader.next();
                                if (sub == XMLStreamConstants.START_ELEMENT) {
                                    String tag = reader.getLocalName();
                                    String text = reader.getElementText();
                                    if ("IdAutor".equals(tag)) idAutorStr = text;
                                    else if ("IdDocumento".equals(tag)) idDoc = text;
                                } else if (sub == XMLStreamConstants.END_ELEMENT && "DocumentoAutor".equals(reader.getLocalName())) {
                                    break;
                                }
                            }
                            if (idAutorStr != null && idDoc != null) {
                                try {
                                    int idAut = Integer.parseInt(idAutorStr.strip());
                                    String mat = matriculaPorIdAutor.get(idAut);
                                    if (mat != null) {
                                        matriculasPorDocumento.computeIfAbsent(idDoc.strip(), k -> new ArrayList<>()).add(mat);
                                    }
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                    }
                    break;
                }
            }
        }

        if (matriculasPorDocumento.isEmpty()) {
            return;
        }

        Prov prov = Prov.de(FONTE_PROPOSITURAS, REPO + "/processo_legislativo/proposituras.zip", arqProps);
        FonteUsada fonteUsada = FonteUsada.de(FONTE_PROPOSITURAS, arqProps);
        // O arquivo repete o mesmo documento em registros iguais (197 dos 30.603 documentos de 2022 em diante, na
        // captura de 2024): cada documento entra uma vez no perfil (ADR-0068).
        Set<String> documentosLidos = new HashSet<>();

        // 2. Ler proposituras.xml em streaming do zip
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(camProps))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("proposituras.xml".equalsIgnoreCase(entry.getName())) {
                    XMLStreamReader reader = factory.createXMLStreamReader(zis, "UTF-8");
                    while (reader.hasNext()) {
                        int event = reader.next();
                        if (event == XMLStreamConstants.START_ELEMENT && "propositura".equals(reader.getLocalName())) {
                            String anoStr = null, idDoc = null, idNat = null, nroStr = null, ementaRaw = null, dtPub = null;
                            while (reader.hasNext()) {
                                int sub = reader.next();
                                if (sub == XMLStreamConstants.START_ELEMENT) {
                                    String tag = reader.getLocalName();
                                    String text = reader.getElementText();
                                    if ("AnoLegislativo".equals(tag)) anoStr = text;
                                    else if ("IdDocumento".equals(tag)) idDoc = text;
                                    else if ("IdNatureza".equals(tag)) idNat = text;
                                    else if ("NroLegislativo".equals(tag)) nroStr = text;
                                    else if ("Ementa".equals(tag)) ementaRaw = text;
                                    else if ("DtPublicacao".equals(tag)) dtPub = text;
                                } else if (sub == XMLStreamConstants.END_ELEMENT && "propositura".equals(reader.getLocalName())) {
                                    break;
                                }
                            }

                            if (idDoc != null && anoStr != null) {
                                try {
                                    int ano = Integer.parseInt(anoStr.strip());
                                    if (ano >= 2022) {
                                        List<String> mats = matriculasPorDocumento.get(idDoc.strip());
                                        if (mats != null && !mats.isEmpty() && documentosLidos.add(idDoc.strip())) {
                                            Integer nro = nroStr == null || nroStr.isBlank() ? null : Integer.parseInt(nroStr.strip());
                                            TipoNatureza nat = natureza(idNat);
                                            String ident = nro != null ? (nat.sigla() + " " + nro + "/" + ano) : (nat.nome() + " " + idDoc.strip());
                                            String ementa = Guarda.semCpf(ementaRaw);
                                            String dataApresentacao = (dtPub != null && dtPub.length() >= 10) ? dtPub.substring(0, 10) : null;
                                            String urlTexto = SITE + "/propositura/" + idDoc.strip();

                                            Proposicao prop = new Proposicao(idDoc.strip(), nat.nome(), nro, ano, ident,
                                                    ementa, "Apresentada", null, dataApresentacao, null, true, urlTexto, prov);

                                            for (String mat : new LinkedHashSet<>(mats)) {
                                                Acumulado ac = acumulados.get(mat);
                                                if (ac != null) {
                                                    ac.proposicoes.add(prop);
                                                    ac.fontes.computeIfAbsent("proposicoes", k -> new ArrayList<>()).add(fonteUsada);
                                                }
                                            }
                                        }
                                    }
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                    }
                    break;
                }
            }
        }

        for (Acumulado ac : acumulados.values()) {
            ac.proposicoes.sort(Comparator.comparing(Proposicao::dataApresentacao, Comparator.nullsLast(Comparator.reverseOrder())));
        }
    }

    private static String primeiro(String... valores) {
        for (String v : valores) {
            if (v != null && !v.isBlank()) {
                return v.strip();
            }
        }
        return null;
    }
}
