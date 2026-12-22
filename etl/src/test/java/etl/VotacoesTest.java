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
                Registros.Materia.de("Institui o Programa Exemplo.\r\n NOVA EMENTA: Cria o Programa &quot;Exemplo&quot;. Contato: exemplo@exemplo.invalid",
                        new Registros.Prov("camara-api", "https://exemplo.invalid/materia/10", Instant.parse("2026-10-29T03:00:00Z"))),
                new Registros.Temas(List.of("Educação", "Saúde"),
                        new Registros.Prov("camara-arquivos", "https://exemplo.invalid/materia/10/temas", Instant.parse("2026-10-30T03:00:00Z"))))));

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
        assertEquals("{\"ementa\":\"Institui o Programa Exemplo. NOVA EMENTA: Cria o Programa \\\"Exemplo\\\". Contato:\",\"fonte_id\":\"camara-api\","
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
    void votoRecenteDoPerfilLevaAEmentaEOsTemasENaoMudaORegistro() {
        Registros.Prov prov = new Registros.Prov("camara-api", "https://exemplo.invalid/materia/10", Instant.EPOCH);
        Json.gravar(ctx.normalizado().resolve("camara/votacoes.json"), List.of(new Registros.DadosDaVotacao("10-1", List.of(),
                Registros.Materia.de("Institui o Programa Exemplo.", prov), new Registros.Temas(List.of("Educação"), prov))));
        JsonNode voto = voto("10-1", "2026-06-10", "Sim", "PL", null, "camara-arquivos", "https://exemplo.invalid/10-1");

        assertEquals("Institui o Programa Exemplo.", votacoes.comMateria(voto).get("ementa").stringValue());
        assertEquals("[\"Educação\"]", votacoes.comMateria(voto).get("temas").toString());
        assertFalse(voto.has("ementa") || voto.has("temas"), "o mesmo registro vai também no arquivo do ano");
        // A mesma votação em outra casa é outra votação.
        JsonNode doSenado = voto("10-1", "2026-06-10", "Sim", "PL", null, "senado-api", "https://exemplo.invalid/10-1");
        assertTrue(votacoes.comMateria(doSenado).get("ementa").isNull());
        assertFalse(votacoes.comMateria(doSenado).has("temas"));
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
