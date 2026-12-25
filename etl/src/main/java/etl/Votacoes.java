package etl;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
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
 * Votações nominais pelo lado da votação (ADR-0143): junta os votos que os perfis publicam e grava um arquivo por votação,
 * uma lista por casa e ano e o índice das casas. Nada é pedido à fonte, e cada voto é o mesmo registro do perfil.
 */
final class Votacoes {

    /** O texto do voto em comissão da ALESP é de cada deputado ("Favorável ao voto do relator") e não descreve a votação. */
    private static final Set<String> TEXTO_DE_CADA_VOTO = Set.of("alesp-comissoes-votacoes");
    /** Casas em que a UF muda de pessoa para pessoa, com o cargo de quem vota nelas. */
    private static final Map<String, String> CARGO_POR_CASA_FEDERAL = Map.of("camara", "deputado_federal", "senado", "senador");
    private static final List<String> ORDEM_DAS_ESFERAS = List.of("federal", "estadual", "municipal");
    static final String VAZIO_NA_FONTE = "(vazio na fonte)";
    /** No perfil vão os primeiros autores e o total: há proposta de emenda com 182, e ela se repetiria em 513 perfis. */
    private static final int AUTORES_NO_PERFIL = 3;
    /**
     * Nome que identifica a matéria na casa: "PROJETO DE LEI 319/2022". O da emenda não serve, porque "EMENDA DE PLENÁRIO
     * 1/2025" é o de emendas a projetos diferentes. Sem o tipo ("10/2023"), também não.
     */
    private static final Pattern NOME_DE_MATERIA = Pattern.compile("(?!(?:sub)?emenda|substitutivo)\\p{L}.*\\d/\\d{4}",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private record Pessoa(String id, String nome, String ordem) {
    }

    private record Voto(Pessoa pessoa, String uf, String partido, String voto, String texto, String url) {
    }

    private record Orientacao(String orientacao, String bancada) {
    }

    private static final class Votacao {
        String id;
        String fonteId;
        /** Instante do primeiro voto: a Câmara e o SAPL datam cada voto. */
        String inicio;
        String orgao;
        String proposicao;
        String descricao;
        String orientacaoGoverno;
        String capturadoEm;
        final Map<String, Orientacao> orientacoes = new TreeMap<>();
        final List<Voto> votos = new ArrayList<>();
    }

    private final Contexto ctx;
    /** Casa, depois id da votação. */
    private final Map<String, Map<String, Votacao>> casas = new TreeMap<>();
    /** O que a fonte diz de cada votação, por casa e id. */
    private final Map<String, Map<String, JsonNode>> dados = new HashMap<>();
    /** Votações nominais de cada matéria que a fonte identifica, por casa e id da matéria. */
    private final Map<String, Map<String, Integer>> porMateria = new HashMap<>();
    private final Falas falas = new Falas();
    /** Pessoa de cada perfil, para nomear quem falou. */
    private final Map<String, Pessoa> porPerfil = new HashMap<>();
    /** Pessoa de cada identificador de casa ("camara:204554"), para ligar o autor ao perfil. */
    private final Map<String, Pessoa> pessoas = new HashMap<>();
    /** Voto, partido, UF e endereço se repetem em mais de um milhão de registros: fica uma cópia de cada texto. */
    private final Map<String, String> textos = new HashMap<>();

    Votacoes(Contexto ctx) {
        this.ctx = ctx;
    }

    /** Casa da votação: o começo do fonte_id, até o hífen. O site usa a mesma regra (votacoes.ts). */
    static String casa(String fonteId) {
        int hifen = fonteId.indexOf('-');
        return hifen < 0 ? fonteId : fonteId.substring(0, hifen);
    }

    /**
     * Nome do arquivo da votação, sem maiúscula nem caractere que precise de escape em URL: na ALESC há ids que só diferem na
     * caixa, e há disco que não a distingue. O site usa a mesma regra (votacoes.ts).
     */
    static String arquivo(String id) {
        StringBuilder nome = new StringBuilder();
        for (char c : id.toCharArray()) {
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '.' || c == '-') {
                nome.append(c);
            } else if (c >= 'A' && c <= 'Z') {
                nome.append('~').append(Character.toLowerCase(c));
            } else {
                nome.append("~~").append(String.format("%04x", (int) c));
            }
        }
        return nome.toString();
    }

