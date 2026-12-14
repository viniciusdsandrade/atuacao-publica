package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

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

    private static final SaplLegislatura.Coberta DO_CODIGO = SaplLegislatura.doCodigo(20, 35, LocalDate.of(2023, 2, 1),
            FIM_DA_COBERTA, "Deputado Estadual na 20ª Legislatura (2023–2027)");
    private static final String LISTA_COM_A_21 = """
            {"results": [
              {"id": 36, "numero": 21, "data_inicio": "2027-02-01", "data_fim": "2031-01-31"},
              {"id": 35, "numero": 20, "data_inicio": "2023-02-01", "data_fim": "2027-01-31"}]}
            """;

    @Test
    void aSeguinteSoEntraNoDiaDoInicio() throws Exception {
        assertEquals(List.of(DO_CODIGO),
                SaplLegislatura.cobertas(Json.FONTE.readTree(LISTA_COM_A_21), DO_CODIGO, LocalDate.of(2027, 1, 31)));

        List<SaplLegislatura.Coberta> depois = SaplLegislatura.cobertas(Json.FONTE.readTree(LISTA_COM_A_21), DO_CODIGO,
                LocalDate.of(2027, 2, 1));
        assertEquals(2, depois.size());
        SaplLegislatura.Coberta seguinte = depois.getLast();
        assertEquals(new SaplLegislatura.Coberta(21, 36, LocalDate.of(2027, 2, 1), LocalDate.of(2031, 1, 31),
                "mandatos/36.json", "Deputado Estadual na 21ª Legislatura (2027 a 2031)"), seguinte);
        assertEquals(2026, seguinte.eleicao());
        assertEquals(2022, DO_CODIGO.eleicao());
        assertEquals("https://x/api/parlamentares/mandato/?legislatura=36", seguinte.urlMandatos("https://x/api"));
        assertEquals(List.of(2023, 2024, 2025, 2026, 2027), SaplLegislatura.anos(depois, LocalDate.of(2027, 2, 1)));
    }

    @Test
    void seguinteSemDataDeFimNaoEntra() throws Exception {
        assertEquals(List.of(DO_CODIGO), SaplLegislatura.cobertas(Json.FONTE.readTree("""
                {"results": [{"id": 36, "numero": 21, "data_inicio": "2027-02-01", "data_fim": null}]}
                """), DO_CODIGO, LocalDate.of(2027, 3, 1)));
    }

    @Test
    void mesaDaSeguintePeloNumeroOuPorAnoDela() throws Exception {
        List<SaplLegislatura.Coberta> depois = SaplLegislatura.cobertas(Json.FONTE.readTree(LISTA_COM_A_21), DO_CODIGO,
                LocalDate.of(2027, 2, 1));
        assertTrue(SaplLegislatura.mesaDaSeguinte("Mesa da 1º (2027 - 2027) sessao da 21ª (2027 - 2031)", depois));
        assertTrue(SaplLegislatura.mesaDaSeguinte("Biênio 2029 - 2030", depois));
        assertFalse(SaplLegislatura.mesaDaSeguinte("Biênio 2025 - 2026", depois));
        assertFalse(SaplLegislatura.mesaDaSeguinte(null, depois));
        assertFalse(SaplLegislatura.mesaDaSeguinte("sessao da 21ª", List.of(DO_CODIGO)));
    }
}
