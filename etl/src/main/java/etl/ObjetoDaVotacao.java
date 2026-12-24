package etl;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O que foi posto em votação na Câmara e no Senado: o texto principal, um destaque ou emenda, um requerimento (ADR-0182). As
 * duas casas não publicam isso num campo. A classificação é do site e lê só o que a página da votação mostra: a descrição e o
 * nome da proposição. Quando eles não dizem, a votação fica sem objeto.
 */
final class ObjetoDaVotacao {

    static final String TEXTO = "texto";
    static final String PARTE = "parte";
    static final String REQUERIMENTO = "requerimento";
    static final String PARECER = "parecer";
    static final String INDICACAO = "indicacao";
    static final String OUTRO = "outro";

    private static final Set<String> CASAS = Set.of("camara", "senado");
    /** Letras e números iguais no começo da descrição e da ementa para as duas serem o mesmo texto. */
    private static final int COMECO_DA_EMENTA = 40;

    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");
    private static final Pattern ESPACOS = Pattern.compile("[\\s\\u00A0]+");
    private static final Pattern PEC_POR_EXTENSO = Pattern.compile("propostas? de emenda (?:a|da) constituicao(?: federal)?");

    /** A ressalva e o placar vêm depois do objeto: "o Projeto de Lei nº 1, de 2024, ressalvados os destaques. Sim: 300". */
    private static final Pattern RESSALVA_OU_PLACAR = Pattern.compile(",? ?\\b(?:ressalvad[oa]s?|salvo)\\b"
            + "|[;.,:]? ?(?:com o seguinte )?\\b(?:resultado|placar)\\b|[;.,:(]? ?\\bsim\\b ?:? ?\\d|[;.,:]? ?\\b\\d+ votos?\\b");
    /** O que vem antes do objeto: "Votação nominal, em primeiro turno, da", "Aprovado, em segundo turno, o". */
    private static final Pattern ANTES_DO_OBJETO = Pattern.compile("^(?:(?:verificacao de |concedida a |em |mediante )?votacao\\b"
            + "(?: (?:nominal?|simbolica|secreta|conjunta|em globo|de oficio|pelo presidente))*"
            + "|(?:aprovad|rejeitad)[oa]s?\\b|(?:aprovacao|rejeicao)\\b"
            + "|(?:em |no |do )?(?:primeiro|segundo|[12][ºo°]?) turno\\b|em turno unico\\b|quanto ao merito\\b|por unanimidade\\b"
            + "|nos termos d[oa] [^,]*constituicao federal\\b|[ao]s?\\b|d[aeo]s?\\b|[ .,:(]+)");

    private static final Pattern SENADO_INDICACAO = Pattern.compile("^(?:MSF|OFS) ");
    private static final Pattern SENADO_REQUERIMENTO = Pattern.compile("^(?:RQS|REQ) ");
    /** Medida provisória: se é urgente e relevante, antes do mérito. */
    private static final Pattern PRELIMINAR = Pattern.compile("\\bapreciacao preliminar\\b");
    /** "Mantido o texto" é o resultado de um trecho votado em separado, e não a aprovação do projeto. */
    private static final Pattern EM_SEPARADO = Pattern.compile("^(?:mantid|suprimid)[oa]s?\\b|\\bdestacad[oa]s?\\b");
    private static final Pattern NOME_DE_REQUERIMENTO = Pattern.compile("^(?:requerimentos?|rqs|req|retirada de pauta|adiamento"
            + "|(?:regime de )?urgencia|encerramento da discussao|quebra de intersticio|inversao d[ea] pauta|parcelada)\\b");
    private static final Pattern NOME_DE_OUTRO = Pattern.compile("^(?:redacao final|proposta de redacao|pressupostos|admissibilidade"
            + "|recurso|questao de ordem|ata)\\b");
    private static final Pattern NOME_DE_PARTE = Pattern.compile("^(?:dtq|destaques?|destque|detaque|preferencia|expressao|expressoes"
            + "|artigos?|arts?|paragrafos?|incisos?|alineas?|dispositivos?|supressao|parte|capitulo)\\b|^§");
    /** A emenda que troca o texto inteiro: "Subemenda Substitutiva Global", "Emenda nº 1 (Substitutivo)". */
    private static final Pattern NOME_DE_EMENDA_GLOBAL = Pattern.compile("^(?:sub ?)?e?mendas?(?: aglutinativa| de plenario)*"
            + "(?: n[o.º°]* ?\\d+)?(?: ?[-,] ?plen)?,? ?\\(?substitutiv[oa]\\b");
    private static final Pattern NOME_DE_EMENDA = Pattern.compile("^(?:sub ?)?e?mendas?\\b");
    private static final Pattern NOME_DE_TEXTO = Pattern.compile("^(?:projetos?|pec|proposta|medidas? provisorias?|mpv?|plv|pl|plp|pdl"
            + "|pdc|pls|plc|prc|prs|substitutivo|texto(?: principal| base)?)\\b");
    private static final Pattern NOME_DE_PARECER = Pattern.compile("^(?:parecer|relatorio)\\b");

