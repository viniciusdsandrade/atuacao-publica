package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Json;

/** Pesquisa de proposições da ALMT (ADR-0085). Fixture minimizada da página de 2026-11-21. */
class AlmtProposicoesTest {

    private static final String HTML = """
            <div>
                <h3 class="fs-16">ESTABELECE CRITÉRIOS PARA ENTREGA DOS RECURSOS AOS MUNICÍPIOS.</h3>
                <div class="text-muted mb-2">
                    Projeto de lei nº 2/2025 Dep. Eduardo Botelho
                    -
                    Protocolo nº 3/2025 -  Processo nº 3/2025
                </div>
                <div id="collapse-group-154139"><a href="/storage/webdisco/cp/20250106104923121100.pdf">PDF</a>
                <a href="/proposicao/cpdoc/154139/visualizar">Ver</a></div>
                <h3 class="fs-16">ALTERA A LEI Nº 11.488.</h3>
                <div class="text-muted mb-2">Projeto de lei nº 1/2025 Mesa Diretora - Protocolo nº 2/2025 - Processo nº 2/2025</div>
                <div id="collapse-group-154212"></div>
            </div>
            """;

    private static final AlmtProposicoes.Tipo PL = new AlmtProposicoes.Tipo("PL", 1);

    private static final String FORMULARIO = "<form name=\"almt_form_proposicao_search_proposicao\" method=\"get\"></form>";

    private static final String TRAMITACAO = """
            <h4 class="fs-18 fw-bold">Tramitação</h4>
            <turbo-frame id="proposicao-tramitacoes-154139">
                <div class="mb-1">
                    24/02/2025 -
                    Aguardando Sanção Governamental
                </div>
            </turbo-frame>
            """;

    /** Página que o portal devolveu no lugar da pedida (ADR-0124). Fixture minimizada da resposta de 2026-12-10. */
    private static final String DESAFIO = """
            <html lang="pt-BR">
                <head>
                    <script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer referrerpolicy="no-referrer"></script>
                    <title>Assembleia Legislativa do Estado de Mato Grosso</title>
                </head>
                <body>
                    <h1>Verificando Acesso</h1>
                    <p>Um momento enquanto verificamos sua conexão.</p>
                    <form action="/challenge" method="post" id="captcha-form" accept-charset="UTF-8">
                        <div data-callback="captchaCallback" class="cf-turnstile"></div>
                    </form>
                </body>
            </html>
            """;

    @Test
    void itemComNumeroAutorEPdf() {
        List<AlmtProposicoes.Item> itens = AlmtProposicoes.itens(HTML);

        assertEquals(2, itens.size());
        AlmtProposicoes.Item i = itens.getFirst();
        assertEquals("154139", i.documento());
        assertEquals("ESTABELECE CRITÉRIOS PARA ENTREGA DOS RECURSOS AOS MUNICÍPIOS.", i.ementa());
        assertEquals(2, i.numero());
        assertEquals(2025, i.ano());
        assertEquals("Dep. Eduardo Botelho", i.autores());
        assertEquals("/storage/webdisco/cp/20250106104923121100.pdf", i.pdf());
        assertEquals("Mesa Diretora", itens.get(1).autores());
    }

    @Test
    void autorComTratamentoDeDeputado() {
        AutoriaPorNome autoria = new AutoriaPorNome(java.util.Map.of("1", "Eduardo Botelho", "2", "Dr. Eugênio"));

        assertEquals("1", autoria.id("Dep. Eduardo Botelho"));
        assertEquals("2", autoria.id("Dep. Dr. Eugênio"));
    }

    @Test
    void ultimoAndamentoDaTramitacao() {
        String html = """
                <turbo-frame><div class="mb-1">
                    24/02/2025 -
                    Aguardando Sanção Governamental
                </div><div class="mb-1">
                    27/02/2025 -
                    Lei n&deg; 12.809/2025 D.O. Estado(n&deg; 28940 - 27/02/2025)
                </div></turbo-frame>
                """;

        assertEquals("Lei n° 12.809/2025 D.O. Estado(n° 28940 - 27/02/2025)", AlmtProposicoes.ultimoAndamento(html));
        assertEquals(null, AlmtProposicoes.ultimoAndamento("<div>sem tramitação</div>"));
    }

    @Test
    void tramitacaoSemCopiaVemPrimeiroEDepoisACopiaMaisAntiga(@TempDir Path tempDir) throws IOException {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-12-05T06:30:00Z"), null);
        Path pasta = tempDir.resolve("data/raw/almt/tramitacoes");
        Files.createDirectories(pasta);
        gravarTramitacao(pasta, "40", Instant.parse("2026-12-01T07:00:00Z"));
        gravarTramitacao(pasta, "20", Instant.parse("2026-11-27T07:19:03Z"));
        gravarTramitacao(pasta, "10", Instant.parse("2026-11-30T07:00:00Z"));
        gravarTramitacao(pasta, "30", Instant.parse("2026-11-28T07:00:00Z"));
        // A cópia do 30 sumiu do cache e ficou só o .meta.json: conta como sem cópia.
        Files.delete(pasta.resolve("30.html"));

        // Da proposição mais nova para a mais velha. O 50 nunca foi coletado.
        List<String> ordem = AlmtProposicoes.ordemDaTramitacao(ctx, List.of("50", "40", "30", "20", "10"));

        assertEquals(List.of("50", "30", "20", "10", "40"), ordem);
    }

