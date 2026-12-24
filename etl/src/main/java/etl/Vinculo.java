package etl;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import etl.Publicador.Perfil;
import etl.fontes.Alep;
import etl.fontes.Caraguatatuba;
import etl.fontes.Cmsp;
import etl.fontes.Paulinia;
import etl.fontes.Sapl;
import etl.fontes.Tse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Monta os perfis a partir das fontes normalizadas e resolve o vínculo entre fontes (ADR-0002).
 * As chaves sensíveis do vínculo são lidas do cache bruto, só em memória, e nunca são gravadas (ADR-0003).
 */
final class Vinculo {

    private Vinculo() {
    }

    static List<Perfil> perfis(Contexto ctx, Catalogo catalogo, Eleitos eleitos) {
        List<Perfil> perfis = new ArrayList<>();
        perfis.addAll(legisladores(ctx, "camara", "cam", "camara"));
        perfis.addAll(legisladores(ctx, "senado", "sen", "senado"));
        perfis.addAll(legisladores(ctx, "alesp", "alesp", "alesp"));
        perfis.addAll(legisladores(ctx, "almg", "almg", "almg"));
        perfis.addAll(legisladores(ctx, "alep", "alep", "alep"));
        perfis.addAll(legisladores(ctx, "alba", "alba", "alba"));
        perfis.addAll(legisladores(ctx, "alerj", "alerj", "alerj"));
        perfis.addAll(legisladores(ctx, "alrs", "alrs", "alrs"));
        perfis.addAll(legisladores(ctx, "alece", "alece", "alece"));
        perfis.addAll(legisladores(ctx, "alesc", "alesc", "alesc"));
        perfis.addAll(legisladores(ctx, "alego", "alego", "alego"));
        perfis.addAll(legisladores(ctx, "ales", "ales", "ales"));
        perfis.addAll(legisladores(ctx, "alepa", "alepa", "alepa"));
        perfis.addAll(legisladores(ctx, "alepe", "alepe", "alepe"));
        perfis.addAll(legisladores(ctx, "cldf", "cldf", "cldf"));
        perfis.addAll(legisladores(ctx, "almt", "almt", "almt"));
        perfis.addAll(legisladores(ctx, "alems", "alems", "alems"));
        perfis.addAll(legisladores(ctx, "alpb", "alpb", "alpb"));
        perfis.addAll(legisladores(ctx, "aleam", "aleam", "aleam"));
        perfis.addAll(legisladores(ctx, "aleal", "aleal", "aleal"));
        perfis.addAll(legisladores(ctx, "alero", "alero", "alero"));
        perfis.addAll(legisladores(ctx, "alepi", "alepi", "alepi"));
        perfis.addAll(legisladores(ctx, "alrn", "alrn", "alrn"));
        perfis.addAll(legisladores(ctx, "aleto", "aleto", "aleto"));
        perfis.addAll(legisladores(ctx, "alese", "alese", "alese"));
        perfis.addAll(legisladores(ctx, "alema", "alema", "alema"));
        perfis.addAll(legisladores(ctx, "aleac", "aleac", "aleac"));
        perfis.addAll(legisladores(ctx, "alerr", "alerr", "alerr"));
        perfis.addAll(legisladores(ctx, "alap", "alap", "alap"));
        perfis.addAll(legisladores(ctx, "cmsp", "cmsp", "cmsp"));
        perfis.addAll(legisladores(ctx, "sapl", "sapl-" + Sapl.IBGE, "sapl"));
        perfis.addAll(legisladores(ctx, "caraguatatuba", "sagl-" + Caraguatatuba.IBGE, "caraguatatuba"));
        perfis.addAll(legisladores(ctx, "paulinia", "portal-" + Paulinia.IBGE, "paulinia"));
        List<JsonNode> candidaturas = Tse.linhas(ctx);
        if (!candidaturas.isEmpty()) {
            Map<String, Tse.Chave> chaves = Tse.chaves(ctx);
            Map<String, List<JsonNode>> porCpf = new HashMap<>();
            // O TSE mascara o CPF em alguns arquivos (eleição de 2024): nome civil e data de nascimento, em memória, fazem a ponte.
            Map<String, List<JsonNode>> porPessoa = new HashMap<>();
            for (JsonNode c : candidaturas) {
                Tse.Chave chave = chaves.get(c.get("sq").stringValue());
                if (chave != null && chave.cpf() != null) {
                    porCpf.computeIfAbsent(chave.cpf(), k -> new ArrayList<>()).add(c);
                }
                if (pessoa(chave) != null) {
                    porPessoa.computeIfAbsent(pessoa(chave), k -> new ArrayList<>()).add(c);
                }
            }
            Ligacoes ligacoes = new Ligacoes(chaves, porCpf, porPessoa);
            vincularLegisladores(ctx, perfis, ligacoes, candidaturas);
            perfis.addAll(executivos(ctx, catalogo, perfis, ligacoes, candidaturas, eleitos, false));
            perfis.addAll(legisladoresEleitos(ctx, perfis, ligacoes, candidaturas, eleitos));
            // Vices por último: quem também é eleito de outro cargo fica no perfil que já existia (ADR-0072).
            perfis.addAll(executivos(ctx, catalogo, perfis, ligacoes, candidaturas, eleitos, true));
            eleitos.conferirResultados(candidaturas);
            atos(ctx, perfis);
            despesasDoExecutivoMunicipal(ctx, perfis);
            despesasDoExecutivoFederal(ctx, perfis);
            agendaPresidencial(ctx, perfis);
            atosMunicipais(ctx, perfis);
        }
        emendas(ctx, perfis);
        financiamento(ctx, perfis);
        // Depois de todos os papéis: a sigla do partido de cada perfil passa à grafia do TSE (ADR-0058).
        Partidos.Resultado siglas = Partidos.unificarPerfis(perfis, Partidos.grafiasDoTse(candidaturas));
        System.out.println("vinculo: sigla de partido unificada em " + siglas.unificados() + " perfil(is); grafias sem correspondência: "
                + siglas.semCorrespondencia());
        // O TSE e várias assembleias escrevem o nome todo em maiúsculas.
        perfis.forEach(p -> p.nome = Texto.capitalizarNome(p.nome));
        return perfis;
    }

    /**
     * Receitas e despesas de campanha (ADR-0032) de cada candidatura já ligada ao perfil, pelo SQ_CANDIDATO.
     * Da eleição mais recente para a mais antiga; em cada eleição, receitas antes de despesas.
     */
    private static void financiamento(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("tse").resolve("financiamento.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode porCandidatura = Json.ler(arquivo);
        int comContas = 0;
        for (Perfil p : perfis) {
            List<JsonNode> registros = new ArrayList<>();
            for (String sq : p.tse.values()) {
                porCandidatura.path(sq).forEach(registros::add);
            }
            if (registros.isEmpty()) {
                continue;
            }
            registros.sort(java.util.Comparator.comparingInt((JsonNode r) -> r.get("eleicao").asInt()).reversed());
            for (JsonNode registro : registros) {
                p.bloco("financiamento_campanha").add(registro);
                usarFonte(p, "financiamento_campanha", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", registro.get("fonte_id"))
                        .<ObjectNode>set("url_origem", registro.get("url_origem")).set("capturado_em", registro.get("capturado_em")));
            }
            comContas++;
        }
        System.out.println("vinculo: financiamento de campanha em " + comContas + " perfil(is)");
    }

    /**
     * Emendas individuais ao Orçamento da União (ADR-0030, ADR-0052 e ADR-0140). O código do autor na fonte liga as
     * emendas ao perfil federal cujo nome é um dos nomes do autor na fonte, sem acento e sem pontuação, desde que o
     * perfil tenha mandato federal em pelo menos um ano das emendas do código. Sem perfil com esse nome, valem o nome
     * de urna, o nome civil oficial da casa e, como último recurso, a remoção de título. Homônimos só desambiguam
     * quando apenas um perfil teve mandato federal cobrindo todos os anos das emendas do código.
     */
    private static void emendas(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("cgu").resolve("emendas.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        Map<String, Set<Perfil>> porNome = new HashMap<>();
        Map<String, Set<Perfil>> porNomeDeUrna = new HashMap<>();
        Map<String, Set<Perfil>> porNomeCivil = new HashMap<>();
        Map<String, Set<Perfil>> porNomeSemTitulo = new HashMap<>();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("deputado_federal") && !p.cargos.contains("senador")) {
                continue;
            }
            Set<String> nomesParl = new HashSet<>(p.nomesParlamentares);
            if (p.nome != null) {
                nomesParl.add(p.nome);
            }
            for (String nome : nomesParl) {
                String norm = semPontuacao(Texto.normalizarNome(nome));
                if (norm != null && !norm.isBlank()) {
                    porNome.computeIfAbsent(norm, k -> new HashSet<>()).add(p);
                    String semTitulo = semPontuacao(Texto.normalizarNome(limparTitulo(nome)));
                    if (semTitulo != null && !semTitulo.isBlank()) {
                        porNomeSemTitulo.computeIfAbsent(semTitulo, k -> new HashSet<>()).add(p);
                    }
                }
            }
            for (String nome : nomesDeUrna(p)) {
                porNomeDeUrna.computeIfAbsent(nome, k -> new HashSet<>()).add(p);
                String semTitulo = semPontuacao(Texto.normalizarNome(limparTitulo(nome)));
                if (semTitulo != null && !semTitulo.isBlank()) {
                    porNomeSemTitulo.computeIfAbsent(semTitulo, k -> new HashSet<>()).add(p);
                }
            }
            for (String nome : p.nomesCivis) {
                String norm = semPontuacao(Texto.normalizarNome(nome));
                if (norm != null && !norm.isBlank()) {
                    porNomeCivil.computeIfAbsent(norm, k -> new HashSet<>()).add(p);
                }
            }
        }
        int ligadas = 0;
        int autoresLigados = 0;
        int ambiguos = 0;
        int semPerfil = 0;
        int foraDoVinculo = 0;
        Map<String, Perfil> porCodigo = new HashMap<>();
        java.util.function.Function<JsonNode, Set<Perfil>> quemPodeSer = autor -> {
            Set<Integer> anos = anosDasEmendas(autor);
            Set<Perfil> possiveis = perfisDoAutor(autor, porNome, false, anos);
            if (possiveis.isEmpty()) {
                possiveis = perfisDoAutor(autor, porNomeDeUrna, false, anos);
            }
            if (possiveis.isEmpty()) {
                possiveis = perfisDoAutor(autor, porNomeCivil, false, anos);
            }
            if (possiveis.isEmpty()) {
                possiveis = perfisDoAutor(autor, porNomeSemTitulo, true, anos);
            }
            return possiveis.size() > 1 ? desambiguarPorMandatoFederal(anos, possiveis) : possiveis;
        };
        for (JsonNode autor : Json.ler(arquivo)) {
            // A bancada estadual está no mesmo arquivo, e não é uma pessoa (ADR-0187).
            if (Emendas.deBancada(autor.path("emendas").path(0))) {
                continue;
            }
            Set<Perfil> possiveis = quemPodeSer.apply(autor);
            JsonNode lista = autor.path("emendas");
            if (possiveis.size() != 1) {
                if (possiveis.isEmpty()) {
                    semPerfil++;
                } else {
                    ambiguos++;
                }
                foraDoVinculo += lista.size();
                continue;
            }
            Perfil p = possiveis.iterator().next();
            porCodigo.put(Json.texto(autor, "codigo"), p);
            for (JsonNode emenda : lista) {
                p.bloco("emendas").add(emenda);
                usarFonte(p, "emendas", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", emenda.get("fonte_id"))
                        .<ObjectNode>set("url_origem", emenda.get("url_origem")).set("capturado_em", emenda.get("capturado_em")));
            }
            ligadas += lista.size();
            autoresLigados++;
        }
        System.out.println("vinculo: " + ligadas + " emenda(s) de " + autoresLigados + " autor(es) ligada(s) a perfis federais; "
                + (ambiguos + semPerfil) + " autor(es) fora do vínculo (" + ambiguos + " com mais de um perfil possível, " + semPerfil
                + " sem perfil), com " + foraDoVinculo + " emenda(s)");
        apoios(ctx, porCodigo, quemPodeSer);
    }

