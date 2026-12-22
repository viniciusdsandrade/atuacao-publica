package etl.fontes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Registros.DadosDaVotacao;
import etl.Registros.Materia;
import etl.Registros.Prov;
import etl.Registros.Voto;
import tools.jackson.databind.JsonNode;

/**
 * Matéria das votações nas casas do SAPL (ADR-0151). O voto só traz a identificação ("Veto nº 442 de 2026"). A ementa sai da
 * lista de matérias, por tipo e ano, e a coleta pede só os trechos dela que têm matéria votada.
 */
final class SaplVotadas {

    private static final String JSON = "application/json";
    private static final int PAGINA = 100;
    private static final String MATERIAS = "votadas";
    private static final String ANEXADAS = "anexadas";
    private static final String META = ".meta.json";
    /** O ano falta no tipo de numeração contínua: "Proposta de Emenda à Lei Orgânica nº 167". */
    private static final Pattern IDENTIFICACAO = Pattern.compile("(.+?) nº (\\d{1,9})(?: de (\\d{4}))?");
    private static final Pattern EMENDA = Pattern.compile("(?:Emenda|Subemenda|Substitutivo)\\b.*");
    private static final Pattern PRINCIPAL = Pattern.compile("Principal: (.+?) - Anexada: .*");

    private SaplVotadas() {
    }

    /** Emenda ou substitutivo. "Emenda fls. 23" e "Emenda nº 19" são o nome de matérias diferentes, e não servem para achar uma. */
    static boolean emenda(String identificacao) {
        return EMENDA.matcher(identificacao.strip()).matches();
    }

    /** Matérias com a identificação dada, menos as emendas. A lista de tipos já precisa estar no cache. */
    static void fetch(Contexto ctx, Coleta coleta, String api, Collection<String> votadas) throws IOException, InterruptedException {
        Map<String, String> idDoTipo = new HashMap<>();
        SaplMateria.carregarTipos(ctx, coleta.fonte()).forEach((id, tipo) -> idDoTipo.put(String.valueOf(tipo[1]).strip(), id));
        record Lista(String tipo, String ano) {
        }
        Map<Lista, SortedSet<Integer>> porLista = new TreeMap<>(Comparator.comparing(Lista::tipo).thenComparing(Lista::ano));
        for (String votada : votadas) {
            Matcher m = IDENTIFICACAO.matcher(votada.strip());
            String tipo = m.matches() && !emenda(votada) ? idDoTipo.get(m.group(1).strip()) : null;
            if (tipo != null) {
                porLista.computeIfAbsent(new Lista(tipo, m.group(3) == null ? "" : m.group(3)), k -> new TreeSet<>())
                        .add(Integer.parseInt(m.group(2)));
            }
        }
        for (var item : porLista.entrySet()) {
            Lista lista = item.getKey();
            String doAno = lista.ano().isEmpty() ? "" : "&ano=" + lista.ano();
            Politica politica = lista.ano().isEmpty() ? Politica.SEMANAL_EM_LISTA
                    : Politica.porAnoSemanalEmLista(Integer.parseInt(lista.ano()), ctx.hoje());
            pedirTrechos(ctx, coleta, api + "/materia/materialegislativa/?tipo=" + lista.tipo() + doAno, "numero", "numero",
                    MATERIAS + "/" + lista.tipo() + "-" + lista.ano() + "-", item.getValue(), politica);
        }
    }

    /** Matéria principal de cada emenda dada pelo id. */
    static void fetchPrincipais(Contexto ctx, Coleta coleta, String api, Collection<Integer> emendas) throws IOException, InterruptedException {
        pedirTrechos(ctx, coleta, api + "/materia/anexada/?", "materia_anexada", "materia_anexada_id", ANEXADAS + "/", new TreeSet<>(emendas),
                Politica.SEMANAL);
    }

