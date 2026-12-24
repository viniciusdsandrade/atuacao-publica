package etl;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Emendas individuais pelo lado de quem recebeu (ADR-0159): por lugar, que é um município ou o governo de um estado, e por
 * autor, com os recebedores de cada emenda. Nada é pedido à fonte.
 */
final class Emendas {

    /**
     * Quem recebeu, pela natureza jurídica do CNPJ. Só os três primeiros dizem o lugar: a sede da empresa que vendeu não é onde o
     * dinheiro foi aplicado, e o órgão federal atende o país.
     */
    enum Recebedor { GOVERNO_MUNICIPAL, GOVERNO_ESTADUAL, ENTIDADE, OUTRO }

    private static final Set<String> NATUREZAS_DE_ENTIDADE = Set.of("Associação Privada", "Fundação Privada", "Organização Religiosa",
            "Organização Social (OS)", "Serviço Social Autônomo", "Entidade Sindical",
            "Consórcio Público de Direito Público (Associação Pública)", "Consórcio Público de Direito Privado");
    /** Banco do Brasil. Até 2024, a fonte registrava em nome dele o repasse aos fundos de saúde, sem dizer o município. */
    private static final String RAIZ_DO_BANCO = "00000000";
    /** Até este orçamento, o apoio é o ofício que o Congresso recebe para a continuidade da execução (ADR-0186). */
    private static final int ULTIMO_ANO_DE_CONTINUIDADE = 2023;
    private static final Pattern CODIGO = Pattern.compile("[0-9]{12}");
    private static final Pattern NAO_ALFANUMERICO = Pattern.compile("[^a-z0-9]+");
    private static final Set<String> MINUSCULAS_NO_NOME = Set.of("da", "das", "de", "do", "dos", "e", "del", "no");
    private static final Set<String> ROMANOS = Set.of("II", "IX", "XII");
    /**
     * Municípios que a fonte chama por outro nome, com o nome da lista do IBGE conferida em 2026-12-22. Sem isto, quem procura
     * "Embu das Artes" não acha "EMBU".
     */
    private static final Map<String, String> NOMES_NO_IBGE = Map.ofEntries(
            Map.entry("BA MUQUÉM DE SÃO FRANCISCO", "Muquém do São Francisco"),
            Map.entry("BA SANTA TERESINHA", "Santa Terezinha"),
            Map.entry("CE ITAPAGÉ", "Itapajé"),
            Map.entry("MA GOVERNADOR EDISON LOBÃO", "Ribeirãozinho do Maranhão"),
            Map.entry("MG BARÃO DE MONTE ALTO", "Barão do Monte Alto"),
            Map.entry("MG BRASÓPOLIS", "Brazópolis"),
            Map.entry("MG DONA EUSÉBIA", "Dona Euzébia"),
            Map.entry("MG SÃO THOMÉ DAS LETRAS", "São Tomé das Letras"),
            Map.entry("MT POXORÉO", "Poxoréu"),
            Map.entry("MT SANTO ANTÔNIO DO LEVERGER", "Santo Antônio de Leverger"),
            Map.entry("PA ELDORADO DOS CARAJÁS", "Eldorado do Carajás"),
            Map.entry("PA SANTA ISABEL DO PARÁ", "Santa Izabel do Pará"),
            Map.entry("PB SERIDÓ", "São Vicente do Seridó"),
            Map.entry("PE IGUARACI", "Iguaracy"),
            Map.entry("RJ TRAJANO DE MORAIS", "Trajano de Moraes"),
            Map.entry("RN ARÊS", "Arez"),
            Map.entry("RN AUGUSTO SEVERO", "Campo Grande"),
            Map.entry("RN AÇU", "Assú"),
            Map.entry("RN PRESIDENTE JUSCELINO", "Serra Caiada"),
            Map.entry("RR SÃO LUIZ", "São Luiz do Anauá"),
            Map.entry("RS SANTANA DO LIVRAMENTO", "Sant'Ana do Livramento"),
            Map.entry("SE AMPARO DE SÃO FRANCISCO", "Amparo do São Francisco"),
            Map.entry("SE GRACHO CARDOSO", "Graccho Cardoso"),
            Map.entry("SP EMBU", "Embu das Artes"),
            Map.entry("SP FLORÍNIA", "Florínea"),
            Map.entry("SP SÃO LUÍS DO PARAITINGA", "São Luiz do Paraitinga"),
            Map.entry("TO FORTALEZA DO TABOCÃO", "Tabocão"));