    /**
     * Apoio a emendas de comissão e de relator (ADR-0186). O código do apoiador é o do autor de emenda individual, já ligado
     * acima. Quem não tem emenda individual, como o suplente, passa pela mesma regra de nome e de mandato federal.
     */
    private static void apoios(Contexto ctx, Map<String, Perfil> porCodigo, java.util.function.Function<JsonNode, Set<Perfil>> quemPodeSer) {
        Path arquivo = ctx.normalizado().resolve("cgu").resolve("apoios.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        Map<String, Set<String>> nomes = new TreeMap<>();
        Map<String, Set<Integer>> anos = new HashMap<>();
        for (JsonNode ano : Json.ler(arquivo)) {
            for (JsonNode empenho : ano.get("empenhos")) {
                for (JsonNode apoiador : empenho.get("apoiadores")) {
                    String chave = Emendas.chaveDoApoiador(apoiador);
                    nomes.computeIfAbsent(chave, k -> new java.util.TreeSet<>()).add(Json.texto(apoiador, "nome"));
                    anos.computeIfAbsent(chave, k -> new HashSet<>()).add(ano.get("ano").asInt());
                }
            }
        }
        int pelosNomes = 0;
        List<String> fora = new ArrayList<>();
        for (var item : nomes.entrySet()) {
            Perfil p = porCodigo.get(item.getKey());
            if (p == null) {
                ObjectNode autor = Json.SAIDA.createObjectNode();
                item.getValue().forEach(autor.putArray("nomes")::add);
                var emendas = autor.putArray("emendas");
                anos.get(item.getKey()).forEach(ano -> emendas.addObject().put("ano", ano));
                Set<Perfil> possiveis = quemPodeSer.apply(autor);
                if (possiveis.size() != 1) {
                    fora.add(item.getKey() + " " + String.join(", ", item.getValue()));
                    continue;
                }
                p = possiveis.iterator().next();
                pelosNomes++;
            }
            p.chavesDeApoio.add(item.getKey());
        }
        System.out.println("vinculo: " + (nomes.size() - fora.size()) + " de " + nomes.size() + " apoiador(es) de emendas ligado(s) a perfis federais, "
                + pelosNomes + " pelo nome; fora: " + String.join("; ", fora));
    }

    private static Set<Perfil> perfisDoAutor(JsonNode autor, Map<String, Set<Perfil>> indice, boolean semTitulo, Set<Integer> anos) {
        Set<Perfil> possiveis = new HashSet<>();
        for (JsonNode nome : autor.path("nomes")) {
            String base = semTitulo ? limparTitulo(nome.stringValue()) : nome.stringValue();
            String chave = semPontuacao(Texto.normalizarNome(base));
            if (chave != null && !chave.isBlank()) {
                for (Perfil p : indice.getOrDefault(chave, Set.of())) {
                    if (anos.isEmpty() || mandatoFederalCobreAlgumAno(p, anos)) {
                        possiveis.add(p);
                    }
                }
            }
        }
        return possiveis;
    }

    private static Set<Integer> anosDasEmendas(JsonNode autor) {
        Set<Integer> anos = new HashSet<>();
        for (JsonNode emenda : autor.path("emendas")) {
            if (emenda.hasNonNull("ano")) {
                anos.add(emenda.get("ano").asInt());
            }
        }
        return anos;
    }

    private static Set<Perfil> desambiguarPorMandatoFederal(Set<Integer> anos, Set<Perfil> candidatos) {
        if (anos.isEmpty()) {
            return candidatos;
        }
        Set<Perfil> filtrados = new HashSet<>();
        for (Perfil p : candidatos) {
            if (mandatoFederalCobreTodosOsAnos(p, anos)) {
                filtrados.add(p);
            }
        }
        return filtrados.size() == 1 ? filtrados : candidatos;
    }

    private static boolean mandatoFederalCobreAlgumAno(Perfil p, Set<Integer> anos) {
        for (int ano : anos) {
            if (mandatoFederalCobreAno(p, ano)) {
                return true;
            }
        }
        return false;
    }

    private static boolean mandatoFederalCobreTodosOsAnos(Perfil p, Set<Integer> anos) {
        for (int ano : anos) {
            if (!mandatoFederalCobreAno(p, ano)) {
                return false;
            }
        }
        return true;
    }

    private static boolean mandatoFederalCobreAno(Perfil p, int ano) {
        LocalDate inicioAno = LocalDate.of(ano, 1, 1);
        LocalDate fimAno = LocalDate.of(ano, 12, 31);
        for (JsonNode m : p.registros.getOrDefault("mandatos", List.of())) {
            String cargo = Json.texto(m, "cargo");
            if (!"deputado_federal".equals(cargo) && !"senador".equals(cargo)) {
                continue;
            }
            String iniStr = Json.texto(m, "inicio");
            LocalDate ini = iniStr != null ? LocalDate.parse(iniStr) : LocalDate.MIN;
            String fimStr = Json.texto(m, "fim");
            LocalDate fim = fimStr != null ? LocalDate.parse(fimStr) : LocalDate.MAX;
            if (!ini.isAfter(fimAno) && !fim.isBefore(inicioAno)) {
                return true;
            }
        }
        return false;
    }

    /** Nomes de urna das candidaturas do perfil, normalizados e sem pontuação. */
    private static Set<String> nomesDeUrna(Perfil p) {
        Set<String> nomes = new HashSet<>();
        for (JsonNode candidatura : p.registros.getOrDefault("candidaturas", List.of())) {
            String urna = Json.texto(candidatura, "nome_urna");
            if (urna != null) {
                nomes.add(semPontuacao(Texto.normalizarNome(urna)));
            }
        }
        return nomes;
    }

    /** Chaves do TSE em memória (ADR-0003): candidaturas por CPF e por nome civil com data de nascimento. */
    record Ligacoes(Map<String, Tse.Chave> chaves, Map<String, List<JsonNode>> porCpf, Map<String, List<JsonNode>> porPessoa) {
        /** Todas as candidaturas da pessoa: as do CPF e as do nome com nascimento (eleição com CPF mascarado), sem repetir. */
        List<JsonNode> daPessoa(Tse.Chave chave, JsonNode candidatura) {
            List<JsonNode> todas = new ArrayList<>();
            if (chave != null && chave.cpf() != null) {
                todas.addAll(porCpf.getOrDefault(chave.cpf(), List.of()));
            }
            String p = pessoa(chave);
            if (p != null) {
                for (JsonNode c : porPessoa.getOrDefault(p, List.of())) {
                    if (todas.stream().noneMatch(t -> t.get("sq").equals(c.get("sq")))) {
                        todas.add(c);
                    }
                }
            }
            return todas.isEmpty() ? List.of(candidatura) : todas;
        }

        /** O mesmo, a partir só do CPF (Câmara e Senado): a pessoa vem da primeira candidatura com esse CPF. */
        List<JsonNode> doCpf(String cpf) {
            List<JsonNode> doCpf = porCpf.getOrDefault(cpf, List.of());
            return doCpf.isEmpty() ? doCpf : daPessoa(chaves.get(doCpf.getFirst().get("sq").stringValue()), doCpf.getFirst());
        }

        /** Nome civil com nascimento da pessoa desse CPF, pela primeira candidatura dela; null sem candidatura. */
        String pessoaDoCpf(String cpf) {
            List<JsonNode> doCpf = cpf == null ? List.of() : porCpf.getOrDefault(cpf, List.of());
            return doCpf.isEmpty() ? null : pessoa(chaves.get(doCpf.getFirst().get("sq").stringValue()));
        }
    }

    static String pessoa(Tse.Chave chave) {
        return chave == null || chave.nomeCivil() == null || chave.nascimento() == null ? null
                : chave.nomeCivil() + "|" + chave.nascimento();
    }

    /**
     * Último recurso do vínculo das casas estaduais: a candidatura cujo nome, sem espaços, é igual ao nome parlamentar
     * ou cujas palavras contêm todas as do nome parlamentar. Só vale quando aponta para uma única pessoa. Com mais de
     * uma, vale a única eleita no ciclo vigente. Sem isso não há vínculo: ficar com a primeira encontrada atribuiria
     * candidaturas e bens a um homônimo parcial.
     */
    static JsonNode unicaPorPalavras(Map<String, JsonNode> indice, String nome, Map<String, Tse.Chave> chaves, int eleicaoVigente) {
        Set<String> procuradas = palavras(nome);
        if (procuradas.isEmpty()) {
            return null;
        }
        String junto = String.join("", semPontuacao(nome).split("\\s+"));
        Map<String, JsonNode> iguais = new TreeMap<>();
        Map<String, JsonNode> contidas = new TreeMap<>();
        for (var entrada : indice.entrySet()) {
            String chaveDoNome = semPontuacao(entrada.getKey());
            if (chaveDoNome == null || chaveDoNome.isBlank()) {
                continue;
            }
            JsonNode candidatura = entrada.getValue();
            String sq = candidatura.get("sq").stringValue();
            String pessoa = pessoa(chaves.get(sq));
            String quem = pessoa != null ? pessoa : "sq:" + sq;
            if (junto.equals(String.join("", chaveDoNome.split("\\s+")))) {
                iguais.merge(quem, candidatura, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
            }
            if (palavras(chaveDoNome).containsAll(procuradas)) {
                contidas.merge(quem, candidatura, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
            }
        }
        Map<String, JsonNode> possiveis = iguais.isEmpty() ? contidas : iguais;
        if (possiveis.size() == 1) {
            return possiveis.values().iterator().next();
        }
        if (possiveis.isEmpty()) {
            return null;
        }
        JsonNode eleita = null;
        int eleitas = 0;
        for (JsonNode candidatura : possiveis.values()) {
            if (candidatura.path("eleito").asBoolean(false) && candidatura.path("ano").asInt() == eleicaoVigente) {
                eleita = candidatura;
                eleitas++;
            }
        }
        if (eleitas == 1) {
            return eleita;
        }
        System.out.println("vinculo: \"" + nome + "\" casa por palavras com " + possiveis.size()
                + " pessoas do TSE e fica sem vínculo por esse caminho");
        return null;
    }

    /** Palavras que não identificam ninguém sozinhas: título e tratamento no nome de urna ou parlamentar. */
    private static final Set<String> PALAVRAS_DE_TITULO = Set.of("DR", "DRA", "DOUTOR", "DOUTORA", "PROF", "PROFESSOR", "PROFESSORA",
            "PASTOR", "PASTORA", "PADRE", "DELEGADO", "DELEGADA", "CORONEL", "CEL", "CAPITAO", "MAJOR", "SARGENTO", "SGT", "CABO",
            "TENENTE", "ENG", "ENGENHEIRO", "ENGENHEIRA", "VEREADOR", "VEREADORA", "JR", "JUNIOR", "FILHO", "NETO");

    /**
     * Vereador em exercício cujo nome parlamentar não é o nome de urna nem o nome civil (ADR-0065).
     * Vale a candidatura eleita na eleição municipal vigente, no mesmo município e do mesmo partido, quando:
     * todas as palavras do nome de urna estão no nome parlamentar, ou todas as do nome parlamentar estão no nome de urna
     * ou no nome civil. Título não conta como palavra. Só vale com uma única pessoa possível: com duas, não há vínculo.
     */
    static JsonNode eleitaDoMesmoPartido(List<JsonNode> eleitas, String nomeParlamentar, String partido, Map<String, Tse.Chave> chaves) {
        Set<String> parlamentar = palavrasSemTitulo(Texto.normalizarNome(nomeParlamentar));
        String sigla = siglaComparavel(partido);
        if (parlamentar.isEmpty() || sigla == null) {
            return null;
        }
        Map<String, JsonNode> possiveis = new TreeMap<>();
        for (JsonNode candidatura : eleitas) {
            if (!sigla.equals(siglaComparavel(Json.texto(candidatura, "partido")))) {
                continue;
            }
            String sq = candidatura.get("sq").stringValue();
            Tse.Chave chave = chaves.get(sq);
            Set<String> urna = palavrasSemTitulo(Texto.normalizarNome(Json.texto(candidatura, "nome_urna")));
            Set<String> civil = chave == null ? Set.of() : palavrasSemTitulo(chave.nomeCivil());
            boolean casa = (!urna.isEmpty() && parlamentar.containsAll(urna)) || urna.containsAll(parlamentar)
                    || civil.containsAll(parlamentar);
            if (casa) {
                String pessoa = pessoa(chave);
                possiveis.putIfAbsent(pessoa != null ? pessoa : "sq:" + sq, candidatura);
            }
        }
        if (possiveis.size() == 1) {
            return possiveis.values().iterator().next();
        }
        if (possiveis.size() > 1) {
            System.out.println("vinculo: \"" + nomeParlamentar + "\" casa com " + possiveis.size()
                    + " eleitos do mesmo partido no município e fica sem vínculo por esse caminho");
        }
        return null;
    }

    /** Sigla para comparação: a grafia da casa passa pela tabela de apelidos ("PODEMOS" e "PODE" são o mesmo partido). */
    private static String siglaComparavel(String partido) {
        return Partidos.chave(Partidos.unificar(partido, Map.of()));
    }

    private static Set<String> palavrasSemTitulo(String texto) {
        Set<String> palavras = new HashSet<>(palavras(texto));
        palavras.removeAll(PALAVRAS_DE_TITULO);
        return palavras;
    }

    /** Última eleição municipal com posse já ocorrida: a de 2024 vale de 2025-01-01 a 2028-12-31. */
    static int eleicaoMunicipalVigente(LocalDate hoje) {
        int eleicao = 2020;
        while (!hoje.isBefore(LocalDate.of(eleicao + 5, 1, 1))) {
            eleicao += 4;
        }
        return eleicao;
    }

    private static Set<String> palavras(String texto) {
        String limpo = semPontuacao(texto);
        if (limpo == null || limpo.isBlank()) {
            return Set.of();
        }
        Set<String> set = new HashSet<>();
        for (String p : limpo.split("\\s+")) {
            if (!p.isBlank()) {
                set.add(p);
            }
        }
        return set;
    }

    private static final Pattern TITULO_PATTERN = Pattern.compile("^(?:DEPUTADO\\.|DEPUTADA\\.|DEPUTADO|DEPUTADA|PADRE|DR\\.|DRA\\.|DOUTOR\\.|DOUTORA\\.|ENGENHEIRO\\.|ENGENHEIRA\\.|ENG\\.|AP\\.|APOSTOLO\\.|PROF\\.|PROFESSOR\\.|PROFESSORA\\.|DELEGADO\\.|DELEGADA\\.|CAPITAO\\.|PASTOR\\.|DR|DRA|DOUTOR|DOUTORA|ENGENHEIRO|ENGENHEIRA|ENG|AP|APOSTOLO|PROF|PROFESSOR|PROFESSORA)\\s+", Pattern.CASE_INSENSITIVE);

    private static String limparTitulo(String nome) {
        if (nome == null || nome.isBlank()) {
            return nome;
        }
        return TITULO_PATTERN.matcher(nome.trim()).replaceFirst("").trim();
    }

    /** Um perfil por pessoa de uma casa legislativa, com os blocos normalizados da casa. */
    static List<Perfil> legisladores(Contexto ctx, String fonte, String prefixo, String chaveId) {
        Path pasta = ctx.normalizado().resolve(fonte);
        List<Perfil> perfis = new ArrayList<>();
        if (!Files.exists(pasta.resolve("pessoas.json"))) {
            return perfis;
        }
        int encerradosPelaData = 0;
        int encerradosPelaPosse = 0;
        Map<String, List<Posse>> posses = possesDasAssembleias(ctx);
        for (JsonNode pessoa : Json.ler(pasta.resolve("pessoas.json"))) {
            String idFonte = pessoa.get("id_fonte").stringValue();
            Perfil p = new Perfil();
            p.id = prefixo + "-" + idFonte;
            p.chaveExterna = fonte + ":" + idFonte;
            p.fonteCli = fonte;
            p.nome = Json.texto(pessoa, "nome");
            if (p.nome != null) {
                p.nomesParlamentares.add(p.nome);
            }
            // Só mandatos e fontes ficam em memória: contribuições e vínculo os consultam. Os blocos pesados (votos,
            // despesas, proposições) são lidos de novo ao publicar cada perfil: a memória é a de um perfil, não a do arquivo todo.
            Path arquivoDeBlocos = pasta.resolve("blocos").resolve(idFonte + ".json");
            JsonNode blocos = Json.ler(arquivoDeBlocos);
            boolean emExercicio = !pessoa.hasNonNull("em_exercicio") || pessoa.get("em_exercicio").asBoolean();
            String situacao = Json.texto(pessoa, "situacao");
            LocalDate encerradoEm = emExercicio ? fimSeTodosEncerrados(blocos.path("mandatos"), ctx.hoje()) : null;
            if (encerradoEm != null) {
                // Na assembleia, quem está no cargo segue até a posse dos sucessores, que vem de contrib/mandatos.yaml (ADR-0070).
                LocalDate posse = posseSeguinte(posses.get(Json.texto(pessoa, "cargo") + "/" + Json.texto(pessoa, "uf")), encerradoEm);
                if (posse != null && ctx.hoje().isBefore(posse)) {
                    encerradoEm = null;
                }
            }
            if (encerradoEm != null) {
                // A casa ainda lista a pessoa como ativa, mas o mandato que a casa registra já acabou (ADR-0071).
                emExercicio = false;
                situacao = "Mandato encerrado em " + encerradoEm;
                encerradosPelaData++;
            } else if (emExercicio) {
                // A fonte pode fixar o fim da legislatura depois da posse dos sucessores: na CLDF, 2027-01-31, com posse em
                // 2027-01-06. A posse dos eleitos numa eleição posterior encerra o mandato (ADR-0073).
                LocalDate posse = posseDosSucessores(posses.get(Json.texto(pessoa, "cargo") + "/" + Json.texto(pessoa, "uf")),
                        blocos.path("mandatos"), ctx.hoje());
                if (posse != null) {
                    emExercicio = false;
                    situacao = "Mandato encerrado em " + posse;
                    encerradosPelaPosse++;
                }
            }
            p.papel(Json.texto(pessoa, "cargo"), Json.texto(pessoa, "esfera"), Json.texto(pessoa, "ente"), Json.texto(pessoa, "uf"),
                    Json.texto(pessoa, "partido"), situacao,
                    emExercicio ? Perfil.EM_EXERCICIO : Perfil.FORA_DE_EXERCICIO, null);
            p.foto = Json.texto(pessoa, "foto_url");
            p.ids.put(chaveId, idFonte);
            pessoa.path("links").forEach(p.links::add);
            blocos.path("mandatos").forEach(p.bloco("mandatos")::add);
            p.arquivosDeBlocos.add(arquivoDeBlocos);
            JsonNode fontesPorBloco = blocos.path("fontes");
            if (fontesPorBloco.isArray()) {
                // Uma lista não diz de que bloco é cada fonte: o perfil sairia com os blocos sem fonte e sem data.
                throw new IllegalStateException(fonte + "/blocos/" + idFonte + ".json: \"fontes\" é uma lista; grave um objeto"
                        + " com as fontes de cada bloco (Registros.fontesDosBlocos)");
            }
            for (var usadas : fontesPorBloco.properties()) {
                List<JsonNode> lista = p.fontes.computeIfAbsent(usadas.getKey(), k -> new ArrayList<>());
                usadas.getValue().forEach(lista::add);
            }
            perfis.add(p);
        }
        if (encerradosPelaData > 0) {
            System.out.println(fonte + ": " + encerradosPelaData + " perfis listados como em exercício com o mandato da casa"
                    + " já encerrado saem de em exercício (ADR-0071)");
        }
        if (encerradosPelaPosse > 0) {
            System.out.println(fonte + ": " + encerradosPelaPosse + " perfis saem de em exercício com a posse dos sucessores,"
                    + " antes do fim que a casa registra (ADR-0073)");
        }
        return perfis;
    }

    /** Posse de deputado estadual ou distrital de uma regra de contrib/mandatos.yaml, com a eleição dos empossados. */
    record Posse(LocalDate inicio, int eleicao) {
    }

    /** Posses de deputado estadual e distrital das regras de contrib/mandatos.yaml, por cargo e UF (ADR-0070). */
    static Map<String, List<Posse>> possesDasAssembleias(Contexto ctx) {
        Map<String, List<Posse>> posses = new HashMap<>();
        Path arquivo = ctx.contrib().resolve("mandatos.yaml");
        if (!Files.exists(arquivo)) {
            return posses;
        }
        for (JsonNode regra : Json.lerYaml(arquivo)) {
            String cargo = Json.texto(regra, "cargo");
            if ("deputado_estadual".equals(cargo) || "deputado_distrital".equals(cargo)) {
                posses.computeIfAbsent(cargo + "/" + Json.texto(regra, "ente"), k -> new ArrayList<>())
                        .add(new Posse(LocalDate.parse(Json.texto(regra, "inicio")), regra.path("eleicao").asInt()));
            }
        }
        return posses;
    }

    /** Primeira posse depois do fim do mandato, ou nulo se não há regra para a UF. */
    static LocalDate posseSeguinte(List<Posse> posses, LocalDate fim) {
        LocalDate seguinte = null;
        for (Posse posse : posses == null ? List.<Posse>of() : posses) {
            if (posse.inicio().isAfter(fim) && (seguinte == null || posse.inicio().isBefore(seguinte))) {
                seguinte = posse.inicio();
            }
        }
        return seguinte;
    }

    /**
     * Primeira posse, até hoje, de eleitos numa eleição posterior à de todos os mandatos registrados pela casa. Mandato
     * sem eleição, lista vazia ou UF sem regra devolvem nulo: nesse caso vale o que a casa diz.
     */
    static LocalDate posseDosSucessores(List<Posse> posses, JsonNode mandatos, LocalDate hoje) {
        if (posses == null || !mandatos.isArray() || mandatos.isEmpty()) {
            return null;
        }
        int ultimaEleicao = Integer.MIN_VALUE;
        for (JsonNode m : mandatos) {
            if (!m.hasNonNull("eleicao")) {
                return null;
            }
            ultimaEleicao = Math.max(ultimaEleicao, m.get("eleicao").asInt());
        }
        LocalDate primeira = null;
        for (Posse posse : posses) {
            if (posse.eleicao() > ultimaEleicao && !posse.inicio().isAfter(hoje)
                    && (primeira == null || posse.inicio().isBefore(primeira))) {
                primeira = posse.inicio();
            }
        }
        return primeira;
    }

    /**
     * Fim do mandato mais recente, se todos os mandatos registrados pela casa acabaram antes de hoje. Mandato sem fim,
     * ou lista vazia, devolve nulo: nesse caso vale o que a casa diz.
     */
    static LocalDate fimSeTodosEncerrados(JsonNode mandatos, LocalDate hoje) {
        LocalDate ultimo = null;
        for (JsonNode m : mandatos) {
            String fim = Json.texto(m, "fim");
            if (fim == null || fim.isBlank()) {
                return null;
            }
            LocalDate data = LocalDate.parse(fim.substring(0, Math.min(10, fim.length())));
            if (!data.isBefore(hoje)) {
                return null;
            }
            if (ultimo == null || data.isAfter(ultimo)) {
                ultimo = data;
            }
        }
        return ultimo;
    }

    /** Câmara por CPF; Senado por nome civil, UF e data de nascimento (com fallback único); SAPL por nome e urna (ADR-0007). */
    private static void vincularLegisladores(Contexto ctx, List<Perfil> perfis, Ligacoes ligacoes, List<JsonNode> candidaturas) {
        int eleicaoVigente = eleicaoEstadualVigente(ctx.hoje());
        Map<String, Tse.Chave> chaves = ligacoes.chaves();
        Map<String, List<JsonNode>> porCpf = ligacoes.porCpf();
        Map<String, String> cpfPorSenadoChave = new HashMap<>();
        Map<String, String> cpfPorPessoaUnico = new HashMap<>();
        Set<String> pessoasComCpfDuplicado = new HashSet<>();
        Map<String, JsonNode> candPorSaplNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorSaplNomeUrna = new HashMap<>();
        Map<String, JsonNode> candPorCmspNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorCmspNomeUrna = new HashMap<>();
        int eleicaoMunicipal = eleicaoMunicipalVigente(ctx.hoje());
        List<JsonNode> eleitasCmsp = new ArrayList<>();
        Map<String, JsonNode> candPorCaraguatatubaNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorCaraguatatubaNomeUrna = new HashMap<>();
        Map<String, String> caraguatatubaNomesCivis = lerNomesCivis(ctx, "caraguatatuba");
        Map<String, JsonNode> candPorPauliniaNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorPauliniaNomeUrna = new HashMap<>();
        List<JsonNode> eleitasPaulinia = new ArrayList<>();
        Map<String, String> pauliniaNomesCivis = lerNomesCivis(ctx, "paulinia");
        Map<String, JsonNode> candPorAlespNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlespNomeUrna = new HashMap<>();
        Map<String, JsonNode> candPorAlmgNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlmgNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlmgChave = new HashMap<>();
        Map<String, JsonNode> candPorAlepNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlepNomeUrna = new HashMap<>();
        Map<String, JsonNode> candPorAlepNomeUrnaSemTitulo = new HashMap<>();
        Map<String, String> alepSemTituloPessoa = new HashMap<>();
        Set<String> alepSemTituloAmbiguos = new HashSet<>();
        Map<String, String> cpfPorAlepChave = new HashMap<>();
        Map<String, JsonNode> candPorAlbaNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlbaNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlbaChave = new HashMap<>();
        Map<String, JsonNode> candPorAlerjNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlerjNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlerjChave = new HashMap<>();
        Map<String, JsonNode> candPorAlrsNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlrsNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlrsChave = new HashMap<>();
        Map<String, JsonNode> candPorAleceNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAleceNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAleceChave = new HashMap<>();
        Map<String, String> aleceNomesCivis = lerNomesCivis(ctx, "alece");
        Map<String, JsonNode> candPorAlescNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlescNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlescChave = new HashMap<>();
        Map<String, JsonNode> candPorAlegoNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlegoNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlegoChave = new HashMap<>();
        Map<String, JsonNode> candPorAlesNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlesNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlesChave = new HashMap<>();
        Map<String, JsonNode> candPorAlepaNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlepaNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlepaChave = new HashMap<>();
        Map<String, JsonNode> candPorAlepeNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlepeNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlepeChave = new HashMap<>();
        Map<String, JsonNode> candPorCldfNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorCldfNomeUrna = new HashMap<>();
        Map<String, String> cpfPorCldfChave = new HashMap<>();
        Map<String, JsonNode> candPorAlmtNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlmtNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlmtChave = new HashMap<>();
        Map<String, String> almtNomesCivis = lerNomesCivis(ctx, "almt");
        Map<String, JsonNode> candPorAlemsNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlemsNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlemsChave = new HashMap<>();
        Map<String, JsonNode> candPorAlpbNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlpbNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlpbChave = new HashMap<>();
        Map<String, String> alpbNomesCivis = lerNomesCivis(ctx, "alpb");
        Map<String, JsonNode> candPorAleamNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAleamNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAleamChave = new HashMap<>();
        Map<String, String> aleamNomesCivis = lerNomesCivis(ctx, "aleam");
        Map<String, JsonNode> candPorAlealNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlealNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlealChave = new HashMap<>();
        Map<String, String> alealNomesCivis = lerNomesCivis(ctx, "aleal");
        Map<String, JsonNode> candPorAleroNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAleroNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAleroChave = new HashMap<>();
        Map<String, String> aleroNomesCivis = lerNomesCivis(ctx, "alero");
        Map<String, JsonNode> candPorAlepiNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlepiNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlepiChave = new HashMap<>();
        Map<String, String> alepiNomesCivis = lerNomesCivis(ctx, "alepi");
        Map<String, JsonNode> candPorAlrnNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlrnNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlrnChave = new HashMap<>();
        Map<String, String> alrnNomesCivis = lerNomesCivis(ctx, "alrn");
        Map<String, JsonNode> candPorAletoNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAletoNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAletoChave = new HashMap<>();
        Map<String, String> aletoNomesCivis = lerNomesCivis(ctx, "aleto");
        Map<String, JsonNode> candPorAleseNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAleseNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAleseChave = new HashMap<>();
        Map<String, String> aleseNomesCivis = lerNomesCivis(ctx, "alese");
        Map<String, JsonNode> candPorAlemaNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlemaNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlemaChave = new HashMap<>();
        Map<String, String> alemaNomesCivis = lerNomesCivis(ctx, "alema");
        Map<String, JsonNode> candPorAleacNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAleacNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAleacChave = new HashMap<>();
        Map<String, String> aleacNomesCivis = lerNomesCivis(ctx, "aleac");
        Map<String, JsonNode> candPorAlerrNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlerrNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlerrChave = new HashMap<>();
        Map<String, String> alerrNomesCivis = lerNomesCivis(ctx, "alerr");
        Map<String, JsonNode> candPorAlapNomeCivil = new HashMap<>();
        Map<String, JsonNode> candPorAlapNomeUrna = new HashMap<>();
        Map<String, String> cpfPorAlapChave = new HashMap<>();
        Map<String, String> alapNomesCivis = lerNomesCivis(ctx, "alap");
        for (JsonNode c : candidaturas) {
            Tse.Chave chave = chaves.get(c.get("sq").stringValue());
            if (chave != null) {
                if (chave.cpf() != null && chave.nomeCivil() != null && chave.nascimento() != null) {
                    String pessoaChave = chave.nomeCivil() + "|" + chave.nascimento();
                    if (!pessoasComCpfDuplicado.contains(pessoaChave)) {
                        String anterior = cpfPorPessoaUnico.putIfAbsent(pessoaChave, chave.cpf());
                        if (anterior != null && !anterior.equals(chave.cpf())) {
                            cpfPorPessoaUnico.remove(pessoaChave);
                            pessoasComCpfDuplicado.add(pessoaChave);
                        }
                    }
                }
                if (chave.cpf() != null && chave.cargo().matches("SENADOR|1º SUPLENTE|2º SUPLENTE")) {
                    cpfPorSenadoChave.put(chave.nomeCivil() + "|" + chave.uf() + "|" + chave.nascimento(), chave.cpf());
                } else if ("VEREADOR".equals(chave.cargo())) {
                    // A candidatura mais recente com o nome vale como ponte; as demais eleições vêm pelo CPF, em memória.
                    // Cada município tem os seus mapas: dois municípios podem ter vereadores com o mesmo nome.
                    String enteDaCandidatura = Json.texto(c.path("registro"), "ente");
                    if (Cmsp.IBGE.equals(enteDaCandidatura)) {
                        if (c.path("eleito").asBoolean(false) && c.path("ano").asInt() == eleicaoMunicipal) {
                            eleitasCmsp.add(c);
                        }
                        candPorCmspNomeCivil.merge(chave.nomeCivil(), c, Vinculo::maisRecente);
                        if (c.hasNonNull("nome_urna")) {
                            candPorCmspNomeUrna.merge(semPontuacao(Texto.normalizarNome(c.get("nome_urna").stringValue())), c, Vinculo::maisRecente);
                        }
                    } else if (Sapl.IBGE.equals(enteDaCandidatura)) {
                        candPorSaplNomeCivil.merge(chave.nomeCivil(), c, Vinculo::maisRecente);
                        if (c.hasNonNull("nome_urna")) {
                            candPorSaplNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, Vinculo::maisRecente);
                        }
                    } else if (Caraguatatuba.IBGE.equals(enteDaCandidatura)) {
                        candPorCaraguatatubaNomeCivil.merge(chave.nomeCivil(), c, Vinculo::maisRecente);
                        if (c.hasNonNull("nome_urna")) {
                            candPorCaraguatatubaNomeUrna.merge(semPontuacao(Texto.normalizarNome(c.get("nome_urna").stringValue())), c, Vinculo::maisRecente);
                        }
                    } else if (Paulinia.IBGE.equals(enteDaCandidatura)) {
                        if (c.path("eleito").asBoolean(false) && c.path("ano").asInt() == eleicaoMunicipal) {
                            eleitasPaulinia.add(c);
                        }
                        candPorPauliniaNomeCivil.merge(chave.nomeCivil(), c, Vinculo::maisRecente);
                        if (c.hasNonNull("nome_urna")) {
                            candPorPauliniaNomeUrna.merge(semPontuacao(Texto.normalizarNome(c.get("nome_urna").stringValue())), c, Vinculo::maisRecente);
                        }
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "SP".equals(chave.uf())) {
                    candPorAlespNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlespNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "MG".equals(chave.uf())) {
                    candPorAlmgNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlmgNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlmgChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "PR".equals(chave.uf())) {
                    candPorAlepNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        String urnaNorm = Texto.normalizarNome(c.get("nome_urna").stringValue());
                        candPorAlepNomeUrna.merge(urnaNorm, c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                        String semTitulo = semPontuacao(Texto.normalizarNome(limparTitulo(urnaNorm)));
                        String pessoaChave = pessoa(chave);
                        if (semTitulo != null && !semTitulo.isBlank() && !alepSemTituloAmbiguos.contains(semTitulo)) {
                            String anterior = alepSemTituloPessoa.putIfAbsent(semTitulo, pessoaChave != null ? pessoaChave : c.get("sq").stringValue());
                            if (anterior != null && !anterior.equals(pessoaChave)) {
                                candPorAlepNomeUrnaSemTitulo.remove(semTitulo);
                                alepSemTituloAmbiguos.add(semTitulo);
                            } else {
                                candPorAlepNomeUrnaSemTitulo.merge(semTitulo, c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                            }
                        }
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlepChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "BA".equals(chave.uf())) {
                    candPorAlbaNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlbaNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlbaChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "RJ".equals(chave.uf())) {
                    candPorAlerjNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlerjNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlerjChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "RS".equals(chave.uf())) {
                    candPorAlrsNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlrsNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlrsChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "CE".equals(chave.uf())) {
                    candPorAleceNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAleceNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAleceChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "SC".equals(chave.uf())) {
                    candPorAlescNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlescNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlescChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "GO".equals(chave.uf())) {
                    candPorAlegoNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlegoNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlegoChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "ES".equals(chave.uf())) {
                    candPorAlesNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlesNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlesChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "PA".equals(chave.uf())) {
                    candPorAlepaNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlepaNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlepaChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "PE".equals(chave.uf())) {
                    candPorAlepeNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlepeNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlepeChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if (("DEPUTADO ESTADUAL".equals(chave.cargo()) || "DEPUTADO DISTRITAL".equals(chave.cargo())) && "DF".equals(chave.uf())) {
                    candPorCldfNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorCldfNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorCldfChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "MT".equals(chave.uf())) {
                    candPorAlmtNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlmtNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlmtChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "MS".equals(chave.uf())) {
                    candPorAlemsNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlemsNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlemsChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "PB".equals(chave.uf())) {
                    candPorAlpbNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlpbNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlpbChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "AM".equals(chave.uf())) {
                    candPorAleamNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAleamNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAleamChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "AL".equals(chave.uf())) {
                    candPorAlealNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlealNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlealChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "RO".equals(chave.uf())) {
                    candPorAleroNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAleroNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAleroChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "PI".equals(chave.uf())) {
                    candPorAlepiNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlepiNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlepiChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "RN".equals(chave.uf())) {
                    candPorAlrnNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlrnNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlrnChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "TO".equals(chave.uf())) {
                    candPorAletoNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAletoNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAletoChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "SE".equals(chave.uf())) {
                    candPorAleseNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAleseNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAleseChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "MA".equals(chave.uf())) {
                    candPorAlemaNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlemaNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlemaChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "AC".equals(chave.uf())) {
                    candPorAleacNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAleacNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAleacChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "RR".equals(chave.uf())) {
                    candPorAlerrNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlerrNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlerrChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                } else if ("DEPUTADO ESTADUAL".equals(chave.cargo()) && "AP".equals(chave.uf())) {
                    candPorAlapNomeCivil.merge(chave.nomeCivil(), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    if (c.hasNonNull("nome_urna")) {
                        candPorAlapNomeUrna.merge(Texto.normalizarNome(c.get("nome_urna").stringValue()), c, (a, b) -> preferidaEstadual(eleicaoVigente, a, b));
                    }
                    if (chave.cpf() != null) {
                        cpfPorAlapChave.put(chave.nomeCivil() + "|" + chave.nascimento(), chave.cpf());
                    }
                }
            }
        }
        // Uma pessoa, duas casas (deputado que virou senador, ou deputado que virou vereador): um perfil só, pelo CPF
        // em memória ou, quando o TSE mascara o CPF, pelo nome civil com data de nascimento.
        Map<String, Perfil> legisladorPorCpf = new HashMap<>();
        Map<String, Perfil> legisladorPorPessoa = new HashMap<>();
        List<Perfil> fundidos = new ArrayList<>();
        for (Perfil p : perfis) {
            String cpf = null;
            Tse.Chave chaveSapl = null;
            JsonNode candSapl = null;
            if ("camara".equals(p.fonteCli)) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "camara", "deputados/" + p.ids.get("camara") + ".json");
                if (arq != null) {
                    JsonNode dados = Json.ler(Coleta.caminho(ctx, arq)).path("dados");
                    String bruto = Texto.digitos(Json.texto(dados, "cpf"));
                    cpf = bruto.length() == 11 ? bruto : null;
                    String nomeCivil = Json.texto(dados, "nomeCivil");
                    if (nomeCivil != null) {
                        p.nomesCivis.add(nomeCivil);
                    }
                    JsonNode ultimo = dados.path("ultimoStatus");
                    String nomeEleitoral = Json.texto(ultimo, "nomeEleitoral");
                    if (nomeEleitoral != null) {
                        p.nomesParlamentares.add(nomeEleitoral);
                    }
                    String nomeUltimo = Json.texto(ultimo, "nome");
                    if (nomeUltimo != null) {
                        p.nomesParlamentares.add(nomeUltimo);
                    }
                }
            } else if ("senado".equals(p.fonteCli)) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "senado", "senador/" + p.ids.get("senado") + ".json");
                if (arq != null) {
                    JsonNode s = Json.ler(Coleta.caminho(ctx, arq)).path("DetalheParlamentar").path("Parlamentar");
                    JsonNode ident = s.path("IdentificacaoParlamentar");
                    String nomeParl = Json.texto(ident, "NomeParlamentar");
                    if (nomeParl != null) {
                        p.nomesParlamentares.add(nomeParl);
                    }
                    String nomeCompleto = Json.texto(ident, "NomeCompletoParlamentar");
                    if (nomeCompleto != null) {
                        p.nomesCivis.add(nomeCompleto);
                    }
                    String nomeNorm = Texto.normalizarNome(nomeCompleto);
                    String nasc = Json.texto(s.path("DadosBasicosParlamentar"), "DataNascimento");
                    if (nomeNorm != null && nasc != null) {
                        cpf = cpfPorSenadoChave.get(nomeNorm + "|" + p.uf + "|" + nasc);
                        if (cpf == null) {
                            cpf = cpfPorPessoaUnico.get(nomeNorm + "|" + nasc);
                        }
                    }
                }
            } else if ("sapl".equals(p.fonteCli)) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "sapl", "parlamentares/" + p.ids.get("sapl") + ".json");
                if (arq != null) {
                    JsonNode parl = Json.ler(Coleta.caminho(ctx, arq));
                    String nomeCompleto = Texto.normalizarNome(Json.texto(parl, "nome_completo"));
                    String nomeParlamentar = Texto.normalizarNome(Json.texto(parl, "nome_parlamentar"));
                    JsonNode cand = candPorSaplNomeCivil.get(nomeCompleto);
                    if (cand == null) {
                        cand = candPorSaplNomeUrna.get(nomeParlamentar);
                    }
                    if (cand == null) {
                        cand = candPorSaplNomeUrna.get(nomeCompleto);
                    }
                    if (cand != null) {
                        candSapl = cand;
                        chaveSapl = chaves.get(cand.get("sq").stringValue());
                        cpf = chaveSapl == null ? null : chaveSapl.cpf();
                    }
                }
            } else if ("cmsp".equals(p.fonteCli)) {
                // O serviço da CMSP só tem o nome parlamentar, que costuma ser o nome de urna. Só a pontuação ("Jr.", "Dra.")
                // é ignorada: casar por palavras soltas ligaria homônimos parciais, e isso atribuiria candidaturas e bens a outra pessoa.
                String nomeParl = semPontuacao(Texto.normalizarNome(p.nome));
                JsonNode cand = candPorCmspNomeUrna.get(nomeParl);
                if (cand == null) {
                    cand = candPorCmspNomeCivil.get(nomeParl);
                }
                if (cand == null) {
                    cand = eleitaDoMesmoPartido(eleitasCmsp, p.nome, p.partido, chaves);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    cpf = chaveSapl == null ? null : chaveSapl.cpf();
                }
            } else if ("caraguatatuba".equals(p.fonteCli)) {
                // O sistema legislativo da Câmara publica o nome civil. Sem candidatura com esse nome, vale o nome
                // parlamentar contra o nome de urna, só sem a pontuação: casar por palavras ligaria homônimos parciais.
                JsonNode cand = candPorCaraguatatubaNomeCivil.get(Texto.normalizarNome(caraguatatubaNomesCivis.get(p.ids.get("caraguatatuba"))));
                if (cand == null) {
                    cand = candPorCaraguatatubaNomeUrna.get(semPontuacao(Texto.normalizarNome(p.nome)));
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    cpf = chaveSapl == null ? null : chaveSapl.cpf();
                }
            } else if ("paulinia".equals(p.fonteCli)) {
                // O portal da Câmara publica o nome civil na página de legislaturas. Sem candidatura com esse nome, vale o
                // nome parlamentar contra o nome de urna e, por último, a única eleita do mesmo partido (ADR-0065).
                JsonNode cand = candPorPauliniaNomeCivil.get(Texto.normalizarNome(pauliniaNomesCivis.get(p.ids.get("paulinia"))));
                if (cand == null) {
                    cand = candPorPauliniaNomeUrna.get(semPontuacao(Texto.normalizarNome(p.nome)));
                }
                if (cand == null) {
                    cand = eleitaDoMesmoPartido(eleitasPaulinia, p.nome, p.partido, chaves);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    cpf = chaveSapl == null ? null : chaveSapl.cpf();
                }
            } else if ("alesp".equals(p.fonteCli)) {
                String nomeParl = Texto.normalizarNome(p.nome);
                Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", "detalhes/" + p.ids.get("alesp") + ".json");
                if (arq != null && Files.exists(Coleta.caminho(ctx, arq))) {
                    JsonNode det = Json.ler(Coleta.caminho(ctx, arq));
                    String deDet = Texto.normalizarNome(Json.texto(det, "txNomeParlamentar"));
                    if (deDet != null) {
                        nomeParl = deDet;
                    }
                }
                JsonNode cand = candPorAlespNomeUrna.get(nomeParl);
                if (cand == null) {
                    cand = candPorAlespNomeCivil.get(nomeParl);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    cpf = chaveSapl == null ? null : chaveSapl.cpf();
                }
            } else if ("almg".equals(p.fonteCli)) {
                String nomeParl = Texto.normalizarNome(p.nome);
                String nomeServidor = null;
                String dataNasc = null;
                Coleta.Arquivo arq = Coleta.metadados(ctx, "almg", "deputados/" + p.ids.get("almg") + ".json");
                if (arq != null && Files.exists(Coleta.caminho(ctx, arq))) {
                    JsonNode det = Json.ler(Coleta.caminho(ctx, arq)).path("deputado");
                    String deDet = Texto.normalizarNome(Json.texto(det, "nome"));
                    if (deDet != null) {
                        nomeParl = deDet;
                    }
                    nomeServidor = Texto.normalizarNome(Json.texto(det, "nomeServidor"));
                    dataNasc = etl.fontes.Almg.normalizarDataIso(Json.texto(det, "dataNascimento"));
                }
                if (nomeServidor != null && dataNasc != null) {
                    cpf = cpfPorAlmgChave.get(nomeServidor + "|" + dataNasc);
                }
                JsonNode cand = null;
                if (nomeServidor != null) {
                    cand = candPorAlmgNomeCivil.get(nomeServidor);
                }
                if (cand == null) {
                    cand = candPorAlmgNomeUrna.get(nomeParl);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alep".equals(p.fonteCli)) {
                String nomeNorm = semPontuacao(Texto.normalizarNome(p.nome));
                JsonNode cand = candPorAlepNomeCivil.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlepNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    String semTitulo = semPontuacao(Texto.normalizarNome(limparTitulo(p.nome)));
                    if (semTitulo != null && !semTitulo.isBlank()) {
                        cand = candPorAlepNomeUrnaSemTitulo.get(semTitulo);
                    }
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                    // Os votos da ALEP vêm pelo nome civil: o da candidatura do TSE liga o arquivo ao perfil.
                    if (chaveSapl != null && chaveSapl.nomeCivil() != null) {
                        anexarBlocos(p, ctx.normalizado().resolve("alep/votos").resolve(Alep.arquivoDeVotos(chaveSapl.nomeCivil()) + ".json"));
                    }
                }
            } else if ("alba".equals(p.fonteCli)) {
                String nomeCivil = null;
                String dataNasc = null;
                Path arqBio = ctx.normalizado().resolve("alba/biografias.json");
                if (Files.exists(arqBio)) {
                    String idDep = p.ids.get("alba");
                    JsonNode bioDep = idDep != null ? Json.ler(arqBio).path(idDep) : null;
                    if (bioDep != null && !bioDep.isMissingNode()) {
                        nomeCivil = Texto.normalizarNome(Json.texto(bioDep, "nome_civil"));
                        dataNasc = Json.texto(bioDep, "nascimento");
                    }
                }
                if (nomeCivil != null && dataNasc != null) {
                    cpf = cpfPorAlbaChave.get(nomeCivil + "|" + dataNasc);
                }
                JsonNode cand = null;
                if (nomeCivil != null) {
                    cand = candPorAlbaNomeCivil.get(nomeCivil);
                }
                if (cand == null) {
                    String nomeNorm = Texto.normalizarNome(p.nome);
                    cand = candPorAlbaNomeUrna.get(nomeNorm);
                    if (cand == null) {
                        cand = candPorAlbaNomeCivil.get(nomeNorm);
                    }
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alerj".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                JsonNode cand = candPorAlerjNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlerjNomeCivil.get(nomeNorm);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlerjNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlerjNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alrs".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlrsNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlrsNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlrsNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlrsNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlrsNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlrsNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlrsNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlrsNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alece".equals(p.fonteCli)) {
                String nomeCivilAlece = aleceNomesCivis.get(p.ids.get("alece"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlece != null) {
                    cand = candPorAleceNomeCivil.get(Texto.normalizarNome(nomeCivilAlece));
                }
                if (cand == null) {
                    cand = candPorAleceNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAleceNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAleceNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAleceNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleceNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleceNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleceNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleceNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alesc".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlescNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlescNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlescNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlescNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlescNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlescNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlescNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlescNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alego".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlegoNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlegoNomeCivil.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlegoNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlegoNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlegoNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlegoNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlegoNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlegoNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlegoNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("ales".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlesNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlesNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlesNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlesNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlesNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlesNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlesNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlesNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alepa".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlepaNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlepaNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlepaNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlepaNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlepaNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlepaNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlepaNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlepaNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alepe".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlepeNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlepeNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlepeNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlepeNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlepeNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlepeNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlepeNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlepeNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("cldf".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorCldfNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorCldfNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorCldfNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorCldfNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorCldfNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorCldfNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorCldfNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorCldfNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("almt".equals(p.fonteCli)) {
                String nomeCivilAlmt = almtNomesCivis.get(p.ids.get("almt"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlmt != null) {
                    cand = candPorAlmtNomeCivil.get(Texto.normalizarNome(nomeCivilAlmt));
                }
                if (cand == null) {
                    cand = candPorAlmtNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlmtNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlmtNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlmtNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlmtNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlmtNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlmtNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlmtNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alems".equals(p.fonteCli)) {
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = candPorAlemsNomeUrna.get(nomeNorm);
                if (cand == null) {
                    cand = candPorAlemsNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlemsNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlemsNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlemsNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlemsNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlemsNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlemsNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alpb".equals(p.fonteCli)) {
                String nomeCivilAlpb = alpbNomesCivis.get(p.ids.get("alpb"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlpb != null) {
                    cand = candPorAlpbNomeCivil.get(Texto.normalizarNome(nomeCivilAlpb));
                }
                if (cand == null) {
                    cand = candPorAlpbNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlpbNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlpbNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlpbNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlpbNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlpbNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlpbNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlpbNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("aleam".equals(p.fonteCli)) {
                String nomeCivilAleam = aleamNomesCivis.get(p.ids.get("aleam"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAleam != null) {
                    cand = candPorAleamNomeCivil.get(Texto.normalizarNome(nomeCivilAleam));
                }
                if (cand == null) {
                    cand = candPorAleamNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAleamNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAleamNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAleamNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleamNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleamNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleamNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleamNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("aleal".equals(p.fonteCli)) {
                String nomeCivilAleal = alealNomesCivis.get(p.ids.get("aleal"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAleal != null) {
                    cand = candPorAlealNomeCivil.get(Texto.normalizarNome(nomeCivilAleal));
                }
                if (cand == null) {
                    cand = candPorAlealNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlealNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlealNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlealNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlealNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlealNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlealNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlealNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alero".equals(p.fonteCli)) {
                String nomeCivilAlero = aleroNomesCivis.get(p.ids.get("alero"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlero != null) {
                    cand = candPorAleroNomeCivil.get(Texto.normalizarNome(nomeCivilAlero));
                }
                if (cand == null) {
                    cand = candPorAleroNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAleroNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAleroNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAleroNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleroNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleroNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleroNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleroNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alepi".equals(p.fonteCli)) {
                String nomeCivilAlepi = alepiNomesCivis.get(p.ids.get("alepi"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlepi != null) {
                    cand = candPorAlepiNomeCivil.get(Texto.normalizarNome(nomeCivilAlepi));
                }
                if (cand == null) {
                    cand = candPorAlepiNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlepiNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlepiNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlepiNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlepiNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlepiNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlepiNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlepiNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alrn".equals(p.fonteCli)) {
                String nomeCivilAlrn = alrnNomesCivis.get(p.ids.get("alrn"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlrn != null) {
                    cand = candPorAlrnNomeCivil.get(Texto.normalizarNome(nomeCivilAlrn));
                }
                if (cand == null) {
                    cand = candPorAlrnNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlrnNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlrnNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlrnNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlrnNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlrnNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlrnNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlrnNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("aleto".equals(p.fonteCli)) {
                String nomeCivilAleto = aletoNomesCivis.get(p.ids.get("aleto"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAleto != null) {
                    cand = candPorAletoNomeCivil.get(Texto.normalizarNome(nomeCivilAleto));
                }
                if (cand == null) {
                    cand = candPorAletoNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAletoNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAletoNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAletoNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAletoNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAletoNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAletoNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAletoNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alese".equals(p.fonteCli)) {
                String nomeCivilAlese = aleseNomesCivis.get(p.ids.get("alese"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlese != null) {
                    cand = candPorAleseNomeCivil.get(Texto.normalizarNome(nomeCivilAlese));
                }
                if (cand == null) {
                    cand = candPorAleseNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAleseNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAleseNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAleseNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleseNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleseNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleseNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleseNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alema".equals(p.fonteCli)) {
                String nomeCivilAlema = alemaNomesCivis.get(p.ids.get("alema"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlema != null) {
                    cand = candPorAlemaNomeCivil.get(Texto.normalizarNome(nomeCivilAlema));
                }
                if (cand == null) {
                    cand = candPorAlemaNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlemaNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlemaNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlemaNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlemaNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlemaNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlemaNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlemaNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("aleac".equals(p.fonteCli)) {
                String nomeCivilAleac = aleacNomesCivis.get(p.ids.get("aleac"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAleac != null) {
                    cand = candPorAleacNomeCivil.get(Texto.normalizarNome(nomeCivilAleac));
                }
                if (cand == null) {
                    cand = candPorAleacNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAleacNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAleacNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAleacNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleacNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAleacNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleacNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAleacNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alerr".equals(p.fonteCli)) {
                String nomeCivilAlerr = alerrNomesCivis.get(p.ids.get("alerr"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlerr != null) {
                    cand = candPorAlerrNomeCivil.get(Texto.normalizarNome(nomeCivilAlerr));
                }
                if (cand == null) {
                    cand = candPorAlerrNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlerrNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlerrNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlerrNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlerrNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlerrNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlerrNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlerrNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            } else if ("alap".equals(p.fonteCli)) {
                String nomeCivilAlap = alapNomesCivis.get(p.ids.get("alap"));
                String nomeNorm = Texto.normalizarNome(p.nome);
                String nomeLimpo = Texto.normalizarNome(limparTitulo(p.nome));
                JsonNode cand = null;
                if (nomeCivilAlap != null) {
                    cand = candPorAlapNomeCivil.get(Texto.normalizarNome(nomeCivilAlap));
                }
                if (cand == null) {
                    cand = candPorAlapNomeUrna.get(nomeNorm);
                }
                if (cand == null) {
                    cand = candPorAlapNomeCivil.get(nomeNorm);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = candPorAlapNomeUrna.get(nomeLimpo);
                    if (cand == null) {
                        cand = candPorAlapNomeCivil.get(nomeLimpo);
                    }
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlapNomeUrna, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null) {
                    cand = unicaPorPalavras(candPorAlapNomeCivil, nomeNorm, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlapNomeUrna, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand == null && !nomeLimpo.equals(nomeNorm)) {
                    cand = unicaPorPalavras(candPorAlapNomeCivil, nomeLimpo, chaves, eleicaoVigente);
                }
                if (cand != null) {
                    candSapl = cand;
                    chaveSapl = chaves.get(cand.get("sq").stringValue());
                    if (cpf == null && chaveSapl != null) {
                        cpf = chaveSapl.cpf();
                    }
                }
            }
            String pessoa = chaveSapl != null ? pessoa(chaveSapl) : ligacoes.pessoaDoCpf(cpf);
            Perfil alvo = cpf == null ? null : legisladorPorCpf.putIfAbsent(cpf, p);
            if (alvo == null && pessoa != null) {
                alvo = legisladorPorPessoa.putIfAbsent(pessoa, p);
            }
            if (alvo != null && alvo != p) {
                fundir(alvo, p);
                fundidos.add(p);
                continue;
            }
            if (pessoa != null) {
                legisladorPorPessoa.putIfAbsent(pessoa, p);
            }
            if (cpf != null) {
                anexarCandidaturas(p, ligacoes.doCpf(cpf));
            } else if (candSapl != null) {
                anexarCandidaturas(p, ligacoes.daPessoa(chaveSapl, candSapl));
            }
        }
        perfis.removeAll(fundidos);
        if (!fundidos.isEmpty()) {
            System.out.println("vinculo: " + fundidos.size() + " perfil(is) de outra casa fundido(s) na mesma pessoa");
        }
    }

    /** Junta no primeiro perfil (casa de maior precedência, ADR-0002) os cargos, blocos e fontes do segundo (ADR-0006). */
    private static void fundir(Perfil alvo, Perfil outro) {
        alvo.papel(outro.cargo, outro.esfera, outro.ente, outro.uf, outro.partido, outro.situacao, outro.prioridade, outro.inicioDoPapel);
        outro.ids.forEach(alvo.ids::putIfAbsent);
        outro.tse.forEach(alvo.tse::putIfAbsent);
        for (JsonNode link : outro.links) {
            if (!alvo.links.contains(link)) {
                alvo.links.add(link);
            }
        }
        outro.registros.forEach((bloco, lista) -> alvo.bloco(bloco).addAll(lista));
        outro.fontes.forEach((bloco, lista) -> {
            List<JsonNode> usadas = alvo.fontes.computeIfAbsent(bloco, k -> new ArrayList<>());
            lista.forEach(f -> {
                if (!usadas.contains(f)) {
                    usadas.add(f);
                }
            });
        });
        alvo.arquivosDeBlocos.addAll(outro.arquivosDeBlocos);
        alvo.aliases.add(outro.id);
        alvo.aliases.addAll(outro.aliases);
        alvo.nomesParlamentares.addAll(outro.nomesParlamentares);
        alvo.nomesCivis.addAll(outro.nomesCivis);
        if (alvo.foto == null) {
            alvo.foto = outro.foto;
        }
    }

    private static String semPontuacao(String nome) {
        if (nome == null) {
            return null;
        }
        return nome.replace(".", "").replace(",", " ").replaceAll("\\s+", " ").trim();
    }

    private static int eleicaoEstadualVigente(LocalDate hoje) {
        int eleicao = 2018;
        while (!hoje.isBefore(LocalDate.of(eleicao + 5, 2, 1))) {
            eleicao += 4;
        }
        return eleicao;
    }

    private static JsonNode preferidaEstadual(int eleicaoVigente, JsonNode a, JsonNode b) {
        boolean eleitoA = a.path("eleito").asBoolean(false);
        boolean eleitoB = b.path("eleito").asBoolean(false);
        if (eleitoB != eleitoA) {
            return eleitoB ? b : a;
        }
        int anoA = a.path("ano").asInt();
        int anoB = b.path("ano").asInt();
        boolean atualA = anoA <= eleicaoVigente;
        boolean atualB = anoB <= eleicaoVigente;
        if (atualA != atualB) {
            return atualB ? b : a;
        }
        return anoB > anoA ? b : a;
    }

    private static JsonNode maisRecente(JsonNode a, JsonNode b) {
        return b.get("ano").asInt() > a.get("ano").asInt() ? b : a;
    }

    private static void anexarCandidaturas(Perfil p, List<JsonNode> linhas) {
        for (JsonNode linha : linhas) {
            p.bloco("candidaturas").add(linha.get("registro"));
            p.tse.put(String.valueOf(linha.get("ano").asInt()), linha.get("sq").stringValue());
            p.fontes.computeIfAbsent("candidaturas", k -> new ArrayList<>());
            JsonNode registro = linha.get("registro");
            List<JsonNode> origens = new ArrayList<>();
            origens.add(registro);
            // As redes declaradas vêm de outro arquivo do TSE: o bloco cita os dois (ADR-0031).
            registro.path("redes_declaradas").forEach(origens::add);
            for (JsonNode origem : origens) {
                ObjectNode usada = Json.SAIDA.createObjectNode();
                usada.set("fonte_id", origem.get("fonte_id"));
                usada.set("url_origem", origem.get("url_origem"));
                usada.set("capturado_em", origem.get("capturado_em"));
                if (!p.fontes.get("candidaturas").contains(usada)) {
                    p.fontes.get("candidaturas").add(usada);
                }
            }
        }
    }

    /**
     * Presidente, governadores e deputados estaduais e distritais das regras de contrib/mandatos.yaml: mandato vigente,
     * encerrado ou com posse prevista (ADR-0006 e ADR-0070). O TSE registra a eleição; renúncia ou sucessão entram por contribuição
     * com fonte T0.
     */
    private static List<Perfil> executivos(Contexto ctx, Catalogo catalogo, List<Perfil> existentes, Ligacoes ligacoes,
                                           List<JsonNode> candidaturas, Eleitos eleitos, boolean vices) {
        List<Perfil> novos = new ArrayList<>();
        Map<String, Perfil> perfilPorCpf = perfilPorCpf(existentes, ligacoes.chaves());
        Map<String, Perfil> perfilPorPessoa = perfilPorPessoa(existentes, ligacoes.chaves());
        for (JsonNode regra : Json.lerYaml(ctx.contrib().resolve("mandatos.yaml"))) {
            if (viceDaChapa(Json.texto(regra, "cargo")) != vices) {
                continue;
            }
            LocalDate inicio = LocalDate.parse(Json.texto(regra, "inicio"));
            LocalDate fim = LocalDate.parse(Json.texto(regra, "fim"));
            String cargo = Json.texto(regra, "cargo");
            int eleicao = Json.inteiro(regra, "eleicao");
            Fase fase = Fase.de(ctx.hoje(), inicio, fim, eleicao);
            boolean municipal = cargo.equals("prefeito") || cargo.equals("vice_prefeito");
            // A posse na assembleia segue a constituição de cada estado, e a da Câmara Legislativa, a Lei Orgânica do DF:
            // a regra de deputado estadual ou distrital vale só para a UF dela.
            boolean assembleia = cargo.equals("deputado_estadual") || cargo.equals("deputado_distrital");
            String enteDaRegra = regra.hasNonNull("ente") ? Json.texto(regra, "ente") : Sapl.IBGE;
            for (JsonNode c : eleitos(candidaturas, eleicao, cargo)) {
                // A regra municipal vale só para o município dela. Com mais de um município coberto, o eleito de outro não entra.
                if (municipal && !enteDaRegra.equals(Json.texto(c.path("registro"), "ente"))) {
                    continue;
                }
                if (assembleia && !enteDaRegra.equals(Json.texto(c, "uf"))) {
                    continue;
                }
                Perfil p = perfilDoEleito(c, ligacoes, perfilPorCpf, perfilPorPessoa, novos);
                eleitos.anotar(p, c, eleicao, cargo, inicio);
                String uf = Json.texto(c, "uf");
                // A chapa presidencial é federal e não tem UF (ADR-0072).
                boolean federal = cargo.equals("presidente") || cargo.equals("vice_presidente");
                String esfera = federal ? "federal" : (municipal ? "municipal" : "estadual");
                String ente = federal ? "BR" : (municipal ? enteDaRegra : uf);
                // Candidatura a outro cargo na eleição seguinte: o mandato acaba no prazo de renúncia (ADR-0033).
                Fase faseDoEleito = fase;
                LocalDate fimDoEleito = fim;
                if (assembleia && !ctx.hoje().isBefore(inicio)) {
                    // Depois da posse, o exercício vem da assembleia, como na Câmara (ADR-0006): o mandato que ela registra
                    // fica, e sem ele o eleito continua no arquivo, sem registro de exercício.
                    if (temMandatoDesde(p, cargo, uf, inicio)) {
                        continue;
                    }
                    faseDoEleito = new Fase("Eleito em " + eleicao + "; sem registro de exercício na "
                            + (uf.equals("DF") ? "Câmara Legislativa" : "Assembleia Legislativa"), Perfil.FORA_DE_EXERCICIO);
                }
                // A Constituição exige a renúncia do chefe do Executivo; o vice não precisa renunciar para concorrer.
                boolean chefe = cargo.equals("presidente") || cargo.equals("governador") || cargo.equals("prefeito");
                JsonNode outroCargo = chefe ? candidaturaAOutroCargo(c, eleicao + 4, candidaturas, ligacoes.chaves()) : null;
                LocalDate prazo = prazoDeRenuncia(eleicao + 4);
                if (outroCargo != null && prazo.isAfter(inicio) && prazo.isBefore(fim) && !ctx.hoje().isBefore(prazo)) {
                    fimDoEleito = prazo;
                    faseDoEleito = new Fase("Deixou o cargo para concorrer a " + Json.texto(outroCargo, "cargo").toLowerCase(Locale.ROOT)
                            + " em " + (eleicao + 4) + " (eleito em " + eleicao + "). A Constituição exige a renúncia até " + prazo
                            + " (art. 14, § 6º); o TSE não informa a data exata.", Perfil.FORA_DE_EXERCICIO);
                }
                p.papel(cargo, esfera, ente, federal ? null : uf, Json.texto(c, "partido"), faseDoEleito.situacao(),
                        faseDoEleito.prioridade(), inicio);
                ObjectNode mandato = Json.SAIDA.createObjectNode();
                mandato.put("cargo", cargo).put("esfera", esfera).put("ente", ente).put("uf", federal ? null : uf)
                        .put("inicio", inicio.toString()).put("fim", fimDoEleito.toString()).put("situacao", faseDoEleito.situacao())
                        .putNull("condicao").putNull("legislatura").put("eleicao", eleicao);
                for (String campo : List.of("texto_oficial", "fonte_id", "url_origem", "snapshot_url", "capturado_em", "contribuidor")) {
                    mandato.set(campo, regra.get(campo));
                }
                p.bloco("mandatos").add(mandato);
                usarFonte(p, "mandatos", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", regra.get("fonte_id"))
                        .<ObjectNode>set("url_origem", regra.get("url_origem")).set("capturado_em", regra.get("capturado_em")));
                if (!fimDoEleito.equals(fim)) {
                    // A candidatura do TSE é a evidência do fim antecipado: entra entre as fontes do bloco.
                    JsonNode registro = outroCargo.path("registro");
                    usarFonte(p, "mandatos", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", registro.get("fonte_id"))
                            .<ObjectNode>set("url_origem", registro.get("url_origem")).set("capturado_em", registro.get("capturado_em")));
                }
                if (esfera.equals("estadual") || esfera.equals("municipal")) {
                    for (Catalogo.Item item : catalogo.linksDaUf(ente)) {
                        if (item.validadoEm() != null) {
                            ObjectNode link = Json.SAIDA.createObjectNode().put("rotulo", item.nome()).put("url", item.urlBase())
                                    .put("fonte_id", item.id()).put("url_origem", item.urlBase())
                                    .put("capturado_em", item.validadoEm() + "T00:00:00Z");
                            if (!p.links.contains(link)) {
                                p.links.add(link);
                            }
                        }
                    }
                }
            }
        }
        return novos;
    }

    /** Vice-presidente e vice-governador entram numa passada própria, depois dos demais eleitos (ADR-0072). */
    static boolean viceDaChapa(String cargo) {
        return "vice_presidente".equals(cargo) || "vice_governador".equals(cargo);
    }

    /** Mandato do cargo na UF que começa na data indicada ou depois dela, como o que a assembleia registra depois da posse. */
    private static boolean temMandatoDesde(Perfil p, String cargo, String uf, LocalDate data) {
        for (JsonNode m : p.bloco("mandatos")) {
            String inicio = Json.texto(m, "inicio");
            if (cargo.equals(Json.texto(m, "cargo")) && uf.equals(Json.texto(m, "uf")) && inicio != null
                    && !LocalDate.parse(inicio).isBefore(data)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Deputados e senadores da eleição mais recente que a casa ainda não registra em exercício (ADR-0006).
     * A posse é o início da legislatura, segundo a Câmara (Constituição, art. 57, § 4º). Antes dela, o perfil mostra a
     * posse prevista. Depois, quem a casa ainda não registra continua no arquivo, sem registro de exercício.
     */
    private static List<Perfil> legisladoresEleitos(Contexto ctx, List<Perfil> existentes, Ligacoes ligacoes,
                                                    List<JsonNode> candidaturas, Eleitos eleitos) {
        Map<String, Tse.Chave> chaves = ligacoes.chaves();
        List<Perfil> novos = new ArrayList<>();
        Coleta.Arquivo arquivoLeg = Coleta.metadados(ctx, "camara", "legislatura.json");
        if (arquivoLeg == null) {
            return novos;
        }
        JsonNode leg = Json.ler(Coleta.caminho(ctx, arquivoLeg)).path("dados").path(0);
        int idLeg = Json.inteiro(leg, "id");
        LocalDate inicioLeg = LocalDate.parse(Json.texto(leg, "dataInicio"));
        LocalDate fimLeg = LocalDate.parse(Json.texto(leg, "dataFim"));
        int proxima = fimLeg.getYear() - 1;
        boolean haProxima = candidaturas.stream().anyMatch(c -> c.get("ano").asInt() == proxima);
        int eleicao = haProxima ? proxima : inicioLeg.getYear() - 1;
        LocalDate posse = haProxima ? fimLeg.plusDays(1) : inicioLeg;
        int legislatura = haProxima ? idLeg + 1 : idLeg;
        boolean antesDaPosse = ctx.hoje().isBefore(posse);
        ObjectNode fonte = Json.SAIDA.createObjectNode().put("fonte_id", "camara-api")
                .put("url_origem", "https://dadosabertos.camara.leg.br/api/v2/legislaturas/" + idLeg)
                .put("capturado_em", arquivoLeg.capturadoEm().toString());
        Map<String, Perfil> perfilPorCpf = perfilPorCpf(existentes, chaves);
        Map<String, Perfil> perfilPorPessoa = perfilPorPessoa(existentes, chaves);
        for (String cargo : List.of("deputado_federal", "senador")) {
            String casa = cargo.equals("deputado_federal") ? "camara" : "senado";
            String situacao = antesDaPosse ? "Eleito em " + eleicao + "; posse prevista em " + posse
                    : "Eleito em " + eleicao + "; sem registro de exercício " + (casa.equals("camara") ? "na Câmara dos Deputados" : "no Senado Federal");
            for (JsonNode c : eleitos(candidaturas, eleicao, cargo)) {
                Tse.Chave chave = chaves.get(c.get("sq").stringValue());
                Perfil existente = chave == null || chave.cpf() == null ? null : perfilPorCpf.get(chave.cpf());
                if (existente == null && pessoa(chave) != null) {
                    existente = perfilPorPessoa.get(pessoa(chave));
                }
                if (!antesDaPosse && existente != null && casa.equals(existente.fonteCli)) {
                    eleitos.anotar(existente, c, eleicao, cargo, posse);
                    continue;
                }
                Perfil p = perfilDoEleito(c, ligacoes, perfilPorCpf, perfilPorPessoa, novos);
                eleitos.anotar(p, c, eleicao, cargo, posse);
                String uf = Json.texto(c, "uf");
                p.papel(cargo, "federal", "BR", uf, Json.texto(c, "partido"), situacao,
                        antesDaPosse ? Perfil.POSSE_PREVISTA : Perfil.FORA_DE_EXERCICIO, posse);
                ObjectNode mandato = Json.SAIDA.createObjectNode();
                mandato.put("cargo", cargo).put("esfera", "federal").put("ente", "BR").put("uf", uf)
                        .put("inicio", posse.toString()).putNull("fim").put("situacao", situacao)
                        .putNull("condicao").put("legislatura", legislatura).put("eleicao", eleicao);
                mandato.setAll(fonte);
                p.bloco("mandatos").add(mandato);
                usarFonte(p, "mandatos", fonte);
            }
        }
        return novos;
    }

    /** Arquivo de blocos a mais para o perfil, lido no publish como os demais; as fontes dele entram no perfil. */
    private static void anexarBlocos(Perfil p, Path arquivo) {
        if (!Files.exists(arquivo) || p.arquivosDeBlocos.contains(arquivo)) {
            return;
        }
        JsonNode blocos = Json.ler(arquivo);
        if (blocos.path("fontes").isArray()) {
            throw new IllegalStateException(arquivo.getFileName() + ": \"fontes\" é uma lista; grave um objeto com as fontes de cada bloco");
        }
        p.arquivosDeBlocos.add(arquivo);
        for (var usadas : blocos.path("fontes").properties()) {
            List<JsonNode> lista = p.fontes.computeIfAbsent(usadas.getKey(), k -> new ArrayList<>());
            usadas.getValue().forEach(lista::add);
        }
    }

    /**
     * Candidatura da mesma pessoa a outro cargo na eleição indicada, ou null. A pessoa é a do CPF ou, sem ele, a do nome
     * civil com a data de nascimento (ADR-0003). Reeleição para o mesmo cargo não conta.
     */
    static JsonNode candidaturaAOutroCargo(JsonNode eleito, int eleicao, List<JsonNode> candidaturas, Map<String, Tse.Chave> chaves) {
        Tse.Chave chave = chaves.get(eleito.get("sq").stringValue());
        if (chave == null) {
            return null;
        }
        String cargo = Json.texto(eleito, "cargo");
        for (JsonNode c : candidaturas) {
            if (c.get("ano").asInt() != eleicao || cargo == null || cargo.equals(Json.texto(c, "cargo"))) {
                continue;
            }
            Tse.Chave outra = chaves.get(c.get("sq").stringValue());
            if (outra == null) {
                continue;
            }
            boolean mesmoCpf = chave.cpf() != null && chave.cpf().equals(outra.cpf());
            boolean mesmaPessoa = pessoa(chave) != null && pessoa(chave).equals(pessoa(outra));
            if (mesmoCpf || mesmaPessoa) {
                return c;
            }
        }
        return null;
    }

    /**
     * Prazo de renúncia do chefe do Executivo que concorre a outro cargo: seis meses antes do primeiro turno, que é no
     * primeiro domingo de outubro (CF, art. 14, § 6º, e art. 77).
     */
    static LocalDate prazoDeRenuncia(int eleicao) {
        return LocalDate.of(eleicao, 10, 1).with(java.time.temporal.TemporalAdjusters.firstInMonth(java.time.DayOfWeek.SUNDAY))
                .minusMonths(6);
    }

    /** Fase de um mandato com datas de contrib/mandatos.yaml, no intervalo [inicio, fim). */
    record Fase(String situacao, int prioridade) {
        static Fase de(LocalDate hoje, LocalDate inicio, LocalDate fim, int eleicao) {
            if (hoje.isBefore(inicio)) {
                return new Fase("Eleito em " + eleicao + "; posse prevista em " + inicio, Perfil.POSSE_PREVISTA);
            }
            if (hoje.isBefore(fim)) {
                return new Fase("Mandato vigente (eleito em " + eleicao + "), até " + fim, Perfil.EM_EXERCICIO);
            }
            return new Fase("Mandato encerrado em " + fim + " (eleito em " + eleicao + ")", Perfil.FORA_DE_EXERCICIO);
        }
    }

    private static List<JsonNode> eleitos(List<JsonNode> candidaturas, int eleicao, String cargo) {
        List<JsonNode> eleitos = new ArrayList<>();
        for (JsonNode c : candidaturas) {
            if (c.get("ano").asInt() == eleicao && c.get("eleito").asBoolean() && cargo.equals(cargoDaCandidatura(c))) {
                eleitos.add(c);
            }
        }
        return eleitos;
    }

    /** Cargo da candidatura na grafia do modelo: "VICE-GOVERNADOR" vira "vice_governador". */
    static String cargoDaCandidatura(JsonNode candidatura) {
        return Texto.normalizarNome(candidatura.get("cargo").stringValue()).toLowerCase().replace(' ', '_').replace('-', '_');
    }

    /** Perfis já montados por CPF, a chave sensível que fica só em memória (ADR-0003). */
    private static Map<String, Perfil> perfilPorCpf(List<Perfil> perfis, Map<String, Tse.Chave> chaves) {
        Map<String, Perfil> porCpf = new HashMap<>();
        for (Perfil p : perfis) {
            for (String sq : p.tse.values()) {
                Tse.Chave chave = chaves.get(sq);
                if (chave != null && chave.cpf() != null) {
                    porCpf.putIfAbsent(chave.cpf(), p);
                }
            }
        }
        return porCpf;
    }

    /** O perfil da pessoa eleita: o que já existe para o mesmo CPF, ou para o mesmo nome civil e nascimento, ou um perfil novo. */
    private static Perfil perfilDoEleito(JsonNode c, Ligacoes ligacoes, Map<String, Perfil> perfilPorCpf,
                                         Map<String, Perfil> perfilPorPessoa, List<Perfil> novos) {
        String sq = c.get("sq").stringValue();
        Tse.Chave chave = ligacoes.chaves().get(sq);
        String cpf = chave == null ? null : chave.cpf();
        String pessoa = pessoa(chave);
        Perfil p = cpf == null ? null : perfilPorCpf.get(cpf);
        if (p == null && pessoa != null) {
            p = perfilPorPessoa.get(pessoa);
        }
        if (p != null) {
            return p;
        }
        p = new Perfil();
        p.id = "tse-" + sq;
        p.chaveExterna = "tse:" + sq;
        p.fonteCli = "tse";
        p.nome = Json.texto(c, "nome_urna");
        anexarCandidaturas(p, ligacoes.daPessoa(chave, c));
        if (cpf != null) {
            perfilPorCpf.put(cpf, p);
        }
        if (pessoa != null) {
            perfilPorPessoa.put(pessoa, p);
        }
        novos.add(p);
        return p;
    }

    private static Map<String, Perfil> perfilPorPessoa(List<Perfil> perfis, Map<String, Tse.Chave> chaves) {
        Map<String, Perfil> porPessoa = new HashMap<>();
        for (Perfil p : perfis) {
            for (String sq : p.tse.values()) {
                String pessoa = pessoa(chaves.get(sq));
                if (pessoa != null) {
                    porPessoa.putIfAbsent(pessoa, p);
                }
            }
        }
        return porPessoa;
    }

    private static void usarFonte(Perfil p, String bloco, ObjectNode fonte) {
        List<JsonNode> usadas = p.fontes.computeIfAbsent(bloco, k -> new ArrayList<>());
        if (!usadas.contains(fonte)) {
            usadas.add(fonte);
        }
    }

    /**
     * Despesas pagas pela administração direta do município em cada mandato de prefeito já iniciado (ADR-0008).
     * Só o órgão da prefeitura e o evento "Valor Pago" entram no perfil.
     */
    private static void despesasDoExecutivoMunicipal(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("tcesp").resolve("despesas.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode agregados = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("prefeito")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                String ente = Json.texto(mandato, "ente");
                if (!"prefeito".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0 || ente == null) {
                    continue;
                }
                for (JsonNode a : agregados) {
                    String orgao = Json.texto(a, "orgao");
                    String primeiroDia = String.format("%04d-%02d-01", a.get("ano").asInt(), a.get("mes").asInt());
                    boolean noMandato = primeiroDia.compareTo(inicio.substring(0, 8) + "01") >= 0 && (fim == null || primeiroDia.compareTo(fim) < 0);
                    if (!ente.equals(Json.texto(a, "ente")) || !noMandato || orgao == null
                            || !orgao.toUpperCase().startsWith("PREFEITURA MUNICIPAL") || !"Valor Pago".equals(Json.texto(a, "evento"))) {
                        continue;
                    }
                    ObjectNode registro = Json.SAIDA.createObjectNode();
                    registro.put("ano", a.get("ano").asInt()).put("mes", a.get("mes").asInt()).put("categoria", orgao)
                            .set("valor", a.get("valor"));
                    registro.put("quantidade", a.get("quantidade").asInt());
                    for (String campo : List.of("fonte_id", "url_origem", "capturado_em")) {
                        registro.set(campo, a.get(campo));
                    }
                    p.bloco("despesas_executivo").add(registro);
                    usarFonte(p, "despesas_executivo", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", a.get("fonte_id"))
                            .<ObjectNode>set("url_origem", a.get("url_origem")).set("capturado_em", a.get("capturado_em")));
                }
            }
        }
    }

    /** Compromissos da agenda oficial em cada mandato presidencial já iniciado (ADR-0011). */
    private static void agendaPresidencial(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("agenda").resolve("compromissos.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode compromissos = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("presidente")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                if (!"presidente".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0) {
                    continue;
                }
                for (JsonNode c : compromissos) {
                    String data = Json.texto(c, "data");
                    if (!"BR".equals(Json.texto(c, "ente")) || data == null || data.compareTo(inicio) < 0
                            || (fim != null && data.compareTo(fim) >= 0)) {
                        continue;
                    }
                    ObjectNode registro = ((ObjectNode) c).deepCopy();
                    registro.remove("ente");
                    if (registro.get("snapshot_url") == null || registro.get("snapshot_url").isNull()) {
                        registro.remove("snapshot_url");
                    }
                    if (registro.get("participantes") == null || registro.get("participantes").isNull()) {
                        registro.remove("participantes");
                    }
                    p.bloco("agenda_oficial").add(registro);
                    usarFonte(p, "agenda_oficial", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", c.get("fonte_id"))
                            .put("url_origem", Json.texto(c, "url_origem").replaceAll("/[0-9]{4}-[0-9]{2}-[0-9]{2}$", ""))
                            .set("capturado_em", c.get("capturado_em")));
                }
            }
        }
    }

    /** Cartão de pagamento e viagens da Presidência da República em cada mandato presidencial já iniciado (ADR-0010). */
    private static void despesasDoExecutivoFederal(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("cgu").resolve("despesas.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode agregados = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("presidente")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                if (!"presidente".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0) {
                    continue;
                }
                for (JsonNode a : agregados) {
                    String primeiroDia = String.format("%04d-%02d-01", a.get("ano").asInt(), a.get("mes").asInt());
                    boolean noMandato = primeiroDia.compareTo(inicio.substring(0, 8) + "01") >= 0 && (fim == null || primeiroDia.compareTo(fim) < 0);
                    if (!"BR".equals(Json.texto(a, "ente")) || !noMandato) {
                        continue;
                    }
                    ObjectNode registro = Json.SAIDA.createObjectNode();
                    registro.put("ano", a.get("ano").asInt()).put("mes", a.get("mes").asInt()).put("categoria", Json.texto(a, "categoria"))
                            .set("valor", a.get("valor"));
                    registro.put("quantidade", a.get("quantidade").asInt());
                    for (String campo : List.of("fonte_id", "url_origem", "capturado_em")) {
                        registro.set(campo, a.get(campo));
                    }
                    p.bloco("despesas_executivo").add(registro);
                    usarFonte(p, "despesas_executivo", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", a.get("fonte_id"))
                            .<ObjectNode>set("url_origem", a.get("url_origem")).set("capturado_em", a.get("capturado_em")));
                }
            }
        }
    }

    /** Leis, leis complementares e decretos do município em cada mandato de prefeito já iniciado (ADR-0009). */
    private static void atosMunicipais(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("sapl").resolve("normas.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode normas = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("prefeito")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                String ente = Json.texto(mandato, "ente");
                if (!"prefeito".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0 || ente == null) {
                    continue;
                }
                for (JsonNode n : normas) {
                    String data = Json.texto(n, "data");
                    if (!ente.equals(Json.texto(n, "ente")) || data == null || data.compareTo(inicio) < 0
                            || (fim != null && data.compareTo(fim) >= 0)) {
                        continue;
                    }
                    ObjectNode ato = ((ObjectNode) n).deepCopy();
                    ato.remove("ente");
                    p.bloco("atos_normativos").add(ato);
                    usarFonte(p, "atos_normativos", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", n.get("fonte_id"))
                            .put("url_origem", Sapl.API + "/norma/normajuridica/").set("capturado_em", n.get("capturado_em")));
                }
            }
        }
    }

    /** Atos do Poder Executivo federal publicados em cada mandato presidencial já iniciado da pessoa. */
    private static void atos(Contexto ctx, List<Perfil> perfis) {
        Path arquivo = ctx.normalizado().resolve("executivo").resolve("atos.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode atos = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("presidente")) {
                continue;
            }
            List<JsonNode> usadas = p.fontes.computeIfAbsent("atos_normativos", k -> new ArrayList<>());
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                if (!"presidente".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0) {
                    continue;
                }
                for (JsonNode ato : atos) {
                    String data = Json.texto(ato, "data");
                    if (data != null && data.compareTo(inicio) >= 0 && (fim == null || data.compareTo(fim) < 0)) {
                        p.bloco("atos_normativos").add(ato);
                    }
                }
            }
            for (JsonNode ato : atos) {
                ObjectNode usada = Json.SAIDA.createObjectNode().put("fonte_id", "senado-api")
                        .put("url_origem", Json.texto(ato, "url_origem").replaceFirst("/legislacao/[0-9]+$", "/legislacao/lista"))
                        .put("capturado_em", Json.texto(ato, "capturado_em"));
                if (!usadas.contains(usada)) {
                    usadas.add(usada);
                }
            }
        }
    }

    /**
     * Agenda, atos e despesas do governo estadual, pelos mandatos de governador de cada perfil. Roda depois das
     * contribuições: a sucessão com fonte T0 muda quem governou em cada período (ADR-0074).
     */
    static void executivosEstaduais(Contexto ctx, List<Perfil> perfis) {
        despesasDoExecutivoEstadual(ctx, perfis);
        agendaEstadual(ctx, perfis);
        atosEstadual(ctx, perfis);
    }

    /** Fonte da CLI com agenda, atos e despesas do governo de cada UF (ADR-0014). */
    static final Map<String, String> EXECUTIVOS_ESTADUAIS = Map.ofEntries(Map.entry("SP", "executivosp"), Map.entry("MG", "executivomg"),
            Map.entry("GO", "executivogo"), Map.entry("ES", "executivoes"), Map.entry("RS", "executivors"), Map.entry("BA", "executivoba"),
            Map.entry("PE", "executivope"), Map.entry("SC", "executivosc"), Map.entry("MS", "executivoms"), Map.entry("DF", "executivodf"),
            Map.entry("AC", "executivoac"), Map.entry("PR", "executivopr"), Map.entry("SE", "executivose"),
            Map.entry("RN", "executivorn"), Map.entry("RO", "executivoro"), Map.entry("TO", "executivoto"),
            Map.entry("PI", "executivopi"));

    /**
     * Despesas do Poder Executivo estadual (ADR-0014) no perfil do governador já empossado.
     */
    private static void despesasDoExecutivoEstadual(Contexto ctx, List<Perfil> perfis) {
        for (var executivo : EXECUTIVOS_ESTADUAIS.entrySet()) {
            despesasDoExecutivoEstadual(ctx, perfis, executivo.getKey(), ctx.normalizado().resolve(executivo.getValue()).resolve("despesas.json"));
        }
    }

    private static void despesasDoExecutivoEstadual(Contexto ctx, List<Perfil> perfis, String uf, Path arquivo) {
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode agregados = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("governador")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                String ente = Json.texto(mandato, "ente");
                if (!"governador".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0 || !uf.equals(ente)) {
                    continue;
                }
                for (JsonNode a : agregados) {
                    String primeiroDia = String.format("%04d-%02d-01", a.get("ano").asInt(), a.get("mes").asInt());
                    boolean noMandato = primeiroDia.compareTo(inicio.substring(0, 8) + "01") >= 0 && (fim == null || primeiroDia.compareTo(fim) < 0);
                    if (!noMandato) {
                        continue;
                    }
                    ObjectNode registro = Json.SAIDA.createObjectNode();
                    registro.set("ano", a.get("ano"));
                    registro.set("mes", a.get("mes"));
                    registro.set("categoria", a.get("categoria"));
                    registro.set("valor", a.get("valor"));
                    registro.set("quantidade", a.get("quantidade"));
                    registro.set("fonte_id", a.get("fonte_id"));
                    registro.set("url_origem", a.get("url_origem"));
                    registro.set("capturado_em", a.get("capturado_em"));
                    p.bloco("despesas_executivo").add(registro);
                    usarFonte(p, "despesas_executivo", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", a.get("fonte_id"))
                            .<ObjectNode>set("url_origem", a.get("url_origem")).set("capturado_em", a.get("capturado_em")));
                }
            }
        }
    }

    /** Compromissos da agenda oficial em cada mandato de governador (ADR-0014). */
    private static void agendaEstadual(Contexto ctx, List<Perfil> perfis) {
        for (var executivo : EXECUTIVOS_ESTADUAIS.entrySet()) {
            agendaEstadual(ctx, perfis, executivo.getKey(), ctx.normalizado().resolve(executivo.getValue()).resolve("compromissos.json"));
        }
    }

    private static void agendaEstadual(Contexto ctx, List<Perfil> perfis, String uf, Path arquivo) {
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode compromissos = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("governador")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                String ente = Json.texto(mandato, "ente");
                if (!"governador".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0 || !uf.equals(ente)) {
                    continue;
                }
                for (JsonNode c : compromissos) {
                    String data = Json.texto(c, "data");
                    if (data == null || data.compareTo(inicio) < 0 || (fim != null && data.compareTo(fim) >= 0)) {
                        continue;
                    }
                    ObjectNode registro = ((ObjectNode) c).deepCopy();
                    registro.remove("ente");
                    if (registro.get("snapshot_url") == null || registro.get("snapshot_url").isNull()) {
                        registro.remove("snapshot_url");
                    }
                    if (registro.get("participantes") == null || registro.get("participantes").isNull()) {
                        registro.remove("participantes");
                    }
                    p.bloco("agenda_oficial").add(registro);
                    usarFonte(p, "agenda_oficial", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", c.get("fonte_id"))
                            .put("url_origem", Json.texto(c, "url_origem").replaceAll("/[0-9]{4}-[0-9]{2}-[0-9]{2}$", ""))
                            .set("capturado_em", c.get("capturado_em")));
                }
            }
        }
    }

    /** Atos normativos e decretos do Poder Executivo estadual (ADR-0014) no perfil do governador. */
    private static void atosEstadual(Contexto ctx, List<Perfil> perfis) {
        for (var executivo : EXECUTIVOS_ESTADUAIS.entrySet()) {
            atosEstadual(ctx, perfis, executivo.getKey(), ctx.normalizado().resolve(executivo.getValue()).resolve("atos.json"));
        }
    }

    private static void atosEstadual(Contexto ctx, List<Perfil> perfis, String uf, Path arquivo) {
        if (!Files.exists(arquivo)) {
            return;
        }
        JsonNode atos = Json.ler(arquivo);
        String hoje = ctx.hoje().toString();
        for (Perfil p : perfis) {
            if (!p.cargos.contains("governador")) {
                continue;
            }
            for (JsonNode mandato : p.bloco("mandatos")) {
                String inicio = Json.texto(mandato, "inicio");
                String fim = Json.texto(mandato, "fim");
                String ente = Json.texto(mandato, "ente");
                if (!"governador".equals(Json.texto(mandato, "cargo")) || inicio == null || inicio.compareTo(hoje) > 0 || !uf.equals(ente)) {
                    continue;
                }
                for (JsonNode ato : atos) {
                    String data = Json.texto(ato, "data");
                    if (data == null || data.compareTo(inicio) < 0 || (fim != null && data.compareTo(fim) >= 0)) {
                        continue;
                    }
                    ObjectNode registro = ((ObjectNode) ato).deepCopy();
                    registro.remove("ente");
                    p.bloco("atos_normativos").add(registro);
                    usarFonte(p, "atos_normativos", Json.SAIDA.createObjectNode().<ObjectNode>set("fonte_id", ato.get("fonte_id"))
                            .<ObjectNode>set("url_origem", ato.get("url_origem")).set("capturado_em", ato.get("capturado_em")));
                }
            }
        }
    }

    static Map<String, String> lerNomesCivis(Contexto ctx, String fonte) {
        Path arquivo = ctx.normalizado().resolve(fonte).resolve("nomes-civis.json");
        if (!Files.exists(arquivo)) {
            return Map.of();
        }
        try {
            Map<String, String> mapa = new HashMap<>();
            JsonNode no = Json.ler(arquivo);
            for (var entry : no.properties()) {
                mapa.put(entry.getKey(), entry.getValue().stringValue());
            }
            return mapa;
        } catch (Exception e) {
            return Map.of();
        }
    }
}
