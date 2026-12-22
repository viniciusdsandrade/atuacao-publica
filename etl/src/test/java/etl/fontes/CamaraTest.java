package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import etl.Registros.Autor;
import etl.Registros.Autoria;
import etl.Registros.Despesa;
import etl.Registros.Prov;
import etl.Registros.Temas;
import tools.jackson.databind.JsonNode;

/** Regras de dados da Câmara. Registros sintéticos no formato do arquivo anual de cotas. */
class CamaraTest {

    private static final Prov PROV = new Prov("camara-cotas", "https://www.camara.leg.br/cotas/Ano-2026.json.zip",
            Instant.parse("2026-10-30T03:00:00Z"));

    private static JsonNode cota(String fornecedor, String documento, String valor, String parcela) {
        return Json.FONTE.readTree("""
                {"idDeputado": 900001, "cpf": "12345678909", "passageiro": "PESSOA PASSAGEIRA", "ano": 2026, "mes": 3,
                 "descricao": "COMBUSTÍVEIS E LUBRIFICANTES.", "fornecedor": "%s", "cnpjCPF": "%s",
                 "numero": "288", "dataEmissao": "2026-03-26T00:00:00", "valorLiquido": "%s", "parcela": %s,
                 "idDocumento": 9000001, "numeroSubCota": 3, "urlDocumento": ""}
                """.formatted(fornecedor, documento, valor, parcela));
    }

    @Test
    void despesaDescartaCpfDoDeputadoDoFornecedorEDoNomeDeMei() {
        Despesa d = Camara.despesa(cota("FULANO DE TAL 12345678909", "123.456.789-09", "954.3", "0"), PROV);
        assertEquals("FULANO DE TAL", d.fornecedorNome());
        assertNull(d.fornecedorCnpj(), "CPF de fornecedor pessoa física não é publicado");
        assertNull(d.documentoUrl(), "URL vazia na fonte vira null");
        assertEquals(LocalDate.of(2026, 3, 26), d.data());
        String json = Json.SAIDA.writeValueAsString(d);
        assertFalse(json.contains("12345678909"));
        assertFalse(json.contains("PASSAGEIRA"));
    }

    @Test
    void despesaGuardaCnpjComCatorzeDigitos() {
        assertEquals("12345678000195", Camara.despesa(cota("POSTO EXEMPLO LTDA", "12.345.678/0001-95 ", "100", "0"), PROV).fornecedorCnpj());
    }

    @Test
    void deduplicaLancamentoRepetidoEMantemParcelasDiferentes() {
        JsonNode a = cota("POSTO EXEMPLO LTDA", "12.345.678/0001-95", "100", "0");
        JsonNode copia = cota("POSTO EXEMPLO LTDA", "12.345.678/0001-95", "100", "0");
        JsonNode outraParcela = cota("POSTO EXEMPLO LTDA", "12.345.678/0001-95", "100", "1");
        assertEquals(Camara.chaveDespesa(a), Camara.chaveDespesa(copia));
        assertNotEquals(Camara.chaveDespesa(a), Camara.chaveDespesa(outraParcela));
    }

    @Test
    void cargoNasDuasLegislaturasEntraUmaVez() {
        String linha = """
                {"uriOrgao": "https://dadosabertos.camara.leg.br/api/v2/orgaos/6855", "siglaOrgao": "CMO",
                 "cargo": "Titular", "dataInicio": "2022-05-04", "dataFim": "%s"}
                """;
        JsonNode l56 = Json.FONTE.readTree(linha.formatted("2023-02-01"));
        JsonNode l57 = Json.FONTE.readTree(linha.formatted("2023-02-01"));
        JsonNode outroPeriodo = Json.FONTE.readTree(linha.formatted("2022-12-31"));
        assertEquals(Camara.chaveOrgao(l56), Camara.chaveOrgao(l57));
        assertNotEquals(Camara.chaveOrgao(l56), Camara.chaveOrgao(outroPeriodo));
    }

    @Test
    void soAMateriaComVotacaoNominalEPedida(@TempDir Path tmp) {
        Contexto ctx = new Contexto(tmp, tmp, null, null, Instant.parse("2026-11-06T03:10:00Z"), null);
        String votacao = "{\"id\": \"%s\", \"votosSim\": %d, \"votosNao\": 0, \"votosOutros\": %d}";
        String votacoes = String.join(",", votacao.formatted("2340000-7", 300, 0), votacao.formatted("259094-12", 0, 1),
                votacao.formatted("2340000-9", 10, 2), votacao.formatted("2400000-1", 0, 0));
        Path arquivo = tmp.resolve("raw/camara/arquivos/votacoes-2026.json");
        Json.gravar(arquivo, Json.FONTE.readTree("{\"dados\": [" + votacoes + "]}"));
        Json.gravar(arquivo.resolveSibling("votacoes-2026.json.meta.json"), new Coleta.Arquivo("https://exemplo.invalid/votacoes-2026.json",
                "raw/camara/arquivos/votacoes-2026.json", "hash", 1, ctx.agora()));
        var legislatura = new Camara.Legislatura(58, LocalDate.of(2026, 2, 1), LocalDate.of(2030, 1, 31));

        assertEquals(List.of("259094", "2340000"), Camara.materiasComVotacaoNominal(ctx, new Camara.Cobertura(List.of(legislatura))),
                "cada matéria uma vez, pelo número, sem a votação simbólica");
    }

