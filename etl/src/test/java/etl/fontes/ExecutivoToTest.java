package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Json;
import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;
import tools.jackson.databind.JsonNode;

/** Decretos do Executivo do Tocantins (ADR-0126). Fixture minimizada do Acervo Digital de Decretos de 2026-12-10. */
class ExecutivoToTest {

    private static final String DENOMINA = "Denomina Hospital da Mulher e Maternidade Estadual Maria Rosa de Castro Sales – Maternidade Dona Rosa, "
            + "o novo estabelecimento hospitalar em implantação no Município de Palmas.";
    private static final String FUNDO = "Dispõe sobre a aplicação, no âmbito do Estado do Tocantins, dos recursos do Fundo de Equalização Federativa.";
    private static final String RELEVA = "Releva a penalidade administrativa imposta a Oficial reformado e reintegra-o ao Quadro da "
            + "Polícia Militar do Estado do Tocantins – PMTO.";
    private static final String ITENS = item(0, "7282", "Decreto Nº 7.282, de \n 02/12/2026", DENOMINA)
            + item(1, "7275", "Decreto Nº 7.275, de \n 27/11/2026", FUNDO)
            // Ementa de 2023, de um ato sobre uma pessoa, com número e data sintéticos.
            + item(4, "7200", "Decreto Nº 7.200, de \n 01/07/2026", RELEVA)
            // Data depois do dia da coleta: sintético.
            + item(5, "7290", "Decreto Nº 7.290, de \n 31/12/2026", "Abre crédito adicional suplementar.")
            // Data que não existe e título fora do formato: sintéticos.
            + item(2, "7100", "Decreto Nº 7.100, de \n 31/02/2026", "Abre crédito adicional suplementar.")
            + item(3, "7101", "Decreto Nº , de \n 02/03/2026", "Abre crédito adicional suplementar.");

    private static String item(int i, String codigo, String titulo, String ementa) {
        return "<div id=\"listaDecretos:j_idt42:" + i + ":j_idt43\" class=\"ui-outputpanel ui-widget\">\n"
                + "    <a href=\"/decretos/decreto/" + codigo + "\" target=\"_blank\">\n        <strong>" + titulo + "\n        </strong>\n    </a>\n\n"
                + "    <br /><br />" + ementa + "</div>\n<hr style=\"width: 100%;\" />";
    }

    private static String lista(String aviso, String itens, String estado) {
        return "<form id=\"listaDecretos\" name=\"listaDecretos\" method=\"post\" action=\"/decretos/\" enctype=\"application/x-www-form-urlencoded\">\n"
                + "<input type=\"hidden\" name=\"listaDecretos\" value=\"listaDecretos\" />\n" + aviso + itens
                + "<input type=\"hidden\" name=\"javax.faces.ViewState\" id=\"j_id1:javax.faces.ViewState:1\" value=\"" + estado
                + "\" autocomplete=\"off\" />\n</form>";
    }

    private static String achados(int total) {
        return "<div class=\"alert alert-info\" role=\"alert\">\n    <p>" + total + " decretos encontrados!</p>\n</div>";
    }

    private static final String NENHUM = "<div class=\"alert alert-warning\" role=\"alert\">\n    <p>Nem um decreto encontrado!</p>\n</div>";

