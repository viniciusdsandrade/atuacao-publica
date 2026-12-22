package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
import etl.Json;
import etl.Ligacao;
import etl.Registros;
import etl.Registros.Autoria;
import etl.Registros.DadosDaVotacao;
import etl.Registros.FonteUsada;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.Materia;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Pessoa;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Texto;

/**
 * Adaptador da Assembleia Legislativa do Estado do Paraná (ALEP) (ADR-0016).
 * Coleta os 54 deputados estaduais em exercício na 20ª legislatura (2023–2027),
 * dados biográficos individuais e composição de comissões permanentes e temporárias.
 */
public final class Alep implements Fonte {

    public static final String FONTE_DEPUTADOS = "alep-deputados";
    public static final String FONTE_DETALHES = "alep-deputados-detalhes";
    public static final String FONTE_COMISSOES = "alep-comissoes";
    public static final String FONTE_PORTAL = "alep-portal";

    public static final String SITE = "https://www.assembleia.pr.leg.br";
    public static final String UF = "PR";
    public static final String FONTE_PROPOSICOES = "alep-proposicoes";
    /** API documentada da ALEP. O HTTPS do host tem certificado autoassinado; a URL documentada é HTTP. */
    public static final String API_PROPOSICOES = "http://webservices.assembleia.pr.leg.br/api/public/proposicao/filtrar";
    /** Uma proposição, pelo código. A lista só aceita POST, e este endereço abre no navegador: é o que cada registro cita. */
    public static final String API_PROPOSICAO = "http://webservices.assembleia.pr.leg.br/api/public/proposicao/";
    public static final String FONTE_VOTACOES = "alep-votacoes";
    public static final String API_VOTACOES = "https://transparencia.assembleia.pr.leg.br/api/votacoes";
    /** Primeiro ano das proposições: a 20ª legislatura começa em 2023. */
    static final int PRIMEIRO_ANO_PROPOSICOES = 2023;
    /** Nome da autoria que difere do nome e do slug do perfil; cada um corresponde a um único deputado da lista da ALEP. */
    static final Map<String, String> APELIDOS_DE_AUTORIA = Map.of(
            "ARILSON CHIORATO", "arilson-maroldi-chiorato",
            "BAZANA", "pedro-paulo-bazana");

    public static final LocalDate INICIO_LEG_20 = LocalDate.of(2023, 2, 1);
    public static final LocalDate FIM_LEG_20 = LocalDate.of(2027, 1, 31);
    public static final int LEGISLATURA_20 = 20;

    public static final LocalDate INICIO_LEG_19 = LocalDate.of(2019, 2, 1);
    public static final LocalDate FIM_LEG_19 = LocalDate.of(2023, 1, 31);
    public static final int LEGISLATURA_19 = 19;

    private static final Pattern CARD_PATTERN = Pattern.compile(
            "href=[\"']https://www\\.assembleia\\.pr\\.leg\\.br/deputados/perfil/([a-z0-9-]+)[\"'].*?" +
                    "<img\\s+src=[\"'](https://storage2\\.assembleia\\.pr\\.leg\\.br/[^\"]+)[\"'].*?" +
                    "<h3[^>]*>\\s*([^<]+)\\s*</h3>.*?" +
                    "<p[^>]*class=[\"'][^\"]*italic[^\"]*[\"']>\\s*([^<]+)\\s*</p>",
            Pattern.DOTALL);

    private static final Pattern BOTAO_TITULO_PATTERN = Pattern.compile("<span[^>]*>\\s*([^<]+)\\s*</span>");
    private static final Pattern LINK_MEMBRO_PATTERN = Pattern.compile(
            "href=[\"']https://www\\.assembleia\\.pr\\.leg\\.br/deputados/perfil/([a-z0-9-]+)[\"'](.*?)(?=href=[\"']https://www\\.assembleia\\.pr\\.leg\\.br/deputados/perfil/|</a>|$)",
            Pattern.DOTALL);
    private static final Pattern PAPEL_BADGE_PATTERN = Pattern.compile("rounded-t-lg\\s+bg-[a-z0-9-]+\">\\s*([^<]+)\\s*</p>");
    private static final Pattern PAPEL_DD14_PATTERN = Pattern.compile("class=[\"'][^\"]*dd-14[^\"]*[\"'][^>]*>\\s*([^<]+)\\s*</p>");

