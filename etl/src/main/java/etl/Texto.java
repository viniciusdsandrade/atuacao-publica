package etl;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Normalização de texto vindo das fontes. */
public final class Texto {

    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");
    private static final Pattern ESPACOS = Pattern.compile("\\s+");
    private static final Pattern ENTIDADE = Pattern.compile("&(#[0-9]+|#x[0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]*);");
    /** Marcas invisíveis (&lrm;, &shy;) saem do texto. */
    private static final Map<String, String> ENTIDADES = Map.ofEntries(
            Map.entry("nbsp", " "), Map.entry("amp", "&"), Map.entry("quot", "\""), Map.entry("apos", "'"),
            Map.entry("lt", "<"), Map.entry("gt", ">"), Map.entry("ordm", "º"), Map.entry("ordf", "ª"),
            Map.entry("ndash", "-"), Map.entry("mdash", "-"),
            Map.entry("ldquo", "\u201C"), Map.entry("rdquo", "\u201D"), Map.entry("lsquo", "\u2018"), Map.entry("rsquo", "\u2019"),
            Map.entry("deg", "°"), Map.entry("sect", "§"), Map.entry("acute", "´"), Map.entry("bull", "\u2022"),
            Map.entry("sup1", "¹"), Map.entry("sup2", "²"), Map.entry("sup3", "³"),
            Map.entry("lrm", ""), Map.entry("shy", ""));
    /** Entidade de letra acentuada (&atilde;, &ccedil;): letra base mais diacrítico combinante. */
    private static final Pattern LETRA_ACENTUADA = Pattern.compile("^([A-Za-z])(acute|grave|circ|tilde|uml|cedil|ring)$");
    private static final Map<String, String> DIACRITICOS = Map.of(
            "acute", "́", "grave", "̀", "circ", "̂", "tilde", "̃",
            "uml", "̈", "cedil", "̧", "ring", "̊");

    private Texto() {
    }

    /** Nome para junção entre fontes: sem acento, maiúsculo, espaços simples. */
    public static String normalizarNome(String nome) {
        if (nome == null) {
            return null;
        }
        String semAcento = MARCAS.matcher(Normalizer.normalize(nome, Normalizer.Form.NFD)).replaceAll("");
        return ESPACOS.matcher(semAcento.toUpperCase(Locale.ROOT)).replaceAll(" ").strip();
    }

    /** Resumo curto e estável do texto (8 dígitos do SHA-256), para compor identificador que a fonte não dá. */
    public static String resumo(String texto) {
        String limpo = ESPACOS.matcher(texto).replaceAll(" ").strip();
        try {
            byte[] sha = MessageDigest.getInstance("SHA-256").digest(limpo.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Troca entidades HTML do texto oficial pelo caractere. O conteúdo não muda. */
    public static String semEntidades(String texto) {
        if (texto == null) {
            return null;
        }
        Matcher m = ENTIDADE.matcher(texto);
        StringBuilder saida = new StringBuilder();
        while (m.find()) {
            String nome = m.group(1);
            String troca;
            if (nome.startsWith("#x")) {
                troca = Character.toString(Integer.parseInt(nome.substring(2), 16));
            } else if (nome.startsWith("#")) {
                troca = Character.toString(Integer.parseInt(nome.substring(1)));
            } else if (LETRA_ACENTUADA.matcher(nome).matches()) {
                Matcher letra = LETRA_ACENTUADA.matcher(nome);
                letra.matches();
                troca = Normalizer.normalize(letra.group(1) + DIACRITICOS.get(letra.group(2)), Normalizer.Form.NFC);
            } else {
                troca = ENTIDADES.getOrDefault(nome, m.group());
            }
            m.appendReplacement(saida, Matcher.quoteReplacement(troca));
        }
        m.appendTail(saida);
        String limpo = ESPACOS.matcher(saida.toString().replace(' ', ' ')).replaceAll(" ").strip();
        return limpo.isEmpty() ? null : limpo;
    }

    /**
     * Endereço como a fonte publica, pronto para um link: entidade HTML trocada pelo caractere ("&amp;" e "&#233;" vêm
     * de endereço copiado de dentro de uma página) e o que não é ASCII visível em percent-encoding UTF-8.
     */
    public static String url(String bruta) {
        String limpa = semEntidades(bruta);
        if (limpa == null) {
            return null;
        }
        StringBuilder saida = new StringBuilder(limpa.length());
        for (byte b : limpa.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if (c <= 0x20 || c >= 0x7f) {
                saida.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xf, 16)));
            } else {
                saida.append((char) c);
            }
        }
        return saida.toString();
    }

    public static String digitos(String texto) {
        return texto == null ? "" : texto.replaceAll("[^0-9]", "");
    }

