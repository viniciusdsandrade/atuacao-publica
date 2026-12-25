package etl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * O que o site tem de cada casa legislativa e de que anos (ADR-0191). A casa é o órgão da fonte de cada registro, como no
 * catálogo de fontes: registro de outro órgão, como o TSE, não conta.
 */
final class Cobertura {

    /** Blocos que dependem do que a casa publica, na ordem das colunas do site. */
    static final List<String> BLOCOS = List.of("votos", "despesas", "proposicoes", "discursos", "eventos", "orgaos_e_frentes");

    private static final Pattern CASA = Pattern.compile("^(Assembleia Legislativa|Câmara|Senado)\\b.*");
    private static final List<String> ESFERAS = List.of("federal", "estadual", "municipal");

    /** fonte_id, bloco e anos com registro. Lista vazia de anos: há registro, sem data. */
    private final Map<String, Map<String, TreeSet<Integer>>> porFonte = new LinkedHashMap<>();
    private final int anoAtual;

    Cobertura(int anoAtual) {
        this.anoAtual = anoAtual;
    }

    void ler(String bloco, List<JsonNode> registros) {
        if (!BLOCOS.contains(bloco)) {
            return;
        }
        String campo = Publicador.CAMPO_DATA.get(bloco);
        for (JsonNode registro : registros) {
            String fonte = registro.path("fonte_id").asString("");
            if (fonte.isEmpty()) {
                continue;
            }
            TreeSet<Integer> anos = porFonte.computeIfAbsent(fonte, f -> new LinkedHashMap<>()).computeIfAbsent(bloco, b -> new TreeSet<>());
            int ano = ano(registro, campo);
            // Data fora de propósito é erro da fonte, e não início de série.
            if (ano >= 1990 && ano <= anoAtual) {
                anos.add(ano);
            }
        }
    }

    private static int ano(JsonNode registro, String campoDeData) {
        if (registro.path("ano").canConvertToInt()) {
            return registro.path("ano").asInt();
        }
        String data = campoDeData == null ? "" : registro.path(campoDeData).asString("");
        return data.length() >= 4 && data.substring(0, 4).chars().allMatch(Character::isDigit) ? Integer.parseInt(data.substring(0, 4)) : 0;
    }

    /** Todas as casas do catálogo, também as sem registro: federais, estaduais e municipais, cada grupo em ordem de nome. */
    ArrayNode casas(List<Catalogo.Item> fontes) {
        Map<String, Catalogo.Item> casas = new LinkedHashMap<>();
        Map<String, String> orgaoDaFonte = new LinkedHashMap<>();
        for (Catalogo.Item item : fontes) {
            orgaoDaFonte.put(item.id(), item.orgao());
            if (CASA.matcher(item.orgao()).matches()) {
                casas.putIfAbsent(item.orgao(), item);
            }
        }
        List<Catalogo.Item> ordenadas = new ArrayList<>(casas.values());
        ordenadas.sort(Comparator.comparingInt((Catalogo.Item i) -> ESFERAS.indexOf(i.esfera()))
                .thenComparing(i -> Texto.normalizarNome(i.orgao())));
        ArrayNode saida = Json.SAIDA.createArrayNode();
        for (Catalogo.Item casa : ordenadas) {
            ObjectNode no = saida.addObject().put("nome", casa.orgao()).put("esfera", casa.esfera()).put("ente", casa.ente());
            ObjectNode blocos = no.putObject("blocos");
            for (String bloco : BLOCOS) {
                boolean tem = false;
                TreeSet<Integer> anos = new TreeSet<>();
                for (var fonte : porFonte.entrySet()) {
                    TreeSet<Integer> daFonte = fonte.getValue().get(bloco);
                    if (daFonte != null && casa.orgao().equals(orgaoDaFonte.get(fonte.getKey()))) {
                        tem = true;
                        anos.addAll(daFonte);
                    }
                }
                if (tem) {
                    ObjectNode periodo = blocos.putObject(bloco);
                    if (!anos.isEmpty()) {
                        periodo.put("de", anos.first()).put("ate", anos.last());
                    }
                }
            }
        }
        return saida;
    }
}