    private static Pessoa pessoa(Publicador.Perfil perfil) {
        return new Pessoa(perfil.id, perfil.nome, Texto.normalizarNome(perfil.nome));
    }

    /** Guarda quem é cada perfil nas casas. Vem antes da publicação deles: o voto recente de um cita o autor que é outro. */
    void identificar(List<Publicador.Perfil> perfis) {
        for (Publicador.Perfil perfil : perfis) {
            perfil.ids.forEach((casa, id) -> pessoas.put(casa + ":" + id, pessoa(perfil)));
        }
    }

    /** Guarda os votos de um perfil. Os do perfil que não for publicado ficam fora em {@link #gravar}. */
    void ler(Publicador.Perfil perfil, List<JsonNode> mandatos, List<JsonNode> votos) {
        Pessoa pessoa = pessoa(perfil);
        for (JsonNode v : votos) {
            String fonteId = Json.texto(v, "fonte_id");
            String casa = casa(fonteId);
            Votacao votacao = casas.computeIfAbsent(casa, k -> new HashMap<>()).computeIfAbsent(Json.texto(v, "votacao_id"), id -> {
                Votacao nova = new Votacao();
                nova.id = id;
                nova.fonteId = unico(fonteId);
                return nova;
            });
            String data = Json.texto(v, "data");
            String descricao = Json.texto(v, "descricao");
            boolean textoDoVoto = TEXTO_DE_CADA_VOTO.contains(fonteId);
            String capturadoEm = Json.texto(v, "capturado_em");
            if (votacao.inicio == null || data.compareTo(votacao.inicio) < 0) {
                votacao.inicio = data;
            }
            // Entre as cópias do mesmo cabeçalho, vale a mais nova: há fonte com uma página por pessoa, lida em dias diferentes.
            if (votacao.capturadoEm == null || capturadoEm.compareTo(votacao.capturadoEm) > 0) {
                votacao.capturadoEm = capturadoEm;
                votacao.orgao = unico(Json.texto(v, "orgao"));
                votacao.proposicao = unico(Json.texto(v, "proposicao"));
                votacao.descricao = textoDoVoto ? null : unico(descricao);
            }
            String partido = unico(Json.texto(v, "partido_na_data"));
            String orientacao = Json.texto(v, "orientacao_partido");
            if (partido != null && orientacao != null) {
                votacao.orientacoes.putIfAbsent(partido, new Orientacao(unico(orientacao), unico(Json.texto(v, "orientacao_partido_bancada"))));
            }
            if (votacao.orientacaoGoverno == null) {
                votacao.orientacaoGoverno = unico(Json.texto(v, "orientacao_governo"));
            }
            String cargo = CARGO_POR_CASA_FEDERAL.get(casa);
            votacao.votos.add(new Voto(pessoa, cargo == null ? null : unico(uf(mandatos, cargo, data, perfil.uf)), partido,
                    unico(Json.texto(v, "voto")), textoDoVoto ? unico(descricao) : null, unico(Json.texto(v, "url_origem"))));
        }
    }

    /** Guarda os discursos de um perfil que citam uma matéria (ADR-0189). */
    void lerFalas(Publicador.Perfil perfil, List<JsonNode> discursos) {
        porPerfil.put(perfil.id, pessoa(perfil));
        falas.ler(perfil.id, discursos);
    }

    /** UF do mandato que cobre a data. Quem trocou de estado entre mandatos vota pelo da época. */
    static String uf(List<JsonNode> mandatos, String cargo, String data, String ufDoPerfil) {
        String dia = data.substring(0, 10);
        for (JsonNode m : mandatos) {
            String inicio = Json.texto(m, "inicio");
            String fim = Json.texto(m, "fim");
            if (cargo.equals(Json.texto(m, "cargo")) && (inicio == null || inicio.compareTo(dia) <= 0) && (fim == null || fim.compareTo(dia) >= 0)
                    && Json.texto(m, "uf") != null) {
                return Json.texto(m, "uf");
            }
        }
        return ufDoPerfil;
    }

