package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Pessoas, partidos e votações sintéticos. */
class VotacoesTest {

    @TempDir
    Path tmp;
    private Contexto ctx;
    private Catalogo catalogo;
    private Votacoes votacoes;

    @BeforeEach
    void preparar() {
        Path raiz = Contexto.acharRaiz(Path.of("").toAbsolutePath());
        ctx = new Contexto(raiz, tmp, null, new Validador(raiz.resolve("schemas")), Instant.parse("2026-11-06T03:10:00Z"), null);
        catalogo = Catalogo.carregar(ctx);
        votacoes = new Votacoes(ctx);
    }

    @Test
    void nomeDoArquivoDistingueACaixaSemUsarMaiuscula() {
        // A ALESC tem 5qgL2 e 5QgL2. O site calcula o mesmo nome (web/src/app/votacoes.test.ts).
        assertEquals("2543010-17", Votacoes.arquivo("2543010-17"));
        assertEquals("5qg~l2", Votacoes.arquivo("5qgL2"));
        assertEquals("5~qg~l2", Votacoes.arquivo("5QgL2"));
        assertEquals("plenario-~a~~005fb~~003d", Votacoes.arquivo("plenario-A_b="));
        assertEquals("campinas", Votacoes.casa("campinas-camara-sapl"));
    }

