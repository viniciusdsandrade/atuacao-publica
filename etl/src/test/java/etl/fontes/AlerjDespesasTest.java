package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import etl.Registros.Despesa;
import etl.Registros.Prov;

class AlerjDespesasTest {

    /** Orçamento mensal sintético do DOCIGP, com lançamentos embutidos, na forma da API. */
    private static final String ORCAMENTO = """
            {"id": 1, "month": "06", "budget": {"date": "2026-06-01T03:00:00.000000Z"},
             "entries": [
               {"date": "2026-06-30T16:34:21.000000Z", "value": "-4500.00", "cost_center_id": 21, "document_number": null,
                "to": "LOCADORA EXEMPLO", "provider": {"name": "LOCADORA EXEMPLO LTDA", "cpf_cnpj": "11.222.333/0001-81",
                "type": "CNPJ", "street": "RUA EXEMPLO", "zipcode": "00000-000"}},
               {"date": "2026-06-15T10:00:00.000000Z", "value": "-180.00", "cost_center_id": 23, "document_number": "77",
                "to": "FULANO DE TAL", "provider": {"name": "FULANO DE TAL", "cpf_cnpj": "123.456.789-01", "type": "CPF"}},
               {"date": "2026-06-30T18:00:00.000000Z", "value": "-900.00", "cost_center_id": 26,
                "to": "ALERJ", "provider": {"name": "ALERJ", "cpf_cnpj": "11.222.333/0001-81", "type": "CNPJ"}}]}
            """;

    @Test
    void orcamentoDoDocigpTrazSoDespesasComValorPositivo() {
        Prov prov = new Prov(AlerjDespesas.FONTE, AlerjDespesas.API + "/congressmen/1/legislatures/2/budgets?page=1",
                Instant.parse("2026-11-07T00:00:00Z"));

        List<Despesa> despesas = AlerjDespesas.despesasDoOrcamento(Json.FONTE.readTree(ORCAMENTO), CENTROS, prov);

        // A devolução de saldo não é despesa e fica fora.
        assertEquals(2, despesas.size());
        Despesa locacao = despesas.get(0);
        assertEquals(2026, locacao.ano());
        assertEquals(6, locacao.mes());
        assertEquals(LocalDate.of(2026, 6, 30), locacao.data());
        assertEquals("Locação ou fretamento de veículos automotores", locacao.categoria());
        assertEquals(new java.math.BigDecimal("4500.00"), locacao.valor());
        assertEquals("11222333000181", locacao.fornecedorCnpj());
        assertEquals("LOCADORA EXEMPLO LTDA", locacao.fornecedorNome());
        Despesa combustivel = despesas.get(1);
        assertEquals("Combustíveis e lubrificantes", combustivel.categoria());
        assertEquals(null, combustivel.fornecedorCnpj());
        assertEquals("77", combustivel.documentoNumero());
    }

    @Test
    void parlamentaresDoDocigpIncluiFallbackEFormatoData(@TempDir Path tempDir) throws Exception {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-07T00:00:00Z"), null);
        Path rawAlerj = ctx.raw().resolve("alerj");
        Files.createDirectories(rawAlerj.resolve("docigp"));

        // Formato real do DOCIGP: array sob "data"
        String jsonDocigp = """
                {
                  "current_page": 1,
                  "last_page": 1,
                  "data": [
                    {"id": 95, "remote_id": 505, "name": "Alan Lopes"},
                    {"id": 131, "remote_id": null, "name": "Rafael Picciani"}
                  ]
                }
                """;
        Files.writeString(rawAlerj.resolve("docigp/deputados-1.json"), jsonDocigp);
        gravarMetadado(rawAlerj, "docigp/deputados-1.json", AlerjDespesas.API + "/congressmen?page=1");

        Map<String, String> mapa = AlerjDespesas.parlamentares(ctx, 1);

        // Mapeado do JSON pelo remote_id
        assertEquals("95", mapa.get("505"));
        // Mapeados pelo fallback (remote_id nulo no DOCIGP)
        assertEquals("131", mapa.get("344")); // Rafael Picciani
        assertEquals("135", mapa.get("514")); // Lilian Behring
        assertEquals("136", mapa.get("515")); // Sarah Poncio
    }