    @Test
    void soValeAPaginaPedida(@TempDir Path tempDir) throws IOException {
        Path lista = Files.writeString(tempDir.resolve("lista.html"), FORMULARIO + HTML);
        Path tramitacao = Files.writeString(tempDir.resolve("tramitacao.html"), TRAMITACAO);
        Path desafio = Files.writeString(tempDir.resolve("desafio.html"), DESAFIO);

        assertDoesNotThrow(() -> AlmtProposicoes.conferenciaDaLista().conferir(lista));
        assertDoesNotThrow(() -> AlmtProposicoes.conferenciaDaTramitacao("154139").conferir(tramitacao));
        IOException recusa = assertThrows(IOException.class, () -> AlmtProposicoes.conferenciaDaLista().conferir(desafio));
        assertEquals("página de verificação de acesso no lugar da pedida", recusa.getMessage());
        assertThrows(IOException.class, () -> AlmtProposicoes.conferenciaDaTramitacao("154139").conferir(desafio));
        // A tramitação de outra proposição também não é a pedida.
        IOException outra = assertThrows(IOException.class, () -> AlmtProposicoes.conferenciaDaTramitacao("154140").conferir(tramitacao));
        assertEquals("página fora do formato", outra.getMessage());
    }

    @Test
    void comODesafioAColetaPedeTresPaginasPorPastaEValeACopia(@TempDir Path tempDir) throws Exception {
        AtomicInteger pedidos = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            pedidos.incrementAndGet();
            byte[] corpo = DESAFIO.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String site = "http://localhost:" + servidor.getAddress().getPort();
            Http http = new Http("teste/0", 1);
            http.respeitar("localhost", Duration.ofMillis(1));
            Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), http, null, Instant.parse("2026-12-11T06:30:00Z"), null);
            Path listas = Files.createDirectories(tempDir.resolve("data/raw/almt/proposicoes"));
            Path pasta = Files.createDirectories(tempDir.resolve("data/raw/almt/tramitacoes"));
            Instant valida = Instant.parse("2026-12-02T07:12:45Z");
            Json.gravar(listas.resolve("PL-2026-1.html.meta.json"), new Coleta.Arquivo(AlmtProposicoes.url(site, PL, 2026, 1),
                    "raw/almt/proposicoes/PL-2026-1.html.gz", "abc", 1, valida), true);
            StringBuilder lista = new StringBuilder(FORMULARIO);
            List<String> ids = List.of("1", "2", "3", "4", "5");
            for (String id : ids) {
                lista.append("<h3 class=\"fs-16\">EMENTA</h3><div class=\"text-muted mb-2\">Projeto de lei nº ").append(id)
                        .append("/2026 Mesa Diretora - Protocolo nº 1/2026</div><div id=\"collapse-group-").append(id).append("\"></div>");
                // Todas as tramitações passaram de uma semana no cache.
                gravarCompactada(pasta.resolve(id + ".html.gz"), TRAMITACAO.replace("154139", id), valida);
                Json.gravar(pasta.resolve(id + ".html.meta.json"), new Coleta.Arquivo(site + "/proposicao/" + id + "/tramitacoes",
                        "raw/almt/tramitacoes/" + id + ".html.gz", "abc", 1, valida), true);
            }
            gravarCompactada(listas.resolve("PL-2026-1.html.gz"), lista.toString(), valida);

            Coleta coleta = new Coleta(ctx, "almt", null);
            AlmtProposicoes.coletar(ctx, coleta, site);

            assertEquals(6, pedidos.get(), "três páginas da pesquisa e três da tramitação");
            assertEquals(ids, AlmtProposicoes.documentos(ctx));
            try (Stream<Path> guardados = Files.walk(ctx.raw())) {
                assertEquals(List.of(), guardados.map(a -> a.getFileName().toString()).filter(a -> a.endsWith(".html")).toList(),
                        "a página do desafio não fica no cache");
            }
            assertEquals(2, coleta.reservasUsadas().size(), coleta.reservasUsadas().toString());
            for (String reserva : coleta.reservasUsadas()) {
                assertTrue(reserva.contains("página de verificação de acesso no lugar da pedida"), reserva);
            }
            assertEquals(valida, coleta.parciais(List.of()).getFirst().desde());
        } finally {
            servidor.stop(0);
        }
    }

    private static void gravarCompactada(Path arquivo, String html, Instant modificadoEm) throws IOException {
        try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(arquivo))) {
            saida.write(html.getBytes(StandardCharsets.UTF_8));
        }
        Files.setLastModifiedTime(arquivo, FileTime.from(modificadoEm));
    }

    private static void gravarTramitacao(Path pasta, String id, Instant capturadoEm) throws IOException {
        Files.writeString(pasta.resolve(id + ".html"), "<div class=\"mb-1\">01/12/2026 - Comissão</div>");
        Json.gravar(pasta.resolve(id + ".html.meta.json"), new Coleta.Arquivo("https://www.al.mt.gov.br/proposicao/" + id
                + "/tramitacoes", "raw/almt/tramitacoes/" + id + ".html", "abc", 46, capturadoEm), true);
    }
}