    /** CNPJ com 14 dígitos. Documento com outro tamanho (CPF, mascarado) vira null. */
    public static String cnpj(String documento) {
        String d = digitos(documento);
        return d.length() == 14 ? d : null;
    }

    /** Confere os dois dígitos verificadores de um CNPJ de 14 dígitos. O estabelecimento 0000 não existe. */
    public static boolean cnpjValido(String cnpj) {
        if (!cnpj.matches("[0-9]{14}") || cnpj.startsWith("0000", 8)) {
            return false;
        }
        for (int n = 12; n < 14; n++) {
            int soma = 0;
            for (int i = 0; i < n; i++) {
                soma += (cnpj.charAt(i) - '0') * ((n - i - 1) % 8 + 2);
            }
            int digito = soma % 11 < 2 ? 0 : 11 - soma % 11;
            if (cnpj.charAt(n) - '0' != digito) {
                return false;
            }
        }
        return true;
    }

    /** Onze algarismos com os dois últimos certos. A repetição de um algarismo só passa na conta, mas não é CPF. */
    public static boolean cpfValido(String cpf) {
        if (!cpf.matches("[0-9]{11}") || cpf.chars().distinct().count() == 1) {
            return false;
        }
        for (int n = 9; n < 11; n++) {
            int soma = 0;
            for (int i = 0; i < n; i++) {
                soma += (cpf.charAt(i) - '0') * (n + 1 - i);
            }
            if (cpf.charAt(n) - '0' != soma * 10 % 11 % 10) {
                return false;
            }
        }
        return true;
    }

