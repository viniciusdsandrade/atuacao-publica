package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Rótulos de bancada no formato visto nos arquivos da Câmara e do Senado em 2026. */
class OrientacaoTest {

    private static final Map<String, String> BANCADAS = new LinkedHashMap<>();

    static {
        BANCADAS.put("PL", "Não");
        BANCADAS.put("Fdr PT-PCdoB-PV", "Sim");
        BANCADAS.put("Fdr PSDB-CIDADAN", "Liberado");
        BANCADAS.put("Solidaried", "Sim");
        BANCADAS.put("Bl UniPpPsd...", "Sim");
        BANCADAS.put("Progressistas", "Obstrução");
        BANCADAS.put("Podemos", "Não");
        BANCADAS.put("Republica", "Sim");
        BANCADAS.put("Governo", "Sim");
    }

    @Test
    void partidoIgual() {
        assertEquals("Não", Orientacao.doPartido("PL", BANCADAS).orientacao());
    }

    @Test
    void partidoDentroDeFederacaoInclusiveComRotuloTruncado() {
        assertEquals("Sim", Orientacao.doPartido("PCdoB", BANCADAS).orientacao());
        assertEquals("Fdr PT-PCdoB-PV", Orientacao.doPartido("PT", BANCADAS).bancada());
        assertEquals("Liberado", Orientacao.doPartido("CIDADANIA", BANCADAS).orientacao());
    }

    @Test
    void rotuloTruncadoEApelido() {
        assertEquals("Sim", Orientacao.doPartido("SOLIDARIEDADE", BANCADAS).orientacao());
        assertEquals("Obstrução", Orientacao.doPartido("PP", BANCADAS).orientacao());
        assertEquals("Não", Orientacao.doPartido("PODE", BANCADAS).orientacao());
        assertEquals("Sim", Orientacao.doPartido("REPUBLICANOS", BANCADAS).orientacao());
        assertEquals("Liberado", Orientacao.doPartido("PP", Map.of("PROGRES", "Liberado")).orientacao());
        assertEquals("Sim", Orientacao.doPartido("UNIÃO", Map.of("União Brasil", "Sim")).orientacao());
    }

    @Test
    void blocoComNomeTruncadoNaoDefinePartido() {
        assertNull(Orientacao.doPartido("PSD", BANCADAS));
        assertNull(Orientacao.doPartido("UNIÃO", BANCADAS));
    }

    @Test
    void siglaCurtaNaoCasaPorPrefixo() {
        Map<String, String> bancadas = Map.of("PSB", "Sim");
        assertNull(Orientacao.doPartido("PSBX", bancadas));
    }

    @Test
    void governoCasaGovernoEGovAbreviado() {
        assertEquals("Sim", Orientacao.doGoverno(BANCADAS));
        assertEquals("Não", Orientacao.doGoverno(Map.of("GOV.", "Não", "PT", "Sim")));
        assertNull(Orientacao.doGoverno(Map.of("GOV.", "   ", "PT", "Sim")));
        assertNull(Orientacao.doGoverno(Map.of("Maioria", "Sim", "Oposição", "Não")));
    }
}
