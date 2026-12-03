package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
        Map<String, AlerjDespesas.CentroDeCusto> centros = Map.of(
                "21", new AlerjDespesas.CentroDeCusto("VI.a", "VI.a - Locação ou fretamento de veículos automotores"),
                "23", new AlerjDespesas.CentroDeCusto("VII", "VII - Combustíveis e lubrificantes"),
                "26", new AlerjDespesas.CentroDeCusto("4", "4 - Devolução de saldo"));
        Prov prov = new Prov(AlerjDespesas.FONTE, AlerjDespesas.API + "/congressmen/1/legislatures/2/budgets?page=1",
                Instant.parse("2026-11-07T00:00:00Z"));

        List<Despesa> despesas = AlerjDespesas.despesasDoOrcamento(Json.FONTE.readTree(ORCAMENTO), centros, prov);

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
        Files.writeString(rawAlerj.resolve("docigp/parlamentares-1.json"), jsonDocigp);
        gravarMetadado(rawAlerj, "docigp/parlamentares-1.json", AlerjDespesas.API + "/congressmen?page=1");

        Map<String, String> mapa = AlerjDespesas.parlamentares(ctx, 1);

        // Mapeado do JSON pelo remote_id
        assertEquals("95", mapa.get("505"));
        // Mapeados pelo fallback (remote_id nulo no DOCIGP)
        assertEquals("131", mapa.get("344")); // Rafael Picciani
        assertEquals("135", mapa.get("514")); // Lilian Behring
        assertEquals("136", mapa.get("515")); // Sarah Poncio
    }

    private static void gravarMetadado(Path pastaFonte, String relativo, String url) throws IOException {
        Path arquivo = pastaFonte.resolve(relativo);
        Path meta = arquivo.resolveSibling(arquivo.getFileName() + ".meta.json");
        Json.gravar(meta, new Coleta.Arquivo(url, "raw/alerj/" + relativo, "hash-teste", 100, Instant.now()), true);
    }
}
