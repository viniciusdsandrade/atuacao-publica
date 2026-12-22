package etl.fontes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import etl.Guarda;
import etl.Registros.Autor;
import etl.Registros.Autoria;
import etl.Registros.Prov;

/**
 * Autores que a fonte escreve no texto da própria votação, na ALEP, na ALEGO e na ALECE (ADR-0167). O nome sai como a fonte o
 * escreve. A lista só é separada onde a fonte separa pessoas ou órgãos.
 */
final class AutoresNoTexto {

    /**
     * Texto em que a vírgula e o "e" podem ser do nome: "Comissão de Orçamento, Finanças e Tributação", "DEPUTADO X - RELATOR NA
     * COMISSÃO DE INDÚSTRIA, COMÉRCIO E RENDA". Nele, só se separa o que vem antes de outro deputado.
     */
    private static final Pattern NOME_COM_VIRGULA = Pattern.compile("(?iu)^comiss[ãa]o\\b.*|.*[\\p{L}.]\\s*- .*|.*\\(.*");
    private static final Pattern ANTES_DE_DEPUTADO = Pattern.compile("(?iu)\\s*[,;]\\s*(?=dep)");
    private static final Pattern ENTRE_NOMES = Pattern.compile("(?iu)\\s*[,;]\\s*(?:e\\s+)?|\\s+e\\s+(?:d[ao]s?\\s+(?=dep))?");
    private static final Pattern PLURAL = Pattern.compile("(?iu)^(?:autoria d[ao]s?\\s+)?(?:deputad[oa]s(?:\\(as\\))?|deps\\.?)(?:\\s*:\\s*|\\s+|$)");
    private static final Pattern TRATAMENTO = Pattern.compile("(?iu)^(?:autoria d[ao]s?\\s+)?(?:deputad[oa]|dep\\.?)(?:\\s*[-:]\\s*|\\s+|$)");
    /** A fonte às vezes escreve só "DEPUTADOS..." ou "VÁRIOS DEPUTADOS(AS)", na votação em bloco: não diz quem são. */
    private static final Pattern SEM_NOME = Pattern.compile("(?iu)(?:(?:v[áa]rios\\s+)?dep\\p{L}{0,7}(?:\\(as\\))?|emenda)?[\\s.,;:-]*");
    /** O assunto ou o aviso de votação em bloco, escrito na linha do autor. */
    private static final Pattern ASSUNTO = Pattern.compile("(?iu)(?:altera|acresce|acrescenta|autoriza|concede|cria|dá|declara|denomina"
            + "|disp[õo]e|estabelece|inclui|institui|modifica|revoga)\\s.*|vota[çc][ãa]o em .*|dep\\p{L}+\\.{3}.*ordem do dia.*");
    /** Texto com a codificação quebrada na origem. */
    private static final Pattern ILEGIVEL = Pattern.compile("[ƒ‚€¢™†\\uFFFD]");

    /** O nome começa por maiúscula e acaba no travessão. Sem um fim claro por perto, não se lê nada: melhor faltar que inventar. */
    private static final Pattern AUTORIA = Pattern.compile(
            "(?iu)autoria\\s+d[oa]s?\\s+((?-i:\\p{Lu}).{1,150}?)(?=\\s+e\\s+coautoria\\b|,?\\s+que\\b|\\s*–|\\s+-|-\\s|$)");
    /** "AUTOR - ", "AUTORES: " e, com o erro de digitação da fonte, "AUTO - ". */
    private static final Pattern LINHA_DO_AUTOR = Pattern.compile(
            "(?imu)^[ \\t]*(?:autor(?:es|as|a)?\\b[ \\t]*[-–:.]?|auto[ \\t]*[-–:])[ \\t]*(.*?)[ \\t]*$");
    /** "ASSUNTO - ", também com os erros de digitação da fonte: "ASSUNRO", "ASSINTO", "ASUNTO". */
    private static final Pattern ROTULO_DO_ASSUNTO = Pattern.compile("(?iu)\\b(?:as+[ui][nm][tdr]o|ementa)[ \\t]*[-–:]\\s*");

    private AutoresNoTexto() {
    }

