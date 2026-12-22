package etl;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import etl.Registros.Bancada;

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
    /** Lideranças que não são de partido, na ordem em que o site as mostra. */
    private static final List<String> LIDERANCAS = List.of("GOVERNO", "GOV", "MAIORIA", "MINORIA", "OPOSICAO");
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

    /**
     * Como doPartido, e a orientação do bloco parlamentar vale para os partidos dele (ADR-0146). A do próprio partido e a da
     * federação vêm antes, por serem mais específicas.
     */
    public static Casamento doPartido(String partido, Map<String, String> orientacoesPorBancada, Map<String, List<String>> partidosDoBloco) {
        Casamento proprio = doPartido(partido, orientacoesPorBancada);
        if (proprio != null || partido == null) {
            return proprio;
        }
        String alvo = chave(partido);
        for (var bloco : partidosDoBloco.entrySet()) {
            if (bloco.getValue().stream().anyMatch(p -> chave(p).equals(alvo))) {
                return new Casamento(bloco.getKey(), Texto.vazioParaNulo(orientacoesPorBancada.get(bloco.getKey())));
            }
        }
        return null;
    }

    /**
     * Todas as bancadas da votação: governo, maioria, minoria e oposição, e depois as outras em ordem alfabética. A ordem da
     * fonte muda de uma votação para outra.
     */
    public static List<Bancada> bancadas(Map<String, String> orientacoesPorBancada, Map<String, List<String>> partidosDoBloco) {
        return orientacoesPorBancada.entrySet().stream()
                .map(o -> new Bancada(o.getKey(), Texto.vazioParaNulo(o.getValue()), partidosDoBloco.get(o.getKey())))
                .sorted(Comparator.comparing((Bancada b) -> LIDERANCAS.contains(chave(b.bancada())) ? LIDERANCAS.indexOf(chave(b.bancada())) : LIDERANCAS.size())
                        .thenComparing(b -> Texto.normalizarNome(b.bancada())))
                .toList();
    }

    private static boolean mesmoPartido(String rotulo, String partido) {
        return rotulo.equals(partido) || (rotulo.length() >= PREFIXO_MINIMO && partido.startsWith(rotulo));
    }

    /** Sigla sem acento, caixa nem pontuação, com os apelidos das fontes resolvidos. */
    public static String chave(String nome) {
        String limpo = Texto.normalizarNome(nome).replaceAll("[^A-Z0-9]", "");
        return APELIDOS.getOrDefault(limpo, limpo);
    }
}
