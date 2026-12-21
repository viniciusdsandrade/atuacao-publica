package etl;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Casa o partido do parlamentar com a bancada que orientou o voto (docs/METODOLOGIA.md).
 * Vale partido igual, partido dentro do nome de federação ("Fdr PT-PCdoB-PV") e rótulo truncado pela fonte.
 */
public final class Orientacao {

    /** Rótulos da fonte que designam o mesmo partido com outro nome ou abreviação vista no Senado/Câmara. */
    private static final Map<String, String> APELIDOS = Map.of(
            "PROGRESSISTAS", "PP",
            "PROGRES", "PP",
            "PODEMOS", "PODE",
            "REPUBLICA", "REPUBLICANOS",
            "UNIAOBRASIL", "UNIAO");
    /** Rótulos da liderança do governo: "Governo" (Senado e Câmara desde 2023) e "GOV." (Câmara de 2019 a 2022, ADR-0139). */
    private static final Set<String> GOVERNO = Set.of("GOVERNO", "GOV");
    private static final int PREFIXO_MINIMO = 6;

    public record Casamento(String bancada, String orientacao) {
    }

    private Orientacao() {
    }

    /** Orientação da bancada do governo, ou null quando não há orientação registrada. */
    public static String doGoverno(Map<String, String> orientacoesPorBancada) {
        for (var item : orientacoesPorBancada.entrySet()) {
            if (item.getKey() != null && GOVERNO.contains(chave(item.getKey()))) {
                String valor = Texto.vazioParaNulo(item.getValue());
                if (valor != null) {
                    return valor;
                }
            }
        }
        return null;
    }

    /** Orientação da bancada do partido, ou null quando nenhuma bancada corresponde ao partido. */
    public static Casamento doPartido(String partido, Map<String, String> orientacoesPorBancada) {
        if (partido == null) {
            return null;
        }
        String alvo = chave(partido);
        for (var item : orientacoesPorBancada.entrySet()) {
            String bancada = item.getKey();
            boolean casa;
            if (bancada.toUpperCase(Locale.ROOT).startsWith("FDR ")) {
                casa = false;
                for (String componente : bancada.substring(4).split("-")) {
                    casa |= mesmoPartido(chave(componente), alvo);
                }
            } else {
                casa = mesmoPartido(chave(bancada), alvo);
            }
            if (casa) {
                return new Casamento(bancada, Texto.vazioParaNulo(item.getValue()));
            }
        }
        return null;
    }

    private static boolean mesmoPartido(String rotulo, String partido) {
        return rotulo.equals(partido) || (rotulo.length() >= PREFIXO_MINIMO && partido.startsWith(rotulo));
    }

    private static String chave(String nome) {
        String limpo = Texto.normalizarNome(nome).replaceAll("[^A-Z0-9]", "");
        return APELIDOS.getOrDefault(limpo, limpo);
    }
}
