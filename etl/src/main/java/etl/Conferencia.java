package etl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * Conferência por amostra (ADR-0136). Sorteia registros já publicados, pede de novo o registro oficial pela URL de origem e
 * compara os campos que a fonte também traz. O relatório vai para _meta/conferencia.json, e o alerta abre issue quando algum
 * registro diverge.
 */
public final class Conferencia {

    public static final String ARQUIVO = "conferencia.json";
    private static final int AMOSTRAS_PADRAO = 8;
    /** Perfis abertos, no máximo, para achar a amostra de um tipo. */
    private static final int TENTATIVAS = 200;
    private static final int LIMITE_DO_TEXTO = 200;

    public record Divergencia(String campo, String publicado, String fonte) {
    }

    public record Amostra(String tipo, String politicoId, String idRegistro, String urlOrigem, String resultado,
                          List<Divergencia> divergencias, String erro) {
    }

    public record Resumo(String tipo, int conferidas, int conferem, int divergem, int indisponiveis) {
    }

    public record Relatorio(Instant geradoEm, int amostrasPorTipo, List<Resumo> resumo, List<Amostra> amostras) {
    }

    /** Um tipo de registro que a fonte publica um a um, com a forma de pedir e de comparar. */
    record Tipo(String nome, String prefixoDoPerfil, String bloco, Pattern url, Function<Matcher, String> consulta,
                Comparador comparador) {
    }

    @FunctionalInterface
    interface Comparador {
        /** Campos que diferem. A resposta e o registro publicado vêm inteiros; o perfil dá o id externo quando preciso. */
        List<Divergencia> comparar(JsonNode publicado, JsonNode resposta, JsonNode perfil);
    }

    static final List<Tipo> TIPOS = List.of(
            new Tipo("camara-proposicao", "cam-", "proposicoes",
                    Pattern.compile("^https://dadosabertos\\.camara\\.leg\\.br/api/v2/proposicoes/(\\d+)$"),
                    m -> m.group(0),
                    (pub, resp, perfil) -> {
                        JsonNode d = resp.path("dados");
                        return diferencas(List.of(
                                campo("tipo", Json.texto(pub, "tipo"), Json.texto(d, "siglaTipo")),
                                campo("numero", Json.texto(pub, "numero"), Json.texto(d, "numero")),
                                campo("ano", Json.texto(pub, "ano"), Json.texto(d, "ano")),
                                campo("ementa", Json.texto(pub, "ementa"), Json.texto(d, "ementa"))));
                    }),
            new Tipo("camara-voto", "cam-", "votos",
                    Pattern.compile("^https://dadosabertos\\.camara\\.leg\\.br/api/v2/votacoes/([0-9-]+)$"),
                    m -> m.group(0) + "/votos",
                    (pub, resp, perfil) -> {
                        String deputado = Json.texto(perfil.path("ids_externos"), "camara");
                        String daFonte = null;
                        for (JsonNode v : resp.path("dados")) {
                            if (deputado != null && deputado.equals(Json.texto(v.path("deputado_"), "id"))) {
                                daFonte = Json.texto(v, "tipoVoto");
                            }
                        }
                        return diferencas(List.of(campo("voto", Json.texto(pub, "voto"), daFonte)));
                    }),
            new Tipo("senado-proposicao", "sen-", "proposicoes",
                    Pattern.compile("^https://legis\\.senado\\.leg\\.br/dadosabertos/processo/(\\d+)$"),
                    m -> m.group(0),
                    (pub, resp, perfil) -> diferencas(List.of(
                            campo("tipo", Json.texto(pub, "tipo"), Json.texto(resp, "sigla")),
                            campo("numero", Json.texto(pub, "numero"), Json.texto(resp, "numero")),
                            campo("ano", Json.texto(pub, "ano"), Json.texto(resp, "ano")),
                            campo("ementa", Json.texto(pub, "ementa"), Json.texto(resp.path("conteudo"), "ementa"))))),
            new Tipo("sapl-materia", "", "proposicoes",
                    Pattern.compile("^(https://[a-z0-9.]+)/materia/(\\d+)$"),
                    m -> m.group(1) + "/api/materia/materialegislativa/" + m.group(2) + "/?format=json",
                    (pub, resp, perfil) -> diferencas(List.of(
                            campo("numero", Json.texto(pub, "numero"), Json.texto(resp, "numero")),
                            campo("ano", Json.texto(pub, "ano"), Json.texto(resp, "ano")),
                            campo("ementa", Json.texto(pub, "ementa"), Json.texto(resp, "ementa"))))));

    private final Contexto ctx;
    private final int amostras;
    private final Random sorteio;

    public Conferencia(Contexto ctx, int amostras, long semente) {
        this.ctx = ctx;
        this.amostras = amostras;
        this.sorteio = new Random(semente);
    }

    /** Ponto de entrada do comando conferir. Nunca falha o job: o que não deu para conferir fica no relatório. */
    public static int executar(Contexto ctx) {
        int amostras = Integer.parseInt(System.getenv().getOrDefault("ETL_CONFERENCIA_AMOSTRAS", String.valueOf(AMOSTRAS_PADRAO)));
        Relatorio relatorio = new Conferencia(ctx, amostras, ctx.hoje().toEpochDay()).conferir();
        JsonNode arvore = Json.arvore(relatorio);
        List<String> erros = ctx.validador().validar("conferencia", arvore);
        if (!erros.isEmpty()) {
            System.err.println("conferir: relatório fora do schema, não gravado: " + erros);
            return 0;
        }
        Json.gravar(Meta.pasta(ctx).resolve(ARQUIVO), arvore, true);
        for (Resumo r : relatorio.resumo()) {
            System.out.println("conferir: " + r.tipo() + ": " + r.conferidas() + " conferida(s), " + r.conferem() + " igual(is), "
                    + r.divergem() + " com divergência, " + r.indisponiveis() + " sem resposta da fonte");
        }
        return 0;
    }

