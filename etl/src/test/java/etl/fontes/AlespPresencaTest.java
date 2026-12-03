package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Json;
import etl.Meta;
import etl.Registros.Evento;
import etl.Registros.Prov;

/** Presença nas sessões plenárias da ALESP (ADR-0111). Formato da lista da API em 2026-12-03, com sessões sintéticas. */
class AlespPresencaTest {

    private static final String LISTA = """
            [{"idSessaoPlenaria":1,"tituloSessaoPlenaria":"17ª Sessão Ordinária","data":"05/03/2024","dataDiaSemana":"(Ter)","situacao":"Presente"},
             {"idSessaoPlenaria":2,"tituloSessaoPlenaria":"18ª Sessão Ordinária","data":"06/03/2024","dataDiaSemana":"(Qua)","situacao":"Justificada"},
             {"idSessaoPlenaria":3,"tituloSessaoPlenaria":"19ª Sessão Ordinária","data":"07/03/2024","dataDiaSemana":"(Qui)","situacao":"Não Justificada"},
             {"idSessaoPlenaria":4,"tituloSessaoPlenaria":"3ª Sessão Extraordinária","data":"07/03/2024","situacao":"Ausência em Sessão Extraordinária"},
             {"idSessaoPlenaria":5,"tituloSessaoPlenaria":"20ª Sessão Ordinária","data":"08/03/2024","situacao":"Licença-Saúde"},
             {"idSessaoPlenaria":6,"tituloSessaoPlenaria":"21ª Sessão Ordinária","data":"11/03/2024","situacao":"Em Comissão de Representação"},
             {"idSessaoPlenaria":7,"tituloSessaoPlenaria":"22ª Sessão Ordinária","data":"12/03/2024",
               "situacao":"Sessão não Deliberativa - com quórum regimental para abertura da sessão"}]
            """;

    @Test
    void cacheGuardaSoPresencaEAusencia(@TempDir Path pasta) throws Exception {
        Path baixado = pasta.resolve("baixado.json");
        Files.writeString(baixado, LISTA);
        AlespPresenca.derivar(baixado, pasta.resolve("2024-03.json"));
        String guardado = Files.readString(pasta.resolve("2024-03.json"));
        // O motivo do afastamento não fica no cache.
        assertFalse(guardado.contains("Licença"));
        assertFalse(guardado.contains("Representação"));
        assertEquals(4, Json.FONTE.readTree(guardado).size());

        Files.writeString(baixado, "{\"status\":500}");
        assertThrows(IOException.class, () -> AlespPresenca.derivar(baixado, pasta.resolve("2024-04.json")));
        assertFalse(Files.exists(pasta.resolve("2024-04.json")));
    }

    @Test
    void cadaSessaoViraEventoComAPresencaDaFonte() {
        Prov prov = new Prov(AlespPresenca.FONTE, AlespPresenca.url("300205", YearMonth.of(2024, 3)), Instant.parse("2026-12-03T03:00:00Z"));
        assertEquals("https://legis-api-portal-prd.al.sp.gov.br/lista-presenca-parlamentar/300205/03/2024", prov.urlOrigem());

        List<Evento> eventos = AlespPresenca.eventos(Json.FONTE.readTree(LISTA), prov);

        assertEquals(List.of("registrada", "ausencia_justificada", "falta", "ausencia"), eventos.stream().map(Evento::presenca).toList());
        assertEquals(new Evento("sessao-1", "2024-03-05", "Sessão Ordinária", "17ª Sessão Ordinária", "Plenário", null, "registrada", prov),
                eventos.getFirst());
        assertEquals("Sessão Extraordinária", eventos.get(3).tipo());
    }

    @Test
    void mesesVaoDoInicioDaCoberturaAoMesCorrente() {
        Map<Integer, Meta.Periodo> legislaturas = Map.of(19, new Meta.Periodo(LocalDate.of(2019, 3, 15), LocalDate.of(2023, 3, 14)),
                20, new Meta.Periodo(LocalDate.of(2023, 3, 15), LocalDate.of(2027, 1, 31)));
        var parlamentares = Json.FONTE.readTree("""
                [{"nuMatricula":300001,"listaLegislaturas":[20,19]},{"nuMatricula":300002,"listaLegislaturas":[19,18]},
                 {"nuMatricula":300003,"listaLegislaturas":[18]}]
                """);

        var meses = AlespPresenca.meses(parlamentares, legislaturas, LocalDate.of(2022, 1, 1), LocalDate.of(2026, 12, 3));

        assertEquals(60, meses.get("300001").size());
        assertEquals(YearMonth.of(2022, 1), meses.get("300001").getFirst());
        assertEquals(YearMonth.of(2026, 12), meses.get("300001").getLast());
        // Março de 2023 é das duas legislaturas e entra uma vez.
        assertEquals(15, meses.get("300002").size());
        assertEquals(YearMonth.of(2023, 3), meses.get("300002").getLast());
        assertFalse(meses.containsKey("300003"));
    }
}