    /**
     * Cada consulta começa no primeiro número pedido que a anterior não alcançou. A página vem em ordem crescente do campo.
     * O nome do arquivo leva o número em que ela começa.
     */
    private static void pedirTrechos(Contexto ctx, Coleta coleta, String consulta, String campo, String ordem, String caminho,
                                     SortedSet<Integer> pedidos, Politica politica) throws IOException, InterruptedException {
        SortedSet<Integer> faltam = pedidos;
        while (!faltam.isEmpty() && !coleta.orcamentoExaurido()) {
            int primeiro = faltam.first();
            Coleta.Arquivo arq = coleta.obterOpcional(consulta + "&" + campo + "__gte=" + primeiro + "&o=" + ordem + "&page_size=" + PAGINA
                    + "&format=json", caminho + primeiro + ".json", JSON, politica);
            if (arq == null) {
                return;
            }
            int ultimo = primeiro;
            for (JsonNode item : SaplMateria.resultados(Json.ler(Coleta.caminho(ctx, arq)))) {
                ultimo = Math.max(ultimo, item.path(campo).asInt());
            }
            faltam = faltam.tailSet(ultimo + 1);
        }
    }

    /**
     * Identificação da matéria principal, pelo id da emenda. A emenda anexada a duas matérias fica fora: a fonte não diz
     * em qual das duas foi votada.
     */
    static Map<Integer, String> principais(Contexto ctx, String fonte) {
        Map<Integer, String> principais = new HashMap<>();
        Set<Integer> emDuas = new HashSet<>();
        for (Coleta.Arquivo arq : emCache(ctx, fonte, ANEXADAS)) {
            for (JsonNode a : SaplMateria.resultados(Json.ler(Coleta.caminho(ctx, arq)))) {
                Matcher m = PRINCIPAL.matcher(String.valueOf(Json.texto(a, "__str__")));
                if (m.matches() && !a.hasNonNull("data_desanexacao")) {
                    String outra = principais.put(a.path("materia_anexada").asInt(), m.group(1));
                    if (outra != null && !outra.equals(m.group(1))) {
                        emDuas.add(a.path("materia_anexada").asInt());
                    }
                }
            }
        }
        principais.keySet().removeAll(emDuas);
        return principais;
    }

    /** Matéria de cada votação, uma vez, pela identificação igual à do voto. A identificação de duas matérias não liga nenhuma. */
    static List<DadosDaVotacao> dados(Contexto ctx, String fonte, String fonteId, String site, Collection<List<Voto>> votos) {
        Map<String, Materia> materias = new HashMap<>();
        Set<String> repetidas = new HashSet<>();
        for (Coleta.Arquivo arq : emCache(ctx, fonte, MATERIAS)) {
            for (JsonNode m : SaplMateria.resultados(Json.ler(Coleta.caminho(ctx, arq)))) {
                String identificacao = String.valueOf(Json.texto(m, "__str__")).strip();
                String pagina = site + "/materia/" + Json.texto(m, "id");
                Materia outra = materias.put(identificacao, Materia.de(Json.texto(m, "ementa"), Prov.de(fonteId, pagina, arq)));
                if (outra != null && !outra.prov().urlOrigem().equals(pagina)) {
                    repetidas.add(identificacao);
                }
            }
        }
        materias.keySet().removeAll(repetidas);
        Map<String, DadosDaVotacao> porVotacao = new TreeMap<>();
        for (List<Voto> doParlamentar : votos) {
            for (Voto voto : doParlamentar) {
                Materia materia = voto.proposicao() == null ? null : materias.get(voto.proposicao().strip());
                if (materia != null) {
                    porVotacao.put(voto.votacaoId(), new DadosDaVotacao(voto.votacaoId(), List.of(), materia));
                }
            }
        }
        return List.copyOf(porVotacao.values());
    }

    /** Trechos em cache, do mais antigo para o mais novo: da matéria que está em dois, vale a cópia mais nova. */
    private static List<Coleta.Arquivo> emCache(Contexto ctx, String fonte, String pasta) {
        Path caminho = ctx.raw().resolve(fonte).resolve(pasta);
        List<Coleta.Arquivo> trechos = new ArrayList<>();
        if (Files.isDirectory(caminho)) {
            try (Stream<Path> arquivos = Files.list(caminho)) {
                arquivos.map(a -> a.getFileName().toString()).filter(nome -> nome.endsWith(META)).sorted()
                        .forEach(nome -> trechos.add(Coleta.metadados(ctx, fonte, pasta + "/" + nome.substring(0, nome.length() - META.length()))));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        trechos.sort(Comparator.comparing(Coleta.Arquivo::capturadoEm));
        return trechos;
    }
}
