package etl.fontes;

import java.time.LocalDate;
import java.util.List;

/** Exercício do mandato nas casas em SAPL. */
final class SaplMandato {

    private SaplMandato() {
    }

    /**
     * Data que o fim do mandato precisa alcançar para a pessoa ativa estar no cargo: hoje ou, se a legislatura já acabou na
     * fonte, o fim dela. No PI e em RR, a fonte encerra os mandatos em 31 de dezembro, antes da posse dos sucessores. Quem
     * está no cargo segue nele até a posse, e é o publish que confere essa data (ADR-0071).
     */
    static LocalDate referencia(LocalDate hoje, List<LocalDate> fins) {
        LocalDate ultimo = null;
        for (LocalDate fim : fins) {
            if (fim != null && (ultimo == null || fim.isAfter(ultimo))) {
                ultimo = fim;
            }
        }
        return ultimo == null || ultimo.isAfter(hoje) ? hoje : ultimo;
    }
}
