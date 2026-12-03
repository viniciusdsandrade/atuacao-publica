package etl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/**
 * Nomes que a fonte escreve e que o adaptador ligou, ou não, a um perfil, por mês do registro (ADR-0117). O autor que não é
 * parlamentar também conta: o alerta olha a mudança da proporção, e não a proporção.
 */
public final class Ligacao {

    private final String fonteId;
    private final String bloco;
    private final Map<YearMonth, int[]> porMes = new TreeMap<>();
    private int semPerfil;

    public Ligacao(String fonteId, String bloco) {
        this.fonteId = fonteId;
        this.bloco = bloco;
    }

    /** Conta o nome e devolve o identificador que o adaptador achou, ou nulo. Sem data, o nome não entra em mês nenhum. */
    public <T> T contar(String data, T id) {
        if (id == null) {
            semPerfil++;
        }
        YearMonth mes = mes(data);
        if (mes != null) {
            porMes.computeIfAbsent(mes, k -> new int[2])[id == null ? 1 : 0]++;
        }
        return id;
    }

    /** Nomes sem perfil desde o começo, com e sem data. */
    public int semPerfil() {
        return semPerfil;
    }

    /** Grava em normalizado/{fonte}/ligacao, para o publish. */
    public void gravar(Contexto ctx, String fonte) {
        ArrayNode meses = Json.SAIDA.createArrayNode();
        porMes.forEach((mes, n) -> meses.addObject().put("mes", mes.toString()).put("ligados", n[0]).put("sem_perfil", n[1]));
        Json.gravar(ctx.normalizado().resolve(fonte).resolve("ligacao").resolve(fonteId + "-" + bloco + ".json"),
                Json.SAIDA.createObjectNode().put("fonte_id", fonteId).put("bloco", bloco).set("meses", meses));
    }

    /** Contagens de todas as fontes normalizadas. */
    static List<Ligacao> todas(Contexto ctx) {
        List<Ligacao> lista = new ArrayList<>();
        if (!Files.isDirectory(ctx.normalizado())) {
            return lista;
        }
        try (Stream<Path> arquivos = Files.find(ctx.normalizado(), 3, (p, a) -> a.isRegularFile() && p.getParent().endsWith("ligacao")
                && p.toString().endsWith(".json"))) {
            for (Path arquivo : arquivos.sorted().toList()) {
                JsonNode no = Json.ler(arquivo);
                Ligacao ligacao = new Ligacao(Json.texto(no, "fonte_id"), Json.texto(no, "bloco"));
                for (JsonNode m : no.path("meses")) {
                    ligacao.porMes.put(YearMonth.parse(Json.texto(m, "mes")), new int[] {m.path("ligados").asInt(), m.path("sem_perfil").asInt()});
                }
                lista.add(ligacao);
            }
        } catch (IOException e) {
            throw new IllegalStateException("ligação de nomes ilegível: " + e.getMessage(), e);
        }
        return lista;
    }

    String fonteId() {
        return fonteId;
    }

    String bloco() {
        return bloco;
    }

    /** Percentual de nomes sem perfil entre dois meses, com os dois dentro. Nulo com menos nomes que o mínimo. */
    Integer semPerfil(YearMonth de, YearMonth ate, int minimo) {
        int ligados = 0;
        int sem = 0;
        for (var mes : porMes.entrySet()) {
            if (!mes.getKey().isBefore(de) && !mes.getKey().isAfter(ate)) {
                ligados += mes.getValue()[0];
                sem += mes.getValue()[1];
            }
        }
        return ligados + sem < minimo ? null : Math.round(100f * sem / (ligados + sem));
    }

    private static YearMonth mes(String data) {
        if (data == null || data.length() < 7) {
            return null;
        }
        try {
            return YearMonth.parse(data.substring(0, 7));
        } catch (DateTimeException e) {
            return null;
        }
    }
}