    private static final String PAGINA_DE_LANCAMENTOS = """
            {"current_page": 1, "last_page": 1, "total": 3, "data": [
              {"id": 11, "date": "30/06/2026", "value": "-4500.00", "cost_center_id": 21, "to": "LOCADORA EXEMPLO",
               "document_number": null, "provider_name": "LOCADORA EXEMPLO LTDA", "provider_cpf_cnpj": "11.222.333/0001-81",
               "provider": {"name": "LOCADORA EXEMPLO LTDA", "street": "RUA EXEMPLO", "zipcode": "00000-000"}},
              {"id": 12, "date": "15/06/2026", "value": "-180.00", "cost_center_id": 23, "to": "FULANO DE TAL",
               "document_number": "77", "provider_name": "FULANO DE TAL", "provider_cpf_cnpj": "123.456.789-01",
               "provider": {"name": "FULANO DE TAL", "street": "RUA EXEMPLO", "zipcode": "00000-000"}},
              {"id": 13, "date": "30/06/2026", "value": "-900.00", "cost_center_id": 26, "to": "ALERJ",
               "document_number": null, "provider_name": "ALERJ", "provider_cpf_cnpj": "11.222.333/0001-81"}]}
            """;

    private static final Map<String, AlerjDespesas.CentroDeCusto> CENTROS = Map.of(
            "21", new AlerjDespesas.CentroDeCusto("VI.a", "VI.a - Locação ou fretamento de veículos automotores"),
            "23", new AlerjDespesas.CentroDeCusto("VII", "VII - Combustíveis e lubrificantes"),
            "26", new AlerjDespesas.CentroDeCusto("4", "4 - Devolução de saldo"));

    @Test
    void paginaForaDoFormatoNaoTrocaACopia(@TempDir Path tmp) throws Exception {
        Path destino = tmp.resolve("copia.json");
        Files.writeString(destino, "cópia anterior");
        Map<String, String> recusadas = Map.of(
                "página de erro em HTML", "<html><body>erro</body></html>",
                "erro em JSON", "{\"message\": \"Server Error\"}",
                "formato de antes", "{\"links\": {}, \"rows\": [{\"id\": 1}]}",
                "página 1 no lugar da 2", PAGINA_DE_LANCAMENTOS,
                "lista vazia", "{\"current_page\": 2, \"last_page\": 2, \"total\": 0, \"data\": []}",
                "item sem um campo", "{\"current_page\": 2, \"last_page\": 2, \"total\": 1, \"data\": [{\"id\": 1}]}");
        for (Map.Entry<String, String> caso : recusadas.entrySet()) {
            Path baixado = Files.writeString(tmp.resolve("baixado.json"), caso.getValue());
            Coleta.Derivacao derivacao = AlerjDespesas.pagina(2, false, AlerjDespesas::recortarLancamento);
            assertThrows(IOException.class, () -> derivacao.derivar(baixado, destino), caso.getKey());
            assertEquals("cópia anterior", Files.readString(destino), caso.getKey());
        }
    }

    @Test
    void lancamentoDoFormatoNovoFicaSemCpfNemEndereco(@TempDir Path tmp) throws Exception {
        Path baixado = Files.writeString(tmp.resolve("baixado.json"), PAGINA_DE_LANCAMENTOS);
        Path destino = tmp.resolve("copia.json");

        AlerjDespesas.pagina(1, false, AlerjDespesas::recortarLancamento).derivar(baixado, destino);

        String copia = Files.readString(destino);
        assertTrue(copia.contains("11222333000181"));
        assertFalse(copia.contains("123.456.789-01") || copia.contains("12345678901"));
        assertFalse(copia.contains("RUA EXEMPLO") || copia.contains("00000-000"));
    }

