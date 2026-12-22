package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;

/** Pessoas e valores sintéticos. Os CNPJs são de empresas públicas e de companhias aéreas. */
class FornecedoresTest {

    private static final String MATRIZ = "00360305000104";
    private static final String FILIAL = "00360305000295";

    @TempDir
    Path tmp;
    private Contexto ctx;
    private Catalogo catalogo;
    private Fornecedores fornecedores;

    @BeforeEach
    void preparar() {
        Path raiz = Contexto.acharRaiz(Path.of("").toAbsolutePath());
        ctx = new Contexto(raiz, tmp, null, new Validador(raiz.resolve("schemas")), Instant.parse("2026-11-06T03:10:00Z"), null);
        catalogo = Catalogo.carregar(ctx);
        fornecedores = new Fornecedores(ctx);
    }

    @Test
    void somaPorEmpresaPessoaFonteEAno() {
        fornecedores.ler("cam-1", List.of(
                despesa(MATRIZ, "POSTO EXEMPLO", 2026, "100.10", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z"),
                despesa(FILIAL, "POSTO EXEMPLO", 2026, "-20.05", "camara-cotas", "https://exemplo.invalid/b", "2026-10-30T03:00:00Z"),
                despesa(MATRIZ, "POSTO EXEMPLO", 2025, "7.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z")));
        fornecedores.ler("sen-2", List.of(
                despesa(MATRIZ, "POSTO EXEMPLO", 2026, "1.00", "senado-ceaps", "https://exemplo.invalid/s", "2026-10-28T03:00:00Z")));
        fornecedores.ler("cam-3", List.of(
                despesa(MATRIZ, "POSTO EXEMPLO", 2026, "9999.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z"),
                despesa("33000167000101", "OUTRO", 2026, "5.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z")));

        // O perfil cam-3 não foi publicado: o que ele pagou não aparece, nem o fornecedor que só ele tem.
        assertEquals(List.of(), fornecedores.gravar(tmp.resolve("saida"), Set.of("cam-1", "sen-2"), catalogo));

        JsonNode documento = Json.ler(tmp.resolve("saida/003.json.gz"));
        assertEquals("003", Json.texto(documento, "prefixo"));
        assertEquals(1, documento.get("fornecedores").size());
        JsonNode banco = documento.get("fornecedores").get(0);
        assertEquals("00360305", Json.texto(banco, "raiz"));
        assertEquals("[\"" + MATRIZ + "\",\"" + FILIAL + "\"]", banco.get("cnpjs").toString());
        assertEquals("""
                {"politico_id":"cam-1","ano":2026,"registros":2,"valor":80.05,"fonte_id":"camara-cotas","url_origem":"https://exemplo.invalid/b","capturado_em":"2026-10-30T03:00:00Z"}""",
                banco.get("gastos").get(0).toString());
        assertEquals(List.of("cam-1 2026", "cam-1 2025", "sen-2 2026"),
                banco.get("gastos").valueStream().map(g -> Json.texto(g, "politico_id") + " " + g.get("ano").asInt()).toList());

        JsonNode indice = Json.ler(tmp.resolve("saida/index.json.gz"));
        assertEquals("""
                [{"raiz":"00360305","nome":"POSTO EXEMPLO","pessoas":2}]""", indice.get("fornecedores").toString());
        assertEquals(1, indice.get("total").asInt());
        assertEquals("""
                {"fonte_id":"camara-cotas","nome":"Câmara dos Deputados","esfera":"federal","ente":"BR","inicio":2025,"registros":3,"capturado_em":"2026-10-30T03:00:00Z"}""",
                indice.get("casas").get(0).toString());
    }

    @Test
    void codigoDePreenchimentoNaoViraEmpresa() {
        fornecedores.ler("cam-1", List.of(
                despesa("00000000000006", "RAMAL", 2026, "1.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z"),
                despesa("00000000000191", "EMPRESA ESTRANGEIRA", 2026, "1.00", "alesp-despesas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z"),
                despesa(null, "PESSOA FÍSICA", 2026, "1.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z")));
        fornecedores.gravar(tmp.resolve("saida"), Set.of("cam-1"), catalogo);

        assertEquals(0, Json.ler(tmp.resolve("saida/index.json.gz")).get("total").asInt());
        assertFalse(Files.exists(tmp.resolve("saida/000.json.gz")));
        // Os mesmos casos de web/src/app/fornecedores.test.ts: o site calcula o endereço da página.
        assertEquals("00360305", Fornecedores.raiz(MATRIZ));
        assertEquals("02012862", Fornecedores.raiz("02012862000160"));
        for (String codigo : List.of("00000000000000", "00000000000006", "00000000000191", "02012862000161", "2012862000160", "12345678909")) {
            assertNull(Fornecedores.raiz(codigo), codigo);
        }
        assertNull(Fornecedores.raiz(null));
    }

    @Test
    void oNomeEOMaisFrequenteEAsOutrasGrafiasTrazemPalavraNova() {
        // O titular da linha no lugar da telefônica só aparece com uma pessoa, e não é outro nome da empresa.
        for (String pessoa : List.of("cam-1", "cam-2")) {
            List<JsonNode> despesas = new ArrayList<>();
            Map<String, Integer> registros = Map.of("TAM", 9, "TAM.", 8, "Cia Aérea - TAM", 5, "LATAM LINHAS AEREAS", 2, "TITULAR " + pessoa, 6);
            registros.forEach((nome, vezes) -> despesas.addAll(Collections.nCopies(vezes,
                    despesa("02012862000160", nome, 2026, "1.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z"))));
            fornecedores.ler(pessoa, despesas);
        }
        // Sem palavra de três letras, o mais frequente continua sendo o nome.
        fornecedores.ler("cam-1", Collections.nCopies(3,
                despesa("33000167000101", "3M", 2026, "1.00", "camara-cotas", "https://exemplo.invalid/a", "2026-10-29T03:00:00Z")));
        fornecedores.gravar(tmp.resolve("saida"), Set.of("cam-1", "cam-2"), catalogo);

        // Em ordem alfabética de nome, e não de raiz.
        assertEquals("""
                [{"raiz":"33000167","nome":"3M","pessoas":1},\
                {"raiz":"02012862","nome":"TAM","outros_nomes":["Cia Aérea - TAM","LATAM LINHAS AEREAS"],"pessoas":2}]""",
                Json.ler(tmp.resolve("saida/index.json.gz")).get("fornecedores").toString());
    }

    private static JsonNode despesa(String cnpj, String nome, int ano, String valor, String fonte, String url, String capturadoEm) {
        return Json.arvore(new Registros.Despesa(null, ano, 1, "Categoria", nome, cnpj, new BigDecimal(valor), null, null,
                new Registros.Prov(fonte, url, Instant.parse(capturadoEm))));
    }
}