    /** Nome de cada bancada estadual pelo código na fonte, que escreve sem acento. A ordem dos códigos é a das siglas. */
    private static final List<String> BANCADAS = List.of("do Acre", "de Alagoas", "do Amazonas", "do Amapá", "da Bahia", "do Ceará",
            "do Distrito Federal", "do Espírito Santo", "de Goiás", "do Maranhão", "de Mato Grosso", "de Mato Grosso do Sul", "de Minas Gerais",
            "do Pará", "da Paraíba", "do Paraná", "de Pernambuco", "do Piauí", "do Rio de Janeiro", "do Rio Grande do Norte",
            "do Rio Grande do Sul", "de Rondônia", "de Roraima", "de São Paulo", "de Santa Catarina", "de Sergipe", "do Tocantins");
    private static final int PRIMEIRO_CODIGO_DE_BANCADA = 7102;

    static boolean deBancada(JsonNode linha) {
        String tipo = Json.texto(linha, "tipo");
        return tipo != null && tipo.startsWith(etl.fontes.Cgu.TIPO_BANCADA);
    }

    /** "Bancada de São Paulo", ou null quando o código não é de bancada conhecida. */
    static String nomeDaBancada(String codigo) {
        if (codigo == null || !codigo.matches("\\d{4}")) {
            return null;
        }
        int i = Integer.parseInt(codigo) - PRIMEIRO_CODIGO_DE_BANCADA;
        return i >= 0 && i < BANCADAS.size() ? "Bancada " + BANCADAS.get(i) : null;
    }

    /** Um município ou, sem nome, o governo do estado. */
    private static final class Lugar {
        final String uf;
        final String nome;
        /** Só quando difere do nome na lista do IBGE. */
        final String nomeNaFonte;
        final List<ObjectNode> pagamentos = new ArrayList<>();
        final Set<String> emendas = new HashSet<>();
        final Set<String> autores = new HashSet<>();
        /** Pagamentos de emendas de bancada estadual, à parte das individuais (ADR-0187). */
        final List<ObjectNode> bancada = new ArrayList<>();
        /** Empenhos de emendas de comissão e de relator (ADR-0186). */
        final List<ObjectNode> apoiadas = new ArrayList<>();

        Lugar(String uf, String nome, String nomeNaFonte) {
            this.uf = uf;
            this.nome = nome;
            this.nomeNaFonte = nomeNaFonte;
        }
    }

    /** Quanto do dinheiro de um orçamento a fonte deixa ligar a um lugar. */
    private static final class Cobertura {
        BigDecimal pago = BigDecimal.ZERO;
        BigDecimal recebido = BigDecimal.ZERO;
        BigDecimal comLugar = BigDecimal.ZERO;
        BigDecimal peloBanco = BigDecimal.ZERO;
    }

    private final Contexto ctx;
    /** Perfil de cada autor, pelo código dele na fonte. */
    private final Map<String, String> politicos = new HashMap<>();
    /** Perfil de cada apoiador, pela chave dele no arquivo dos apoios. */
    private final Map<String, String> apoiadores = new HashMap<>();
    /** Um nó por orçamento, com os empenhos apoiados. Lido no primeiro uso. */
    private List<JsonNode> apoios;
    /** Empenhos de cada apoiador, pela chave dele. */
    private final Map<String, List<JsonNode>> empenhosDoApoiador = new HashMap<>();
    private final Map<String, Lugar> lugares = new TreeMap<>();
    private final Map<Integer, Cobertura> anos = new TreeMap<>(Comparator.reverseOrder());
    private final List<Meta.Rejeitado> rejeitados = new ArrayList<>();

