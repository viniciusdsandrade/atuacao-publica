package etl.fontes;

import java.nio.file.Files;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Guarda;
import etl.Ligacao;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Texto;

/**
 * Proposições da ALERJ na 13ª legislatura, pela pesquisa das visões do sistema de processo legislativo (ADR-0078).
 * O código da proposição é AAAATTNNNNN: ano, tipo e o número, que corre pela legislatura inteira.
 * A pesquisa devolve no máximo 1.000 linhas: a consulta que chega ao limite se divide pelo dígito seguinte do código.
 * A situação sai da visão de tramitação, pela mesma pesquisa, cem proposições por consulta (ADR-0092).
 */
final class AlerjProposicoes {

    static final String FONTE = "alerj-proposicoes";
    static final String HOST = "alerjln1.alerj.rj.gov.br";
    static final String BASE = "https://" + HOST + "/scpro2327.nsf/";
    /** Visão de tramitação: o cadastro de cada proposição e, abaixo dele, um documento por andamento. */
    static final String VISAO_DA_TRAMITACAO = "e00a7c3c8652b69a83256cca00646ee5";
    /** Dígitos do código na consulta de tramitação: AAAATTNNN, cem proposições. */
    static final int PREFIXO_DA_TRAMITACAO = 9;
    static final String RESULTADO_FINAL = "Resultado Final";
    static final int LIMITE_DA_PESQUISA = 1000;
    static final int ANO_INICIAL = 2023;

    /** Tipo, com o código de dois dígitos no código da proposição e a visão do sistema. */
    record Tipo(String sigla, String codigo, String visao) {
    }

    static final List<Tipo> TIPOS = List.of(
            new Tipo("PEC", "01", "e156baa31cae7158832566ec0018d83c"),
            new Tipo("PLC", "02", "34c4e2da9b17c0d3832566ec0018d830"),
            new Tipo("PL", "03", "18c1dd68f96be3e7832566ec0018d833"),
            new Tipo("PDL", "04", "b3156862637ed3b7832566ec0018d82d"),
            new Tipo("PR", "05", "10d6d451b00fd42b832566ec0018d836"));

    private static final Pattern LINHA = Pattern.compile("(?is)<tr[^>]*>(.*?)</tr>");
    private static final Pattern CELULA = Pattern.compile("(?is)<td[^>]*>(.*?)</td>");
    private static final Pattern LINK = Pattern.compile("(?i)href=\"/scpro2327\\.nsf/([0-9a-f]{32})/([0-9a-f]{32})\\?OpenDocument\"[^>]*>(\\d{11})</a>");
    private static final Pattern DATA_US = Pattern.compile("(\\d{2})/(\\d{2})/(\\d{4})");
    private static final Pattern CODIGO = Pattern.compile("\\d{11}");
    private static final Pattern DATA_DO_ANDAMENTO = Pattern.compile("(\\d{1,2})/(\\d{1,2})/(\\d{4})");
    /** "Proposição 20230302721" e "Proposição 2709/2023": repetem a proposição da linha. */
    private static final Pattern PROPOSICAO_NUMERADA = Pattern.compile("Proposição\\s+[\\d/]+");

    private AlerjProposicoes() {
    }

    /** Linha da pesquisa, antes da ligação com os deputados. */
    record Linha(String codigo, String visao, String documento, String ementa, String data, List<String> autores) {
    }

    /**
     * Andamento da tramitação: o tipo do documento, o texto sem o código da proposição e a data, quando a linha traz uma
     * válida. A distribuição a uma comissão só ganha data com o parecer: sem ele, ainda aguarda.
     */
    record Andamento(String codigo, String tipo, String texto, LocalDate data, boolean aguardaParecer) {
    }

