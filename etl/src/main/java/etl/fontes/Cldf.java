package etl.fontes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Ligacao;
import etl.Registros;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Pessoa;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Texto;

/**
 * Câmara Legislativa do Distrito Federal (CLDF, ADR-0026).
 * Coleta os 24 deputados distritais em exercício na 9ª legislatura (2023–2027),
 * fotografias oficiais e comissões permanentes.
 */
public final class Cldf implements Fonte {

    public static final String FONTE_DEPUTADOS = "cldf-deputados";
    public static final String FONTE_DETALHES = "cldf-deputados-detalhes";
    public static final String FONTE_PORTAL = "cldf-portal";
    public static final String FONTE_PROPOSICOES = "cldf-proposicoes";

    public static final String API_PROPOSICOES = "https://ple.cl.df.gov.br/pleservico/api/public/proposicao/filter";
    /** Página da proposição no PLe, que carrega o item por /pleservico/api/public/proposicao/{id}/detalhe. */
    public static final String PAGINA_PROPOSICAO = "https://ple.cl.df.gov.br/#/proposicao/";
    static final int PRIMEIRO_ANO_PROPOSICOES = 2022;
    /** Maior página que a API entrega: pedido maior volta com 2.000 itens. */
    static final int TAMANHO_DA_PAGINA = 2000;
    private static final Pattern NUMERO_E_ANO = Pattern.compile("(\\d+)/(\\d{4})$");

    public static final String SITE = "https://www.cl.df.gov.br";
    /** Legislatura atual. O portal, refeito em novembro de 2026, redireciona para cá o endereço "deputados-2023-2026" (ADR-0104). */
    public static final String URL_DEPUTADOS = "https://www.cl.df.gov.br/deputados";
    public static final String URL_COMISSOES = "https://www.cl.df.gov.br/comissoes-permanentes";
    public static final String UF = "DF";

    public static final LocalDate INICIO_LEG_9 = LocalDate.of(2023, 1, 1);
    /** Último dia do período de exercício que o portal dá à 9ª legislatura. A posse seguinte é em 2027-01-06 (ADR-0070). */
    public static final LocalDate FIM_LEG_9 = LocalDate.of(2026, 12, 31);
    public static final int LEGISLATURA_9 = 9;

    /** Legislatura anterior, na busca por legislatura do portal refeito (ADR-0164). */
    public static final String URL_LEG_8 = "https://www.cl.df.gov.br/todos-os-deputados?legislatura=8";
    public static final LocalDate INICIO_LEG_8 = LocalDate.of(2019, 1, 1);
    public static final LocalDate FIM_LEG_8 = LocalDate.of(2022, 12, 31);
    public static final int LEGISLATURA_8 = 8;
    /**
     * Suplentes que a lista da 8ª legislatura mostra sem dizer o período de exercício. O TSE os traz como suplentes em 2018.
     * O mandato deles não sai: seria publicar como inteiro o que a fonte não data.
     */
    private static final Set<String> SUPLENTES_SEM_PERIODO = Set.of("kelly-bolsonaro", "pastor-daniel-de-castro", "tabanez");
    private static final Pattern PERIODO_DE_SUPLENTE = Pattern.compile("(\\d{2}/\\d{2}/\\d{4}) - (\\d{2}/\\d{2}/\\d{4})");
    private static final Pattern PERIODOS_DA_FICHA = Pattern.compile("<ul class=\"suplencia__periodos\">(.*?)</ul>", Pattern.DOTALL);

    private static final Pattern LEGISLATURA_DA_PAGINA = Pattern.compile("class=\"grid-legislatura__numero\"[^>]*>\\s*(\\d+)ª legislatura");
    private static final Pattern ITEM_DA_LISTA = Pattern.compile("<li class=\"grid-legislatura__item\">(.*?)</li>", Pattern.DOTALL);
    private static final Pattern LINK_DO_ITEM = Pattern.compile("class=\"grid-legislatura__link\" href=\"([^\"]+)\"");
    private static final Pattern FOTO_DO_ITEM = Pattern.compile("<img class=\"grid-legislatura__foto[^\"]*\" src=\"([^\"]+)\"");
    private static final Pattern NOME_DO_ITEM = Pattern.compile("class=\"grid-legislatura__nome\">([^<]+)<");
    private static final Pattern PARTIDO_DO_ITEM = Pattern.compile("class=\"grid-legislatura__partido\">([^<]*)<");

