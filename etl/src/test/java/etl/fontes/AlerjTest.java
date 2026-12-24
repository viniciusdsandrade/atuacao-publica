package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Json;
import tools.jackson.databind.JsonNode;

class AlerjTest {

    @Test
    void formataNomeComPreposicoesEMaiusculas() {
        assertEquals("Alan Lopes", Alerj.formatarNome("ALAN LOPES"));
        assertEquals("Alexandre Knoploch", Alerj.formatarNome("ALEXANDRE KNOPLOCH"));
        assertEquals("Celia Jordão", Alerj.formatarNome("CELIA JORDÃO"));
        assertEquals("Dionisio Lins", Alerj.formatarNome("DIONISIO LINS"));
        assertEquals("Valdecy da Saúde", Alerj.formatarNome("VALDECY DA SAÚDE"));
        assertEquals("Carlos Minc", Alerj.formatarNome("CARLOS MINC"));
    }

    @Test
    void extraiDeputadosDeFragmentoHtml() {
        String html = """
                <div class="lista_deputados">
                    <h2>13&#186; Legislatura (2023 – 2027)<span> 70 deputados</span></h2>
                    <div class="controle_deputado">
                        <div class="imagem">
                            <a href="/Deputados/PerfilDeputado/505?Legislatura=20"><img src="/Uploads/PerfilDeputado/Imagem/24022023_133211AlanLopes.jpg" alt="ALAN LOPES"></a>
                        </div>
                        <div class="descricao">
                            <div class="partido">PL</div>
                            <div class="nome"><a href="/Deputados/PerfilDeputado/505?Legislatura=20">ALAN LOPES</a></div>
                        </div>
                        <span></span>
                    </div>
                    <div class="controle_deputado lider">
                        <div class="imagem">
                            <a href="/Deputados/PerfilDeputado/420?Legislatura=20"><img src="/Uploads/PerfilDeputado/Imagem/28012026_1149073x4.jpeg" alt="ALEXANDRE KNOPLOCH"></a>
                        </div>
                        <div class="descricao">
                            <div class="partido">PL</div>
                            <div class="nome"><a href="/Deputados/PerfilDeputado/420?Legislatura=20">ALEXANDRE KNOPLOCH</a></div>
                        </div>
                        <span></span>
                    </div>
                    <div class="controle_deputado">
                        <div class="imagem">
                            <a href="/Deputados/PerfilDeputado/417?Legislatura=20"><img src="/Uploads/PerfilDeputado/Imagem/chico 3 . 4.jpeg" alt="CHICO MACHADO"></a>
                        </div>
                        <div class="descricao">
                            <div class="partido">SOLIDARIEDADE</div>
                            <div class="nome"><a href="/Deputados/PerfilDeputado/417?Legislatura=20">CHICO MACHADO</a></div>
                        </div>
                        <span></span>
                    </div>
                </div>
                """;

        List<Alerj.DeputadoBruto> deputados = Alerj.extrairDeputadosDoHtml(html);
        assertEquals(3, deputados.size());

        Alerj.DeputadoBruto d1 = deputados.get(0);
        assertEquals("505", d1.id());
        assertEquals("ALAN LOPES", d1.nome());
        assertEquals("PL", d1.partido());
        assertEquals("https://www.alerj.rj.gov.br/Uploads/PerfilDeputado/Imagem/24022023_133211AlanLopes.jpg", d1.fotoUrl());

        Alerj.DeputadoBruto d2 = deputados.get(1);
        assertEquals("420", d2.id());
        assertEquals("ALEXANDRE KNOPLOCH", d2.nome());
        assertEquals("PL", d2.partido());
        assertEquals("https://www.alerj.rj.gov.br/Uploads/PerfilDeputado/Imagem/28012026_1149073x4.jpeg", d2.fotoUrl());

        Alerj.DeputadoBruto d3 = deputados.get(2);
        assertEquals("417", d3.id());
        assertEquals("CHICO MACHADO", d3.nome());
        assertEquals("https://www.alerj.rj.gov.br/Uploads/PerfilDeputado/Imagem/chico%203%20.%204.jpeg", d3.fotoUrl());
        assertEquals("https://www.alerj.rj.gov.br/Uploads/PerfilDeputado/Imagem/28012026_1149073x4.jpeg", d2.fotoUrl());
    }

