package etl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * Discursos que a Câmara e o Senado resumem citando uma matéria, para a página da votação dela no mesmo dia (ADR-0189). Só
 * liga quando o resumo oficial traz o tipo, o número e o ano. O resumo não diz a qual das votações do dia a fala se refere.
 */
final class Falas {

    private static final Set<String> CASAS = Set.of("camara", "senado");
    /** Quem preside a sessão conduz a votação, e não discute a matéria. */
    private static final String DA_PRESIDENCIA = "FALA DO PRESIDENTE";
    private static final Map<String, String> SIGLAS = Map.of("projeto de lei complementar", "PLP", "projeto de lei de conversão", "PLV",
            "projeto de lei", "PL", "proposta de emenda à constituição", "PEC", "proposta de emenda constitucional", "PEC",
            "medida provisória", "MPV", "projeto de decreto legislativo", "PDL", "projeto de resolução", "PRC", "requerimento", "REQ");
    private static final String ABREVIADAS = "PLP|PLV|PL|PEC|MPV|PDL|PRC|REQ";
    /** "Proposta de Emenda à Constituição (PEC) nº 45, de 2019" e "PEC 45/2019". Os nomes mais longos vêm antes. */
    private static final Pattern CITACAO = Pattern.compile(
            "(projeto de lei complementar|projeto de lei de conversão|projeto de lei|proposta de emenda à constituição|proposta de emenda constitucional"
                    + "|medida provisória|projeto de decreto legislativo|projeto de resolução|requerimento|\\b(?:" + ABREVIADAS + ")\\b)"
                    + "(?:\\s*\\((?:" + ABREVIADAS + ")\\))?\\s*(?:n\\.?\\s*[º°o]?\\.?\\s*)?(\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:\\s*,?\\s*de\\s+|/)((?:19|20)\\d\\d)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    record Fala(String politicoId, String data, String tipo, String resumo, String transcricaoUrl, String urlOrigem) {
    }

    /** Casa, dia e matéria. */
    private final Map<String, List<Fala>> porChave = new HashMap<>();

    /** "PL 1234/2025" para cada matéria que o texto cita, na ordem em que aparecem. */
    static Set<String> citadas(String texto) {
        Set<String> materias = new LinkedHashSet<>();
        if (texto == null) {
            return materias;
        }
        Matcher m = CITACAO.matcher(texto);
        while (m.find()) {
            String nome = m.group(1).toLowerCase(Locale.ROOT);
            String sigla = SIGLAS.getOrDefault(nome, nome.toUpperCase(Locale.ROOT));
            materias.add(sigla + " " + Integer.parseInt(m.group(2).replace(".", "")) + "/" + m.group(3));
        }
        return materias;
    }

    void ler(String politicoId, List<JsonNode> discursos) {
        for (JsonNode d : discursos) {
            String casa = Votacoes.casa(Json.texto(d, "fonte_id"));
            String tipo = Json.texto(d, "tipo");
            String data = Json.texto(d, "data");
            if (!CASAS.contains(casa) || data == null || tipo != null && tipo.toUpperCase(Locale.ROOT).startsWith(DA_PRESIDENCIA)) {
                continue;
            }
            for (String materia : citadas(Json.texto(d, "resumo"))) {
                porChave.computeIfAbsent(chave(casa, data, materia), k -> new ArrayList<>()).add(new Fala(politicoId, data, tipo,
                        Json.texto(d, "resumo"), Json.texto(d, "transcricao_url"), Json.texto(d, "url_origem")));
            }
        }
    }

    /**
     * As falas do dia sobre a matéria da votação. Em "REQ 1/2026 => PL 2/2026", a matéria é a depois da seta: é a que o
     * requerimento afeta.
     */
    Set<Fala> daVotacao(String casa, String dia, String proposicao) {
        Set<Fala> falas = new LinkedHashSet<>();
        if (proposicao == null) {
            return falas;
        }
        for (String materia : citadas(proposicao.substring(proposicao.lastIndexOf("=>") + 1))) {
            falas.addAll(porChave.getOrDefault(chave(casa, dia, materia), List.of()));
        }
        return falas;
    }

    private static String chave(String casa, String data, String materia) {
        return casa + "|" + data.substring(0, 10) + "|" + materia;
    }
}