    private String unico(String texto) {
        return texto == null ? null : textos.computeIfAbsent(texto, t -> t);
    }

    /** Grava as votações, as listas e o índice em {@code pasta}. Devolve o que o schema recusou. */
    List<Meta.Rejeitado> gravar(Path pasta, Set<String> publicados, Catalogo catalogo) {
        List<Meta.Rejeitado> rejeitados = new ArrayList<>();
        List<ObjectNode> casasDoIndice = new ArrayList<>();
        int total = 0;
        for (var casa : casas.entrySet()) {
            String fonteId = casa.getValue().values().iterator().next().fonteId;
            Catalogo.Item fonte = catalogo.item(fonteId);
            if (fonte == null) {
                rejeitados.add(new Meta.Rejeitado("votacoes/" + casa.getKey(), "fonte " + fonteId + " fora de contrib/fontes.yaml"));
                continue;
            }
            Map<Integer, List<Votacao>> porAno = new TreeMap<>(Comparator.reverseOrder());
            for (Votacao v : casa.getValue().values()) {
                v.votos.removeIf(voto -> !publicados.contains(voto.pessoa().id()));
                if (!v.votos.isEmpty()) {
                    v.votos.sort(Comparator.comparing((Voto voto) -> voto.pessoa().ordem()).thenComparing(voto -> voto.pessoa().id()));
                    porAno.computeIfAbsent(Integer.valueOf(v.inicio.substring(0, 4)), k -> new ArrayList<>()).add(v);
                }
            }
            ArrayNode anos = Json.SAIDA.createArrayNode();
            int daCasa = 0;
            int ementas = 0;
            int comTema = 0;
            int comObjeto = 0;
            Map<String, Integer> daMateria = new HashMap<>();
            porAno.values().forEach(votacoes -> votacoes.forEach(v -> daMateria.merge(materia(casa.getKey(), v), 1, Integer::sum)));
            for (var ano : porAno.entrySet()) {
                ano.getValue().sort(Comparator.comparing((Votacao v) -> v.inicio).thenComparing(v -> v.id).reversed());
                ObjectNode lista = Json.SAIDA.createObjectNode().put("casa", casa.getKey()).put("ano", ano.getKey())
                        .put("gerado_em", ctx.agora().toString());
                ArrayNode itens = lista.putArray("votacoes");
                for (Votacao v : ano.getValue()) {
                    String caminho = casa.getKey() + "/" + arquivo(v.id) + ".json.gz";
                    ObjectNode porVoto = porVoto(v);
                    ObjectNode documento = documento(casa.getKey(), v, porVoto, daMateria.get(materia(casa.getKey(), v)), publicados);
                    if (gravarValidado("votacao", pasta, caminho, documento, rejeitados)) {
                        ObjectNode item = comMateria(cabecalho(v), casa.getKey(), v.id, Integer.MAX_VALUE);
                        JsonNode idDaMateria = documento.path("materia").path("id_fonte");
                        if (idDaMateria.isString()) {
                            item.set("materia_id", idDaMateria);
                        }
                        itens.add(item.put("total", v.votos.size()).put("caminho", "votacoes/" + caminho).set("por_voto", porVoto));
                        ementas += item.get("ementa").isNull() ? 0 : 1;
                        comTema += item.has("temas") ? 1 : 0;
                        comObjeto += item.has("objeto") ? 1 : 0;
                    }
                }
                String caminho = casa.getKey() + "-" + ano.getKey() + ".json.gz";
                if (!itens.isEmpty() && gravarValidado("votacoes", pasta, caminho, lista, rejeitados)) {
                    anos.addObject().put("ano", ano.getKey()).put("caminho", "votacoes/" + caminho).put("total", itens.size());
                    daCasa += itens.size();
                }
            }
            if (!anos.isEmpty()) {
                casasDoIndice.add(Json.SAIDA.createObjectNode().put("casa", casa.getKey()).put("nome", fonte.orgao())
                        .put("esfera", fonte.esfera()).put("ente", fonte.ente()).put("total", daCasa).put("ementas", ementas).put("temas", comTema)
                        .put("objetos", comObjeto).set("anos", anos));
                total += daCasa;
            }
        }
        casasDoIndice.sort(Comparator.comparing((ObjectNode c) -> ORDEM_DAS_ESFERAS.indexOf(Json.texto(c, "esfera")))
                .thenComparing(c -> Texto.normalizarNome(Json.texto(c, "nome"))));
        ObjectNode indice = Json.SAIDA.createObjectNode().put("gerado_em", ctx.agora().toString()).put("total", total);
        ArrayNode lista = indice.putArray("casas");
        casasDoIndice.forEach(lista::add);
        List<String> erros = ctx.validador().validar("votacoes_indice", indice);
        if (!erros.isEmpty()) {
            throw new IllegalStateException("índice de votações inválido: " + String.join("; ", erros));
        }
        Json.gravar(pasta.resolve("index.json"), indice);
        System.out.println("publish: " + total + " votações nominais de " + casasDoIndice.size() + " casas");
        return rejeitados;
    }

