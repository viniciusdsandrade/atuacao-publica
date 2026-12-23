package etl.fontes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Ligacao;
import etl.Planilha;
import etl.Registros;
import etl.Registros.Autoria;
import etl.Registros.DadosDaVotacao;
import etl.Registros.Despesa;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Participacao;
import etl.Registros.Pessoa;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Registros.Voto;
import etl.Texto;

/**
 * Adaptador da Assembleia Legislativa do Estado do Ceará (ALECE) (ADR-0020).
 * Coleta os deputados estaduais em exercício na 31ª legislatura (2023–2027),
 * dados de mandato, fotografias oficiais e links institucionais.
 */
public final class Alece implements Fonte {

    public static final String FONTE_DEPUTADOS = "alece-deputados";
    public static final String FONTE_DETALHES = "alece-deputados-detalhes";
    public static final String FONTE_PORTAL = "alece-portal";

    public static final String SITE = "https://www.al.ce.gov.br";
    public static final String UF = "CE";
    public static final String FONTE_DESPESAS = "alece-despesas";
    public static final String URL_DESPESAS = "https://transparencia.al.ce.gov.br/despesas/verba-desempenho-parlamentar/csv";
    /** A fonte não classifica a despesa: a descrição do empenho é texto livre. A categoria é o nome da verba. */
    public static final String CATEGORIA_DESPESAS = "Verba de desempenho parlamentar";
    public static final String FONTE_VOTACOES = "alece-votacoes";
    public static final String URL_VOTACOES = "https://transparencia.al.ce.gov.br/consultas-gerais/votacao-nominal";
    public static final String FONTE_PROPOSICOES = "alece-proposicoes";
    public static final String URL_PROPOSICOES = "https://www2.al.ce.gov.br/legislativo/proposicoes/numero.php";
    public static final List<String> TABELAS_PROPOSICOES = List.of(
            "projeto_lei", "projeto_indi", "projeto_decre", "projeto_compl", "projeto_emen", "projeto_reso");
    public static final List<String> OPCOES_PROPOSICOES = List.of("T", "D");
    /** Primeiro ano das despesas: a 31ª legislatura começa em 2023. */
    static final int PRIMEIRO_ANO_DESPESAS = 2023;

    public static final LocalDate INICIO_LEG_31 = LocalDate.of(2023, 2, 1);
    public static final LocalDate FIM_LEG_31 = LocalDate.of(2027, 1, 31);
    public static final int LEGISLATURA_31 = 31;

    private static final Pattern CARD_CONTAINER_PATTERN = Pattern.compile(
            "<div\\s+[^>]*class=\"deputado_card([^\"]*)\"[^>]*>");
    /** A página lista primeiro quem ocupa a cadeira, em exercício ou licenciado, e depois os suplentes em exercício. */
    private static final Pattern SUPLENTES_PATTERN = Pattern.compile("(?iu)<h\\d[^>]*>\\s*Suplentes\\s+em\\s+Exerc");

    private static final Pattern IMG_PATTERN = Pattern.compile("src=\"([^\"]+)\"");
    private static final Pattern SLUG_NOME_PATTERN = Pattern.compile(
            "href=\"https://www\\.al\\.ce\\.gov\\.br/deputados/([^\"]+)\">\\s*([^<]+)</a>");
    private static final Pattern PARTIDO_PATTERN = Pattern.compile(
            "class=\"deputado_card--partido[^\"]*\">\\s*([^<]+)\\s*</p>");

    private static final Pattern PAGINACAO_PROPOSICOES_PATTERN = Pattern.compile(
            "P(?:&aacute;|á)gina 1 de ([0-9]+):", Pattern.CASE_INSENSITIVE);

