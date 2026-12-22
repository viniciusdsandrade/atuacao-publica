package etl.fontes;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Ligacao;
import etl.Registros.FonteUsada;
import etl.Registros.Prov;
import etl.Registros.Voto;
import etl.Texto;
import tools.jackson.databind.JsonNode;

/**
 * Votações nominais do plenário da ALESP (ADR-0102). A API do processo legislativo lista as votações de cada ano, e cada
 * uma aponta para o relatório do painel, em PDF. O relatório do gerador FortesReport traz cada texto na sua posição, sem
 * compressão: o ETL lê o nome, o partido e o voto pelas colunas da tabela e confere a contagem com os totais do próprio
 * relatório. O cache guarda só o que foi lido, em JSON.
 */
final class AlespPlenario {

    static final String FONTE = "alesp-plenario-votacoes";
    /**
     * Só os relatórios deste host são pedidos: o endereço vem da API. A pasta muda: a votação de 2026-12-01 saiu em
     * {@code /legis/docs/}, e as anteriores em {@code /repositorio/ementario/votacoes/} (ADR-0122).
     */
    static final String HOST_PDF = "https://www.al.sp.gov.br/";
    static final String NAO_VOTOU = "Não votou";
    static final String PRESIDENTE = "Presidente";
    static final String LICENCIADO = "Licenciado";
    /** Votos que contam como registrados, como na Câmara. */
    static final Set<String> REGISTRADOS = Set.of("Sim", "Não", "Abstenção", "Obstrução");

    /**
     * Grafias do relatório que não são o nome do perfil, conferidas deputado a deputado: em nenhum relatório a grafia
     * aparece junto com o nome do perfil, e o partido é o mesmo. Fabiana Barroso e Monica da Mandata Ativista estão na
     * biografia oficial do perfil. Os nomes com "Lula" são os da campanha de 2022.
     */
    static final Map<String, String> GRAFIAS = Map.ofEntries(
            Map.entry("LUIZ FERNANDO", "300545"),
            Map.entry("PROF BEBEL", "300640"),
            Map.entry("JORGE WILSON", "300549"),
            Map.entry("GIL DINIZ", "300627"),
            Map.entry("CARLA S MORANDO", "300614"),
            Map.entry("MONICA PRETAS", "300637"),
            Map.entry("MONICA DA MANDATA ATIVISTA", "300637"),
            Map.entry("LUIZ C MARCOLINO", "300514"),
            Map.entry("PAULA B FEMINISTA", "300678"),
            Map.entry("ALEX DE MADUREIRA", "300608"),
            Map.entry("EMIDIO LULA DE SOUZA", "300395"),
            Map.entry("ENIO LULA TATTO", "300440"),
            Map.entry("JOSE AMERICO LULA", "300544"),
            Map.entry("MARCIA LULA LIA", "300534"),
            Map.entry("PAULO LULA FIORILO", "300638"),
            Map.entry("TEONILIO BARBA LULA", "300584"),
            Map.entry("FABIANA BARROSO", "300669"));

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    /** Um texto posicionado: "BT /F2 8 Tf 42.75 693.75 Td (ÁTILA JACOMUSSI) Tj ET". */
    private static final Pattern TRECHO = Pattern.compile(
            "BT\\s*/F\\d+\\s+[\\d.]+\\s+Tf\\s*([\\d.]+)\\s+([\\d.]+)\\s+Td\\s*\\(((?:\\\\.|[^\\\\)])*)\\)\\s*Tj\\s*ET");
    private static final Pattern ESCAPE = Pattern.compile("\\\\([0-7]{1,3}|[\\s\\S])");
    private static final Pattern NAO_ALFANUMERICO = Pattern.compile("[^A-Z0-9 ]");
    private static final Pattern ESPACOS = Pattern.compile("\\s+");
    /** Colunas da tabela, em pontos: marca (L, G, P), nome, partido e voto, à esquerda e à direita. */
    private static final double[][] COLUNAS = {{31.5, 42.75, 181.5, 232.5}, {312.0, 323.25, 462.0, 513.0}};
    private static final double COLUNA_RESULTADO = 181.5;
    /** O voto sai 0,75 ponto abaixo do nome, na mesma linha. */
    private static final double MESMA_LINHA = 1.5;
    private static final double MESMA_COLUNA = 1.0;

    private AlespPlenario() {
    }

    record Trecho(double x, double y, String texto) {
    }

    /** Linha da tabela: a marca do relatório (L, G ou P, quando há), o nome, o partido na data e o voto, como na fonte. */
    record VotoLido(String marca, String nome, String partido, String voto) {
    }