    /** Valor em formato brasileiro ("1.234,56") ou com ponto decimal ("1234.56"). */
    public static BigDecimal valor(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String t = texto.strip();
        if (t.contains(",")) {
            t = t.replace(".", "").replace(',', '.');
        }
        try {
            return new BigDecimal(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Converte "dd/mm/aaaa" para "aaaa-mm-dd". Outro formato vira null. */
    public static String dataBr(String texto) {
        if (texto == null) {
            return null;
        }
        Matcher m = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})").matcher(texto.strip());
        return m.find() ? m.group(3) + "-" + m.group(2) + "-" + m.group(1) : null;
    }

    private static final java.util.Locale PT_BR = java.util.Locale.forLanguageTag("pt-BR");
    private static final java.util.Set<String> PARTICULAS_NOME = java.util.Set.of("da", "das", "de", "do", "dos", "e");
    /** Tratamento e patente vêm antes do nome. Qualquer outra palavra sem vogal é sigla (JHC, BNH, TV). */
    private static final java.util.Set<String> ABREVIATURAS_ANTES_DO_NOME =
            java.util.Set.of("CB", "DR", "JR", "MJ", "MR", "PR", "SD", "SGT", "SR", "ST", "TC");
    private static final java.util.Set<String> ABREVIATURAS_NO_FIM_DO_NOME = java.util.Set.of("JR", "SR");
    private static final Pattern SEM_VOGAL = Pattern.compile("[A-Z&&[^AEIOUY]]{2,}");

    /**
     * Converte nome em caixa uniforme (como o {@code nome_urna} do TSE em maiúsculas) para capitalização de
     * nome próprio brasileiro, preservando preposições em minúscula depois da primeira palavra. A grafia mista já
     * vinda da fonte fica como está, fora a sigla, que sai sempre em maiúsculas.
     */
    public static String capitalizarNome(String nome) {
        String limpo = vazioParaNulo(nome);
        if (limpo == null) {
            return null;
        }
        // Pelo tipo do caractere: Character.isLowerCase aceita "ª", e "PROFª" pareceria grafia mista.
        boolean temMaiuscula = limpo.chars().anyMatch(c -> Character.getType(c) == Character.UPPERCASE_LETTER);
        boolean temMinuscula = limpo.chars().anyMatch(c -> Character.getType(c) == Character.LOWERCASE_LETTER);
        String[] palavras = limpo.split("\\s+");
        for (int i = 0; i < palavras.length; i++) {
            String maiuscula = palavras[i].toUpperCase(PT_BR);
            String minuscula = palavras[i].toLowerCase(PT_BR);
            if (sigla(maiuscula, i > 0 && i == palavras.length - 1) || "II".equals(maiuscula) || "III".equals(maiuscula)) {
                palavras[i] = maiuscula;
            } else if (!temMaiuscula || !temMinuscula) {
                palavras[i] = i > 0 && PARTICULAS_NOME.contains(minuscula) ? minuscula : capitalizarTrechoNome(minuscula);
            }
        }
        return String.join(" ", palavras);
    }

    private static boolean sigla(String palavra, boolean noFimDoNome) {
        String letras = normalizarNome(palavra).replaceAll("[^A-Z]", "");
        return SEM_VOGAL.matcher(letras).matches()
                && !(noFimDoNome ? ABREVIATURAS_NO_FIM_DO_NOME : ABREVIATURAS_ANTES_DO_NOME).contains(letras);
    }

    /** Hífen, apóstrofo e ponto separam partes: "MELLO-CASAL", "D'ÁVILA", "B.SÁ". */
    private static String capitalizarTrechoNome(String palavra) {
        StringBuilder sb = new StringBuilder(palavra.length());
        boolean inicioDeParte = true;
        for (int i = 0; i < palavra.length(); i++) {
            char c = palavra.charAt(i);
            if (c == '-' || c == '\'' || c == '.') {
                sb.append(c);
                inicioDeParte = true;
            } else if (inicioDeParte && Character.isLetter(c)) {
                sb.append(String.valueOf(c).toUpperCase(PT_BR));
                inicioDeParte = false;
            } else {
                sb.append(c);
                if (Character.isLetterOrDigit(c)) {
                    inicioDeParte = false;
                }
            }
        }
        return sb.toString();
    }

    public static String vazioParaNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    /**
     * Texto como o leitor o vê (ADR-0171). Saem os caracteres de formato e os demais que o Unicode manda não desenhar:
     * largura zero, marca de direção, hífen opcional, etiqueta, seletor de variação e preenchedor. O caractere de controle
     * vira espaço, porque parte dos navegadores o desenha como vão ou como caixa; a tabulação e a quebra de linha ficam, e
     * o retorno de carro vira quebra de linha. Sem nada a trocar, devolve o próprio texto.
     */
    public static String semInvisiveis(String texto) {
        if (texto == null) {
            return null;
        }
        int tamanho = texto.length();
        int i = 0;
        while (i < tamanho) {
            char c = texto.charAt(i);
            if (c >= ' ' && c < 0x7F) {
                i++;
                continue;
            }
            int ponto = texto.codePointAt(i);
            if (ponto != '\n' && ponto != '\t' && (Character.getType(ponto) == Character.CONTROL || invisivel(ponto))) {
                break;
            }
            i += Character.charCount(ponto);
        }
        if (i == tamanho) {
            return texto;
        }
        StringBuilder limpo = new StringBuilder(tamanho).append(texto, 0, i);
        while (i < tamanho) {
            int ponto = texto.codePointAt(i);
            i += Character.charCount(ponto);
            if (ponto == '\n' || ponto == '\t') {
                limpo.append((char) ponto);
            } else if (ponto == '\r') {
                // CR LF é uma quebra só. O CR sozinho também é quebra.
                if (i == tamanho || texto.charAt(i) != '\n') {
                    limpo.append('\n');
                }
            } else if (Character.getType(ponto) == Character.CONTROL) {
                limpo.append(' ');
            } else if (!invisivel(ponto)) {
                limpo.appendCodePoint(ponto);
            }
        }
        return limpo.toString();
    }

    /**
     * Formato, metade solta de par substituto e os pontos que o Unicode marca como Default_Ignorable_Code_Point fora da
     * categoria de formato: preenchedor, seletor de variação e os reservados do bloco das etiquetas.
     */
    static boolean invisivel(int ponto) {
        return switch (Character.getType(ponto)) {
            case Character.FORMAT, Character.SURROGATE -> true;
            default -> ponto == 0x034F || ponto == 0x115F || ponto == 0x1160 || ponto == 0x17B4 || ponto == 0x17B5
                    || ponto >= 0x180B && ponto <= 0x180F || ponto == 0x2065 || ponto == 0x3164
                    || ponto >= 0xFE00 && ponto <= 0xFE0F || ponto == 0xFFA0 || ponto >= 0xFFF0 && ponto <= 0xFFF8
                    || ponto >= 0xE0000 && ponto <= 0xE0FFF;
        };
    }

    /** Lê arquivo de texto UTF-8, descompactando se terminar com .gz. */
    public static String lerArquivo(java.nio.file.Path arquivo) throws java.io.IOException {
        return arquivo.getFileName().toString().endsWith(".gz") ? lerArquivo(arquivo, java.nio.charset.StandardCharsets.UTF_8)
                : java.nio.file.Files.readString(arquivo);
    }

    /** Lê arquivo de texto no conjunto de caracteres da fonte, descompactando se terminar com .gz. */
    public static String lerArquivo(java.nio.file.Path arquivo, java.nio.charset.Charset caracteres) throws java.io.IOException {
        if (!arquivo.getFileName().toString().endsWith(".gz")) {
            return new String(java.nio.file.Files.readAllBytes(arquivo), caracteres);
        }
        try (var in = new java.util.zip.GZIPInputStream(java.nio.file.Files.newInputStream(arquivo), 1 << 16)) {
            return new String(in.readAllBytes(), caracteres);
        }
    }
}
