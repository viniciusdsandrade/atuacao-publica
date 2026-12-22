package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Prov;

/** Mesa Diretora da ALEMA em cada sessão legislativa, pela API pública do sistema legislativo (ADR-0119). */
final class AlemaMesa {

    private static final String SESSOES = "mesa/sessoes.json";
    private static final String SESSOES_DA_SEGUINTE = "mesa/sessoes-seguinte.json";
    private static final String JSON = "application/json";

    private AlemaMesa() {
    }

    static void coletar(Contexto ctx, Coleta coleta) throws IOException, InterruptedException {
        coleta.obterOpcional(AlemaProposicoes.API + "legislative-session/filter/legislature/" + Alema.NUMERO_LEGISLATURA, SESSOES, JSON,
                Politica.SEMANAL);
        LegislaturaSeguinte seguinte = LegislaturaSeguinte.da(ctx, Alema.UF, Alema.NUMERO_LEGISLATURA, Alema.FIM_LEG_20);
        if (seguinte != null && seguinte.comecou(ctx.hoje())) {
            coleta.obterOpcional(AlemaProposicoes.API + "legislative-session/filter/legislature/" + seguinte.numero(), SESSOES_DA_SEGUINTE,
                    JSON, Politica.SEMANAL);
        }
        for (JsonNode sessao : sessoes(ctx)) {
            int idSessao = sessao.path("id").asInt();
            coleta.obterOpcional(AlemaProposicoes.API + "board-directors/filter/legislative-session/" + idSessao, daSessao(idSessao), JSON,
                    Politica.SEMANAL);
            for (JsonNode mesa : lista(ctx, daSessao(idSessao))) {
                int idMesa = mesa.path("id").asInt();
                coleta.obterOpcional(AlemaProposicoes.API + "composition-board-directors/filter/board-directors/" + idMesa,
                        composicao(idMesa), JSON, Politica.SEMANAL);
            }
        }
    }

    private static List<JsonNode> sessoes(Contexto ctx) {
        List<JsonNode> sessoes = new ArrayList<>();
        lista(ctx, SESSOES).forEach(sessoes::add);
        lista(ctx, SESSOES_DA_SEGUINTE).forEach(sessoes::add);
        return sessoes;
    }

    /** Cargos na Mesa por deputado, com o período da sessão legislativa. */
    static Map<String, List<OrgaoOuFrente>> porDeputado(Contexto ctx, AutoriaPorNome nomes) {
        Map<String, List<OrgaoOuFrente>> porDeputado = new HashMap<>();
        Set<String> semPerfil = new TreeSet<>();
        for (JsonNode sessao : sessoes(ctx)) {
            for (JsonNode mesa : lista(ctx, daSessao(sessao.path("id").asInt()))) {
                String arquivo = composicao(mesa.path("id").asInt());
                for (JsonNode membro : lista(ctx, arquivo)) {
                    String nome = Json.texto(membro, "parliamentaryName");
                    String id = nomes.id(nome);
                    if (id == null) {
                        semPerfil.add(nome);
                        continue;
                    }
                    Coleta.Arquivo origem = Coleta.metadados(ctx, "alema", arquivo);
                    porDeputado.computeIfAbsent(id, k -> new ArrayList<>()).add(new OrgaoOuFrente("orgao", "Mesa Diretora", null,
                            Json.texto(membro, "positionBoardDescription"), Sapl.data(Json.texto(sessao, "startDate")),
                            Sapl.data(Json.texto(sessao, "endDate")), Prov.de(Alema.FONTE_MESA_DIRETORA, origem.url(), origem)));
                }
            }
        }
        if (!semPerfil.isEmpty()) {
            System.out.println("alema: membros da Mesa sem perfil: " + String.join(", ", semPerfil));
        }
        return porDeputado;
    }

    private static List<JsonNode> lista(Contexto ctx, String arquivo) {
        Coleta.Arquivo noCache = Coleta.metadados(ctx, "alema", arquivo);
        if (noCache == null || !Files.exists(Coleta.caminho(ctx, noCache))) {
            return List.of();
        }
        JsonNode resposta = Json.ler(Coleta.caminho(ctx, noCache));
        return resposta.isArray() ? Json.lista(resposta) : List.of();
    }

    private static String daSessao(int idSessao) {
        return "mesa/sessao-" + idSessao + ".json";
    }

    private static String composicao(int idMesa) {
        return "mesa/composicao-" + idMesa + ".json";
    }
}