    @Test
    void temaDaMateriaVotadaVemDoArquivoDoAnoDela(@TempDir Path tmp) {
        Contexto ctx = new Contexto(tmp, tmp, null, null, Instant.parse("2026-11-06T03:10:00Z"), null);
        bruto(ctx, "materias/1.json", "{\"id\": 14493, \"ano\": 1995}, {\"id\": 2340000, \"ano\": 2026}, {\"id\": 2300281, \"ano\": 0}, {\"id\": 900, \"ano\": 2017}");
        String tema = "{\"uriProposicao\": \"https://dadosabertos.camara.leg.br/api/v2/proposicoes/%s\", \"tema\": %s}";
        bruto(ctx, "arquivos/proposicoesTemas-1995.json", String.join(",", tema.formatted("14493", "\"Saúde\""), tema.formatted("14493", "\"Educação\""),
                tema.formatted("14493", "\"Saúde\""), tema.formatted("14494", "\"Turismo\"")));
        bruto(ctx, "arquivos/proposicoesTemas-2026.json", tema.formatted("2340000", "null"));

        assertEquals(Set.of(1995, 2017, 2026), Camara.anosDasMaterias(ctx));
        assertEquals(Map.of("14493", new Temas(List.of("Saúde", "Educação"),
                        new Prov("camara-arquivos", "https://dadosabertos.camara.leg.br/api/v2/proposicoes/14493/temas", ctx.agora()))),
                Camara.temasDasMaterias(ctx, Set.of("14493", "2340000", "2300281", "900")),
                "na ordem da fonte, uma vez cada, só das votadas. Ano sem arquivo não derruba os outros");
    }

    @Test
    void autoriaSeparaQuemPropoeDeQuemApoia(@TempDir Path tmp) {
        Contexto ctx = new Contexto(tmp, tmp, null, null, Instant.parse("2026-11-06T03:10:00Z"), null);
        var cobertura = new Camara.Cobertura(List.of(new Camara.Legislatura(58, LocalDate.of(2026, 2, 1), LocalDate.of(2030, 1, 31))));
        String autor = "{\"idProposicao\": \"%s\", \"idDeputadoAutor\": %s, \"nomeAutor\": \"%s\", \"ordemAssinatura\": \"%d\", \"proponente\": \"%d\"}";
        bruto(ctx, "arquivos/proposicoesAutores-2026.json", String.join(",", autor.formatted("10", "\"3\"", "Carla", 3, 0),
                autor.formatted("10", "\"2\"", "Bruno", 2, 1), autor.formatted("10", "\"1\"", "Ana", 1, 1),
                autor.formatted("11", "null", "Poder Executivo", 1, 1), autor.formatted("12", "\"1\"", "Ana", 1, 1)));
        // A matéria de antes da cobertura vem da consulta dela.
        bruto(ctx, "autores/900.json", "{\"uri\": \"https://dadosabertos.camara.leg.br/api/v2/deputados/4\", \"nome\": \"Davi\", \"ordemAssinatura\": 1, "
                + "\"proponente\": 1}, {\"uri\": \"https://dadosabertos.camara.leg.br/api/v2/orgaos/78\", \"nome\": \"Senado Federal\", \"ordemAssinatura\": 2, "
                + "\"proponente\": 1}");

        Map<String, Autoria> autorias = Camara.autoriasDasMaterias(ctx, cobertura, Set.of("10", "11", "900", "901"));

        assertEquals(Set.of("10", "11", "900"), autorias.keySet());
        assertEquals(List.of(new Autor("Ana", "camara:1"), new Autor("Bruno", "camara:2")), autorias.get("10").autores());
        assertEquals(1, autorias.get("10").apoiadores());
        assertEquals(List.of(new Autor("Poder Executivo", null)), autorias.get("11").autores());
        assertEquals(List.of(new Autor("Davi", "camara:4"), new Autor("Senado Federal", null)), autorias.get("900").autores());
        assertEquals("https://www.camara.leg.br/propostas-legislativas/900", autorias.get("900").prov().urlOrigem());
    }

    private static void bruto(Contexto ctx, String caminho, String dados) {
        Path arquivo = ctx.raw().resolve("camara").resolve(caminho);
        Json.gravar(arquivo, Json.FONTE.readTree("{\"dados\": [" + dados + "]}"));
        Json.gravar(arquivo.resolveSibling(arquivo.getFileName() + ".meta.json"),
                new Coleta.Arquivo("https://exemplo.invalid/" + caminho, "raw/camara/" + caminho, "hash", 1, ctx.agora()));
    }

