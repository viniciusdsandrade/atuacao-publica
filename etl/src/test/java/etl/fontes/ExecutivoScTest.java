package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import etl.fontes.ExecutivoSp.Ato;
import tools.jackson.databind.JsonNode;

/** Decretos do Executivo de Santa Catarina na pesquisa da ALESC (ADR-0093). Fixture minimizada da página de 2026-11-23. */
class ExecutivoScTest {

    /** A página entrega os dados em pedaços de texto; o resultado da pesquisa fica dividido entre dois deles. */
    private static final String HTML = """
            <html><body><h5>Resultados da Pesquisa</h5>
            <script>self.__next_f.push([1,"2f:[\\"$\\",\\"$L33\\",null,{\\"resultadoPesquisa\\":{\\"pagination\\":{\\"count\\":3,\\"hasMoreItems\\":true,\\"totalItems\\":397,\\"skipCount\\":0,\\"maxItems\\":50},\\"entries\\":[{\\"entry\\":{\\"id\\":\\"6e6a3a72\\",\\"name\\":\\"1634_2026_decreto_executivo.html\\",\\"properties\\":{\\"ato-normativo:procedencia\\":\\"EXECUTIVO\\",\\"cm:title\\":\\"DECRETO Nº 1634, DE 29 DE JULHO DE 2026\\",\\"ato-normativo:data-ato-normativo\\":\\"2026-07-29T00:00:00.000+0000\\",\\"ato-normativo:id\\":\\"54424\\",\\"cm:description\\":\\"Altera o Decreto nº 567, de 2024, que dispõe sobre o \\\\\\"alcance\\\\\\" dos regimes de tributação.\\",\\"ato-normativo:ano\\":2026,\\"ato-normativo:numero\\":1634,\\"ato-normativo:tipo-ato-normativo\\":\\"Decreto Executivo\\",\\"ato-normativo:vigencia-fim\\":\\"$undefined\\"}}},"])</script>
            <script>self.__next_f.push([1,"{\\"entry\\":{\\"id\\":\\"0a1b\\",\\"properties\\":{\\"cm:title\\":\\"DEC-001662 06/01/2022\\",\\"ato-normativo:data-ato-normativo\\":\\"2022-01-06T00:00:00.000+0000\\",\\"ato-normativo:id\\":\\"37570\\",\\"cm:description\\":\\"ALTERA O ART. 2º DO DECRETO Nº 650, DE 2020.\\",\\"ato-normativo:ano\\":2022,\\"ato-normativo:numero\\":1662,\\"ato-normativo:tipo-ato-normativo\\":\\"Decreto Executivo\\"}}},{\\"entry\\":{\\"id\\":\\"9c9d\\",\\"properties\\":{\\"cm:title\\":\\"RESOLUÇÃO GGG Nº 001, DE 19 DE JANEIRO DE 2026\\",\\"ato-normativo:data-ato-normativo\\":\\"2026-01-19T00:00:00.000+0000\\",\\"ato-normativo:id\\":\\"53748\\",\\"cm:description\\":\\"Autoriza a empresa.\\",\\"ato-normativo:ano\\":2026,\\"ato-normativo:numero\\":1,\\"ato-normativo:tipo-ato-normativo\\":\\"Resolução\\"}}}]}}]\\n"])</script>
            </body></html>
            """;

    @Test
    void decretoComNumeroAnoDataDoAtoEEmenta() {
        List<Ato> atos = ExecutivoSc.decretos(HTML, null);

        // A resolução fica de fora: só o tipo "Decreto Executivo" entra.
        assertEquals(2, atos.size());
        Ato a = atos.getFirst();
        assertEquals("sc-dec-2026-1634", a.idFonte());
        assertEquals("1634", a.numero());
        assertEquals("2026-07-29", a.data());
        assertEquals("Decreto nº 1.634", a.nome());
        assertEquals("Altera o Decreto nº 567, de 2024, que dispõe sobre o \"alcance\" dos regimes de tributação.", a.ementa());
        // O número recomeça a cada governo: o identificador leva o ano.
        assertEquals("sc-dec-2022-1662", atos.get(1).idFonte());
    }

    @Test
    void paginacaoDizSeHaMaisPaginas() {
        JsonNode resultado = ExecutivoSc.resultado(HTML);

        assertTrue(resultado.path("pagination").path("hasMoreItems").asBoolean());
        assertEquals(397, resultado.path("pagination").path("totalItems").asInt());
        assertNull(ExecutivoSc.resultado("<html><body>sem resultado</body></html>"));
    }

