package etl;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Despesas pelo lado do fornecedor (ADR-0156): soma os lançamentos com CNPJ que os perfis publicam, por empresa, pessoa, fonte
 * e ano. A empresa é a raiz do CNPJ, igual na matriz e nas filiais. Nada é pedido à fonte.
 */
final class Fornecedores {

    private static final int DIGITOS_DA_RAIZ = 8;
    /**
     * A Câmara usa códigos com esta raiz para ramal, celular funcional e correio. A Assembleia de São Paulo a usa para empresa
     * estrangeira sem CNPJ. A raiz é a do Banco do Brasil, que não aparece com ela em nenhum registro.
     */
    private static final String RAIZ_DE_PREENCHIMENTO = "00000000";
    /** Um arquivo por começo de raiz: um por fornecedor mais que dobraria o número de arquivos do site. */
    private static final int DIGITOS_DO_ARQUIVO = 3;
    private static final int OUTROS_NOMES = 3;
    /** A grafia que aparece em menos de um registro a cada 500 costuma ser erro de digitação. */
    private static final int RARIDADE = 500;
    private static final List<String> ORDEM_DAS_ESFERAS = List.of("federal", "estadual", "municipal");

    private record Chave(String politicoId, String fonteId, int ano) {
    }

    private static final class Grafia {
        int registros;
        int pessoas;
        String ultimaPessoa;

        void contar(String politicoId) {
            registros++;
            if (!politicoId.equals(ultimaPessoa)) {
                pessoas++;
                ultimaPessoa = politicoId;
            }
        }
    }

    private static final class Gasto {
        int registros;
        BigDecimal valor = BigDecimal.ZERO;
        /** Do registro capturado por último: os de um ano podem vir de vários arquivos da fonte. */
        String urlOrigem;
        String capturadoEm;
    }

    private static final class Fornecedor {
        final Map<String, Grafia> nomes = new HashMap<>();
        final Set<String> cnpjs = new TreeSet<>();
        final Map<Chave, Gasto> gastos = new TreeMap<>(Comparator.comparing(Chave::politicoId).thenComparing(Chave::fonteId)
                .thenComparing(Chave::ano, Comparator.reverseOrder()));
    }

    private static final class DaFonte {
        int registros;
        int inicio = Integer.MAX_VALUE;
        String capturadoEm = "";
    }

    private final Contexto ctx;
    private final Map<String, Fornecedor> porRaiz = new TreeMap<>();
    /** Endereço e data se repetem em centenas de milhares de linhas: fica uma cópia de cada texto. */
    private final Map<String, String> textos = new HashMap<>();

    Fornecedores(Contexto ctx) {
        this.ctx = ctx;
    }

    /** Guarda as despesas de um perfil. As do perfil que não for publicado ficam fora em {@link #gravar}. */
    void ler(String politicoId, List<JsonNode> despesas) {
        for (JsonNode d : despesas) {
            String cnpj = Json.texto(d, "fornecedor_cnpj");
            String raiz = raiz(cnpj);
            if (raiz == null) {
                continue;
            }
            Fornecedor fornecedor = porRaiz.computeIfAbsent(raiz, k -> new Fornecedor());
            fornecedor.cnpjs.add(cnpj);
            String nome = Json.texto(d, "fornecedor_nome");
            if (nome != null) {
                fornecedor.nomes.computeIfAbsent(nome, k -> new Grafia()).contar(politicoId);
            }
            Gasto gasto = fornecedor.gastos.computeIfAbsent(new Chave(politicoId, unico(Json.texto(d, "fonte_id")), d.get("ano").asInt()),
                    k -> new Gasto());
            gasto.registros++;
            gasto.valor = gasto.valor.add(d.get("valor").decimalValue());
            String capturadoEm = Json.texto(d, "capturado_em");
            if (gasto.capturadoEm == null || capturadoEm.compareTo(gasto.capturadoEm) > 0) {
                gasto.capturadoEm = unico(capturadoEm);
                gasto.urlOrigem = unico(Json.texto(d, "url_origem"));
            }
        }
    }

    /** Raiz do CNPJ, ou null quando ele não identifica uma empresa. O site repete a regra (web/src/app/fornecedores.ts). */
    static String raiz(String cnpj) {
        if (cnpj == null || !Texto.cnpjValido(cnpj) || cnpj.startsWith(RAIZ_DE_PREENCHIMENTO)) {
            return null;
        }
        return cnpj.substring(0, DIGITOS_DA_RAIZ);
    }

