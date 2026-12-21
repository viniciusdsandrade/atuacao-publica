package etl.fontes;

import java.util.HashMap;
import java.util.Map;

/**
 * Matéria de cada votação da Câmara (ADR-0144). A fonte não diz o que foi votado: lista os objetos possíveis, que costumam ser
 * todos os requerimentos, pareceres e emendas da matéria. O começo do id da votação é o id da matéria em tramitação.
 */
final class MateriaDaVotacao {

    private static final String SETA = " => ";

    private final Map<String, String> nomes;
    private final Map<String, String> proprias = new HashMap<>();
    private final Map<String, Map<String, Integer>> alvos = new HashMap<>();

    /** @param nomes identificação por id da proposição, para a votação sem objeto na fonte */
    MateriaDaVotacao(Map<String, String> nomes) {
        this.nomes = nomes;
    }

    /** "2192459-640" é uma votação da matéria 2192459. */
    static String idDaMateria(String idVotacao) {
        int hifen = idVotacao.indexOf('-');
        return hifen < 0 ? idVotacao : idVotacao.substring(0, hifen);
    }

    /** Objeto possível de uma votação. O título "EMP 1/2019 => PL 5029/2019" traz a matéria depois da seta. */
    void objeto(String idVotacao, String idProposicao, String titulo) {
        if (titulo == null) {
            return;
        }
        if (idDaMateria(idVotacao).equals(idProposicao)) {
            proprias.put(idVotacao, titulo);
            return;
        }
        int seta = titulo.lastIndexOf(SETA);
        if (seta >= 0) {
            alvos.computeIfAbsent(idVotacao, k -> new HashMap<>())
                    .merge(titulo.substring(seta + SETA.length()).strip(), 1, Integer::sum);
        }
    }

    /** Um objeto isolado pode apontar para matéria apensada: vale o alvo da maioria. Sem maioria, a votação fica sem nome. */
    String de(String idVotacao) {
        String propria = proprias.get(idVotacao);
        if (propria != null) {
            return propria;
        }
        Map<String, Integer> dela = alvos.getOrDefault(idVotacao, Map.of());
        int total = 0;
        for (int n : dela.values()) {
            total += n;
        }
        for (var alvo : dela.entrySet()) {
            if (alvo.getValue() * 2 > total) {
                return alvo.getKey();
            }
        }
        return nomes.get(idDaMateria(idVotacao));
    }
}