    @Test
    void pesquisaPorTipoEAnoComCinquentaPorPagina() {
        assertEquals("https://leis.alesc.sc.gov.br/executivo?tipo_ato_normativo=Decreto%20Executivo&ano=2026&sort=data_asc&pageSize=50&page=2",
                ExecutivoSc.url(2026, 2));
    }

    @Test
    void despesaSomaOPagoDoExecutivoPorMesEOrgaoSemLerOCredor() throws Exception {
        // Fixture sintética no formato do arquivo de outubro de 2026: colunas com espaços até a largura, ponto e vírgula.
        String csv = "Ano;Nro Mês;Poder;Código Órgão;Órgão;Código Credor;Credor;Vl Empenhado;Vl Pago Orçamentário\n"
                + "2026;10;Executivo     ;45000;Secretaria de Estado da Educação     ;1;Fulano     ;5,00;          10.791,00\n"
                + "2026;10;Executivo     ;45000;Secretaria de Estado da Educação     ;2;Beltrano   ;0,00;               -0,50\n"
                // Linha só com empenho: não conta como pagamento.
                + "2026;10;Executivo     ;45000;Secretaria de Estado da Educação     ;3;Ciclano    ;9,00;                0,00\n"
                + "2026;10;Executivo     ;41000;Secretaria-Gabinete Governador do Estado;4;Fulano;0,00;1.000,00\n"
                + "2026;10;Legislativo   ;01000;Assembleia;5;Fulano;0,00;7,00\n"
                + "2026;10;Executivo     ;48000;Secretaria de Estado da Saúde;6;Fulano;0,00;valor\n"
                // Texto com ponto e vírgula entre aspas: as colunas seguintes não se deslocam.
                + "2026;10;Executivo     ;48000;Secretaria de Estado da Saúde;7;\"2012: Ação antiga; 2016: Ação nova\";0,00;2,00\n";
        Map<String, BigDecimal> valor = new TreeMap<>();
        Map<String, Integer> linhas = new TreeMap<>();
        Map<String, String> nomes = new TreeMap<>();

        int descartadas = ExecutivoSc.somar(new ByteArrayInputStream(csv.getBytes(StandardCharsets.ISO_8859_1)), valor, linhas, nomes);

        assertEquals(Map.of("2026|10|45000", new BigDecimal("10790.50"), "2026|10|41000", new BigDecimal("1000.00"),
                "2026|10|48000", new BigDecimal("2.00")), valor);
        assertEquals(2, linhas.get("2026|10|45000"));
        assertEquals("Secretaria de Estado da Educação", nomes.get("2026|10|45000"));
        assertEquals(1, descartadas);
    }

    @Test
    void nomeDoOrgaoDoProprioMesOuDoMesMaisProximoComNomeInteiro() {
        String cortado = "2009, 2010: Secretaria de Estado da Segurança Pública e Defesa do Cidadão; 2011, 2012, 2013, 2014, 2015, "
                + "2016, 2017, 2018, 2019, 2020, 2021: Secretari";
        List<ExecutivoSc.NomeNoMes> nomes = List.of(
                new ExecutivoSc.NomeNoMes(YearMonth.of(2022, 1), "Nome de 2022"),
                new ExecutivoSc.NomeNoMes(YearMonth.of(2022, 12), "Nome do fim de 2022"),
                new ExecutivoSc.NomeNoMes(YearMonth.of(2026, 10), cortado));
        // O nome de 2026 veio cortado: vale o do mês mais próximo com nome inteiro.
        assertEquals("Nome do fim de 2022", ExecutivoSc.nomeDoOrgao("16000", YearMonth.of(2026, 10), nomes));
        assertEquals("Nome de 2022", ExecutivoSc.nomeDoOrgao("16000", YearMonth.of(2022, 2), nomes));
        assertEquals("Órgão 16000", ExecutivoSc.nomeDoOrgao("16000", YearMonth.of(2026, 10),
                List.of(new ExecutivoSc.NomeNoMes(YearMonth.of(2026, 10), cortado))));
        // O trecho inteiro do histórico vale para os anos dele.
        assertEquals("Secretaria de Estado da Segurança Pública e Defesa do Cidadão", ExecutivoSc.inteiro(cortado, 2010));
        assertNull(ExecutivoSc.inteiro(cortado, 2021));
        assertEquals("Nome Novo", ExecutivoSc.inteiro("2019, 2020: Nome Antigo; 2021, 2022, 2023: Nome Novo", 2023));
    }

    @Test
    void arquivoMensalDaDespesa() {
        assertEquals("https://arquivos.transparencia.sc.gov.br/transparenciasc/dados-abertos/despesa/2026/despesa_2026_03.zip",
                ExecutivoSc.urlDaDespesa(YearMonth.of(2026, 3)));
    }
}