    Emendas(Contexto ctx) {
        this.ctx = ctx;
    }

    /** Guarda de quem são as emendas que o perfil publica. */
    void ler(String politicoId, List<JsonNode> emendas) {
        for (JsonNode e : emendas) {
            politicos.put(autor(Json.texto(e, "codigo")), politicoId);
        }
    }

    /** O código do apoiador na fonte ou, sem ele, o nome. */
    static String chaveDoApoiador(JsonNode apoiador) {
        String codigo = Json.texto(apoiador, "codigo");
        return codigo == null ? Texto.normalizarNome(Json.texto(apoiador, "nome")) : codigo;
    }

    private List<JsonNode> apoios() {
        if (apoios == null) {
            apoios = new ArrayList<>();
            Path arquivo = ctx.normalizado().resolve("cgu").resolve("apoios.json");
            if (Files.exists(arquivo)) {
                Json.ler(arquivo).forEach(apoios::add);
            }
            for (JsonNode ano : apoios) {
                for (JsonNode e : ano.get("empenhos")) {
                    for (JsonNode a : e.get("apoiadores")) {
                        empenhosDoApoiador.computeIfAbsent(chaveDoApoiador(a), k -> new ArrayList<>()).add(e);
                    }
                }
            }
        }
        return apoios;
    }

    /**
     * Quantos empenhos de emendas de comissão e de relator a pessoa apoiou, para o perfil. Contam à parte o apoio retirado e o
     * dos orçamentos até 2023, que é para a continuidade da execução e foi informado anos depois, também por quem não tinha
     * mandato na época. Guarda de quem são as chaves. Devolve null para quem não apoiou nenhum.
     */
    ObjectNode apoios(String politicoId, Set<String> chaves) {
        apoios();
        chaves.forEach(chave -> apoiadores.put(chave, politicoId));
        // Quem foi deputado e senador tem dois códigos, e o mesmo empenho conta uma vez.
        Set<JsonNode> empenhos = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        chaves.forEach(chave -> empenhos.addAll(empenhosDoApoiador.getOrDefault(chave, List.of())));
        if (empenhos.isEmpty()) {
            return null;
        }
        int paraContinuar = 0;
        int depois = 0;
        for (JsonNode e : empenhos) {
            boolean dePe = e.get("apoiadores").valueStream()
                    .anyMatch(a -> !a.get("retirado").asBoolean() && chaves.contains(chaveDoApoiador(a)));
            if (dePe && e.get("ano").asInt() <= ULTIMO_ANO_DE_CONTINUIDADE) {
                paraContinuar++;
            } else if (dePe) {
                depois++;
            }
        }
        return Json.SAIDA.createObjectNode().put("desde_2024", depois).put("ate_2023", paraContinuar)
                .put("retirados", empenhos.size() - depois - paraContinuar);
    }

    /** O código da emenda é o ano do orçamento, o código do autor e o número dela, com quatro algarismos cada. */
    static String autor(String codigoDaEmenda) {
        return codigoDaEmenda != null && CODIGO.matcher(codigoDaEmenda).matches() ? codigoDaEmenda.substring(4, 8) : null;
    }

    /** Grava os autores, os lugares e o índice em {@code pasta}. Devolve o que o schema ou a guarda recusou. */
    List<Meta.Rejeitado> gravar(Path pasta, Set<String> publicados) {
        Path normalizado = ctx.normalizado().resolve("cgu");
        if (!Files.exists(normalizado.resolve("recebedores.json"))) {
            return rejeitados;
        }
        Map<String, JsonNode> autores = new TreeMap<>();
        Json.ler(normalizado.resolve("emendas.json")).forEach(a -> autores.put(Json.texto(a, "codigo"), a));
        JsonNode origem = autores.values().iterator().next().get("emendas").get(0);
        Map<String, JsonNode> semRecebedor = new TreeMap<>(autores);
        Json.paraCada(normalizado.resolve("recebedores.json"), "autores", r -> {
            JsonNode autor = semRecebedor.remove(Json.texto(r, "codigo"));
            if (autor != null) {
                gravarAutor(pasta, autor, r.get("emendas"), publicados);
            }
        });
        semRecebedor.values().forEach(autor -> gravarAutor(pasta, autor, Json.SAIDA.createArrayNode(), publicados));
        gravarApoios(pasta, publicados);
        gravarColetivas(pasta, origem);
        gravarLugares(pasta, origem);
        return rejeitados;
    }

