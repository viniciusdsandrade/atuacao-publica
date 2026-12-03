package etl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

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
        Meta.Cursor cursor = new Meta.Cursor("teste", "parcial", hoje, hoje, null, null, null, List.of(), parciais);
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
