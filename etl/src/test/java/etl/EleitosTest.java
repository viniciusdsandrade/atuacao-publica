package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Publicador.Perfil;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Pessoas, partidos e candidaturas sintéticos. */
class EleitosTest {

    private static final LocalDate POSSE = LocalDate.of(2027, 2, 1);

    @TempDir
    Path tmp;
    private Contexto ctx;
    private final Eleitos eleitos = new Eleitos();
    private final ArrayNode indice = Json.SAIDA.createArrayNode();

    @BeforeEach
    void preparar() {
        Path raiz = Contexto.acharRaiz(Path.of("").toAbsolutePath());
        ctx = new Contexto(raiz, tmp, null, new Validador(raiz.resolve("schemas")), Instant.parse("2026-12-21T06:00:00Z"), null);
    }

    @Test
    void trazOCargoDaEleicaoEOQueAPessoaExerceHoje() throws IOException {
        eleitos.anotar(publicado("cam-2", "Bruno, o Exemplo", "deputado_federal", "BR", "SP", true),
                candidatura(2026, "SENADOR", "PR", "PL", true), 2026, "senador", POSSE);
        eleitos.anotar(publicado("tse-1", "Ana Exemplo", "deputado_federal", "BR", "RJ", false),
                candidatura(2026, "DEPUTADO FEDERAL", "RJ", "PT", true), 2026, "deputado_federal", POSSE);
        eleitos.anotar(publicado("tse-3", "Carla Exemplo", "governador", "SP", "SP", true),
                candidatura(2026, "PRESIDENTE", "BR", "MDB", true), 2026, "presidente", LocalDate.of(2027, 1, 5));

        assertEquals(List.of(), eleitos.gravar(ctx, tmp, indice));

        JsonNode doc = Json.ler(tmp.resolve("2026.json"));
        assertEquals(3, doc.get("total").asInt());
        assertEquals("https://exemplo.invalid/cand.zip", doc.get("url_origem").stringValue());
        JsonNode lista = doc.get("eleitos");
        assertEquals("{\"politico_id\":\"tse-1\",\"nome\":\"Ana Exemplo\",\"cargo\":\"deputado_federal\",\"uf\":\"RJ\",\"partido\":\"PT\","
                + "\"resultado\":\"ELEITO POR QP\",\"posse\":\"2027-02-01\",\"hoje\":null}", lista.get(0).toString());
        // O partido e a UF são os da candidatura; o cargo de hoje é o do perfil.
        assertEquals("PR", lista.get(1).get("uf").stringValue());
        assertEquals("{\"cargo\":\"deputado_federal\",\"ente\":\"BR\",\"uf\":\"SP\"}", lista.get(1).get("hoje").toString());
        assertEquals("{\"cargo\":\"governador\",\"ente\":\"SP\",\"uf\":\"SP\"}", lista.get(2).get("hoje").toString());
        assertEquals("null", lista.get(2).get("uf").toString(), "a chapa presidencial não tem UF");
        assertEquals("""
                politico_id,nome,cargo,uf,partido,resultado,posse,cargo_hoje,ente_hoje,uf_hoje
                tse-1,Ana Exemplo,deputado_federal,RJ,PT,ELEITO POR QP,2027-02-01,,,
                cam-2,"Bruno, o Exemplo",senador,PR,PL,ELEITO POR QP,2027-02-01,deputado_federal,BR,SP
                tse-3,Carla Exemplo,presidente,,MDB,ELEITO POR QP,2027-01-05,governador,SP,SP
                """, Files.readString(tmp.resolve("2026.csv")));
    }