    private void gravarAutor(Path pasta, JsonNode autor, JsonNode recebedores, Set<String> publicados) {
        String codigo = Json.texto(autor, "codigo");
        String dono = politicos.get(codigo);
        String politicoId = dono != null && publicados.contains(dono) ? dono : null;
        boolean bancada = deBancada(autor.get("emendas").get(0));
        String nome = bancada && nomeDaBancada(codigo) != null ? nomeDaBancada(codigo) : Texto.capitalizarNome(nomePrincipal(autor));
        Map<String, JsonNode> recebedoresPorEmenda = new HashMap<>();
        recebedores.forEach(r -> recebedoresPorEmenda.put(Json.texto(r, "codigo"), r));

        ObjectNode doc = origem(Json.SAIDA.createObjectNode().put("autor", codigo).put("politico_id", politicoId).put("nome", nome),
                autor.get("emendas").get(0));
        ArrayNode emendas = doc.putArray("emendas");
        // A mesma emenda pode ter mais de uma linha na fonte, uma por ação do orçamento.
        Map<String, List<JsonNode>> linhas = new TreeMap<>(Comparator.reverseOrder());
        for (JsonNode e : autor.get("emendas")) {
            if (codigo.equals(autor(Json.texto(e, "codigo")))) {
                linhas.computeIfAbsent(Json.texto(e, "codigo"), k -> new ArrayList<>()).add(e);
            }
        }
        for (var item : linhas.entrySet()) {
            JsonNode primeira = item.getValue().getFirst();
            ObjectNode emenda = emendas.addObject().put("codigo", item.getKey()).put("ano", primeira.get("ano").asInt())
                    .put("numero", Json.texto(primeira, "numero")).put("autor_na_fonte", Json.texto(primeira, "autor_na_fonte"));
            // A cobertura da busca é das emendas individuais.
            Cobertura cobertura = bancada ? new Cobertura() : anos.computeIfAbsent(primeira.get("ano").asInt(), k -> new Cobertura());
            ArrayNode partes = emenda.putArray("partes");
            for (JsonNode linha : item.getValue()) {
                ObjectNode parte = partes.addObject();
                for (String campo : List.of("tipo", "localidade", "funcao", "subfuncao", "programa", "acao")) {
                    parte.put(campo, Json.texto(linha, campo));
                }
                for (String campo : Publicador.VALORES_DE_EMENDA) {
                    parte.set(campo, linha.get(campo));
                }
                cobertura.pago = cobertura.pago.add(valor(linha, "valor_pago")).add(valor(linha, "restos_pagos"));
            }
            quemRecebeu(emenda, item.getValue(), recebedoresPorEmenda.get(item.getKey()), politicoId, politicoId == null ? nome : null, cobertura);
        }
        gravar(pasta, "autores/" + codigo, "emendas_autor", doc);
    }

