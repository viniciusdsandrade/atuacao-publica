package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Pessoas e valores sintéticos. Os CNPJs são de empresas públicas. */
class EmendasTest {

    private static final String CNPJ = "00360305000104";
    private static final String BANCO = "00000000000191";
    private static final String FINALIDADE = "Emenda Individual - Transferências com Finalidade Definida";
    private static final String ESPECIAL = "Emenda Individual - Transferências Especiais";

    @TempDir
    Path tmp;
    private Contexto ctx;
    private Emendas emendas;

    @BeforeEach
    void preparar() {
        Path raiz = Contexto.acharRaiz(Path.of("").toAbsolutePath());
        ctx = new Contexto(raiz, tmp, null, new Validador(raiz.resolve("schemas")), Instant.parse("2026-11-06T03:10:00Z"), null);
        emendas = new Emendas(ctx);
    }

    @Test
    void pagamentoVaiParaOLugarDeQuemRecebeu() {
        normalizado(List.of(
                autor("4001", List.of("FULANA EXEMPLO"),
                        emenda("202640010001", FINALIDADE, "Saúde", "900.00", "100.00"),
                        emenda("202640010001", ESPECIAL, "Encargos especiais", "50.00", "0"),
                        emenda("202340010002", FINALIDADE, "Saúde", "70.00", "0")),
                autor("4002", List.of("BELTRANO EXEMPLO", "OUTRO (EX-PARLAMENTAR BELTRANO EXEMPLO)"),
                        emenda("202640020001", FINALIDADE, "Educação", "0", "0").put("autor_na_fonte", "OUTRO (EX-PARLAMENTAR BELTRANO EXEMPLO)"))),
                List.of(
                        recebedor("202640010001", FINALIDADE, CNPJ, "Município", "SP", "SANTA BÁRBARA D'OESTE", "600.00"),
                        recebedor("202640010001", FINALIDADE, CNPJ, "Associação Privada", "SP", "SANTA BÁRBARA D'OESTE", "300.00"),
                        recebedor("202640010001", ESPECIAL, CNPJ, "Fundo Público da Administração Direta Estadual ou do Distrito Federal", "SP", "SÃO PAULO", "50.00"),
                        recebedor("202640010001", FINALIDADE, CNPJ, "Sociedade Empresária Limitada", "SP", "SÃO PAULO", "90.00"),
                        recebedor("202340010002", FINALIDADE, CNPJ, "Município", "SP", "EMBU", "20.00"),
                        recebedor("202340010002", FINALIDADE, BANCO, "Sociedade de Economia Mista", "DF", "BRASÍLIA", "70.00")));
        emendas.ler("cam-1", List.of(emenda("202640010001", FINALIDADE, "Saúde", "0", "0")));

        assertEquals(List.of(), emendas.gravar(tmp.resolve("saida"), Set.of("cam-1")));

        JsonNode municipio = Json.ler(tmp.resolve("saida/lugares/sp-santa-barbara-d-oeste.json.gz"));
        assertEquals("Santa Bárbara d'Oeste", Json.texto(municipio, "municipio"));
        assertEquals("""
                {"codigo":"202640010001","ano":2026,"politico_id":"cam-1","autor":null,"tipo":"%s","funcao":"Saúde","recebedor_cnpj":"%s","recebedor_nome":"RECEBEDOR","entidade":false,"valor":600.0,"ultimo_pagamento":"2026-05"}"""
                .formatted(FINALIDADE, CNPJ), municipio.get("pagamentos").get(0).toString());
        assertEquals(List.of("false", "true"), municipio.get("pagamentos").valueStream().map(p -> p.get("entidade").toString()).toList());
        JsonNode estado = Json.ler(tmp.resolve("saida/lugares/sp.json.gz"));
        assertEquals(List.of("Encargos especiais"), estado.get("pagamentos").valueStream().map(p -> Json.texto(p, "funcao")).toList(),
                "a área é a das linhas do mesmo tipo de transferência");
        assertFalse(Files.exists(tmp.resolve("saida/lugares/df-brasilia.json.gz")), "o banco pagador não é o lugar");
        assertFalse(Files.exists(tmp.resolve("saida/lugares/sp-sao-paulo.json.gz")), "a sede da empresa não é o lugar");

        JsonNode indice = Json.ler(tmp.resolve("saida/index.json.gz"));
        assertEquals("""
                [{"id":"sp","uf":"SP","municipio":null,"emendas":1,"autores":1},{"id":"sp-embu-das-artes","uf":"SP","municipio":"Embu das Artes","nome_na_fonte":"Embu","emendas":1,"autores":1},{"id":"sp-santa-barbara-d-oeste","uf":"SP","municipio":"Santa Bárbara d'Oeste","emendas":1,"autores":1}]""",
                indice.get("lugares").toString());
        assertEquals("""
                [{"ano":2026,"pago":1050.0,"recebido":1043.0,"com_lugar":950.0,"pelo_banco":0},{"ano":2023,"pago":70.0,"recebido":93.0,"com_lugar":20.0,"pelo_banco":70.0}]""",
                indice.get("anos").toString());

        JsonNode fulana = Json.ler(tmp.resolve("saida/autores/4001.json.gz"));
        assertEquals("cam-1", Json.texto(fulana, "politico_id"));
        JsonNode emenda = fulana.get("emendas").get(0);
        assertEquals(2, emenda.get("partes").size(), "a mesma emenda em duas ações do orçamento");
        assertEquals("[\"sp-santa-barbara-d-oeste\",\"sp-santa-barbara-d-oeste\",\"sp\",null]",
                emenda.get("recebedores").valueStream().map(r -> r.get("lugar").toString()).toList().toString().replace(", ", ","));
        assertEquals("{\"quantidade\":1,\"valor\":2.0}", emenda.get("pessoas").toString());
        assertEquals("1.0", emenda.get("sem_cnpj").toString());

        JsonNode beltrano = Json.ler(tmp.resolve("saida/autores/4002.json.gz"));
        assertNull(Json.texto(beltrano, "politico_id"));
        assertEquals("Beltrano Exemplo", Json.texto(beltrano, "nome"));
        assertEquals(0, beltrano.get("emendas").get(0).get("recebedores").size(), "emenda sem pagamento também tem página");
    }

