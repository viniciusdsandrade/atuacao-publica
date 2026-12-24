package etl.fontes;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import etl.Catalogo;
import etl.Coleta;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Texto;
import tools.jackson.databind.JsonNode;

/** Registros manuais de contrib/{esfera}/{cargo}/{politico_id}/{tipo}.yaml e regras de contrib/mandatos.yaml. */
public final class Contrib implements Fonte {

    /** Registro manual pronto para publicar. */
    public record Registro(String politicoId, String esfera, String cargo, String tipo, String nivelFonte, JsonNode entrada) {
    }

    private static final Pattern CAMINHO = Pattern.compile(
            "^(federal|estadual|municipal)/(presidente|vice_presidente|governador|vice_governador|deputado_federal|senador|deputado_estadual|prefeito|vice_prefeito|vereador)/([a-z]{2,10}(?:-[0-9A-Za-z]{1,32}){1,6})/"
                    + "(posicionamento_declarado|agenda_oficial|link_oficial|mandato)\\.yaml$");

    /** Nível de fonte aceito por tipo de registro. T2 nunca entra direto: o registro aponta para a fonte T0. */
    private static final Map<String, Set<String>> NIVEIS = Map.of(
            "posicionamento_declarado", Set.of("T0", "T1"),
            "agenda_oficial", Set.of("T0"),
            "link_oficial", Set.of("T0", "T1"),
            "mandato", Set.of("T0"));

    /** Lista de palavras de juízo (normalizadas, sem acento). Gera só aviso: a revisão humana decide. */
    private static final List<String> JUIZO = List.of(
            "aberrante", "absurdo", "absurda", "abusivo", "abusiva", "admiravel", "arbitrario", "arbitraria",
            "brilhante", "calunioso", "caluniosa", "corrupto", "corrupta", "criminoso", "criminosa",
            "deploravel", "desastroso", "desastrosa", "desonesto", "desonesta", "desprezivel", "ditador", "ditadora",
            "escandalo", "escandaloso", "escandalosa", "esdruxulo", "esdruxula", "excelente", "exemplar",
            "falcatrua", "farsante", "fraudulento", "fraudulenta", "genial", "golpista",
            "heroico", "heroica", "hipocrita", "honesto", "honesta", "imoral", "impecavel",
            "inaceitavel", "inadmissivel", "incompetente", "incrivel", "indigno", "indigna", "injusto", "injusta",
            "irresponsavel", "ladrao", "lamentavel", "louvavel", "magnifico", "magnifica",
            "maravilhoso", "maravilhosa", "mediocre", "mentiroso", "mentirosa", "nefasto", "nefasta",
            "otimo", "otima", "patetico", "patetica", "perverso", "perversa", "pessimo", "pessima",
            "polemico", "polemica", "prepotente", "reprovavel", "ridiculo", "ridicula",
            "sabotador", "sabotadora", "terrivel", "traidor", "traidora", "vergonha", "vergonhoso", "vergonhosa",
            "vigarista");

    @Override
    public String nome() {
        return "contrib";
    }

    /** Resultado da conferência de uma URL de registro manual. */
    enum Resposta { OK, QUEBRADA, SEM_RESPOSTA }

    /** Host que deixou tantas URLs sem resposta não é mais consultado na execução. */
    private static final int LIMITE_SEM_RESPOSTA = 2;

    /**
     * Link quebrado é o que o servidor diz que não existe: 404 ou 410. Sem resposta, com 403 ou com erro do servidor,
     * a URL pode só recusar a rede do CI: vários portais oficiais não aceitam conexão de fora do país.
     */
    static Resposta classificar(int status) {
        if (status >= 200 && status < 400) {
            return Resposta.OK;
        }
        return status == 404 || status == 410 ? Resposta.QUEBRADA : Resposta.SEM_RESPOSTA;
    }

    /** Um endereço citado num registro manual. O mesmo endereço aparece em mais de um registro. */
    private record Link(String local, String campo, String url) {
    }

    /**
     * Confere se url_origem e snapshot_url de cada entrada respondem. Link quebrado derruba a conferência.
     * URL sem resposta vira aviso e conta em urls_sem_resposta.
     */
    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        List<Link> links = new ArrayList<>();
        for (Path arquivo : arquivos(ctx)) {
            for (JsonNode entrada : Json.lerYaml(arquivo)) {
                for (String campo : List.of("url_origem", "snapshot_url")) {
                    String url = Json.texto(entrada, campo);
                    if (url != null) {
                        links.add(new Link(relativo(ctx, arquivo), campo, url));
                    }
                }
            }
        }
        Map<String, Integer> statusPorUrl = conferir(ctx, coleta, links);