    /** Relatório lido. Fora do formato do FortesReport, lido é false e não há votos. */
    record Relatorio(boolean lido, String resultado, List<VotoLido> votos) {
    }

    static void fetch(Contexto ctx, Coleta coleta, int anoInicial) throws IOException, InterruptedException {
        for (int ano = anoInicial; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo lista = coleta.obterOpcional(Alesp.API + "/votacao/" + ano, arquivoDaLista(ano), "application/json",
                    politicaDaLista(ano, ctx.hoje()));
            if (lista == null || !Files.exists(Coleta.caminho(ctx, lista))) {
                continue;
            }
            for (JsonNode v : Json.ler(Coleta.caminho(ctx, lista))) {
                String url = Json.texto(v, "urlArquivoPrincipal");
                if (coleta.orcamentoExaurido()) {
                    return;
                }
                if (relatorio(url)) {
                    // O relatório não muda depois de publicado.
                    coleta.obterDerivado(url, arquivoDoRelatorio(url), "application/pdf", Politica.SE_AUSENTE, AlespPlenario::derivar);
                }
            }
        }
    }

    /** Endereço de relatório que a coleta pede e a normalização lê: do host da ALESP, em qualquer pasta. */
    static boolean relatorio(String url) {
        return url != null && url.startsWith(HOST_PDF);
    }

    /**
     * A lista do ano aberto renova todo dia. A de ano fechado renova uma vez por semana: a fonte inclui votação antiga
     * depois, como a de 2024-04-16, que entrou na lista de 2024 depois de 2026-11-30 (ADR-0123).
     */
    static Politica politicaDaLista(int ano, LocalDate hoje) {
        return Politica.porAno(ano, hoje) == Politica.SEMPRE ? Politica.SEMPRE : Politica.SEMANAL;
    }

    static String arquivoDaLista(int ano) {
        return "plenario/votacoes-" + ano + ".json";
    }

    static String arquivoDoRelatorio(String url) {
        String nome = url.substring(url.lastIndexOf('/') + 1);
        return "plenario/relatorios/" + (nome.endsWith(".pdf") ? nome.substring(0, nome.length() - 4) : nome) + ".json";
    }

    static void derivar(Path baixado, Path destino) throws IOException {
        byte[] bytes;
        if (baixado.getFileName().toString().endsWith(".gz")) {
            try (var in = new GZIPInputStream(Files.newInputStream(baixado))) {
                bytes = in.readAllBytes();
            }
        } else {
            bytes = Files.readAllBytes(baixado);
        }
        Json.gravar(destino, ler(bytes));
    }

