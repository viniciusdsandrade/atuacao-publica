package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CustoDoMandatoTest {

    private static final String PAGINA = """
            <li class="linha-tempo__item linha-tempo__item--selecionado js-timeline__item" data-index="4" data-ano="2025">
            <h3 class="gastos__titulo">Verba de gabinete</h3>
            <table id="percentualgastoverbagabinete"><tbody><tr><td>Gasto</td><td>158.031,24</td><td>47%</td></tr></tbody></table>
            <table id="gastomensalverbagabinete"><thead><tr><th>Mês</th></tr></thead><tbody>
              <tr><td>JAN</td><td>78.934,52</td><td>62.91%</td></tr>
              <tr><td>
                FEV </td><td> 1.079.096,72 </td><td>59.4%</td></tr>
            </tbody></table>
            <h3 class="beneficio__titulo">Pessoal de gabinete <a role="button" data-content="ajuda">?</a></h3>
            <a href="https://exemplo.invalid" class="beneficio__info">25 pessoas</a>
            <h3 class="beneficio__titulo">Imóvel funcional <a role="button">?</a></h3>
            <span class="beneficio__info beneficio--com-icone">
              Não faz uso </span>
            <h3 class="beneficio__titulo">Auxílio-moradia <a role="button">?</a></h3>
            <span class="beneficio__info">Não recebe o auxílio</span>
            """;

    @Test
    void aPaginaDaCamaraDaAVerbaPorMesOPessoalEAMoradia() {
        assertEquals("{\"ano\":2025,\"verba_de_gabinete\":[{\"mes\":1,\"valor\":78934.52},{\"mes\":2,\"valor\":1079096.72}],"
                + "\"pessoas_no_gabinete\":25,\"auxilio_moradia\":\"Não recebe o auxílio\",\"imovel_funcional\":\"Não faz uso\"}",
                CustoDoMandato.daCamara(PAGINA, 2025).toString());
    }

    @Test
    void aPaginaBaixadaCompactadaEhLida(@TempDir Path pasta) throws IOException {
        Path baixado = pasta.resolve("download.tmp.gz");
        try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(baixado))) {
            saida.write(PAGINA.getBytes(StandardCharsets.UTF_8));
        }
        Path destino = pasta.resolve("custo.json");
        CustoDoMandato.derivarDaCamara(baixado, destino, 2025);
        assertEquals(25, Json.ler(destino).path("pessoas_no_gabinete").asInt());
        assertEquals("Não faz uso", Json.ler(destino).path("imovel_funcional").asString(""));
    }

    @Test
    void oAnoQueACamaraNaoTemNaoHerdaOsNumerosDeOutro() {
        assertEquals("{}", CustoDoMandato.daCamara(PAGINA, 2015).toString());
    }

    @Test
    void quemPassouOAnoForaDoCargoNaoTemRecursos() {
        String semSecao = PAGINA.substring(0, PAGINA.indexOf("<table"));
        assertEquals("{}", CustoDoMandato.daCamara(semSecao, 2025).toString());
        String semNinguem = PAGINA.replace("gastomensalverbagabinete", "outro").replace("25 pessoas", "0 pessoas");
        assertEquals("{}", CustoDoMandato.daCamara(semNinguem, 2025).toString());
        String soOPessoal = PAGINA.substring(0, PAGINA.indexOf("<h3 class=\"gastos")) + PAGINA.substring(PAGINA.indexOf("</tbody></table>\n<h3") + 16);
        assertEquals("{\"ano\":2025,\"verba_de_gabinete\":[],\"pessoas_no_gabinete\":25,\"auxilio_moradia\":\"Não recebe o auxílio\","
                + "\"imovel_funcional\":\"Não faz uso\"}", CustoDoMandato.daCamara(soOPessoal, 2025).toString());
    }

    @Test
    void outraPaginaOuTabelaQueSumiuNaoViraGastoZero() {
        assertThrows(IllegalArgumentException.class, () -> CustoDoMandato.daCamara("<h1>Verificação de acesso</h1>", 2025));
        String semTabela = PAGINA.replace("gastomensalverbagabinete", "outro");
        assertThrows(IllegalArgumentException.class, () -> CustoDoMandato.daCamara(semTabela, 2025));
    }

    @Test
    void aRespostaDoSenadoDaPessoalMoradiaEOsOutrosGastos() {
        var resposta = Json.SAIDA.readTree("""
                {"data":[{"ano":2025,
                  "gastosNaoInclusos":{"despesas":[{"recurso":"Correios","valor":17976.38},{"recurso":"Viagens Oficiais - Diárias","valor":0}]},
                  "beneficios":[{"beneficio":"Auxílio-Moradia","utilizacao":"Não utilizou"},{"beneficio":"Imóvel Funcional","utilizacao":"Utilizou"}],
                  "pessoal":[{"local":"Gabinete","quantidade":23},{"local":"Escritório(s) de Apoio","quantidade":4}]}]}
                """);
        assertEquals("{\"ano\":2025,\"pessoas_no_gabinete\":23,\"pessoas_nos_escritorios\":4,\"auxilio_moradia\":\"Não utilizou\","
                + "\"imovel_funcional\":\"Utilizou\",\"outros_gastos\":[{\"item\":\"Correios\",\"valor\":17976.38}]}",
                CustoDoMandato.doSenado(resposta).toString());
        assertNull(CustoDoMandato.doSenado(Json.SAIDA.readTree("{\"data\":[]}")));
    }

    /** A resposta do Senado para 2027, pedida em 2026-12-31: 200, com o ano, sem pessoal e com tudo em zero. */
    @Test
    void oAnoSemDadoNoSenadoNaoViraNaoUtilizou() {
        String semDado = """
                {"data":[{"ano":2027,
                  "cotas":{"despesas":[{"recurso":"Passagens aéreas, aquáticas e terrestres nacionais","valor":0}],"totalValor":0},
                  "gastosNaoInclusos":{"despesas":[{"recurso":"Correios","valor":0}],"totalValor":0},
                  "beneficios":[{"beneficio":"Auxílio-Moradia","utilizacao":"Não utilizou"},{"beneficio":"Imóvel Funcional","utilizacao":"Não utilizou"}],
                  "pessoal":[]}]}
                """;
        assertNull(CustoDoMandato.doSenado(Json.SAIDA.readTree(semDado)));
        // Quem está licenciado fica sem pessoal e segue no imóvel funcional: o ano tem dado e é publicado.
        assertEquals("{\"ano\":2027,\"auxilio_moradia\":\"Não utilizou\",\"imovel_funcional\":\"Utilizou\",\"outros_gastos\":[]}",
                CustoDoMandato.doSenado(Json.SAIDA.readTree(semDado.replace("\"Imóvel Funcional\",\"utilizacao\":\"Não utilizou\"",
                        "\"Imóvel Funcional\",\"utilizacao\":\"Utilizou\""))).toString());
        // O gasto da cota não entra neste bloco, mas prova que o Senado já tem o ano.
        assertEquals("{\"ano\":2027,\"auxilio_moradia\":\"Não utilizou\",\"imovel_funcional\":\"Não utilizou\",\"outros_gastos\":[]}",
                CustoDoMandato.doSenado(Json.SAIDA.readTree(semDado.replace("nacionais\",\"valor\":0", "nacionais\",\"valor\":812.5"))).toString());
    }
}