    @Test
    void extraiPosseEAnteriorDeFragmentoHtml() {
        String htmlComPosse = """
                <div id="divAtuacaoAtual" class="controle_linha sanfona">
                    <h3>PARTIDO POLÍTICOS</h3>
                    <p class="margin_bottom_20">
                        Posse na ALERJ: PL - Data 11/01/2023
                    </p>
                </div>
                """;
        assertEquals(LocalDate.of(2023, 1, 11), Alerj.extrairPosseDoHtml(htmlComPosse));
        assertFalse(Alerj.temLegislaturaAnterior(htmlComPosse));

        String htmlComAnterior = """
                <div id="divAtuacaoAtual">
                    Posse na ALERJ: PODE - Data 08/01/2025
                </div>
                <div id="divAtuacao">
                    <h1>Legislaturas Anteriores</h1>
                    Posse na ALERJ: PSL - Data 29/01/2019- 12ª Legislatura
                </div>
                """;
        assertEquals(LocalDate.of(2025, 1, 8), Alerj.extrairPosseDoHtml(htmlComAnterior));
        assertTrue(Alerj.temLegislaturaAnterior(htmlComAnterior));
    }

    @Test
    void normalizaDeputadosComTempDir(@TempDir Path tempDir) throws Exception {
        Path raiz = tempDir;
        Path dados = tempDir.resolve("data");
        Contexto ctx = new Contexto(raiz, dados, null, null, Instant.parse("2026-11-05T12:00:00Z"), null);

        Path rawAlerj = ctx.raw().resolve("alerj");
        Files.createDirectories(rawAlerj.resolve("perfis"));

        String htmlDeputados = """
                <div class="lista_deputados">
                    <div class="controle_deputado">
                        <div class="imagem">
                            <a href="/Deputados/PerfilDeputado/505?Legislatura=20"><img src="/Uploads/PerfilDeputado/Imagem/505.jpg" alt="ALAN LOPES"></a>
                        </div>
                        <div class="descricao">
                            <div class="partido">PL</div>
                            <div class="nome"><a href="/Deputados/PerfilDeputado/505?Legislatura=20">ALAN LOPES</a></div>
                        </div>
                    </div>
                </div>
                """;
        Files.writeString(rawAlerj.resolve("deputados.html"), htmlDeputados);
        gravarMetadado(rawAlerj, "deputados.html", "https://www.alerj.rj.gov.br/Deputados/QuemSao");

        String htmlPerfil505 = """
                <div id="divAtuacaoAtual">
                    Posse na ALERJ: PL - Data 01/02/2023
                </div>
                """;
        Files.writeString(rawAlerj.resolve("perfis/505.html"), htmlPerfil505);
        gravarMetadado(rawAlerj, "perfis/505.html", "https://www.alerj.rj.gov.br/Deputados/PerfilDeputado/505?Legislatura=20");

        Alerj alerj = new Alerj();
        alerj.normalize(ctx);

        Path pessoasJson = ctx.normalizado().resolve("alerj/pessoas.json");
        assertTrue(Files.exists(pessoasJson));

        JsonNode pessoasNode = Json.ler(pessoasJson);
        assertEquals(1, pessoasNode.size());
        JsonNode p1 = pessoasNode.get(0);
        assertEquals("505", p1.get("id_fonte").stringValue());
        assertEquals("Alan Lopes", p1.get("nome").stringValue());
        assertEquals("PL", p1.get("partido").stringValue());
        assertEquals("deputado_estadual", p1.get("cargo").stringValue());
        assertEquals("RJ", p1.get("uf").stringValue());
        assertTrue(p1.get("em_exercicio").booleanValue());

        Path bloco505 = ctx.normalizado().resolve("alerj/blocos/505.json");
        assertTrue(Files.exists(bloco505));
        JsonNode b505 = Json.ler(bloco505);
        assertNotNull(b505.get("mandatos"));
        assertEquals(1, b505.get("mandatos").size());
        assertEquals("2023-02-01", b505.get("mandatos").get(0).get("inicio").stringValue());
        assertEquals("2027-01-31", b505.get("mandatos").get(0).get("fim").stringValue());
    }