    private static final Set<String> PREPOSICOES = Set.of("de", "da", "do", "das", "dos", "e");

    @Override
    public String nome() {
        return "alep";
    }

    public record DeputadoBruto(String slug, String nome, String partido, String fotoUrl) {
    }

    private static HistoricoDeputados.Snapshot paraSnapshot(DeputadoBruto d) {
        return HistoricoDeputados.Snapshot.de(d.slug(), d.nome(), d.partido(), d.fotoUrl(), null, null);
    }

    private Prov provConheca(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alep", "deputados/conheca.html");
        return arq != null ? Prov.de(FONTE_DEPUTADOS, SITE + "/deputados/conheca", arq) : null;
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        HistoricoDeputados.registrar(ctx, nome(), extrairDeputados(ctx), provConheca(ctx), Alep::paraSnapshot);
        // Baixa a página principal com a listagem de todos os deputados
        coleta.obter(SITE + "/deputados/conheca", "deputados/conheca.html", "text/html", HistoricoDeputados.politicaDaLista(ctx, nome()));

        // Consolida o histórico e baixa os perfis individuais (apenas se ausentes para ex-deputados)
        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, coleta, nome(), extrairDeputados(ctx), provConheca(ctx), Alep::paraSnapshot);
        for (HistoricoDeputados.Entrada ent : entradas) {
            coleta.obterOuVazio(SITE + "/deputados/perfil/" + ent.id(),
                    "perfil/" + ent.id() + ".html", "text/html",
                    ent.emExercicio() ? Politica.SEMANAL : Politica.SE_AUSENTE);
        }

        // Baixa a página de comissões permanentes e temporárias
        coleta.obterOuVazio(SITE + "/atividade-parlamentar/comissoes-permanentes-e-temporarias",
                "comissoes.html", "text/html", Politica.SEMANAL);

        // Proposições: a API só aceita o filtro no corpo (POST). Um ano por consulta, sem limite prático de registros.
        for (int ano = PRIMEIRO_ANO_PROPOSICOES; ano <= ctx.hoje().getYear(); ano++) {
            coleta.obterPostSemPerder(API_PROPOSICOES, "{\"ano\":" + ano + ",\"numeroMaximoRegistro\":50000}",
                    "proposicoes/" + ano + ".json", "application/json", Politica.porAnoSemanal(ano, ctx.hoje()), Coleta.semItens("lista"));
        }