    /**
     * Lê o relatório. O relatório de outro gerador fica marcado como não lido, sem falha: não muda e não há o que tentar de
     * novo. No formato conhecido, a tabela sem linha, a linha sem voto ou a contagem diferente dos totais impressos falham,
     * e nada vai para o cache: é o que acontece se o relatório mudar.
     */
    static Relatorio ler(byte[] pdf) throws IOException {
        String conteudo = new String(pdf, StandardCharsets.ISO_8859_1);
        if (!conteudo.startsWith("%PDF-1.2") || !conteudo.contains("FortesReport")) {
            return new Relatorio(false, null, List.of());
        }
        List<Trecho> trechos = new ArrayList<>();
        Matcher m = TRECHO.matcher(conteudo);
        while (m.find()) {
            trechos.add(new Trecho(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), literal(m.group(3))));
        }
        double topo = trechos.stream().filter(t -> t.texto().equals("Parlamentar")).mapToDouble(Trecho::y).max()
                .orElseThrow(() -> new IOException("relatório sem a tabela de votos"));
        List<VotoLido> votos = new ArrayList<>();
        double base = topo;
        for (double[] col : COLUNAS) {
            for (Trecho nome : trechos) {
                if (Math.abs(nome.x() - col[1]) >= MESMA_COLUNA || nome.y() >= topo || limpo(nome.texto()) == null) {
                    continue;
                }
                String voto = naLinha(trechos, col[3], nome.y());
                if (voto == null) {
                    throw new IOException("linha sem voto: " + limpo(nome.texto()));
                }
                votos.add(new VotoLido(naLinha(trechos, col[0], nome.y()), limpo(nome.texto()), naLinha(trechos, col[2], nome.y()), voto));
                base = Math.min(base, nome.y());
            }
        }
        if (votos.isEmpty()) {
            throw new IOException("tabela de votos vazia");
        }
        conferirTotais(trechos, votos);
        String resultado = null;
        for (Trecho t : trechos) {
            if (Math.abs(t.x() - COLUNA_RESULTADO) < MESMA_COLUNA && t.y() < base - MESMA_LINHA && limpo(t.texto()) != null) {
                resultado = limpo(t.texto());
            }
        }
        return new Relatorio(true, resultado, votos);
    }

    /** Os totais impressos ao pé do relatório ("Votos Sim 53") têm de bater com as linhas lidas. */
    private static void conferirTotais(List<Trecho> trechos, List<VotoLido> votos) throws IOException {
        Map<String, String> rotulos = Map.of("Votos Sim", "Sim", "Votos Não", "Não", "Abstenção", "Abstenção");
        for (Trecho t : trechos) {
            String voto = rotulos.get(t.texto());
            if (voto == null || t.x() > COLUNAS[0][1]) {
                continue;
            }
            String impresso = null;
            for (Trecho n : trechos) {
                if (n.x() > 110 && n.x() < 130 && Math.abs(n.y() - t.y()) < MESMA_LINHA) {
                    impresso = limpo(n.texto());
                }
            }
            long lidos = votos.stream().filter(v -> voto.equals(v.voto())).count();
            if (impresso == null || !impresso.equals(Long.toString(lidos))) {
                throw new IOException("total de \"" + t.texto() + "\" no relatório (" + impresso + ") difere das linhas lidas (" + lidos + ")");
            }
        }
    }

    private static String naLinha(List<Trecho> trechos, double x, double y) {
        for (Trecho t : trechos) {
            if (Math.abs(t.x() - x) < MESMA_COLUNA && Math.abs(t.y() - y) < MESMA_LINHA) {
                return limpo(t.texto());
            }
        }
        return null;
    }

    /** Texto da string literal do PDF: escapes e octais viram bytes, lidos em Windows-1252 (WinAnsiEncoding). */
    static String literal(String bruto) {
        Matcher m = ESCAPE.matcher(bruto);
        StringBuilder bytes = new StringBuilder();
        int fim = 0;
        while (m.find()) {
            bytes.append(bruto, fim, m.start());
            String e = m.group(1);
            char c = e.charAt(0);
            if (Character.isDigit(c)) {
                bytes.append((char) Integer.parseInt(e, 8));
            } else {
                switch (c) {
                    case 'n' -> bytes.append('\n');
                    case 'r' -> bytes.append('\r');
                    case 't' -> bytes.append('\t');
                    case 'b' -> bytes.append('\b');
                    case 'f' -> bytes.append('\f');
                    case '\r', '\n' -> { }
                    default -> bytes.append(c);
                }
            }
            fim = m.end();
        }
        bytes.append(bruto.substring(fim));
        return new String(bytes.toString().getBytes(StandardCharsets.ISO_8859_1), WINDOWS_1252);
    }

    /** Sem espaço duplo nem espaço rígido. Vazio, null. */
    private static String limpo(String texto) {
        return Texto.vazioParaNulo(ESPACOS.matcher(texto.replace(' ', ' ')).replaceAll(" "));
    }

    /** Chave do nome: sem acento, sem pontuação, em maiúsculas. */
    static String chave(String nome) {
        String n = Texto.normalizarNome(nome);
        return n == null ? null : ESPACOS.matcher(NAO_ALFANUMERICO.matcher(n).replaceAll(" ")).replaceAll(" ").strip();
    }

    /**
     * Voto de cada deputado nas votações nominais do plenário. Licenciado não estava em exercício e fica de fora. "---" é
     * voto não registrado: do presidente da sessão, que não vota por regra, sai como "Presidente"; dos demais, "Não votou".
     * A participação conta só estas votações; o voto em comissão fica só no bloco de votos.
     *
     * @param matriculaPorNome chave do nome (ver {@link #chave}) para a matrícula; null na chave de mais de um deputado
     */
    static void votosDoPlenario(Contexto ctx, Map<String, Alesp.Acumulado> acumulados, Map<String, String> matriculaPorNome,
                                int anoInicial) {
        int votacoes = 0;
        int naoLidos = 0;
        Map<String, Integer> semPerfil = new TreeMap<>();
        Ligacao ligacao = new Ligacao(FONTE, "votos");
        for (int ano = anoInicial; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo lista = Coleta.metadados(ctx, "alesp", arquivoDaLista(ano));
            if (lista == null || !Files.exists(Coleta.caminho(ctx, lista))) {
                continue;
            }
            FonteUsada fonteLista = FonteUsada.de(FONTE, lista);
            Prov provParticipacao = Prov.de(FONTE, lista.url(), lista);
            for (JsonNode v : Json.ler(Coleta.caminho(ctx, lista))) {
                String url = Json.texto(v, "urlArquivoPrincipal");
                String data = Json.texto(v, "dataSessao");
                Coleta.Arquivo arq = !relatorio(url) ? null : Coleta.metadados(ctx, "alesp", arquivoDoRelatorio(url));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq)) || data == null || data.length() < 10) {
                    continue;
                }
                JsonNode rel = Json.ler(Coleta.caminho(ctx, arq));
                if (!rel.path("lido").asBoolean(false)) {
                    naoLidos++;
                    continue;
                }
                votacoes++;
                String dia = data.substring(0, 10);
                String id = "plenario-" + arquivoDoRelatorio(url).substring("plenario/relatorios/".length()).replace(".json", "");
                String proposicao = proposicao(v);
                String descricao = Texto.vazioParaNulo(Json.texto(v, "descricao"));
                String resultado = Json.texto(rel, "resultado");
                if (descricao == null) {
                    descricao = Json.texto(v, "tituloSessao");
                }
                if (resultado != null) {
                    descricao = descricao == null ? resultado : descricao + " (" + resultado + ")";
                }
                Prov prov = Prov.de(FONTE, url, arq);
                Set<String> jaContados = new HashSet<>();
                for (JsonNode linha : rel.path("votos")) {
                    String nome = Json.texto(linha, "nome");
                    String texto = Json.texto(linha, "voto");
                    if (LICENCIADO.equals(texto)) {
                        continue;
                    }
                    String c = chave(nome);
                    String matricula = GRAFIAS.containsKey(c) ? GRAFIAS.get(c) : matriculaPorNome.get(c);
                    Alesp.Acumulado ac = ligacao.contar(dia, matricula == null ? null : acumulados.get(matricula));
                    if (ac == null) {
                        semPerfil.merge(nome, 1, Integer::sum);
                        continue;
                    }
                    if (!jaContados.add(matricula)) {
                        continue;
                    }
                    String voto = !"---".equals(texto) ? texto : "P".equals(Json.texto(linha, "marca")) ? PRESIDENTE : NAO_VOTOU;
                    ac.votos.add(new Voto(id, dia, "Plenário", proposicao, descricao, voto, Json.texto(linha, "partido"), null, null,
                            null, prov));
                    ac.fontes.computeIfAbsent("votos", k -> new ArrayList<>()).add(fonteLista);
                    ac.fontes.computeIfAbsent("participacao_votacoes", k -> new ArrayList<>()).add(fonteLista);
                    ac.provParticipacao.put(dia.substring(0, 4), provParticipacao);
                    int[] cont = ac.participacao.computeIfAbsent(dia.substring(0, 4), k -> new int[2]);
                    cont[0]++;
                    if (REGISTRADOS.contains(voto)) {
                        cont[1]++;
                    }
                    ac.porTipo.computeIfAbsent(dia.substring(0, 4), k -> new TreeMap<>()).merge(voto, 1, Integer::sum);
                }
            }
        }
        for (Alesp.Acumulado ac : acumulados.values()) {
            ac.votos.sort(Comparator.comparing(Voto::data).reversed());
        }
        ligacao.gravar(ctx, "alesp");
        System.out.println("alesp: " + votacoes + " votações nominais de plenário lidas; relatórios fora do formato: " + naoLidos
                + "; nomes sem perfil: " + semPerfil.size() + " " + semPerfil);
    }

    /** Proposições votadas, pelas listas do cache. */
    static Set<String> votadas(Contexto ctx, int anoInicial) {
        Set<String> votadas = new HashSet<>();
        for (int ano = anoInicial; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo lista = Coleta.metadados(ctx, "alesp", arquivoDaLista(ano));
            if (lista != null && Files.exists(Coleta.caminho(ctx, lista))) {
                for (JsonNode v : Json.ler(Coleta.caminho(ctx, lista))) {
                    String proposicao = proposicao(v);
                    if (proposicao != null) {
                        votadas.add(proposicao);
                    }
                }
            }
        }
        return votadas;
    }

    /** "PL 407/2026", pela natureza da propositura. Sem número ou sem ano, null. */
    static String proposicao(JsonNode votacao) {
        Integer numero = Json.inteiro(votacao, "numeroProposicao");
        Integer ano = Json.inteiro(votacao, "anoProposicao");
        String tipo = Json.texto(votacao, "idTipoProposicao");
        if (numero == null || ano == null || tipo == null) {
            return null;
        }
        return Alesp.natureza(tipo).sigla() + " " + numero + "/" + ano;
    }

    /** Índice da chave do nome para a matrícula, com null na chave de mais de um deputado. */
    static void indexar(Map<String, String> indice, String nome, String matricula) {
        String c = chave(nome);
        if (c == null || c.isEmpty()) {
            return;
        }
        String antes = indice.putIfAbsent(c, matricula);
        if (antes != null && !antes.equals(matricula)) {
            indice.put(c, null);
        }
    }
}
