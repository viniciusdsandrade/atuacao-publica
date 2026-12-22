package etl;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import tools.jackson.databind.JsonNode;

/**
 * Soma das despesas publicadas, por fonte e ano, comparada com a da publicação anterior (ADR-0160). A Câmara já trocou o sinal
 * de todos os valores de um dia para o outro, e o site publicou somas negativas.
 */
final class Somas {

    /** Abaixo disto, um estorno ou um lançamento só já muda muito a soma. */
    static final BigDecimal MINIMO_PARA_COMPARAR = new BigDecimal("100000");
    private static final BigDecimal PERDA_MAXIMA = new BigDecimal("0.80");
    private static final BigDecimal AUMENTO_MAXIMO = new BigDecimal("1.50");

    /** O aviso é "aumentou", "negativa" ou null. A soma anterior é null na primeira publicação da fonte ou do ano. */
    record Linha(String fonteId, int ano, int registros, BigDecimal soma, BigDecimal somaAntes, String aviso) {
    }

    /** Soma que impede a publicação. O motivo é "negativa" ou "encolheu". */
    record Problema(String fonteId, int ano, BigDecimal antes, BigDecimal agora, String motivo) {
    }

    private record Chave(String fonteId, int ano) implements Comparable<Chave> {

        @Override
        public int compareTo(Chave outra) {
            int porFonte = fonteId.compareTo(outra.fonteId);
            return porFonte != 0 ? porFonte : Integer.compare(ano, outra.ano);
        }
    }

    private final int anoCorrente;
    private final Map<Chave, BigDecimal> antes = new TreeMap<>();
    private final Map<Chave, BigDecimal> somas = new TreeMap<>();
    private final Map<Chave, Integer> registros = new TreeMap<>();

    /** Lê a publicação anterior em {@code arquivo}, se houver. */
    Somas(int anoCorrente, Path arquivo) {
        this.anoCorrente = anoCorrente;
        if (Files.exists(arquivo)) {
            for (JsonNode linha : Json.ler(arquivo).path("somas")) {
                antes.put(new Chave(Json.texto(linha, "fonte_id"), linha.get("ano").asInt()), linha.get("soma").decimalValue());
            }
        }
    }

    void ler(List<JsonNode> despesas) {
        for (JsonNode d : despesas) {
            if (d.hasNonNull("fonte_id") && d.hasNonNull("ano") && d.hasNonNull("valor")) {
                Chave chave = new Chave(Json.texto(d, "fonte_id"), d.get("ano").asInt());
                somas.merge(chave, d.get("valor").decimalValue(), BigDecimal::add);
                registros.merge(chave, 1, Integer::sum);
            }
        }
    }

    /** O que impede a publicação, fora as fontes liberadas em ETL_ACEITAR_SOMAS. */
    List<Problema> problemas(Set<String> aceitas) {
        List<Problema> problemas = new ArrayList<>();
        Map<Chave, BigDecimal> todas = new TreeMap<>(antes);
        todas.replaceAll((chave, valor) -> BigDecimal.ZERO);
        todas.putAll(somas);
        todas.forEach((chave, agora) -> {
            BigDecimal anterior = antes.get(chave);
            String motivo = null;
            if (agora.compareTo(MINIMO_PARA_COMPARAR.negate()) <= 0) {
                motivo = "negativa";
            } else if (comparavel(anterior) && agora.compareTo(anterior.multiply(PERDA_MAXIMA)) < 0) {
                motivo = "encolheu";
            }
            if (motivo != null && !aceitas.contains(chave.fonteId())) {
                problemas.add(new Problema(chave.fonteId(), chave.ano(), anterior, agora, motivo));
            }
        });
        return problemas;
    }

    /**
     * O ano corrente cresce por natureza. O fechado que cresce muito é carga nova ou registro repetido: o alerta pede conferência.
     * A soma negativa pequena também só avisa: em janeiro, o primeiro lançamento do ano pode ser um estorno.
     */
    List<Linha> linhas() {
        List<Linha> linhas = new ArrayList<>();
        somas.forEach((chave, soma) -> {
            BigDecimal anterior = antes.get(chave);
            boolean aumentou = chave.ano() < anoCorrente && comparavel(anterior) && soma.compareTo(anterior.multiply(AUMENTO_MAXIMO)) > 0;
            linhas.add(new Linha(chave.fonteId(), chave.ano(), registros.get(chave), soma, anterior,
                    soma.signum() < 0 ? "negativa" : aumentou ? "aumentou" : null));
        });
        return linhas;
    }

    private static boolean comparavel(BigDecimal anterior) {
        return anterior != null && anterior.compareTo(MINIMO_PARA_COMPARAR) >= 0;
    }
}