    @Test
    void nomeEEnderecoDoMunicipio() {
        assertEquals("São João del Rei", Emendas.nomeDoMunicipio("MG", "SÃO JOÃO DEL REI"));
        assertEquals("Olho-d'Água do Borges", Emendas.nomeDoMunicipio("RN", "OLHO-D'ÁGUA DO BORGES"));
        assertEquals("Pio XII", Emendas.nomeDoMunicipio("MA", "PIO XII"));
        assertEquals("Morro Cabeça no Tempo", Emendas.nomeDoMunicipio("PI", "MORRO CABEÇA NO TEMPO"));
        assertEquals("rn-olho-d-agua-do-borges", Emendas.idDoMunicipio("RN", "Olho-d'Água do Borges"));
        assertEquals("Campo Grande", Emendas.nomeDoMunicipio("RN", "AUGUSTO SEVERO"), "nome antigo na fonte");
        assertEquals("Presidente Juscelino", Emendas.nomeDoMunicipio("MA", "PRESIDENTE JUSCELINO"), "só o do RN mudou de nome");
    }

    private void normalizado(List<ObjectNode> autores, List<ObjectNode> recebedores) {
        Json.gravar(ctx.normalizado().resolve("cgu/emendas.json"), autores);
        ObjectNode doc = Json.SAIDA.createObjectNode();
        ArrayNode lista = doc.putArray("autores");
        for (ObjectNode autor : autores) {
            ArrayNode emendas = Json.SAIDA.createArrayNode();
            for (String codigo : recebedores.stream().map(r -> Json.texto(r, "codigo")).distinct().toList()) {
                if (Emendas.autor(codigo).equals(Json.texto(autor, "codigo"))) {
                    ArrayNode dela = emendas.addObject().put("codigo", codigo).put("pessoas", 1).put("valor_das_pessoas", new java.math.BigDecimal("2.00"))
                            .put("valor_sem_cnpj", new java.math.BigDecimal("1.00")).putArray("recebedores");
                    recebedores.stream().filter(r -> codigo.equals(Json.texto(r, "codigo"))).forEach(dela::add);
                }
            }
            if (!emendas.isEmpty()) {
                lista.addObject().put("codigo", Json.texto(autor, "codigo")).set("emendas", emendas);
            }
        }
        Json.gravar(ctx.normalizado().resolve("cgu/recebedores.json"), doc);
    }

    private static ObjectNode autor(String codigo, List<String> nomes, ObjectNode... emendas) {
        ObjectNode autor = Json.SAIDA.createObjectNode().put("codigo", codigo);
        ArrayNode lista = autor.putArray("nomes");
        nomes.forEach(lista::add);
        ArrayNode dele = autor.putArray("emendas");
        List.of(emendas).forEach(dele::add);
        return autor;
    }

    private static ObjectNode emenda(String codigo, String tipo, String funcao, String pago, String restosPagos) {
        return Json.SAIDA.createObjectNode().put("ano", Integer.parseInt(codigo.substring(0, 4))).put("tipo", tipo).put("codigo", codigo)
                .put("numero", codigo.substring(8)).put("localidade", "MÚLTIPLO").put("funcao", funcao)
                .put("valor_pago", new java.math.BigDecimal(pago)).put("restos_pagos", new java.math.BigDecimal(restosPagos))
                .put("fonte_id", "cgu-portal-arquivos").put("url_origem", "https://exemplo.invalid/emendas").put("capturado_em", "2026-11-06T03:00:00Z");
    }

    private static ObjectNode recebedor(String codigo, String tipo, String cnpj, String natureza, String uf, String municipio, String valor) {
        return Json.SAIDA.createObjectNode().put("codigo", codigo).put("tipo", tipo).put("cnpj", cnpj).put("nome", "RECEBEDOR").put("natureza", natureza)
                .put("uf", uf).put("municipio", municipio).put("valor", new java.math.BigDecimal(valor)).put("ultimo_pagamento", "2026-05");
    }
}
