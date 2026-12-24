package etl;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Até onde foi o projeto de um deputado ou senador (ADR-0183), pela situação que a casa publica. Só vale para o tipo que pode
 * virar norma: requerimento, emenda e parecer ficam de fora. Situação que a regra não conhece deixa o projeto sem destino.
 */
public record DestinoDoProjeto(String destino, String norma) {

    static final String NORMA = "norma";
    static final String OUTRA_CASA = "outra_casa";
    static final String VETADO = "vetado";
    static final String APENSADO = "apensado";
    static final String TRAMITACAO = "tramitacao";
    static final String ENCERRADO = "encerrado";

    public static final DestinoDoProjeto SEM_DESTINO = new DestinoDoProjeto(null, null);

    private static final Set<String> PROJETOS_DA_CAMARA = Set.of("PL", "PLP", "PEC", "PDL", "PRC");
    private static final Set<String> PROJETOS_DO_SENADO = Set.of("PL", "PLP", "PEC", "PDL", "PRS", "PRN");

    /** "Transformado na Lei Ordinária 15134/2025. DOU 07/05/2025". */
    private static final Pattern NORMA_NO_DESPACHO = Pattern.compile("^Transformad[oa] n[ao] ([\\p{L} ]{3,60}? \\d[\\d.]*/\\d{4})\\b");

    private static final Set<String> ENCERRADO_NA_CAMARA = Set.of("Arquivada", "Retirado pelo(a) Autor(a)", "Devolvida ao(à) Autor(a)",
            "Prejudicialidade", "Recusado", "Perdeu a Eficácia");
    /** O fim do projeto, com a situação ainda aberta. "Prejudicado o Requerimento" e "Retirado de pauta" são de outra coisa. */
    private static final Pattern PREJUDICADO_NO_DESPACHO = Pattern.compile("^Declarad[oa] prejudicad[oa](?:,| [oa] (?:PLP?|PEC|PDL|PRC|Projeto|Proposta)\\b)");
    private static final Pattern EM_TRAMITACAO_NA_CAMARA = Pattern.compile("^(?:Aguardando (?!Remessa ao Arquivo|Apreciação pelo Senado)|Ag\\. |Pronta para Pauta$)");

    private static final Pattern ENCERRADO_NO_SENADO = Pattern.compile("^(?:ARQUIVAD[AO]\\b.*|PREJUDICADA|RETIRADA PELO AUTOR|REJEITADA\\b.*"
            + "|NÃO ADMISSÃO DOS PRESSUPOSTOS CONSTITUCIONAIS)$");
    /** O resultado que o Senado registra à parte. Decide quando a situação está vazia ou não diz o fim. */
    private static final Pattern FIM_NO_SENADO = Pattern.compile("^(?:ARQUIVADO|RETIRADO|PREJUDICADO|REJEITADO)(?:_.*)?$");

    /**
     * Na Câmara. {@code apensado}: a casa liga o projeto a um principal. Quem foi apensado às vezes fica com a situação vazia.
     */
    public static DestinoDoProjeto naCamara(String tipo, String situacao, String despacho, boolean apensado) {
        if (tipo == null || !PROJETOS_DA_CAMARA.contains(tipo)) {
            return SEM_DESTINO;
        }
        if (situacao == null) {
            return apensado ? new DestinoDoProjeto(APENSADO, null) : SEM_DESTINO;
        }
        if (EM_TRAMITACAO_NA_CAMARA.matcher(situacao).find()) {
            boolean prejudicado = despacho != null && PREJUDICADO_NO_DESPACHO.matcher(despacho.strip()).find();
            return new DestinoDoProjeto(prejudicado ? ENCERRADO : apensado ? APENSADO : TRAMITACAO, null);
        }
        return switch (situacao) {
            case "Transformado em Norma Jurídica" -> new DestinoDoProjeto(NORMA, normaNoDespacho(despacho));
            case "Aguardando Apreciação pelo Senado Federal", "Enviada ao Senado Federal" -> new DestinoDoProjeto(OUTRA_CASA, null);
            case "Vetado totalmente" -> new DestinoDoProjeto(VETADO, null);
            case "Tramitando em Conjunto" -> new DestinoDoProjeto(APENSADO, null);
            default -> ENCERRADO_NA_CAMARA.contains(situacao) ? new DestinoDoProjeto(ENCERRADO, null) : SEM_DESTINO;
        };
    }

    /** No Senado. A norma gerada vem num campo próprio e vale mais que a situação, que às vezes para na remessa à Câmara. */
    public static DestinoDoProjeto noSenado(String tipo, String situacao, String norma, String deliberacao, boolean tramitando) {
        if (tipo == null || !PROJETOS_DO_SENADO.contains(tipo)) {
            return SEM_DESTINO;
        }
        if (norma != null) {
            return new DestinoDoProjeto(NORMA, norma);
        }
        if (situacao != null && situacao.startsWith("TRANSFORMADA EM NORMA JURÍDICA")) {
            return new DestinoDoProjeto(NORMA, null);
        }
        if ("REMETIDA À CÂMARA DOS DEPUTADOS".equals(situacao)) {
            return new DestinoDoProjeto(OUTRA_CASA, null);
        }
        if ("VETADA".equals(situacao)) {
            return new DestinoDoProjeto(VETADO, null);
        }
        if (tramitando) {
            return new DestinoDoProjeto(TRAMITACAO, null);
        }
        boolean encerrado = situacao != null && ENCERRADO_NO_SENADO.matcher(situacao).matches()
                || deliberacao != null && FIM_NO_SENADO.matcher(deliberacao).matches();
        return encerrado ? new DestinoDoProjeto(ENCERRADO, null) : SEM_DESTINO;
    }

    private static String normaNoDespacho(String despacho) {
        Matcher m = despacho == null ? null : NORMA_NO_DESPACHO.matcher(despacho.strip());
        return m != null && m.find() ? m.group(1) : null;
    }
}