    @Test
    void mesDoFormatoNovoSubstituiODasPaginasAntigas(@TempDir Path tmp) throws Exception {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), null, null, Instant.parse("2026-12-03T00:00:00Z"), null);
        Path raw = ctx.raw().resolve("alerj");
        gravar(raw, "docigp/orcamentos/505-1.json", """
                {"rows": [
                  {"id": 1, "budget": {"date": "2026-06-01T03:00:00.000000Z"}, "entries": [
                    {"id": 10, "date": "2026-06-30T16:34:21.000000Z", "value": "-1.00", "cost_center_id": 21, "to": "EXEMPLO"}]},
                  {"id": 2, "budget": {"date": "2026-05-01T03:00:00.000000Z"}, "entries": [
                    {"id": 20, "date": "2026-05-30T16:34:21.000000Z", "value": "-2.00", "cost_center_id": 21, "to": "EXEMPLO"}]},
                  {"id": 3, "budget": {"date": "2026-04-01T03:00:00.000000Z"}, "entries": [
                    {"id": 30, "date": "2026-04-30T16:34:21.000000Z", "value": "-3.00", "cost_center_id": 21, "to": "EXEMPLO"}]}]}
                """);
        // O mês 1 chegou completo no formato novo; o 2 tem duas páginas e só a primeira foi baixada; o 3 saiu da lista.
        gravar(raw, "docigp/meses/505/1.json", """
                {"current_page": 1, "last_page": 1, "total": 2, "data": [
                  {"id": 1, "year": 2026, "month": "06", "entries_count": 3, "updated_at": "2026-11-12"},
                  {"id": 2, "year": 2026, "month": "05", "entries_count": 11, "updated_at": "2026-11-12"}]}
                """);
        Path baixado = Files.writeString(tmp.resolve("baixado.json"), PAGINA_DE_LANCAMENTOS);
        AlerjDespesas.pagina(1, false, AlerjDespesas::recortarLancamento).derivar(baixado, arquivo(raw, "docigp/lancamentos/1-1.json"));
        gravarMetadado(raw, "docigp/lancamentos/1-1.json", AlerjDespesas.API + "/congressmen/1/legislatures/2/budgets/1/entries?entriesPage=1");
        gravar(raw, "docigp/lancamentos/2-1.json", """
                {"current_page": 1, "last_page": 2, "total": 11, "data": [
                  {"id": 21, "date": "30/05/2026", "value": "-9.00", "cost_center_id": 21, "to": "EXEMPLO", "document_number": null}]}
                """);

        Map<String, List<Despesa>> porMes = AlerjDespesas.porMes(ctx, "505", CENTROS);

        assertEquals(Set.of("1", "2"), porMes.keySet());
        // A devolução de saldo não é despesa e fica fora.
        assertEquals(2, porMes.get("1").size());
        Despesa locacao = porMes.get("1").get(0);
        assertEquals(LocalDate.of(2026, 6, 30), locacao.data());
        assertEquals(2026, locacao.ano());
        assertEquals(6, locacao.mes());
        assertEquals("Locação ou fretamento de veículos automotores", locacao.categoria());
        assertEquals(new java.math.BigDecimal("4500.00"), locacao.valor());
        assertEquals("11222333000181", locacao.fornecedorCnpj());
        assertEquals("LOCADORA EXEMPLO LTDA", locacao.fornecedorNome());
        assertEquals(null, porMes.get("1").get(1).fornecedorCnpj());
        assertEquals(List.of(new java.math.BigDecimal("2.00")), porMes.get("2").stream().map(Despesa::valor).toList());
    }

    @Test
    void listaIncompletaNaoTiraMes(@TempDir Path tmp) throws Exception {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), null, null, Instant.parse("2026-12-03T00:00:00Z"), null);
        Path raw = ctx.raw().resolve("alerj");
        gravar(raw, "docigp/orcamentos/505-1.json", """
                {"rows": [{"id": 3, "budget": {"date": "2026-04-01T03:00:00.000000Z"}, "entries": [
                    {"id": 30, "date": "2026-04-30T16:34:21.000000Z", "value": "-3.00", "cost_center_id": 21, "to": "EXEMPLO"}]}]}
                """);
        gravar(raw, "docigp/meses/505/1.json", """
                {"current_page": 1, "last_page": 2, "total": 11, "data": [
                  {"id": 1, "year": 2026, "month": "06", "entries_count": 0, "updated_at": "2026-11-12"}]}
                """);

        assertEquals(Set.of("3"), AlerjDespesas.porMes(ctx, "505", CENTROS).keySet());

        gravar(raw, "docigp/meses/505/1.json", """
                {"current_page": 1, "last_page": 1, "total": 0, "data": []}
                """);
        assertEquals(Set.of("3"), AlerjDespesas.porMes(ctx, "505", CENTROS).keySet());
    }

    @Test
    void copiaDosLancamentosValeDepoisDaUltimaMudancaDoMes() {
        LocalDate mudouEm = LocalDate.of(2026, 11, 12);
        Instant lista = Instant.parse("2026-11-20T06:30:00Z");
        assertTrue(AlerjDespesas.emDia(copia(2, 2, "2026-11-14T06:30:00Z"), 2, mudouEm, lista));
        // Capturada no dia da mudança ou no seguinte: pode ser de antes dela.
        assertFalse(AlerjDespesas.emDia(copia(2, 2, "2026-11-12T06:30:00Z"), 2, mudouEm, lista));
        assertFalse(AlerjDespesas.emDia(copia(2, 2, "2026-11-13T06:30:00Z"), 2, mudouEm, lista));
        // Incompleta, ou sem página nenhuma.
        assertFalse(AlerjDespesas.emDia(copia(1, 2, "2026-11-14T06:30:00Z"), 2, mudouEm, lista));
        assertFalse(AlerjDespesas.emDia(new AlerjDespesas.Lista(Map.of(), -1, null), 0, mudouEm, lista));
        // A lista informa outro número: a cópia de antes da lista não vale, e a de depois dela vale.
        assertFalse(AlerjDespesas.emDia(copia(2, 2, "2026-11-14T06:30:00Z"), 3, mudouEm, lista));
        assertTrue(AlerjDespesas.emDia(copia(2, 2, "2026-11-20T06:30:00Z"), 3, mudouEm, lista));
        assertFalse(AlerjDespesas.emDia(copia(2, 2, "2026-11-14T06:30:00Z"), 2, null, lista));
    }

    private static AlerjDespesas.Lista copia(int itens, int total, String capturadaEm) {
        Map<String, AlerjDespesas.Item> porId = new HashMap<>();
        for (int i = 0; i < itens; i++) {
            porId.put(String.valueOf(i), new AlerjDespesas.Item(Json.SAIDA.createObjectNode(), null));
        }
        return new AlerjDespesas.Lista(porId, total, Instant.parse(capturadaEm));
    }

    private static Path arquivo(Path pastaFonte, String relativo) throws IOException {
        Path arquivo = pastaFonte.resolve(relativo);
        Files.createDirectories(arquivo.getParent());
        return arquivo;
    }

    private static void gravar(Path pastaFonte, String relativo, String conteudo) throws IOException {
        Files.writeString(arquivo(pastaFonte, relativo), conteudo);
        gravarMetadado(pastaFonte, relativo, AlerjDespesas.API + "/" + relativo);
    }

    private static void gravarMetadado(Path pastaFonte, String relativo, String url) throws IOException {
        Path arquivo = pastaFonte.resolve(relativo);
        Path meta = arquivo.resolveSibling(arquivo.getFileName() + ".meta.json");
        Json.gravar(meta, new Coleta.Arquivo(url, "raw/alerj/" + relativo, "hash-teste", 100, Instant.now()), true);
    }
}
