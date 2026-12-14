package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Registros.FonteUsada;
import etl.Texto;

/**
 * Deputados que o portal da casa lista em exercício. Em AL e TO, o SAPL mantém aberto o mandato do suplente que já saiu e de
 * quem deixou o cargo, e a lista do portal é a referência (ADR-0118).
 */
final class ListaDoPortal {

    static final String ARQUIVO = "portal/em-exercicio.json";

    /** Nulo quando não há lista que valha: aí segue a regra do SAPL. */
    private final Set<Integer> ids;
    private final String problema;
    private final FonteUsada pagina;

    private ListaDoPortal(Set<Integer> ids, String problema, FonteUsada pagina) {
        this.ids = ids;
        this.problema = problema;
        this.pagina = pagina;
    }

    /** Sem lista que valha: segue a regra do SAPL. */
    static ListaDoPortal nenhuma() {
        return new ListaDoPortal(null, null, null);
    }

    static void coletar(Coleta coleta, String url, Function<String, List<String>> chaves) throws IOException, InterruptedException {
        coleta.obterDerivado(url, ARQUIVO, "text/html", Politica.SEMANAL, recorte(chaves));
    }

    /** A página tem telefone e e-mail: no cache fica só a chave de cada deputado. */
    static Coleta.Derivacao recorte(Function<String, List<String>> chaves) {
        return (baixado, destino) -> {
            List<String> lidas = chaves.apply(Texto.lerArquivo(baixado));
            if (lidas.isEmpty()) {
                throw new IOException("a lista do portal não trouxe deputados");
            }
            Json.gravar(destino, lidas);
        };
    }

    /**
     * A lista do cache, com as chaves trocadas pelos ids de quem tem mandato aberto no SAPL. Ela só vale se casa inteira e não
     * encolheu: com um nome sem par, quem está no cargo sairia como fora de exercício.
     */
    static ListaDoPortal ler(Contexto ctx, String fonte, String fonteId, Map<String, Integer> idPorChave) {
        Coleta.Arquivo arquivo = Coleta.metadados(ctx, fonte, ARQUIVO);
        if (arquivo == null || !Files.exists(Coleta.caminho(ctx, arquivo))) {
            return new ListaDoPortal(null, null, null);
        }
        Set<Integer> ids = new LinkedHashSet<>();
        List<String> semPar = new ArrayList<>();
        for (JsonNode chave : Json.ler(Coleta.caminho(ctx, arquivo))) {
            Integer id = idPorChave.get(chave.stringValue());
            if (id == null) {
                semPar.add(chave.stringValue());
            } else {
                ids.add(id);
            }
        }
        String problema = null;
        if (!semPar.isEmpty()) {
            problema = "a lista do portal traz quem não tem mandato aberto no SAPL (" + String.join(", ", semPar) + ")";
        } else if (ids.size() * 2 < idPorChave.size()) {
            problema = "a lista do portal traz " + ids.size() + " pessoa(s), e o SAPL tem " + idPorChave.size() + " com mandato aberto";
        }
        return new ListaDoPortal(problema == null ? ids : null, problema, FonteUsada.de(fonteId, arquivo));
    }

    boolean emExercicio(int id, boolean ativoNoSapl) {
        return ids == null ? ativoNoSapl : ids.contains(id);
    }

    /** Por que a lista não vale, ou nulo. */
    String problema() {
        return problema;
    }

    /** Acrescenta a página às fontes do bloco de mandatos: é dela que sai o exercício. */
    Map<String, List<FonteUsada>> comPagina(Map<String, List<FonteUsada>> fontes) {
        if (ids == null) {
            return fontes;
        }
        Map<String, List<FonteUsada>> comPagina = new LinkedHashMap<>(fontes);
        List<FonteUsada> mandatos = new ArrayList<>(fontes.getOrDefault("mandatos", List.of()));
        mandatos.add(pagina);
        comPagina.put("mandatos", List.copyOf(mandatos));
        return comPagina;
    }
}