    /** A página do acervo: o formulário de pesquisa, com o estado da sessão, e a lista. */
    private static String pagina(String estado, String lista) {
        return "<html><head><title>DECRETOS</title></head><body>\n"
                + "<form id=\"formulario\" name=\"formulario\" method=\"post\" action=\"/decretos/;jsessionid=6E35\" enctype=\"multipart/form-data\">\n"
                + "<input type=\"hidden\" name=\"formulario\" value=\"formulario\" />\n"
                + "<input id=\"formulario:tabFiltro:numero\" name=\"formulario:tabFiltro:numero\" type=\"text\" />\n"
                + "<input id=\"formulario:tabFiltro:j_idt29\" type=\"submit\" name=\"formulario:tabFiltro:j_idt29\" value=\"Buscar\" class=\"btn btn-primary\" />\n"
                + "<input id=\"formulario:tabFiltro:conteudo\" name=\"formulario:tabFiltro:conteudo\" type=\"text\" />\n"
                + "<input id=\"formulario:tabFiltro:dataInicial_input\" name=\"formulario:tabFiltro:dataInicial_input\" type=\"text\" />\n"
                + "<input id=\"formulario:tabFiltro:dataFinal_input\" name=\"formulario:tabFiltro:dataFinal_input\" type=\"text\" />\n"
                + "<input id=\"formulario:tabFiltro:j_idt41\" type=\"submit\" name=\"formulario:tabFiltro:j_idt41\" value=\"Buscar\" class=\"btn btn-primary\" />\n"
                + "<input type=\"hidden\" id=\"formulario:tabFiltro_activeIndex\" name=\"formulario:tabFiltro_activeIndex\" value=\"0\" autocomplete=\"off\" />\n"
                + "<input type=\"hidden\" name=\"javax.faces.ViewState\" id=\"j_id1:javax.faces.ViewState:0\" value=\"" + estado
                + "\" autocomplete=\"off\" />\n</form>\n" + lista + "\n</body></html>";
    }

    /** A página sem pesquisa: a lista vem só com os campos ocultos. */
    private static String inicial(String estado) {
        return pagina(estado, lista("", "", estado));
    }

    @Test
    void leOsDecretosDaLista() {
        List<Ato> atos = ExecutivoTo.decretos(lista(achados(6), ITENS, "e1"), null);
        // Ficam de fora a data que não existe e o título sem número.
        assertEquals(List.of("to-acervo-decretos-7282", "to-acervo-decretos-7275", "to-acervo-decretos-7200", "to-acervo-decretos-7290"),
                atos.stream().map(Ato::idFonte).toList());
        Ato a = atos.getFirst();
        assertEquals("TO", a.ente());
        assertEquals("DEC", a.tipo());
        assertEquals("7282", a.numero());
        assertEquals("Decreto nº 7.282", a.nome());
        assertEquals("2026-12-02", a.data());
        assertEquals(DENOMINA, a.ementa());
        assertEquals("2026-11-27", atos.get(1).data());
        assertEquals(6, ExecutivoTo.itens(lista(achados(6), ITENS, "e1")));
    }

    @Test
    void decretoSobreUmaPessoaFicaDeFora() {
        assertTrue(ExecutivoTo.dePessoa(RELEVA));
        assertTrue(ExecutivoTo.dePessoa("Nomeia os membros do Conselho que especifica."));
        // Verbos que também servem a regras gerais.
        assertFalse(ExecutivoTo.dePessoa("Designa o Banco Regional de Brasília – BRB agente financeiro do Estado do Tocantins e adota outras providências."));
        assertFalse(ExecutivoTo.dePessoa("Convoca a 5a Conferência Estadual do Meio Ambiente, e adota outras providências."));
        assertFalse(ExecutivoTo.dePessoa("Fixa a data de 12 de dezembro de 2025 para a promoção de subtenentes concluintes do Curso de Habilitação."));
        assertFalse(ExecutivoTo.dePessoa("Dispõe sobre a remoção de servidora pública estadual em situação de violência doméstica e familiar."));
        assertFalse(ExecutivoTo.dePessoa(DENOMINA));
        assertFalse(ExecutivoTo.dePessoa(null));
    }

    private static Ato ato(int numero, String data) {
        return new Ato("TO", "to-acervo-decretos-" + numero, "DEC", String.valueOf(numero), data, "Decreto nº " + numero, "Abre crédito.", null);
    }