    private String unico(String texto) {
        return textos.computeIfAbsent(texto, t -> t);
    }

    /** Grava os fornecedores e o índice de busca em {@code pasta}. Devolve o que o schema recusou. */
    List<Meta.Rejeitado> gravar(Path pasta, Set<String> publicados, Catalogo catalogo) {
        List<Meta.Rejeitado> rejeitados = new ArrayList<>();
        Map<String, List<ObjectNode>> porArquivo = new TreeMap<>();
        Map<String, List<ObjectNode>> buscaPorArquivo = new HashMap<>();
        Map<String, DaFonte> fontes = new TreeMap<>();
        for (var item : porRaiz.entrySet()) {
            Fornecedor fornecedor = item.getValue();
            fornecedor.gastos.keySet().removeIf(chave -> !publicados.contains(chave.politicoId()));
            if (fornecedor.gastos.isEmpty()) {
                continue;
            }
            String arquivo = item.getKey().substring(0, DIGITOS_DO_ARQUIVO);
            List<String> nomes = nomes(fornecedor);
            porArquivo.computeIfAbsent(arquivo, k -> new ArrayList<>()).add(documento(item.getKey(), nomes, fornecedor, fontes));
            Set<String> pessoas = new HashSet<>();
            fornecedor.gastos.keySet().forEach(chave -> pessoas.add(chave.politicoId()));
            buscaPorArquivo.computeIfAbsent(arquivo, k -> new ArrayList<>()).add(cabecalho(item.getKey(), nomes).put("pessoas", pessoas.size()));
        }
        List<ObjectNode> busca = new ArrayList<>();
        for (var arquivo : porArquivo.entrySet()) {
            ObjectNode doc = Json.SAIDA.createObjectNode().put("prefixo", arquivo.getKey()).put("gerado_em", ctx.agora().toString());
            ArrayNode lista = doc.putArray("fornecedores");
            arquivo.getValue().forEach(lista::add);
            String nome = arquivo.getKey() + ".json.gz";
            List<String> erros = ctx.validador().validar("fornecedor", doc);
            if (erros.isEmpty()) {
                Json.gravarGz(pasta.resolve(nome), doc);
                busca.addAll(buscaPorArquivo.get(arquivo.getKey()));
            } else {
                System.err.println("publish: rejeitado: fornecedores/" + nome + ": " + String.join("; ", erros));
                rejeitados.add(new Meta.Rejeitado("fornecedores/" + nome, "schema: " + String.join("; ", erros.subList(0, Math.min(3, erros.size())))));
            }
        }
        ObjectNode indice = Json.SAIDA.createObjectNode().put("gerado_em", ctx.agora().toString()).put("total", busca.size());
        indice.set("casas", casas(fontes, catalogo));
        indice.set("fornecedores", emOrdemAlfabetica(busca));
        List<String> erros = ctx.validador().validar("fornecedores", indice);
        if (!erros.isEmpty()) {
            throw new IllegalStateException("índice de fornecedores inválido: " + String.join("; ", erros.subList(0, Math.min(3, erros.size()))));
        }
        Json.gravarGz(pasta.resolve("index.json.gz"), indice);
        System.out.println("publish: " + busca.size() + " fornecedores com CNPJ, de " + fontes.size() + " casas");
        return rejeitados;
    }

