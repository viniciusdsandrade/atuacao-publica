package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SaplMandatoTest {

    private static final LocalDate FIM = LocalDate.of(2026, 12, 31);

    @Test
    void depoisDoFimDaLegislaturaValeOFimDela() {
        List<LocalDate> fins = Arrays.asList(FIM, LocalDate.of(2024, 12, 16), null);
        assertEquals(LocalDate.of(2026, 12, 3), SaplMandato.referencia(LocalDate.of(2026, 12, 3), fins));
        assertEquals(FIM, SaplMandato.referencia(FIM, fins));
        // Em 1º de janeiro, o mandato até 31 de dezembro ainda alcança a referência. O encerrado em 2024, não.
        assertEquals(FIM, SaplMandato.referencia(LocalDate.of(2027, 1, 1), fins));
        assertEquals(LocalDate.of(2027, 1, 1), SaplMandato.referencia(LocalDate.of(2027, 1, 1), List.of()));
    }
}
