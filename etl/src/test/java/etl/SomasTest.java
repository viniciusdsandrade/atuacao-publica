package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;

class SomasTest {

    @TempDir
    Path tmp;

    @Test
    void somaNegativaOuQueEncolheuImpedeAPublicacao() {
        Path anterior = anterior(despesa("negativa", 2026, "50000"), despesa("encolheu", 2025, "200000"), despesa("sumiu", 2025, "200000"),
                despesa("estavel", 2025, "200000"), despesa("pequena", 2025, "900"));
        Somas somas = new Somas(2026, anterior);
        somas.ler(List.of(despesa("negativa", 2026, "100"), despesa("negativa", 2026, "-100100"), despesa("encolheu", 2025, "159999"),
                despesa("estavel", 2025, "160000"), despesa("pequena", 2025, "1"), despesa("nova", 2026, "7")));

        assertEquals(List.of("encolheu 2025 encolheu", "negativa 2026 negativa", "sumiu 2025 encolheu"),
                somas.problemas(Set.of()).stream().map(p -> p.fonteId() + " " + p.ano() + " " + p.motivo()).toList());
        assertEquals(List.of("negativa"), somas.problemas(Set.of("encolheu", "sumiu")).stream().map(Somas.Problema::fonteId).toList());
    }

    @Test
    void soOAnoFechadoAvisaQuandoAumenta() {
        Somas somas = new Somas(2026, anterior(despesa("casa", 2025, "100000"), despesa("casa", 2026, "100000"), despesa("outra", 2025, "100000")));
        somas.ler(List.of(despesa("casa", 2025, "150001"), despesa("casa", 2026, "900000"), despesa("outra", 2025, "150000")));

        assertEquals(List.of(), somas.problemas(Set.of()));
        assertEquals(List.of("casa 2025"), somas.linhas().stream().filter(l -> l.aviso() != null).map(l -> l.fonteId() + " " + l.ano()).toList());
    }

    @Test
    void estornoQueAbreOAnoAvisaENaoBloqueia() {
        Somas somas = new Somas(2027, tmp.resolve("nao-existe.json"));
        somas.ler(List.of(despesa("casa", 2027, "-350.20")));

        assertEquals(List.of(), somas.problemas(Set.of()));
        assertEquals("negativa", somas.linhas().getFirst().aviso());
    }

    @Test
    void bloqueioDizQualSomaFalhou() {
        Path arquivo = tmp.resolve("bloqueio.json");
        Publicador.gravarBloqueio(arquivo, Instant.parse("2026-12-22T06:00:00Z"), null, List.of(),
                List.of(new Somas.Problema("camara-cotas", 2026, new BigDecimal("10.00"), new BigDecimal("-10.00"), "negativa")));
        assertEquals("{\"fonte_id\":\"camara-cotas\",\"ano\":2026,\"antes\":10.0,\"agora\":-10.0,\"motivo\":\"negativa\"}",
                Json.ler(arquivo).get("somas").get(0).toString());
    }

    private Path anterior(JsonNode... despesas) {
        Somas somas = new Somas(2026, tmp.resolve("nao-existe.json"));
        somas.ler(List.of(despesas));
        Path arquivo = tmp.resolve("somas.json");
        Json.gravar(arquivo, Json.SAIDA.createObjectNode().set("somas", Json.arvore(somas.linhas())));
        return arquivo;
    }

    private static JsonNode despesa(String fonte, int ano, String valor) {
        return Json.SAIDA.createObjectNode().put("fonte_id", fonte).put("ano", ano).put("valor", new BigDecimal(valor));
    }
}
