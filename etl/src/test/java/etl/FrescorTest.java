package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

class FrescorTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 3);

    private static ObjectNode registro(String campo, String data) {
        ObjectNode r = Json.SAIDA.createObjectNode().put("fonte_id", "casa-x").put("capturado_em", "2026-12-03T06:40:00Z");
        r.put(campo, data);
        return r;
    }

    private static ObjectNode despesa(String data, int ano, int mes) {
        return registro("data", data).put("ano", ano).put("mes", mes);
    }

    /** Um registro por semana, de uma data até outra. */
    private static List<JsonNode> semanais(String campo, LocalDate de, LocalDate ate) {
        List<JsonNode> lista = new ArrayList<>();
        for (LocalDate d = de; !d.isAfter(ate); d = d.plusWeeks(1)) {
            lista.add(registro(campo, d.toString()));
        }
        return lista;
    }

    /** Só os registros da publicação anterior, por fonte e bloco. */
    private static Map<String, Frescor.Anterior> registrosAntes(Object... chaveEQuantidade) {
        Map<String, Frescor.Anterior> antes = new java.util.HashMap<>();
        for (int i = 0; i < chaveEQuantidade.length; i += 2) {
            antes.put((String) chaveEQuantidade[i], new Frescor.Anterior((Integer) chaveEQuantidade[i + 1], Map.of()));
        }
        return antes;
    }

    private static Frescor.Linha linha(String bloco, List<JsonNode> registros) {
        Frescor f = new Frescor(HOJE);
        f.contar(bloco, registros);
        return f.linhas(List.of(), Map.of()).getFirst();
    }

    @Test
    void avisaQuandoOSilencioPassaDoMaiorIntervaloDaPropriaFonte() {
        List<JsonNode> comRecesso = semanais("data", LocalDate.of(2025, 2, 4), LocalDate.of(2025, 12, 16));
        comRecesso.addAll(semanais("data", LocalDate.of(2026, 2, 10), LocalDate.of(2026, 9, 22)));
        assertEquals(List.of(Frescor.PARADO), linha("votos", comRecesso).avisos());

        comRecesso.add(registro("data", "2026-09-23"));
        Frescor.Linha noLimite = linha("votos", comRecesso);
        // Recesso de 56 dias, mais 15 de folga: 71 dias de silêncio ainda cabem.
        assertEquals(71, noLimite.limiteDias());
        assertEquals(71, noLimite.diasSemRegistro());
        assertEquals(List.of(), noLimite.avisos());
    }

    @Test
    void semRecessoNaHistoriaValeOPisoEODeDespesaEMaior() {
        List<JsonNode> votos = semanais("data", LocalDate.of(2026, 2, 3), LocalDate.of(2026, 10, 13));
        assertEquals(45, linha("votos", votos).limiteDias());
        assertEquals(List.of(Frescor.PARADO), linha("votos", votos).avisos());

        Frescor.Linha gastos = linha("despesas", List.of(despesa(null, 2026, 7), despesa(null, 2026, 8), despesa(null, 2026, 9)));
        assertEquals(LocalDate.of(2026, 9, 1), gastos.ultimaData());
        assertEquals(120, gastos.limiteDias());
        assertEquals(List.of(), gastos.avisos());
        // O mês inválido cai na validação do perfil, e não derruba a publicação inteira.
        assertNull(linha("despesas", List.of(despesa(null, 2026, 0))).ultimaData());
    }

    @Test
    void intervaloDeAnosAtrasNaoAlargaOLimite() {
        List<JsonNode> votos = new ArrayList<>(List.of(registro("data", "2022-01-04"), registro("data", "2022-12-13")));
        votos.addAll(semanais("data", LocalDate.of(2023, 2, 7), LocalDate.of(2026, 12, 1)));
        assertEquals(45, linha("votos", votos).limiteDias());
    }

    @Test
    void dataFuturaNaoEscondeBlocoParado() {
        List<JsonNode> agenda = semanais("data", LocalDate.of(2026, 1, 6), LocalDate.of(2026, 8, 25));
        agenda.add(registro("data", "2027-06-20"));
        Frescor.Linha l = linha("agenda_oficial", agenda);
        assertEquals(LocalDate.of(2026, 8, 25), l.ultimaData());
        assertEquals(0, l.datasImpossiveis(), "compromisso pode estar marcado para depois");
        assertEquals(List.of(Frescor.PARADO), l.avisos());
        assertEquals(0, linha("eventos", agenda).datasImpossiveis(), "sessão também");
    }

    @Test
    void despesaDeDataImpossivelSaiSemADataEFicaNoMes() {
        ObjectNode futura = despesa("4202-04-30", 2026, 4);
        ObjectNode antiga = despesa("2002-05-02", 2022, 5);
        ObjectNode reembolso = despesa("2021-12-20", 2022, 1);
        ObjectNode certa = despesa("2026-10-08", 2026, 10);
        ObjectNode longe = despesa("2026-11-20", 2016, 11);
        ObjectNode doDiaSeguinte = despesa("2026-12-04", 2026, 12);
        ObjectNode deDoisDiasDepois = despesa("2026-12-05", 2026, 1);
        Frescor.Linha l = linha("despesas", List.of(futura, antiga, reembolso, certa, longe, doDiaSeguinte, deDoisDiasDepois));

        assertEquals(4, l.datasImpossiveis());
        assertNull(Json.texto(deDoisDiasDepois, "data"));
        assertEquals("2026-12-04", Json.texto(doDiaSeguinte, "data"), "um dia de diferença de fuso");
        assertNull(Json.texto(futura, "data"));
        assertNull(Json.texto(antiga, "data"));
        assertEquals("2021-12-20", Json.texto(reembolso, "data"));
        assertEquals("2026-10-08", Json.texto(certa, "data"));
        assertEquals(LocalDate.of(2026, 10, 8), l.ultimaData());
    }

    @Test
    void proposicaoDeDataImpossivelPerdeADataEODecretoFicaComADele() {
        ObjectNode proposicao = registro("data_apresentacao", "2086-03-18");
        // Protocolo do recesso, com a data da volta: 60 dias depois da captura ainda valem.
        ObjectNode daVoltaDoRecesso = registro("data_apresentacao", "2027-02-01");
        ObjectNode doDiaSeguinte = registro("data_apresentacao", "2027-02-02");
        assertEquals(2, linha("proposicoes", List.of(proposicao, daVoltaDoRecesso, doDiaSeguinte)).datasImpossiveis());
        assertNull(Json.texto(proposicao, "data_apresentacao"));
        assertNull(Json.texto(doDiaSeguinte, "data_apresentacao"));
        assertEquals("2027-02-01", Json.texto(daVoltaDoRecesso, "data_apresentacao"));

        // O ato sem data sairia das listas do ano: fica com a da fonte, e só conta.
        ObjectNode decreto = registro("data", "2062-12-13");
        assertEquals(1, linha("atos_normativos", List.of(decreto)).datasImpossiveis());
        assertEquals("2062-12-13", Json.texto(decreto, "data"));
    }

    private static List<String> avisosDeDatas(int certas, int impossiveis) {
        List<JsonNode> registros = new ArrayList<>();
        for (int i = 0; i < certas; i++) {
            registros.add(registro("data_apresentacao", "2026-12-01"));
        }
        for (int i = 0; i < impossiveis; i++) {
            registros.add(registro("data_apresentacao", "2086-03-18"));
        }
        return linha("proposicoes", registros).avisos();
    }

    @Test
    void datasImpossiveisAvisamEmProporcao() {
        assertEquals(List.of(Frescor.DATAS), avisosDeDatas(100, 10));
        assertEquals(List.of(), avisosDeDatas(100, 9), "menos de 10 casos");
        assertEquals(List.of(Frescor.DATAS), avisosDeDatas(990, 10));
        assertEquals(List.of(), avisosDeDatas(991, 10), "menos de 1%");
    }

    @Test
    void blocoQueEncolheOuSomeAvisa() {
        Frescor f = new Frescor(HOJE);
        f.contar("votos", List.of(registro("data", "2026-12-01"), registro("data", "2026-12-02")));
        List<Frescor.Linha> linhas = f.linhas(List.of(), registrosAntes("casa-x|votos", 2, "casa-y|eventos", 100, "casa-z|votos", 99, "casa-w|votos", 0));

        assertEquals(3, linhas.size(), "o que já estava em zero não volta");
        assertEquals(List.of(), linhas.get(0).avisos());
        assertEquals(List.of(Frescor.ENCOLHEU), linhas.get(1).avisos());
        assertEquals("casa-y", linhas.get(1).fonteId());
        assertEquals(0, linhas.get(1).registros());
        assertEquals(List.of(), linhas.get(2).avisos(), "bloco pequeno oscila");
    }

    @Test
    void encolherUmQuintoAindaNaoAvisa() {
        Frescor f = new Frescor(HOJE);
        List<JsonNode> votos = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            votos.add(registro("data", "2026-12-01"));
        }
        f.contar("votos", votos);
        assertEquals(List.of(), f.linhas(List.of(), registrosAntes("casa-x|votos", 100)).getFirst().avisos());
        assertEquals(List.of(Frescor.ENCOLHEU), f.linhas(List.of(), registrosAntes("casa-x|votos", 101)).getFirst().avisos());
    }

    private static Ligacao ligacao(int antesLigados, int antesSem, int agoraLigados, int agoraSem) {
        Ligacao l = new Ligacao("casa-x", "proposicoes");
        int[][] partes = {{antesLigados, antesSem}, {agoraLigados, agoraSem}};
        String[] meses = {"2026-05-10", "2026-11-10"};
        for (int p = 0; p < 2; p++) {
            for (int i = 0; i < partes[p][0]; i++) {
                assertEquals("id", l.contar(meses[p], "id"));
            }
            for (int i = 0; i < partes[p][1]; i++) {
                assertNull(l.contar(meses[p], null));
            }
        }
        return l;
    }

    private static List<String> avisosDeNomes(Ligacao ligacao) {
        Frescor f = new Frescor(HOJE);
        f.contar("proposicoes", List.of(registro("data_apresentacao", "2026-12-01")));
        return f.linhas(List.of(ligacao), Map.of()).getFirst().avisos();
    }

    @Test
    void avisaQuandoOsNomesDeixamDeCasar() {
        assertEquals(List.of(Frescor.NOMES), avisosDeNomes(ligacao(80, 20, 55, 45)));
        assertEquals(List.of(), avisosDeNomes(ligacao(80, 20, 56, 44)), "a proporção subiu menos de 25 pontos");
        assertEquals(List.of(), avisosDeNomes(ligacao(20, 80, 10, 90)), "proporção alta de sempre: autor que não é deputado");
        assertEquals(List.of(), avisosDeNomes(ligacao(80, 20, 0, 29)), "poucos nomes");
    }

    @Test
    void ligacaoVoltaDoArquivo(@TempDir Path dados) {
        Contexto ctx = new Contexto(Path.of(".."), dados, null, null, Instant.parse("2026-12-03T06:40:00Z"), null);
        Ligacao l = new Ligacao("casa-x", "votos");
        l.contar("2026-11-10", "id");
        l.contar("2026-11-12", null);
        l.contar("2026-11", null);
        l.contar(null, null);
        l.contar("2026", null);
        l.contar("sem data", null);
        l.gravar(ctx, "casa");
        new Ligacao("casa-x", "eventos").gravar(ctx, "casa");
        Json.gravar(dados.resolve("normalizado/casa/blocos/ligacao.json"), Json.SAIDA.createObjectNode());

        assertEquals(5, l.semPerfil());
        List<Ligacao> todas = Ligacao.todas(ctx);
        assertEquals(2, todas.size());
        assertEquals("casa-x", todas.getLast().fonteId());
        assertEquals("votos", todas.getLast().bloco());
        YearMonth novembro = YearMonth.of(2026, 11);
        assertEquals(67, todas.getLast().semPerfil(novembro, novembro, 3));
        assertNull(todas.getLast().semPerfil(novembro, novembro, 4));
        assertTrue(Ligacao.todas(new Contexto(Path.of(".."), dados.resolve("vazio"), null, null, Instant.now(), null)).isEmpty());
    }

    @Test
    void anterioresVemDaUltimaPublicacao(@TempDir Path pasta) {
        Path arquivo = pasta.resolve("frescor.json");
        assertEquals(Map.of(), Frescor.anteriores(arquivo));
        Frescor f = new Frescor(HOJE);
        f.contar("votos", List.of(registro("data", "2026-12-01").put("situacao", "").putNull("tipo")));
        Json.gravar(arquivo, Json.SAIDA.createObjectNode().set("blocos", Json.arvore(f.linhas(List.of(), Map.of()))));
        assertEquals(Map.of("casa-x|votos", new Frescor.Anterior(1, Map.of("fonte_id", 1, "capturado_em", 1, "data", 1))),
                Frescor.anteriores(arquivo));
        // O arquivo de antes do ADR-0129 não tem os campos preenchidos.
        Json.gravar(arquivo, Json.SAIDA.createObjectNode().set("blocos", Json.SAIDA.createArrayNode()
                .add(Json.SAIDA.createObjectNode().put("fonte_id", "casa-x").put("bloco", "votos").put("registros", 7))));
        assertEquals(Map.of("casa-x|votos", new Frescor.Anterior(7, Map.of())), Frescor.anteriores(arquivo));
    }

    /** Proposições da fonte, com a situação preenchida nas primeiras. */
    private static List<JsonNode> proposicoes(int total, int comSituacao) {
        List<JsonNode> lista = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            ObjectNode r = registro("data_apresentacao", "2026-12-01");
            if (i < comSituacao) {
                r.put("situacao", "Aguardando parecer");
            } else if (i % 2 == 0) {
                r.putNull("situacao");
            } else {
                r.put("situacao", " ");
            }
            r.set("temas", i < comSituacao ? Json.SAIDA.createArrayNode().add("saúde") : Json.SAIDA.createArrayNode());
            lista.add(r);
        }
        return lista;
    }

    private static Frescor.Linha esvaziou(int total, int comSituacao, Frescor.Anterior anterior) {
        Frescor f = new Frescor(HOJE);
        f.contar("proposicoes", proposicoes(total, comSituacao));
        return f.linhas(List.of(), Map.of("casa-x|proposicoes", anterior)).getFirst();
    }

    @Test
    void campoQueEsvaziaSemOBlocoEncolherAvisa() {
        // A ALMT: a situação sumiu das proposições, e a contagem não mudou (ADR-0124).
        Frescor.Linha l = esvaziou(1000, 20, new Frescor.Anterior(1000, Map.of("situacao", 990, "temas", 990, "fonte_id", 1000)));
        assertEquals(List.of(Frescor.ESVAZIOU), l.avisos());
        assertEquals(List.of(new Frescor.Esvaziado("situacao", 1000, 990, 1000, 20), new Frescor.Esvaziado("temas", 1000, 990, 1000, 20)),
                l.camposEsvaziados());
        assertEquals(Map.of("situacao", 20, "temas", 20, "fonte_id", 1000, "capturado_em", 1000, "data_apresentacao", 1000), l.preenchidos());
        assertEquals(List.of("capturado_em", "data_apresentacao", "fonte_id", "situacao", "temas"), List.copyOf(l.preenchidos().keySet()),
                "na ordem dos nomes: o arquivo publicado não muda entre duas execuções iguais");
    }

    @Test
    void campoQueEsvaziaPelaParcelaEOuPouco() {
        Frescor.Anterior antes = new Frescor.Anterior(1000, Map.of("situacao", 500));
        assertEquals(List.of(), esvaziou(1000, 400, antes).avisos(), "quatro quintos da parcela de antes ainda não avisam");
        assertEquals(List.of(Frescor.ESVAZIOU), esvaziou(1000, 399, antes).avisos());
        // A parcela, e não a contagem: o bloco que dobrou com os novos registros sem a situação esvaziou.
        assertEquals(List.of(Frescor.ESVAZIOU), esvaziou(2000, 799, antes).avisos());
        assertEquals(List.of(), esvaziou(2000, 800, antes).avisos());
        // O bloco que encolheu com a mesma parcela não esvaziou o campo.
        assertEquals(List.of(Frescor.ENCOLHEU), esvaziou(500, 250, antes).avisos());
        assertEquals(List.of(), esvaziou(1000, 0, new Frescor.Anterior(1000, Map.of("situacao", 99))).avisos(), "campo de poucos registros");
        assertEquals(List.of(Frescor.ESVAZIOU), esvaziou(1000, 0, new Frescor.Anterior(1000, Map.of("situacao", 100))).avisos());
        assertEquals(List.of(), esvaziou(1000, 0, new Frescor.Anterior(1000, Map.of())).avisos(), "publicação de antes do ADR-0129");
        // O bloco que sumiu encolheu: os campos dele não esvaziaram.
        Frescor.Linha sumiu = new Frescor(HOJE).linhas(List.of(), Map.of("casa-y|votos", new Frescor.Anterior(200, Map.of("situacao", 200))))
                .getFirst();
        assertEquals(List.of(Frescor.ENCOLHEU), sumiu.avisos());
        assertEquals(List.of(), sumiu.camposEsvaziados());
    }
}