    static void coletar(Contexto ctx, Coleta coleta) throws Exception {
        int anoAtual = ctx.hoje().getYear();
        for (Tipo tipo : TIPOS) {
            for (int ano = ANO_INICIAL; ano <= anoAtual && !coleta.orcamentoExaurido(); ano++) {
                buscar(ctx, coleta, tipo, ano + tipo.codigo(), Politica.porAnoSemanal(ano, ctx.hoje()));
            }
        }
        // Tramitação das proposições do cadastro, das mais novas para as mais velhas. Cada consulta renova uma vez por semana.
        Set<String> codigos = cadastro(ctx, new HashMap<>()).keySet();
        for (String prefixo : prefixosDaTramitacao(codigos).descendingSet()) {
            buscarTramitacao(ctx, coleta, prefixo, codigos);
        }
    }

    static TreeSet<String> prefixosDaTramitacao(Set<String> codigos) {
        TreeSet<String> prefixos = new TreeSet<>();
        codigos.forEach(c -> prefixos.add(c.substring(0, PREFIXO_DA_TRAMITACAO)));
        return prefixos;
    }

    /** No limite da pesquisa, a consulta se divide pelo dígito seguinte, só nos prefixos que têm proposição no cadastro. */
    private static void buscarTramitacao(Contexto ctx, Coleta coleta, String prefixo, Set<String> codigos) throws Exception {
        if (coleta.orcamentoExaurido()) {
            return;
        }
        Coleta.Arquivo arq = coleta.obterOpcional(urlDaTramitacao(prefixo), caminhoDaTramitacao(prefixo), "text/html", Politica.SEMANAL);
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return;
        }
        if (linhasDaTramitacao(Texto.lerArquivo(Coleta.caminho(ctx, arq))) >= LIMITE_DA_PESQUISA && prefixo.length() < 11) {
            for (int d = 0; d <= 9; d++) {
                String seguinte = prefixo + d;
                if (codigos.stream().anyMatch(c -> c.startsWith(seguinte))) {
                    buscarTramitacao(ctx, coleta, seguinte, codigos);
                }
            }
        }
    }

    /** Linhas da consulta. No limite, divide pelo dígito seguinte; os números são contínuos, e o primeiro vazio depois de um cheio encerra. */
    private static int buscar(Contexto ctx, Coleta coleta, Tipo tipo, String prefixo, Politica politica) throws Exception {
        if (coleta.orcamentoExaurido()) {
            return 0;
        }
        Coleta.Arquivo arq = coleta.obterOpcional(url(tipo, prefixo), caminho(tipo, prefixo), "text/html", politica);
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return 0;
        }
        int linhas = linhas(Texto.lerArquivo(Coleta.caminho(ctx, arq))).size();
        if (linhas >= LIMITE_DA_PESQUISA && prefixo.length() < 11) {
            boolean achou = false;
            for (int d = 0; d <= 9; d++) {
                int n = buscar(ctx, coleta, tipo, prefixo + d, politica);
                if (n == 0 && achou) {
                    break;
                }
                achou |= n > 0;
            }
        }
        return linhas;
    }

    /** Proposições por id de deputado, pelo nome do autor como a ALERJ escreve. Autor que não é deputado fica de fora. */
    static Map<String, List<Proposicao>> porDeputado(Contexto ctx, AutoriaPorNome autoria) {
        Map<String, Prov> provs = new HashMap<>();
        Map<String, Linha> porCodigo = cadastro(ctx, provs);
        Map<String, String> situacoes = situacoes(ctx, porCodigo.keySet());
        Map<String, List<Proposicao>> porDeputado = new LinkedHashMap<>();
        Set<String> semPerfil = new LinkedHashSet<>();
        Ligacao ligacao = new Ligacao(FONTE, "proposicoes");
        int autorias = 0;
        for (Linha l : porCodigo.values()) {
            Tipo tipo = TIPOS.stream().filter(t -> t.codigo().equals(l.codigo().substring(4, 6))).findFirst().orElse(null);
            if (tipo == null) {
                continue;
            }
            int ano = Integer.parseInt(l.codigo().substring(0, 4));
            int numero = Integer.parseInt(l.codigo().substring(6));
            for (int i = 0; i < l.autores().size(); i++) {
                String id = ligacao.contar(l.data(), autoria.id(l.autores().get(i)));
                if (id == null) {
                    semPerfil.add(l.autores().get(i));
                    continue;
                }
                porDeputado.computeIfAbsent(id, k -> new ArrayList<>()).add(new Proposicao(l.codigo(), tipo.sigla(), numero, ano,
                        tipo.sigla() + " " + numero + "/" + ano, l.ementa(), situacoes.get(l.codigo()), null, l.data(), i + 1, i == 0,
                        BASE + l.visao() + "/" + l.documento() + "?OpenDocument", provs.get(l.codigo())));
                autorias++;
            }
        }
        porDeputado.values().forEach(lista -> lista.sort(Comparator.comparing(
                (Proposicao p) -> p.dataApresentacao() == null ? "" : p.dataApresentacao()).reversed().thenComparing(Proposicao::idFonte)));
        ligacao.gravar(ctx, "alerj");
        System.out.println("alerj: " + porCodigo.size() + " proposições (" + situacoes.size() + " com situação) e " + autorias
                + " autorias em " + porDeputado.size() + " deputados; " + semPerfil.size() + " nome(s) de autor sem perfil de deputado");
        return porDeputado;
    }

    /** Proposições do cadastro em cache, por código. */
    private static Map<String, Linha> cadastro(Contexto ctx, Map<String, Prov> provs) {
        Map<String, Linha> porCodigo = new LinkedHashMap<>();
        int anoAtual = ctx.hoje().getYear();
        for (Tipo tipo : TIPOS) {
            for (int ano = ANO_INICIAL; ano <= anoAtual; ano++) {
                ler(ctx, tipo, ano + tipo.codigo(), porCodigo, provs);
            }
        }
        return porCodigo;
    }

    /** Situação de cada proposição com tramitação em cache. Sem a tramitação, a proposição fica sem situação. */
    private static Map<String, String> situacoes(Contexto ctx, Set<String> codigos) {
        Map<String, String> situacoes = new HashMap<>();
        for (String prefixo : prefixosDaTramitacao(codigos)) {
            lerTramitacao(ctx, prefixo, codigos, situacoes);
        }
        return situacoes;
    }

    private static void lerTramitacao(Contexto ctx, String prefixo, Set<String> codigos, Map<String, String> situacoes) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alerj", caminhoDaTramitacao(prefixo));
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return;
        }
        String html;
        try {
            html = Texto.lerArquivo(Coleta.caminho(ctx, arq));
        } catch (Exception e) {
            System.err.println("alerj: erro ao ler " + caminhoDaTramitacao(prefixo) + ": " + e.getMessage());
            return;
        }
        if (linhasDaTramitacao(html) >= LIMITE_DA_PESQUISA && prefixo.length() < 11) {
            // Resposta cortada no limite: valem as consultas divididas, e a proposição que elas não trazem fica sem situação.
            for (int d = 0; d <= 9; d++) {
                lerTramitacao(ctx, prefixo + d, codigos, situacoes);
            }
            return;
        }
        Map<String, List<Andamento>> porCodigo = new LinkedHashMap<>();
        for (Andamento a : andamentos(html, ctx.hoje())) {
            // A pesquisa é por texto: a linha que só cita o prefixo é de outra proposição, com a tramitação incompleta.
            if (a.codigo().startsWith(prefixo) && codigos.contains(a.codigo())) {
                porCodigo.computeIfAbsent(a.codigo(), k -> new ArrayList<>()).add(a);
            }
        }
        porCodigo.forEach((codigo, andamentos) -> {
            String situacao = situacao(andamentos);
            if (situacao != null) {
                situacoes.put(codigo, situacao);
            }
        });
    }

    /**
     * Situação pela tramitação, na ordem: o resultado final que a Assembleia registra ("Lei 10387/2024"); o último
     * andamento com data; e, na proposição sem nenhum andamento datado, a distribuição que aguarda parecer.
     * A fonte não tem campo de situação. Na visão, as linhas sem data ficam depois das datadas, fora da ordem do tempo:
     * por isso a distribuição pendente só vale quando não há andamento com data.
     */
    static String situacao(List<Andamento> andamentos) {
        Andamento resultado = null;
        Andamento ultimo = null;
        Andamento pendente = null;
        for (Andamento a : andamentos) {
            boolean temTexto = !a.texto().equals(a.tipo());
            if (RESULTADO_FINAL.equals(a.tipo()) && temTexto && (resultado == null || naoAntes(a, resultado))) {
                resultado = a;
            }
            if (a.data() != null && (ultimo == null || !a.data().isBefore(ultimo.data()))) {
                ultimo = a;
            }
            if (a.data() == null && a.aguardaParecer()) {
                pendente = a;
            }
        }
        Andamento escolhido = resultado != null ? resultado : ultimo != null ? ultimo : pendente;
        return escolhido == null ? null : Guarda.sanitizar(escolhido.texto());
    }

    private static boolean naoAntes(Andamento a, Andamento b) {
        return a.data() == null || b.data() == null || !a.data().isBefore(b.data());
    }

    /**
     * Andamentos da página de resultado, na ordem da visão: as linhas de cada proposição vêm juntas, depois do cadastro
     * dela. A linha sem código ("Tramitação de Autógrafo; Envio ao Poder Executivo") é da proposição da linha anterior.
     * Data fora da legislatura ou depois de hoje (um "09/25/0225" na fonte) fica nula.
     */
    static List<Andamento> andamentos(String html, LocalDate hoje) {
        List<Andamento> lista = new ArrayList<>();
        String codigoAtual = null;
        Matcher linha = LINHA.matcher(html);
        while (linha.find()) {
            List<String> celulas = new ArrayList<>();
            Matcher celula = CELULA.matcher(linha.group(1));
            while (celula.find()) {
                String texto = limpar(celula.group(1));
                if (texto != null && !texto.isBlank()) {
                    celulas.add(texto.strip());
                }
            }
            if (celulas.isEmpty()) {
                continue;
            }
            String[] partes = celulas.getFirst().split("=>");
            String codigo = null;
            for (int i = 1; i < partes.length && codigo == null; i++) {
                if (CODIGO.matcher(partes[i].strip()).matches()) {
                    codigo = partes[i].strip();
                }
            }
            // Linha do cadastro: ementa, código e as comissões de destino entre chaves.
            if (celulas.getFirst().contains("{")) {
                codigoAtual = codigo != null ? codigo : codigoAtual;
                continue;
            }
            if (codigo != null) {
                codigoAtual = codigo;
            }
            if (codigoAtual == null) {
                continue;
            }
            String tipo = partes[0].strip();
            List<String> resto = new ArrayList<>();
            boolean semParecer = false;
            for (int i = 1; i < partes.length; i++) {
                String parte = partes[i].strip();
                semParecer |= parte.equals("Parecer:");
                if (parte.isEmpty() || parte.equals(codigoAtual) || parte.endsWith(":") || PROPOSICAO_NUMERADA.matcher(parte).matches()) {
                    continue;
                }
                resto.add(parte);
            }
            String texto = resto.isEmpty() ? tipo : tipo + ": " + String.join("; ", resto);
            boolean distribuicao = tipo.equals("Distribuição") || tipo.equals("Redistribuição");
            lista.add(new Andamento(codigoAtual, tipo, texto, data(celulas, hoje), distribuicao && semParecer));
        }
        return lista;
    }

    /**
     * A visão mostra a data em MM/DD/AAAA. Em parte das distribuições, a data do parecer é texto digitado, em dia e mês:
     * "16/9/2026" e "13/11/2026". Sem os dois dígitos, ou com o primeiro campo acima de 12, vale dia e mês.
     */
    private static LocalDate data(List<String> celulas, LocalDate hoje) {
        for (int i = 1; i < celulas.size(); i++) {
            Matcher m = DATA_DO_ANDAMENTO.matcher(celulas.get(i));
            if (!m.matches()) {
                continue;
            }
            int primeiro = Integer.parseInt(m.group(1));
            int segundo = Integer.parseInt(m.group(2));
            boolean diaEMes = m.group(1).length() < 2 || m.group(2).length() < 2 || primeiro > 12;
            try {
                LocalDate data = LocalDate.of(Integer.parseInt(m.group(3)), diaEMes ? segundo : primeiro, diaEMes ? primeiro : segundo);
                return data.getYear() < ANO_INICIAL || data.isAfter(hoje) ? null : data;
            } catch (DateTimeException e) {
                return null;
            }
        }
        return null;
    }

    /** Linhas de resultado da pesquisa: uma por documento. */
    static int linhasDaTramitacao(String html) {
        int linhas = 0;
        Matcher m = Pattern.compile("\\?OpenDocument").matcher(html);
        while (m.find()) {
            linhas++;
        }
        return linhas;
    }

    private static void ler(Contexto ctx, Tipo tipo, String prefixo, Map<String, Linha> porCodigo, Map<String, Prov> provs) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alerj", caminho(tipo, prefixo));
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return;
        }
        List<Linha> linhas;
        try {
            linhas = linhas(Texto.lerArquivo(Coleta.caminho(ctx, arq)));
        } catch (Exception e) {
            System.err.println("alerj: erro ao ler " + caminho(tipo, prefixo) + ": " + e.getMessage());
            return;
        }
        Prov prov = Prov.de(FONTE, url(tipo, prefixo), arq);
        for (Linha l : linhas) {
            if (porCodigo.putIfAbsent(l.codigo(), l) == null) {
                provs.put(l.codigo(), prov);
            }
        }
        if (linhas.size() >= LIMITE_DA_PESQUISA && prefixo.length() < 11) {
            for (int d = 0; d <= 9; d++) {
                ler(ctx, tipo, prefixo + d, porCodigo, provs);
            }
        }
    }

    /** Linhas da página de resultado: código com link, ementa (antes de "=>"), data em MM/DD/AAAA e autores separados por vírgula. */
    static List<Linha> linhas(String html) {
        List<Linha> lista = new ArrayList<>();
        Matcher linha = LINHA.matcher(html);
        while (linha.find()) {
            Matcher link = LINK.matcher(linha.group(1));
            if (!link.find()) {
                continue;
            }
            List<String> celulas = new ArrayList<>();
            Matcher celula = CELULA.matcher(linha.group(1));
            while (celula.find()) {
                celulas.add(celula.group(1));
            }
            if (celulas.size() < 6) {
                continue;
            }
            String ementa = limpar(celulas.get(3));
            if (ementa != null && ementa.contains("=>")) {
                ementa = ementa.substring(0, ementa.indexOf("=>")).strip();
            }
            Matcher data = DATA_US.matcher(limpar(celulas.get(4)) == null ? "" : limpar(celulas.get(4)));
            String iso = data.find() ? data.group(3) + "-" + data.group(1) + "-" + data.group(2) : null;
            List<String> autores = new ArrayList<>();
            String nomes = limpar(celulas.get(5));
            if (nomes != null) {
                for (String nome : nomes.split(",")) {
                    String n = nome.strip();
                    if (!n.isEmpty()) {
                        autores.add(n);
                    }
                }
            }
            lista.add(new Linha(link.group(3), link.group(1), link.group(2),
                    ementa == null || ementa.isEmpty() ? null : Guarda.sanitizar(ementa), iso, autores));
        }
        return lista;
    }

    /** Nome do autor como chave (AutoriaPorNome). */
    static String chave(String nome) {
        return AutoriaPorNome.chave(nome);
    }

    private static String limpar(String html) {
        return Texto.semEntidades(html.replaceAll("(?is)<br\\s*/?>", " ").replaceAll("(?s)<[^>]+>", " "));
    }

    static String url(Tipo tipo, String prefixo) {
        return BASE + tipo.visao() + "?SearchView&Query=FIELD%20prop_cod_prop%20CONTAINS%20" + prefixo + "*&SearchMax=0&SearchOrder=4";
    }

    static String urlDaTramitacao(String prefixo) {
        return BASE + VISAO_DA_TRAMITACAO + "?SearchView&Query=" + prefixo + "*&SearchMax=0&SearchOrder=4";
    }

    private static String caminhoDaTramitacao(String prefixo) {
        return "tramitacoes/" + prefixo + ".html";
    }

    private static String caminho(Tipo tipo, String prefixo) {
        return "proposicoes/" + tipo.sigla() + "-" + prefixo + ".html";
    }
}
