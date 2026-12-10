package etl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Página de verificação de acesso no lugar da pedida, em qualquer fonte (ADR-0128). O servidor responde 200 com um desafio,
 * e a coleta guardaria o desafio como dado. A ALMT mostrou o caso (ADR-0124).
 */
final class Desafio {

    static final String MOTIVO = "página de verificação de acesso no lugar da pedida";

    /** Só a página do desafio traz estas marcas. Nenhuma está nos caches de 2026-12-10. */
    private static final Pattern FORTE = Pattern.compile("_cf_chl_opt|/cdn-cgi/challenge-platform/h/|<title>\\s*just a moment"
            + "|attention required! \\| cloudflare|_incapsula_resource|incapsula incident id|sucuri website firewall|ddos-guard|awswaf",
            Pattern.CASE_INSENSITIVE);

    /** Componentes de verificação que a página válida também pode trazer, como a pesquisa da ALESE com o Turnstile. */
    private static final Pattern COMPONENTE = Pattern.compile(
            "challenges\\.cloudflare\\.com/turnstile|(?:google\\.com|recaptcha\\.net)/recaptcha/|hcaptcha\\.com/1/api\\.js",
            Pattern.CASE_INSENSITIVE);

    /** O desafio é uma página pequena. A marca fica no começo. */
    private static final int LIMITE = 1 << 20;

    private Desafio() {
    }

    /**
     * Falha se o arquivo baixado é a página de um desafio: traz uma marca forte, ou um componente de verificação que a cópia
     * anterior não tinha. Sem cópia anterior, o componente não basta.
     */
    static void conferir(Path baixado, Path copia) throws IOException {
        String texto = inicio(baixado);
        if (texto == null) {
            return;
        }
        if (FORTE.matcher(texto).find()) {
            throw new PaginaDeDesafio();
        }
        Set<String> componentes = componentes(texto);
        if (componentes.isEmpty() || copia == null || !Files.exists(copia)) {
            return;
        }
        String anterior = inicio(copia);
        if (anterior == null || !componentes(anterior).containsAll(componentes)) {
            throw new PaginaDeDesafio();
        }
    }

    /** O começo do arquivo, quando ele é texto: HTML, XML ou JSON. Nulo nos outros casos. */
    private static String inicio(Path arquivo) throws IOException {
        byte[] bytes;
        try (InputStream entrada = abrir(arquivo)) {
            bytes = entrada.readNBytes(LIMITE);
        }
        int i = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            i = 3;
        }
        while (i < bytes.length && Character.isWhitespace(bytes[i])) {
            i++;
        }
        if (i == bytes.length || bytes[i] != '<' && bytes[i] != '{' && bytes[i] != '[') {
            return null;
        }
        // As marcas são ASCII: latin-1 lê qualquer byte sem erro.
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    private static InputStream abrir(Path arquivo) throws IOException {
        InputStream entrada = Files.newInputStream(arquivo);
        return arquivo.getFileName().toString().endsWith(".gz") ? new GZIPInputStream(entrada) : entrada;
    }

    private static Set<String> componentes(String texto) {
        Set<String> achados = new LinkedHashSet<>();
        Matcher m = COMPONENTE.matcher(texto);
        while (m.find()) {
            achados.add(m.group().toLowerCase(java.util.Locale.ROOT));
        }
        return achados;
    }

    /** A resposta é um desafio: falha comum de coleta, e vale a cópia anterior. */
    static final class PaginaDeDesafio extends IOException {
        PaginaDeDesafio() {
            super(MOTIVO);
        }
    }
}
