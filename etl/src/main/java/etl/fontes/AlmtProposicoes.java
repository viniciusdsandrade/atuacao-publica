package etl.fontes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Guarda;
import etl.Json;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Texto;

/**
 * Proposições da ALMT na 20ª legislatura, pela pesquisa de proposições do portal (ADR-0085). A lista é HTML, dez por
 * página, por tipo e ano, em ordem de número. Cada item traz a ementa, a linha "Projeto de lei nº 2/2025 Dep. Eduardo
 * Botelho - Protocolo nº 3/2025" e o PDF do texto. A data de apresentação e a situação não saem na lista.
 */
final class AlmtProposicoes {

    static final String FONTE = "almt-proposicoes";
    static final String SITE = "https://www.al.mt.gov.br";
    static final int POR_PAGINA = 10;
    static final int MAX_PAGINAS = 500;
    static final int ANO_INICIAL = 2023;

    /** Tipo no formulário de pesquisa, com a sigla publicada. */
    record Tipo(String sigla, int codigo) {
    }

    static final List<Tipo> TIPOS = List.of(new Tipo("PEC", 11), new Tipo("PLC", 2), new Tipo("PL", 1), new Tipo("PDL", 3),
            new Tipo("PR", 4));

    private static final Pattern ITEM = Pattern.compile("(?s)<h3 class=\"fs-16\">(.*?)</h3>\\s*<div class=\"text-muted mb-2\">(.*?)</div>"
            + "(.*?)(?=<h3 class=\"fs-16\">|$)");
    private static final Pattern LINHA = Pattern.compile("^(.+?) nº (\\d+)/(\\d{4})\\s+(.*?)\\s+-\\s+Protocolo nº");
    private static final Pattern DOCUMENTO = Pattern.compile("collapse-group-(\\d+)");
    private static final Pattern PDF = Pattern.compile("href=\"(/storage/webdisco/[^\"]+\\.pdf)\"");

    private AlmtProposicoes() {
    }

    /** Item da lista, antes da ligação com os deputados. */
    record Item(String documento, String ementa, String tipo, int numero, int ano, String autores, String pdf) {
    }

    /** Formulário da pesquisa. Toda página de lista traz, também a de lista vazia. */
    private static final String FORMULARIO = "name=\"almt_form_proposicao_search_proposicao\"";
    /** Script do desafio do Cloudflare Turnstile. */
    private static final String DESAFIO = "challenges.cloudflare.com/turnstile";

    static Coleta.Conferencia conferenciaDaLista() {
        return conferencia(FORMULARIO);
    }

    static Coleta.Conferencia conferenciaDaTramitacao(String documento) {
        return conferencia("id=\"proposicao-tramitacoes-" + documento + "\"");
    }

    /**
     * O portal responde 200 com a página de um desafio no lugar da pedida (ADR-0124). Só vale a resposta com a marca da
     * página pedida: o formulário da pesquisa, na lista, e o quadro da proposição, na tramitação.
     */
    private static Coleta.Conferencia conferencia(String marca) {
        return baixado -> {
            String html = Texto.lerArquivo(baixado, StandardCharsets.UTF_8);
            if (!html.contains(marca)) {
                throw new IOException(html.contains(DESAFIO) ? "página de verificação de acesso no lugar da pedida"
                        : "página fora do formato");
            }
        };
    }

    /**
     * Reparo do cache (ADR-0124). De 2026-12-05 a 2026-12-10, a coleta guardou a página do desafio, sem compactação, como
     * cópia da página pedida. A cópia válida de antes, compactada, ficou ao lado, fora dos metadados. A página do desafio
     * sai do cache. A cópia válida volta a valer, e a data de captura dela é a data de modificação do arquivo.
     */
    static void repararCache(Contexto ctx) throws IOException {
        int retiradas = 0;
        int devolvidas = 0;
        for (String pasta : List.of("proposicoes", "tramitacoes")) {
            Path diretorio = ctx.raw().resolve("almt").resolve(pasta);
            if (!Files.isDirectory(diretorio)) {
                continue;
            }
            List<Path> paginas;
            try (Stream<Path> arquivos = Files.list(diretorio)) {
                paginas = arquivos.filter(a -> a.getFileName().toString().endsWith(".html")).sorted().toList();
            }
            for (Path pagina : paginas) {
                if (!Texto.lerArquivo(pagina, StandardCharsets.UTF_8).contains(DESAFIO)) {
                    continue;
                }
                String nome = pagina.getFileName().toString();
                Path meta = pagina.resolveSibling(nome + ".meta.json");
                Coleta.Arquivo emUso = Files.exists(meta) ? Json.ler(meta, Coleta.Arquivo.class) : null;
                if (emUso != null && Coleta.caminho(ctx, emUso).equals(pagina)) {
                    Path anterior = pagina.resolveSibling(nome + ".gz");
                    String documento = nome.substring(0, nome.length() - ".html".length());
                    Coleta.Conferencia conferencia = pasta.equals("proposicoes") ? conferenciaDaLista()
                            : conferenciaDaTramitacao(documento);
                    Instant capturadaEm = Files.exists(anterior) && passa(anterior, conferencia)
                            ? Files.getLastModifiedTime(anterior).toInstant().truncatedTo(ChronoUnit.SECONDS) : null;
                    // Só vale a data de antes da página do desafio: a mais nova é a de uma cópia do arquivo, e não a da captura.
                    if (capturadaEm != null && capturadaEm.isBefore(emUso.capturadoEm())) {
                        byte[] bytes = Files.readAllBytes(anterior);
                        Json.gravar(meta, new Coleta.Arquivo(emUso.url(), ctx.relativo(anterior), sha256(bytes), bytes.length,
                                capturadaEm), true);
                        devolvidas++;
                    } else {
                        Files.delete(meta);
                    }
                }
                Files.delete(pagina);
                retiradas++;
            }
        }
        if (retiradas > 0) {
            System.out.println("almt: reparo do cache (ADR-0124): " + retiradas + " página(s) do desafio retirada(s) e "
                    + devolvidas + " cópia(s) válida(s) devolvida(s)");
        }
    }