    private ObjetoDaVotacao() {
    }

    /** Uma das constantes, ou null quando a casa não é federal ou os textos não dizem o que foi votado. */
    static String de(String casa, String orgao, String proposicao, String descricao, String ementa) {
        if (!CASAS.contains(casa)) {
            return null;
        }
        boolean senado = "senado".equals(casa);
        if (senado && proposicao != null) {
            if (SENADO_INDICACAO.matcher(proposicao).find()) {
                return INDICACAO;
            }
            if (SENADO_REQUERIMENTO.matcher(proposicao).find()) {
                return REQUERIMENTO;
            }
        }
        if (descricao == null) {
            return null;
        }
        String texto = simples(descricao);
        if (comecaComoAEmenta(texto, ementa)) {
            return TEXTO;
        }
        if (PRELIMINAR.matcher(texto).find()) {
            return OUTRO;
        }
        Matcher fim = RESSALVA_OU_PLACAR.matcher(texto);
        texto = fim.find() ? texto.substring(0, fim.start()) : texto;
        if (EM_SEPARADO.matcher(texto).find()) {
            return PARTE;
        }
        return peloNome(semOQueVemAntes(texto), !senado && !"PLEN".equals(orgao));
    }

    /** A ordem importa: a emenda global também é emenda. */
    private static String peloNome(String objeto, boolean comissao) {
        if (NOME_DE_REQUERIMENTO.matcher(objeto).find()) {
            return REQUERIMENTO;
        }
        if (NOME_DE_OUTRO.matcher(objeto).find()) {
            return OUTRO;
        }
        if (NOME_DE_PARTE.matcher(objeto).find()) {
            return PARTE;
        }
        if (NOME_DE_EMENDA_GLOBAL.matcher(objeto).find()) {
            return TEXTO;
        }
        if (NOME_DE_EMENDA.matcher(objeto).find()) {
            return PARTE;
        }
        if (NOME_DE_TEXTO.matcher(objeto).find()) {
            return TEXTO;
        }
        if (NOME_DE_PARECER.matcher(objeto).find()) {
            return comissao ? PARECER : OUTRO;
        }
        return null;
    }

    private static String semOQueVemAntes(String texto) {
        String atual = texto;
        while (true) {
            String proximo = ANTES_DO_OBJETO.matcher(atual).replaceFirst("");
            if (proximo.equals(atual)) {
                return atual;
            }
            atual = proximo;
        }
    }

    /** Em parte das votações, o Senado descreve o que vota só com a ementa da matéria, às vezes com outra pontuação. */
    private static boolean comecaComoAEmenta(String descricao, String ementa) {
        if (ementa == null) {
            return false;
        }
        String daMateria = soLetrasENumeros(simples(ementa));
        return daMateria.length() >= COMECO_DA_EMENTA && soLetrasENumeros(descricao).startsWith(daMateria.substring(0, COMECO_DA_EMENTA));
    }

    private static String soLetrasENumeros(String texto) {
        return texto.replaceAll("[^a-z0-9]+", "");
    }

    /** Sem acento, em minúsculas, com espaços simples e com a PEC pela sigla. */
    private static String simples(String texto) {
        String semAcento = MARCAS.matcher(Normalizer.normalize(texto, Normalizer.Form.NFD)).replaceAll("");
        String linha = ESPACOS.matcher(semAcento.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
        return PEC_POR_EXTENSO.matcher(linha).replaceAll("pec");
    }
}