    /**
     * Endereço que a página da pessoa tinha no portal anterior, quando era outro. É o id do perfil, que não muda (ADR-0002).
     * O portal redireciona cada endereço antigo para o novo.
     */
    private static final Map<String, String> ENDERECO_ANTERIOR = Map.ofEntries(
            Map.entry("chico-vigilante", "chico-vigilante-2019-2022"),
            Map.entry("daniel-donizet", "daniel-donizet-2019-2022"),
            Map.entry("eduardo-pedrosa", "eduardo-pedrosa-2019-2022"),
            Map.entry("fabio-felix", "fabio-felix-2019-2022"),
            Map.entry("hermeto", "hermeto-2019-2022"),
            Map.entry("iolando", "iolando-2019-2022"),
            Map.entry("jaqueline-silva", "jaqueline-silva-2019-2022"),
            Map.entry("joao-cardoso", "joao-cardoso-2019-2022"),
            Map.entry("jorge-vianna", "jorge-vianna-2019-2022"),
            Map.entry("martins-machado", "martins-machado-2019-2022"),
            Map.entry("max-maciel", "max-maciel-2023-2026"),
            Map.entry("roberio-negreiros", "roberio-negreiros-2019-2022"),
            Map.entry("wellington-luiz", "wellington-luiz1"));

    /** Redes da própria pessoa. A página traz também as redes da Câmara Legislativa e os botões de compartilhar, fora desta lista. */
    private static final Pattern REDES_PATTERN = Pattern.compile("class=\"perfil-parlamentar__rede[^\"]*\" href=\"(https?://[^\"\\s]+)\"");

    @Override
    public String nome() {
        return "cldf";
    }

    public record DeputadoBruto(String slug, String nome, String partido, String fotoUrl, String href) {
    }

    private static HistoricoDeputados.Snapshot paraSnapshot(DeputadoBruto d) {
        return HistoricoDeputados.Snapshot.de(d.slug(), d.nome(), d.partido(), d.fotoUrl(), d.href(), null);
    }

