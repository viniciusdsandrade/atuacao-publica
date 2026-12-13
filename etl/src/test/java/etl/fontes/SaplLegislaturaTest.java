package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;

import etl.Json;
import etl.Meta;
import org.junit.jupiter.api.Test;

class SaplLegislaturaTest {

    private static final LocalDate FIM_DA_COBERTA = LocalDate.of(2027, 1, 31);

    @Test
    void legislaturaQueComecaDepoisDaCobertaEhANova() throws Exception {
        // Forma da resposta da ALEAL em 2026-12-13: a 21ª publicada antes da posse, com outro id.
        Meta.LegislaturaNova nova = SaplLegislatura.seguinte(Json.FONTE.readTree("""
                {"results": [
                  {"id": 37, "numero": 22, "data_inicio": "2031-02-01", "data_fim": "2035-01-31"},
                  {"id": 36, "numero": 21, "data_inicio": "2027-02-01", "data_fim": "2031-01-31"},
                  {"id": 35, "numero": 20, "data_inicio": "2023-02-01", "data_fim": "2027-01-31"}]}
                """), FIM_DA_COBERTA);

        assertEquals(new Meta.LegislaturaNova(21, 36, LocalDate.of(2027, 2, 1), LocalDate.of(2031, 1, 31), null), nova);
    }

    @Test
    void semLegislaturaDepoisDaCobertaNaoHaNova() throws Exception {
        assertNull(SaplLegislatura.seguinte(Json.FONTE.readTree("""
                {"results": [
                  {"id": 35, "numero": 20, "data_inicio": "2023-02-01", "data_fim": "2027-01-31"},
                  {"id": 99, "numero": 21, "data_inicio": null, "data_fim": null}]}
                """), FIM_DA_COBERTA));
        assertNull(SaplLegislatura.seguinte(Json.FONTE.readTree("{\"detail\": \"erro\"}"), FIM_DA_COBERTA));
    }

    @Test
    void mandatosVemDoTotalDaPaginacao() throws Exception {
        assertEquals(0, SaplLegislatura.total(Json.FONTE.readTree("""
                {"pagination": {"total_entries": 0, "total_pages": 1, "page": 1}, "results": []}
                """)));
        assertEquals(27, SaplLegislatura.total(Json.FONTE.readTree("""
                {"pagination": {"total_entries": 27, "total_pages": 27, "page": 1}, "results": [{"id": 1}]}
                """)));
    }
}
