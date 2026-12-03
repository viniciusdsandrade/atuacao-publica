package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import tools.jackson.databind.JsonNode;

/** Período da Mesa Diretora nas casas em SAPL, como a fonte registra (ADR-0106). */
final class SaplMesa {

    static final String ARQUIVO = "sessoes-legislativas.json";

    /** Datas de início e fim. Nulas quando a fonte não as dá. */
    record Periodo(LocalDate inicio, LocalDate fim) {
    }

    private static final Periodo SEM_DATA = new Periodo(null, null);

    private SaplMesa() {
    }

    static void fetch(Coleta coleta, String api) throws IOException, InterruptedException {
        coleta.obterOuVazio(api + "/parlamentares/sessaolegislativa/?page_size=100&format=json", ARQUIVO, "application/json",
                Politica.SEMANAL);
    }

    /** Sessões legislativas da casa, por id. */
    static Map<Integer, Periodo> sessoes(Contexto ctx, String fonte) {
        Map<Integer, Periodo> sessoes = new HashMap<>();
        Coleta.Arquivo arq = Coleta.metadados(ctx, fonte, ARQUIVO);
        if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
            return sessoes;
        }
        for (JsonNode s : Json.lista(Json.ler(Coleta.caminho(ctx, arq)).path("results"))) {
            sessoes.put(s.path("id").asInt(), new Periodo(data(s, "data_inicio"), data(s, "data_fim")));
        }
        return sessoes;
    }

    /** A Mesa sem data própria fica com a da sessão legislativa a que a fonte a liga. Sem nenhuma das duas, fica sem data. */
    static Periodo periodo(JsonNode mesa, Map<Integer, Periodo> sessoes) {
        LocalDate inicio = data(mesa, "data_inicio");
        if (inicio != null) {
            return new Periodo(inicio, data(mesa, "data_fim"));
        }
        return sessoes.getOrDefault(mesa.path("sessao_legislativa").asInt(0), SEM_DATA);
    }

    private static LocalDate data(JsonNode no, String campo) {
        String texto = Json.texto(no, campo);
        return texto == null || texto.isBlank() ? null : LocalDate.parse(texto);
    }
}
