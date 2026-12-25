package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** Resumos sintéticos, na forma dos da Câmara e do Senado. */
class FalasTest {

    private static JsonNode discurso(String fonte, String data, String tipo, String resumo) {
        return Json.SAIDA.createObjectNode().put("fonte_id", fonte).put("data", data).put("tipo", tipo).put("resumo", resumo)
                .put("transcricao_url", (String) null).put("url_origem", "https://exemplo.invalid/discursos");
    }

    @Test
    void leAMateriaPorExtensoEAbreviada() {
        assertEquals(List.of("PEC 45/2019", "PLP 281/2019", "PL 1234/2025", "MPV 1300/2025", "PL 7/2024"), List.copyOf(Falas.citadas(
                "Discussão da Proposta de Emenda à Constituição (PEC) nº 45, de 2019, do Projeto de Lei Complementar nº 281, de 2019, "
                        + "do PL 1.234/2025, da Medida Provisória 1.300, de 2025, e do projeto de lei nº 7, de 2024.")));
        assertEquals(Set.of(), Falas.citadas("Defesa da aprovação do projeto e do artigo 5 de 2019."), "sem número e ano não liga");
        assertEquals(Set.of(), Falas.citadas(null));
    }

    @Test
    void falaDoDiaSobreAMateriaDaVotacao() {
        Falas falas = new Falas();
        falas.ler("cam-1", List.of(discurso("camara-api", "2026-03-10T20:00", "DISCUSSÃO", "Sobre o PL 2/2026 e o PEC 9/2025."),
                discurso("camara-api", "2026-03-11T20:00", "DISCUSSÃO", "Sobre o PL 2/2026, no dia seguinte."),
                discurso("camara-api", "2026-03-10T21:00", "FALA DO PRESIDENTE OU NO EXERCÍCIO DA PRESIDÊNCIA", "Anuncia o PL 2/2026."),
                discurso("alesp-discursos", "2026-03-10T20:00", "DISCUSSÃO", "Sobre o PL 2/2026 estadual.")));
        falas.ler("sen-1", List.of(discurso("senado-api", "2026-03-10", "Discussão", "Sobre o PL 2/2026.")));

        assertEquals(List.of("cam-1"), falas.daVotacao("camara", "2026-03-10", "REQ 100/2026 => PL 2/2026").stream().map(Falas.Fala::politicoId).toList());
        assertEquals(1, falas.daVotacao("camara", "2026-03-10", "PL 2/2026").size(), "a presidência e a casa estadual ficam fora");
        assertEquals(List.of("sen-1"), falas.daVotacao("senado", "2026-03-10", "PL 2/2026").stream().map(Falas.Fala::politicoId).toList());
        assertEquals(Set.of(), falas.daVotacao("camara", "2026-03-10", "REQ 2/2026"));
        assertEquals(Set.of(), falas.daVotacao("camara", "2026-03-10", null));
    }
}