    private Prov provDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "deputados.html");
        return arq != null ? Prov.de(FONTE_DEPUTADOS, URL_DEPUTADOS, arq) : null;
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        System.out.println("cldf: coleta iniciada");
        HistoricoDeputados.registrar(ctx, nome(), extrairDeputados(ctx), provDeputados(ctx), Cldf::paraSnapshot);
        coleta.obter(URL_DEPUTADOS, "deputados.html", "text/html", HistoricoDeputados.politicaDaLista(ctx, nome()));

        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, coleta, nome(), extrairDeputados(ctx), provDeputados(ctx), Cldf::paraSnapshot);
        for (HistoricoDeputados.Entrada e : entradas) {
            String href = e.extra() != null ? e.extra() : "/web/guest/" + e.id();
            String urlPerfil = href.startsWith("http") ? href : SITE + href;
            coleta.obterOuVazio(urlPerfil, "perfis/" + e.id() + ".html", "text/html",
                    e.emExercicio() ? Politica.SEMANAL : Politica.SE_AUSENTE);
        }

        // Legislatura encerrada: a lista e a ficha não mudam mais.
        coleta.obterOpcional(URL_LEG_8, "legislatura-8.html", "text/html", Politica.SE_AUSENTE);
        Map<String, DeputadoBruto> naOitava = daOitava(ctx);
        for (HistoricoDeputados.Entrada e : entradas) {
            DeputadoBruto d = naOitava.get(e.id());
            if (d != null) {
                coleta.obterOpcional(urlNaOitava(d), "perfis-8/" + e.id() + ".html", "text/html", Politica.SE_AUSENTE);
            }
        }

        coleta.obterOuVazio(URL_COMISSOES, "comissoes.html", "text/html", Politica.SEMANAL);

        // Proposições: o PLe só filtra por POST. O campo "last" vem sempre falso, e a página além do total responde 500:
        // o número de páginas sai do total da primeira. A ordem por id mantém as páginas estáveis entre coletas.
        for (int ano = PRIMEIRO_ANO_PROPOSICOES; ano <= ctx.hoje().getYear(); ano++) {
            Politica politica = Politica.porAnoSemanal(ano, ctx.hoje());
            Coleta.Arquivo primeira = coleta.obterPostSemPerder(urlDaPagina(0), corpoDoAno(ano), caminhoDaPagina(ano, 0),
                    "application/json", politica, Coleta.semItens("content"));
            if (primeira == null || !Files.exists(Coleta.caminho(ctx, primeira))) {
                continue;
            }
            int paginas = paginas(Json.ler(Coleta.caminho(ctx, primeira)).path("totalElements").asInt(0));
            for (int pagina = 1; pagina < paginas; pagina++) {
                coleta.obterPostSemPerder(urlDaPagina(pagina), corpoDoAno(ano), caminhoDaPagina(ano, pagina),
                        "application/json", politica, Coleta.semItens("content"));
            }
        }
    }

    /** Quem a lista da 8ª legislatura traz com o mandato inteiro, pelo id do perfil. */
    private static Map<String, DeputadoBruto> daOitava(Contexto ctx) {
        String lista = lerSeHouver(ctx, Coleta.metadados(ctx, "cldf", "legislatura-8.html"));
        Map<String, DeputadoBruto> porId = new HashMap<>();
        if (lista != null) {
            for (DeputadoBruto d : extrairDeputadosDeHtml(lista, LEGISLATURA_8)) {
                if (!SUPLENTES_SEM_PERIODO.contains(d.slug())) {
                    porId.put(d.slug(), d);
                }
            }
        }
        return porId;
    }

    private static String lerSeHouver(Contexto ctx, Coleta.Arquivo arq) {
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return null;
        }
        try {
            return Texto.lerArquivo(Coleta.caminho(ctx, arq));
        } catch (IOException e) {
            throw new UncheckedIOException("cldf: erro ao ler " + arq.caminho(), e);
        }
    }

    private static String urlNaOitava(DeputadoBruto d) {
        return d.href().startsWith("http") ? d.href() : SITE + d.href();
    }

    /** Mandato na 8ª legislatura. Sem a ficha daquela legislatura não dá para saber se houve suplente, e o mandato não sai. */
    private static Mandato mandatoNaOitava(Contexto ctx, DeputadoBruto d) {
        Coleta.Arquivo ficha = d == null ? null : Coleta.metadados(ctx, "cldf", "perfis-8/" + d.slug() + ".html");
        String html = lerSeHouver(ctx, ficha);
        String condicao = html == null ? null : condicaoNaOitava(html);
        return condicao == null ? null : new Mandato("deputado_distrital", "estadual", UF, UF, INICIO_LEG_8, FIM_LEG_8, "Encerrado", condicao,
                LEGISLATURA_8, 2018, "Deputado Distrital na 8ª Legislatura (2019–2022)", Prov.de(FONTE_DETALHES, urlNaOitava(d), ficha));
    }

    /** "Titular", com os períodos em que o suplente exerceu. A ficha do suplente não tem o histórico de substituição: null. */
    static String condicaoNaOitava(String html) {
        if (!html.contains("id=\"suplencia-titulo\"") || html.contains("Suplente do parlamentar:")) {
            return null;
        }
        List<String> periodos = new ArrayList<>();
        Matcher ficha = PERIODOS_DA_FICHA.matcher(html);
        while (ficha.find()) {
            Matcher periodo = PERIODO_DE_SUPLENTE.matcher(ficha.group(1));
            while (periodo.find()) {
                periodos.add("de " + periodo.group(1) + " a " + periodo.group(2));
            }
        }
        return periodos.isEmpty() ? "Titular" : "Titular; suplente em exercício " + String.join(" e ", periodos);
    }

    static String urlDaPagina(int pagina) {
        return API_PROPOSICOES + "?page=" + pagina + "&size=" + TAMANHO_DA_PAGINA + "&sort=id,asc";
    }

    private static String corpoDoAno(int ano) {
        return "{\"ano\":" + ano + "}";
    }

    private static String caminhoDaPagina(int ano, int pagina) {
        return "proposicoes/" + ano + "-" + pagina + ".json";
    }

    static int paginas(int total) {
        return (total + TAMANHO_DA_PAGINA - 1) / TAMANHO_DA_PAGINA;
    }

    @Override
    public void normalize(Contexto ctx) {
        Prov provDeputados = provDeputados(ctx);
        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, nome(), extrairDeputados(ctx), provDeputados, Cldf::paraSnapshot);
        if (entradas.isEmpty()) {
            System.out.println("cldf: nenhum deputado para normalizar");
            return;
        }

        Path pastaBlocos = ctx.normalizado().resolve("cldf/blocos");
        try {
            Files.createDirectories(pastaBlocos);
        } catch (Exception e) {
            throw new RuntimeException("cldf: erro ao criar pasta de blocos", e);
        }

        Map<String, List<OrgaoOuFrente>> comissoesPorNome = extrairComissoes(ctx);
        Set<String> chavesDosDeputados = new HashSet<>();
        for (HistoricoDeputados.Entrada e : entradas) {
            chavesDosDeputados.add(normalizarChaveNome(e.nome()));
        }
        Map<String, List<Proposicao>> proposicoesPorNome = proposicoesPorChave(ctx, chavesDosDeputados);

        Map<String, DeputadoBruto> naOitava = daOitava(ctx);
        List<Pessoa> pessoas = new ArrayList<>();

        for (HistoricoDeputados.Entrada ent : entradas) {
            String slug = ent.id();
            String id = slug;
            String nome = ent.nome();
            String partido = ent.partido();
            String fotoUrl = ent.fotoUrl();
            String href = ent.extra() != null ? ent.extra() : "/web/guest/" + slug;

            String urlPerfil = href.startsWith("http") ? href : SITE + href;
            Coleta.Arquivo arqPerfil = Coleta.metadados(ctx, nome(), "perfis/" + slug + ".html");
            Prov provMandato = ent.provOu(provDeputados);
            Prov provPerfil = arqPerfil != null ? Prov.de(FONTE_DETALHES, urlPerfil, arqPerfil) : provMandato;

            List<LinkOficial> links = new ArrayList<>();
            if (provPerfil != null) {
                links.add(new LinkOficial("Página na CLDF", urlPerfil, provPerfil));
            }

            if (arqPerfil != null && Files.exists(Coleta.caminho(ctx, arqPerfil))) {
                try {
                    String htmlPerfil = Texto.lerArquivo(Coleta.caminho(ctx, arqPerfil));

                    Matcher mRedes = REDES_PATTERN.matcher(htmlPerfil);
                    Set<String> redesVistas = new HashSet<>();
                    while (mRedes.find()) {
                        String urlRede = mRedes.group(1).trim();
                        if (redeValida(urlRede) && redesVistas.add(urlRede) && provPerfil != null) {
                            links.add(new LinkOficial("Rede social", urlRede, provPerfil));
                        }
                    }
                } catch (Exception e) {
                    System.err.println("cldf: aviso ao processar perfil de " + slug + ": " + e.getMessage());
                }
            }

            String situacao = ent.situacao("Em exercício");
            Pessoa pessoa = new Pessoa("cldf", id, nome, "deputado_distrital", "estadual", UF, UF,
                    partido, fotoUrl, situacao, ent.emExercicio(), links);
            pessoas.add(pessoa);

            List<Mandato> mandatos = new ArrayList<>();
            Mandato anterior = mandatoNaOitava(ctx, naOitava.get(id));
            if (anterior != null) {
                mandatos.add(anterior);
            }
            mandatos.addAll(ent.mandatos(new Mandato("deputado_distrital", "estadual", UF, UF,
                    INICIO_LEG_9, FIM_LEG_9, situacao, null, LEGISLATURA_9, 2022,
                    "Deputado Distrital na 9ª Legislatura (2023–2026)", provMandato)));

            String chaveNome = normalizarChaveNome(nome);
            List<OrgaoOuFrente> orgaos = comissoesPorNome.getOrDefault(chaveNome, List.of());

            var blocosNode = Json.SAIDA.createObjectNode();
            blocosNode.set("mandatos", Json.SAIDA.valueToTree(mandatos));
            blocosNode.set("orgaos_e_frentes", Json.SAIDA.valueToTree(orgaos));
            blocosNode.set("despesas", Json.SAIDA.createArrayNode());
            blocosNode.set("proposicoes", Json.SAIDA.valueToTree(proposicoesPorNome.getOrDefault(chaveNome, List.of())));
            blocosNode.set("fontes", Json.SAIDA.valueToTree(Registros.fontesDosBlocos(blocosNode)));

            try {
                Path arquivoBloco = pastaBlocos.resolve(id + ".json");
                Json.gravar(arquivoBloco, blocosNode);
            } catch (Exception e) {
                throw new RuntimeException("cldf: erro ao gravar bloco de " + id, e);
            }
        }

        pessoas.sort(Comparator.comparing(Pessoa::nome));
        try {
            Json.gravar(ctx.normalizado().resolve("cldf/pessoas.json"), Json.SAIDA.valueToTree(pessoas));
        } catch (Exception e) {
            throw new RuntimeException("cldf: erro ao gravar pessoas.json", e);
        }

        System.out.println("cldf: " + pessoas.size() + " deputados distritais normalizados");
    }

    public static List<DeputadoBruto> extrairDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "cldf", "deputados.html");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return List.of();
        }
        try {
            String html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
            LegislaturaSeguinte seguinte = LegislaturaSeguinte.da(ctx, UF, LEGISLATURA_9, FIM_LEG_9);
            Integer daPagina = legislaturaDaPagina(html);
            // Da posse em diante, vale também a lista da legislatura seguinte (ADR-0166).
            boolean daSeguinte = seguinte != null && seguinte.comecou(ctx.hoje()) && daPagina != null && daPagina == seguinte.numero();
            return extrairDeputadosDeHtml(html, daSeguinte ? seguinte.numero() : LEGISLATURA_9);
        } catch (Exception e) {
            System.err.println("cldf: erro ao extrair deputados: " + e.getMessage());
            return List.of();
        }
    }

    /** Quem está na lista da 9ª legislatura. A página de outra legislatura não diz quem exerce esta. */
    public static List<DeputadoBruto> extrairDeputadosDeHtml(String html) {
        return extrairDeputadosDeHtml(html, LEGISLATURA_9);
    }

    private static Integer legislaturaDaPagina(String html) {
        Matcher legislatura = LEGISLATURA_DA_PAGINA.matcher(html);
        return legislatura.find() ? Integer.valueOf(legislatura.group(1)) : null;
    }

    private static List<DeputadoBruto> extrairDeputadosDeHtml(String html, int esperada) {
        Integer daPagina = legislaturaDaPagina(html);
        if (daPagina == null || daPagina != esperada) {
            return List.of();
        }
        List<DeputadoBruto> lista = new ArrayList<>();
        Set<String> slugsVistos = new HashSet<>();
        Matcher item = ITEM_DA_LISTA.matcher(html);
        while (item.find()) {
            String href = primeiro(LINK_DO_ITEM, item.group(1));
            String nome = Texto.semEntidades(primeiro(NOME_DO_ITEM, item.group(1)));
            if (href == null || nome == null) {
                continue;
            }
            String endereco = href.replaceFirst("^(?:https?://[^/]+)?/+", "").replaceFirst("[?#].*$", "").replaceFirst("/+$", "");
            String slug = ENDERECO_ANTERIOR.getOrDefault(endereco, endereco);
            if (slug.isBlank() || !slugsVistos.add(slug)) {
                continue;
            }
            lista.add(new DeputadoBruto(slug, nome, normalizarPartido(Texto.semEntidades(primeiro(PARTIDO_DO_ITEM, item.group(1)))),
                    normalizarUrlFoto(primeiro(FOTO_DO_ITEM, item.group(1))), href));
        }
        lista.sort(Comparator.comparing(DeputadoBruto::slug));
        return lista;
    }

    private static String primeiro(Pattern padrao, String texto) {
        Matcher m = padrao.matcher(texto);
        return m.find() ? m.group(1) : null;
    }

    public static Map<String, List<OrgaoOuFrente>> extrairComissoes(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "cldf", "comissoes.html");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return Map.of();
        }
        try {
            Prov prov = Prov.de(FONTE_DETALHES, URL_COMISSOES, arq);
            String html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
            return extrairComissoesDeHtml(html, prov);
        } catch (Exception e) {
            System.err.println("cldf: erro ao extrair comissoes: " + e.getMessage());
            return Map.of();
        }
    }

    public static Map<String, List<OrgaoOuFrente>> extrairComissoesDeHtml(String html, Prov prov) {
        Map<String, List<OrgaoOuFrente>> mapa = new HashMap<>();

        Matcher mComissao = Pattern.compile("comissaoNome:\"([^\"]+)\",comissaoSigla:\"([^\"]+)\"").matcher(html);
        List<Integer> posicoes = new ArrayList<>();
        while (mComissao.find()) {
            posicoes.add(mComissao.start());
        }
        posicoes.add(html.length());

        Pattern pTitular = Pattern.compile("tipoMembro:\\{nome:\"([^\"]+)\"\\},autor:\\{[^}]*nome:\"([^\"]+)\"");
        Pattern pSuplente = Pattern.compile("autorSuplente:\\{[^}]*nome:\"([^\"]+)\"");

        for (int i = 0; i < posicoes.size() - 1; i++) {
            String trecho = html.substring(posicoes.get(i), posicoes.get(i + 1));
            Matcher mInfo = Pattern.compile("comissaoNome:\"([^\"]+)\",comissaoSigla:\"([^\"]+)\"").matcher(trecho);
            if (!mInfo.find()) {
                continue;
            }

            String nomeComissao = decodificarUnicode(mInfo.group(1));
            String siglaComissao = mInfo.group(2).trim();

            Matcher mTit = pTitular.matcher(trecho);
            while (mTit.find()) {
                String papel = mTit.group(1).trim();
                String nomeParlamentar = limparNomeDeputado(decodificarUnicode(mTit.group(2)));
                String chave = normalizarChaveNome(nomeParlamentar);

                mapa.computeIfAbsent(chave, k -> new ArrayList<>())
                        .add(new OrgaoOuFrente("comissao", nomeComissao, siglaComissao, papel, null, null, prov));
            }

            Matcher mSup = pSuplente.matcher(trecho);
            while (mSup.find()) {
                String nomeParlamentar = limparNomeDeputado(decodificarUnicode(mSup.group(1)));
                String chave = normalizarChaveNome(nomeParlamentar);

                mapa.computeIfAbsent(chave, k -> new ArrayList<>())
                        .add(new OrgaoOuFrente("comissao", nomeComissao, siglaComissao, "Suplente", null, null, prov));
            }
        }

        return mapa;
    }

    public static String normalizarUrlFoto(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String limpa = raw.replace("&amp;", "&").trim();
        if (limpa.startsWith("/")) {
            limpa = SITE + limpa;
        }
        limpa = limpa.replace(" ", "%20");
        if (limpa.matches("^https?://[^\\s]+$")) {
            return limpa;
        }
        return null;
    }

    public static String normalizarPartido(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String p = raw.trim();

        // Extrai sigla entre parênteses: "Partido dos Trabalhadores (PT)" -> "PT"
        Matcher m = Pattern.compile("\\(([^)]+)\\)").matcher(p);
        if (m.find()) {
            String sigla = m.group(1).trim().toUpperCase(Locale.ROOT);
            return switch (sigla) {
                case "PODEMOS", "PODE" -> "PODE";
                default -> sigla;
            };
        }

        String maiusc = p.toUpperCase(Locale.ROOT);
        return switch (maiusc) {
            case "REPUBLICANOS" -> "REPUBLICANOS";
            case "UNIÃO BRASIL", "UNIAO BRASIL", "UNIÃO", "UNIAO", "DEM" -> "UNIÃO";
            case "DEMOCRATA" -> "DEMOCRATA";
            case "PROGRESSISTAS", "PP" -> "PP";
            case "PODEMOS", "PODE" -> "PODE";
            case "NOVO" -> "NOVO";
            default -> p.replaceAll("\\s+", " ").trim();
        };
    }

    public static String limparNomeDeputado(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw.replaceAll("^(?:Deputado|Deputada)\\s+", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** Proposições de cada deputado em exercício, pela chave do nome, a partir das páginas em cache. */
    private static Map<String, List<Proposicao>> proposicoesPorChave(Contexto ctx, Set<String> chavesDosDeputados) {
        Map<String, List<Proposicao>> porChave = new HashMap<>();
        Ligacao ligacao = new Ligacao(FONTE_PROPOSICOES, "proposicoes");
        int total = 0;
        for (int ano = PRIMEIRO_ANO_PROPOSICOES; ano <= ctx.hoje().getYear(); ano++) {
            // O total da primeira página vale para o ano todo. Página de uma coleta anterior pode repetir item: o id decide.
            int paginas = 1;
            Set<String> vistos = new HashSet<>();
            for (int pagina = 0; pagina < paginas; pagina++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "cldf", caminhoDaPagina(ano, pagina));
                if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                JsonNode resposta = Json.ler(Coleta.caminho(ctx, arq));
                if (pagina == 0) {
                    paginas = paginas(resposta.path("totalElements").asInt(0));
                }
                for (var e : proposicoesDaPagina(resposta, chavesDosDeputados,
                        Prov.de(FONTE_PROPOSICOES, arq.url(), arq), ligacao).entrySet()) {
                    for (Proposicao p : e.getValue()) {
                        if (vistos.add(e.getKey() + "|" + p.idFonte())) {
                            porChave.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(p);
                            total++;
                        }
                    }
                }
            }
        }
        ligacao.gravar(ctx, "cldf");
        System.out.println("cldf: " + total + " autorias de proposições em " + porChave.size() + " deputados");
        return porChave;
    }

    /**
     * Proposições de uma página da API, pela chave do nome de cada autor. A autoria é texto, com os autores separados
     * por vírgula e às vezes repetidos; só entra quem é "Deputado" ou "Deputada" com nome de deputado em exercício.
     * A posição na autoria vira {@code ordem_assinatura}. A etapa da tramitação vira a situação, como a fonte escreve.
     */
    static Map<String, List<Proposicao>> proposicoesDaPagina(JsonNode resposta, Set<String> chavesDosDeputados, Prov prov,
                                                             Ligacao ligacao) {
        Map<String, List<Proposicao>> porChave = new HashMap<>();
        for (JsonNode p : resposta.path("content")) {
            String id = Json.texto(p, "id");
            String identificacao = Texto.vazioParaNulo(Json.texto(p, "siglaNumeroAno"));
            String autoria = Json.texto(p, "autoria");
            Matcher numeroEAno = identificacao == null ? null : NUMERO_E_ANO.matcher(identificacao);
            if (id == null || autoria == null || numeroEAno == null || !numeroEAno.find()) {
                continue;
            }
            String ementa = Texto.vazioParaNulo(Json.texto(p, "ementa"));
            List<String> temas = new ArrayList<>();
            for (String tema : (Json.texto(p, "temaNome") == null ? "" : Json.texto(p, "temaNome")).split("#")) {
                if (!tema.isBlank()) {
                    temas.add(tema.strip());
                }
            }
            String data = Json.texto(p, "dataLeitura");
            String[] autores = autoria.split(",");
            Set<String> jaContados = new HashSet<>();
            for (int i = 0; i < autores.length; i++) {
                String autor = autores[i].strip();
                if (!autor.matches("^Deputad[oa] .*")) {
                    continue;
                }
                String chave = normalizarChaveNome(autor);
                chave = ligacao.contar(data, chavesDosDeputados.contains(chave) ? chave : null);
                if (chave == null || !jaContados.add(chave)) {
                    continue;
                }
                porChave.computeIfAbsent(chave, k -> new ArrayList<>()).add(new Proposicao(id, Json.texto(p, "tipoProposicao"),
                        Integer.valueOf(numeroEAno.group(1)), Integer.valueOf(numeroEAno.group(2)), identificacao,
                        ementa == null ? null : Guarda.semCpf(ementa.replaceAll("\\s+", " ")), Json.texto(p, "etapa"),
                        temas.isEmpty() ? null : temas, data, i + 1, null,
                        PAGINA_PROPOSICAO + id + "/consultar", prov));
            }
        }
        return porChave;
    }

    public static String normalizarChaveNome(String nome) {
        if (nome == null) {
            return "";
        }
        return Texto.normalizarNome(nome.replaceAll("^(?:Deputado|Deputada)\\s+", ""))
                .toLowerCase(Locale.ROOT);
    }

    public static String decodificarUnicode(String input) {
        if (input == null) {
            return "";
        }
        Matcher m = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(input);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            int code = Integer.parseInt(m.group(1), 16);
            m.appendReplacement(sb, Matcher.quoteReplacement(Character.toString((char) code)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static boolean redeValida(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String u = url.toLowerCase(Locale.ROOT).replaceAll("/+$", "");
        return !u.endsWith("facebook.com")
                && !u.endsWith("instagram.com")
                && !u.endsWith("twitter.com")
                && !u.endsWith("x.com")
                && !u.endsWith("youtube.com")
                && !u.endsWith("facebook.com/cldfnoticias")
                && !u.contains("cl.df.gov.br");
    }
}