    /** Sem acento nem maiúscula, com os sem nome no fim. O site mostra a busca nesta ordem. */
    private static ArrayNode emOrdemAlfabetica(List<ObjectNode> fornecedores) {
        record Item(String nome, ObjectNode fornecedor) {
        }
        ArrayNode lista = Json.SAIDA.createArrayNode();
        fornecedores.stream().map(f -> new Item(Texto.normalizarNome(Json.texto(f, "nome")), f))
                .sorted(Comparator.comparing(Item::nome, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(item -> lista.add(item.fornecedor()));
        return lista;
    }

    private static ObjectNode documento(String raiz, List<String> nomes, Fornecedor fornecedor, Map<String, DaFonte> fontes) {
        ObjectNode doc = cabecalho(raiz, nomes);
        ArrayNode cnpjs = doc.putArray("cnpjs");
        fornecedor.cnpjs.forEach(cnpjs::add);
        ArrayNode gastos = doc.putArray("gastos");
        fornecedor.gastos.forEach((chave, gasto) -> {
            gastos.addObject().put("politico_id", chave.politicoId()).put("ano", chave.ano()).put("registros", gasto.registros)
                    .put("valor", gasto.valor).put("fonte_id", chave.fonteId()).put("url_origem", gasto.urlOrigem)
                    .put("capturado_em", gasto.capturadoEm);
            DaFonte fonte = fontes.computeIfAbsent(chave.fonteId(), k -> new DaFonte());
            fonte.registros += gasto.registros;
            fonte.inicio = Math.min(fonte.inicio, chave.ano());
            fonte.capturadoEm = gasto.capturadoEm.compareTo(fonte.capturadoEm) > 0 ? gasto.capturadoEm : fonte.capturadoEm;
        });
        return doc;
    }

    private static ObjectNode cabecalho(String raiz, List<String> nomes) {
        ObjectNode doc = Json.SAIDA.createObjectNode().put("raiz", raiz).put("nome", nomes.isEmpty() ? null : nomes.getFirst());
        if (nomes.size() > 1) {
            ArrayNode outros = doc.putArray("outros_nomes");
            nomes.subList(1, nomes.size()).forEach(outros::add);
        }
        return doc;
    }

    /**
     * O nome mais frequente e, depois dele, as grafias que trazem alguma palavra nova: "LATAM LINHAS AÉREAS" para "TAM", mas não
     * "TAM.". São elas que deixam achar a empresa pelo outro nome. A grafia que só uma pessoa registrou fica fora: na conta de
     * telefone, é comum o nome do titular da linha no lugar do nome da empresa.
     */
    private static List<String> nomes(Fornecedor fornecedor) {
        List<Map.Entry<String, Grafia>> emOrdem = new ArrayList<>(fornecedor.nomes.entrySet());
        emOrdem.sort(Comparator.comparingInt((Map.Entry<String, Grafia> n) -> -n.getValue().registros).thenComparing(Map.Entry::getKey));
        int total = emOrdem.stream().mapToInt(n -> n.getValue().registros).sum();
        List<String> nomes = new ArrayList<>();
        Set<String> palavras = new HashSet<>();
        for (var nome : emOrdem) {
            Grafia grafia = nome.getValue();
            boolean frequente = grafia.pessoas > 1 && grafia.registros >= total / RARIDADE;
            if (nomes.isEmpty() || frequente && nomes.size() <= OUTROS_NOMES && !palavras.containsAll(palavras(nome.getKey()))) {
                nomes.add(nome.getKey());
                palavras.addAll(palavras(nome.getKey()));
            }
        }
        return nomes;
    }

    /** Palavras de três letras ou mais. As menores são "DE", "S/A" e "ME". */
    private static List<String> palavras(String nome) {
        List<String> palavras = new ArrayList<>();
        for (String palavra : Texto.normalizarNome(nome).split("[^A-Z0-9]+")) {
            if (palavra.length() > 2) {
                palavras.add(palavra);
            }
        }
        return palavras;
    }

    /** As casas que publicam o CNPJ, para a página dizer o que está coberto. */
    private static ArrayNode casas(Map<String, DaFonte> fontes, Catalogo catalogo) {
        List<ObjectNode> casas = new ArrayList<>();
        fontes.forEach((fonteId, fonte) -> {
            Catalogo.Item item = catalogo.item(fonteId);
            if (item == null) {
                throw new IllegalStateException("fonte " + fonteId + " fora de contrib/fontes.yaml");
            }
            casas.add(Json.SAIDA.createObjectNode().put("fonte_id", fonteId).put("nome", item.orgao()).put("esfera", item.esfera())
                    .put("ente", item.ente()).put("inicio", fonte.inicio).put("registros", fonte.registros)
                    .put("capturado_em", fonte.capturadoEm));
        });
        casas.sort(Comparator.comparing((ObjectNode c) -> ORDEM_DAS_ESFERAS.indexOf(Json.texto(c, "esfera")))
                .thenComparing(c -> Texto.normalizarNome(Json.texto(c, "nome"))));
        ArrayNode lista = Json.SAIDA.createArrayNode();
        casas.forEach(lista::add);
        return lista;
    }
}