    /**
     * As bancadas (ADR-0146), a matéria (ADR-0150), os temas (ADR-0154) e a autoria (ADR-0155) de cada votação, nas casas em
     * que a fonte os publica.
     */
    private Map<String, JsonNode> dados(String casa) {
        return dados.computeIfAbsent(casa, k -> {
            Map<String, JsonNode> porVotacao = new HashMap<>();
            Path arquivo = ctx.normalizado().resolve(casa).resolve("votacoes.json");
            if (Files.exists(arquivo)) {
                Json.ler(arquivo).forEach(o -> porVotacao.put(Json.texto(o, "votacao_id"), o));
            }
            return porVotacao;
        });
    }

    private JsonNode dados(String casa, String votacaoId) {
        return dados(casa).getOrDefault(votacaoId, Json.SAIDA.missingNode());
    }

    /**
     * Chave da matéria da votação na casa: o id da fonte ou, sem ele, o nome (ADR-0155). Sem nenhum dos dois, a votação fica
     * sozinha, com a chave dela mesma.
     */
    private String materia(String casa, Votacao v) {
        String id = Json.texto(dados(casa, v.id).path("materia"), "id_fonte");
        if (id != null) {
            return id;
        }
        return v.proposicao != null && NOME_DE_MATERIA.matcher(v.proposicao).matches() ? v.proposicao : "votacao:" + v.id;
    }

    /** As proposições de um perfil, com a contagem de votações nominais naquelas que a casa votou. */
    List<JsonNode> comVotacoes(List<JsonNode> proposicoes) {
        List<JsonNode> saida = new ArrayList<>(proposicoes.size());
        for (JsonNode p : proposicoes) {
            String casa = casa(Json.texto(p, "fonte_id"));
            int votacoes = porMateria.computeIfAbsent(casa, k -> {
                Map<String, Integer> contagem = new HashMap<>();
                for (JsonNode daVotacao : dados(k).values()) {
                    String id = Json.texto(daVotacao.path("materia"), "id_fonte");
                    if (id != null) {
                        contagem.merge(id, 1, Integer::sum);
                    }
                }
                return contagem;
            }).getOrDefault(Json.texto(p, "id_fonte"), 0);
            saida.add(votacoes == 0 ? p : ((ObjectNode) p.deepCopy()).put("votacoes", votacoes));
        }
        return saida;
    }

    /** Cópia do voto com o que se sabe da matéria, para os votos recentes do perfil. Nos arquivos anuais isso pesaria demais. */
    ObjectNode comMateria(JsonNode voto) {
        return comMateria((ObjectNode) voto.deepCopy(), casa(Json.texto(voto, "fonte_id")), Json.texto(voto, "votacao_id"), AUTORES_NO_PERFIL);
    }

