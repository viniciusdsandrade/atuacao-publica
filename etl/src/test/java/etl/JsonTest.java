package etl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.node.ObjectNode;

/** A gravação é o ponto único por onde o texto das fontes sai (ADR-0171). */
class JsonTest {

    record Linha(String ementa, List<String> temas, String[] apelidos, Map<String, Integer> porTipo, char[] sigla) {
    }

    @TempDir
    Path pasta;

    @Test
    void todoJsonGravadoSaiSemOQueOLeitorNaoVe() throws Exception {
        // Cada forma de texto que o ETL grava: registro tipado, lista, vetor, chave de mapa e árvore.
        Map<String, Object> valor = new LinkedHashMap<>();
        valor.put("tipado", new Linha("Ementa\u200B." + Character.toString(0xE0041), List.of("saú\u00ADde"), new String[] { "Zé\u202E" },
                Map.of("Sim\u2060", 3), new char[] { 'P', '\uFEFF', 'T' }));
        ObjectNode arvore = Json.SAIDA.createObjectNode().put("titulo", "Sessão\u200E solene");
        arvore.putArray("itens").add("um\u0013dois").addObject().put("no\u200Bme", "linha 1\r\nlinha 2");
        valor.put("arvore", arvore);
        String esperado = """
                {"tipado":{"ementa":"Ementa.","temas":["saúde"],"apelidos":["Zé"],"por_tipo":{"Sim":3},"sigla":"PT"},\
                "arvore":{"titulo":"Sessão solene","itens":["um dois",{"nome":"linha 1\\nlinha 2"}]}}""";

        Json.gravar(pasta.resolve("compacto.json"), valor);
        Json.gravar(pasta.resolve("legivel.json"), valor, true);
        Json.gravarGz(pasta.resolve("compactado.json.gz"), valor);

        assertEquals(esperado, Files.readString(pasta.resolve("compacto.json")));
        assertEquals(Json.FONTE.readTree(esperado), Json.ler(pasta.resolve("legivel.json")));
        assertEquals(Json.FONTE.readTree(esperado), Json.ler(pasta.resolve("compactado.json.gz")));
    }

    @Test
    void semNadaATirarOArquivoEOMesmoDeAntesDoFiltro() throws Exception {
        Map<String, Object> valor = new LinkedHashMap<>();
        valor.put("tipado", new Linha("Altera a Lei nº 1.\n\tParágrafo único.", List.of("saúde"), new String[] { "Zé" }, Map.of("Sim", 3),
                new char[] { 'P', 'T' }));
        valor.put("arvore", Json.SAIDA.createObjectNode().put("valor", new java.math.BigDecimal("1234567.10")).putNull("fim"));

        Json.gravar(pasta.resolve("compacto.json"), valor);
        Json.gravar(pasta.resolve("legivel.json"), valor, true);
        Json.gravarGz(pasta.resolve("compactado.json.gz"), valor);

        byte[] compacto = Json.SAIDA.writeValueAsBytes(valor);
        assertArrayEquals(compacto, Files.readAllBytes(pasta.resolve("compacto.json")));
        assertArrayEquals(Json.SAIDA.rebuild().enable(SerializationFeature.INDENT_OUTPUT).build().writeValueAsBytes(valor),
                Files.readAllBytes(pasta.resolve("legivel.json")));
        try (InputStream entrada = new GZIPInputStream(Files.newInputStream(pasta.resolve("compactado.json.gz")))) {
            assertArrayEquals(compacto, entrada.readAllBytes());
        }
    }
}
