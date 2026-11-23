package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import etl.fontes.ExecutivoSp.Ato;
import tools.jackson.databind.JsonNode;

/** Decretos do Executivo de Santa Catarina na pesquisa da ALESC (ADR-0093). Fixture minimizada da página de 2026-11-23. */
class ExecutivoScTest {

    /** A página entrega os dados em pedaços de texto; o resultado da pesquisa fica dividido entre dois deles. */
    private static final String HTML = """
            <html><body><h5>Resultados da Pesquisa</h5>
            <script>self.__next_f.push([1,"2f:[\\"$\\",\\"$L33\\",null,{\\"resultadoPesquisa\\":{\\"pagination\\":{\\"count\\":3,\\"hasMoreItems\\":true,\\"totalItems\\":397,\\"skipCount\\":0,\\"maxItems\\":50},\\"entries\\":[{\\"entry\\":{\\"id\\":\\"6e6a3a72\\",\\"name\\":\\"1634_2026_decreto_executivo.html\\",\\"properties\\":{\\"ato-normativo:procedencia\\":\\"EXECUTIVO\\",\\"cm:title\\":\\"DECRETO Nº 1634, DE 29 DE JULHO DE 2026\\",\\"ato-normativo:data-ato-normativo\\":\\"2026-07-29T00:00:00.000+0000\\",\\"ato-normativo:id\\":\\"54424\\",\\"cm:description\\":\\"Altera o Decreto nº 567, de 2024, que dispõe sobre o \\\\\\"alcance\\\\\\" dos regimes de tributação.\\",\\"ato-normativo:ano\\":2026,\\"ato-normativo:numero\\":1634,\\"ato-normativo:tipo-ato-normativo\\":\\"Decreto Executivo\\",\\"ato-normativo:vigencia-fim\\":\\"$undefined\\"}}},"])</script>
            <script>self.__next_f.push([1,"{\\"entry\\":{\\"id\\":\\"0a1b\\",\\"properties\\":{\\"cm:title\\":\\"DEC-001662 06/01/2022\\",\\"ato-normativo:data-ato-normativo\\":\\"2022-01-06T00:00:00.000+0000\\",\\"ato-normativo:id\\":\\"37570\\",\\"cm:description\\":\\"ALTERA O ART. 2º DO DECRETO Nº 650, DE 2020.\\",\\"ato-normativo:ano\\":2022,\\"ato-normativo:numero\\":1662,\\"ato-normativo:tipo-ato-normativo\\":\\"Decreto Executivo\\"}}},{\\"entry\\":{\\"id\\":\\"9c9d\\",\\"properties\\":{\\"cm:title\\":\\"RESOLUÇÃO GGG Nº 001, DE 19 DE JANEIRO DE 2026\\",\\"ato-normativo:data-ato-normativo\\":\\"2026-01-19T00:00:00.000+0000\\",\\"ato-normativo:id\\":\\"53748\\",\\"cm:description\\":\\"Autoriza a empresa.\\",\\"ato-normativo:ano\\":2026,\\"ato-normativo:numero\\":1,\\"ato-normativo:tipo-ato-normativo\\":\\"Resolução\\"}}}]}}]\\n"])</script>
            </body></html>
            """;

    @Test
    void decretoComNumeroAnoDataDoAtoEEmenta() {
        List<Ato> atos = ExecutivoSc.decretos(HTML, null);

        // A resolução fica de fora: só o tipo "Decreto Executivo" entra.
        assertEquals(2, atos.size());
        Ato a = atos.getFirst();
        assertEquals("sc-dec-2026-1634", a.idFonte());
        assertEquals("1634", a.numero());
        assertEquals("2026-07-29", a.data());
        assertEquals("Decreto nº 1.634", a.nome());
        assertEquals("Altera o Decreto nº 567, de 2024, que dispõe sobre o \"alcance\" dos regimes de tributação.", a.ementa());
        // O número recomeça a cada governo: o identificador leva o ano.
        assertEquals("sc-dec-2022-1662", atos.get(1).idFonte());
    }

    @Test
    void paginacaoDizSeHaMaisPaginas() {
        JsonNode resultado = ExecutivoSc.resultado(HTML);

        assertTrue(resultado.path("pagination").path("hasMoreItems").asBoolean());
        assertEquals(397, resultado.path("pagination").path("totalItems").asInt());
        assertNull(ExecutivoSc.resultado("<html><body>sem resultado</body></html>"));
    }

    @Test
    void pesquisaPorTipoEAnoComCinquentaPorPagina() {
        assertEquals("https://leis.alesc.sc.gov.br/executivo?tipo_ato_normativo=Decreto%20Executivo&ano=2026&sort=data_asc&pageSize=50&page=2",
                ExecutivoSc.url(2026, 2));
    }
}
