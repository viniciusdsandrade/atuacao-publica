package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Validador;

/** Regras de contribuição manual: allowlist, domínio da fonte e bloqueio de dado pessoal. Dados sintéticos. */
class ContribTest {

    private static final Path RAIZ = acharRaiz();

    @TempDir
    Path tmp;
    private Contexto ctx;

    @BeforeEach
    void preparar() throws IOException {
        Files.createDirectories(tmp.resolve("contrib"));
        Files.copy(RAIZ.resolve("contrib/fontes.yaml"), tmp.resolve("contrib/fontes.yaml"));
        Files.copy(RAIZ.resolve("contrib/mandatos.yaml"), tmp.resolve("contrib/mandatos.yaml"));
        ctx = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 1), new Validador(RAIZ.resolve("schemas")),
                Instant.parse("2026-10-30T12:00:00Z"), null);
    }

    @Test
    void aceitaEntradaValida() throws IOException {
        gravar("agenda_oficial", entrada("planalto-agenda",
                "https://www.gov.br/planalto/pt-br/acompanhe-o-planalto/agenda-do-presidente-da-republica/2026-10-27",
                "Reunião de trabalho"));
        assertDoesNotThrow(() -> new Contrib().normalize(ctx));
    }

    @Test
    void recusaFonteForaDaAllowlist() throws IOException {
        gravar("agenda_oficial", entrada("jornal-qualquer", "https://www.gov.br/planalto/pt-br/x", "Reunião"));
        assertThrows(IllegalStateException.class, () -> new Contrib().normalize(ctx));
    }

    @Test
    void recusaUrlForaDoDominioDaFonte() throws IOException {
        gravar("agenda_oficial", entrada("planalto-agenda", "https://exemplo.invalid/agenda", "Reunião"));
        assertThrows(IllegalStateException.class, () -> new Contrib().normalize(ctx));
    }

    @Test
    void recusaCpfTelefoneEEmailNoTexto() throws IOException {
        for (String texto : new String[] {"Reunião com 123.456.789-09", "Contato (61) 3215-5000", "Contato x@exemplo.invalid"}) {
            gravar("agenda_oficial", entrada("planalto-agenda",
                    "https://www.gov.br/planalto/pt-br/acompanhe-o-planalto/agenda-do-presidente-da-republica/2026-10-27", texto));
            assertThrows(IllegalStateException.class, () -> new Contrib().normalize(ctx), texto);
        }
    }

    @Test
    void recusaFonteDeNivelNaoAceitoParaOTipo() throws IOException {
        gravar("agenda_oficial", entrada("t1-site-mandato", "https://exemplo.invalid/agenda", "Reunião"));
        assertThrows(IllegalStateException.class, () -> new Contrib().normalize(ctx));
    }

    @Test
    void detectaPalavrasDeJuizoSemSensibilidadeAAcentoOuCaixa() {
        assertEquals(java.util.List.of("deploravel", "hipocrita"),
                Contrib.avisosDeJuizo("Declaração hipócrita e DEPLORÁVEL sobre a pauta"));
        assertTrue(Contrib.avisosDeJuizo("Reunião ordinária da comissão").isEmpty());
    }

    @Test
    void soORecursoInexistenteContaComoLinkQuebrado() {
        assertEquals(Contrib.Resposta.OK, Contrib.classificar(200));
        assertEquals(Contrib.Resposta.OK, Contrib.classificar(302));
        assertEquals(Contrib.Resposta.QUEBRADA, Contrib.classificar(404));
        assertEquals(Contrib.Resposta.QUEBRADA, Contrib.classificar(410));
        // Portal que recusa a rede do CI: sem conexão, 403 ou erro do servidor.
        assertEquals(Contrib.Resposta.SEM_RESPOSTA, Contrib.classificar(0));
        assertEquals(Contrib.Resposta.SEM_RESPOSTA, Contrib.classificar(403));
        assertEquals(Contrib.Resposta.SEM_RESPOSTA, Contrib.classificar(503));
    }

    /** Cada endereço é pedido uma vez, e o portal que demora não segura os outros (ADR-0179). */
    @Test
    void confereOsPortaisAoMesmoTempoESemRepetirEndereco() throws Exception {
        CountDownLatch outroPortalRespondeu = new CountDownLatch(1);
        Map<String, AtomicInteger> pedidos = new ConcurrentHashMap<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        servidor.createContext("/", troca -> {
            String caminho = troca.getRequestURI().getPath();
            pedidos.computeIfAbsent(troca.getRequestMethod() + " " + caminho, c -> new AtomicInteger()).incrementAndGet();
            boolean liberado = true;
            try {
                if (caminho.equals("/lento")) {
                    // Só responde depois do outro portal: numa fila única, esta espera nunca terminaria bem.
                    liberado = outroPortalRespondeu.await(10, TimeUnit.SECONDS);
                }
            } catch (InterruptedException e) {
                liberado = false;
            }
            int status = !liberado ? 404 : caminho.equals("/so-get") && troca.getRequestMethod().equals("HEAD") ? 405 : 200;
            troca.sendResponseHeaders(status, -1);
            troca.close();
            if (caminho.equals("/rapido")) {
                outroPortalRespondeu.countDown();
            }
        });
        servidor.start();
        try {
            int porta = servidor.getAddress().getPort();
            String lento = "http://127.0.0.1:" + porta + "/lento";
            String rapido = "http://localhost:" + porta + "/rapido";
            String soGet = "http://localhost:" + porta + "/so-get";
            gravar("agenda_oficial", links(lento, rapido) + links(lento, soGet) + links(rapido, rapido));
            Contexto comRede = new Contexto(tmp, tmp.resolve("data"), new Http("teste/0", 4), ctx.validador(), ctx.agora(), null);
            assertDoesNotThrow(() -> new Contrib().fetch(comRede, new Coleta(comRede, "contrib", Duration.ofMinutes(1))));
        } finally {
            servidor.stop(0);
        }
        assertEquals(1, pedidos.get("HEAD /lento").get());
        assertEquals(1, pedidos.get("HEAD /rapido").get());
        // O 405 do HEAD não se repete: vai direto para o GET.
        assertEquals(1, pedidos.get("HEAD /so-get").get());
        assertEquals(1, pedidos.get("GET /so-get").get());
    }

    @Test
    void semTempoOsLinksFicamPorConferir() throws IOException {
        gravar("agenda_oficial", links("http://localhost:1/a", "http://localhost:1/b"));
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new Contrib().fetch(ctx, new Coleta(ctx, "contrib", Duration.ZERO)));
        assertEquals("orçamento de tempo esgotado com 2 URL(s) de contrib por conferir", e.getMessage());
    }

    private static String links(String origem, String copia) {
        return "- url_origem: " + origem + "\n  snapshot_url: " + copia + "\n";
    }

    private void gravar(String tipo, String conteudo) throws IOException {
        Path arquivo = tmp.resolve("contrib/federal/presidente/tse-990000000001/" + tipo + ".yaml");
        Files.createDirectories(arquivo.getParent());
        Files.writeString(arquivo, conteudo);
    }

    private static String entrada(String fonte, String url, String texto) {
        return """
                - tipo: agenda_oficial
                  data: 2026-10-27
                  texto_oficial: "%s"
                  fonte_id: %s
                  url_origem: %s
                  snapshot_url: https://web.archive.org/web/20261027120000/%s
                  capturado_em: 2026-10-27T15:00:00Z
                  contribuidor: login-exemplo
                """.formatted(texto, fonte, url, url);
    }

    private static Path acharRaiz() {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("schemas")) && Files.isDirectory(p.resolve("contrib"))) {
                return p;
            }
        }
        throw new IllegalStateException("raiz do repositório não encontrada");
    }
}