    private void quemRecebeu(ObjectNode emenda, List<JsonNode> linhas, JsonNode dados, String politicoId, String autor, Cobertura cobertura) {
        ArrayNode recebedores = emenda.putArray("recebedores");
        if (dados == null) {
            return;
        }
        for (JsonNode r : dados.get("recebedores")) {
            BigDecimal valor = r.get("valor").decimalValue();
            cobertura.recebido = cobertura.recebido.add(valor);
            String cnpj = Json.texto(r, "cnpj");
            if (cnpj != null && cnpj.startsWith(RAIZ_DO_BANCO)) {
                cobertura.peloBanco = cobertura.peloBanco.add(valor);
            }
            Recebedor quem = recebedor(Json.texto(r, "natureza"));
            String id = lugar(quem, Json.texto(r, "uf"), Json.texto(r, "municipio"));
            recebedores.addObject().put("cnpj", cnpj).put("nome", Json.texto(r, "nome")).put("natureza", Json.texto(r, "natureza"))
                    .put("municipio", nomeDoMunicipio(Json.texto(r, "uf"), Json.texto(r, "municipio"))).put("uf", Json.texto(r, "uf")).put("lugar", id)
                    .put("valor", valor).put("ultimo_pagamento", Json.texto(r, "ultimo_pagamento"));
            if (id != null) {
                cobertura.comLugar = cobertura.comLugar.add(valor);
                Lugar lugar = lugares.get(id);
                String codigo = Json.texto(emenda, "codigo");
                boolean bancada = deBancada(linhas.getFirst());
                if (!bancada) {
                    lugar.emendas.add(codigo);
                    // Quem foi deputado e senador tem dois códigos e conta uma vez.
                    lugar.autores.add(politicoId == null ? autor(codigo) : politicoId);
                }
                (bancada ? lugar.bancada : lugar.pagamentos).add(Json.SAIDA.createObjectNode().put("codigo", codigo).put("ano", emenda.get("ano").asInt())
                        .put("politico_id", politicoId).put("autor", autor).put("tipo", Json.texto(r, "tipo"))
                        .put("funcao", funcao(linhas, Json.texto(r, "tipo"))).put("recebedor_cnpj", cnpj)
                        .put("recebedor_nome", Json.texto(r, "nome")).put("entidade", quem == Recebedor.ENTIDADE).put("valor", valor)
                        .put("ultimo_pagamento", Json.texto(r, "ultimo_pagamento")));
            }
        }
        BigDecimal dasPessoas = dados.get("valor_das_pessoas").decimalValue();
        BigDecimal semCnpj = dados.get("valor_sem_cnpj").decimalValue();
        cobertura.recebido = cobertura.recebido.add(dasPessoas).add(semCnpj);
        if (dados.get("pessoas").asInt() > 0) {
            emenda.putObject("pessoas").put("quantidade", dados.get("pessoas").asInt()).put("valor", dasPessoas);
        }
        if (semCnpj.signum() != 0) {
            emenda.put("sem_cnpj", semCnpj);
        }
    }

    /** Um arquivo por pessoa, com os empenhos que ela apoiou, e os mesmos empenhos no lugar de quem recebeu (ADR-0186). */
    private void gravarApoios(Path pasta, Set<String> publicados) {
        Map<String, List<ObjectNode>> porPessoa = new TreeMap<>();
        for (JsonNode ano : apoios()) {
            for (JsonNode e : ano.get("empenhos")) {
                Recebedor quem = recebedor(Json.texto(e, "natureza"));
                String lugar = lugar(quem, Json.texto(e, "uf"), Json.texto(e, "municipio"));
                ObjectNode doc = Json.SAIDA.createObjectNode();
                for (String campo : List.of("empenho", "codigo", "ano", "tipo", "autor", "orgao", "acao")) {
                    doc.set(campo, e.get(campo));
                }
                doc.set("recebedor_cnpj", e.get("cnpj"));
                doc.set("recebedor_nome", e.get("nome"));
                doc.put("lugar", lugar).put("entidade", quem == Recebedor.ENTIDADE);
                for (String campo : List.of("empenhado", "cancelado", "pago")) {
                    doc.set(campo, e.get(campo));
                }
                // Quem foi deputado e senador tem dois códigos e aparece uma vez.
                Map<String, ObjectNode> quemApoiou = new LinkedHashMap<>();
                for (JsonNode a : e.get("apoiadores")) {
                    String id = apoiadores.get(chaveDoApoiador(a));
                    String politicoId = id != null && publicados.contains(id) ? id : null;
                    String nome = politicoId == null ? Texto.capitalizarNome(Json.texto(a, "nome")) : null;
                    ObjectNode apoio = Json.SAIDA.createObjectNode().put("politico_id", politicoId).put("nome", nome)
                            .put("informado_em", Json.texto(a, "informado_em")).put("retirado", a.get("retirado").asBoolean());
                    quemApoiou.merge(politicoId == null ? nome : politicoId, apoio, (x, y) -> x.get("retirado").asBoolean() ? y : x);
                }
                ArrayNode lista = doc.putArray("apoiadores");
                quemApoiou.values().forEach(lista::add);
                quemApoiou.values().stream().map(a -> Json.texto(a, "politico_id")).filter(java.util.Objects::nonNull)
                        .forEach(id -> porPessoa.computeIfAbsent(id, k -> new ArrayList<>()).add(doc));
                if (lugar != null) {
                    lugares.get(lugar).apoiadas.add(doc);
                }
            }
        }
        for (var item : porPessoa.entrySet()) {
            ObjectNode doc = Json.SAIDA.createObjectNode().put("politico_id", item.getKey()).put("gerado_em", ctx.agora().toString());
            doc.set("fontes", fontesDosApoios(item.getValue()));
            ArrayNode empenhos = doc.putArray("empenhos");
            item.getValue().stream().sorted(ORDEM_DOS_EMPENHOS).forEach(empenhos::add);
            gravar(pasta, "apoios/" + item.getKey(), "emendas_apoios", doc);
        }
    }

