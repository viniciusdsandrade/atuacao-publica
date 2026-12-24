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
    void emendaDeBancadaVaiAParteNoLugarSemContarComoIndividual() {
        String tipo = "Emenda de Bancada";
        normalizado(List.of(
                autor("4001", List.of("FULANA EXEMPLO"), emenda("202640010001", FINALIDADE, "Saúde", "600.00", "0")),
                autor("7125", List.of("BANCADA DE SAO PAULO"), emenda("202671250001", tipo, "Saúde", "300.00", "0"))),
                List.of(recebedor("202640010001", FINALIDADE, CNPJ, "Município", "SP", "SANTA BÁRBARA D'OESTE", "600.00"),
                        recebedor("202671250001", tipo, CNPJ, "Município", "SP", "SANTA BÁRBARA D'OESTE", "250.00"),
                        recebedor("202671250001", tipo, CNPJ, "Município", "SP", "SÓ DE BANCADA", "50.00")));
        Json.gravar(ctx.normalizado().resolve("cgu/coletivas.json"), List.of(Json.SAIDA.createObjectNode().put("tipo", "bancada").put("codigo", "7125")
                .put("nome", "BANCADA DE SAO PAULO").put("ano", 2026).put("emendas", 1).put("empenhado", new java.math.BigDecimal("300.00"))
                .put("pago", new java.math.BigDecimal("300.00")).put("restos_pagos", java.math.BigDecimal.ZERO)));
        emendas.ler("cam-1", List.of(emenda("202640010001", FINALIDADE, "Saúde", "0", "0")));

        assertEquals(List.of(), emendas.gravar(tmp.resolve("saida"), Set.of("cam-1")));

        JsonNode municipio = Json.ler(tmp.resolve("saida/lugares/sp-santa-barbara-d-oeste.json.gz"));
        assertEquals(1, municipio.get("pagamentos").size());
        assertEquals("""
                ["202671250001",null,"Bancada de São Paulo"]""", Json.SAIDA.createArrayNode().add(municipio.get("bancada").get(0).get("codigo"))
                .add(municipio.get("bancada").get(0).get("politico_id")).add(municipio.get("bancada").get(0).get("autor")).toString());
        assertEquals("Bancada de São Paulo", Json.texto(Json.ler(tmp.resolve("saida/autores/7125.json.gz")), "nome"));
        assertEquals("Bancada de São Paulo", Json.texto(Json.ler(tmp.resolve("saida/coletivas.json.gz")).get("linhas").get(0), "nome"));
        JsonNode indice = Json.ler(tmp.resolve("saida/index.json.gz"));
        assertEquals("""
                [{"id":"sp-santa-barbara-d-oeste","uf":"SP","municipio":"Santa Bárbara d'Oeste","emendas":1,"autores":1,"bancada":1},{"id":"sp-so-de-bancada","uf":"SP","municipio":"Só de Bancada","emendas":0,"autores":0,"bancada":1}]""",
                indice.get("lugares").toString());
        assertEquals(new java.math.BigDecimal("600.00"), indice.get("anos").get(0).get("pago").decimalValue().setScale(2),
                "a cobertura da busca é só das individuais");
        assertEquals(null, Emendas.nomeDaBancada("7101"));
        assertEquals("Bancada do Acre", Emendas.nomeDaBancada("7102"));
        assertEquals("Bancada do Tocantins", Emendas.nomeDaBancada("7128"));
        assertEquals(null, Emendas.nomeDaBancada("7129"));
    }

    @Test
    void apoioVaiParaAPessoaEParaOLugarDeQuemRecebeu() {
        normalizado(List.of(autor("4001", List.of("FULANA EXEMPLO"), emenda("202640010001", FINALIDADE, "Saúde", "900.00", "0"))),
                List.of(recebedor("202640010001", FINALIDADE, CNPJ, "Município", "SP", "SANTA BÁRBARA D'OESTE", "600.00")));
        ObjectNode ano = Json.SAIDA.createObjectNode().put("ano", 2025).put("fonte_id", "cgu-portal-arquivos").put("url_origem", "https://exemplo.invalid/apoios/2025")
                .put("capturado_em", "2026-11-06T03:00:00Z");
        ArrayNode empenhos = ano.putArray("empenhos");
        empenhos.add(empenho("000001", "Município", "SANTA BÁRBARA D'OESTE", apoiador("4001", "FULANA EXEMPLO", false), apoiador("4090", "FULANA EXEMPLO", true),
                apoiador("4555", "SEM PERFIL", false)));
        empenhos.add(empenho("000002", "Fundo Público da Administração Direta Municipal", "SÓ DE COMISSÃO", apoiador(null, "BELTRANO EXEMPLO", true)));
        empenhos.add(empenho("000003", "Sociedade Empresária Limitada", "SÃO PAULO", apoiador("4001", "FULANA EXEMPLO", false)));
        // Um arquivo por orçamento, como na fonte.
        List<ObjectNode> anos = new java.util.ArrayList<>(List.of(ano));
        for (int outro : List.of(2024, 2023)) {
            ObjectNode doOutro = ano.deepCopy().put("ano", outro).put("url_origem", "https://exemplo.invalid/apoios/" + outro);
            doOutro.putArray("empenhos").add(empenho("00000" + outro % 10, "Sociedade Empresária Limitada", "SÃO PAULO", apoiador("4003", "SICRANA EXEMPLO", false))
                    .put("ano", outro));
            anos.add(doOutro);
        }
        Json.gravar(ctx.normalizado().resolve("cgu/apoios.json"), anos);

        // Quem foi deputada e senadora tem dois códigos, e o empenho conta uma vez.
        assertEquals("{\"desde_2024\":2,\"ate_2023\":0,\"retirados\":0}", emendas.apoios("cam-1", Set.of("4001", "4090")).toString());
        assertNull(emendas.apoios("cam-3", Set.of()));
        assertEquals("{\"desde_2024\":0,\"ate_2023\":0,\"retirados\":1}",
                emendas.apoios("cam-2", Set.of(Emendas.chaveDoApoiador(apoiador(null, "BELTRANO EXEMPLO", true)))).toString(), "o apoio retirado conta à parte");
        assertEquals("{\"desde_2024\":1,\"ate_2023\":1,\"retirados\":0}", emendas.apoios("cam-4", Set.of("4003")).toString(),
                "até 2023, o apoio é para a continuidade da execução");
        assertEquals(List.of(), emendas.gravar(tmp.resolve("saida"), Set.of("cam-1", "cam-2", "cam-4")));

        JsonNode fulana = Json.ler(tmp.resolve("saida/apoios/cam-1.json.gz"));
        assertEquals("[{\"ano\":2025,\"fonte_id\":\"cgu-portal-arquivos\",\"url_origem\":\"https://exemplo.invalid/apoios/2025\",\"capturado_em\":\"2026-11-06T03:00:00Z\"}]",
                fulana.get("fontes").toString());
        assertEquals(2, fulana.get("empenhos").size());
        JsonNode primeiro = fulana.get("empenhos").get(0);
        assertEquals("""
                [{"politico_id":"cam-1","nome":null,"informado_em":"2025-04-03","retirado":false},{"politico_id":null,"nome":"Sem Perfil","informado_em":"2025-04-03","retirado":false}]""",
                primeiro.get("apoiadores").toString());
        assertEquals("sp-santa-barbara-d-oeste", Json.texto(primeiro, "lugar"));
        assertEquals("1000.0", primeiro.get("empenhado").toString(), "o valor é o do empenho inteiro");
        assertNull(Json.texto(fulana.get("empenhos").get(1), "lugar"), "a sede da empresa não é o lugar");
        assertEquals(1, Json.ler(tmp.resolve("saida/apoios/cam-2.json.gz")).get("empenhos").size());

        JsonNode municipio = Json.ler(tmp.resolve("saida/lugares/sp-santa-barbara-d-oeste.json.gz"));
        assertEquals(primeiro, municipio.get("apoiadas").get(0));
        assertEquals(1, municipio.get("pagamentos").size());
        JsonNode indice = Json.ler(tmp.resolve("saida/index.json.gz"));
        assertEquals("""
                [{"id":"sp-santa-barbara-d-oeste","uf":"SP","municipio":"Santa Bárbara d'Oeste","emendas":1,"autores":1,"apoiadas":1},{"id":"sp-so-de-comissao","uf":"SP","municipio":"Só de Comissão","emendas":0,"autores":0,"apoiadas":1}]""",
                indice.get("lugares").toString());
    }

    private static ObjectNode empenho(String numero, String natureza, String municipio, ObjectNode... apoiadores) {
        ObjectNode e = Json.SAIDA.createObjectNode().put("empenho", "257001000012025NE" + numero).put("codigo", "202550410002").put("ano", 2025).put("tipo", "RP8")
                .put("autor", "COM. DA SAUDE").put("orgao", "Ministério da Saúde").put("acao", "CUSTEIO DA SAUDE").put("cnpj", CNPJ).put("nome", "RECEBEDOR")
                .put("natureza", natureza).put("uf", "SP").put("municipio", municipio).put("empenhado", new java.math.BigDecimal("1000.00"))
                .put("cancelado", java.math.BigDecimal.ZERO).put("pago", new java.math.BigDecimal("600.00"));
        ArrayNode lista = e.putArray("apoiadores");
        List.of(apoiadores).forEach(lista::add);
        return e;
    }

    private static ObjectNode apoiador(String codigo, String nome, boolean retirado) {
        return Json.SAIDA.createObjectNode().put("codigo", codigo).put("nome", nome).put("informado_em", "2025-04-03").put("retirado", retirado);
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
