package etl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta.Politica;

class ColetaTest {

    @TempDir
    Path tmp;

    @Test
    void orcamentoEsgotadoNaoVaiARedeEDeixaAFonteParcial() throws Exception {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
        Coleta coleta = new Coleta(ctx, "teste", Duration.ZERO);
        assertTrue(coleta.orcamentoEsgotado());
        assertNull(coleta.obterOpcional("https://exemplo.invalid/a", "grupo/a.json", "application/json", Politica.SEMPRE));
        assertThrows(IOException.class,
                () -> coleta.obter("https://exemplo.invalid/b", "grupo/b.json", "application/json", Politica.SEMPRE));
        assertEquals(1, coleta.reservasUsadas().size());
        assertTrue(coleta.reservasUsadas().getFirst().contains("orçamento de tempo"));
    }

    @Test
    void requisicaoQueJaEsperavaNoClienteNaoSaiDepoisDoOrcamento() {
        Http http = new Http("teste/0", 1);
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), http, null, Instant.now(), null);
        new Coleta(ctx, "teste", Duration.ZERO);
        // Requisição que passou por obter antes do fim do orçamento e esperava vaga: desiste sem ir à rede.
        IOException erro = assertThrows(IOException.class,
                () -> http.baixar("https://exemplo.invalid/a", tmp.resolve("a.json"), "application/json"));
        assertTrue(erro instanceof Http.PrazoEsgotado);
        assertEquals("nenhuma", http.tentativasFalhas());
    }

    @Test
    void hostQueNaoCompletaConexaoSaiDoProcesso() {
        Http http = new Http("teste/0", 1);
        // Duas conexões seguidas sem completar ainda não tiram o host.
        assertFalse(http.conexaoFalhou("portal.invalid"));
        assertFalse(http.conexaoFalhou("portal.invalid"));
        assertDoesNotThrow(() -> http.conferirConexao("portal.invalid"));
        // A terceira tira: a requisição seguinte falha na hora, sem ir à rede.
        assertTrue(http.conexaoFalhou("portal.invalid"));
        IOException erro = assertThrows(IOException.class,
                () -> http.baixar("https://portal.invalid/a", tmp.resolve("a.json"), "application/json"));
        assertTrue(erro instanceof Http.SemConexao);
        assertEquals("nenhuma", http.tentativasFalhas());
        // Outro host segue normal.
        assertDoesNotThrow(() -> http.conferirConexao("outro.invalid"));
    }

    @Test
    void respostaDoHostZeraAContagemDeConexoes() {
        Http http = new Http("teste/0", 1);
        http.conexaoFalhou("portal.invalid");
        http.conexaoFalhou("portal.invalid");
        http.conexaoCompletou("portal.invalid");
        // Só conexões seguidas contam: depois de uma resposta, a contagem recomeça.
        assertFalse(http.conexaoFalhou("portal.invalid"));
        assertDoesNotThrow(() -> http.conferirConexao("portal.invalid"));
    }

    @Test
    void copiaDeOutraUrlNoMesmoCaminhoNaoValeComoCache() throws Exception {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
        Path arquivo = ctx.raw().resolve("teste").resolve("grupo").resolve("a.json");
        java.nio.file.Files.createDirectories(arquivo.getParent());
        java.nio.file.Files.writeString(arquivo, "{}");
        Coleta.Arquivo copia = new Coleta.Arquivo("https://exemplo.invalid/a?legislatura=19", "raw/teste/grupo/a.json", "x", 2,
                Instant.now());
        Json.gravar(arquivo.resolveSibling("a.json.meta.json"), copia, true);
        Coleta coleta = new Coleta(ctx, "teste", Duration.ZERO);
        assertEquals(copia, coleta.obterOpcional("https://exemplo.invalid/a?legislatura=19", "grupo/a.json", "application/json",
                Politica.SE_AUSENTE));
        assertNull(coleta.obterOpcional("https://exemplo.invalid/a?legislatura=18", "grupo/a.json", "application/json",
                Politica.SE_AUSENTE));
    }

    @Test
    void marcadorVazioDeRecursoInexistenteValeComoCache() throws Exception {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
        Path arquivo = ctx.raw().resolve("teste").resolve("dias").resolve("2026-01-01.html");
        java.nio.file.Files.createDirectories(arquivo.getParent());
        java.nio.file.Files.write(arquivo, new byte[0]);
        Coleta.Arquivo vazio = new Coleta.Arquivo("https://exemplo.invalid/dias/2026-01-01", "raw/teste/dias/2026-01-01.html", "", 0,
                Instant.now());
        Json.gravar(arquivo.resolveSibling("2026-01-01.html.meta.json"), vazio, true);
        Coleta coleta = new Coleta(ctx, "teste", Duration.ZERO);
        // Dia sem agenda já conhecido: não volta à rede nem conta como falha.
        assertEquals(vazio, coleta.obterOuVazio("https://exemplo.invalid/dias/2026-01-01", "dias/2026-01-01.html", "text/html",
                Politica.SE_AUSENTE));
        assertTrue(coleta.reservasUsadas().isEmpty());
    }

    @Test
    void recursoQueSegueInexistenteNaoContaComoFalha() throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            troca.sendResponseHeaders(404, -1);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/cotas/Ano-2027.json.zip";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            // No primeiro dia do ano, o arquivo ainda não existe (ADR-0105). No segundo, o vazio do primeiro está no cache.
            for (int dia = 1; dia <= 2; dia++) {
                Coleta coleta = new Coleta(ctx, "camara", null);
                assertEquals(0, coleta.obterOuVazio(url, "cotas/Ano-2027.json.zip", "application/zip", Politica.SEMPRE).bytes());
                assertTrue(coleta.reservasUsadas().isEmpty(), "dia " + dia);
            }
            assertNull(Coleta.doPeriodo(ctx, "camara", "cotas/Ano-2027.json.zip", false));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void listaVaziaNaoApagaACopiaAnterior() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("{\"dados\": [1, 2, 3]}");
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/deputados";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            Coleta cheia = new Coleta(ctx, "camara", null);
            obterLista(cheia, url);
            assertTrue(cheia.reservasUsadas().isEmpty());
            // No dia da posse, a API responde 200 com a lista vazia: os da véspera seguem em exercício (ADR-0104).
            resposta.set("{\"dados\": []}");
            Coleta vazia = new Coleta(ctx, "camara", null);
            Coleta.Arquivo arquivo = obterLista(vazia, url);
            assertEquals(3, Json.ler(Coleta.caminho(ctx, arquivo)).path("dados").size());
            assertTrue(vazia.reservasUsadas().getFirst().contains("deputados em exercício: a resposta tem 0, e o mínimo é 2"),
                    vazia.reservasUsadas().toString());
            // O alerta não espera o prazo dos demais grupos (ADR-0107).
            assertEquals(Coleta.LISTAGEM, vazia.parciais(List.of()).getFirst().grupo());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void paginaDeDesafioNaoTrocaACopiaEmFonteSemConferencia() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("<html><body><table><tr><td>PL 1/2026</td></tr></table></body></html>");
        AtomicInteger pedidos = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            pedidos.incrementAndGet();
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String base = "http://localhost:" + servidor.getAddress().getPort() + "/lista?pagina=";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            int paginas = Coleta.LIMITE_DE_FALHAS + 2;
            Coleta antes = new Coleta(ctx, "teste", null);
            for (int p = 1; p <= paginas; p++) {
                antes.obter(base + p, "lista/" + p + ".html", "text/html", Politica.SEMPRE);
            }
            assertEquals(paginas, pedidos.get());
            // O portal passa a responder 200 com a tela de espera do Cloudflare (ADR-0128).
            resposta.set(DesafioTest.ESPERA);
            Coleta depois = new Coleta(ctx, "teste", null);
            for (int p = 1; p <= paginas; p++) {
                Coleta.Arquivo a = depois.obter(base + p, "lista/" + p + ".html", "text/html", Politica.SEMPRE);
                assertTrue(Texto.lerArquivo(Coleta.caminho(ctx, a)).contains("PL 1/2026"), "página " + p);
            }
            assertEquals(paginas + Coleta.LIMITE_DE_FALHAS, pedidos.get(), "depois de três desafios, o grupo para");
            assertEquals(List.of("lista: " + paginas + " arquivo(s) sem atualização, com cópia anterior quando existe "
                    + "(página de verificação de acesso no lugar da pedida)"), depois.reservasUsadas());
            try (var arquivos = java.nio.file.Files.list(ctx.raw())) {
                assertEquals(List.of("teste"), arquivos.map(p -> p.getFileName().toString()).toList(), "sem temporário sobrando");
            }
            // A página própria do portal, com o componente Turnstile que a cópia não tinha, como na ALMT (ADR-0124).
            resposta.set(DesafioTest.VERIFICANDO);
            Coleta portal = new Coleta(ctx, "teste", null);
            Coleta.Arquivo a = portal.obter(base + "1", "lista/1.html", "text/html", Politica.SEMPRE);
            assertTrue(Texto.lerArquivo(Coleta.caminho(ctx, a)).contains("PL 1/2026"));
            assertTrue(portal.reservasUsadas().getFirst().contains("página de verificação de acesso"), portal.reservasUsadas().toString());
            // Sem cópia, a tela de espera também falha: a fonte não guarda o desafio como dado.
            resposta.set(DesafioTest.ESPERA);
            Coleta nova = new Coleta(ctx, "outra", null);
            assertNull(nova.obterOpcional(base + "1", "lista/1.html", "text/html", Politica.SEMPRE));
            assertThrows(IOException.class, () -> nova.obter(base + "2", "lista/2.html", "text/html", Politica.SEMPRE));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void respostaSemDadoNaoTrocaACopiaQueTem() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("gasto: 10");
        AtomicInteger pedidos = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            pedidos.incrementAndGet();
            ByteArrayOutputStream corpo = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(corpo)) {
                gz.write(resposta.get().getBytes(StandardCharsets.UTF_8));
            }
            troca.getResponseHeaders().set("Content-Encoding", "gzip");
            troca.sendResponseHeaders(200, corpo.size());
            troca.getResponseBody().write(corpo.toByteArray());
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            int meses = Coleta.LIMITE_DE_FALHAS + 1;
            for (int mes = 1; mes <= meses; mes++) {
                obterGastos(new Coleta(ctx, "alrs", null), url, mes);
            }
            // Quem saiu do cargo: o portal responde 200, sem dado, em todos os meses (ADR-0114).
            resposta.set("nenhuma ocorrência");
            Coleta depois = new Coleta(ctx, "alrs", null);
            for (int mes = 1; mes <= meses; mes++) {
                assertEquals("gasto: 10", Texto.lerArquivo(Coleta.caminho(ctx, obterGastos(depois, url, mes))));
            }
            assertEquals(2 * meses, pedidos.get(), "não é falha do servidor: todos os meses são pedidos");
            assertTrue(depois.reservasUsadas().getFirst().startsWith("gastos: 4 arquivo(s) sem atualização"), depois.reservasUsadas().toString());
            assertTrue(depois.reservasUsadas().getFirst().contains("a resposta veio sem dado, e a cópia anterior tem"));
            assertTrue(depois.reservasUsadas().getFirst().matches(".*; a resposta tinha [1-9]\\d* bytes\\)"), depois.reservasUsadas().getFirst());
            // Sem cópia com dado, a resposta vazia vale. A resposta com dado troca a cópia.
            assertEquals("nenhuma ocorrência", Texto.lerArquivo(Coleta.caminho(ctx, obterGastos(depois, url, 9))));
            Coleta vazia = new Coleta(ctx, "alrs", null);
            obterGastos(vazia, url, 9);
            assertTrue(vazia.reservasUsadas().isEmpty(), "sem dado antes e depois: nada se perdeu");
            resposta.set("gasto: 12");
            Coleta boa = new Coleta(ctx, "alrs", null);
            assertEquals("gasto: 12", Texto.lerArquivo(Coleta.caminho(ctx, obterGastos(boa, url, 1))));
            assertEquals("gasto: 12", Texto.lerArquivo(Coleta.caminho(ctx, obterGastos(boa, url, 9))));
            assertTrue(boa.reservasUsadas().isEmpty());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void recursoQuePodeFaltarTambemNaoPerdeODado() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("perfil: Ana");
        AtomicInteger status = new AtomicInteger(200);
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(status.get(), corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            Coleta primeira = new Coleta(ctx, "ales", null);
            assertEquals("perfil: Ana", Texto.lerArquivo(Coleta.caminho(ctx, obterPerfil(primeira, url))));
            // O endereço leva a outra página, com status 200.
            resposta.set("página genérica");
            Coleta generica = new Coleta(ctx, "ales", null);
            assertEquals("perfil: Ana", Texto.lerArquivo(Coleta.caminho(ctx, obterPerfil(generica, url))));
            assertEquals(1, generica.reservasUsadas().size());
            // O 404 segue a regra de obterOuVazio: não troca a cópia com conteúdo, e sem cópia guarda o vazio.
            status.set(404);
            Coleta semPagina = new Coleta(ctx, "ales", null);
            assertEquals("perfil: Ana", Texto.lerArquivo(Coleta.caminho(ctx, obterPerfil(semPagina, url))));
            assertEquals(0, obterPerfil(new Coleta(ctx, "alba", null), url).bytes());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void listaVaziaDaApiNaoTrocaACopiaENaoSeguraASemana() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("{\"lista\":[{\"codigo\":1}]}");
        AtomicInteger pedidos = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            pedidos.incrementAndGet();
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/filtrar";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            obterAno(new Coleta(ctx, "alep", null), url, 2026, Politica.SEMPRE);
            // A API responde 200, com sucesso e a lista vazia, ou com uma página que não é JSON (ADR-0131).
            for (String semDado : List.of("{\"sucesso\":true,\"lista\":[]}", "<html>erro</html>")) {
                resposta.set(semDado);
                Coleta vazia = new Coleta(ctx, "alep", null);
                Coleta.Arquivo copia = obterAno(vazia, url, 2026, Politica.SEMPRE);
                assertEquals(1, Json.ler(Coleta.caminho(ctx, copia)).path("lista").size());
                assertEquals(1, vazia.reservasUsadas().size(), "a fonte fica parcial");
            }
            // Com dado, a cópia de ano fechado não é pedida de novo.
            pedidos.set(0);
            obterAno(new Coleta(ctx, "alep", null), url, 2026, Politica.SE_AUSENTE);
            assertEquals(0, pedidos.get());
            // Sem cópia, a lista vazia vale, como em janeiro. Ela é pedida de novo na execução seguinte, em qualquer política.
            resposta.set("{\"sucesso\":true,\"lista\":[]}");
            Coleta janeiro = new Coleta(ctx, "alep", null);
            obterAno(janeiro, url, 2027, Politica.SE_AUSENTE);
            assertTrue(janeiro.reservasUsadas().isEmpty());
            resposta.set("{\"lista\":[{\"codigo\":2}]}");
            Coleta.Arquivo nova = obterAno(new Coleta(ctx, "alep", null), url, 2027, Politica.SE_AUSENTE);
            assertEquals(2, Json.ler(Coleta.caminho(ctx, nova)).path("lista").get(0).path("codigo").asInt());
            assertEquals(2, pedidos.get());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void formularioSemDadoNaoTrocaACopiaQueTem() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("cartão: 1");
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/";
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
            Coleta.SemDado semCartao = arquivo -> !Texto.lerArquivo(arquivo).contains("cartão:");
            new Coleta(ctx, "alepa", null).obterFormularioSemPerder(url, java.util.Map.of("ano", "2026"), "p/1.html", "text/html",
                    Politica.SEMPRE, semCartao);
            resposta.set("nenhum registro");
            Coleta vazia = new Coleta(ctx, "alepa", null);
            Coleta.Arquivo copia = vazia.obterFormularioSemPerder(url, java.util.Map.of("ano", "2026"), "p/1.html", "text/html",
                    Politica.SEMPRE, semCartao);
            assertEquals("cartão: 1", Texto.lerArquivo(Coleta.caminho(ctx, copia)));
            assertEquals(1, vazia.reservasUsadas().size());
        } finally {
            servidor.stop(0);
        }
    }

    private static Coleta.Arquivo obterAno(Coleta coleta, String url, int ano, Politica politica) throws Exception {
        return coleta.obterPostSemPerder(url, "{\"ano\":" + ano + "}", "proposicoes/" + ano + ".json", "application/json", politica,
                Coleta.semItens("lista"));
    }

    private static Coleta.Arquivo obterPerfil(Coleta coleta, String url) throws Exception {
        return coleta.obterOuVazioSemPerder(url, "perfis/1.html", "text/html", Politica.SEMPRE,
                arquivo -> !Texto.lerArquivo(arquivo).contains("perfil:"));
    }

    private static Coleta.Arquivo obterGastos(Coleta coleta, String url, int mes) throws Exception {
        return coleta.obterSemPerder(url + mes, "gastos/" + mes + ".html", "text/html", Politica.SEMPRE,
                arquivo -> Texto.lerArquivo(arquivo).contains("nenhuma ocorrência"));
    }

    @Test
    void paginaQueNaoEAPedidaNaoEntraNoCache() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>("tramitação: 1");
        AtomicInteger pedidos = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            pedidos.incrementAndGet();
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/";
            Instant antes = Instant.parse("2026-12-04T07:00:00Z");
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, antes, null);
            assertEquals("tramitação: 1", Texto.lerArquivo(Coleta.caminho(ctx, obterTramitacao(new Coleta(ctx, "almt", null), url, 1))));
            // O portal responde 200 com a página de um desafio no lugar da pedida (ADR-0124).
            resposta.set("verificando acesso");
            ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, antes.plus(Duration.ofDays(1)), null);
            Coleta depois = new Coleta(ctx, "almt", null);
            Coleta.Arquivo copia = obterTramitacao(depois, url, 1);
            assertEquals("tramitação: 1", Texto.lerArquivo(Coleta.caminho(ctx, copia)));
            assertEquals(antes, copia.capturadoEm());
            for (int id = 2; id <= Coleta.LIMITE_DE_FALHAS + 2; id++) {
                assertNull(obterTramitacao(depois, url, id), "sem cópia anterior, não há o que publicar");
            }
            assertEquals(1 + Coleta.LIMITE_DE_FALHAS, pedidos.get(), "depois de três recusas, o grupo não é mais pedido na execução");
            try (java.util.stream.Stream<Path> guardados = java.nio.file.Files.walk(ctx.raw())) {
                assertEquals(List.of("1.html", "1.html.meta.json"), guardados.filter(java.nio.file.Files::isRegularFile)
                        .map(a -> a.getFileName().toString()).sorted().toList(), "a página recusada não fica no cache");
            }
            assertTrue(depois.reservasUsadas().getFirst().contains("página de verificação de acesso"), depois.reservasUsadas().toString());
            assertEquals(antes, depois.parciais(List.of()).getFirst().desde());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void recursoQuePodeNaoExistirTambemTemConferencia() throws Exception {
        AtomicReference<String> resposta = new AtomicReference<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            byte[] corpo = resposta.get().getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(resposta.get().equals("Blocos não encontrados.") ? 404 : 200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String url = "http://localhost:" + servidor.getAddress().getPort() + "/blocos?legislatura=58";
            // Legislatura sem bloco, página de erro, lista de blocos e um 404 depois dela (ADR-0146).
            List<String> respostas = List.of("Blocos não encontrados.", "<html>manutenção</html>", "<blocos/>", "Blocos não encontrados.");
            List<String> guardadas = List.of("", "", "<blocos/>", "<blocos/>");
            List<Boolean> parciais = List.of(false, true, false, true);
            for (int dia = 0; dia < respostas.size(); dia++) {
                resposta.set(respostas.get(dia));
                Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
                Coleta coleta = new Coleta(ctx, "camara", null);
                Coleta.Arquivo arquivo = coleta.obterOuVazioConferido(url, "blocos/L58.xml", "text/xml", Politica.SEMPRE, baixado -> {
                    if (!Texto.lerArquivo(baixado).startsWith("<blocos")) {
                        throw new IOException("a resposta não é a lista de blocos");
                    }
                });
                assertEquals(guardadas.get(dia), Texto.lerArquivo(Coleta.caminho(ctx, arquivo)), "dia " + dia);
                assertEquals(parciais.get(dia), !coleta.reservasUsadas().isEmpty(), "dia " + dia);
            }
        } finally {
            servidor.stop(0);
        }
    }

    private static Coleta.Arquivo obterTramitacao(Coleta coleta, String url, int id) throws Exception {
        return coleta.obterConferido(url + id, "tramitacoes/" + id + ".html", "text/html", Politica.SEMPRE, arquivo -> {
            if (!Texto.lerArquivo(arquivo).contains("tramitação:")) {
                throw new IOException("página de verificação de acesso no lugar da pedida");
            }
        });
    }

    @Test
    void grupoParcialTemADataDoDadoEmUso() throws Exception {
        Instant hoje = Instant.parse("2026-12-03T06:00:00Z");
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, hoje, null);
        for (String dia : List.of("20", "19")) {
            Path arquivo = ctx.raw().resolve("teste").resolve("sagl").resolve(dia + ".json");
            java.nio.file.Files.createDirectories(arquivo.getParent());
            java.nio.file.Files.writeString(arquivo, "{}");
            Json.gravar(arquivo.resolveSibling(dia + ".json.meta.json"), new Coleta.Arquivo("https://exemplo.invalid/" + dia,
                    "raw/teste/sagl/" + dia + ".json", "x", 2, Instant.parse("2026-11-" + dia + "T06:00:00Z")), true);
        }
        Coleta coleta = new Coleta(ctx, "teste", Duration.ZERO);
        coleta.obter("https://exemplo.invalid/20", "sagl/20.json", "application/json", Politica.SEMPRE);
        coleta.obter("https://exemplo.invalid/19", "sagl/19.json", "application/json", Politica.SEMPRE);
        coleta.obterOpcional("https://exemplo.invalid/a", "reunioes/a.json", "application/json", Politica.SE_AUSENTE);
        coleta.obterOpcional("https://exemplo.invalid/b", "votos/b.json", "application/json", Politica.SE_AUSENTE);

        Instant primeira = Instant.parse("2026-11-25T06:00:00Z");
        List<Meta.Parcial> parciais = coleta.parciais(List.of(new Meta.Parcial("reunioes", 9, primeira, "HTTP 500"),
                new Meta.Parcial("sagl", 1, Instant.parse("2026-11-01T06:00:00Z"), "HTTP 500")));
        String erro = "orçamento de tempo de 0 min esgotado";
        // Com cópia, vale a mais antiga em uso. Sem cópia, a primeira das execuções seguidas em que o grupo faltou.
        assertEquals(List.of(new Meta.Parcial("reunioes", 1, primeira, erro),
                new Meta.Parcial("sagl", 2, Instant.parse("2026-11-19T06:00:00Z"), erro),
                new Meta.Parcial("votos", 1, hoje, erro)), parciais);
        Meta.Cursor cursor = new Meta.Cursor("teste", "parcial", hoje, hoje, null, null, null, List.of(), parciais, null);
        assertEquals(Instant.parse("2026-11-19T06:00:00Z"), cursor.parcialDesde());
    }

    private static Coleta.Arquivo obterLista(Coleta coleta, String url) throws Exception {
        return coleta.obterDerivado(url, "deputados.json", "application/json", Politica.SEMPRE,
                Coleta.comAoMenos(2, "deputados em exercício", r -> r.path("dados").size()));
    }

    @Test
    void soOPeriodoCorrentePodeFaltarNoCache() {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), null, null, Instant.now(), null);
        assertNull(Coleta.doPeriodo(ctx, "camara", "arquivos/votacoes-2027.json", true));
        assertThrows(IllegalStateException.class, () -> Coleta.doPeriodo(ctx, "camara", "arquivos/votacoes-2026.json", false));
    }

    @Test
    void semOrcamentoNadaMuda() {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.now(), null);
        Coleta coleta = new Coleta(ctx, "teste", null);
        assertTrue(!coleta.orcamentoEsgotado());
        coleta.falhaParcial("deputados", "123: HTTP 504");
        assertEquals(1, coleta.reservasUsadas().size());
        assertTrue(coleta.reservasUsadas().getFirst().startsWith("deputados: 1 arquivo(s)"));
    }

    @Test
    void prazoDoJobEncurtaOOrcamentoDoPasso() {
        Instant agora = Instant.parse("2026-11-23T08:00:00Z");
        assertEquals(Duration.ofMinutes(15), Coleta.orcamento("15", null, agora));
        assertEquals(Duration.ofMinutes(15), Coleta.orcamento("15", "2026-11-23T09:00:00Z", agora));
        assertEquals(Duration.ofMinutes(4), Coleta.orcamento("15", "2026-11-23T08:04:00Z", agora));
        assertEquals(Duration.ZERO, Coleta.orcamento("15", "2026-11-23T07:59:00Z", agora));
        assertEquals(Duration.ofMinutes(4), Coleta.orcamento(null, "2026-11-23T08:04:00Z", agora));
        assertNull(Coleta.orcamento(" ", " ", agora));
    }

    @Test
    void anoAnteriorFicaAbertoAteMarco() {
        assertEquals(Politica.SEMPRE, Politica.porAno(2025, LocalDate.of(2026, 3, 31)));
        assertEquals(Politica.SE_AUSENTE, Politica.porAno(2025, LocalDate.of(2026, 4, 1)));
    }

    @Test
    void anoCorrenteFicaAbertoEAnosAntigosFicamFechados() {
        assertEquals(Politica.SEMPRE, Politica.porAno(2026, LocalDate.of(2026, 1, 1)));
        assertEquals(Politica.SE_AUSENTE, Politica.porAno(2024, LocalDate.of(2026, 1, 1)));
    }

    @Test
    void copiaSemanalRenovaUmaVezEmSeteDias() {
        Instant capturada = Instant.parse("2026-10-01T06:00:00Z");
        for (String caminho : List.of("deputados/1001.json", "deputados/1002.json", "frentes/1003.json")) {
            int renovacoes = 0;
            for (int dia = 0; dia < 7; dia++) {
                if (Coleta.vencida(caminho, capturada, capturada.plus(Duration.ofDays(dia)).plusSeconds(60))) {
                    renovacoes++;
                }
            }
            assertEquals(1, renovacoes, caminho);
        }
    }

    @Test
    void paginasDaMesmaListaRenovamNoMesmoDia() throws Exception {
        // Lista que desloca: com um dia por página, o item que muda de página entre duas renovações some.
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), null, Instant.parse("2026-10-01T06:00:00Z"), null);
        List<String> paginas = List.of("proposicoes/PL-2026-1.json", "proposicoes/PL-2026-2.json", "proposicoes/IND-2026-82.json");
        for (int dia = 0; dia < 7; dia++) {
            Instant agora = Instant.parse("2026-10-01T06:00:00Z").plus(Duration.ofDays(dia)).plusSeconds(60);
            java.util.Set<Boolean> vencidas = new java.util.HashSet<>();
            for (String pagina : paginas) {
                vencidas.add(Coleta.vencida(Coleta.pasta(pagina), Instant.parse("2026-10-01T06:00:00Z"), agora));
            }
            assertEquals(1, vencidas.size(), "dia " + dia);
        }
        assertEquals(Politica.SEMANAL_EM_LISTA, Politica.porAnoSemanalEmLista(2026, LocalDate.of(2026, 11, 10)));
        assertEquals(Politica.SE_AUSENTE, Politica.porAnoSemanalEmLista(2024, LocalDate.of(2026, 11, 10)));
    }

    @Test
    void copiaSemanalComMaisDeUmaSemanaVence() {
        Instant agora = Instant.parse("2026-10-30T06:00:00Z");
        assertTrue(Coleta.vencida("deputados/1001.json", agora.minus(Duration.ofDays(8)), agora));
    }
}