    @Test
    void juntaOsVotosDosPerfisDaMesmaVotacao() {
        votacoes.ler(perfil("cam-2", "Bruno", "SP"), List.of(), List.of(
                voto("10-1", "2026-06-10T14:46:15", "Sim", "MDB", "Sim", "camara-arquivos", "https://exemplo.invalid/10-1")));
        votacoes.ler(perfil("cam-1", "Ana", "SP"), List.of(), List.of(
                voto("10-1", "2026-06-10T14:41:00", "Não", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1"),
                voto("11-1", "2025-02-01T10:00:00", null, "PL", null, "camara-arquivos", "https://exemplo.invalid/11-1")));
        votacoes.ler(perfil("cam-3", "Carla", "RJ"), List.of(), List.of(
                voto("10-1", "2026-06-10T14:40:00", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1")));

        Json.gravar(ctx.normalizado().resolve("camara/votacoes.json"), List.of(new Registros.DadosDaVotacao("10-1",
                List.of(new Registros.Bancada("Oposição", null, null), new Registros.Bancada("Bl MdbPp...", "Sim", List.of("MDB", "PP"))),
                Registros.Materia.de("10", "Institui o Programa Exemplo.\r\n NOVA EMENTA: Cria o Programa &quot;Exemplo&quot;. Contato: exemplo@exemplo.invalid",
                        new Registros.Prov("camara-api", "https://exemplo.invalid/materia/10", Instant.parse("2026-10-29T03:00:00Z"))),
                new Registros.Temas(List.of("Educação", "Saúde"),
                        new Registros.Prov("camara-arquivos", "https://exemplo.invalid/materia/10/temas", Instant.parse("2026-10-30T03:00:00Z"))), null)));

        // O perfil recusado pelo schema (cam-3) não entra em votação nenhuma.
        assertEquals(List.of(), votacoes.gravar(tmp, Set.of("cam-1", "cam-2"), catalogo));

        JsonNode votacao = Json.ler(tmp.resolve("camara/10-1.json.gz"));
        assertEquals("2026-06-10", votacao.get("data").stringValue());
        assertEquals("{\"Não\":1,\"Sim\":1}", votacao.get("por_voto").toString());
        assertEquals("[{\"partido\":\"MDB\",\"orientacao\":\"Sim\",\"bancada\":\"Bancada MDB\"}]", votacao.get("orientacoes").toString());
        assertEquals("[{\"bancada\":\"Oposição\",\"orientacao\":null},"
                + "{\"bancada\":\"Bl MdbPp...\",\"orientacao\":\"Sim\",\"partidos\":[\"MDB\",\"PP\"]}]", votacao.get("bancadas").toString());
        assertEquals("[{\"politico_id\":\"cam-1\",\"nome\":\"Ana\",\"uf\":\"SP\",\"partido\":\"PL\",\"voto\":\"Não\"},"
                + "{\"politico_id\":\"cam-2\",\"nome\":\"Bruno\",\"uf\":\"SP\",\"partido\":\"MDB\",\"voto\":\"Sim\"}]", votacao.get("votos").toString());
        assertEquals("https://exemplo.invalid/10-1", votacao.get("url_origem").stringValue());
        assertEquals("{\"id_fonte\":\"10\",\"ementa\":\"Institui o Programa Exemplo. NOVA EMENTA: Cria o Programa \\\"Exemplo\\\". Contato:\",\"fonte_id\":\"camara-api\","
                + "\"url_origem\":\"https://exemplo.invalid/materia/10\",\"capturado_em\":\"2026-10-29T03:00:00Z\"}", votacao.get("materia").toString());
        assertEquals("{\"nomes\":[\"Educação\",\"Saúde\"],\"fonte_id\":\"camara-arquivos\",\"url_origem\":\"https://exemplo.invalid/materia/10/temas\","
                + "\"capturado_em\":\"2026-10-30T03:00:00Z\"}", votacao.get("temas").toString());
        JsonNode de2026 = Json.ler(tmp.resolve("camara-2026.json.gz")).get("votacoes").get(0);
        assertEquals("Institui o Programa Exemplo. NOVA EMENTA: Cria o Programa \"Exemplo\". Contato:", de2026.get("ementa").stringValue());
        assertEquals("[\"Educação\",\"Saúde\"]", de2026.get("temas").toString());

        JsonNode camara = Json.ler(tmp.resolve("index.json")).get("casas").get(0);
        assertEquals("Câmara dos Deputados", camara.get("nome").stringValue());
        assertEquals(2, camara.get("total").asInt());
        assertEquals(1, camara.get("ementas").asInt());
        assertEquals(1, camara.get("temas").asInt());
        assertEquals(2026, camara.get("anos").get(0).get("ano").asInt());
        JsonNode de2025 = Json.ler(tmp.resolve("camara-2025.json.gz")).get("votacoes").get(0);
        assertEquals("{\"(vazio na fonte)\":1}", de2025.get("por_voto").toString());
        assertTrue(Json.ler(tmp.resolve("camara/11-1.json.gz")).get("bancadas").isEmpty());
        assertTrue(Json.ler(tmp.resolve("camara/11-1.json.gz")).get("materia").isNull());
        assertTrue(Json.ler(tmp.resolve("camara/11-1.json.gz")).get("temas").isNull());
        assertTrue(de2025.get("ementa").isNull());
        assertFalse(de2025.has("temas"), "votação sem tema na fonte não leva o campo na lista");
        assertEquals("votacoes/camara/11-1.json.gz", de2025.get("caminho").stringValue());
    }

    @Test
    void falaDoDiaSobreAMateriaLevaOVotoDeQuemFalouEmOrdemAlfabetica() {
        ObjectNode sim = (ObjectNode) voto("10-1", "2026-06-10T14:00:00", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1");
        sim.put("proposicao", "REQ 9/2026 => PL 1/2026");
        votacoes.ler(perfil("cam-2", "Bruno", "SP"), List.of(), List.of(sim));
        JsonNode discurso = Json.SAIDA.createObjectNode().put("fonte_id", "camara-api").put("data", "2026-06-10T13:00").put("tipo", "DISCUSSÃO")
                .put("resumo", "Sobre o PL 1/2026.").put("url_origem", "https://exemplo.invalid/discursos");
        votacoes.lerFalas(perfil("cam-2", "Bruno", "SP"), List.of(discurso));
        votacoes.lerFalas(perfil("cam-1", "Ana", "SP"), List.of(discurso));
        votacoes.lerFalas(perfil("cam-3", "Carla", "RJ"), List.of(discurso));

        assertEquals(List.of(), votacoes.gravar(tmp, Set.of("cam-1", "cam-2"), catalogo));

        JsonNode falas = Json.ler(tmp.resolve("camara/10-1.json.gz")).get("falas");
        assertEquals(List.of("Ana", "Bruno"), falas.valueStream().map(f -> f.get("nome").stringValue()).toList(), "o perfil recusado fica fora");
        assertTrue(falas.get(0).get("voto").isNull(), "quem falou e não votou");
        assertEquals("Sim", falas.get(1).get("voto").stringValue());
    }

    @Test
    void votoRecenteDoPerfilLevaAEmentaEOsTemasENaoMudaORegistro() {
        Registros.Prov prov = new Registros.Prov("camara-api", "https://exemplo.invalid/materia/10", Instant.EPOCH);
        Json.gravar(ctx.normalizado().resolve("camara/votacoes.json"), List.of(new Registros.DadosDaVotacao("10-1", List.of(),
                Registros.Materia.de("10", "Institui o Programa Exemplo.", prov), new Registros.Temas(List.of("Educação"), prov),
                Registros.Autoria.de(List.of(new Registros.Autor("Poder Executivo", null)), 0, prov))));
        JsonNode voto = voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1");

        assertEquals("Institui o Programa Exemplo.", votacoes.comMateria(voto).get("ementa").stringValue());
        assertEquals("[\"Educação\"]", votacoes.comMateria(voto).get("temas").toString());
        assertEquals("[\"Poder Executivo\"]", votacoes.comMateria(voto).get("autores").toString());
        assertFalse(voto.has("ementa") || voto.has("temas") || voto.has("autores"), "o mesmo registro vai também no arquivo do ano");
        // A mesma votação em outra casa é outra votação.
        JsonNode doSenado = voto("10-1", "2026-06-10", "Sim", "PL", null, "senado-api", "https://exemplo.invalid/10-1");
        assertTrue(votacoes.comMateria(doSenado).get("ementa").isNull());
        assertFalse(votacoes.comMateria(doSenado).has("temas") || votacoes.comMateria(doSenado).has("autores"));
    }

    @Test
    void descricaoQueEAEmentaNaoSaiDuasVezes() {
        Registros.Prov prov = new Registros.Prov("camara-api", "https://exemplo.invalid/materia/10", Instant.EPOCH);
        JsonNode voto = voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1");
        String descricao = Json.texto(voto, "descricao");
        Json.gravar(ctx.normalizado().resolve("camara/votacoes.json"), List.of(new Registros.DadosDaVotacao("10-1", Registros.Materia.de("10", descricao + " até o fim.", prov), null)));

        assertTrue(votacoes.comMateria(voto).get("descricao").isNull());
        assertEquals(descricao + " até o fim.", votacoes.comMateria(voto).get("ementa").stringValue());
        assertEquals(descricao, Json.texto(voto, "descricao"), "o registro do ano, que não leva a ementa, segue com o texto");
    }

    @Test
    void oQueFoiVotadoSaiDaDescricaoNaVotacaoNaListaENoVotoRecente() {
        JsonNode requerimento = votoDescrito("10-1", "2026-06-10", "Aprovado o Requerimento de Urgência (Art. 155 do RICD).");
        votacoes.ler(perfil("cam-1", "Ana", "SP"), List.of(), List.of(requerimento,
                votoDescrito("10-2", "2026-06-11", "Aprovado o Projeto de Lei nº 1, de 2026. Sim: 300; não: 90."), votoDescrito("10-3", "2026-06-12", "Aprovado.")));

        assertEquals(List.of(), votacoes.gravar(tmp, Set.of("cam-1"), catalogo));

        assertEquals("requerimento", Json.ler(tmp.resolve("camara/10-1.json.gz")).get("objeto").stringValue());
        assertEquals("texto", Json.ler(tmp.resolve("camara/10-2.json.gz")).get("objeto").stringValue());
        assertTrue(Json.ler(tmp.resolve("camara/10-3.json.gz")).get("objeto").isNull());
        JsonNode daLista = Json.ler(tmp.resolve("camara-2026.json.gz")).get("votacoes");
        assertFalse(daLista.get(0).has("objeto"), "a descrição não diz o que foi votado");
        assertEquals("texto", daLista.get(1).get("objeto").stringValue());
        assertEquals(2, Json.ler(tmp.resolve("index.json")).get("casas").get(0).get("objetos").asInt());
        assertEquals("requerimento", votacoes.comMateria(requerimento).get("objeto").stringValue());
        assertFalse(requerimento.has("objeto"), "o mesmo registro vai também no arquivo do ano");
    }

    private static JsonNode votoDescrito(String votacao, String data, String descricao) {
        return ((tools.jackson.databind.node.ObjectNode) voto(votacao, data, "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/" + votacao))
                .put("orgao", "PLEN").put("descricao", descricao);
    }

    @Test
    void autorComPerfilLevaAoPerfilPublicado() {
        List<Publicador.Perfil> perfis = List.of(perfil("cam-1", "Ana", "SP"), perfil("cam-3", "Carla", "RJ"));
        perfis.getFirst().ids.put("camara", "1");
        perfis.getLast().ids.put("camara", "3");
        votacoes.identificar(perfis);
        votacoes.ler(perfis.getFirst(), List.of(), List.of(
                voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1")));
        Registros.Prov prov = new Registros.Prov("camara-arquivos", "https://exemplo.invalid/materia/10", Instant.parse("2026-10-29T03:00:00Z"));
        Registros.Autoria autoria = Registros.Autoria.de(List.of(new Registros.Autor("ANA DE TAL", "camara:1"),
                new Registros.Autor("Carla", "camara:3"), new Registros.Autor("Poder Executivo", null), new Registros.Autor("Bruno", "camara:2")), 171, prov);
        Json.gravar(ctx.normalizado().resolve("camara/votacoes.json"), List.of(new Registros.DadosDaVotacao("10-1", null, autoria)));

        // Carla (cam-3) foi recusada pelo schema, e Bruno não tem perfil: os dois ficam só com o nome.
        assertEquals(List.of(), votacoes.gravar(tmp, Set.of("cam-1"), catalogo));

        assertEquals("{\"autores\":[{\"nome\":\"Ana\",\"politico_id\":\"cam-1\"},{\"nome\":\"Carla\"},{\"nome\":\"Poder Executivo\"},{\"nome\":\"Bruno\"}],"
                + "\"apoiadores\":171,\"fonte_id\":\"camara-arquivos\",\"url_origem\":\"https://exemplo.invalid/materia/10\","
                + "\"capturado_em\":\"2026-10-29T03:00:00Z\"}", Json.ler(tmp.resolve("camara/10-1.json.gz")).get("autoria").toString());
        JsonNode daLista = Json.ler(tmp.resolve("camara-2026.json.gz")).get("votacoes").get(0);
        assertEquals("[\"Ana\",\"Carla\",\"Poder Executivo\",\"Bruno\"]", daLista.get("autores").toString(), "a busca da lista acha qualquer autor");
        JsonNode noPerfil = votacoes.comMateria(voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1"));
        assertEquals("[\"Ana\",\"Carla\",\"Poder Executivo\"]", noPerfil.get("autores").toString());
        assertEquals(4, noPerfil.get("autores_total").asInt());
    }

    @Test
    void votacoesDaMesmaMateriaContamPeloIdOuPeloNome() {
        Registros.Prov prov = new Registros.Prov("camara-api", "https://exemplo.invalid/materia", Instant.EPOCH);
        Json.gravar(ctx.normalizado().resolve("camara/votacoes.json"), List.of(
                new Registros.DadosDaVotacao("10-1", Registros.Materia.de("10", "Uma ementa.", prov), null),
                new Registros.DadosDaVotacao("10-2", Registros.Materia.de("10", "Uma ementa.", prov), null),
                new Registros.DadosDaVotacao("11-1", Registros.Materia.de("11", "Outra matéria de mesmo nome.", prov), null)));
        votacoes.ler(perfil("cam-1", "Ana", "SP"), List.of(), List.of(
                voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/a"),
                voto("10-2", "2025-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/b"),
                voto("11-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/c")));
        votacoes.ler(perfil("alrs-1", "Bruno", "RS"), List.of(), List.of(
                votoEm("PL 1/2026", "1"), votoEm("PL 1/2026", "2"),
                votoEm("Emenda de Plenário 1/2026", "3"), votoEm("EMENDA DE PLENÁRIO 1/2026", "4"), votoEm("10/2026", "5"), votoEm("10/2026", "6")));

        assertEquals(List.of(), votacoes.gravar(tmp, Set.of("cam-1", "alrs-1"), catalogo));

        assertEquals(List.of(2, 2, 1), List.of("camara/10-1", "camara/10-2", "camara/11-1").stream().map(this::votacoesDaMateria).toList(),
                "a contagem é de todos os anos");
        assertEquals("10", Json.ler(tmp.resolve("camara-2025.json.gz")).get("votacoes").get(0).get("materia_id").stringValue());
        assertEquals(List.of(2, 2, 1, 1, 1, 1), List.of("1", "2", "3", "4", "5", "6").stream().map(id -> votacoesDaMateria("alrs/" + id)).toList(),
                "emenda e número sem o tipo não dizem qual é a matéria");

        List<JsonNode> proposicoes = votacoes.comVotacoes(List.of(proposicao("10", "camara-arquivos"), proposicao("12", "camara-arquivos"),
                proposicao("10", "senado-api")));
        assertEquals(2, proposicoes.getFirst().get("votacoes").asInt());
        assertFalse(proposicoes.get(1).has("votacoes") || proposicoes.get(2).has("votacoes"));
    }

    private int votacoesDaMateria(String votacao) {
        return Json.ler(tmp.resolve(votacao + ".json.gz")).get("votacoes_da_materia").asInt();
    }

    private static JsonNode votoEm(String proposicao, String votacao) {
        return ((tools.jackson.databind.node.ObjectNode) voto(votacao, "2026-06-10", "Sim", "PL", null, "alrs-votos-plenario", "https://exemplo.invalid/" + votacao))
                .put("proposicao", proposicao);
    }

    private static JsonNode proposicao(String id, String fonteId) {
        return Json.SAIDA.createObjectNode().put("id_fonte", id).put("fonte_id", fonteId);
    }

    @Test
    void enderecoDeCadaPessoaETextoDoVotoFicamNoVoto() {
        votacoes.ler(perfil("alesp-1", "Ana", "SP"), List.of(), List.of(
                voto("comissao-1-2", "2026-03-02", "Favorável", null, null, "alesp-comissoes-votacoes", "https://exemplo.invalid/a")));
        votacoes.ler(perfil("alesp-2", "Bruno", "SP"), List.of(), List.of(
                voto("comissao-1-2", "2026-03-02", "Contrário", null, null, "alesp-comissoes-votacoes", "https://exemplo.invalid/b")));

        assertEquals(List.of(), votacoes.gravar(tmp, Set.of("alesp-1", "alesp-2"), catalogo));

        JsonNode votacao = Json.ler(tmp.resolve("alesp/comissao-1-2.json.gz"));
        assertTrue(votacao.get("descricao").isNull(), "o texto do voto de uma pessoa não descreve a votação");
        assertTrue(votacao.get("url_origem").isNull());
        assertEquals("{\"politico_id\":\"alesp-1\",\"nome\":\"Ana\",\"partido\":null,\"voto\":\"Favorável\","
                + "\"texto\":\"Descrição do voto Favorável\",\"url_origem\":\"https://exemplo.invalid/a\"}", votacao.get("votos").get(0).toString());
    }

    @Test
    void ufEADoMandatoNaDataDaVotacao() {
        List<JsonNode> mandatos = List.of(mandato("deputado_federal", "SP", "2023-02-01", "2027-01-31"),
                mandato("senador", "RJ", "2027-02-01", null), mandato("deputado_federal", "PR", "2027-02-01", null));
        assertEquals("SP", Votacoes.uf(mandatos, "deputado_federal", "2026-06-10T14:46:15", "PR"));
        assertEquals("PR", Votacoes.uf(mandatos, "deputado_federal", "2027-03-01", "SP"));
        assertEquals("RJ", Votacoes.uf(mandatos, "senador", "2027-03-01", "PR"));
        // Voto fora de todo mandato conhecido: a do perfil.
        assertEquals("MG", Votacoes.uf(mandatos, "deputado_federal", "2019-03-01", "MG"));
    }

    @Test
    void votacaoForaDoSchemaNaoSaiENaoEntraNaLista() {
        votacoes.ler(perfil("cam-1", "Ana", "SP"), List.of(), List.of(
                voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1"),
                voto("11-1", "2026-06-11", "Sim", "PL", null, "camara-arquivos", "endereço inválido")));

        List<Meta.Rejeitado> rejeitados = votacoes.gravar(tmp, Set.of("cam-1"), catalogo);

        assertEquals(List.of("votacoes/camara/11-1.json.gz"), rejeitados.stream().map(Meta.Rejeitado::arquivo).toList());
        assertFalse(Files.exists(tmp.resolve("camara/11-1.json.gz")));
        assertEquals(1, Json.ler(tmp.resolve("camara-2026.json.gz")).get("votacoes").size());
    }

    private static Publicador.Perfil perfil(String id, String nome, String uf) {
        Publicador.Perfil p = new Publicador.Perfil();
        p.id = id;
        p.nome = nome;
        p.uf = uf;
        return p;
    }

    private static JsonNode voto(String id, String data, String voto, String partido, String orientacao, String fonteId, String url) {
        return Json.SAIDA.createObjectNode().put("votacao_id", id).put("data", data).put("orgao", "PLEN").put("proposicao", "PL 1/2026")
                .put("descricao", "Descrição do voto " + voto).put("voto", voto).put("partido_na_data", partido)
                .put("orientacao_partido", orientacao).put("orientacao_partido_bancada", orientacao == null ? null : "Bancada " + partido)
                .put("fonte_id", fonteId).put("url_origem", url).put("capturado_em", "2026-10-30T03:00:00Z");
    }

    private static JsonNode mandato(String cargo, String uf, String inicio, String fim) {
        return Json.SAIDA.createObjectNode().put("cargo", cargo).put("uf", uf).put("inicio", inicio).put("fim", fim);
    }
}