    @Test
    void valorNegativoDeCompensacaoEntra() {
        assertEquals(-120, Camara.despesa(cota("CIA AEREA", "12.345.678/0001-95", "-120.00", "0"), PROV).valor().intValue());
    }

    @Test
    void intervalosDeExercicioIgnoramRegistroSemSituacaoEOutraLegislatura() {
        JsonNode historico = Json.FONTE.readTree("""
                [
                  {"dataHora": "2023-02-01T00:00", "situacao": null, "idLegislatura": 57},
                  {"dataHora": "2023-02-01T12:05", "situacao": "Exercício", "idLegislatura": 57},
                  {"dataHora": "2024-03-01T10:00", "situacao": "Licença", "idLegislatura": 57},
                  {"dataHora": "2024-07-01T10:00", "situacao": "Exercício", "idLegislatura": 57},
                  {"dataHora": "2019-02-01T11:45", "situacao": "Exercício", "idLegislatura": 56}
                ]
                """);
        List<Camara.Intervalo> intervalos = Camara.intervalos(historico,
                new Camara.Legislatura(57, LocalDate.of(2023, 2, 1), LocalDate.of(2027, 1, 31)));
        assertEquals(2, intervalos.size());
        assertTrue(intervalos.get(0).contem(LocalDateTime.of(2023, 6, 1, 15, 0)));
        assertFalse(intervalos.get(0).contem(LocalDateTime.of(2024, 5, 1, 15, 0)), "licença fica fora");
        assertTrue(intervalos.get(1).contem(LocalDateTime.of(2026, 10, 1, 15, 0)), "último intervalo fica aberto");
    }

    @Test
    void quemSaiuTemDataEDescricaoEQuemFicouAteOFimTemMandatoEncerrado() {
        Camara.Legislatura leg57 = new Camara.Legislatura(57, LocalDate.of(2023, 2, 1), LocalDate.of(2027, 1, 31));
        JsonNode historico = Json.FONTE.readTree("""
                [
                  {"dataHora": "2023-02-01T12:05", "situacao": "Exercício", "idLegislatura": 57},
                  {"dataHora": "2024-03-10T10:00", "situacao": "Afastado", "idLegislatura": 57,
                   "descricaoStatus": "Saída - Afastamento para investidura em cargo"}
                ]
                """);
        Camara.Intervalo saiu = Camara.intervalos(historico, leg57).getLast();
        assertEquals("Fora de exercício desde 2024-03-10 (Saída - Afastamento para investidura em cargo)",
                Camara.situacaoNaLegislatura(historico, leg57, saiu, LocalDate.of(2026, 10, 31)));

        Camara.Intervalo ateOFim = new Camara.Intervalo(LocalDateTime.of(2023, 2, 1, 12, 5), null);
        assertEquals("Mandato encerrado em 2027-01-31",
                Camara.situacaoNaLegislatura(historico, leg57, ateOFim, LocalDate.of(2027, 2, 2)));
        assertEquals("Fora de exercício", Camara.situacaoNaLegislatura(historico, leg57, ateOFim, LocalDate.of(2026, 10, 31)));
    }
    @Test
    void membroQueSaiuAntesDoInicioDaCoberturaFicaFora() {
        Camara.Legislatura leg56 = new Camara.Legislatura(56, LocalDate.of(2019, 2, 1), LocalDate.of(2023, 1, 31));
        JsonNode saiuEm2020 = Json.FONTE.readTree("""
                [
                  {"dataHora": "2019-02-01T12:00", "situacao": "Exercício", "idLegislatura": 56},
                  {"dataHora": "2020-04-01T12:00", "situacao": "Afastado", "idLegislatura": 56}
                ]
                """);
        JsonNode ficouAte2023 = Json.FONTE.readTree("""
                [
                  {"dataHora": "2019-02-01T12:00", "situacao": "Exercício", "idLegislatura": 56},
                  {"dataHora": "2023-01-31T23:59", "situacao": "Fim de Mandato", "idLegislatura": 56}
                ]
                """);
        JsonNode aindaEmExercicio = Json.FONTE.readTree("""
                [{"dataHora": "2019-02-01T12:00", "situacao": "Exercício", "idLegislatura": 56}]
                """);
        LocalDate inicio = LocalDate.of(2022, 1, 1);
        assertFalse(Camara.exerceuDesde(Camara.intervalos(saiuEm2020, leg56), inicio));
        assertTrue(Camara.exerceuDesde(Camara.intervalos(ficouAte2023, leg56), inicio));
        assertTrue(Camara.exerceuDesde(Camara.intervalos(aindaEmExercicio, leg56), inicio));
        assertEquals(LocalDate.of(2022, 1, 1), Camara.INICIO_DA_COBERTURA);
    }
}
