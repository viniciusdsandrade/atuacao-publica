package etl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesafioTest {

    /** Tela de espera do Cloudflare, sintética, com as marcas da página real. */
    static final String ESPERA = """
            <!DOCTYPE html><html lang="en-US"><head><title>Just a moment...</title></head>
            <body><script>(function(){window._cf_chl_opt={cType: 'managed'};})();</script></body></html>
            """;

    /** Página própria do portal com o componente Turnstile, como a da ALMT (ADR-0124). */
    static final String VERIFICANDO = """
            <html lang="pt-BR"><head>
            <script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>
            <title>Assembleia Legislativa</title></head>
            <body><h1>Verificando Acesso</h1><form action="/challenge" method="post"><div class="cf-turnstile"></div></form></body></html>
            """;

    @TempDir
    Path tmp;

    @Test
    void marcaFortePegaSempre() throws IOException {
        IOException erro = assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(arquivo("a.html", ESPERA), null));
        assertEquals("página de verificação de acesso no lugar da pedida", erro.getMessage());
        for (String pagina : new String[] {
                "<html><body><iframe src=\"/_Incapsula_Resource?SWJIYLWA=1\"></iframe></body></html>",
                "<html><head><title>Sucuri WebSite Firewall - Access Denied</title></head></html>",
                "<html><head><title>Just a moment...</title></head><body></body></html>",
                "<html><body><script>window._cf_chl_opt = {};</script></body></html>",
                "<html><title>Attention Required! | Cloudflare</title></html>",
                "<html><script src=\"/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1\"></script></html>",
                "<html><title>DDoS-Guard</title></html>",
                "<html><script src=\"https://example.token.awswaf.com/challenge.js\"></script></html>"}) {
            assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(arquivo("b.html", pagina), arquivo("c.html", pagina)), pagina);
        }
        // Compactada, como o servidor manda.
        assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(gz("d.html.gz", ESPERA), null));
    }

    @Test
    void componenteNovoEmRelacaoACopiaPega() throws IOException {
        Path valida = gz("valida.html.gz", "<html><body><form id=\"pesquisa\"></form><table><tr><td>PL 1/2026</td></tr></table></body></html>");
        assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(arquivo("nova.html", VERIFICANDO), valida));
        // A cópia em JSON, de uma API: a resposta em HTML com o componente também é desafio.
        Path json = arquivo("lista.json", "{\"dados\": [1, 2]}");
        assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(arquivo("nova2.json", VERIFICANDO), json));
    }

    @Test
    void componenteQueACopiaJaTinhaNaoPega() throws IOException {
        // A pesquisa da ALESE traz o Turnstile em toda página válida, e as casas com reCAPTCHA no formulário de contato também.
        String alese = "<html><head><script src=\"https://challenges.cloudflare.com/turnstile/v0/api.js\"></script></head>"
                + "<body><div class=\"cf-turnstile\"></div><table><tr><td>Indicação 10/2026</td></tr></table></body></html>";
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("p2.html", alese), gz("p1.html.gz", alese)));
        String contato = "<html><script src=\"https://www.google.com/recaptcha/api.js\"></script><ul><li>Deputado</li></ul></html>";
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("d2.html", contato), arquivo("d1.html", contato)));
        // Um componente a mais que a cópia já é novo.
        String duplo = contato.replace("<ul>", "<script src=\"https://hcaptcha.com/1/api.js\"></script><ul>");
        assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(arquivo("d3.html", duplo), arquivo("d4.html", contato)));
    }

    @Test
    void semCopiaOComponenteNaoBasta() throws IOException {
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("primeira.html", VERIFICANDO), null));
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("primeira2.html", VERIFICANDO), tmp.resolve("nao-existe.html")));
    }

    @Test
    void paginaValidaEArquivoQueNaoETextoPassam() throws IOException {
        // A ALBA traz o script de detecção do Cloudflare em páginas válidas: ele não é desafio.
        String alba = "<html><body><table><tr><td>Sessão</td></tr></table>"
                + "<script src=\"/cdn-cgi/challenge-platform/scripts/jsd/main.js\"></script></body></html>";
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("alba.html", alba), null));
        // PDF e ZIP não são lidos como texto, mesmo com a marca no meio dos bytes.
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("a.pdf", "%PDF-1.7\n" + ESPERA), null));
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("a.zip", "PK\u0003\u0004" + ESPERA), null));
        // BOM e espaço antes da marcação.
        assertThrows(Desafio.PaginaDeDesafio.class, () -> Desafio.conferir(arquivo("bom.html", "﻿\n  " + ESPERA), null));
        assertDoesNotThrow(() -> Desafio.conferir(arquivo("vazio.html", ""), null));
    }

    private Path arquivo(String nome, String conteudo) throws IOException {
        return Files.writeString(tmp.resolve(nome), conteudo, StandardCharsets.UTF_8);
    }

    private Path gz(String nome, String conteudo) throws IOException {
        Path p = tmp.resolve(nome);
        try (OutputStream saida = new GZIPOutputStream(Files.newOutputStream(p))) {
            saida.write(conteudo.getBytes(StandardCharsets.UTF_8));
        }
        return p;
    }
}