    private static boolean passa(Path copia, Coleta.Conferencia conferencia) {
        try {
            conferencia.conferir(copia);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static void coletar(Contexto ctx, Coleta coleta) throws Exception {
        coletar(ctx, coleta, SITE);
    }

    /** O endereço do portal é parâmetro para o teste com servidor local. */
    static void coletar(Contexto ctx, Coleta coleta, String site) throws Exception {
        repararCache(ctx);
        for (Tipo tipo : TIPOS) {
            for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear() && !coleta.orcamentoExaurido(); ano++) {
                // Em ordem de número, a lista do ano aberto cresce no fim: as páginas renovam juntas, uma vez por semana.
                Politica politica = Politica.porAnoSemanalEmLista(ano, ctx.hoje());
                for (int p = 1; p <= MAX_PAGINAS && !coleta.orcamentoExaurido(); p++) {
                    Coleta.Arquivo arq = coleta.obterConferido(url(site, tipo, ano, p), caminho(tipo, ano, p), "text/html",
                            politica, conferenciaDaLista());
                    if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))
                            || itens(Texto.lerArquivo(Coleta.caminho(ctx, arq))).size() < POR_PAGINA) {
                        break;
                    }
                }
            }
        }
        // O último andamento sai da tramitação de cada proposição (ADR-0088). Cada arquivo renova uma vez por semana, no seu
        // dia de rodízio. A tramitação sem cópia vem à frente, e depois a de cópia mais antiga (ADR-0121).
        List<String> ids = documentos(ctx);
        java.util.Collections.reverse(ids);
        for (String id : ordemDaTramitacao(ctx, ids)) {
            if (coleta.orcamentoExaurido()) {
                break;
            }
            coleta.obterConferido(site + "/proposicao/" + id + "/tramitacoes", caminhoDaTramitacao(id), "text/html",
                    Politica.SEMANAL, conferenciaDaTramitacao(id));
        }
    }

    /** Tramitação em cache, com o instante da captura. */
    private record Copia(String id, Instant capturadaEm) {
    }

    /**
     * Ordem de renovação das tramitações: primeiro as sem cópia, na ordem recebida (da proposição mais nova para a mais
     * velha); depois as em cache, da cópia mais antiga para a mais nova. Com a ordem fixa por proposição, o orçamento
     * acabava sempre antes das mesmas, e a cópia delas envelhecia sem limite (ADR-0121).
     */
    static List<String> ordemDaTramitacao(Contexto ctx, List<String> ids) {
        List<String> ordem = new ArrayList<>();
        List<Copia> copias = new ArrayList<>();
        for (String id : ids) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "almt", caminhoDaTramitacao(id));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                ordem.add(id);
            } else {
                copias.add(new Copia(id, arq.capturadoEm()));
            }
        }
        copias.sort(Comparator.comparing(Copia::capturadaEm));
        for (Copia copia : copias) {
            ordem.add(copia.id());
        }
        return ordem;
    }

    /** Ids dos documentos das listas em cache, do ano mais velho para o mais novo. */
    static List<String> documentos(Contexto ctx) throws Exception {
        List<String> ids = new ArrayList<>();
        for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
            for (Tipo tipo : TIPOS) {
                for (int p = 1; p <= MAX_PAGINAS; p++) {
                    Coleta.Arquivo arq = Coleta.metadados(ctx, "almt", caminho(tipo, ano, p));
                    if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                        break;
                    }
                    List<Item> itens = itens(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
                    itens.forEach(i -> ids.add(i.documento()));
                    if (itens.size() < POR_PAGINA) {
                        break;
                    }
                }
            }
        }
        return ids;
    }

    private static final Pattern ANDAMENTO = Pattern.compile("(?s)<div class=\"mb-1\">\\s*(\\d{2}/\\d{2}/\\d{4})\\s*-\\s*(.*?)</div>");

    /** Último andamento da tramitação ("Lei nº 12.809/2025 D.O. Estado..."), ou nulo sem a tramitação em cache. */
    static String ultimoAndamento(String html) {
        String ultimo = null;
        Matcher m = ANDAMENTO.matcher(html);
        while (m.find()) {
            String texto = Texto.semEntidades(m.group(2).replaceAll("(?s)<[^>]+>", " "));
            if (texto != null) {
                ultimo = texto;
            }
        }
        return ultimo;
    }

    private static String situacao(Contexto ctx, String documento) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "almt", caminhoDaTramitacao(documento));
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return null;
        }
        try {
            return ultimoAndamento(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
        } catch (Exception e) {
            return null;
        }
    }

    private static String caminhoDaTramitacao(String documento) {
        return "tramitacoes/" + documento + ".html";
    }

    static Map<String, List<Proposicao>> porDeputado(Contexto ctx, AutoriaPorNome autoria) {
        Map<String, List<Proposicao>> porDeputado = new LinkedHashMap<>();
        Set<String> vistas = new LinkedHashSet<>();
        Set<String> semPerfil = new LinkedHashSet<>();
        int autorias = 0;
        for (Tipo tipo : TIPOS) {
            for (int ano = ANO_INICIAL; ano <= ctx.hoje().getYear(); ano++) {
                for (int p = 1; p <= MAX_PAGINAS; p++) {
                    Coleta.Arquivo arq = Coleta.metadados(ctx, "almt", caminho(tipo, ano, p));
                    if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                        break;
                    }
                    List<Item> itens;
                    try {
                        itens = itens(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
                    } catch (Exception e) {
                        System.err.println("almt: erro ao ler " + caminho(tipo, ano, p) + ": " + e.getMessage());
                        break;
                    }
                    Prov prov = Prov.de(FONTE, arq.url(), arq);
                    for (Item item : itens) {
                        if (!vistas.add(item.documento())) {
                            continue;
                        }
                        List<String> autores = AlemaProposicoes.autores(grafiaDoPerfil(item.autores()), autoria);
                        for (int i = 0; i < autores.size(); i++) {
                            String id = autoria.id(autores.get(i));
                            if (id == null) {
                                semPerfil.add(autores.get(i));
                                continue;
                            }
                            porDeputado.computeIfAbsent(id, k -> new ArrayList<>()).add(new Proposicao(item.documento(), tipo.sigla(),
                                    item.numero(), item.ano(), tipo.sigla() + " " + item.numero() + "/" + item.ano(),
                                    item.ementa() == null ? null : Guarda.sanitizar(item.ementa()), situacao(ctx, item.documento()), null,
                                    null, i + 1, i == 0,
                                    item.pdf() == null ? SITE + "/proposicao/cpdoc/" + item.documento() + "/visualizar" : SITE + item.pdf(),
                                    prov));
                            autorias++;
                        }
                    }
                    if (itens.size() < POR_PAGINA) {
                        break;
                    }
                }
            }
        }
        porDeputado.values().forEach(l -> l.sort(Comparator.comparing((Proposicao p) -> p.ano() == null ? 0 : p.ano())
                .thenComparing(p -> p.numero() == null ? 0 : p.numero()).reversed()));
        System.out.println("almt: " + vistas.size() + " proposições e " + autorias + " autorias em " + porDeputado.size()
                + " deputados; " + semPerfil.size() + " nome(s) de autor sem perfil de deputado");
        return porDeputado;
    }

    /** A pesquisa escreve "Carlos Avalone"; o perfil, "Carlos Avallone". */
    private static final Map<String, String> GRAFIAS = Map.of("Dep. Carlos Avalone", "Dep. Carlos Avallone");

    static String grafiaDoPerfil(String autores) {
        return autores == null ? null : GRAFIAS.getOrDefault(autores.strip(), autores);
    }

    static List<Item> itens(String html) {
        List<Item> lista = new ArrayList<>();
        Matcher m = ITEM.matcher(html);
        while (m.find()) {
            String linha = Texto.semEntidades(m.group(2).replaceAll("(?s)<[^>]+>", " "));
            Matcher l = linha == null ? null : LINHA.matcher(linha);
            Matcher doc = DOCUMENTO.matcher(m.group(3));
            if (l == null || !l.find() || !doc.find()) {
                continue;
            }
            Matcher pdf = PDF.matcher(m.group(3));
            lista.add(new Item(doc.group(1), Texto.semEntidades(m.group(1).replaceAll("(?s)<[^>]+>", " ")), l.group(1),
                    Integer.parseInt(l.group(2)), Integer.parseInt(l.group(3)), l.group(4).strip(), pdf.find() ? pdf.group(1) : null));
        }
        return lista;
    }

    static String url(String site, Tipo tipo, int ano, int pagina) {
        return site + "/proposicao?almt_form_proposicao_search_proposicao%5BtipoPropositura%5D=" + tipo.codigo()
                + "&almt_form_proposicao_search_proposicao%5Bano%5D=" + ano + "&page=" + pagina;
    }

    private static String caminho(Tipo tipo, int ano, int pagina) {
        return "proposicoes/" + tipo.sigla() + "-" + ano + "-" + pagina + ".html";
    }
}