    /** O objeto, os temas e os autores só entram quando há: a maior parte das casas não os publica. */
    private ObjectNode comMateria(ObjectNode destino, String casa, String votacaoId, int limiteDeAutores) {
        JsonNode daVotacao = dados(casa, votacaoId);
        String objeto = objeto(destino, casa, daVotacao.path("materia"));
        if (objeto != null) {
            destino.put("objeto", objeto);
        }
        destino.put("ementa", Json.texto(daVotacao.path("materia"), "ementa"));
        semRepetirAEmenta(destino, daVotacao.path("materia"));
        JsonNode temas = daVotacao.path("temas").path("nomes");
        if (!temas.isEmpty()) {
            destino.set("temas", temas);
        }
        ArrayNode autores = autores(daVotacao.path("autoria"), Set.of());
        if (!autores.isEmpty()) {
            ArrayNode nomes = destino.putArray("autores");
            for (int i = 0; i < Math.min(limiteDeAutores, autores.size()); i++) {
                nomes.add(Json.texto(autores.get(i), "nome"));
            }
            if (autores.size() > limiteDeAutores) {
                destino.put("autores_total", autores.size());
            }
        }
        return destino;
    }

    /** O que foi votado (ADR-0182). Lê a descrição da fonte: vem antes de {@link #semRepetirAEmenta}, que pode tirá-la. */
    private static String objeto(ObjectNode votacao, String casa, JsonNode materia) {
        return ObjetoDaVotacao.de(casa, Json.texto(votacao, "orgao"), Json.texto(votacao, "proposicao"), Json.texto(votacao, "descricao"),
                Json.texto(materia, "ementa"));
    }

    /**
     * Há casa em que a descrição da votação é a própria ementa, às vezes cortada no fim ou com outra pontuação. Com a ementa
     * no campo dela, o texto não sai duas vezes.
     */
    private static void semRepetirAEmenta(ObjectNode votacao, JsonNode materia) {
        String descricao = Json.texto(votacao, "descricao");
        String ementa = Json.texto(materia, "ementa");
        if (descricao != null && ementa != null && Json.texto(votacao, "proposicao") != null
                && soLetrasENumeros(ementa).startsWith(soLetrasENumeros(descricao))) {
            votacao.putNull("descricao");
        }
    }

    private static String soLetrasENumeros(String texto) {
        return texto.replaceAll("[^\\p{L}\\p{N}]+", "").toLowerCase(Locale.ROOT);
    }

    /** Autores com o nome do perfil, quando a pessoa tem um. O id do perfil só sai se ele foi publicado. */
    private ArrayNode autores(JsonNode autoria, Set<String> publicados) {
        ArrayNode autores = Json.SAIDA.createArrayNode();
        Set<String> vistos = new HashSet<>();
        for (JsonNode a : autoria.path("autores")) {
            Pessoa pessoa = a.hasNonNull("pessoa") ? pessoas.get(Json.texto(a, "pessoa")) : null;
            if (pessoa == null) {
                autores.addObject().put("nome", Json.texto(a, "nome"));
            } else if (vistos.add(pessoa.id())) {
                ObjectNode autor = autores.addObject().put("nome", pessoa.nome());
                if (publicados.contains(pessoa.id())) {
                    autor.put("politico_id", pessoa.id());
                }
            }
        }
        return autores;
    }

    private JsonNode autoria(JsonNode autoria, Set<String> publicados) {
        if (!autoria.isObject()) {
            return Json.SAIDA.nullNode();
        }
        ObjectNode saida = (ObjectNode) autoria.deepCopy();
        saida.set("autores", autores(autoria, publicados));
        return saida;
    }

    private boolean gravarValidado(String schema, Path pasta, String caminho, ObjectNode documento, List<Meta.Rejeitado> rejeitados) {
        List<String> erros = ctx.validador().validar(schema, documento);
        if (erros.isEmpty()) {
            Json.gravarGz(pasta.resolve(caminho), documento);
            return true;
        }
        String motivo = "schema: " + String.join("; ", erros.subList(0, Math.min(3, erros.size())));
        System.err.println("publish: rejeitado: votacoes/" + caminho + ": " + motivo);
        rejeitados.add(new Meta.Rejeitado("votacoes/" + caminho, motivo));
        return false;
    }

    private static ObjectNode cabecalho(Votacao v) {
        return Json.SAIDA.createObjectNode().put("id", v.id).put("data", v.inicio.substring(0, 10)).put("orgao", v.orgao)
                .put("proposicao", v.proposicao).put("descricao", v.descricao);
    }