        List<String> quebradas = new ArrayList<>();
        List<String> semResposta = new ArrayList<>();
        int verificadas = 0;
        for (Link link : links) {
            Integer status = statusPorUrl.get(link.url());
            if (status == null) {
                continue;
            }
            verificadas++;
            switch (classificar(status)) {
                case QUEBRADA -> quebradas.add(link.local() + ": " + link.campo() + " respondeu " + status);
                case SEM_RESPOSTA -> semResposta.add(link.local() + ": " + link.campo() + " sem resposta de " + host(link.url())
                        + (status == 0 ? "" : " (HTTP " + status + ")"));
                case OK -> { }
            }
        }
        int porConferir = links.size() - verificadas;
        coleta.contar("urls_verificadas", verificadas);
        coleta.contar("urls_com_falha", quebradas.size());
        coleta.contar("urls_sem_resposta", semResposta.size());
        semResposta.forEach(f -> System.out.println("contrib: AVISO " + f));
        quebradas.forEach(f -> System.out.println("contrib: " + f));
        int responderam = verificadas - quebradas.size() - semResposta.size();
        System.out.println("contrib: " + responderam + " de " + verificadas + " URLs responderam; " + semResposta.size()
                + " sem resposta desta rede");
        if (!quebradas.isEmpty()) {
            throw new IllegalStateException(quebradas.size() + " URL(s) de contrib com link quebrado");
        }
        if (porConferir > 0) {
            throw new IllegalStateException("orçamento de tempo esgotado com " + porConferir + " URL(s) de contrib por conferir");
        }
        if (verificadas > 0 && responderam == 0) {
            throw new IllegalStateException("nenhuma das " + verificadas + " URL(s) de contrib respondeu");
        }
    }

    /**
     * Status de cada endereço distinto; fica de fora o que não coube no orçamento de tempo. Os portais são conferidos ao
     * mesmo tempo, com uma consulta por vez em cada um: o que não completa conexão gasta 30 s por URL e, numa fila só,
     * segurava todos os outros (ADR-0179).
     */
    private static Map<String, Integer> conferir(Contexto ctx, Coleta coleta, List<Link> links) throws Exception {
        Map<String, Set<String>> urlsPorHost = new LinkedHashMap<>();
        for (Link link : links) {
            urlsPorHost.computeIfAbsent(host(link.url()), h -> new LinkedHashSet<>()).add(link.url());
        }
        Map<String, Integer> statusPorUrl = new ConcurrentHashMap<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> portais = new ArrayList<>();
            for (Set<String> urls : urlsPorHost.values()) {
                portais.add(executor.submit(() -> {
                    conferirPortal(ctx, coleta, urls, statusPorUrl);
                    return null;
                }));
            }
            for (Future<?> portal : portais) {
                portal.get();
            }
        }
        return statusPorUrl;
    }

    private static void conferirPortal(Contexto ctx, Coleta coleta, Set<String> urls, Map<String, Integer> statusPorUrl)
            throws InterruptedException {
        int seguidasSemResposta = 0;
        for (String url : urls) {
            if (coleta.orcamentoExaurido()) {
                return;
            }
            int status = seguidasSemResposta >= LIMITE_SEM_RESPOSTA ? 0 : ctx.http().status(url);
            statusPorUrl.put(url, status);
            switch (classificar(status)) {
                case SEM_RESPOSTA -> seguidasSemResposta++;
                case OK -> seguidasSemResposta = 0;
                case QUEBRADA -> { }
            }
        }
    }

    private static String host(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? url : host;
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    /** Valida schema, allowlist, nível da fonte, domínio, dado pessoal e lint de juízo. */
    @Override
    public void normalize(Contexto ctx) throws IOException {
        Catalogo catalogo = Catalogo.carregar(ctx);
        List<String> erros = new ArrayList<>();
        List<Registro> registros = new ArrayList<>();

        JsonNode mandatos = Json.lerYaml(ctx.contrib().resolve("mandatos.yaml"));
        erros.addAll(prefixar("contrib/mandatos.yaml", ctx.validador().validar("mandatos", mandatos)));
        for (JsonNode regra : mandatos) {
            erros.addAll(prefixar("contrib/mandatos.yaml", regrasDeFonte(catalogo, regra, Set.of("T0"))));
        }

        for (Path arquivo : arquivos(ctx)) {
            String caminho = ctx.contrib().relativize(arquivo).toString().replace('\\', '/');
            var m = CAMINHO.matcher(caminho);
            if (!m.matches()) {
                erros.add("contrib/" + caminho + ": caminho fora do padrão {esfera}/{cargo}/{politico_id}/{tipo}.yaml");
                continue;
            }
            String tipo = m.group(4);
            JsonNode entradas = Json.lerYaml(arquivo);
            List<String> doArquivo = new ArrayList<>(ctx.validador().validar("contrib", entradas));
            if (doArquivo.isEmpty()) {
                for (JsonNode entrada : entradas) {
                    if (!tipo.equals(Json.texto(entrada, "tipo"))) {
                        doArquivo.add("tipo da entrada difere do nome do arquivo (" + tipo + ")");
                    }
                    doArquivo.addAll(regrasDeFonte(catalogo, entrada, NIVEIS.get(tipo)));
                    doArquivo.addAll(Guarda.violacoes(entrada));
                    if (Instant.parse(Json.texto(entrada, "capturado_em")).isAfter(ctx.agora())) {
                        doArquivo.add("capturado_em no futuro");
                    }
                    avisarJuizo("contrib/" + caminho, entrada);
                    String nivel = catalogo.item(Json.texto(entrada, "fonte_id")) == null ? null
                            : catalogo.item(Json.texto(entrada, "fonte_id")).nivelConfianca();
                    registros.add(new Registro(m.group(3), m.group(1), m.group(2), tipo, nivel, entrada));
                }
            }
            erros.addAll(prefixar("contrib/" + caminho, doArquivo));
        }

        if (!erros.isEmpty()) {
            erros.forEach(e -> System.out.println("contrib: ERRO " + e));
            throw new IllegalStateException(erros.size() + " erro(s) em contrib/");
        }
        Path saida = ctx.normalizado().resolve("contrib");
        Json.gravar(saida.resolve("registros.json"), registros);
        Json.gravar(saida.resolve("mandatos.json"), mandatos);
        System.out.println("contrib: " + registros.size() + " registro(s) manuais e " + mandatos.size() + " regra(s) de mandato válidos");
    }

    private static List<String> regrasDeFonte(Catalogo catalogo, JsonNode entrada, Set<String> niveis) {
        List<String> erros = new ArrayList<>();
        String fonteId = Json.texto(entrada, "fonte_id");
        Catalogo.Item fonte = catalogo.item(fonteId);
        if (fonte == null) {
            erros.add("fonte_id " + fonteId + " fora da allowlist (contrib/fontes.yaml)");
            return erros;
        }
        if (!niveis.contains(fonte.nivelConfianca())) {
            erros.add("fonte " + fonteId + " é " + fonte.nivelConfianca() + "; este tipo aceita " + niveis);
        }
        String url = Json.texto(entrada, "url_origem");
        if (url != null && !fonte.contem(url)) {
            erros.add("url_origem fora do domínio da fonte " + fonteId);
        }
        return erros;
    }

    private static void avisarJuizo(String arquivo, JsonNode entrada) {
        for (String campo : List.of("texto_oficial", "resumo_factual")) {
            for (String palavra : avisosDeJuizo(Json.texto(entrada, campo))) {
                System.out.println("contrib: AVISO " + arquivo + ": palavra de juízo \"" + palavra + "\" em " + campo
                        + " (confira se é texto literal da fonte)");
            }
        }
    }

    static List<String> avisosDeJuizo(String bruto) {
        String texto = Texto.normalizarNome(bruto);
        if (texto == null) {
            return List.of();
        }
        List<String> encontradas = new ArrayList<>();
        for (String palavra : JUIZO) {
            if (Pattern.compile("\\b" + palavra.toUpperCase() + "\\b").matcher(texto).find()) {
                encontradas.add(palavra);
            }
        }
        return encontradas;
    }

    private static List<String> prefixar(String arquivo, List<String> erros) {
        return erros.stream().map(e -> arquivo + ": " + e).toList();
    }

    private static String relativo(Contexto ctx, Path arquivo) {
        return "contrib/" + ctx.contrib().relativize(arquivo).toString().replace('\\', '/');
    }

    /** Arquivos de registro manual. fontes.yaml e mandatos.yaml, na raiz de contrib/, ficam de fora. */
    static List<Path> arquivos(Contexto ctx) throws IOException {
        try (Stream<Path> todos = Files.walk(ctx.contrib())) {
            return todos.filter(p -> p.toString().endsWith(".yaml"))
                    .filter(p -> !p.getParent().equals(ctx.contrib()))
                    .sorted()
                    .toList();
        }
    }
}