    private static final Comparator<ObjectNode> ORDEM_DOS_EMPENHOS = Comparator.comparing((ObjectNode e) -> e.get("ano").asInt()).reversed()
            .thenComparing(e -> Json.texto(e, "codigo")).thenComparing(e -> Json.texto(e, "empenho"));

    /** O arquivo da fonte é um por orçamento. */
    private ArrayNode fontesDosApoios(List<ObjectNode> empenhos) {
        Set<Integer> usados = new HashSet<>();
        empenhos.forEach(e -> usados.add(e.get("ano").asInt()));
        ArrayNode fontes = Json.SAIDA.createArrayNode();
        for (JsonNode ano : apoios().reversed()) {
            if (usados.contains(ano.get("ano").asInt())) {
                ObjectNode fonte = fontes.addObject().put("ano", ano.get("ano").asInt());
                for (String campo : List.of("fonte_id", "url_origem", "capturado_em")) {
                    fonte.set(campo, ano.get(campo));
                }
            }
        }
        return fontes;
    }

    /** Totais das emendas de bancada, de comissão e de relator por autor e orçamento (ADR-0187). */
    private void gravarColetivas(Path pasta, JsonNode origem) {
        Path arquivo = ctx.normalizado().resolve("cgu").resolve("coletivas.json");
        if (!Files.exists(arquivo)) {
            return;
        }
        ObjectNode doc = origem(Json.SAIDA.createObjectNode(), origem);
        ArrayNode linhas = doc.putArray("linhas");
        for (JsonNode c : Json.ler(arquivo)) {
            String codigo = Json.texto(c, "codigo");
            String nome = "bancada".equals(Json.texto(c, "tipo")) && nomeDaBancada(codigo) != null ? nomeDaBancada(codigo) : Json.texto(c, "nome");
            ObjectNode linha = linhas.addObject().put("tipo", Json.texto(c, "tipo")).put("codigo", codigo).put("nome", nome)
                    .put("ano", c.get("ano").asInt()).put("emendas", c.get("emendas").asInt());
            for (String campo : List.of("empenhado", "pago", "restos_pagos")) {
                linha.set(campo, c.get(campo));
            }
        }
        if (!linhas.isEmpty()) {
            gravar(pasta, "coletivas", "emendas_coletivas", doc);
        }
    }

    static Recebedor recebedor(String natureza) {
        if (natureza == null) {
            return Recebedor.OUTRO;
        }
        if (natureza.equals("Município") || natureza.contains("Municipal")) {
            return Recebedor.GOVERNO_MUNICIPAL;
        }
        if (natureza.equals("Estado ou Distrito Federal") || natureza.contains("Estadual")) {
            return Recebedor.GOVERNO_ESTADUAL;
        }
        return NATUREZAS_DE_ENTIDADE.contains(natureza) ? Recebedor.ENTIDADE : Recebedor.OUTRO;
    }