    /** Começo de cada proposição na listagem. Os campos dela vão até o começo da seguinte. */
    private static final Pattern INICIO_PROPOSICAO_PATTERN = Pattern.compile("N&ordm;\\s*do\\s*Proj\\.:", Pattern.CASE_INSENSITIVE);
    private static final Pattern CAMPO_NUMERO = campo("N&ordm;\\s*do\\s*Proj\\.");
    private static final Pattern CAMPO_AUTOR = campo("Autor");
    private static final Pattern CAMPO_ENTRADA = campo("Entrada");
    private static final Pattern CAMPO_EMENTA = campo("Ementa");
    private static final Pattern LINK_PATTERN = Pattern.compile("<a\\s+href=[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);

    /** "1/23", "277/2023" ou "237/24 24". Com "75/75" ou "572/256", o ano é erro de digitação e não vale. */
    private static final Pattern NUMERO_PATTERN = Pattern.compile("(\\d+)\\s*/\\s*(\\d{4}|\\d{2})(?!\\d).*");
    /** A fonte digita a data: "02.02.23", "05.11.2026", "04/02/25", "25..09.25", "02,02,24" ou "03.08.26.". */
    private static final Pattern DATA_ENTRADA_PATTERN = Pattern.compile(
            "(\\d{1,2})[./,]{1,2}(\\d{1,2})[./,]{1,2}(\\d{4}|\\d{2})\\.?");

    /** Rótulo no campo do autor, com os erros de digitação da fonte: "AUTORIA:", "COAUTORIA", "COATORIA:", "CUAUTORIA". */
    private static final Pattern ROTULO_AUTORIA_PATTERN = Pattern.compile(
            "(?iuU)\\b(?:CO|CU)?(?:AU|A|U)TOR(?:IAS?|ES|AS?)?\\b\\s*:?");
    private static final Pattern TITULO_AUTOR_PATTERN = Pattern.compile("(?iu)^(?:D[AO]S?\\s+)?(?:DEPUTAD[AO]S?|DEP\\.?)\\s+");

    private static final Pattern NOME_COMPLETO_PATTERN = Pattern.compile(
            "<span[^>]*>\\s*Nome Completo\\s*</span>\\s*<span[^>]*>([^<]+)</span>", Pattern.CASE_INSENSITIVE);

    public static final List<String> COMISSOES_SLUGS = List.of(
            "agropecuaria",
            "ciencia-tecnologia-e-educacao-superior",
            "constituicao-justica-e-redacao",
            "cultura-e-esportes",
            "defesa-do-consumidor",
            "defesa-e-direitos-da-mulher",
            "defesa-social",
            "desenvolvimento-regional-recursos-hidricos-minas-e-pesca",
            "direitos-humanos-e-cidadania",
            "educacao-basica",
            "fiscalizacao-e-controle",
            "industria-desenvolvimento-economico-e-comercio",
            "da-infancia-e-adolescencia",
            "juventude",
            "orcamento-financas-e-tributacao",
            "previdencia-social-e-saude",
            "protecao-social-e-combate-a-fome",
            "trabalho-administracao-e-servico-publico",
            "turismo-e-servicos",
            "viacao-transporte-desenvolvimento-urbano"
    );

    public static final Pattern TITULO_COMISSAO_PATTERN = Pattern.compile(
            "<h1[^>]*>Composição\\s*-\\s*([^<]+)</h1>", Pattern.CASE_INSENSITIVE);

    private static final Set<String> PREPOSICOES = Set.of("de", "da", "do", "das", "dos", "del", "e");

    @Override
    public String nome() {
        return "alece";
    }

    /** Deputado da listagem. A condição é "Titular" ou "Suplente", pela seção da página, ou nula se a página não separa. */
    public record DeputadoBruto(String slug, String nome, String partido, String fotoUrl, String condicao, boolean licenciado) {
    }

    private static HistoricoDeputados.Snapshot paraSnapshot(DeputadoBruto d) {
        return HistoricoDeputados.Snapshot.de(d.slug(), d.nome(), d.partido(), d.fotoUrl(), d.condicao(), null)
                .comLicenca(d.licenciado());
    }

    private Prov provDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "deputados.html");
        return arq != null ? Prov.de(FONTE_DEPUTADOS, SITE + "/deputados", arq) : null;
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        System.out.println("alece: coleta iniciada");
        HistoricoDeputados.registrar(ctx, nome(), extrairDeputados(ctx), provDeputados(ctx), Alece::paraSnapshot);
        coleta.obter(SITE + "/deputados", "deputados.html", "text/html", HistoricoDeputados.politicaDaLista(ctx, nome()));

        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, coleta, nome(), extrairDeputados(ctx), provDeputados(ctx), Alece::paraSnapshot);
        for (HistoricoDeputados.Entrada ent : entradas) {
            String urlPerfil = SITE + "/deputados/" + ent.id();
            coleta.obterOuVazio(urlPerfil, "perfis/" + ent.id() + ".html", "text/html",
                    ent.emExercicio() ? Politica.SEMANAL : Politica.SE_AUSENTE);
        }

        for (String comSlug : COMISSOES_SLUGS) {
            String url = SITE + "/comissoes-permanentes/" + comSlug + "/composicao";
            coleta.obterOuVazio(url, "comissoes/" + comSlug + ".html", "text/html", Politica.SEMANAL);
        }

        // Verba de desempenho parlamentar: um CSV por mês. O mês precisa de dois dígitos, ou o CSV vem vazio.
        for (int ano = PRIMEIRO_ANO_DESPESAS; ano <= ctx.hoje().getYear(); ano++) {
            int ultimoMes = ano == ctx.hoje().getYear() ? ctx.hoje().getMonthValue() : 12;
            for (int mes = 1; mes <= ultimoMes; mes++) {
                coleta.obterOpcional(urlDespesas(ano, mes), arquivoDeDespesas(ano, mes), "text/csv",
                        Politica.porAnoSemanal(ano, ctx.hoje()));
            }
        }

        // Votações nominais: a lista traz a data e a planilha de cada matéria. Planilha publicada não muda.
        // A lista é uma página só e renova todo dia: com o rodízio, a votação nova levava até uma semana para entrar.
        Coleta.Arquivo lista = coleta.obterOpcional(URL_VOTACOES, "votacoes/lista.html", "text/html", Politica.SEMPRE);
        if (lista != null && lista.bytes() > 0 && Files.exists(Coleta.caminho(ctx, lista))) {
            for (VotacaoListada v : votacoesDaLista(Texto.lerArquivo(Coleta.caminho(ctx, lista)))) {
                coleta.obterOpcional(v.planilha(), arquivoDaPlanilha(v.planilha()),
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Politica.SE_AUSENTE);
            }
        }

        // Proposições por tabela e opção (tramitando/deliberado): a página 1 traz o total de páginas. A lista desloca a cada
        // proposição nova, e todas as páginas renovam no mesmo dia.
        for (String tabela : TABELAS_PROPOSICOES) {
            for (String opcao : OPCOES_PROPOSICOES) {
                String urlP1 = String.format(Locale.ROOT, "%s?nome=31_legislatura&tabela=%s&opcao=%s&absolutepage=1",
                        URL_PROPOSICOES, tabela, opcao);
                Coleta.Arquivo arqP1 = coleta.obterOpcional(urlP1, arquivoDeProposicoes(tabela, opcao, 1), "text/html",
                        Politica.SEMANAL_EM_LISTA);
                int totalPaginas = arqP1 != null ? totalPaginasDeProposicoes(ctx, arqP1) : 0;
                for (int p = 2; p <= totalPaginas; p++) {
                    String urlP = String.format(Locale.ROOT, "%s?nome=31_legislatura&tabela=%s&opcao=%s&absolutepage=%d",
                            URL_PROPOSICOES, tabela, opcao, p);
                    coleta.obterOpcional(urlP, arquivoDeProposicoes(tabela, opcao, p), "text/html",
                            Politica.SEMANAL_EM_LISTA);
                }
            }
        }
    }

    /** Votação nominal da lista pública: sessão, data, matéria e endereço da planilha com os votos. */
    public record VotacaoListada(String sessao, LocalDate data, String materia, String planilha) {
    }

    /** Voto de um deputado listado na planilha; {@code voto} nulo quando nenhuma coluna está marcada. */
    public record VotoNaPlanilha(String deputado, String partido, String voto) {
    }

    private static final Pattern LINHA_DA_LISTA = Pattern.compile(
            "<tr>\\s*<td[^>]*>([^<]*)</td>\\s*<td[^>]*>([^<]*)</td>\\s*<td[^>]*>([^<]*)</td>\\s*<td[^>]*>\\s*(\\d{2}/\\d{2}/\\d{4})\\s*</td>"
                    + "\\s*<td[^>]*>(.*?)</td>\\s*<td[^>]*>(.*?)</td>\\s*</tr>", Pattern.DOTALL);
    private static final Pattern PLANILHA = Pattern.compile("href=\"(https://[^\"]+/votacao_nominal_materia_csv/[^\"]+\\.xlsx)\"");

    /** Linhas da lista de votações nominais que têm planilha. */
    public static List<VotacaoListada> votacoesDaLista(String html) {
        List<VotacaoListada> lista = new ArrayList<>();
        Matcher m = LINHA_DA_LISTA.matcher(html);
        while (m.find()) {
            Matcher planilha = PLANILHA.matcher(m.group(6));
            if (!planilha.find()) {
                continue;
            }
            String materia = Texto.semEntidades(m.group(5).replaceAll("<[^>]+>", " ")).replaceAll("\\s+", " ").strip();
            lista.add(new VotacaoListada(Texto.semEntidades(m.group(3)).strip(),
                    LocalDate.parse(m.group(4), java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")), materia, planilha.group(1)));
        }
        return lista;
    }

    /**
     * Votos de uma planilha: um por deputado listado. O cabeçalho "DEPUTADOS" e a linha de baixo dizem a coluna de
     * SIM, NÃO e ABSTENÇÃO; a marca de presença ou voto remoto, "(P)" ou "(V)", não entra.
     */
    public static List<VotoNaPlanilha> votosDaPlanilha(List<Map<String, String>> linhas) {
        List<VotoNaPlanilha> votos = new ArrayList<>();
        Map<String, String> rotuloPorColuna = new HashMap<>();
        boolean cabecalho = false;
        for (Map<String, String> linha : linhas) {
            if (!cabecalho) {
                if ("DEPUTADOS".equalsIgnoreCase(linha.getOrDefault("B", ""))) {
                    cabecalho = true;
                }
                continue;
            }
            if (rotuloPorColuna.isEmpty()) {
                for (var celula : linha.entrySet()) {
                    String rotulo = Texto.normalizarNome(celula.getValue());
                    if (rotulo.equals("SIM") || rotulo.equals("NAO") || rotulo.equals("ABSTENCAO")) {
                        rotuloPorColuna.put(celula.getKey(), rotulo.equals("SIM") ? "Sim" : rotulo.equals("NAO") ? "Não" : "Abstenção");
                    }
                }
                if (!rotuloPorColuna.isEmpty()) {
                    continue;
                }
            }
            String deputado = linha.get("B");
            if (deputado == null || !linha.getOrDefault("A", "").matches("\\d+")) {
                continue;
            }
            String voto = null;
            for (var coluna : rotuloPorColuna.entrySet()) {
                if (linha.containsKey(coluna.getKey())) {
                    voto = coluna.getValue();
                }
            }
            votos.add(new VotoNaPlanilha(deputado, linha.get("C"), voto));
        }
        return votos;
    }

    private static String arquivoDaPlanilha(String url) {
        return "votacoes/" + url.substring(url.lastIndexOf('/') + 1);
    }

    /** Votos e participação por ano de cada deputado em exercício, pelas planilhas em cache. */
    private record Votacoes(Map<String, List<Voto>> votos, Map<String, List<Participacao>> participacao, Prov provLista,
                            List<DadosDaVotacao> dados) {
    }

    private Votacoes votacoesPorSlug(Contexto ctx, Nomes nomes) {
        Map<String, List<Voto>> votos = new HashMap<>();
        Map<String, Map<Integer, int[]>> contagem = new HashMap<>();
        Map<String, Map<Integer, Map<String, Integer>>> porTipo = new HashMap<>();
        Coleta.Arquivo arqLista = Coleta.metadados(ctx, nome(), "votacoes/lista.html");
        if (arqLista == null || arqLista.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arqLista))) {
            return new Votacoes(votos, Map.of(), null, List.of());
        }
        Prov provLista = Prov.de(FONTE_VOTACOES, URL_VOTACOES, arqLista);
        Ligacao ligacao = new Ligacao(FONTE_VOTACOES, "votos");
        List<DadosDaVotacao> dados = new ArrayList<>();
        try {
            for (VotacaoListada v : votacoesDaLista(Texto.lerArquivo(Coleta.caminho(ctx, arqLista)))) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), arquivoDaPlanilha(v.planilha()));
                if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                Prov prov = Prov.de(FONTE_VOTACOES, v.planilha(), arq);
                String numero = v.materia().contains(" - ") ? v.materia().substring(0, v.materia().indexOf(" - ")).strip() : null;
                String id = arquivoDaPlanilha(v.planilha()).replace("votacoes/", "").replace(".xlsx", "");
                // A autoria está no texto da lista: "Autoria do Poder Executivo", "PL de Autoria da Deputada X" (ADR-0167).
                Autoria autoria = AutoresNoTexto.autoria(AutoresNoTexto.daDescricao(v.materia()), nome -> {
                    String autor = nomes.slug(nome);
                    return autor == null ? null : "alece:" + autor;
                }, provLista);
                if (autoria != null) {
                    dados.add(new DadosDaVotacao(id, null, autoria));
                }
                for (VotoNaPlanilha voto : votosDaPlanilha(Planilha.linhas(Files.readAllBytes(Coleta.caminho(ctx, arq))))) {
                    String slug = ligacao.contar(v.data().toString(), nomes.slug(voto.deputado()));
                    if (slug == null) {
                        continue;
                    }
                    String texto = voto.voto() == null ? "Sem voto registrado" : voto.voto();
                    votos.computeIfAbsent(slug, k -> new ArrayList<>()).add(new Voto(id,
                            v.data().toString(), "PLEN", numero, v.materia(), texto, voto.partido(), null, null, null, prov));
                    int[] n = contagem.computeIfAbsent(slug, k -> new HashMap<>()).computeIfAbsent(v.data().getYear(), k -> new int[2]);
                    n[0]++;
                    if (voto.voto() != null) {
                        n[1]++;
                    }
                    porTipo.computeIfAbsent(slug, k -> new HashMap<>()).computeIfAbsent(v.data().getYear(), k -> new java.util.TreeMap<>())
                            .merge(texto, 1, Integer::sum);
                }
            }
        } catch (Exception e) {
            System.err.println("alece: erro ao ler votações nominais: " + e.getMessage());
        }
        Map<String, List<Participacao>> participacao = new HashMap<>();
        for (var porDeputado : contagem.entrySet()) {
            for (var ano : new java.util.TreeMap<>(porDeputado.getValue()).entrySet()) {
                participacao.computeIfAbsent(porDeputado.getKey(), k -> new ArrayList<>()).add(new Participacao(
                        String.valueOf(ano.getKey()), ano.getValue()[0], ano.getValue()[1], ano.getValue()[0] - ano.getValue()[1],
                        porTipo.get(porDeputado.getKey()).get(ano.getKey()), provLista));
            }
        }
        int total = votos.values().stream().mapToInt(List::size).sum();
        ligacao.gravar(ctx, nome());
        System.out.println("alece: " + total + " votos nominais em " + votos.size() + " deputados; " + ligacao.semPerfil()
                + " linhas de quem não tem perfil em exercício");
        return new Votacoes(votos, participacao, provLista, dados);
    }

    static String urlDespesas(int ano, int mes) {
        return String.format(Locale.ROOT, "%s?mes=%02d&ano=%d", URL_DESPESAS, mes, ano);
    }

    private static String arquivoDeDespesas(int ano, int mes) {
        return String.format(Locale.ROOT, "despesas/%d-%02d.csv", ano, mes);
    }

    /**
     * Lançamentos de um mês da verba (DEPUTADO;PERIODO;EMPENHO;DESCRICAO;CNPJ;CREDOR;VALOR), por slug do deputado.
     * O deputado vem pelo nome ("DEP FULANO"); nome sem perfil em exercício fica fora e entra na contagem da ligação.
     * Só fica CNPJ de 14 dígitos: o CPF de pessoa física, inclusive o do próprio deputado no reembolso, sai.
     */
    static Map<String, List<Despesa>> despesasDoMes(String csv, Nomes nomes, Prov prov, Ligacao ligacao) {
        Map<String, List<Despesa>> porSlug = new HashMap<>();
        boolean cabecalho = false;
        for (String linha : csv.split("\\R")) {
            String limpa = linha.replace("﻿", "").strip();
            if (!cabecalho) {
                cabecalho = limpa.startsWith("DEPUTADO;");
                continue;
            }
            String[] partes = limpa.split(";", -1);
            if (partes.length < 7) {
                continue;
            }
            // Três campos pela esquerda e três pela direita: um ";" na descrição não desloca o valor.
            String deputado = partes[0].strip();
            String periodo = partes[1].strip();
            String empenho = partes[2].strip();
            String documento = partes[partes.length - 3].replaceAll("\\D", "");
            String credor = partes[partes.length - 2].strip();
            BigDecimal valor = Texto.valor(partes[partes.length - 1]);
            Matcher mPeriodo = PERIODO_PATTERN.matcher(periodo);
            if (valor == null || !mPeriodo.matches()) {
                continue;
            }
            String slug = ligacao.contar(mPeriodo.group(2) + "-" + mPeriodo.group(1), nomes.slug(deputado));
            if (slug == null) {
                continue;
            }
            porSlug.computeIfAbsent(slug, k -> new ArrayList<>()).add(new Despesa(null, Integer.parseInt(mPeriodo.group(2)),
                    Integer.parseInt(mPeriodo.group(1)), CATEGORIA_DESPESAS, Guarda.semCpf(credor),
                    documento.length() == 14 ? documento : null, valor, empenho.isEmpty() ? null : empenho, null, prov));
        }
        return porSlug;
    }

    private static final Pattern PERIODO_PATTERN = Pattern.compile("(\\d{2})/(\\d{4})");

    /**
     * Chave de vínculo pelo nome: sem o "DEP" da verba, sem pontuação ("Dra." e "DRA" casam) e sem o complemento que a
     * fonte às vezes junta ao nome (" - SERVICOS POSTAIS", " POR SOLICITACAO DO DEPUTADO"). Erro de digitação não casa.
     */
    static String chaveDoNome(String nome) {
        String texto = nome.replace("﻿", "").replaceFirst("^(?i)DEP\\.?\\s+", "");
        texto = texto.replaceFirst("\\s+-\\s+.*$", "").replaceFirst("(?i)\\s+POR SOLICITA.*$", "");
        return Texto.normalizarNome(texto.replaceAll("[^\\p{L}\\s]", " "));
    }

    /** Despesas de cada deputado em exercício, pelos CSVs mensais em cache. */
    private Map<String, List<Despesa>> despesasPorSlug(Contexto ctx, Nomes nomes) {
        Map<String, List<Despesa>> porSlug = new HashMap<>();
        Ligacao ligacao = new Ligacao(FONTE_DESPESAS, "despesas");
        int lancamentos = 0;
        for (int ano = PRIMEIRO_ANO_DESPESAS; ano <= ctx.hoje().getYear(); ano++) {
            for (int mes = 1; mes <= 12; mes++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), arquivoDeDespesas(ano, mes));
                if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                try {
                    String csv = Texto.lerArquivo(Coleta.caminho(ctx, arq));
                    for (var item : despesasDoMes(csv, nomes, Prov.de(FONTE_DESPESAS, arq.url(), arq), ligacao).entrySet()) {
                        porSlug.computeIfAbsent(item.getKey(), k -> new ArrayList<>()).addAll(item.getValue());
                        lancamentos += item.getValue().size();
                    }
                } catch (Exception e) {
                    System.err.println("alece: erro ao ler despesas de " + ano + "-" + mes + ": " + e.getMessage());
                }
            }
        }
        ligacao.gravar(ctx, nome());
        System.out.println("alece: " + lancamentos + " lançamentos da verba de desempenho parlamentar em " + porSlug.size()
                + " deputados; " + ligacao.semPerfil() + " descartados por nome sem perfil de deputado em exercício");
        return porSlug;
    }

    public static String siglaTipo(String tabela) {
        return switch (tabela) {
            case "projeto_lei" -> "PL";
            case "projeto_indi" -> "PI";
            case "projeto_decre" -> "PDL";
            case "projeto_compl" -> "PLC";
            case "projeto_emen" -> "PEC";
            case "projeto_reso" -> "PR";
            default -> "PROP";
        };
    }

    public static String nomeTipo(String tabela) {
        return switch (tabela) {
            case "projeto_lei" -> "Projeto de Lei";
            case "projeto_indi" -> "Projeto de Indicação";
            case "projeto_decre" -> "Projeto de Decreto Legislativo";
            case "projeto_compl" -> "Projeto de Lei Complementar";
            case "projeto_emen" -> "Proposta de Emenda Constitucional";
            case "projeto_reso" -> "Projeto de Resolução";
            default -> "Proposição";
        };
    }

    public static String arquivoDeProposicoes(String tabela, String opcao, int pagina) {
        return String.format(Locale.ROOT, "proposicoes/%s-%s-%d.html", tabela, opcao, pagina);
    }

    /**
     * Lê a listagem HTML em UTF-8. A fonte mistura um byte Windows-1252 (traço 0x96)
     * no meio da página; a substituição preserva "Página" e a paginação.
     */
    public static String lerPagina(Path arquivo) throws IOException {
        byte[] bytes;
        if (arquivo.getFileName().toString().endsWith(".gz")) {
            try (GZIPInputStream in = new GZIPInputStream(Files.newInputStream(arquivo), 1 << 16)) {
                bytes = in.readAllBytes();
            }
        } else {
            bytes = Files.readAllBytes(arquivo);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static int totalPaginasDeProposicoes(Contexto ctx, Coleta.Arquivo arq) {
        if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
            return 0;
        }
        try {
            String html = lerPagina(Coleta.caminho(ctx, arq));
            return totalPaginasDoHtml(html);
        } catch (Exception e) {
            return 1;
        }
    }

    public static int totalPaginasDoHtml(String html) {
        if (html == null) {
            return 0;
        }
        Matcher m = PAGINACAO_PROPOSICOES_PATTERN.matcher(html);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (Exception ignored) {
            }
        }
        return html.contains("N&ordm; do Proj") ? 1 : 0;
    }

    public record ProposicaoBruta(String numeroCompleto, String autor, String dataEntrada, String urlTramitacao, String ementa) {
    }

    /**
     * Proposições da listagem, uma por bloco. Campo vazio não leva o bloco junto: há proposição sem data de entrada e
     * proposição sem link na ementa, e a ementa da seguinte não é dela.
     */
    public static List<ProposicaoBruta> extrairProposicoesDoHtml(String html) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        List<Integer> inicios = new ArrayList<>();
        Matcher m = INICIO_PROPOSICAO_PATTERN.matcher(html);
        while (m.find()) {
            inicios.add(m.start());
        }
        List<ProposicaoBruta> lista = new ArrayList<>();
        for (int i = 0; i < inicios.size(); i++) {
            String bloco = html.substring(inicios.get(i), i + 1 < inicios.size() ? inicios.get(i + 1) : html.length());
            String numero = texto(valor(bloco, CAMPO_NUMERO));
            String ementa = valor(bloco, CAMPO_EMENTA);
            if (numero.isEmpty()) {
                continue;
            }
            Matcher link = LINK_PATTERN.matcher(ementa);
            lista.add(new ProposicaoBruta(numero, texto(valor(bloco, CAMPO_AUTOR)), texto(valor(bloco, CAMPO_ENTRADA)),
                    link.find() ? link.group(1).trim() : "", texto(ementa)));
        }
        return lista;
    }

    private static Pattern campo(String rotulo) {
        return Pattern.compile(rotulo + ":</b></font>\\s*<br>\\s*<font[^>]*>(.*?)</font>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    }

    private static String valor(String bloco, Pattern campo) {
        Matcher m = campo.matcher(bloco);
        return m.find() ? m.group(1) : "";
    }

    private static String texto(String html) {
        String limpo = Texto.semEntidades(html.replaceAll("<[^>]+>", " "));
        return limpo == null ? "" : limpo.replaceAll("\\s+", " ").strip();
    }

    /** Número e ano da proposição. O ano fora da legislatura é erro de digitação da fonte: fica sem ano. */
    record Numero(Integer numero, Integer ano) {

        static Numero de(String texto, LocalDate captura) {
            Matcher m = NUMERO_PATTERN.matcher(texto);
            if (!m.matches()) {
                return new Numero(null, null);
            }
            int ano = Integer.parseInt(m.group(2));
            ano = ano < 100 ? 2000 + ano : ano;
            boolean valido = ano >= INICIO_LEG_31.getYear() && ano <= captura.getYear();
            return new Numero(Integer.valueOf(m.group(1)), valido ? ano : null);
        }
    }

    /**
     * Data de entrada, se for possível. A fonte digita a data à mão, e o ano sai trocado em parte delas: "18.03.86" numa
     * proposição de 2026. Data de outro ano que não o do número, anterior à legislatura ou futura fica de fora (ADR-0116).
     */
    static LocalDate dataDeEntrada(String texto, Integer ano, LocalDate captura) {
        Matcher m = DATA_ENTRADA_PATTERN.matcher(texto);
        if (!m.matches()) {
            return null;
        }
        int anoDaData = Integer.parseInt(m.group(3));
        LocalDate data;
        try {
            data = LocalDate.of(anoDaData < 100 ? 2000 + anoDaData : anoDaData, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        } catch (DateTimeException e) {
            return null;
        }
        boolean doAno = ano == null ? !data.isBefore(INICIO_LEG_31) : data.getYear() == ano;
        return doAno && !data.isAfter(captura) ? data : null;
    }

    /**
     * Nomes no campo do autor. A fonte separa por vírgula, ponto e vírgula, "e" ou pelo rótulo de coautoria, e desde
     * agosto de 2026 escreve "AUTORIA: DEPUTADO FULANO.".
     */
    static List<String> autores(String campo) {
        List<String> nomes = new ArrayList<>();
        for (String parte : ROTULO_AUTORIA_PATTERN.matcher(campo).replaceAll(",").split("[,;/:]|\\s+[eE]\\s+")) {
            String nome = TITULO_AUTOR_PATTERN.matcher(parte.strip()).replaceFirst("").strip().replaceFirst("\\.+$", "").strip();
            if (!nome.isEmpty()) {
                nomes.add(nome);
            }
        }
        return nomes;
    }

    /**
     * Deputado pelo nome que a fonte usa: o parlamentar e, sem ele, o completo da página oficial. Quem trocou de nome
     * parlamentar continua com o antigo nas listas: "CARMELO NETO" é Carmelo Silveira Carneiro Leão Neto.
     */
    static final class Nomes {

        private final Map<String, String> slugPorNome = new HashMap<>();
        private final Map<String, List<String>> completoPorSlug = new HashMap<>();

        Nomes incluir(String slug, String parlamentar, String completo) {
            slugPorNome.put(chaveDoNome(parlamentar), slug);
            if (completo != null) {
                completoPorSlug.put(slug, List.of(Texto.normalizarNome(completo).split(" ")));
            }
            return this;
        }

        String slug(String nomeNaFonte) {
            String chave = chaveDoNome(nomeNaFonte);
            if ("JULIOCESAR FILHO".equals(chave)) {
                chave = "JULIO CESAR FILHO";
            }
            String slug = slugPorNome.get(chave);
            if (slug != null) {
                return slug;
            }
            List<String> palavras = List.of(chave.split(" "));
            for (var completo : completoPorSlug.entrySet()) {
                if (!abrevia(palavras, completo.getValue())) {
                    continue;
                }
                if (slug != null) {
                    return null;
                }
                slug = completo.getKey();
            }
            return slug;
        }

        /** O nome é o completo sem palavras do meio: mesmo começo, mesmo fim e a mesma ordem. */
        private static boolean abrevia(List<String> nome, List<String> completo) {
            int achadas = 0;
            for (String palavra : completo) {
                if (achadas < nome.size() && nome.get(achadas).equals(palavra)) {
                    achadas++;
                }
            }
            return achadas == nome.size() && nome.getFirst().equals(completo.getFirst()) && nome.getLast().equals(completo.getLast());
        }
    }

    /** Nome completo na página oficial do deputado. */
    static String nomeCompletoDoPerfil(String html) {
        Matcher m = NOME_COMPLETO_PATTERN.matcher(html);
        return m.find() ? Texto.vazioParaNulo(Texto.semEntidades(m.group(1)).strip()) : null;
    }

    private static Map<String, String> nomesCompletos(Contexto ctx, List<DeputadoBruto> deputados) {
        Map<String, String> nomes = new TreeMap<>();
        for (DeputadoBruto d : deputados) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alece", "perfis/" + d.slug() + ".html");
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            try {
                String nome = nomeCompletoDoPerfil(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
                if (nome != null) {
                    nomes.put(d.slug(), nome);
                }
            } catch (Exception e) {
                System.err.println("alece: erro ao ler o nome completo de " + d.slug() + ": " + e.getMessage());
            }
        }
        return nomes;
    }

    private static Nomes nomes(List<DeputadoBruto> deputados, Map<String, String> completos) {
        Nomes nomes = new Nomes();
        for (DeputadoBruto d : deputados) {
            nomes.incluir(d.slug(), d.nome(), completos.get(d.slug()));
        }
        return nomes;
    }

    public static Map<String, List<Proposicao>> proposicoesPorSlug(Contexto ctx, Nomes nomes) {
        Map<String, List<Proposicao>> porSlug = new HashMap<>();
        Set<String> chavesUnicasPorSlug = new HashSet<>();
        Ligacao ligacao = new Ligacao(FONTE_PROPOSICOES, "proposicoes");
        int total = 0;

        for (String tabela : TABELAS_PROPOSICOES) {
            String tipo = nomeTipo(tabela);
            String sigla = siglaTipo(tabela);
            for (String opcao : OPCOES_PROPOSICOES) {
                String situacao = opcao.equals("T") ? "Tramitando" : "Deliberado";
                Coleta.Arquivo arqP1 = Coleta.metadados(ctx, "alece", arquivoDeProposicoes(tabela, opcao, 1));
                int totalPaginas = arqP1 != null ? totalPaginasDeProposicoes(ctx, arqP1) : 0;
                for (int p = 1; p <= totalPaginas; p++) {
                    Coleta.Arquivo arq = Coleta.metadados(ctx, "alece", arquivoDeProposicoes(tabela, opcao, p));
                    if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                        continue;
                    }
                    try {
                        String html = lerPagina(Coleta.caminho(ctx, arq));
                        Prov prov = Prov.de(FONTE_PROPOSICOES, arq.url(), arq);
                        LocalDate captura = LocalDate.ofInstant(arq.capturadoEm(), ZoneOffset.UTC);
                        for (ProposicaoBruta pb : extrairProposicoesDoHtml(html)) {
                            Numero n = Numero.de(pb.numeroCompleto(), captura);
                            boolean comAno = n.ano() != null;
                            String identificacao = sigla + " " + (comAno ? n.numero() + "/" + n.ano() : pb.numeroCompleto());
                            String idFonte = tabela + "-" + (comAno ? n.numero() + "-" + n.ano()
                                    : pb.numeroCompleto().replaceAll("[^0-9A-Za-z]+", "-"));
                            LocalDate entrada = dataDeEntrada(pb.dataEntrada(), n.ano(), captura);
                            String ementa = Texto.vazioParaNulo(Guarda.semCpf(pb.ementa()));
                            String link = Texto.vazioParaNulo(pb.urlTramitacao());

                            List<String> autores = autores(pb.autor());
                            for (int i = 0; i < autores.size(); i++) {
                                String slug = ligacao.contar(entrada == null ? null : entrada.toString(), nomes.slug(autores.get(i)));
                                if (slug == null) {
                                    continue;
                                }
                                String chaveUnica = slug + "|" + idFonte;
                                if (chavesUnicasPorSlug.add(chaveUnica)) {
                                    porSlug.computeIfAbsent(slug, k -> new ArrayList<>()).add(new Proposicao(
                                            idFonte, tipo, n.numero(), n.ano(), identificacao, ementa, situacao,
                                            null, entrada == null ? null : entrada.toString(), i + 1, i == 0, link, prov));
                                    total++;
                                }
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("alece: erro ao ler proposicoes de " + tabela + "-" + opcao + "-" + p + ": " + e.getMessage());
                    }
                }
            }
        }
        ligacao.gravar(ctx, "alece");
        System.out.println("alece: " + total + " proposições em " + porSlug.size() + " deputados; "
                + ligacao.semPerfil() + " autorias de quem não é deputado em exercício");
        return porSlug;
    }

    @Override
    public void normalize(Contexto ctx) {
        Prov provDeputados = provDeputados(ctx);
        List<HistoricoDeputados.Entrada> entradas = HistoricoDeputados.mesclar(
                ctx, nome(), extrairDeputados(ctx), provDeputados, Alece::paraSnapshot);
        if (entradas.isEmpty()) {
            System.out.println("alece: nenhum deputado para normalizar");
            return;
        }

        List<DeputadoBruto> deputados = new ArrayList<>(entradas.size());
        for (HistoricoDeputados.Entrada e : entradas) {
            deputados.add(new DeputadoBruto(e.id(), e.nome(), e.partido(), e.fotoUrl(), e.extra(), e.licenciado()));
        }

        Path pastaBlocos = ctx.normalizado().resolve("alece/blocos");
        try {
            Files.createDirectories(pastaBlocos);
        } catch (Exception e) {
            throw new RuntimeException("alece: erro ao criar pasta de blocos", e);
        }

        List<Pessoa> pessoas = new ArrayList<>();
        Map<String, List<OrgaoOuFrente>> comissoesPorSlug = extrairComissoes(ctx);
        Map<String, String> nomesCompletos = nomesCompletos(ctx, deputados);
        Nomes nomes = nomes(deputados, nomesCompletos);
        Map<String, List<Despesa>> despesasPorSlug = despesasPorSlug(ctx, nomes);
        Votacoes votacoes = votacoesPorSlug(ctx, nomes);
        Json.gravar(ctx.normalizado().resolve("alece/votacoes.json"), Json.SAIDA.valueToTree(votacoes.dados()));
        Map<String, List<Proposicao>> proposicoesPorSlug = proposicoesPorSlug(ctx, nomes);

        for (HistoricoDeputados.Entrada ent : entradas) {
            String slug = ent.id();
            String nomeFormatado = formatarNome(ent.nome());
            String partido = ent.partido();
            String fotoUrl = ent.fotoUrl();

            String urlPerfil = SITE + "/deputados/" + slug;
            Coleta.Arquivo arqPerfil = Coleta.metadados(ctx, nome(), "perfis/" + slug + ".html");
            Prov provMandato = ent.provOu(provDeputados);
            Prov provPerfil = arqPerfil != null ? Prov.de(FONTE_DETALHES, urlPerfil, arqPerfil) : provMandato;

            String situacao = ent.situacao("Em exercício");
            List<Mandato> mandatos = new ArrayList<>();
            mandatos.addAll(ent.mandatos(new Mandato("deputado_estadual", "estadual", UF, UF,
                    INICIO_LEG_31, FIM_LEG_31, situacao, ent.emExercicio() || ent.licenciado() ? ent.extra() : null,
                    LEGISLATURA_31, 2022,
                    "Deputado Estadual na 31ª Legislatura (2023–2027)", provMandato)));

            List<LinkOficial> links = provPerfil != null
                    ? List.of(new LinkOficial("Página na ALECE", urlPerfil, provPerfil))
                    : List.of();

            Pessoa pessoa = new Pessoa(
                    "alece", slug, nomeFormatado, "deputado_estadual", "estadual", UF, UF,
                    partido, fotoUrl, situacao, ent.emExercicio(), links);
            pessoas.add(pessoa);

            List<OrgaoOuFrente> orgaos = comissoesPorSlug.getOrDefault(slug, List.of());

            var blocosNode = Json.SAIDA.createObjectNode();
            blocosNode.set("mandatos", Json.SAIDA.valueToTree(mandatos));
            blocosNode.set("orgaos_e_frentes", Json.SAIDA.valueToTree(orgaos));
            blocosNode.set("despesas", Json.SAIDA.valueToTree(despesasPorSlug.getOrDefault(slug, List.of())));
            blocosNode.set("votos", Json.SAIDA.valueToTree(votacoes.votos().getOrDefault(slug, List.of())));
            blocosNode.set("participacao_votacoes", Json.SAIDA.valueToTree(votacoes.participacao().getOrDefault(slug, List.of())));
            blocosNode.set("proposicoes", Json.SAIDA.valueToTree(proposicoesPorSlug.getOrDefault(slug, List.of())));
            blocosNode.set("fontes", Json.SAIDA.valueToTree(Registros.fontesDosBlocos(blocosNode)));
            Json.gravar(pastaBlocos.resolve(slug + ".json"), blocosNode);
        }

        Json.gravar(ctx.normalizado().resolve("alece/pessoas.json"), Json.SAIDA.valueToTree(pessoas));
        // Chave de vínculo com o TSE. Fica só no dado normalizado, que não é publicado.
        Json.gravar(ctx.normalizado().resolve("alece/nomes-civis.json"), Json.SAIDA.valueToTree(nomesCompletos));
        System.out.println("alece: " + pessoas.size() + " deputados estaduais normalizados");
    }

    public static Map<String, List<OrgaoOuFrente>> extrairComissoes(Contexto ctx) {
        Map<String, List<OrgaoOuFrente>> mapa = new HashMap<>();
        for (String comSlug : COMISSOES_SLUGS) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alece", "comissoes/" + comSlug + ".html");
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            try {
                String html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
                String url = SITE + "/comissoes-permanentes/" + comSlug + "/composicao";
                Prov prov = Prov.de(FONTE_DETALHES, url, arq);
                Map<String, List<OrgaoOuFrente>> doHtml = extrairComissoesDoHtml(html, comSlug, prov);
                for (var entry : doHtml.entrySet()) {
                    mapa.computeIfAbsent(entry.getKey(), k -> new ArrayList<>()).addAll(entry.getValue());
                }
            } catch (Exception e) {
                System.err.println("alece: erro ao ler comissao " + comSlug + ": " + e.getMessage());
            }
        }
        return mapa;
    }

    public static Map<String, List<OrgaoOuFrente>> extrairComissoesDoHtml(String html, String comSlug, Prov prov) {
        if (html == null || html.isBlank()) {
            return Map.of();
        }
        String nomeComissao = "Comissão";
        Matcher mTitulo = TITULO_COMISSAO_PATTERN.matcher(html);
        if (mTitulo.find()) {
            nomeComissao = "Comissão de " + Texto.semEntidades(mTitulo.group(1).trim());
        }

        Matcher mTable = Pattern.compile("<table>(.*?)</table>", Pattern.DOTALL).matcher(html);
        if (!mTable.find()) {
            return Map.of();
        }
        String table = mTable.group(1);
        String[] sections = Pattern.compile("<span[^>]*><strong>(PRESIDENTE|VICE-PRESIDENTE|MEMBROS?)</strong></span>", Pattern.CASE_INSENSITIVE).split(table);
        Matcher mHeaders = Pattern.compile("<span[^>]*><strong>(PRESIDENTE|VICE-PRESIDENTE|MEMBROS?)</strong></span>", Pattern.CASE_INSENSITIVE).matcher(table);

        List<String> headerList = new ArrayList<>();
        while (mHeaders.find()) {
            headerList.add(mHeaders.group(1).toUpperCase(Locale.ROOT));
        }

        Map<String, List<OrgaoOuFrente>> resultado = new HashMap<>();
        for (int i = 0; i < headerList.size() && i + 1 < sections.length; i++) {
            String secHeader = headerList.get(i);
            String content = sections[i + 1];
            String[] cells = Pattern.compile("<td[^>]*>").split(content);
            for (String cell : cells) {
                Matcher mDep = Pattern.compile("href=\"https://www\\.al\\.ce\\.gov\\.br/deputados/([a-z0-9-]+)\"").matcher(cell);
                if (mDep.find()) {
                    String slug = mDep.group(1).trim();
                    boolean isSuplente = cell.contains("Suplente");
                    String papel;
                    if (secHeader.contains("PRESIDENTE") && !secHeader.contains("VICE")) {
                        papel = isSuplente ? "Presidente (Suplente)" : "Presidente (Titular)";
                    } else if (secHeader.contains("VICE")) {
                        papel = isSuplente ? "Vice-Presidente (Suplente)" : "Vice-Presidente (Titular)";
                    } else {
                        papel = isSuplente ? "Suplente" : "Membro";
                    }
                    resultado.computeIfAbsent(slug, k -> new ArrayList<>())
                            .add(new OrgaoOuFrente("comissao", nomeComissao, null, papel, null, null, prov));
                }
            }
        }
        return resultado;
    }

    public static List<DeputadoBruto> extrairDeputados(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alece", "deputados.html");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return List.of();
        }
        try {
            String html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
            return extrairDeputadosDoHtml(html);
        } catch (Exception e) {
            System.err.println("alece: erro ao ler deputados.html: " + e.getMessage());
            return List.of();
        }
    }

    public static List<DeputadoBruto> extrairDeputadosDoHtml(String html) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        Matcher tituloDosSuplentes = SUPLENTES_PATTERN.matcher(html);
        int inicioDosSuplentes = tituloDosSuplentes.find() ? tituloDosSuplentes.start() : -1;
        List<MatchResult> cartoes = CARD_CONTAINER_PATTERN.matcher(html).results().toList();
        List<DeputadoBruto> deputados = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < cartoes.size(); i++) {
            MatchResult cartao = cartoes.get(i);
            String trecho = html.substring(cartao.end(), i + 1 < cartoes.size() ? cartoes.get(i + 1).start() : html.length());
            Matcher mImg = IMG_PATTERN.matcher(trecho);
            Matcher mSlug = SLUG_NOME_PATTERN.matcher(trecho);
            Matcher mPartido = PARTIDO_PATTERN.matcher(trecho);
            if (mImg.find() && mSlug.find() && mPartido.find()) {
                String slug = mSlug.group(1).trim();
                if (vistos.add(slug)) {
                    String foto = mImg.group(1).trim().replace(" ", "%20");
                    String nome = Texto.semEntidades(mSlug.group(2).trim());
                    String partido = Texto.semEntidades(mPartido.group(1).trim());
                    String condicao = inicioDosSuplentes < 0 ? null
                            : cartao.start() > inicioDosSuplentes ? "Suplente" : "Titular";
                    deputados.add(new DeputadoBruto(slug, nome, partido, foto, condicao, cartao.group(1).contains("licenciad")));
                }
            }
        }
        return deputados;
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
                sb.append(Character.toUpperCase(p.charAt(0)));
                if (p.length() > 1) {
                    sb.append(p.substring(1));
                }
            }
            if (i < partes.length - 1) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }
}