    private static ObjectNode porVoto(Votacao v) {
        Map<String, Integer> contagem = new TreeMap<>();
        for (Voto voto : v.votos) {
            contagem.merge(voto.voto() == null ? VAZIO_NA_FONTE : voto.voto(), 1, Integer::sum);
        }
        ObjectNode porVoto = Json.SAIDA.createObjectNode();
        contagem.forEach(porVoto::put);
        return porVoto;
    }

    private ObjectNode documento(String casa, Votacao v, ObjectNode porVoto, int votacoesDaMateria, Set<String> publicados) {
        JsonNode dados = dados(casa, v.id);
        // Quando a fonte tem uma página por pessoa, o endereço vai em cada voto.
        String url = v.votos.getFirst().url();
        boolean umaUrl = v.votos.stream().allMatch(voto -> url.equals(voto.url()));
        ObjectNode doc = cabecalho(v).put("casa", casa);
        doc.put("objeto", objeto(doc, casa, dados.path("materia")));
        doc.set("materia", dados.path("materia").isObject() ? dados.get("materia") : Json.SAIDA.nullNode());
        semRepetirAEmenta(doc, doc.get("materia"));
        doc.set("temas", dados.path("temas").isObject() ? dados.get("temas") : Json.SAIDA.nullNode());
        doc.set("autoria", autoria(dados.path("autoria"), publicados));
        doc.put("votacoes_da_materia", votacoesDaMateria);
        doc.put("orientacao_governo", v.orientacaoGoverno);
        ArrayNode orientacoes = doc.putArray("orientacoes");
        v.orientacoes.forEach((partido, o) -> orientacoes.addObject().put("partido", partido).put("orientacao", o.orientacao())
                .put("bancada", o.bancada()));
        doc.set("bancadas", dados.path("bancadas").isArray() ? dados.get("bancadas") : Json.SAIDA.createArrayNode());
        doc.set("por_voto", porVoto);
        doc.put("total", v.votos.size());
        ArrayNode votos = doc.putArray("votos");
        for (Voto voto : v.votos) {
            ObjectNode no = votos.addObject().put("politico_id", voto.pessoa().id()).put("nome", voto.pessoa().nome());
            if (voto.uf() != null) {
                no.put("uf", voto.uf());
            }
            no.put("partido", voto.partido()).put("voto", voto.voto());
            if (voto.texto() != null) {
                no.put("texto", voto.texto());
            }
            if (!umaUrl) {
                no.put("url_origem", voto.url());
            }
        }
        falasDaVotacao(doc, casa, v, publicados);
        return doc.put("fonte_id", v.fonteId).put("url_origem", umaUrl ? url : null).put("capturado_em", v.capturadoEm)
                .put("gerado_em", ctx.agora().toString());
    }

    /** Quem falou sobre a matéria no dia, com o voto de cada um nesta votação, em ordem alfabética (ADR-0189). */
    private void falasDaVotacao(ObjectNode doc, String casa, Votacao v, Set<String> publicados) {
        List<Falas.Fala> doDia = falas.daVotacao(casa, v.inicio.substring(0, 10), v.proposicao).stream()
                .filter(f -> publicados.contains(f.politicoId()))
                .sorted(Comparator.comparing((Falas.Fala f) -> porPerfil.get(f.politicoId()).ordem()).thenComparing(Falas.Fala::politicoId)
                        .thenComparing(Falas.Fala::data))
                .toList();
        if (doDia.isEmpty()) {
            return;
        }
        Map<String, Voto> votoDe = new HashMap<>();
        v.votos.forEach(voto -> votoDe.put(voto.pessoa().id(), voto));
        ArrayNode lista = doc.putArray("falas");
        for (Falas.Fala f : doDia) {
            Voto voto = votoDe.get(f.politicoId());
            lista.addObject().put("politico_id", f.politicoId()).put("nome", porPerfil.get(f.politicoId()).nome())
                    .put("partido", voto == null ? null : voto.partido()).put("voto", voto == null ? null : voto.voto()).put("data", f.data())
                    .put("tipo", f.tipo()).put("resumo", f.resumo()).put("transcricao_url", f.transcricaoUrl()).put("url_origem", f.urlOrigem());
        }
    }
}