        // Votações nominais: as sessões de cada mês, o arquivo de dados abertos de cada sessão e o ZIP com um XLSX por
        // item votado. A API exige Accept JSON. Sessão sem arquivo responde 404 e guarda cópia vazia, sem contar falha.
        for (int ano = PRIMEIRO_ANO_PROPOSICOES; ano <= ctx.hoje().getYear(); ano++) {
            Politica politica = Politica.porAnoSemanal(ano, ctx.hoje());
            int ultimoMes = ano == ctx.hoje().getYear() ? ctx.hoje().getMonthValue() : 12;
            for (int mes = 1; mes <= ultimoMes; mes++) {
                Coleta.Arquivo sessoes = coleta.obterOpcional(API_VOTACOES + "/sessoes?ano=" + ano + "&mes=" + mes,
                        String.format(Locale.ROOT, "votacoes/sessoes-%d-%02d.json", ano, mes), "application/json", politica);
                List<String> falhas = Camara.paraCadaDeputado(idsDeSessao(ctx, sessoes), id -> {
                    Coleta.Arquivo dados = coleta.obterOuVazio(API_VOTACOES + "/dados-abertos?sessao=" + id,
                            "votacoes/sessoes/" + id + ".json", "application/json", politica);
                    String zip = urlDoZip(ctx, dados);
                    if (zip != null) {
                        coleta.obterOuVazio(zip, "votacoes/zip/" + id + ".zip", "application/zip", Politica.SE_AUSENTE);
                    }
                });
                for (String falha : falhas) {
                    coleta.falhaParcial("votacoes", falha);
                }
            }
        }
    }

    /** Ids das sessões do mês; o mês sem sessão vem como lista vazia. */
    private static List<String> idsDeSessao(Contexto ctx, Coleta.Arquivo sessoes) {
        List<String> ids = new ArrayList<>();
        if (sessoes == null || sessoes.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, sessoes))) {
            return ids;
        }
        JsonNode lista = Json.ler(Coleta.caminho(ctx, sessoes));
        if (lista.isObject()) {
            for (var sessao : lista.properties()) {
                ids.add(sessao.getKey());
            }
        }
        return ids;
    }

    /** Endereço do ZIP de dados abertos da sessão, ou null sem arquivo. */
    private static String urlDoZip(Contexto ctx, Coleta.Arquivo dados) {
        if (dados == null || dados.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, dados))) {
            return null;
        }
        String url = Json.texto(Json.ler(Coleta.caminho(ctx, dados)), "arquivo");
        return url != null && url.endsWith(".zip") ? url : null;
    }

    /** Voto lido de um XLSX de item votado: o parlamentar vem pelo nome civil. */
    public record VotoNoItem(String nomeCivil, String partido, String voto) {
    }

    /** Item votado: cabeçalho do XLSX e os votos nominais. */
    public record ItemVotado(String proposicao, String autores, String ementa, String resultado, LocalDate data, boolean nominal,
                             List<VotoNoItem> votos) {
    }

    /**
     * Lê o XLSX de um item: pares de rótulo e valor nas colunas A e B até a linha "PARLAMENTAR", e depois uma linha por
     * parlamentar, com nome civil, partido e voto ("SIM", "NÃO", "ABSTENÇÃO" ou "NÃO VOTOU").
     */
    public static ItemVotado itemVotado(List<Map<String, String>> linhas) {
        Map<String, String> cabecalho = new HashMap<>();
        String proposicao = null;
        List<VotoNoItem> votos = new ArrayList<>();
        boolean tabela = false;
        for (Map<String, String> linha : linhas) {
            String a = linha.getOrDefault("A", "");
            if (!tabela) {
                if (Texto.normalizarNome(a).equals("PARLAMENTAR")) {
                    tabela = true;
                } else if (Texto.normalizarNome(a).startsWith("ITEM")) {
                    proposicao = linha.get("B");
                } else if (!a.isEmpty()) {
                    cabecalho.put(Texto.normalizarNome(a).replace(":", "").strip(), linha.get("B"));
                }
                continue;
            }
            String voto = linha.get("C");
            if (!a.isEmpty() && voto != null) {
                votos.add(new VotoNoItem(Texto.normalizarNome(a), linha.get("B"), voto.strip()));
            }
        }
        String data = cabecalho.get("DATA");
        LocalDate dia = null;
        if (data != null && data.length() >= 10) {
            try {
                dia = LocalDate.parse(data.substring(0, 10), java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            } catch (java.time.format.DateTimeParseException ignorada) {
                // sem data legível, o item fica fora
            }
        }
        String tipo = cabecalho.getOrDefault("TIPO VOTACAO", "");
        return new ItemVotado(proposicao, cabecalho.get("AUTORES"), cabecalho.get("EMENTA"), cabecalho.get("RESULTADO DA VOTACAO"), dia,
                Texto.normalizarNome(tipo).equals("NOMINAL"), votos);
    }

    /** Voto como o site mostra: "Sim", "Não", "Abstenção", ou o texto da fonte para os demais. */
    static String votoLegivel(String voto) {
        return switch (Texto.normalizarNome(voto)) {
            case "SIM" -> "Sim";
            case "NAO" -> "Não";
            case "ABSTENCAO" -> "Abstenção";
            case "NAO VOTOU" -> "Não votou";
            default -> voto;
        };
    }

    /** Chave do arquivo de votos de um parlamentar pelo nome civil (normalizado, só letras e hífen). */
    public static String arquivoDeVotos(String nomeCivil) {
        return Texto.normalizarNome(nomeCivil).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    /**
     * Votos de todos os parlamentares, agrupados pelo nome civil, gravados em alep/votos/{nome}.json com votos,
     * participação por ano e fontes. O Vinculo liga cada arquivo ao perfil pelo nome civil da candidatura no TSE.
     */
    private static void gravarVotosPorNomeCivil(Contexto ctx, Map<String, String> slugPorChave) throws Exception {
        Map<String, Votada> materias = materiasPorNome(ctx, slugPorChave);
        Map<String, DadosDaVotacao> dados = new LinkedHashMap<>();
        Path pastaZip = ctx.raw().resolve("alep/votacoes/zip");
        if (!Files.isDirectory(pastaZip)) {
            return;
        }
        Pattern codigoDoItem = Pattern.compile("ITEM-\\d+-(\\d+)");
        Map<String, List<Registros.Voto>> votos = new HashMap<>();
        Map<String, Map<Integer, int[]>> contagem = new HashMap<>();
        Map<String, Map<Integer, Map<String, Integer>>> porTipo = new HashMap<>();
        int itens = 0;
        List<String> sessoes;
        try (var lista = Files.list(pastaZip)) {
            sessoes = lista.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".zip.meta.json"))
                    .map(n -> n.replace(".zip.meta.json", "")).sorted().toList();
        }
        for (String sessao : sessoes) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alep", "votacoes/zip/" + sessao + ".zip");
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            Prov prov = Prov.de(FONTE_VOTACOES, arq.url(), arq);
            Path caminho = Coleta.caminho(ctx, arq);
            byte[] bytes;
            if (caminho.getFileName().toString().endsWith(".gz")) {
                try (var entrada = new java.util.zip.GZIPInputStream(Files.newInputStream(caminho))) {
                    bytes = entrada.readAllBytes();
                }
            } else {
                bytes = Files.readAllBytes(caminho);
            }
            try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
                java.util.zip.ZipEntry entrada;
                while ((entrada = zip.getNextEntry()) != null) {
                    if (!entrada.getName().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
                        continue;
                    }
                    ItemVotado item = itemVotado(etl.Planilha.linhas(zip.readAllBytes()));
                    if (!item.nominal() || item.data() == null || item.votos().isEmpty()) {
                        continue;
                    }
                    itens++;
                    Matcher codigo = codigoDoItem.matcher(entrada.getName());
                    String id = sessao + "-" + (codigo.find() ? codigo.group(1) : Integer.toHexString(entrada.getName().hashCode()));
                    Votada votada = item.proposicao() == null ? null : materias.get(item.proposicao().strip());
                    Autoria autoria = votada != null && votada.autoria() != null ? votada.autoria() : autoria(item.autores(), slugPorChave, prov);
                    if (autoria != null || votada != null) {
                        dados.put(id, new DadosDaVotacao(id, votada == null ? null : votada.materia(), autoria));
                    }
                    for (VotoNoItem v : item.votos()) {
                        String texto = votoLegivel(v.voto());
                        votos.computeIfAbsent(v.nomeCivil(), k -> new ArrayList<>()).add(new Registros.Voto(id, item.data().toString(),
                                "PLEN", item.proposicao(), item.ementa(), texto, v.partido(), null, null, null, prov));
                        int[] n = contagem.computeIfAbsent(v.nomeCivil(), k -> new HashMap<>()).computeIfAbsent(item.data().getYear(),
                                k -> new int[2]);
                        n[0]++;
                        if (!texto.equals("Não votou")) {
                            n[1]++;
                        }
                        porTipo.computeIfAbsent(v.nomeCivil(), k -> new HashMap<>()).computeIfAbsent(item.data().getYear(),
                                k -> new java.util.TreeMap<>()).merge(texto, 1, Integer::sum);
                    }
                }
            } catch (java.io.IOException e) {
                System.err.println("alep: ZIP de votação ilegível na sessão " + sessao + ": " + e.getMessage());
            }
        }
        Path pasta = ctx.normalizado().resolve("alep/votos");
        Files.createDirectories(pasta);
        for (var porNome : votos.entrySet()) {
            List<Registros.Participacao> participacao = new ArrayList<>();
            for (var ano : new java.util.TreeMap<>(contagem.get(porNome.getKey())).entrySet()) {
                int[] n = ano.getValue();
                Prov prov = porNome.getValue().getFirst().prov();
                participacao.add(new Registros.Participacao(String.valueOf(ano.getKey()), n[0], n[1], n[0] - n[1],
                        porTipo.get(porNome.getKey()).get(ano.getKey()), prov));
            }
            var blocos = Json.SAIDA.createObjectNode();
            blocos.set("votos", Json.SAIDA.valueToTree(porNome.getValue()));
            blocos.set("participacao_votacoes", Json.SAIDA.valueToTree(participacao));
            blocos.set("fontes", Json.SAIDA.valueToTree(Registros.fontesDosBlocos(blocos)));
            Json.gravar(pasta.resolve(arquivoDeVotos(porNome.getKey()) + ".json"), blocos);
        }
        Json.gravar(ctx.normalizado().resolve("alep/votacoes.json"), Json.SAIDA.valueToTree(dados.values()));
        System.out.println("alep: " + itens + " itens com votação nominal; votos de " + votos.size()
                + " parlamentares, a ligar ao perfil pelo nome civil do TSE");
    }

    /** O que a lista anual diz da matéria votada. */
    record Votada(Materia materia, Autoria autoria) {
    }

    /**
     * A matéria pelo nome que a planilha da votação lhe dá ("PROJETO DE LEI 243/2024"), nas listas anuais em cache (ADR-0167).
     * O nome que a fonte repete em duas proposições não identifica nenhuma. A emenda fica de fora: na planilha, o número ora é o
     * dela, ora o do projeto.
     */
    static Map<String, Votada> materiasPorNome(Contexto ctx, Map<String, String> slugPorChave) {
        Map<String, Votada> materias = new HashMap<>();
        Set<String> repetidas = new HashSet<>();
        for (int ano = PRIMEIRO_ANO_PROPOSICOES; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alep", "proposicoes/" + ano + ".json");
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            Prov prov = Prov.de(FONTE_PROPOSICOES, arq.url(), arq);
            for (JsonNode p : Json.ler(Coleta.caminho(ctx, arq)).path("lista")) {
                String tipo = Json.texto(p, "tipoProposicao");
                String codigo = Json.texto(p, "codigo");
                if (tipo == null || codigo == null || tipo.contains("EMENDA DE") || tipo.equals("EMENDA")) {
                    continue;
                }
                String nome = tipo + " " + Json.inteiro(p, "numero") + "/" + Json.inteiro(p, "ano");
                Prov daProposicao = daProposicao(codigo, prov);
                Materia materia = Materia.de(codigo, Json.texto(p, "ementa"), daProposicao);
                if (materia != null && materias.putIfAbsent(nome,
                        new Votada(materia, autoria(Json.texto(p, "autor"), slugPorChave, daProposicao))) != null) {
                    repetidas.add(nome);
                }
            }
        }
        repetidas.forEach(materias::remove);
        return materias;
    }

    private static Autoria autoria(String autores, Map<String, String> slugPorChave, Prov prov) {
        return AutoresNoTexto.autoria(AutoresNoTexto.nomes(autores), nome -> {
            String slug = slugPorChave.get(chaveDeAutoria(nome));
            return slug == null ? null : "alep:" + slug;
        }, prov);
    }

    /**
     * Chave de vínculo da autoria: sem "DEPUTADO" ou "DEPUTADA", sem acento e pontuação, com "DR" e "DRA" por extenso.
     * Serve para o nome da autoria, o nome do perfil e o slug.
     */
    static String chaveDeAutoria(String nome) {
        String texto = Texto.normalizarNome(nome.replace('-', ' ').replaceAll("[^\\p{L}\\s]", " "));
        texto = texto.replaceFirst("^DEPUTAD[OA] ", "");
        return texto.replaceAll("\\bDRA\\b", "DOUTORA").replaceAll("\\bDR\\b", "DOUTOR");
    }

    /**
     * Proposições de cada deputado na lista anual da API. A autoria é texto, com os autores separados por vírgula;
     * só os que casam com um deputado em exercício entram. A ordem na lista vira {@code ordem_assinatura}.
     */
    public static Map<String, List<Proposicao>> proposicoesDoAno(JsonNode resposta, Map<String, String> slugPorChave, Prov prov,
                                                                 Ligacao ligacao) {
        Map<String, List<Proposicao>> porSlug = new HashMap<>();
        for (JsonNode p : resposta.path("lista")) {
            String autoria = Json.texto(p, "autor");
            String tipo = Json.texto(p, "tipoProposicao");
            Integer numero = Json.inteiro(p, "numero");
            Integer ano = Json.inteiro(p, "ano");
            if (autoria == null || tipo == null || numero == null || ano == null) {
                continue;
            }
            String codigo = Json.texto(p, "codigo");
            Prov daProposicao = daProposicao(codigo, prov);
            String recebimento = Json.texto(p, "dataRecebimento");
            String data = recebimento == null || recebimento.length() < 10 ? null : recebimento.substring(0, 10);
            String[] autores = autoria.split(",");
            Set<String> jaContados = new HashSet<>();
            for (int i = 0; i < autores.length; i++) {
                String slug = ligacao.contar(data, slugPorChave.get(chaveDeAutoria(autores[i])));
                if (slug == null || !jaContados.add(slug)) {
                    continue;
                }
                porSlug.computeIfAbsent(slug, k -> new ArrayList<>()).add(new Proposicao(codigo, tipo, numero,
                        ano, tipo + " " + numero + "/" + ano, Json.texto(p, "ementa"), Json.texto(p, "status"), null,
                        data, i + 1, null,
                        null, daProposicao));
            }
        }
        return porSlug;
    }

    private static Prov daProposicao(String codigo, Prov daLista) {
        return codigo == null ? daLista : new Prov(daLista.fonteId(), API_PROPOSICAO + codigo, daLista.capturadoEm());
    }

    /** Slug do deputado pela chave do nome dele na autoria. */
    private static Map<String, String> slugPorChave(List<DeputadoBruto> deputados) {
        Map<String, String> slugPorChave = new HashMap<>();
        for (DeputadoBruto d : deputados) {
            slugPorChave.put(chaveDeAutoria(formatarNome(d.nome())), d.slug());
            slugPorChave.putIfAbsent(chaveDeAutoria(d.slug()), d.slug());
        }
        Set<String> slugs = new HashSet<>(slugPorChave.values());
        APELIDOS_DE_AUTORIA.forEach((apelido, slug) -> {
            if (slugs.contains(slug)) {
                slugPorChave.putIfAbsent(apelido, slug);
            }
        });
        return slugPorChave;
    }

    /** Proposições de cada deputado em exercício, pelas listas anuais em cache. {@code fontes} recebe as listas que as trouxeram. */
    private static Map<String, List<Proposicao>> proposicoesPorSlug(Contexto ctx, Map<String, String> slugPorChave,
                                                                    Map<String, Set<FonteUsada>> fontes) {
        Map<String, List<Proposicao>> porSlug = new HashMap<>();
        Ligacao ligacao = new Ligacao(FONTE_PROPOSICOES, "proposicoes");
        int total = 0;
        for (int ano = PRIMEIRO_ANO_PROPOSICOES; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alep", "proposicoes/" + ano + ".json");
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            for (var item : proposicoesDoAno(Json.ler(Coleta.caminho(ctx, arq)), slugPorChave,
                    Prov.de(FONTE_PROPOSICOES, arq.url(), arq), ligacao).entrySet()) {
                porSlug.computeIfAbsent(item.getKey(), k -> new ArrayList<>()).addAll(item.getValue());
                fontes.computeIfAbsent(item.getKey(), k -> new LinkedHashSet<>()).add(FonteUsada.de(FONTE_PROPOSICOES, arq));
                total += item.getValue().size();
            }
        }
        ligacao.gravar(ctx, "alep");
        System.out.println("alep: " + total + " autorias de proposições em " + porSlug.size() + " deputados");
        return porSlug;
    }

    @Override
    public void normalize(Contexto ctx) throws Exception {
        Coleta.Arquivo arqConheca = Coleta.metadados(ctx, "alep", "deputados/conheca.html");
        Prov provConheca = arqConheca != null ? Prov.de(FONTE_DEPUTADOS, SITE + "/deputados/conheca", arqConheca) : null;
        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, nome(), extrairDeputados(ctx), provConheca, Alep::paraSnapshot);
        if (entradas.isEmpty()) {
            System.out.println("alep: nenhum deputado identificado para normalização");
            return;
        }

        List<DeputadoBruto> deputados = new ArrayList<>(entradas.size());
        for (HistoricoDeputados.Entrada e : entradas) {
            deputados.add(new DeputadoBruto(e.id(), e.nome(), e.partido(), e.fotoUrl()));
        }

        Coleta.Arquivo arqComissoes = Coleta.metadados(ctx, "alep", "comissoes.html");
        Map<String, List<OrgaoOuFrente>> comissoesPorSlug = extrairComissoes(ctx, arqComissoes);

        List<Pessoa> pessoas = new ArrayList<>();
        Map<String, Acumulado> acumulados = new LinkedHashMap<>();
        Map<String, String> slugPorChave = slugPorChave(deputados);
        Map<String, Set<FonteUsada>> listasPorSlug = new HashMap<>();
        Map<String, List<Proposicao>> proposicoesPorSlug = proposicoesPorSlug(ctx, slugPorChave, listasPorSlug);

        for (HistoricoDeputados.Entrada ent : entradas) {
            String slug = ent.id();
            Acumulado ac = new Acumulado();
            acumulados.put(slug, ac);

            Coleta.Arquivo arqPerfil = Coleta.metadados(ctx, "alep", "perfil/" + slug + ".html");
            Prov provMandato = ent.provOu(provConheca);
            Prov provPerfil = arqPerfil != null && arqPerfil.bytes() > 0
                    ? Prov.de(FONTE_DETALHES, SITE + "/deputados/perfil/" + slug, arqPerfil)
                    : provMandato;

            String nomeFormatado = formatarNome(ent.nome());
            String fotoUrl = ent.fotoUrl();

            List<LinkOficial> links = provPerfil != null
                    ? List.of(new LinkOficial("Página na ALEP", SITE + "/deputados/perfil/" + slug, provPerfil))
                    : List.of();
            String situacao = ent.situacao("em exercício");

            pessoas.add(new Pessoa("alep", slug, nomeFormatado, "deputado_estadual", "estadual", UF, UF,
                    ent.partido(), fotoUrl, situacao, ent.emExercicio(), links));

            // Mandato da 20ª legislatura
            ac.mandatos.addAll(ent.mandatos(new Mandato("deputado_estadual", "estadual", UF, UF, INICIO_LEG_20, FIM_LEG_20,
                    situacao, ent.emExercicio() ? "Efetivo" : null, LEGISLATURA_20, 2022, null, provPerfil)));
            FonteUsada fonteMandato = provMandato != null
                    ? ent.fonteUsada(provMandato)
                    : FonteUsada.de(FONTE_DEPUTADOS, arqConheca);
            if (fonteMandato != null) {
                ac.fontes.computeIfAbsent("mandatos", k -> new ArrayList<>()).add(fonteMandato);
            }

            // Comissões
            List<OrgaoOuFrente> comissoes = comissoesPorSlug.getOrDefault(slug, List.of());
            if (!comissoes.isEmpty()) {
                ac.orgaos.addAll(comissoes);
                if (arqComissoes != null) {
                    ac.fontes.computeIfAbsent("orgaos_e_frentes", k -> new ArrayList<>())
                            .add(FonteUsada.de(FONTE_COMISSOES, arqComissoes));
                }
            }
        }

        // Ordenar pessoas por nome
        pessoas.sort(Comparator.comparing(Pessoa::nome));

        // Gravação
        Path saida = ctx.normalizado().resolve("alep");
        Path pastaBlocos = saida.resolve("blocos");
        Files.createDirectories(pastaBlocos);
        Json.gravar(saida.resolve("pessoas.json"), Json.SAIDA.valueToTree(pessoas));

        for (var e : acumulados.entrySet()) {
            String slug = e.getKey();
            Acumulado ac = e.getValue();
            var blocosNode = Json.SAIDA.createObjectNode();
            blocosNode.set("mandatos", Json.SAIDA.valueToTree(ac.mandatos));
            blocosNode.set("orgaos_e_frentes", Json.SAIDA.valueToTree(ac.orgaos));
            blocosNode.set("despesas", Json.SAIDA.createArrayNode());
            List<Proposicao> proposicoes = proposicoesPorSlug.getOrDefault(slug, List.of());
            blocosNode.set("proposicoes", Json.SAIDA.valueToTree(proposicoes));
            // As fontes das proposições são as listas anuais que trouxeram os registros.
            Map<String, List<FonteUsada>> fontes = new LinkedHashMap<>(ac.fontes);
            if (listasPorSlug.containsKey(slug)) {
                fontes.put("proposicoes", List.copyOf(listasPorSlug.get(slug)));
            }
            blocosNode.set("fontes", Json.SAIDA.valueToTree(fontes));
            Json.gravar(pastaBlocos.resolve(slug + ".json"), blocosNode);
        }

        gravarVotosPorNomeCivil(ctx, slugPorChave);
        System.out.println("alep: " + pessoas.size() + " deputados estaduais normalizados");
    }

    public static List<DeputadoBruto> extrairDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alep", "deputados/conheca.html");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return List.of();
        }
        try {
            String html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
            return extrairDeputadosDoHtml(html);
        } catch (Exception e) {
            System.err.println("alep: erro ao ler deputados/conheca.html: " + e.getMessage());
            return List.of();
        }
    }

    public static List<DeputadoBruto> extrairDeputadosDoHtml(String html) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        List<DeputadoBruto> lista = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        Matcher m = CARD_PATTERN.matcher(html);
        while (m.find()) {
            String slug = m.group(1).trim();
            if (vistos.add(slug)) {
                String fotoUrl = m.group(2).trim();
                String nome = Texto.semEntidades(m.group(3).trim());
                String partido = m.group(4).trim();
                lista.add(new DeputadoBruto(slug, nome, partido, fotoUrl));
            }
        }
        return lista;
    }

    public static Map<String, List<OrgaoOuFrente>> extrairComissoes(Contexto ctx, Coleta.Arquivo arqComissoes) {
        if (arqComissoes == null || !Files.exists(Coleta.caminho(ctx, arqComissoes))) {
            return Map.of();
        }
        try {
            String html = Texto.lerArquivo(Coleta.caminho(ctx, arqComissoes));
            return extrairComissoesDoHtml(html, arqComissoes);
        } catch (Exception e) {
            System.err.println("alep: erro ao ler comissoes.html: " + e.getMessage());
            return Map.of();
        }
    }

    public static Map<String, List<OrgaoOuFrente>> extrairComissoesDoHtml(String html, Coleta.Arquivo arq) {
        if (html == null || html.isBlank()) {
            return Map.of();
        }
        Map<String, List<OrgaoOuFrente>> mapa = new HashMap<>();
        Prov prov = Prov.de(FONTE_COMISSOES, SITE + "/atividade-parlamentar/comissoes-permanentes-e-temporarias", arq);

        String[] blocos = html.split("(?=<div class=[\"'][^\"']*border-gray-200|<button)");
        for (String bloco : blocos) {
            Matcher mTitulo = BOTAO_TITULO_PATTERN.matcher(bloco);
            if (!mTitulo.find()) {
                continue;
            }
            String nomeComissao = Texto.semEntidades(mTitulo.group(1).trim());
            Matcher mMembro = LINK_MEMBRO_PATTERN.matcher(bloco);
            while (mMembro.find()) {
                String slug = mMembro.group(1).trim();
                String corpo = mMembro.group(2);
                String papel = "Membro";
                Matcher mDd14 = PAPEL_DD14_PATTERN.matcher(corpo);
                if (mDd14.find()) {
                    papel = Texto.semEntidades(mDd14.group(1).trim());
                } else {
                    Matcher mBadge = PAPEL_BADGE_PATTERN.matcher(corpo);
                    if (mBadge.find()) {
                        papel = Texto.semEntidades(mBadge.group(1).trim());
                    }
                }
                var orgao = new OrgaoOuFrente("comissao", nomeComissao, null, papel, null, null, prov);
                mapa.computeIfAbsent(slug, k -> new ArrayList<>()).add(orgao);
            }
        }
        return mapa;
    }

    public static String formatarNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return nome;
        }
        String[] partes = nome.trim().toLowerCase(Locale.ROOT).split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < partes.length; i++) {
            String p = partes[i];
            if (p.isEmpty()) continue;
            if (i > 0 && PREPOSICOES.contains(p)) {
                sb.append(p);
            } else {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
            }
            if (i < partes.length - 1) {
                sb.append(" ");
            }
        }
        return sb.toString();
    }

    private static final class Acumulado {
        final List<Mandato> mandatos = new ArrayList<>();
        final List<OrgaoOuFrente> orgaos = new ArrayList<>();
        final Map<String, List<FonteUsada>> fontes = new LinkedHashMap<>();
    }
}