    Relatorio conferir() {
        List<String> perfis = perfis();
        List<Amostra> todas = new ArrayList<>();
        List<Resumo> resumo = new ArrayList<>();
        for (Tipo tipo : TIPOS) {
            List<Amostra> doTipo = new ArrayList<>();
            List<String> candidatos = new ArrayList<>(perfis.stream().filter(id -> id.startsWith(tipo.prefixoDoPerfil())).toList());
            Collections.shuffle(candidatos, sorteio);
            for (String id : candidatos.subList(0, Math.min(TENTATIVAS, candidatos.size()))) {
                if (doTipo.size() >= amostras) {
                    break;
                }
                Amostra a = amostraDoPerfil(tipo, id);
                if (a != null) {
                    doTipo.add(a);
                }
            }
            todas.addAll(doTipo);
            resumo.add(new Resumo(tipo.nome(), doTipo.size(), contar(doTipo, "confere"), contar(doTipo, "diverge"),
                    contar(doTipo, "indisponivel")));
        }
        return new Relatorio(ctx.agora(), amostras, resumo, todas);
    }

    /** Sorteia um arquivo anual do bloco e um registro dele com URL do tipo. Nulo se o perfil não tem nenhum. */
    private Amostra amostraDoPerfil(Tipo tipo, String id) {
        Path publicado = ctx.publicado();
        Path arquivoDoPerfil = publicado.resolve("politicos").resolve(id + ".json");
        if (!Files.exists(arquivoDoPerfil)) {
            return null;
        }
        JsonNode perfil = Json.ler(arquivoDoPerfil);
        List<JsonNode> arquivos = new ArrayList<>(Json.lista(perfil.path("blocos").path(tipo.bloco()).path("arquivos")));
        if (arquivos.isEmpty()) {
            return null;
        }
        JsonNode escolhido = arquivos.get(sorteio.nextInt(arquivos.size()));
        Path anual = publicado.resolve(Json.texto(escolhido, "caminho"));
        if (!Files.exists(anual)) {
            return null;
        }
        List<JsonNode> registros = new ArrayList<>();
        for (JsonNode r : Json.ler(anual).path("registros")) {
            String url = Json.texto(r, "url_origem");
            if (url != null && tipo.url().matcher(url).matches()) {
                registros.add(r);
            }
        }
        if (registros.isEmpty()) {
            return null;
        }
        JsonNode registro = registros.get(sorteio.nextInt(registros.size()));
        String urlOrigem = Json.texto(registro, "url_origem");
        Matcher m = tipo.url().matcher(urlOrigem);
        m.matches();
        String idRegistro = Objects.requireNonNullElse(Json.texto(registro, "id_fonte"), Json.texto(registro, "votacao_id"));
        try {
            Path temporario = Files.createTempFile(ctx.raw().getParent(), "conferencia-", ".json");
            try {
                // A resposta compactada vai para o mesmo nome com .gz (Http.baixar).
                Path resposta = ctx.http().baixar(tipo.consulta().apply(m), temporario, "application/json").arquivo();
                List<Divergencia> divergencias = tipo.comparador().comparar(registro, Json.ler(resposta), perfil);
                return new Amostra(tipo.nome(), id, idRegistro, urlOrigem, divergencias.isEmpty() ? "confere" : "diverge",
                        divergencias, null);
            } finally {
                Files.deleteIfExists(temporario);
                Files.deleteIfExists(temporario.resolveSibling(temporario.getFileName() + ".gz"));
            }
        } catch (IOException | RuntimeException e) {
            return new Amostra(tipo.nome(), id, idRegistro, urlOrigem, "indisponivel", List.of(), curto(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Amostra(tipo.nome(), id, idRegistro, urlOrigem, "indisponivel", List.of(), "interrompida");
        }
    }

    private List<String> perfis() {
        List<String> ids = new ArrayList<>();
        for (JsonNode p : Json.ler(ctx.publicado().resolve("index.json")).path("politicos")) {
            ids.add(Json.texto(p, "id"));
        }
        Collections.sort(ids);
        return ids;
    }

    private static int contar(List<Amostra> amostras, String resultado) {
        return (int) amostras.stream().filter(a -> a.resultado().equals(resultado)).count();
    }

    private static Divergencia campo(String nome, String publicado, String fonte) {
        return new Divergencia(nome, publicado, fonte);
    }

    /** Campos em que o publicado não é o texto da fonte, nem o texto da fonte sem CPF, telefone e e-mail (Guarda). */
    static List<Divergencia> diferencas(List<Divergencia> campos) {
        List<Divergencia> diferentes = new ArrayList<>();
        for (Divergencia c : campos) {
            String publicado = normalizar(c.publicado());
            String fonte = normalizar(c.fonte());
            String fonteLimpa = normalizar(Guarda.sanitizar(Texto.semEntidades(c.fonte())));
            if (!Objects.equals(publicado, fonte) && !Objects.equals(publicado, fonteLimpa)) {
                diferentes.add(new Divergencia(c.campo(), curto(Guarda.sanitizar(c.publicado())), curto(Guarda.sanitizar(c.fonte()))));
            }
        }
        return diferentes;
    }

    static String normalizar(String texto) {
        if (texto == null) {
            return null;
        }
        String n = Normalizer.normalize(texto, Normalizer.Form.NFC).replaceAll("\\s+", " ").strip();
        return n.isEmpty() ? null : n;
    }

    private static String curto(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= LIMITE_DO_TEXTO ? texto : texto.substring(0, LIMITE_DO_TEXTO) + "…";
    }
}