    @Test
    void numeroDeOutroAnoFicaDeFora() {
        List<Ato> atos = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            atos.add(ato(6561 + i, "2023-03-01"));
            atos.add(ato(6723 + i, "2024-03-01"));
        }
        // O acervo repete o Decreto nº 6.829, de 2024, com o número 6.229: é menor que os de 2023.
        atos.add(ato(6229, "2024-08-21"));
        // Número maior que os do ano seguinte: sintético.
        atos.add(ato(6800, "2023-05-02"));
        // Um registro errado, sozinho no ano que começa, sai e não derruba os do ano anterior.
        atos.add(ato(70, "2025-01-10"));
        List<String> numeros = ExecutivoTo.comNumeroDoAno(atos).stream().map(Ato::numero).toList();
        assertEquals(40, numeros.size());
        assertFalse(numeros.contains("6229"));
        assertFalse(numeros.contains("6800"));
        assertFalse(numeros.contains("70"));
        // O primeiro e o último de cada ano ficam.
        assertTrue(numeros.containsAll(List.of("6561", "6580", "6723", "6742")));

        // Com poucos decretos no ano vizinho, não há referência, e nada sai.
        List<Ato> poucos = List.of(ato(6561, "2023-03-01"), ato(6229, "2024-08-21"), ato(6723, "2024-03-01"));
        assertEquals(3, ExecutivoTo.comNumeroDoAno(poucos).size());
    }

    @Test
    void recorteGuardaSoAListaEConfereOTotalEOAno(@TempDir Path tmp) throws Exception {
        Path destino = tmp.resolve("decretos/2026.html.gz");
        ExecutivoTo.recortar(2026, pagina("e2", lista(achados(6), ITENS, "e2")), destino);
        // O estado da sessão não entra no cache.
        String guardado = Texto.lerArquivo(destino);
        assertFalse(guardado.contains("ViewState"));
        assertFalse(guardado.contains("type=\"hidden\""));
        assertEquals(6, ExecutivoTo.itens(guardado));
        assertEquals(4, ExecutivoTo.decretos(guardado, null).size());

        // Menos decretos que o total anunciado: a página veio cortada, e a cópia fica.
        IOException cortada = assertThrows(IOException.class, () -> ExecutivoTo.recortar(2026, pagina("e3", lista(achados(7), ITENS, "e3")), destino));
        assertTrue(cortada.getMessage().contains("incompleta: 6 de 7"), cortada.getMessage());
        // A página sem pesquisa: a lista vem sem o aviso do total.
        IOException semPesquisa = assertThrows(IOException.class, () -> ExecutivoTo.recortar(2026, inicial("e4"), destino));
        assertTrue(semPesquisa.getMessage().contains("ausente; a página veio como \"DECRETOS\""), semPesquisa.getMessage());
        // A página de erro do acervo, que responde 200 à pesquisa com o estado que não vale.
        IOException outra = assertThrows(IOException.class,
                () -> ExecutivoTo.recortar(2026, "<html><head><title>Página não encontrada!</title></head><body>Erro 500</body></html>", destino));
        assertTrue(outra.getMessage().contains("\"Página não encontrada!\""), outra.getMessage());
        // A lista de outro período.
        IOException outroAno = assertThrows(IOException.class, () -> ExecutivoTo.recortar(2025, pagina("e5", lista(achados(6), ITENS, "e5")), destino));
        assertTrue(outroAno.getMessage().contains("com decreto de outro ano: o nº 7282, de 2026-12-02"), outroAno.getMessage());
        // A lista vazia não troca a cópia que tem decretos.
        IOException vazia = assertThrows(IOException.class, () -> ExecutivoTo.recortar(2026, pagina("e6", lista(NENHUM, "", "e6")), destino));
        assertTrue(vazia.getMessage().contains("vazia"), vazia.getMessage());
        assertEquals(guardado, Texto.lerArquivo(destino));

        // No ano que começa, a lista vazia vale.
        Path novo = tmp.resolve("decretos/2027.html.gz");
        ExecutivoTo.recortar(2027, pagina("e7", lista(NENHUM, "", "e7")), novo);
        assertEquals(0, ExecutivoTo.itens(Texto.lerArquivo(novo)));
        ExecutivoTo.recortar(2027, pagina("e8", lista(NENHUM, "", "e8")), novo);
    }

    @Test
    void camposVemDaPaginaENaoHaPesquisaSemOFormulario() {
        Map<String, String> campos = ExecutivoTo.campos(inicial("-83:-43"), 2026);
        assertEquals("01/01/2026", campos.get("formulario:tabFiltro:dataInicial_input"));
        assertEquals("31/12/2026", campos.get("formulario:tabFiltro:dataFinal_input"));
        assertEquals("-83:-43", campos.get("javax.faces.ViewState"));
        // Dos dois botões "Buscar", vale o da pesquisa por período, e o da pesquisa por número não vai.
        assertEquals("Buscar", campos.get("formulario:tabFiltro:j_idt41"));
        assertFalse(campos.containsKey("formulario:tabFiltro:j_idt29"));
        assertEquals("1", campos.get("formulario:tabFiltro_activeIndex"));
        assertNull(ExecutivoTo.campos("<html><head><title>Manutenção</title></head><body></body></html>", 2026));
    }

    private static Map<String, String> corpo(byte[] bytes) {
        Map<String, String> campos = new HashMap<>();
        for (String par : new String(bytes, StandardCharsets.UTF_8).split("&")) {
            int igual = par.indexOf('=');
            campos.put(URLDecoder.decode(par.substring(0, igual), StandardCharsets.UTF_8), URLDecoder.decode(par.substring(igual + 1), StandardCharsets.UTF_8));
        }
        return campos;
    }

    @Test
    void coletaPesquisaAnoAAnoNaMesmaSessao(@TempDir Path tmp) throws Exception {
        List<String> pedidos = new ArrayList<>();
        int[] estado = {0};
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/decretos/", troca -> {
            String resposta;
            if ("GET".equals(troca.getRequestMethod())) {
                pedidos.add("GET");
                troca.getResponseHeaders().add("Set-Cookie", "JSESSIONID=S" + pedidos.size() + "; Path=/decretos; HttpOnly");
                resposta = inicial("e" + ++estado[0]);
            } else {
                Map<String, String> campos = corpo(troca.getRequestBody().readAllBytes());
                String cookie = troca.getRequestHeaders().getFirst("Cookie");
                String ano = campos.get("formulario:tabFiltro:dataInicial_input").substring(6);
                boolean daSessao = cookie != null && cookie.contains("JSESSIONID=S") && ("e" + estado[0]).equals(campos.get("javax.faces.ViewState"))
                        && "Buscar".equals(campos.get("formulario:tabFiltro:j_idt41")) && ("31/12/" + ano).equals(campos.get("formulario:tabFiltro:dataFinal_input"));
                pedidos.add("POST " + ano + (daSessao ? "" : " fora da sessão"));
                String proximo = "e" + ++estado[0];
                // Fora da sessão ou do estado, o acervo devolve a página sem pesquisa.
                resposta = !daSessao ? inicial(proximo)
                        : "2026".equals(ano) ? pagina(proximo, lista(achados(6), ITENS, proximo)) : pagina(proximo, lista(NENHUM, "", proximo));
            }
            byte[] bytes = resposta.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String site = "http://localhost:" + servidor.getAddress().getPort() + "/decretos/";
            Http http = new Http("teste/0", 1);
            http.respeitar("localhost", Duration.ofMillis(1));
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), http, null, Instant.parse("2026-12-10T06:30:00Z"), null);
            Coleta primeira = new Coleta(ctx, "executivoto", null);
            ExecutivoTo.coletar(ctx, primeira, site);
            // Uma abertura da página e uma pesquisa por ano, cada uma com o estado da resposta anterior.
            assertEquals(List.of("GET", "POST 2023", "POST 2024", "POST 2025", "POST 2026"), pedidos);
            assertEquals(List.of(), primeira.reservasUsadas());
            assertFalse(Texto.lerArquivo(tmp.resolve("data/raw/executivoto/decretos/2026.html.gz")).contains("ViewState"));

            // Na coleta seguinte, só o ano aberto é pesquisado de novo.
            Coleta segunda = new Coleta(ctx, "executivoto", null);
            ExecutivoTo.coletar(ctx, segunda, site);
            assertEquals(List.of("GET", "POST 2026"), pedidos.subList(5, pedidos.size()));
            assertEquals(List.of(), segunda.reservasUsadas());

            new ExecutivoTo().normalize(ctx);
            JsonNode atos = Json.ler(tmp.resolve("data/normalizado/executivoto/atos.json"));
            // O decreto sobre uma pessoa e o de data depois do dia da coleta não entram.
            assertEquals(2, atos.size());
            assertEquals("to-acervo-decretos-7282", atos.get(0).get("id_fonte").stringValue());
            // O link leva à página do decreto no acervo.
            assertEquals("https://servicos.casacivil.to.gov.br/decretos/decreto/7282", atos.get(0).get("url_origem").stringValue());
            assertEquals("to-acervo-decretos-7275", atos.get(1).get("id_fonte").stringValue());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void respostaSemOFormularioEncerraAsPesquisas(@TempDir Path tmp) throws Exception {
        List<String> pedidos = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/decretos/", troca -> {
            pedidos.add(troca.getRequestMethod());
            troca.getRequestBody().readAllBytes();
            // À pesquisa, a página de erro do acervo, com status 200.
            String resposta = "GET".equals(troca.getRequestMethod()) ? inicial("e1")
                    : "<html><head><title>Página não encontrada!</title></head><body>Erro 500</body></html>";
            byte[] bytes = resposta.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String site = "http://localhost:" + servidor.getAddress().getPort() + "/decretos/";
            Http http = new Http("teste/0", 1);
            http.respeitar("localhost", Duration.ofMillis(1));
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), http, null, Instant.parse("2026-12-10T06:30:00Z"), null);
            Coleta coleta = new Coleta(ctx, "executivoto", null);
            ExecutivoTo.coletar(ctx, coleta, site);
            // A resposta veio sem a lista e sem o formulário: a coleta não abre a página de novo nem pesquisa os outros anos.
            assertEquals(List.of("GET", "POST"), pedidos);
            assertEquals(1, coleta.reservasUsadas().size());
            assertTrue(coleta.reservasUsadas().getFirst().contains("lista de decretos de 2023 ausente; a página veio como \"Página não encontrada!\""),
                    coleta.reservasUsadas().getFirst());
            assertFalse(Files.exists(tmp.resolve("data/raw/executivoto/decretos/2023.html.gz")));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void semOFormularioAColetaNaoInsiste(@TempDir Path tmp) throws Exception {
        List<String> pedidos = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/decretos/", troca -> {
            pedidos.add(troca.getRequestMethod());
            byte[] bytes = "<html><head><title>Página não encontrada!</title></head><body></body></html>".getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String site = "http://localhost:" + servidor.getAddress().getPort() + "/decretos/";
            Http http = new Http("teste/0", 1);
            http.respeitar("localhost", Duration.ofMillis(1));
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), http, null, Instant.parse("2026-12-10T06:30:00Z"), null);
            Coleta coleta = new Coleta(ctx, "executivoto", null);
            ExecutivoTo.coletar(ctx, coleta, site);
            // A página veio sem o formulário: uma abertura, nenhuma pesquisa, e a fonte fica parcial com o motivo.
            assertEquals(List.of("GET"), pedidos);
            assertEquals(1, coleta.reservasUsadas().size());
            assertTrue(coleta.reservasUsadas().getFirst().contains("sem o formulário de pesquisa: a página veio como \"Página não encontrada!\""),
                    coleta.reservasUsadas().getFirst());
            assertFalse(Files.exists(tmp.resolve("data/raw/executivoto/decretos/2026.html.gz")));
        } finally {
            servidor.stop(0);
        }
    }
}