    @Test
    void soSaiEleicaoGeralDesde2026EPerfilPublicado() {
        Perfil ana = publicado("cam-1", "Ana Exemplo", "deputado_federal", "BR", "SP", true);
        for (int eleicao : List.of(2022, 2024, 2026, 2028)) {
            eleitos.anotar(ana, candidatura(eleicao, "DEPUTADO FEDERAL", "SP", "PL", true), eleicao, "deputado_federal", POSSE);
        }
        Perfil recusado = new Perfil();
        recusado.id = "cam-9";
        recusado.nome = "Nome Recusado";
        eleitos.anotar(recusado, candidatura(2026, "SENADOR", "SP", "PL", true), 2026, "senador", POSSE);

        eleitos.gravar(ctx, tmp, indice);

        assertEquals(1, Json.ler(tmp.resolve("2026.json")).get("total").asInt());
        for (String ausente : List.of("2022.json", "2024.json", "2028.json")) {
            assertFalse(Files.exists(tmp.resolve(ausente)), ausente);
        }
    }

    @Test
    void cargoEUfSemEleitoSaemComoSemResultado() {
        eleitos.anotar(publicado("cam-1", "Ana Exemplo", "deputado_federal", "BR", "SP", true),
                candidatura(2026, "DEPUTADO FEDERAL", "SP", "PL", true), 2026, "deputado_federal", POSSE);
        eleitos.conferirResultados(List.of(
                candidatura(2026, "DEPUTADO FEDERAL", "SP", "PL", true), candidatura(2026, "DEPUTADO FEDERAL", "SP", "PT", false),
                candidatura(2026, "DEPUTADO ESTADUAL", "AP", "PL", false), candidatura(2026, "DEPUTADO ESTADUAL", "AP", "PT", false),
                candidatura(2026, "DEPUTADO FEDERAL", "AP", "PT", false),
                // Suplente não é eleito para o cargo, e as outras eleições não têm lista.
                candidatura(2026, "1º SUPLENTE", "AP", "PT", false), candidatura(2022, "SENADOR", "AP", "PT", false),
                candidatura(2024, "VEREADOR", "SP", "PT", false)));

        eleitos.gravar(ctx, tmp, indice);

        assertEquals("[{\"cargo\":\"deputado_federal\",\"uf\":\"AP\",\"candidaturas\":1},"
                + "{\"cargo\":\"deputado_estadual\",\"uf\":\"AP\",\"candidaturas\":2}]",
                Json.ler(tmp.resolve("2026.json")).get("sem_resultado").toString());
    }

    @Test
    void listaForaDoSchemaNaoSai() {
        eleitos.anotar(publicado("cam-1", "Ana Exemplo", "deputado_federal", "BR", "SP", true),
                candidatura(2026, "DEPUTADO FEDERAL", "SP", null, true), 2026, "deputado_federal", POSSE);

        assertEquals(List.of("eleitos/2026.json"), eleitos.gravar(ctx, tmp, indice).stream().map(Meta.Rejeitado::arquivo).toList());
        assertFalse(Files.exists(tmp.resolve("2026.json")));
        assertFalse(Files.exists(tmp.resolve("2026.csv")));
    }

    /** Perfil com a entrada dele no índice publicado. */
    private Perfil publicado(String id, String nome, String cargo, String ente, String uf, boolean emExercicio) {
        Perfil p = new Perfil();
        p.id = id;
        p.nome = nome;
        indice.add(Json.SAIDA.createObjectNode().put("id", id).put("nome", nome).put("cargo", cargo).put("ente", ente).put("uf", uf)
                .put("em_exercicio", emExercicio));
        return p;
    }

    private static JsonNode candidatura(int ano, String cargo, String uf, String partido, boolean eleito) {
        ObjectNode registro = Json.SAIDA.createObjectNode().put("resultado", eleito ? "ELEITO POR QP" : "SUPLENTE").put("fonte_id", "tse-cdn")
                .put("url_origem", "https://exemplo.invalid/cand.zip").put("capturado_em", "2026-12-21T05:00:00Z");
        return Json.SAIDA.createObjectNode().put("ano", ano).put("cargo", cargo).put("uf", uf).put("partido", partido).put("eleito", eleito)
                .set("registro", registro);
    }
}
