package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import etl.Json;
import tools.jackson.databind.JsonNode;

/** Códigos e datas sintéticos. */
class SenadoTest {

    private static final LocalDate INICIO = LocalDate.of(2023, 2, 1);
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 31);

    private static JsonNode parlamentar(String codigo, String exercicios) {
        return Json.FONTE.readTree("""
                {"IdentificacaoParlamentar": {"CodigoParlamentar": "%s"},
                 "Mandatos": {"Mandato": {"Exercicios": %s}}}
                """.formatted(codigo, exercicios));
    }

    @Test
    void arquivoTemQuemExerceuDesde2023ENaoTemSuplenteQueNuncaAssumiu() {
        JsonNode atual = Json.FONTE.readTree("""
                {"IdentificacaoParlamentar": {"CodigoParlamentar": "1"}}
                """);
        JsonNode saiu = parlamentar("2", """
                {"Exercicio": [{"DataInicio": "2023-02-01", "DataFim": "2024-02-20", "DescricaoCausaAfastamento": "Renúncia"}]}""");
        JsonNode nuncaAssumiu = parlamentar("3", "null");
        JsonNode saiuAntes = parlamentar("4", """
                {"Exercicio": {"DataInicio": "2019-02-01", "DataFim": "2022-12-31"}}""");

        Map<String, JsonNode> membros = Senado.membros(List.of(atual), List.of(saiu, nuncaAssumiu, saiuAntes), INICIO, HOJE);

        assertEquals(List.of("1", "2"), List.copyOf(membros.keySet()));
        assertEquals("Fora de exercício desde 2024-02-20 (Renúncia)", Senado.situacaoDeQuemSaiu(saiu, INICIO, HOJE));
    }

    @Test
    void votacaoSemSequencialCasaPorDataEPlacarQuandoUnico() {
        List<JsonNode> votacoes = List.of(
                Json.FONTE.readTree("""
                        {"sequencialVotacao": 3554, "dataSessao": "2021-03-02",
                         "votos": [{"siglaVotoParlamentar": "Sim"}, {"siglaVotoParlamentar": "Não"}]}"""),
                Json.FONTE.readTree("""
                        {"sequencialVotacao": null, "dataSessao": "2021-03-03",
                         "votos": [{"siglaVotoParlamentar": "Sim"}, {"siglaVotoParlamentar": "Não"}, {"siglaVotoParlamentar": "Não"}]}"""),
                // Duas votações no mesmo dia com o mesmo placar (1 Sim, 0 Não): ambíguo, nenhuma recebe orientação.
                Json.FONTE.readTree("""
                        {"sequencialVotacao": null, "dataSessao": "2021-03-04",
                         "votos": [{"siglaVotoParlamentar": "Sim"}]}"""),
                Json.FONTE.readTree("""
                        {"sequencialVotacao": null, "dataSessao": "2021-03-04",
                         "votos": [{"siglaVotoParlamentar": "Sim"}]}"""));
        List<JsonNode> orientacoes = List.of(
                Json.FONTE.readTree("""
                        {"sequencialVotacao": 3554, "dataInicioVotacao": "2021-03-02T17:00:00",
                         "qtdVotosSim": 1, "qtdVotosNao": 1,
                         "orientacoesLideranca": [{"partido": "Governo", "voto": "SIM"}]}"""),
                Json.FONTE.readTree("""
                        {"sequencialVotacao": 3555, "dataInicioVotacao": "2021-03-03T18:00:00",
                         "qtdVotosSim": 1, "qtdVotosNao": 2,
                         "orientacoesLideranca": [{"partido": "Governo", "voto": "NÃO"}, {"partido": "PT", "voto": "SIM"}]}"""),
                Json.FONTE.readTree("""
                        {"sequencialVotacao": 3556, "dataInicioVotacao": "2021-03-04T19:00:00",
                         "qtdVotosSim": 1, "qtdVotosNao": 0,
                         "orientacoesLideranca": [{"partido": "Governo", "voto": "SIM"}]}"""));

        List<Map<String, String>> casadas = Senado.orientacoesDasVotacoes(votacoes, orientacoes);

        assertEquals(Map.of("Governo", "SIM"), casadas.get(0));
        assertEquals(Map.of("Governo", "NÃO", "PT", "SIM"), casadas.get(1));
        assertEquals(Map.of(), casadas.get(2));
        assertEquals(Map.of(), casadas.get(3));
    }
}