    /** Id do lugar, já registrado em {@link #lugares}, ou null quando o recebedor não diz para onde o dinheiro foi. */
    private String lugar(Recebedor quem, String uf, String municipio) {
        boolean estadual = quem == Recebedor.GOVERNO_ESTADUAL;
        if (quem == Recebedor.OUTRO || uf == null || municipio == null && !estadual) {
            return null;
        }
        if (estadual) {
            String id = uf.toLowerCase(Locale.ROOT);
            lugares.computeIfAbsent(id, k -> new Lugar(uf, null, null));
            return id;
        }
        String nome = nomeDoMunicipio(uf, municipio);
        String id = idDoMunicipio(uf, nome);
        lugares.computeIfAbsent(id, k -> new Lugar(uf, nome, NOMES_NO_IBGE.containsKey(uf + " " + municipio) ? comMaiusculas(municipio) : null));
        return id;
    }

    /** "SP" e "Santa Bárbara d'Oeste" viram "sp-santa-barbara-d-oeste". */
    static String idDoMunicipio(String uf, String municipio) {
        return NAO_ALFANUMERICO.matcher((uf + " " + Texto.normalizarNome(municipio)).toLowerCase(Locale.ROOT)).replaceAll("-");
    }

    /** Nome no IBGE quando a fonte usa outro. No resto, a grafia da fonte. */
    static String nomeDoMunicipio(String uf, String nome) {
        return nome == null ? null : NOMES_NO_IBGE.getOrDefault(uf + " " + nome, comMaiusculas(nome));
    }

    /** "SANTA BÁRBARA D'OESTE" vira "Santa Bárbara d'Oeste". */
    private static String comMaiusculas(String nome) {
        String[] palavras = Texto.capitalizarNome(nome).split(" ");
        for (int i = 1; i < palavras.length; i++) {
            String minuscula = palavras[i].toLowerCase(Locale.ROOT);
            if (ROMANOS.contains(palavras[i].toUpperCase(Locale.ROOT))) {
                palavras[i] = palavras[i].toUpperCase(Locale.ROOT);
            } else if (MINUSCULAS_NO_NOME.contains(minuscula)) {
                palavras[i] = minuscula;
            }
        }
        return String.join(" ", palavras).replaceAll("(?<=[ -])D'", "d'");
    }

    private static String funcao(List<JsonNode> linhas, String tipo) {
        Set<String> funcoes = new LinkedHashSet<>();
        for (JsonNode linha : linhas) {
            if (tipo.equals(Json.texto(linha, "tipo")) && linha.hasNonNull("funcao")) {
                funcoes.add(Json.texto(linha, "funcao"));
            }
        }
        return funcoes.isEmpty() ? null : String.join(", ", funcoes);
    }

    /** O nome mais frequente: é o único que nenhuma emenda repete em autor_na_fonte. */
    private static String nomePrincipal(JsonNode autor) {
        Set<String> outros = new HashSet<>();
        autor.get("emendas").forEach(e -> outros.add(Json.texto(e, "autor_na_fonte")));
        for (JsonNode nome : autor.get("nomes")) {
            if (!outros.contains(nome.stringValue())) {
                return nome.stringValue();
            }
        }
        return null;
    }

    private static BigDecimal valor(JsonNode linha, String campo) {
        return linha.hasNonNull(campo) ? linha.get(campo).decimalValue() : BigDecimal.ZERO;
    }

