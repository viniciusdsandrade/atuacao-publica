package etl;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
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
import java.util.regex.Pattern;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** publish: junta as fontes normalizadas num perfil por político, com as votações e os eleitos, valida e grava data/publicado. */
public final class Publicador {

    /** Mesmos blocos para todos os políticos do mesmo cargo (política editorial). */
    static final Map<String, List<String>> BLOCOS = Map.ofEntries(
            Map.entry("deputado_federal", List.of("mandatos", "participacao_votacoes", "votos", "despesas", "proposicoes", "emendas",
                    "discursos", "eventos", "orgaos_e_frentes", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("senador", List.of("mandatos", "participacao_votacoes", "votos", "despesas", "proposicoes", "emendas",
                    "discursos", "eventos", "orgaos_e_frentes", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("deputado_estadual", List.of("mandatos", "participacao_votacoes", "votos", "despesas", "proposicoes",
                    "discursos", "eventos", "orgaos_e_frentes", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("deputado_distrital", List.of("mandatos", "participacao_votacoes", "votos", "despesas", "proposicoes",
                    "discursos", "eventos", "orgaos_e_frentes", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("vereador", List.of("mandatos", "participacao_votacoes", "votos", "despesas", "proposicoes",
                    "discursos", "eventos", "orgaos_e_frentes", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("presidente", List.of("mandatos", "candidaturas", "financiamento_campanha", "despesas_executivo", "atos_normativos", "agenda_oficial",
                    "posicionamentos_declarados")),
            Map.entry("governador", List.of("mandatos", "candidaturas", "financiamento_campanha", "despesas_executivo", "atos_normativos", "agenda_oficial",
                    "posicionamentos_declarados")),
            Map.entry("prefeito", List.of("mandatos", "candidaturas", "financiamento_campanha", "despesas_executivo", "atos_normativos", "agenda_oficial",
                    "posicionamentos_declarados")),
            Map.entry("vice_prefeito", List.of("mandatos", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("vice_presidente", List.of("mandatos", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")),
            Map.entry("vice_governador", List.of("mandatos", "candidaturas", "financiamento_campanha", "posicionamentos_declarados")));

    /** Ordem dos blocos no perfil. Quem ocupou mais de um cargo recebe os blocos de todos eles (ADR-0006). */
    private static final List<String> ORDEM_DOS_BLOCOS = List.of("mandatos", "participacao_votacoes", "votos", "despesas",
            "proposicoes", "emendas", "discursos", "eventos", "orgaos_e_frentes", "candidaturas", "financiamento_campanha",
            "despesas_executivo", "atos_normativos", "agenda_oficial", "posicionamentos_declarados");

    static List<String> blocosDoPerfil(Perfil perfil) {
        Set<String> cargos = perfil.cargos.isEmpty() ? Set.of(perfil.cargo) : perfil.cargos;
        List<String> blocos = new ArrayList<>();
        for (String bloco : ORDEM_DOS_BLOCOS) {
            for (String cargo : cargos) {
                List<String> permitidos = BLOCOS.get(cargo);
                if (permitidos != null && permitidos.contains(bloco)) {
                    blocos.add(bloco);
                    break;
                }
            }
        }
        return blocos;
    }

    /** Blocos com muitos registros: o perfil traz contagens e os mais recentes; o detalhe vai por ano. */
    private static final Map<String, String> AMOSTRA = Map.of(
            "votos", "voto", "proposicoes", "tipo", "discursos", "tipo", "eventos", "tipo",
            "atos_normativos", "tipo", "agenda_oficial", "");
    static final Map<String, String> CAMPO_DATA = Map.of(
            "votos", "data", "proposicoes", "data_apresentacao", "discursos", "data", "eventos", "data",
            "atos_normativos", "data", "agenda_oficial", "data", "despesas", "data");
    /** Arquivo fora de data/publicado que registra bloqueio da trava (ADR-0006) para o alerta da mesma execução (ADR-0138). */
    static final String ARQUIVO_BLOQUEIO = "publish-bloqueado.json";
    private static final int LIMITE_PERFIS_BLOQUEIO = 50;
    /** Casa com menos perfis em exercício que isso não entra na conferência de queda. */
    private static final int MINIMO_PARA_QUEDA = 10;
    /** Fonte da CLI de onde vem cada bloco, para marcar bloco desatualizado quando a coleta falha. */
    private static final Map<String, String> ORIGEM_DO_BLOCO = Map.of("candidaturas", "tse", "atos_normativos", "executivo",
            "despesas_executivo", "tcesp", "emendas", "cgu", "financiamento_campanha", "tse");
    /** Valores de cada emenda, somados por ano no perfil (ADR-0030). */
    static final List<String> VALORES_DE_EMENDA = List.of("valor_empenhado", "valor_liquidado", "valor_pago", "restos_inscritos",
            "restos_cancelados", "restos_pagos");
    static final int RECENTES = 20;
    static final int LIMITE_ORGAOS_INLINE = 40;
    private static final Pattern PAPEL_LIDERANCA = Pattern.compile(
            "^(presidente|presidenta|1[ºª]?\\s*vice|2[ºª]?\\s*vice|3[ºª]?\\s*vice|vice-presid|coordenador|relator|ouvidor|procurador|corregedor|secret[aá]ri)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static final List<String> FONTES_CLI = List.of("camara", "senado", "tse", "executivo", "sapl", "tcesp", "cgu", "agenda", "contrib", "alesp", "executivosp", "executivomg", "executivogo", "executivoes", "executivors", "executivoba", "executivope", "executivosc", "executivoms", "executivodf", "executivoac", "executivopr", "executivose", "executivorn", "executivoro", "executivoto", "executivopi", "almg", "alep", "alba", "alerj", "alrs", "alece", "alesc", "alego", "ales", "alepa", "alepe", "cldf", "almt", "alems", "alpb", "aleam", "aleal", "alero", "alepi", "alrn", "aleto", "alese", "alema", "aleac", "alerr", "alap", "cmsp", "caraguatatuba", "paulinia");

    /** Perfil em construção, antes da validação. */
    static final class Perfil {
        String id;
        String nome;
        String cargo;
        String esfera;
        String ente;
        String uf;
        String partido;
        String situacao;
        String foto;
        /** Identificador externo principal ("camara:204554"), usado para reaproveitar o id publicado. */
        String chaveExterna;
        /** Fonte da CLI que originou o perfil (camara, senado, tse). */
        String fonteCli;
        final Map<String, String> ids = new LinkedHashMap<>();
        final Map<String, String> tse = new TreeMap<>();
        final List<JsonNode> links = new ArrayList<>();
        final Map<String, List<JsonNode>> registros = new LinkedHashMap<>();
        /** Blocos normalizados de cada casa legislativa da pessoa, lidos na publicação do perfil. */
        final List<Path> arquivosDeBlocos = new ArrayList<>();
        final Map<String, List<JsonNode>> fontes = new LinkedHashMap<>();
        /** Ids que redirecionam para este perfil (ADR-0002, item 6). */
        final Set<String> aliases = new LinkedHashSet<>();
        /** Todos os cargos da pessoa na cobertura: o perfil traz os blocos de cada um (ADR-0006). */
        final Set<String> cargos = new LinkedHashSet<>();
        /** Nomes parlamentares oficiais da pessoa nas casas em que atuou, para vínculo de emendas. */
        final Set<String> nomesParlamentares = new LinkedHashSet<>();
        /** Nomes civis oficiais da Câmara ou Senado, usados como último recurso no vínculo de emendas. */
        final Set<String> nomesCivis = new LinkedHashSet<>();
        /** Chaves da pessoa no arquivo dos apoios a emendas de comissão e de relator (ADR-0186). */
        final Set<String> chavesDeApoio = new LinkedHashSet<>();
        boolean emExercicio;
        /** Prioridade do papel principal: em exercício, depois posse prevista, depois fora de exercício. */
        int prioridade;
        java.time.LocalDate inicioDoPapel;

        static final int FORA_DE_EXERCICIO = 1;
        static final int POSSE_PREVISTA = 2;
        static final int EM_EXERCICIO = 3;

        /** Registra um papel. O principal define cargo, situação e local do perfil. */
        void papel(String cargo, String esfera, String ente, String uf, String partido, String situacao, int prioridade,
                   java.time.LocalDate inicio) {
            cargos.add(cargo);
            boolean principal = this.cargo == null || prioridade > this.prioridade || prioridade == this.prioridade
                    && inicio != null && (inicioDoPapel == null || inicio.isAfter(inicioDoPapel));
            if (principal) {
                this.cargo = cargo;
                this.esfera = esfera;
                this.ente = ente;
                this.uf = uf;
                this.partido = partido;
                this.situacao = situacao;
                this.prioridade = prioridade;
                this.inicioDoPapel = inicio;
                this.emExercicio = prioridade == EM_EXERCICIO;
            }
        }

        List<JsonNode> bloco(String nome) {
            return registros.computeIfAbsent(nome, k -> new ArrayList<>());
        }

        /** Registros manuais (posicionamentos, agenda) não dependem de coleta e nunca ficam desatualizados. */
        String origemDoBloco(String nome) {
            if (nome.equals("posicionamentos_declarados")) {
                return null;
            }
            if (nome.equals("agenda_oficial")) {
                return cargos.contains("presidente") ? "agenda" : (cargos.contains("governador") ? Vinculo.EXECUTIVOS_ESTADUAIS.get(uf) : null);
            }
            if (nome.equals("atos_normativos")) {
                if (cargos.contains("governador")) {
                    return Vinculo.EXECUTIVOS_ESTADUAIS.get(uf);
                }
                if (cargos.contains("prefeito") && !cargos.contains("presidente")) {
                    // Só o município do piloto tem atos pelo SAPL. Nos outros o bloco não tem coleta, e não envelhece.
                    return etl.fontes.Sapl.IBGE.equals(ente) ? "sapl" : null;
                }
            }
            if (nome.equals("despesas_executivo")) {
                return cargos.contains("presidente") ? "cgu" : (cargos.contains("governador") ? Vinculo.EXECUTIVOS_ESTADUAIS.get(uf) : "tcesp");
            }
            return ORIGEM_DO_BLOCO.getOrDefault(nome, fonteCli);
        }
    }

    private final Contexto ctx;
    private final List<Meta.Rejeitado> rejeitados = new ArrayList<>();
    /** Blocos com registro e sem fonte declarada pelo adaptador, por nome do bloco: as fontes vieram dos registros. */
    private final Map<String, Integer> blocosSemFonteDeclarada = new TreeMap<>();
    private final Map<String, Meta.Cursor> cursores = new HashMap<>();
    private final Frescor frescor;
    private final Votacoes votacoes;
    private final Cobertura cobertura;
    private final Fornecedores fornecedores;
    private final Emendas emendas;
    private final Somas somas;

    public Publicador(Contexto ctx) {
        this.ctx = ctx;
        this.frescor = new Frescor(ctx.hoje());
        this.votacoes = new Votacoes(ctx);
        this.cobertura = new Cobertura(ctx.hoje().getYear());
        this.fornecedores = new Fornecedores(ctx);
        this.emendas = new Emendas(ctx);
        this.somas = new Somas(ctx.hoje().getYear(), Meta.pasta(ctx).resolve("somas.json"));
        for (String fonte : FONTES_CLI) {
            cursores.put(fonte, Meta.cursor(ctx, fonte));
        }
    }

    public int publicar() {
        Instant inicio = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        limparBloqueio();
        Catalogo catalogo = Catalogo.carregar(ctx);
        Anterior anterior = anterior();
        Eleitos eleitos = new Eleitos();
        List<Perfil> perfis = new ArrayList<>(Vinculo.perfis(ctx, catalogo, eleitos));
        Map<String, String> aliases = identificadores(perfis, anterior);
        Contribuicoes.anexar(ctx, catalogo, perfis, aliases, rejeitados);
        Vinculo.executivosEstaduais(ctx, perfis);

        votacoes.identificar(perfis);

        // Monta numa pasta nova e só troca pela publicada se nenhum perfil anterior sumir (ADR-0006).
        Path pasta = ctx.publicado().resolve("politicos");
        Path nova = ctx.publicado().resolve("politicos.novo");
        apagar(nova);
        ArrayNode indice = Json.SAIDA.createArrayNode();
        Set<String> publicados = new HashSet<>();
        perfis.sort(Comparator.comparing(p -> Texto.normalizarNome(p.nome)));
        for (Perfil perfil : perfis) {
            ObjectNode documento = documento(perfil, nova);
            ObjectNode custo = CustoDoMandato.doPerfil(ctx.normalizado(), perfil.id, perfil.ids, ctx.agora());
            if (custo != null) {
                gravarValidado("custo", nova.resolve(perfil.id).resolve("custo.json.gz"), custo, true);
                documento.put("custo_do_mandato", "politicos/" + perfil.id + "/custo.json.gz");
            }
            List<String> erros = ctx.validador().validar("politico", documento);
            String caminho = caminhoDoPerfil(perfil.id);
            if (!erros.isEmpty()) {
                System.err.println("publish: rejeitado: " + caminho + ": " + String.join("; ", erros));
                rejeitados.add(new Meta.Rejeitado(caminho, "schema: " + String.join("; ", erros.subList(0, Math.min(3, erros.size())))));
                continue;
            }
            Json.gravarGz(nova.resolve(arquivoDoPerfil(perfil.id)), documento);
            indice.add(entradaDoIndice(documento));
            publicados.add(perfil.id);
        }
        aliases.values().removeIf(destino -> !publicados.contains(destino));
        List<String> sumiram = sumiram(anterior, publicados, aliases, listaDoAmbiente("ETL_PERMITIR_REMOCAO"));
        List<Somas.Problema> problemas = somas.problemas(listaDoAmbiente("ETL_ACEITAR_SOMAS"));
        if (!sumiram.isEmpty() || !problemas.isEmpty()) {
            apagar(nova);
            gravarBloqueio(ctx.dados().resolve(ARQUIVO_BLOQUEIO), ctx.agora(), Meta.pasta(ctx).resolve("execucao.json"), sumiram, problemas);
            if (!sumiram.isEmpty()) {
                System.err.println("publish: bloqueado: " + sumiram.size() + " perfil(is) da publicação anterior sumiriam: "
                        + String.join(", ", sumiram.subList(0, Math.min(20, sumiram.size()))));
            }
            for (Somas.Problema p : problemas) {
                System.err.println("publish: bloqueado: soma das despesas de " + p.fonteId() + " em " + p.ano() + " " + p.motivo() + ": de "
                        + p.antes() + " para " + p.agora());
            }
            System.err.println("publish: nada foi gravado; o site continua com a publicação anterior (ADR-0006 e ADR-0160)");
            return 1;
        }
        List<Meta.Queda> quedas = quedas(anterior.emExercicio(), emExercicio(indice));
        for (Meta.Queda q : quedas) {
            System.err.println("publish: queda de perfis em exercício: " + q.cargo() + " em " + q.ente() + ", de " + q.antes() + " para " + q.depois());
        }
        Path votacoesNovas = ctx.publicado().resolve("votacoes.novo");
        apagar(votacoesNovas);
        rejeitados.addAll(votacoes.gravar(votacoesNovas, publicados, catalogo));
        Path fornecedoresNovos = ctx.publicado().resolve("fornecedores.novo");
        apagar(fornecedoresNovos);
        rejeitados.addAll(fornecedores.gravar(fornecedoresNovos, publicados, catalogo));
        Path emendasNovas = ctx.publicado().resolve("emendas.novo");
        apagar(emendasNovas);
        rejeitados.addAll(emendas.gravar(emendasNovas, publicados));
        Path pastaDosEleitos = ctx.publicado().resolve("eleitos");
        apagar(pastaDosEleitos);
        rejeitados.addAll(eleitos.gravar(ctx, pastaDosEleitos, indice));
        apagar(pasta);
        mover(nova, pasta);
        Path pastaDasVotacoes = ctx.publicado().resolve("votacoes");
        apagar(pastaDasVotacoes);
        mover(votacoesNovas, pastaDasVotacoes);
        Path pastaDosFornecedores = ctx.publicado().resolve("fornecedores");
        apagar(pastaDosFornecedores);
        mover(fornecedoresNovos, pastaDosFornecedores);
        // Sem o arquivo da CGU nada foi gravado, e fica a pasta anterior.
        if (Files.exists(emendasNovas)) {
            Path pastaDasEmendas = ctx.publicado().resolve("emendas");
            apagar(pastaDasEmendas);
            mover(emendasNovas, pastaDasEmendas);
        }
        ObjectNode mapa = Json.SAIDA.createObjectNode();
        aliases.forEach(mapa::put);
        gravarValidado("indice", ctx.publicado().resolve("index.json"), Json.SAIDA.createObjectNode()
                .put("gerado_em", ctx.agora().toString())
                .put("total", indice.size())
                .<ObjectNode>set("politicos", indice)
                .set("aliases", mapa));
        gravarValidado("fontes", ctx.publicado().resolve("fontes.json"), Json.arvore(catalogo.itens()));
        gravarValidado("casas", ctx.publicado().resolve("casas.json"), Json.SAIDA.createObjectNode().put("gerado_em", ctx.agora().toString())
                .set("casas", cobertura.casas(catalogo.itens())));
        gerarDumps(indice, ctx.publicado().resolve("dumps"), ctx.agora());
        gravarFrescor();
        gravarValidado("somas", Meta.pasta(ctx).resolve("somas.json"), Json.SAIDA.createObjectNode().put("gerado_em", ctx.agora().toString())
                .set("somas", Json.arvore(somas.linhas())));

        List<Meta.StatusFonte> status = new ArrayList<>();
        for (String fonte : FONTES_CLI) {
            Meta.Cursor c = cursores.get(fonte);
            status.add(new Meta.StatusFonte(fonte, c.status(), c.ultimaColetaOk(), c.erros().isEmpty() ? null : c.erros().getFirst(),
                    c.parcialDesde()));
        }
        Meta.Execucao execucao = new Meta.Execucao(new Meta.Projeto(Projeto.NOME, Projeto.VERSAO, ctx.repositorioUrl()),
                inicio, Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS), status, publicados.size(), rejeitados, quedas);
        gravarValidado("execucao", Meta.pasta(ctx).resolve("execucao.json"), Json.arvore(execucao));
        System.out.println("publish: " + publicados.size() + " perfis publicados, " + aliases.size() + " alias(es), " + rejeitados.size() + " rejeição(ões)");
        if (!blocosSemFonteDeclarada.isEmpty()) {
            System.out.println("publish: blocos sem fonte declarada pelo adaptador, com as fontes tiradas dos registros: " + blocosSemFonteDeclarada);
        }
        rejeitados.stream().limit(10).forEach(r -> System.out.println("publish: rejeitado " + r.arquivo() + ": " + r.motivo()));
        return publicados.isEmpty() ? 1 : 0;
    }

    /** Data mais nova, datas impossíveis e nomes sem perfil de cada fonte e bloco (ADR-0117). Avisa, e não bloqueia. */
    private void gravarFrescor() {
        Path arquivo = Meta.pasta(ctx).resolve("frescor.json");
        List<Frescor.Linha> linhas = frescor.linhas(Ligacao.todas(ctx), Frescor.anteriores(arquivo));
        for (Frescor.Linha l : linhas) {
            if (!l.avisos().isEmpty()) {
                StringBuilder campos = new StringBuilder();
                for (Frescor.Esvaziado e : l.camposEsvaziados()) {
                    campos.append(campos.isEmpty() ? "; campos esvaziados: " : ", ").append(e.campo()).append(" de ")
                            .append(e.preenchidosAntes()).append(" para ").append(e.preenchidos());
                }
                System.err.println("publish: " + l.fonteId() + ", " + l.bloco() + ": " + String.join(", ", l.avisos()) + "; último registro de "
                        + l.ultimaData() + ", limite de " + l.limiteDias() + " dias, " + l.datasImpossiveis() + " data(s) impossível(is)" + campos);
            }
        }
        gravarValidado("frescor", arquivo, Json.SAIDA.createObjectNode().put("gerado_em", ctx.agora().toString())
                .set("blocos", Json.arvore(linhas)));
    }

    ObjectNode documento(Perfil perfil, Path pasta) {
        ObjectNode doc = Json.SAIDA.createObjectNode();
        doc.put("id", perfil.id).put("nome", perfil.nome).put("cargo_atual", perfil.cargo).put("esfera", perfil.esfera)
                .put("ente", perfil.ente).put("uf", perfil.uf).put("partido_atual", perfil.partido)
                .put("situacao", situacaoPadronizada(perfil.situacao)).put("em_exercicio", perfil.emExercicio).put("foto_url", Texto.url(perfil.foto));
        ObjectNode ids = doc.putObject("ids_externos");
        perfil.ids.forEach(ids::put);
        if (!perfil.tse.isEmpty()) {
            ObjectNode tse = ids.putObject("tse");
            perfil.tse.forEach(tse::put);
        }
        ArrayNode links = doc.putArray("links_oficiais");
        perfil.links.forEach(links::add);
        doc.put("atualizado_em", ctx.agora().toString());
        ObjectNode blocos = doc.putObject("blocos");
        Map<String, List<JsonNode>> todos = registrosDoPerfil(perfil);
        for (String bloco : blocosDoPerfil(perfil)) {
            List<JsonNode> registros = seguros(perfil, bloco, todos.getOrDefault(bloco, List.of()));
            frescor.contar(bloco, registros);
            cobertura.ler(bloco, registros);
            if (bloco.equals("votos")) {
                votacoes.ler(perfil, todos.getOrDefault("mandatos", List.of()), registros);
            }
            if (bloco.equals("discursos")) {
                votacoes.lerFalas(perfil, registros);
            }
            if (bloco.equals("despesas")) {
                fornecedores.ler(perfil.id, registros);
            }
            if (bloco.equals("despesas") || bloco.equals("despesas_executivo")) {
                somas.ler(registros);
            }
            if (bloco.equals("emendas")) {
                emendas.ler(perfil.id, registros);
            }
            ObjectNode no = bloco(perfil, bloco, bloco.equals("proposicoes") ? votacoes.comVotacoes(registros) : registros, pasta);
            ObjectNode apoios = bloco.equals("emendas") ? emendas.apoios(perfil.id, perfil.chavesDeApoio) : null;
            if (apoios != null) {
                no.set("apoios", apoios);
            }
            blocos.set(bloco, no);
        }
        return doc;
    }

    /** Registros em memória mais os blocos da casa legislativa lidos do normalizado agora, só para este perfil. */
    private static Map<String, List<JsonNode>> registrosDoPerfil(Perfil perfil) {
        Map<String, List<JsonNode>> registros = new LinkedHashMap<>();
        perfil.registros.forEach((bloco, lista) -> registros.put(bloco, new ArrayList<>(lista)));
        for (Path arquivo : perfil.arquivosDeBlocos) {
            JsonNode blocos = Json.ler(arquivo);
            for (var bloco : blocos.properties()) {
                if (!bloco.getKey().equals("fontes") && !bloco.getKey().equals("mandatos")) {
                    List<JsonNode> lista = registros.computeIfAbsent(bloco.getKey(), k -> new ArrayList<>());
                    bloco.getValue().forEach(lista::add);
                }
            }
        }
        return registros;
    }

    /** Remove registro com CPF, telefone ou e-mail. O motivo vai para o relatório, sem o trecho. */
    private List<JsonNode> seguros(Perfil perfil, String bloco, List<JsonNode> registros) {
        List<JsonNode> seguros = new ArrayList<>();
        for (JsonNode registro : registros) {
            List<String> violacoes = Guarda.violacoes(registro);
            if (violacoes.isEmpty()) {
                seguros.add(registro);
            } else {
                rejeitados.add(new Meta.Rejeitado(caminhoDoPerfil(perfil.id),
                        "registro removido de " + bloco + ": " + violacoes.getFirst()));
            }
        }
        return seguros;
    }

    /**
     * Fontes de um bloco: as declaradas pelo adaptador, sem repetição. Bloco com registro e sem fonte declarada cita a
     * proveniência dos próprios registros, para que nenhum bloco com dado saia sem fonte e sem data.
     */
    static List<JsonNode> fontesDoBloco(List<JsonNode> declaradas, List<JsonNode> registros) {
        Set<JsonNode> fontes = new LinkedHashSet<>(declaradas);
        if (fontes.isEmpty()) {
            for (JsonNode r : registros) {
                if (r.hasNonNull("fonte_id") && r.hasNonNull("url_origem") && r.hasNonNull("capturado_em")) {
                    fontes.add(Json.SAIDA.createObjectNode().put("fonte_id", r.get("fonte_id").stringValue())
                            .put("url_origem", r.get("url_origem").stringValue()).put("capturado_em", r.get("capturado_em").stringValue()));
                }
            }
        }
        return new ArrayList<>(fontes);
    }

    private ObjectNode bloco(Perfil perfil, String bloco, List<JsonNode> registros, Path pasta) {
        ObjectNode no = Json.SAIDA.createObjectNode();
        List<JsonNode> declaradas = perfil.fontes.getOrDefault(bloco, List.of());
        List<JsonNode> fontes = fontesDoBloco(declaradas, registros);
        if (declaradas.isEmpty() && !fontes.isEmpty()) {
            blocosSemFonteDeclarada.merge(bloco, 1, Integer::sum);
        }
        ArrayNode listaFontes = no.putArray("fontes");
        Instant atualizado = null;
        for (JsonNode f : fontes) {
            listaFontes.add(f);
            Instant capturado = Instant.parse(f.get("capturado_em").stringValue());
            atualizado = atualizado == null || capturado.isAfter(atualizado) ? capturado : atualizado;
        }
        no.put("atualizado_em", atualizado == null ? null : atualizado.toString());
        String origem = perfil.origemDoBloco(bloco);
        no.put("desatualizado", origem != null && cursores.containsKey(origem) && cursores.get(origem).desatualizado());
        no.put("total", registros.size());

        if (bloco.equals("despesas")) {
            despesas(perfil, registros, no, pasta);
        } else if (bloco.equals("emendas")) {
            emendas(perfil, registros, no, pasta);
        } else if (bloco.equals("despesas_executivo")) {
            despesasAgregadas(registros, no);
        } else if (bloco.equals("orgaos_e_frentes") && registros.size() > LIMITE_ORGAOS_INLINE) {
            orgaosEFrentes(perfil, registros, no, pasta);
        } else if (AMOSTRA.containsKey(bloco)) {
            amostra(perfil, bloco, registros, no, pasta);
        } else {
            ArrayNode lista = no.putArray("registros");
            registros.forEach(lista::add);
        }
        return no;
    }

    /**
     * Órgãos, comissões e frentes (ADR-0062): acima do limite inline, publica a lista completa em JSON.gz e
     * preserva no perfil todos os colegiados que não são frentes, frentes em que há liderança e as 20 frentes seguintes.
     */
    private void orgaosEFrentes(Perfil perfil, List<JsonNode> registros, ObjectNode no, Path pasta) {
        Map<String, Integer> porTipo = new TreeMap<>();
        for (JsonNode r : registros) {
            porTipo.merge(textoOuPadrao(r, "tipo", "(vazio na fonte)"), 1, Integer::sum);
        }
        ObjectNode tipos = no.putObject("por_tipo");
        porTipo.forEach(tipos::put);

        List<JsonNode> ordenados = new ArrayList<>(registros);
        ordenados.sort(Comparator.comparingInt(Publicador::categoriaOrgao)
                .thenComparing(Comparator.comparing((JsonNode r) -> textoOuVazio(r, "inicio")).reversed())
                .thenComparing(r -> textoOuVazio(r, "nome")));

        String caminho = "politicos/" + perfil.id + "/orgaos_e_frentes.json.gz";
        ObjectNode detalhe = Json.SAIDA.createObjectNode()
                .put("politico_id", perfil.id)
                .put("tipo", "orgaos_e_frentes")
                .putNull("ano")
                .put("gerado_em", ctx.agora().toString());
        ArrayNode lista = detalhe.putArray("registros");
        ordenados.forEach(lista::add);
        List<String> erros = ctx.validador().validar("detalhe", detalhe);
        if (!erros.isEmpty()) {
            System.err.println("publish: rejeitado: " + caminho + ": " + String.join("; ", erros));
            rejeitados.add(new Meta.Rejeitado(caminho, "schema: " + String.join("; ", erros.subList(0, Math.min(3, erros.size())))));
            return;
        }
        Json.gravarGz(pasta.resolve(perfil.id).resolve("orgaos_e_frentes.json.gz"), detalhe);
        no.put("arquivo_completo", caminho);

        ArrayNode recentes = no.putArray("recentes");
        int frentesComuns = 0;
        for (JsonNode r : ordenados) {
            if (categoriaOrgao(r) < 2) {
                recentes.add(r);
            } else if (frentesComuns < RECENTES) {
                recentes.add(r);
                frentesComuns++;
            }
        }
    }

    private static int categoriaOrgao(JsonNode registro) {
        String tipo = textoOuVazio(registro, "tipo");
        if (!tipo.equals("frente")) {
            return 0;
        }
        String papel = textoOuVazio(registro, "papel");
        return !papel.isBlank() && PAPEL_LIDERANCA.matcher(papel.strip()).find() ? 1 : 2;
    }

    private void amostra(Perfil perfil, String bloco, List<JsonNode> registros, ObjectNode no, Path pasta) {
        String campoTipo = AMOSTRA.get(bloco);
        String campoData = CAMPO_DATA.get(bloco);
        List<JsonNode> ordenados = new ArrayList<>(registros);
        ordenados.sort(Comparator.comparing((JsonNode r) -> textoOuVazio(r, campoData)).reversed());
        if (!campoTipo.isEmpty()) {
            Map<String, Integer> porTipo = new TreeMap<>();
            for (JsonNode r : registros) {
                porTipo.merge(tipoNaContagem(bloco, r, textoOuPadrao(r, campoTipo, "(vazio na fonte)")), 1, Integer::sum);
            }
            ObjectNode tipos = no.putObject("por_tipo");
            porTipo.forEach(tipos::put);
        }
        no.set("arquivos", detalhes(perfil, bloco, ordenados, pasta));
        ArrayNode recentes = no.putArray("recentes");
        ordenados.stream().limit(RECENTES).map(r -> bloco.equals("votos") ? votacoes.comMateria(r) : r).forEach(recentes::add);
    }

    /**
     * Tipo na contagem do bloco. No bloco de eventos, a ausência justificada, a falta e a ausência sem indicação de
     * justificativa contam à parte do mesmo tipo de evento: a contagem do tipo continua sendo de presença registrada.
     */
    static String tipoNaContagem(String bloco, JsonNode registro, String tipo) {
        if (bloco.equals("eventos")) {
            String presenca = textoOuVazio(registro, "presenca");
            if (presenca.equals("ausencia_justificada")) {
                return tipo + " · ausência justificada";
            }
            if (presenca.equals("falta")) {
                return tipo + " · falta";
            }
            if (presenca.equals("ausencia")) {
                return tipo + " · ausência";
            }
        }
        return tipo;
    }

    private void despesas(Perfil perfil, List<JsonNode> registros, ObjectNode no, Path pasta) {
        Map<String, BigDecimal[]> porMes = new TreeMap<>();
        Map<String, BigDecimal[]> porCategoria = new TreeMap<>();
        Map<Integer, JsonNode> provPorAno = new HashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode r : registros) {
            BigDecimal valor = r.get("valor").decimalValue();
            int ano = r.get("ano").asInt();
            total = total.add(valor);
            somar(porMes, ano + "|" + String.format("%02d", r.get("mes").asInt()), valor);
            somar(porCategoria, ano + "|" + r.get("categoria").stringValue(), valor);
            provPorAno.putIfAbsent(ano, r);
        }
        no.put("valor_total", total);
        ArrayNode mensal = no.putArray("por_mes");
        porMes.forEach((chave, soma) -> {
            String[] partes = chave.split("\\|", 2);
            mensal.add(agregado(provPorAno.get(Integer.parseInt(partes[0])), Integer.parseInt(partes[0]),
                    Integer.parseInt(partes[1]), null, soma));
        });
        ArrayNode categorias = no.putArray("por_categoria");
        porCategoria.forEach((chave, soma) -> {
            String[] partes = chave.split("\\|", 2);
            categorias.add(agregado(provPorAno.get(Integer.parseInt(partes[0])), Integer.parseInt(partes[0]), null, partes[1], soma));
        });
        List<JsonNode> ordenados = new ArrayList<>(registros);
        ordenados.sort(Comparator.comparing((JsonNode r) -> r.get("ano").asInt() * 100 + r.get("mes").asInt()).reversed());
        no.set("arquivos", detalhes(perfil, "despesas", ordenados, pasta));
    }

    /**
     * Emendas individuais (ADR-0030): o perfil traz a contagem por tipo e a soma de cada valor por ano. Cada emenda fica
     * no detalhe do ano, porque um parlamentar chega a mais de cem emendas na cobertura.
     */
    private void emendas(Perfil perfil, List<JsonNode> registros, ObjectNode no, Path pasta) {
        Map<String, Integer> porTipo = new TreeMap<>();
        Map<Integer, BigDecimal[]> porAno = new TreeMap<>();
        Map<Integer, JsonNode> provPorAno = new HashMap<>();
        for (JsonNode r : registros) {
            porTipo.merge(textoOuPadrao(r, "tipo", "(vazio na fonte)"), 1, Integer::sum);
            int ano = r.get("ano").asInt();
            BigDecimal[] somas = porAno.computeIfAbsent(ano, k -> {
                BigDecimal[] zeros = new BigDecimal[VALORES_DE_EMENDA.size() + 1];
                java.util.Arrays.fill(zeros, BigDecimal.ZERO);
                return zeros;
            });
            somas[0] = somas[0].add(BigDecimal.ONE);
            for (int i = 0; i < VALORES_DE_EMENDA.size(); i++) {
                JsonNode valor = r.get(VALORES_DE_EMENDA.get(i));
                if (valor != null && valor.isNumber()) {
                    somas[i + 1] = somas[i + 1].add(valor.decimalValue());
                }
            }
            provPorAno.putIfAbsent(ano, r);
        }
        ObjectNode tipos = no.putObject("por_tipo");
        porTipo.forEach(tipos::put);
        // Quem foi deputado e senador tem dois códigos na fonte. O site acha por eles quem recebeu cada emenda (ADR-0159).
        Set<String> codigos = new TreeSet<>();
        registros.stream().map(r -> Emendas.autor(Json.texto(r, "codigo"))).filter(java.util.Objects::nonNull).forEach(codigos::add);
        ArrayNode autores = no.putArray("codigos_de_autor");
        codigos.forEach(autores::add);
        ArrayNode anos = no.putArray("por_ano");
        porAno.forEach((ano, somas) -> {
            ObjectNode a = anos.addObject();
            a.put("ano", ano);
            a.put("quantidade", somas[0].intValue());
            for (int i = 0; i < VALORES_DE_EMENDA.size(); i++) {
                a.put(VALORES_DE_EMENDA.get(i), somas[i + 1]);
            }
            JsonNode exemplo = provPorAno.get(ano);
            a.set("fonte_id", exemplo.get("fonte_id"));
            a.set("url_origem", exemplo.get("url_origem"));
            a.set("capturado_em", exemplo.get("capturado_em"));
        });
        List<JsonNode> ordenados = new ArrayList<>(registros);
        ordenados.sort(Comparator.comparing((JsonNode r) -> r.get("ano").asInt()).reversed()
                .thenComparing(r -> textoOuVazio(r, "codigo")));
        no.set("arquivos", detalhes(perfil, "emendas", ordenados, pasta));
    }

    /**
     * Despesas que já chegam somadas por mês e órgão (ADR-0008): o total conta os pagamentos da fonte,
     * e não há arquivo de detalhe, porque nenhum lançamento individual é publicado.
     */
    private static void despesasAgregadas(List<JsonNode> registros, ObjectNode no) {
        Map<String, BigDecimal[]> porMes = new TreeMap<>();
        Map<String, BigDecimal[]> porCategoria = new TreeMap<>();
        Map<Integer, JsonNode> provPorAno = new HashMap<>();
        Map<String, JsonNode> provPorMes = new HashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        int pagamentos = 0;
        for (JsonNode r : registros) {
            BigDecimal valor = r.get("valor").decimalValue();
            int ano = r.get("ano").asInt();
            int quantidade = r.get("quantidade").asInt();
            String chaveMes = ano + "|" + String.format("%02d", r.get("mes").asInt());
            total = total.add(valor);
            pagamentos += quantidade;
            somar(porMes, chaveMes, valor, quantidade);
            somar(porCategoria, ano + "|" + r.get("categoria").stringValue(), valor, quantidade);
            provPorAno.putIfAbsent(ano, r);
            provPorMes.putIfAbsent(chaveMes, r);
        }
        no.put("total", pagamentos);
        no.put("valor_total", total);
        ArrayNode mensal = no.putArray("por_mes");
        porMes.forEach((chave, soma) -> {
            String[] partes = chave.split("\\|", 2);
            mensal.add(agregado(provPorMes.get(chave), Integer.parseInt(partes[0]), Integer.parseInt(partes[1]), null, soma));
        });
        ArrayNode categorias = no.putArray("por_categoria");
        porCategoria.forEach((chave, soma) -> {
            String[] partes = chave.split("\\|", 2);
            categorias.add(agregado(provPorAno.get(Integer.parseInt(partes[0])), Integer.parseInt(partes[0]), null, partes[1], soma));
        });
    }

    private static ObjectNode agregado(JsonNode exemplo, int ano, Integer mes, String categoria, BigDecimal[] soma) {
        ObjectNode a = Json.SAIDA.createObjectNode();
        a.put("ano", ano);
        a.put("mes", mes);
        a.put("categoria", categoria);
        a.put("valor", soma[0]);
        a.put("quantidade", soma[1].intValue());
        a.set("fonte_id", exemplo.get("fonte_id"));
        a.set("url_origem", exemplo.get("url_origem"));
        a.set("capturado_em", exemplo.get("capturado_em"));
        return a;
    }

    private static void somar(Map<String, BigDecimal[]> mapa, String chave, BigDecimal valor) {
        somar(mapa, chave, valor, 1);
    }

    private static void somar(Map<String, BigDecimal[]> mapa, String chave, BigDecimal valor, int quantidade) {
        BigDecimal[] atual = mapa.computeIfAbsent(chave, k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
        atual[0] = atual[0].add(valor);
        atual[1] = atual[1].add(BigDecimal.valueOf(quantidade));
    }

    /** Grava politicos/{id}/{bloco}-{ano}.json e devolve a lista de arquivos para o perfil. */
    private ArrayNode detalhes(Perfil perfil, String bloco, List<JsonNode> ordenados, Path pasta) {
        Map<Integer, List<JsonNode>> porAno = new TreeMap<>(Comparator.reverseOrder());
        for (JsonNode r : ordenados) {
            Integer ano = ano(r, bloco);
            if (ano != null && ano >= 2000) {
                porAno.computeIfAbsent(ano, k -> new ArrayList<>()).add(r);
            }
        }
        ArrayNode arquivos = Json.SAIDA.createArrayNode();
        for (var item : porAno.entrySet()) {
            String caminho = "politicos/" + perfil.id + "/" + bloco + "-" + item.getKey() + ".json.gz";
            ObjectNode detalhe = Json.SAIDA.createObjectNode().put("politico_id", perfil.id).put("tipo", bloco)
                    .put("ano", item.getKey()).put("gerado_em", ctx.agora().toString());
            ArrayNode lista = detalhe.putArray("registros");
            item.getValue().forEach(lista::add);
            List<String> erros = ctx.validador().validar("detalhe", detalhe);
            if (!erros.isEmpty()) {
                System.err.println("publish: rejeitado: " + caminho + ": " + String.join("; ", erros));
                rejeitados.add(new Meta.Rejeitado(caminho, "schema: " + String.join("; ", erros.subList(0, Math.min(3, erros.size())))));
                continue;
            }
            // Detalhe anual compactado: repete chaves e textos em centenas de registros e cai a cerca de 1/10.
            Json.gravarGz(pasta.resolve(perfil.id).resolve(bloco + "-" + item.getKey() + ".json.gz"), detalhe);
            arquivos.add(Json.SAIDA.createObjectNode().put("ano", item.getKey()).put("caminho", caminho)
                    .put("total", item.getValue().size()));
        }
        return arquivos;
    }

    /**
     * Ano do arquivo de detalhe em que o registro entra. Registro sem ano fica fora dos arquivos e só conta no total.
     * Proposição sem data na fonte (a lista da ALRS não traz data) usa o ano da identificação, que é o da apresentação.
     */
    static Integer ano(JsonNode registro, String bloco) {
        if (registro.hasNonNull("ano") && (bloco.equals("despesas") || bloco.equals("emendas"))) {
            return registro.get("ano").asInt();
        }
        String data = textoOuVazio(registro, CAMPO_DATA.get(bloco));
        if (data.length() >= 4 && data.substring(0, 4).matches("[0-9]{4}")) {
            return Integer.valueOf(data.substring(0, 4));
        }
        return bloco.equals("proposicoes") && registro.hasNonNull("ano") ? Integer.valueOf(registro.get("ano").asInt()) : null;
    }

    /**
     * Situação do perfil com a mesma grafia em todas as casas: as fontes escrevem "Exercício", "em exercício" e
     * "Em exercício" para o mesmo estado. O texto da fonte fica, só com a inicial maiúscula e sem espaço repetido.
     */
    static String situacaoPadronizada(String situacao) {
        if (situacao == null || situacao.isBlank()) {
            return situacao;
        }
        String texto = situacao.strip().replaceAll("\\s+", " ");
        if (texto.equalsIgnoreCase("exercício") || texto.equalsIgnoreCase("em exercício")) {
            return "Em exercício";
        }
        return Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }

    /** O perfil sai compactado, como os arquivos de detalhe: sem compactar, os perfis eram um quarto do site (ADR-0193). */
    static String arquivoDoPerfil(String id) {
        return id + ".json.gz";
    }

    /** Caminho do perfil na publicação, como aparece no relatório da execução. */
    static String caminhoDoPerfil(String id) {
        return "politicos/" + arquivoDoPerfil(id);
    }

    private static ObjectNode entradaDoIndice(ObjectNode doc) {
        ObjectNode e = Json.SAIDA.createObjectNode();
        e.set("id", doc.get("id"));
        e.set("nome", doc.get("nome"));
        e.set("cargo", doc.get("cargo_atual"));
        e.set("esfera", doc.get("esfera"));
        e.set("ente", doc.get("ente"));
        e.set("uf", doc.get("uf"));
        e.set("partido", doc.get("partido_atual"));
        e.set("situacao", doc.get("situacao"));
        e.set("em_exercicio", doc.get("em_exercicio"));
        e.set("foto_url", doc.get("foto_url"));
        e.set("ids_externos", doc.get("ids_externos"));
        return e;
    }

    private void gravarValidado(String schema, Path arquivo, JsonNode documento, boolean compactado) {
        List<String> erros = ctx.validador().validar(schema, documento);
        if (!erros.isEmpty()) {
            throw new IllegalStateException(arquivo.getFileName() + " inválido: " + String.join("; ", erros.subList(0, Math.min(3, erros.size()))));
        }
        if (compactado) {
            Json.gravarGz(arquivo, documento);
        } else {
            Json.gravar(arquivo, documento);
        }
    }

    private void gravarValidado(String schema, Path arquivo, JsonNode documento) {
        gravarValidado(schema, arquivo, documento, false);
    }

    /** Publicação anterior: id canônico por identificador externo, ids publicados e aliases. */
    record Anterior(Map<String, String> porChave, Set<String> ids, Map<String, String> aliases, Map<String, Integer> emExercicio) {
    }

    /** Perfis em exercício por cargo e ente, na forma "cargo/ente". */
    static Map<String, Integer> emExercicio(JsonNode indice) {
        Map<String, Integer> contagem = new TreeMap<>();
        for (JsonNode p : indice) {
            if (p.path("em_exercicio").asBoolean(false)) {
                contagem.merge(Json.texto(p, "cargo") + "/" + Json.texto(p, "ente"), 1, Integer::sum);
            }
        }
        return contagem;
    }

    /**
     * Cargo e ente que perderam mais da metade dos perfis em exercício desde a publicação anterior. É o efeito comum de
     * listagem lida errado e o efeito normal do dia da posse: o publish avisa e não bloqueia (ADR-0107).
     */
    static List<Meta.Queda> quedas(Map<String, Integer> antes, Map<String, Integer> depois) {
        List<Meta.Queda> quedas = new ArrayList<>();
        for (var anterior : antes.entrySet()) {
            int agora = depois.getOrDefault(anterior.getKey(), 0);
            if (anterior.getValue() >= MINIMO_PARA_QUEDA && agora * 2 < anterior.getValue()) {
                int barra = anterior.getKey().indexOf('/');
                quedas.add(new Meta.Queda(anterior.getKey().substring(0, barra), anterior.getKey().substring(barra + 1),
                        anterior.getValue(), agora));
            }
        }
        return quedas;
    }

    private Anterior anterior() {
        Path indice = ctx.publicado().resolve("index.json");
        Map<String, String> porChave = new HashMap<>();
        Set<String> ids = new HashSet<>();
        Map<String, String> aliases = new HashMap<>();
        if (!Files.exists(indice)) {
            return new Anterior(porChave, ids, aliases, Map.of());
        }
        JsonNode documento = Json.ler(indice);
        for (JsonNode p : documento.path("politicos")) {
            String id = p.get("id").stringValue();
            ids.add(id);
            JsonNode externos = p.path("ids_externos");
            if (externos.hasNonNull("camara")) {
                porChave.put("camara:" + externos.get("camara").stringValue(), id);
            }
            if (externos.hasNonNull("senado")) {
                porChave.put("senado:" + externos.get("senado").stringValue(), id);
            }
            if (externos.hasNonNull("alesp")) {
                porChave.put("alesp:" + externos.get("alesp").stringValue(), id);
            }
            if (externos.hasNonNull("almg")) {
                porChave.put("almg:" + externos.get("almg").stringValue(), id);
            }
            if (externos.hasNonNull("alep")) {
                porChave.put("alep:" + externos.get("alep").stringValue(), id);
            }
            if (externos.hasNonNull("alba")) {
                porChave.put("alba:" + externos.get("alba").stringValue(), id);
            }
            if (externos.hasNonNull("alerj")) {
                porChave.put("alerj:" + externos.get("alerj").stringValue(), id);
            }
            if (externos.hasNonNull("alrs")) {
                porChave.put("alrs:" + externos.get("alrs").stringValue(), id);
            }
            if (externos.hasNonNull("alece")) {
                porChave.put("alece:" + externos.get("alece").stringValue(), id);
            }
            if (externos.hasNonNull("alesc")) {
                porChave.put("alesc:" + externos.get("alesc").stringValue(), id);
            }
            if (externos.hasNonNull("alego")) {
                porChave.put("alego:" + externos.get("alego").stringValue(), id);
            }
            if (externos.hasNonNull("ales")) {
                porChave.put("ales:" + externos.get("ales").stringValue(), id);
            }
            if (externos.hasNonNull("alepa")) {
                porChave.put("alepa:" + externos.get("alepa").stringValue(), id);
            }
            if (externos.hasNonNull("alepe")) {
                porChave.put("alepe:" + externos.get("alepe").stringValue(), id);
            }
            if (externos.hasNonNull("cldf")) {
                porChave.put("cldf:" + externos.get("cldf").stringValue(), id);
            }
            if (externos.hasNonNull("almt")) {
                porChave.put("almt:" + externos.get("almt").stringValue(), id);
            }
            if (externos.hasNonNull("alems")) {
                porChave.put("alems:" + externos.get("alems").stringValue(), id);
            }
            if (externos.hasNonNull("alpb")) {
                porChave.put("alpb:" + externos.get("alpb").stringValue(), id);
            }
            if (externos.hasNonNull("aleam")) {
                porChave.put("aleam:" + externos.get("aleam").stringValue(), id);
            }
            if (externos.hasNonNull("aleal")) {
                porChave.put("aleal:" + externos.get("aleal").stringValue(), id);
            }
            if (externos.hasNonNull("alero")) {
                porChave.put("alero:" + externos.get("alero").stringValue(), id);
            }
            if (externos.hasNonNull("alepi")) {
                porChave.put("alepi:" + externos.get("alepi").stringValue(), id);
            }
            if (externos.hasNonNull("alrn")) {
                porChave.put("alrn:" + externos.get("alrn").stringValue(), id);
            }
            if (externos.hasNonNull("aleto")) {
                porChave.put("aleto:" + externos.get("aleto").stringValue(), id);
            }
            if (externos.hasNonNull("alese")) {
                porChave.put("alese:" + externos.get("alese").stringValue(), id);
            }
            if (externos.hasNonNull("alema")) {
                porChave.put("alema:" + externos.get("alema").stringValue(), id);
            }
            if (externos.hasNonNull("aleac")) {
                porChave.put("aleac:" + externos.get("aleac").stringValue(), id);
            }
            if (externos.hasNonNull("alerr")) {
                porChave.put("alerr:" + externos.get("alerr").stringValue(), id);
            }
            if (externos.hasNonNull("alap")) {
                porChave.put("alap:" + externos.get("alap").stringValue(), id);
            }
            if (externos.hasNonNull("cmsp")) {
                porChave.put("cmsp:" + externos.get("cmsp").stringValue(), id);
            }
            if (externos.hasNonNull("sapl")) {
                porChave.put("sapl:" + externos.get("sapl").stringValue(), id);
            }
            if (externos.hasNonNull("caraguatatuba")) {
                porChave.put("caraguatatuba:" + externos.get("caraguatatuba").stringValue(), id);
            }
            if (externos.hasNonNull("paulinia")) {
                porChave.put("paulinia:" + externos.get("paulinia").stringValue(), id);
            }
            for (var tse : externos.path("tse").properties()) {
                porChave.put("tse:" + tse.getValue().stringValue(), id);
            }
        }
        for (var alias : documento.path("aliases").properties()) {
            aliases.put(alias.getKey(), alias.getValue().stringValue());
        }
        return new Anterior(porChave, ids, aliases, emExercicio(documento.path("politicos")));
    }

    /**
     * Identificador estável (ADR-0002, itens 5 e 6; ADR-0006): o perfil mantém o id já publicado para qualquer um
     * dos seus identificadores externos. O id que deixou de ser canônico vira alias, e alias publicado continua valendo.
     */
    static Map<String, String> identificadores(List<Perfil> perfis, Anterior anterior) {
        Set<String> tomados = new HashSet<>();
        Map<Perfil, String> derivados = new HashMap<>();
        // Dono de cada id derivado. Um perfil que mantém o id derivado não entra em `tomados`, então sem isto outro perfil
        // da mesma pessoa, ainda não fundido, levaria o id dele pela chave da casa ou do TSE e os dois sairiam com o mesmo id.
        Map<String, Perfil> donos = new HashMap<>();
        for (Perfil perfil : perfis) {
            derivados.put(perfil, perfil.id);
            donos.putIfAbsent(perfil.id, perfil);
        }
        // Primeiro as chaves das casas (a principal e os ids externos): o id publicado de um perfil é dele.
        // Só depois as chaves do TSE, que podem apontar para o id de outro perfil da mesma pessoa ainda não fundido.
        for (Perfil perfil : perfis) {
            for (String chave : chavesDasCasas(perfil)) {
                String publicado = anterior.porChave().get(chave);
                if (publicado != null && adotavel(publicado, perfil, tomados, donos)) {
                    perfil.id = publicado;
                    tomados.add(publicado);
                    break;
                }
            }
        }
        for (Perfil perfil : perfis) {
            if (!perfil.id.equals(derivados.get(perfil)) || tomados.contains(perfil.id)) {
                continue;
            }
            for (String chave : chavesDoTse(perfil)) {
                String publicado = anterior.porChave().get(chave);
                if (publicado != null && adotavel(publicado, perfil, tomados, donos)) {
                    perfil.id = publicado;
                    tomados.add(publicado);
                    break;
                }
            }
        }
        tomados.clear();
        for (Perfil perfil : perfis) {
            String derivado = derivados.get(perfil);
            if (!tomados.add(perfil.id)) {
                throw new IllegalStateException("dois perfis com o identificador " + perfil.id);
            }
            perfil.aliases.add(derivado);
            // Perfis que a publicação anterior tinha em separado e agora são a mesma pessoa: o id antigo vira alias.
            for (String chave : chaves(perfil)) {
                String publicado = anterior.porChave().get(chave);
                if (publicado != null && !publicado.equals(perfil.id)) {
                    perfil.aliases.add(publicado);
                }
            }
        }
        Map<String, String> destinoAtual = new HashMap<>();
        for (Perfil perfil : perfis) {
            perfil.aliases.forEach(a -> destinoAtual.putIfAbsent(a, perfil.id));
            destinoAtual.put(perfil.id, perfil.id);
        }
        Map<String, String> aliases = new TreeMap<>();
        anterior.aliases().forEach((alias, destino) -> {
            String atual = destinoAtual.get(destino);
            if (atual != null) {
                aliases.put(alias, atual);
            }
        });
        for (Perfil perfil : perfis) {
            perfil.aliases.forEach(a -> aliases.putIfAbsent(a, perfil.id));
        }
        aliases.keySet().removeIf(tomados::contains);
        return aliases;
    }

    /** Chaves de busca na publicação anterior: a principal, as das casas e as do TSE, da eleição mais recente para a mais antiga. */
    /** O id publicado serve a este perfil se ninguém o tomou e se não é o id derivado de outro perfil. */
    private static boolean adotavel(String publicado, Perfil perfil, Set<String> tomados, Map<String, Perfil> donos) {
        Perfil dono = donos.get(publicado);
        return !tomados.contains(publicado) && (dono == null || dono == perfil);
    }

    private static List<String> chaves(Perfil perfil) {
        List<String> chaves = new ArrayList<>(chavesDasCasas(perfil));
        chaves.addAll(chavesDoTse(perfil));
        return chaves;
    }

    private static List<String> chavesDasCasas(Perfil perfil) {
        List<String> chaves = new ArrayList<>();
        chaves.add(perfil.chaveExterna);
        perfil.ids.forEach((fonte, id) -> chaves.add(fonte + ":" + id));
        return chaves;
    }

    private static List<String> chavesDoTse(Perfil perfil) {
        List<String> chaves = new ArrayList<>();
        new TreeMap<>(perfil.tse).descendingMap().values().forEach(sq -> chaves.add("tse:" + sq));
        return chaves;
    }

    /** Ids e aliases da publicação anterior que não aparecem na nova, fora os liberados em ETL_PERMITIR_REMOCAO. */
    static List<String> sumiram(Anterior anterior, Set<String> publicados, Map<String, String> aliases, Set<String> permitidos) {
        Set<String> antes = new TreeSet<>(anterior.ids());
        antes.addAll(anterior.aliases().keySet());
        List<String> sumiram = new ArrayList<>();
        for (String id : antes) {
            if (!publicados.contains(id) && !aliases.containsKey(id) && !permitidos.contains(id)) {
                sumiram.add(id);
            }
        }
        return sumiram;
    }

    private void limparBloqueio() {
        try {
            Files.deleteIfExists(ctx.dados().resolve(ARQUIVO_BLOQUEIO));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Grava fora de data/publicado o que disparou a trava do ADR-0006 ou a do ADR-0160, para o alerta abrir issue (ADR-0138). */
    static void gravarBloqueio(Path arquivo, Instant agora, Path execucaoAnterior, List<String> sumiram, List<Somas.Problema> problemas) {
        String ultima = null;
        if (execucaoAnterior != null && Files.exists(execucaoAnterior)) {
            ultima = Json.texto(Json.ler(execucaoAnterior), "terminado_em");
        }
        ObjectNode doc = Json.SAIDA.createObjectNode()
                .put("gerado_em", agora.toString())
                .put("ultima_publicacao", ultima)
                .put("total", sumiram.size());
        ArrayNode lista = doc.putArray("perfis");
        for (String id : sumiram.subList(0, Math.min(LIMITE_PERFIS_BLOQUEIO, sumiram.size()))) {
            lista.add(id);
        }
        doc.set("somas", Json.arvore(problemas));
        Json.gravar(arquivo, doc, true);
    }

    /** Variável com valores separados por vírgula, que libera por uma execução o que a trava barraria. */
    private static Set<String> listaDoAmbiente(String variavel) {
        String lista = System.getenv(variavel);
        Set<String> ids = new HashSet<>();
        if (lista != null) {
            for (String id : lista.split(",")) {
                if (!id.isBlank()) {
                    ids.add(id.strip());
                }
            }
        }
        return ids;
    }

    private static void mover(Path origem, Path destino) {
        try {
            Files.move(origem, destino, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String textoOuVazio(JsonNode registro, String campo) {
        JsonNode valor = registro.get(campo);
        return valor == null || valor.isNull() ? "" : valor.asString();
    }

    private static String textoOuPadrao(JsonNode registro, String campo, String padrao) {
        String texto = textoOuVazio(registro, campo);
        return texto.isEmpty() ? padrao : texto;
    }

    private static void apagar(Path pasta) {
        if (!Files.exists(pasta)) {
            return;
        }
        try (Stream<Path> caminhos = Files.walk(pasta)) {
            for (Path p : caminhos.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public int gerarDumpsDoIndiceExistente() {
        Path arqIndice = ctx.publicado().resolve("index.json");
        if (!Files.exists(arqIndice)) {
            System.err.println("dumps: index.json não encontrado em " + arqIndice);
            return 1;
        }
        JsonNode doc = Json.ler(arqIndice);
        ArrayNode politicos = (ArrayNode) doc.path("politicos");
        Path pastaDumps = ctx.publicado().resolve("dumps");
        gerarDumps(politicos, pastaDumps, ctx.agora());
        System.out.println("dumps: gerados com sucesso em " + pastaDumps + " (" + politicos.size() + " políticos)");
        return 0;
    }

    static Set<String> blocosDe(String cargo) {
        return Set.copyOf(BLOCOS.get(cargo));
    }

    static void gerarDumps(ArrayNode indice, Path pastaDumps, Instant agora) {
        try {
            Files.createDirectories(pastaDumps);

            List<String> linhas = new ArrayList<>();
            linhas.add("id,nome,cargo,esfera,ente,uf,partido,situacao,em_exercicio,foto_url");

            Map<String, List<String>> porUf = new TreeMap<>();
            List<String> federais = new ArrayList<>();
            federais.add("id,nome,cargo,esfera,ente,uf,partido,situacao,em_exercicio,foto_url");

            for (JsonNode p : indice) {
                String id = textoOuVazio(p, "id");
                String nome = textoOuVazio(p, "nome");
                String cargo = textoOuVazio(p, "cargo");
                String esfera = textoOuVazio(p, "esfera");
                String ente = textoOuVazio(p, "ente");
                String uf = textoOuVazio(p, "uf");
                String partido = textoOuVazio(p, "partido");
                String situacao = textoOuVazio(p, "situacao");
                boolean emExercicio = p.has("em_exercicio") && p.get("em_exercicio").asBoolean();
                String fotoUrl = textoOuVazio(p, "foto_url");

                String linha = String.join(",",
                        escaparCsv(id),
                        escaparCsv(nome),
                        escaparCsv(cargo),
                        escaparCsv(esfera),
                        escaparCsv(ente),
                        escaparCsv(uf),
                        escaparCsv(partido),
                        escaparCsv(situacao),
                        String.valueOf(emExercicio),
                        escaparCsv(fotoUrl));
                linhas.add(linha);

                if ("federal".equals(esfera)) {
                    federais.add(linha);
                }
                if (!uf.isEmpty()) {
                    porUf.computeIfAbsent(uf, k -> {
                        List<String> l = new ArrayList<>();
                        l.add("id,nome,cargo,esfera,ente,uf,partido,situacao,em_exercicio,foto_url");
                        return l;
                    }).add(linha);
                }
            }

            Path arqTodos = pastaDumps.resolve("politicos.csv");
            Files.writeString(arqTodos, String.join("\n", linhas) + "\n");

            Path arqFederal = pastaDumps.resolve("politicos-federal.csv");
            Files.writeString(arqFederal, String.join("\n", federais) + "\n");

            ArrayNode arquivosManifest = Json.SAIDA.createArrayNode();
            arquivosManifest.add(Json.SAIDA.createObjectNode()
                    .put("arquivo", "politicos.csv")
                    .put("formato", "CSV")
                    .put("titulo", "Todos os políticos catalogados")
                    .put("descricao", "Consolidado nacional de todos os parlamentares e governantes")
                    .put("total_registros", indice.size())
                    .put("tamanho_bytes", Files.size(arqTodos)));

            arquivosManifest.add(Json.SAIDA.createObjectNode()
                    .put("arquivo", "politicos-federal.csv")
                    .put("formato", "CSV")
                    .put("titulo", "Esfera Federal")
                    .put("descricao", "Deputados federais, senadores e Presidência da República")
                    .put("total_registros", Math.max(0, federais.size() - 1))
                    .put("tamanho_bytes", Files.size(arqFederal)));

            for (var entry : porUf.entrySet()) {
                String uf = entry.getKey();
                List<String> listaUf = entry.getValue();
                Path arqUf = pastaDumps.resolve("politicos-" + uf + ".csv");
                Files.writeString(arqUf, String.join("\n", listaUf) + "\n");

                arquivosManifest.add(Json.SAIDA.createObjectNode()
                        .put("arquivo", "politicos-" + uf + ".csv")
                        .put("formato", "CSV")
                        .put("titulo", "Unidade da Federação: " + uf)
                        .put("descricao", "Parlamentares e governantes de " + uf)
                        .put("total_registros", Math.max(0, listaUf.size() - 1))
                        .put("tamanho_bytes", Files.size(arqUf)));
            }

            ObjectNode manifest = Json.SAIDA.createObjectNode()
                    .put("gerado_em", agora.toString())
                    .put("total_arquivos", arquivosManifest.size())
                    .<ObjectNode>set("arquivos", arquivosManifest);

            Json.gravar(pastaDumps.resolve("manifest.json"), manifest);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Campo de CSV sem o que o leitor não vê (ADR-0171) e sem fórmula: a planilha calcula o texto que começa com sinal,
     * e o apóstrofo na frente faz dele texto. É a mesma regra do CSV que o site exporta (`web/src/app/csv.ts`).
     */
    static String escaparCsv(String bruto) {
        if (bruto == null) {
            return "";
        }
        String limpo = Texto.semInvisiveis(bruto);
        String valor = limpo.length() > 1 && "=+-@\t\n".indexOf(limpo.charAt(0)) >= 0 ? "'" + limpo : limpo;
        if (valor.contains(",") || valor.contains("\"") || valor.contains("\n") || valor.contains("\r")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}