    /** Nomes separados por vírgula, por ponto e vírgula ou por "e". */
    static List<String> nomes(String texto) {
        List<String> nomes = new ArrayList<>();
        String semCpf = Guarda.semCpf(texto);
        String limpo = semCpf == null ? "" : PLURAL.matcher(semCpf.replaceAll("\\s+", " ").strip()).replaceFirst("");
        if (limpo.isEmpty() || ILEGIVEL.matcher(limpo).find() || ASSUNTO.matcher(limpo).matches()) {
            return nomes;
        }
        Pattern separador = NOME_COM_VIRGULA.matcher(TRATAMENTO.matcher(limpo).replaceFirst("")).matches() ? ANTES_DE_DEPUTADO : ENTRE_NOMES;
        for (String parte : separador.split(limpo)) {
            String nome = semPontoFinal(PLURAL.matcher(parte.strip()).replaceFirst(""));
            if (!SEM_NOME.matcher(nome).matches()) {
                nomes.add(nome);
            }
        }
        return nomes;
    }

    /** Os nomes de cada "autoria do", "autoria da" ou "coautoria dos" do texto. */
    static List<String> daDescricao(String descricao) {
        List<String> nomes = new ArrayList<>();
        Matcher m = AUTORIA.matcher(descricao == null ? "" : descricao);
        while (m.find()) {
            nomes.addAll(nomes(m.group(1).replaceFirst("(?i)^P\\. Executivo$", "Poder Executivo")));
        }
        return nomes;
    }

    /** Os nomes das linhas "AUTOR - " de antes do assunto. A de depois é de outro projeto, o vetado ou o apensado, e fica na descrição. */
    static List<String> dasLinhas(String texto) {
        List<String> nomes = new ArrayList<>();
        Matcher m = LINHA_DO_AUTOR.matcher(antesDoAssunto(texto == null ? "" : texto));
        while (m.find()) {
            nomes.addAll(nomes(m.group(1)));
        }
        return nomes;
    }

    /** O texto sem as linhas "AUTOR - " de antes do assunto e sem o rótulo "ASSUNTO - " do começo. Se só havia o autor, null. */
    static String semAsLinhas(String texto) {
        String antes = antesDoAssunto(texto);
        // O assunto com o rótulo trocado na fonte ("AUTOR - ALTERA A LEI...") fica.
        String semAutor = LINHA_DO_AUTOR.matcher(antes)
                .replaceAll(linha -> ASSUNTO.matcher(linha.group(1)).matches() ? Matcher.quoteReplacement(linha.group(1)) : "");
        String resto = (semAutor + texto.substring(antes.length())).replaceAll("\\s*\\R\\s*", "\n").strip();
        Matcher rotulo = ROTULO_DO_ASSUNTO.matcher(resto);
        String assunto = rotulo.lookingAt() ? resto.substring(rotulo.end()) : resto;
        return assunto.isEmpty() ? null : assunto;
    }

    private static String antesDoAssunto(String texto) {
        Matcher rotulo = ROTULO_DO_ASSUNTO.matcher(texto);
        return rotulo.find() ? texto.substring(0, rotulo.start()) : texto;
    }

    /** O nome sem "DEPUTADO" ou "DEP." na frente, para procurar o perfil. */
    static String semTratamento(String nome) {
        return TRATAMENTO.matcher(nome).replaceFirst("").strip();
    }

    /** Autoria com os nomes da fonte. {@code pessoa} dá a pessoa de um nome já sem o tratamento, ou null. */
    static Autoria autoria(List<String> nomes, UnaryOperator<String> pessoa, Prov prov) {
        List<Autor> autores = new ArrayList<>();
        for (String nome : nomes) {
            autores.add(new Autor(nome, pessoa.apply(semTratamento(nome))));
        }
        return Autoria.de(autores, 0, prov);
    }

    /** Tira a pontuação do fim, menos o ponto de sigla ("C.C.J."). */
    private static String semPontoFinal(String texto) {
        return texto.replaceFirst("(?:(?<![.\\s]\\p{L})\\.|[\\s,;])+$", "").strip();
    }
}
