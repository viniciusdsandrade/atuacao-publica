package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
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
    void classeDoProcessoLevaAsDeCima(@TempDir Path tmp) {
        Contexto ctx = new Contexto(tmp, tmp, null, null, Instant.parse("2026-11-06T03:10:00Z"), null);
        assertNull(Senado.temasDosProcessos(ctx), "sem a árvore, não dá para dizer que o processo está sem classe");

        bruto(ctx, "classes.json", """
                [{"codigo": 1, "nome": "Política Social", "filhos": [
                    {"codigo": 2, "nome": "Educação", "filhos": []},
                    {"codigo": 3, "nome": "Saúde", "filhos": [{"codigo": 4, "nome": "Saúde Pública", "filhos": []}]}]},
                 {"codigo": 5, "nome": "Meio Ambiente", "filhos": []}]""", ctx.agora());
        bruto(ctx, "classes/2/deliberados.json", "[{\"id\": 77}]", ctx.agora());
        bruto(ctx, "classes/4/tramitando.json", "[{\"id\": 77}, {\"id\": 88}]", Instant.parse("2026-11-01T03:00:00Z"));
        bruto(ctx, "classes/5/deliberados.json", "[]", ctx.agora());

        Map<String, Senado.TemasDoProcesso> temas = Senado.temasDosProcessos(ctx);

        assertEquals(Set.of("77", "88"), temas.keySet());
        assertEquals(List.of("Política Social", "Educação", "Saúde", "Saúde Pública"), List.copyOf(temas.get("77").nomes()));
        assertEquals(Instant.parse("2026-11-01T03:00:00Z"), temas.get("77").capturadoEm(), "vale a captura mais antiga entre as duas classes");
    }

    @Test
    void enderecoDosTemasEODaPaginaQueOsMostra() {
        assertEquals("https://www25.senado.leg.br/web/atividade/materias/-/materia/10", Senado.ondeVerOsTemas("PLP", "10", "99"));
        // A página da medida provisória é do Congresso, sem o assunto.
        assertEquals("https://legis.senado.leg.br/dadosabertos/processo/99", Senado.ondeVerOsTemas("MPV", "20", "99"));
    }

    private static void bruto(Contexto ctx, String caminho, String json, Instant capturadoEm) {
        Path arquivo = ctx.raw().resolve("senado").resolve(caminho);
        Json.gravar(arquivo, Json.FONTE.readTree(json));
        Json.gravar(arquivo.resolveSibling(arquivo.getFileName() + ".meta.json"),
                new Coleta.Arquivo("https://exemplo.invalid/" + caminho, "raw/senado/" + caminho, "hash", 1, capturadoEm));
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