    private void gravarLugares(Path pasta, JsonNode origem) {
        List<ObjectNode> indice = new ArrayList<>();
        for (var item : lugares.entrySet()) {
            Lugar lugar = item.getValue();
            ObjectNode doc = origem(cabecalho(item.getKey(), lugar), origem);
            lugar.pagamentos.sort(Comparator.comparing((ObjectNode p) -> Json.texto(p, "codigo")).reversed());
            ArrayNode pagamentos = doc.putArray("pagamentos");
            lugar.pagamentos.forEach(pagamentos::add);
            if (!lugar.bancada.isEmpty()) {
                lugar.bancada.sort(Comparator.comparing((ObjectNode p) -> Json.texto(p, "codigo")).reversed());
                ArrayNode bancada = doc.putArray("bancada");
                lugar.bancada.forEach(bancada::add);
            }
            if (!lugar.apoiadas.isEmpty()) {
                doc.set("fontes_dos_apoios", fontesDosApoios(lugar.apoiadas));
                ArrayNode apoiadas = doc.putArray("apoiadas");
                lugar.apoiadas.stream().sorted(ORDEM_DOS_EMPENHOS).forEach(apoiadas::add);
            }
            if (gravar(pasta, "lugares/" + item.getKey(), "emendas_lugar", doc)) {
                ObjectNode entrada = cabecalho(item.getKey(), lugar).put("emendas", lugar.emendas.size()).put("autores", lugar.autores.size());
                if (!lugar.bancada.isEmpty()) {
                    entrada.put("bancada", (int) lugar.bancada.stream().map(p -> Json.texto(p, "codigo")).distinct().count());
                }
                indice.add(lugar.apoiadas.isEmpty() ? entrada : entrada.put("apoiadas", lugar.apoiadas.size()));
            }
        }
        ObjectNode doc = origem(Json.SAIDA.createObjectNode().put("total", indice.size()), origem);
        ArrayNode porAno = doc.putArray("anos");
        anos.forEach((ano, c) -> porAno.addObject().put("ano", ano).put("pago", c.pago).put("recebido", c.recebido)
                .put("com_lugar", c.comLugar).put("pelo_banco", c.peloBanco));
        // O governo do estado vem antes dos municípios. O site mostra a busca nesta ordem.
        indice.sort(Comparator.comparing((ObjectNode l) -> Texto.normalizarNome(Json.texto(l, "municipio")), Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(l -> Json.texto(l, "uf")));
        ArrayNode lista = doc.putArray("lugares");
        indice.forEach(lista::add);
        List<String> erros = ctx.validador().validar("emendas_indice", doc);
        if (!erros.isEmpty()) {
            throw new IllegalStateException("índice de emendas inválido: " + String.join("; ", erros.subList(0, Math.min(3, erros.size()))));
        }
        Json.gravarGz(pasta.resolve("index.json.gz"), doc);
        System.out.println("publish: emendas de " + anos.size() + " orçamentos em " + indice.size() + " lugares");
    }

    private static ObjectNode cabecalho(String id, Lugar lugar) {
        ObjectNode doc = Json.SAIDA.createObjectNode().put("id", id).put("uf", lugar.uf).put("municipio", lugar.nome);
        return lugar.nomeNaFonte == null ? doc : doc.put("nome_na_fonte", lugar.nomeNaFonte);
    }

    /** Um arquivo só da fonte dá todos os registros: a proveniência vai uma vez por documento. */
    private ObjectNode origem(ObjectNode doc, JsonNode registro) {
        doc.put("gerado_em", ctx.agora().toString());
        for (String campo : List.of("fonte_id", "url_origem", "capturado_em")) {
            doc.set(campo, registro.get(campo));
        }
        return doc;
    }

    private boolean gravar(Path pasta, String nome, String schema, ObjectNode doc) {
        List<String> erros = new ArrayList<>(ctx.validador().validar(schema, doc));
        erros.addAll(Guarda.violacoes(doc));
        if (erros.isEmpty()) {
            Json.gravarGz(pasta.resolve(nome + ".json.gz"), doc);
            return true;
        }
        System.err.println("publish: rejeitado: emendas/" + nome + ": " + String.join("; ", erros));
        rejeitados.add(new Meta.Rejeitado("emendas/" + nome + ".json.gz", String.join("; ", erros.subList(0, Math.min(3, erros.size())))));
        return false;
    }
}