    @Test
    void normalizePreservaDeputadoQueSaiuDaListaAtiva(@TempDir Path tempDir) throws Exception {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-07T00:00:00Z"), null);
        Path rawAlerj = ctx.raw().resolve("alerj");
        Files.createDirectories(rawAlerj.resolve("perfis"));

        String html1 = """
                <div class="lista_deputados">
                    <div class="controle_deputado">
                        <div class="imagem"><a href="/Deputados/PerfilDeputado/505?Legislatura=20"><img src="/foto/505.jpg" alt="ALAN"></a></div>
                        <div class="descricao"><div class="partido">PL</div><div class="nome"><a href="/Deputados/PerfilDeputado/505?Legislatura=20">ALAN LOPES</a></div></div>
                    </div>
                </div>
                """;
        Files.writeString(rawAlerj.resolve("deputados.html"), html1);
        gravarMetadado(rawAlerj, "deputados.html", "https://www.alerj.rj.gov.br/Deputados/QuemSao");

        Alerj alerj = new Alerj();
        alerj.normalize(ctx);

        String html2 = """
                <div class="lista_deputados">
                    <div class="controle_deputado">
                        <div class="imagem"><a href="/Deputados/PerfilDeputado/506?Legislatura=20"><img src="/foto/506.jpg" alt="NOVO"></a></div>
                        <div class="descricao"><div class="partido">PSD</div><div class="nome"><a href="/Deputados/PerfilDeputado/506?Legislatura=20">NOVO DEPUTADO</a></div></div>
                    </div>
                </div>
                """;
        Files.writeString(rawAlerj.resolve("deputados.html"), html2);
        alerj.normalize(ctx);

        JsonNode pessoas = Json.ler(ctx.normalizado().resolve("alerj/pessoas.json"));
        assertEquals(2, pessoas.size());
        Map<String, JsonNode> porId = new java.util.HashMap<>();
        pessoas.forEach(p -> porId.put(p.get("id_fonte").asText(), p));

        org.junit.jupiter.api.Assertions.assertFalse(porId.get("505").get("em_exercicio").booleanValue());
        assertEquals("Fora de exercício", porId.get("505").get("situacao").stringValue());
        assertTrue(porId.get("506").get("em_exercicio").booleanValue());
    }

    private static void gravarMetadado(Path pastaFonte, String relativo, String url) throws IOException {
        Path arquivo = pastaFonte.resolve(relativo);
        Path meta = arquivo.resolveSibling(arquivo.getFileName() + ".meta.json");
        var arq = new Coleta.Arquivo(url, "raw/alerj/" + relativo, "hash-teste", 100, Instant.now());
        Json.gravar(meta, arq, true);
    }

    @Test
    void coletaAListaEOsPerfisNoPortalQueExigeCookie(@TempDir Path tmp) throws Exception {
        List<String> entregues = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/Deputados/", troca -> {
            String cookie = troca.getRequestHeaders().getFirst("Cookie");
            URI pedido = troca.getRequestURI();
            if (cookie == null || !cookie.contains("AspxAutoDetectCookieSupport=1")) {
                // Como o portal: dá o cookie e redireciona para a mesma página, quantas vezes ela for pedida sem ele.
                troca.getResponseHeaders().add("Set-Cookie", "AspxAutoDetectCookieSupport=1; path=/");
                troca.getResponseHeaders().add("Location", pedido.getPath() + "?Legislatura=20&AspxAutoDetectCookieSupport=1");
                troca.sendResponseHeaders(302, -1);
                troca.close();
                return;
            }
            entregues.add(pedido.getPath());
            byte[] bytes = (pedido.getPath().endsWith("/QuemSao") ? """
                    <div class="controle_deputado">
                        <div class="imagem">
                            <a href="/Deputados/PerfilDeputado/505?Legislatura=20"><img src="/Uploads/PerfilDeputado/Imagem/a.jpg" alt="ALAN LOPES"></a>
                        </div>
                        <div class="descricao">
                            <div class="partido">PL</div>
                            <div class="nome"><a href="/Deputados/PerfilDeputado/505?Legislatura=20">ALAN LOPES</a></div>
                        </div>
                        <span></span>
                    </div>
                    """ : "<html>perfil</html>").getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            Http http = new Http("teste/0", 1);
            http.respeitar("localhost", Duration.ofMillis(1));
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), http, null, Instant.parse("2026-12-24T06:30:00Z"), null);
            Coleta coleta = new Coleta(ctx, "alerj", null);
            new Alerj().coletarPortal(ctx, coleta, "http://localhost:" + servidor.getAddress().getPort());
            assertEquals(List.of("/Deputados/QuemSao", "/Deputados/PerfilDeputado/505"), entregues);
            assertEquals(List.of(), coleta.reservasUsadas());
            assertEquals("<html>perfil</html>", Files.readString(tmp.resolve("data/raw/alerj/perfis/505.html")));
        } finally {
            servidor.stop(0);
        }
    }
}
