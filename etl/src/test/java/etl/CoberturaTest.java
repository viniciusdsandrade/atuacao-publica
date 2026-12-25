package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import tools.jackson.databind.JsonNode;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoberturaTest {

    private static Catalogo.Item fonte(String id, String orgao, String esfera, String ente) {
        return new Catalogo.Item(id, id, orgao, esfera, ente, "dados", "T0", "https://exemplo.invalid", null, "JSON", "nenhuma", null,
                "nenhuma", "validado", "2026-10-30");
    }

    @Test
    void cadaCasaSaiComOsAnosDosRegistrosEASemRegistroTambem() {
        List<Catalogo.Item> fontes = List.of(fonte("zz-votos", "Assembleia Legislativa do Estado de Exemplo", "estadual", "SP"),
                fonte("zz-despesas", "Assembleia Legislativa do Estado de Exemplo", "estadual", "SP"),
                fonte("aa-portal", "Assembleia Legislativa do Estado de Alagoas", "estadual", "AL"),
                fonte("senado-api", "Senado Federal", "federal", "BR"),
                fonte("tse", "Tribunal Superior Eleitoral", "federal", "BR"));

        Cobertura cobertura = new Cobertura(2026);
        cobertura.ler("votos", List.of(registro("{\"fonte_id\":\"zz-votos\",\"data\":\"2025-03-01\"}"),
                registro("{\"fonte_id\":\"zz-votos\",\"data\":\"2023-03-01T10:00\"}"),
                registro("{\"fonte_id\":\"zz-votos\",\"data\":\"0202-01-01\"}")));
        cobertura.ler("despesas", List.of(registro("{\"fonte_id\":\"zz-despesas\",\"ano\":2024}")));
        cobertura.ler("orgaos_e_frentes", List.of(registro("{\"fonte_id\":\"senado-api\"}")));
        cobertura.ler("candidaturas", List.of(registro("{\"fonte_id\":\"senado-api\",\"ano\":2018}")));
        cobertura.ler("eventos", List.of(registro("{\"fonte_id\":\"tse\",\"data\":\"2025-01-01\"}")));

        JsonNode casas = cobertura.casas(fontes);

        assertEquals("[{\"nome\":\"Senado Federal\",\"esfera\":\"federal\",\"ente\":\"BR\",\"blocos\":{\"orgaos_e_frentes\":{}}},"
                + "{\"nome\":\"Assembleia Legislativa do Estado de Alagoas\",\"esfera\":\"estadual\",\"ente\":\"AL\",\"blocos\":{}},"
                + "{\"nome\":\"Assembleia Legislativa do Estado de Exemplo\",\"esfera\":\"estadual\",\"ente\":\"SP\",\"blocos\":"
                + "{\"votos\":{\"de\":2023,\"ate\":2025},\"despesas\":{\"de\":2024,\"ate\":2024}}}]", casas.toString());
    }

    private static JsonNode registro(String json) {
        return Json.SAIDA.readTree(json);
    }
}
