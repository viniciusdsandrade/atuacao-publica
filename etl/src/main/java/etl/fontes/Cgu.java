package etl.fontes;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Csv;
import etl.Fonte;
import etl.Guarda;
import etl.Json;
import etl.Meta;
import etl.Registros.Prov;
import etl.Texto;
import tools.jackson.databind.JsonNode;

/**
 * Arquivos abertos do Portal da Transparência, sem chave.
 * Cartão de pagamento e viagens da Presidência da República (ADR-0010): `download-de-dados/cpgf/{AAAAMM}` (um ZIP por mês)
 * e `download-de-dados/viagens/{ano}` (um ZIP por ano). O ETL soma por mês e categoria. Nenhum lançamento individual é
 * publicado: os arquivos trazem nome de portador, de favorecido e de viajante.
 * Emendas parlamentares individuais (ADR-0030): `download-de-dados/emendas-parlamentares/UNICO`, um ZIP com todo o histórico.
 * O mesmo ZIP diz quem recebeu o dinheiro de cada uma (ADR-0159).
 * Apoio a emendas de comissão e de relator (ADR-0186): `download-de-dados/apoiamento-emendas-parlamentares-documentos/{ano}`.
 */
public final class Cgu implements Fonte {

    public static final String FONTE_ID = "cgu-portal-arquivos";
    public static final String PORTAL = "https://portaldatransparencia.gov.br/download-de-dados";
    /** Órgão superior Presidência da República e o órgão Presidência da República, no SIAFI. */
    static final String ORGAO_SUPERIOR = "20000";
    static final String ORGAO = "20101";
    static final String ENTE = "BR";
    static final String REALIZADA = "Realizada";

    static final String EMENDAS_URL = PORTAL + "/emendas-parlamentares/UNICO";
    static final String EMENDAS_CAMINHO = "emendas/EmendasParlamentares.zip";
    static final String EMENDAS_CSV = "EmendasParlamentares.csv";
    static final String RECEBEDORES_CSV = "EmendasParlamentares_PorFavorecido.csv";
    static final String APOIOS_URL = PORTAL + "/apoiamento-emendas-parlamentares-documentos/";
    /** Primeiro orçamento com apoio informado pelo Congresso Nacional. */
    static final int PRIMEIRO_ANO_DE_APOIO = 2020;
    /** Primeiro orçamento coberto: o de 2019, início da cobertura federal (ADR-0135). */
    static final int PRIMEIRO_ANO_DE_EMENDA = 2019;
    /** Só a emenda individual tem um parlamentar como autor. Bancada, comissão e relator ficam fora (ADR-0030). */
    static final String TIPO_INDIVIDUAL = "Emenda Individual";
    /** A de bancada estadual tem as mesmas páginas da individual, sem ligação com parlamentar (ADR-0187). */
    public static final String TIPO_BANCADA = "Emenda de Bancada";
    /** Tipos sem um parlamentar como autor, somados por autor e orçamento. */
    private static final Map<String, String> TIPOS_COLETIVOS = Map.of(TIPO_BANCADA, "bancada", "Emenda de Comissão", "comissao", "Emenda de Relator", "relator");
    /** Ano do orçamento, código do autor e número, sempre com quatro algarismos cada. */
    private static final Pattern CODIGO_DE_EMENDA = Pattern.compile("[0-9]{12}");
    /** Têm CNPJ, mas a razão social é o nome da pessoa. */
    private static final Set<String> NATUREZAS_DE_PESSOA = Set.of("Empresário (Individual)", "Produtor Rural (Pessoa Física)");

    /** Soma de um mês, por categoria. */
    public record Agregado(String ente, int ano, int mes, String categoria, BigDecimal valor, int quantidade,
                           @JsonUnwrapped Prov prov) {
    }

    /**
     * Emenda individual ao Orçamento da União, com os valores como o Portal da Transparência publica.
     * autorNaFonte vem preenchido só quando o nome do autor na linha difere do nome mais frequente do código do autor:
     * grafia diferente ou emenda de ex-parlamentar indicada por outro, como a fonte escreve.
     */
    public record Emenda(int ano, String tipo, String codigo, String numero, String autorNaFonte, String localidade,
                         String funcao, String subfuncao, String programa, String acao, BigDecimal valorEmpenhado,
                         BigDecimal valorLiquidado, BigDecimal valorPago, BigDecimal restosInscritos,
                         BigDecimal restosCancelados, BigDecimal restosPagos, @JsonUnwrapped Prov prov) {
    }

    /** Emendas de um autor, pelo código do autor na fonte, com os nomes como a fonte os escreve. */
    public record AutorDeEmendas(String codigo, List<String> nomes, List<Emenda> emendas) {
    }

    /** Empresa, entidade ou órgão que recebeu dinheiro de uma emenda, com a soma dos pagamentos. Órgão federal vem sem CNPJ. */
    public record Recebedor(String tipo, String cnpj, String nome, String natureza, String uf, String municipio, BigDecimal valor,
                            String ultimoPagamento) {
    }

    /** Quem recebeu de uma emenda. De pessoa e de quem a fonte não identifica por CNPJ, só a quantidade e a soma. */
    public record RecebedoresDaEmenda(String codigo, List<Recebedor> recebedores, int pessoas, BigDecimal valorDasPessoas,
                                      BigDecimal valorSemCnpj) {
    }

    public record RecebedoresDoAutor(String codigo, List<RecebedoresDaEmenda> emendas) {
    }

    /**
     * Parlamentar que o Congresso Nacional informou como apoiador de um empenho. informadoEm é o dia em que o apoio foi
     * registrado, e não o da emenda: os de 2020 são de 2025. O código é o mesmo do autor de emenda individual.
     */
    public record Apoiador(String codigo, String nome, String informadoEm, boolean retirado) {
    }

    /**
     * Empenho de emenda de comissão (RP8) ou de relator (RP9), com quem apoiou (ADR-0186). O valor é o do empenho inteiro: a
     * fonte não divide entre os apoiadores. O cancelado não é descontado, porque na fonte ele chega a passar do empenhado.
     * Recebedor sem CNPJ fica sem nome.
     */
    public record EmpenhoApoiado(String empenho, String codigo, int ano, String tipo, String autor, String orgao, String acao, String cnpj, String nome,
                                 String natureza, String uf, String municipio, BigDecimal empenhado, BigDecimal cancelado, BigDecimal pago,
                                 List<Apoiador> apoiadores) {
    }

    /** Apoios de um orçamento, que é um arquivo da fonte. */
    public record ApoiosDoAno(int ano, List<EmpenhoApoiado> empenhos, @JsonUnwrapped Prov prov) {
    }

    /** Natureza jurídica e sede de quem já recebeu alguma emenda, pelo CNPJ. O arquivo dos apoios não traz a natureza. */
    record Sede(String natureza, String uf, String municipio) {
    }

    @Override
    public String nome() {
        return "cgu";
    }

    /** Meses de mandato presidencial já iniciados, desde o início da cobertura (contrib/mandatos.yaml). */
    static List<YearMonth> meses(Contexto ctx) {
        TreeSet<YearMonth> meses = new TreeSet<>();
        for (JsonNode regra : Json.lerYaml(ctx.contrib().resolve("mandatos.yaml"))) {
            if ("presidente".equals(Json.texto(regra, "cargo"))) {
                meses.addAll(TceSp.meses(LocalDate.parse(Json.texto(regra, "inicio")), LocalDate.parse(Json.texto(regra, "fim")), ctx.hoje(),
                        Camara.INICIO_DA_COBERTURA_FEDERAL));
            }
        }
        return new ArrayList<>(meses);
    }

    static String caminhoCartao(YearMonth mes) {
        return "cpgf/" + mes.getYear() + String.format("%02d", mes.getMonthValue()) + ".zip";
    }

    static String urlCartao(YearMonth mes) {
        return PORTAL + "/cpgf/" + mes.getYear() + String.format("%02d", mes.getMonthValue());
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        List<YearMonth> meses = meses(ctx);
        TreeSet<Integer> anos = new TreeSet<>();
        for (YearMonth mes : meses) {
            // Mês ainda não publicado responde 403: fica um marcador vazio, renovado pelo rodízio semanal.
            coleta.obterOuVazio(urlCartao(mes), caminhoCartao(mes), "application/zip", TceSp.politica(mes, ctx.hoje()));
            anos.add(mes.getYear());
        }
        for (int ano : anos) {
            // O ZIP anual de viagens passa de 150 MB; só as linhas da Presidência ficam no cache.
            coleta.obterDerivado(PORTAL + "/viagens/" + ano, "viagens/" + ano + "-presidencia.csv", "application/zip",
                    Politica.porAnoSemanal(ano, ctx.hoje()), (zip, destino) -> filtrarViagens(zip, destino));
        }
        // Emendas: um ZIP de cerca de 30 MB, regerado a cada dia, com todo o histórico. Renova uma vez por semana, em rodízio.
        // Falha aqui deixa a fonte parcial, sem derrubar cartão e viagens.
        Coleta.Arquivo copia = Coleta.metadados(ctx, "cgu", EMENDAS_CAMINHO);
        Path anterior = copia == null || copia.bytes() == 0 ? null : Coleta.caminho(ctx, copia);
        coleta.obterConferido(EMENDAS_URL, EMENDAS_CAMINHO, "application/zip", Politica.SEMANAL, baixado -> conferirEmendas(baixado, anterior));
        for (int ano = PRIMEIRO_ANO_DE_APOIO; ano <= ctx.hoje().getYear(); ano++) {
            // O Congresso ainda informa apoio de orçamento antigo: todos os anos renovam. O ano sem arquivo fica vazio.
            int orcamento = ano;
            Coleta.Arquivo doAno = Coleta.metadados(ctx, "cgu", caminhoDosApoios(ano));
            Path apoiosAnteriores = doAno == null || doAno.bytes() == 0 ? null : Coleta.caminho(ctx, doAno);
            coleta.obterOuVazioConferido(APOIOS_URL + ano, caminhoDosApoios(ano), "application/zip", Politica.SEMANAL,
                    baixado -> conferirApoios(baixado, apoiosAnteriores, orcamento));
        }
        coleta.contar("meses", meses.size());
        if (!meses.isEmpty()) {
            coleta.periodo(new Meta.Periodo(meses.getFirst().atDay(1), ctx.hoje()));
        }
    }

    /** Guarda do `{ano}_Viagem.csv` só as viagens do órgão superior Presidência da República, no mesmo formato. */
    static void filtrarViagens(Path zip, Path destino) throws IOException {
        try (ZipFile arquivo = new ZipFile(zip.toFile())) {
            ZipEntry viagens = arquivo.stream().filter(e -> e.getName().endsWith("_Viagem.csv")).findFirst()
                    .orElseThrow(() -> new IOException("sem _Viagem.csv em " + zip.getFileName()));
            try (InputStream entrada = arquivo.getInputStream(viagens);
                 BufferedWriter saida = Files.newBufferedWriter(destino, StandardCharsets.ISO_8859_1)) {
                boolean[] cabecalho = {false};
                Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> {
                    if (!ORGAO_SUPERIOR.equals(linha.get("Código do órgão superior"))) {
                        return;
                    }
                    try {
                        if (!cabecalho[0]) {
                            escrever(saida, linha.keySet());
                            cabecalho[0] = true;
                        }
                        escrever(saida, linha.values());
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
            }
        }
    }

    private static void escrever(BufferedWriter saida, Iterable<String> valores) throws IOException {
        boolean primeiro = true;
        for (String valor : valores) {
            if (!primeiro) {
                saida.write(';');
            }
            saida.write('"');
            saida.write(valor == null ? "" : valor.replace("\"", "\"\""));
            saida.write('"');
            primeiro = false;
        }
        saida.write("\r\n");
    }

    @Override
    public void normalize(Contexto ctx) {
        List<Agregado> agregados = new ArrayList<>();
        int mesesSemDado = 0;
        TreeSet<Integer> anos = new TreeSet<>();
        for (YearMonth mes : meses(ctx)) {
            anos.add(mes.getYear());
            Coleta.Arquivo arq = Coleta.metadados(ctx, "cgu", caminhoCartao(mes));
            if (arq == null || arq.bytes() == 0) {
                mesesSemDado++;
                continue;
            }
            Path zip = Coleta.caminho(ctx, arq);
            Prov prov = Prov.de(FONTE_ID, arq.url(), arq);
            Somas somas = new Somas();
            try (ZipFile arquivo = new ZipFile(zip.toFile())) {
                ZipEntry csv = arquivo.stream().filter(e -> e.getName().endsWith(".csv")).findFirst()
                        .orElseThrow(() -> new IOException("sem CSV em " + zip.getFileName()));
                try (InputStream entrada = arquivo.getInputStream(csv)) {
                    Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> somarCartao(linha, somas));
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            agregados.addAll(somas.agregados(prov));
        }
        for (int ano : anos) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "cgu", "viagens/" + ano + "-presidencia.csv");
            if (arq == null) {
                continue;
            }
            Prov prov = Prov.de(FONTE_ID, arq.url(), arq);
            Somas somas = new Somas();
            try (InputStream entrada = Files.newInputStream(Coleta.caminho(ctx, arq))) {
                Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> somarViagem(linha, somas));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            agregados.addAll(somas.agregados(prov));
        }
        Json.gravar(ctx.normalizado().resolve("cgu").resolve("despesas.json"), agregados);
        System.out.println("cgu: " + agregados.size() + " agregados de despesa normalizados"
                + (mesesSemDado > 0 ? ", " + mesesSemDado + " mês(es) de cartão sem arquivo" : ""));
        normalizarEmendas(ctx);
        normalizarApoios(ctx);
    }

    /** Emendas individuais desde o primeiro orçamento coberto, por código do autor. O vínculo com o perfil fica no publish. */
    static void normalizarEmendas(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "cgu", EMENDAS_CAMINHO);
        if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
            System.out.println("cgu: sem arquivo de emendas para normalizar");
            return;
        }
        EmendasDoZip lidas;
        try {
            lidas = lerEmendas(Coleta.caminho(ctx, arq), Prov.de(FONTE_ID, arq.url(), arq));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        Json.gravar(ctx.normalizado().resolve("cgu").resolve("emendas.json"), lidas.autores());
        Json.gravar(ctx.normalizado().resolve("cgu").resolve("recebedores.json"), Map.of("autores", lidas.recebedores()));
        Json.gravar(ctx.normalizado().resolve("cgu").resolve("coletivas.json"), lidas.coletivas());
        System.out.println("cgu: " + lidas.emendas() + " emendas individuais e de bancada, de " + lidas.autores().size() + " autores normalizadas, desde "
                + PRIMEIRO_ANO_DE_EMENDA + "; " + lidas.recebedoresComMunicipio() + " recebedores com município na fonte");
    }

    /** O que um autor coletivo teve num orçamento. Cada valor soma o mesmo campo das linhas da fonte, e um nunca soma a outro. */
    public record Coletiva(String tipo, String codigo, String nome, int ano, int emendas, BigDecimal empenhado, BigDecimal pago,
                           BigDecimal restosPagos) {
    }

    private record EmendasDoZip(List<AutorDeEmendas> autores, List<RecebedoresDoAutor> recebedores, List<Coletiva> coletivas) {

        int emendas() {
            return autores.stream().mapToInt(a -> a.emendas().size()).sum();
        }

        long recebedoresComMunicipio() {
            long total = 0;
            for (RecebedoresDoAutor autor : recebedores) {
                for (RecebedoresDaEmenda emenda : autor.emendas()) {
                    total += emenda.recebedores().stream().filter(r -> r.natureza() != null && r.uf() != null && r.municipio() != null).count();
                }
            }
            return total;
        }
    }

    private static EmendasDoZip lerEmendas(Path zip, Prov prov) throws IOException {
        try (ZipFile arquivo = new ZipFile(zip.toFile());
             InputStream emendas = csv(arquivo, EMENDAS_CSV);
             InputStream recebedores = csv(arquivo, RECEBEDORES_CSV);
             InputStream coletivas = csv(arquivo, EMENDAS_CSV)) {
            return new EmendasDoZip(emendasPorAutor(emendas, prov), recebedoresPorAutor(recebedores), coletivas(coletivas));
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private static InputStream csv(ZipFile zip, String nome) throws IOException {
        ZipEntry csv = zip.getEntry(nome);
        if (csv == null) {
            throw new IOException("sem " + nome + " em " + EMENDAS_CAMINHO);
        }
        return zip.getInputStream(csv);
    }

    /**
     * O histórico só cresce. O ZIP sem um dos dois arquivos, com coluna trocada ou com menos emendas que a cópia anterior é
     * recusado, e vale a cópia (ADR-0159). Sem isto, o dinheiro sumiria da página do município sem aviso.
     */
    static void conferirEmendas(Path baixado, Path anterior) throws IOException {
        EmendasDoZip novas = lerEmendas(baixado, null);
        EmendasDoZip antes = anterior == null || !Files.exists(anterior) ? new EmendasDoZip(List.of(), List.of(), List.of()) : lerEmendas(anterior, null);
        conferirTotal("emendas individuais e de bancada", novas.emendas(), antes.emendas());
        conferirTotal("recebedores com município", novas.recebedoresComMunicipio(), antes.recebedoresComMunicipio());
    }

    private static void conferirTotal(String oQue, long total, long antes) throws IOException {
        if (total == 0 || total * 100L < antes * (long) Camara.MINIMO_DA_COPIA_ANTERIOR) {
            throw new IOException("o arquivo de emendas traz " + total + " " + oQue + ", e a cópia anterior, " + antes);
        }
    }

    /** Pagamentos de uma emenda enquanto o arquivo é lido. A pessoa só fica aqui, para ser contada uma vez. */
    private static final class Pagamentos {
        private final Map<List<String>, Recebedor> porRecebedor = new LinkedHashMap<>();
        private final Set<String> pessoas = new HashSet<>();
        private BigDecimal valorDasPessoas = BigDecimal.ZERO;
        private BigDecimal valorSemCnpj = BigDecimal.ZERO;

        void somar(Map<String, String> linha, BigDecimal valor) {
            String documento = Texto.vazioParaNulo(linha.get("Código do Favorecido"));
            String natureza = semInformacao(linha.get("Natureza Jurídica"));
            String quem = linha.get("Tipo Favorecido");
            boolean orgaoFederal = "Unidade Gestora".equals(quem);
            if ("Pessoa Fisica".equals(quem) || natureza != null && NATUREZAS_DE_PESSOA.contains(natureza)) {
                pessoas.add(documento + " " + linha.get("Favorecido"));
                valorDasPessoas = valorDasPessoas.add(valor);
                return;
            }
            // Sem CNPJ válido, o código pode ser de conta no exterior ou até um CPF sem máscara.
            if (!orgaoFederal && !("Pessoa Jurídica".equals(quem) && documento != null && Texto.cnpjValido(documento))) {
                valorSemCnpj = valorSemCnpj.add(valor);
                return;
            }
            String uf = semInformacao(linha.get("UF Favorecido"));
            String mes = linha.get("Ano/Mês");
            Recebedor r = new Recebedor(semInformacao(linha.get("Tipo de Emenda")), orgaoFederal ? null : documento,
                    Guarda.nomeDeFornecedor(semInformacao(linha.get("Favorecido"))), natureza, "-1".equals(uf) ? null : uf,
                    semInformacao(linha.get("Município Favorecido")), valor, mes.substring(0, 4) + "-" + mes.substring(4));
            porRecebedor.merge(java.util.Arrays.asList(r.tipo(), documento, r.uf(), r.municipio()), r, (a, b) ->
                    new Recebedor(a.tipo(), a.cnpj(), a.nome(), a.natureza(), a.uf(), a.municipio(), a.valor().add(b.valor()),
                            a.ultimoPagamento().compareTo(b.ultimoPagamento()) > 0 ? a.ultimoPagamento() : b.ultimoPagamento()));
        }

        RecebedoresDaEmenda resultado(String codigo) {
            return new RecebedoresDaEmenda(codigo, List.copyOf(porRecebedor.values()), pessoas.size(), valorDasPessoas, valorSemCnpj);
        }
    }

    private static boolean temPagina(String tipo) {
        return tipo != null && (tipo.startsWith(TIPO_INDIVIDUAL) || tipo.startsWith(TIPO_BANCADA));
    }

    /** Somas das emendas de bancada, de comissão e de relator por autor e orçamento, como a fonte as publica. */
    static List<Coletiva> coletivas(InputStream entrada) {
        Map<String, Coletiva> somas = new TreeMap<>();
        Map<String, Set<String>> codigos = new HashMap<>();
        Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> {
            Integer ano = inteiro(linha.get("Ano da Emenda"));
            String tipo = semInformacao(linha.get("Tipo de Emenda"));
            String curto = tipo == null ? null : TIPOS_COLETIVOS.entrySet().stream().filter(t -> tipo.startsWith(t.getKey()))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
            if (ano == null || ano < PRIMEIRO_ANO_DE_EMENDA || curto == null) {
                return;
            }
            String autor = semInformacao(linha.get("Código do Autor da Emenda"));
            String chave = curto + "|" + ano + "|" + (autor == null ? "" : autor);
            String codigo = semInformacao(linha.get("Código da Emenda"));
            Set<String> emendas = codigos.computeIfAbsent(chave, k -> new HashSet<>());
            if (codigo != null) {
                emendas.add(codigo);
            }
            Coletiva nova = new Coletiva(curto, autor, semInformacao(linha.get("Nome do Autor da Emenda")), ano, 0,
                    zeroSeAusente(Texto.valor(linha.get("Valor Empenhado"))), zeroSeAusente(Texto.valor(linha.get("Valor Pago"))),
                    zeroSeAusente(Texto.valor(linha.get("Valor Restos A Pagar Pagos"))));
            somas.merge(chave, nova, (a, b) -> new Coletiva(a.tipo(), a.codigo(), a.nome(), a.ano(), 0, a.empenhado().add(b.empenhado()),
                    a.pago().add(b.pago()), a.restosPagos().add(b.restosPagos())));
        });
        return somas.entrySet().stream().map(e -> {
            Coletiva c = e.getValue();
            return new Coletiva(c.tipo(), c.codigo(), c.nome(), c.ano(), codigos.get(e.getKey()).size(), c.empenhado(), c.pago(), c.restosPagos());
        }).toList();
    }

    /** Quem recebeu de cada emenda individual ou de bancada, pelo código do autor (ADR-0159). A fonte dá uma linha por mês e recebedor. */
    static List<RecebedoresDoAutor> recebedoresPorAutor(InputStream entrada) {
        Map<String, Map<String, Pagamentos>> porAutor = new TreeMap<>();
        Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> {
            String codigo = semInformacao(linha.get("Código da Emenda"));
            String tipo = semInformacao(linha.get("Tipo de Emenda"));
            BigDecimal valor = Texto.valor(linha.get("Valor Recebido"));
            // A emenda antiga vem sem código: não há como dizer de qual orçamento é.
            if (codigo != null && tipo != null && valor != null && temPagina(tipo) && CODIGO_DE_EMENDA.matcher(codigo).matches()
                    && Integer.parseInt(codigo.substring(0, 4)) >= PRIMEIRO_ANO_DE_EMENDA) {
                porAutor.computeIfAbsent(codigo.substring(4, 8), k -> new TreeMap<>()).computeIfAbsent(codigo, k -> new Pagamentos())
                        .somar(linha, valor);
            }
        });
        List<RecebedoresDoAutor> autores = new ArrayList<>();
        porAutor.forEach((autor, emendas) -> autores.add(new RecebedoresDoAutor(autor,
                emendas.entrySet().stream().map(e -> e.getValue().resultado(e.getKey())).toList())));
        return autores;
    }

    /**
     * Agrupa as emendas individuais e de bancada pelo código do autor. O código é estável; o nome muda de grafia entre linhas e,
     * quando outro parlamentar indica a emenda de um ex-parlamentar, a fonte escreve "NOVO (EX-PARLAMENTAR ANTIGO, ...)".
     */
    static List<AutorDeEmendas> emendasPorAutor(InputStream entrada, Prov prov) {
        Map<String, List<Map<String, String>>> porAutor = new TreeMap<>();
        Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> {
            Integer ano = inteiro(linha.get("Ano da Emenda"));
            String tipo = semInformacao(linha.get("Tipo de Emenda"));
            String autor = semInformacao(linha.get("Código do Autor da Emenda"));
            if (ano != null && ano >= PRIMEIRO_ANO_DE_EMENDA && temPagina(tipo) && autor != null) {
                porAutor.computeIfAbsent(autor, k -> new ArrayList<>()).add(linha);
            }
        });
        List<AutorDeEmendas> autores = new ArrayList<>();
        for (var item : porAutor.entrySet()) {
            Map<String, Integer> nomes = new TreeMap<>();
            for (Map<String, String> linha : item.getValue()) {
                String nome = semInformacao(linha.get("Nome do Autor da Emenda"));
                if (nome != null) {
                    nomes.merge(nome, 1, Integer::sum);
                }
            }
            String principal = null;
            int maximo = 0;
            for (var nome : nomes.entrySet()) {
                if (nome.getValue() > maximo) {
                    principal = nome.getKey();
                    maximo = nome.getValue();
                }
            }
            List<Emenda> emendas = new ArrayList<>();
            for (Map<String, String> linha : item.getValue()) {
                String nome = semInformacao(linha.get("Nome do Autor da Emenda"));
                emendas.add(new Emenda(inteiro(linha.get("Ano da Emenda")), semInformacao(linha.get("Tipo de Emenda")),
                        semInformacao(linha.get("Código da Emenda")), semInformacao(linha.get("Número da emenda")),
                        nome == null || nome.equals(principal) ? null : nome,
                        semInformacao(linha.get("Localidade de aplicação do recurso")),
                        semInformacao(linha.get("Nome Função")), semInformacao(linha.get("Nome Subfunção")),
                        semInformacao(linha.get("Nome Programa")), semInformacao(linha.get("Nome Ação")),
                        Texto.valor(linha.get("Valor Empenhado")), Texto.valor(linha.get("Valor Liquidado")),
                        Texto.valor(linha.get("Valor Pago")), Texto.valor(linha.get("Valor Restos A Pagar Inscritos")),
                        Texto.valor(linha.get("Valor Restos A Pagar Cancelados")), Texto.valor(linha.get("Valor Restos A Pagar Pagos")),
                        prov));
            }
            emendas.sort(Comparator.comparingInt(Emenda::ano).reversed()
                    .thenComparing(e -> e.codigo() == null ? "" : e.codigo()));
            autores.add(new AutorDeEmendas(item.getKey(), List.copyOf(nomes.keySet()), emendas));
        }
        return autores;
    }

    private static final Set<String> COLUNAS_DOS_APOIOS = Set.of("Código Apoiador", "Apoiador", "Data do Apoio", "Data Retirada do Apoio",
            "Empenho", "Código favorecido", "Favorecido", "Tipo Favorecido", "UF Favorecido", "Município Favorecido", "Código da Emenda",
            "Tipo de Emenda", "Ano da Emenda", "Nome do Autor da Emenda", "Órgão Superior", "Ação", "Valor Empenhado", "Valor Cancelado", "Valor Pago");

    static String caminhoDosApoios(int ano) {
        return "apoios/" + ano + ".zip";
    }

    /** Empenhos com apoio, por orçamento. O vínculo do apoiador com o perfil fica no publish (ADR-0186). */
    static void normalizarApoios(Contexto ctx) {
        List<ApoiosDoAno> anos = new ArrayList<>();
        Map<String, Sede> sedes = null;
        for (int ano = PRIMEIRO_ANO_DE_APOIO; ano <= ctx.hoje().getYear(); ano++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "cgu", caminhoDosApoios(ano));
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            try {
                sedes = sedes == null ? sedes(ctx) : sedes;
                anos.add(new ApoiosDoAno(ano, lerApoios(Coleta.caminho(ctx, arq), sedes), Prov.de(FONTE_ID, arq.url(), arq)));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        Json.gravar(ctx.normalizado().resolve("cgu").resolve("apoios.json"), anos);
        System.out.println("cgu: " + anos.stream().mapToInt(a -> a.empenhos().size()).sum() + " empenhos de emendas de comissão e de relator com apoio, de "
                + anos.size() + " orçamentos");
    }

    /** Sede e natureza de cada CNPJ que já recebeu emenda de qualquer tipo. */
    private static Map<String, Sede> sedes(Contexto ctx) throws IOException {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "cgu", EMENDAS_CAMINHO);
        Map<String, Sede> sedes = new HashMap<>();
        if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
            return sedes;
        }
        try (ZipFile arquivo = new ZipFile(Coleta.caminho(ctx, arq).toFile()); InputStream recebedores = csv(arquivo, RECEBEDORES_CSV)) {
            Csv.paraCada(recebedores, StandardCharsets.ISO_8859_1, 0, linha -> {
                String natureza = semInformacao(linha.get("Natureza Jurídica"));
                if ("Pessoa Jurídica".equals(linha.get("Tipo Favorecido")) && natureza != null) {
                    String uf = semInformacao(linha.get("UF Favorecido"));
                    sedes.putIfAbsent(linha.get("Código do Favorecido"),
                            new Sede(natureza, "-1".equals(uf) ? null : uf, semInformacao(linha.get("Município Favorecido"))));
                }
            });
        }
        return sedes;
    }

    static List<EmpenhoApoiado> lerApoios(Path zip, Map<String, Sede> sedes) throws IOException {
        try (ZipFile arquivo = new ZipFile(zip.toFile())) {
            ZipEntry csv = arquivo.stream().filter(e -> e.getName().endsWith("_ApoiamentoEmendasParlamentares.csv")).findFirst()
                    .orElseThrow(() -> new IOException("sem o CSV dos apoios em " + zip.getFileName()));
            try (InputStream entrada = arquivo.getInputStream(csv)) {
                return apoios(entrada, sedes);
            }
        }
    }

    /**
     * A fonte dá uma linha por empenho e apoiador, e repete a linha quando o apoio foi informado mais de uma vez. O apoio só
     * vale como retirado quando nenhuma das linhas dele segue de pé.
     */
    static List<EmpenhoApoiado> apoios(InputStream entrada, Map<String, Sede> sedes) throws IOException {
        Map<List<String>, EmpenhoApoiado> empenhos = new LinkedHashMap<>();
        Map<List<String>, Map<String, Apoiador>> apoiadores = new HashMap<>();
        Set<String> faltam = new TreeSet<>();
        Csv.paraCada(entrada, StandardCharsets.ISO_8859_1, 0, linha -> {
            COLUNAS_DOS_APOIOS.stream().filter(c -> !linha.containsKey(c)).forEach(faltam::add);
            String empenho = semInformacao(linha.get("Empenho"));
            String codigo = semInformacao(linha.get("Código da Emenda"));
            Integer ano = inteiro(linha.get("Ano da Emenda"));
            BigDecimal empenhado = Texto.valor(linha.get("Valor Empenhado"));
            String nome = semInformacao(linha.get("Apoiador"));
            if (empenho == null || codigo == null || !CODIGO_DE_EMENDA.matcher(codigo).matches() || ano == null || empenhado == null || nome == null) {
                return;
            }
            List<String> chave = List.of(empenho, codigo);
            empenhos.computeIfAbsent(chave, k -> empenhoApoiado(linha, empenho, codigo, ano, empenhado, sedes));
            Apoiador a = new Apoiador(semInformacao(linha.get("Código Apoiador")), nome, dia(linha.get("Data do Apoio")),
                    semInformacao(linha.get("Data Retirada do Apoio")) != null);
            apoiadores.computeIfAbsent(chave, k -> new LinkedHashMap<>()).merge(a.codigo() == null ? a.nome() : a.codigo(), a, Cgu::juntar);
        });
        if (empenhos.isEmpty() || !faltam.isEmpty()) {
            throw new IOException("arquivo de apoios " + (faltam.isEmpty() ? "sem empenho" : "sem as colunas " + faltam));
        }
        return empenhos.entrySet().stream().map(e -> {
            EmpenhoApoiado v = e.getValue();
            return new EmpenhoApoiado(v.empenho(), v.codigo(), v.ano(), v.tipo(), v.autor(), v.orgao(), v.acao(), v.cnpj(), v.nome(), v.natureza(), v.uf(),
                    v.municipio(), v.empenhado(), v.cancelado(), v.pago(), List.copyOf(apoiadores.get(e.getKey()).values()));
        }).toList();
    }

    private static Apoiador juntar(Apoiador a, Apoiador b) {
        boolean primeiro = b.informadoEm() == null || a.informadoEm() != null && a.informadoEm().compareTo(b.informadoEm()) <= 0;
        return new Apoiador(a.codigo(), a.nome(), primeiro ? a.informadoEm() : b.informadoEm(), a.retirado() && b.retirado());
    }

    private static EmpenhoApoiado empenhoApoiado(Map<String, String> linha, String empenho, String codigo, int ano, BigDecimal empenhado,
                                                Map<String, Sede> sedes) {
        String documento = semInformacao(linha.get("Código favorecido"));
        boolean comCnpj = "Pessoa Jurídica".equals(linha.get("Tipo Favorecido")) && documento != null && Texto.cnpjValido(documento);
        boolean orgaoFederal = "Unidade Gestora".equals(linha.get("Tipo Favorecido"));
        Sede sede = comCnpj ? sedes.get(documento) : null;
        // Empresário individual tem CNPJ, mas a razão social é o nome da pessoa.
        boolean pessoa = sede != null && NATUREZAS_DE_PESSOA.contains(sede.natureza());
        String uf = semInformacao(linha.get("UF Favorecido"));
        String naLinha = uf == null || !uf.matches("[A-Z]{2}") ? null : uf;
        return new EmpenhoApoiado(empenho, codigo, ano, linha.get("Tipo de Emenda"), semInformacao(linha.get("Nome do Autor da Emenda")), semInformacao(linha.get("Órgão Superior")),
                semInformacao(linha.get("Ação")), comCnpj && !pessoa ? documento : null,
                comCnpj && !pessoa || orgaoFederal ? Guarda.nomeDeFornecedor(semInformacao(linha.get("Favorecido"))) : null,
                sede == null ? null : sede.natureza(), sede == null ? naLinha : sede.uf(),
                sede == null ? semInformacao(linha.get("Município Favorecido")) : sede.municipio(), empenhado,
                zeroSeAusente(Texto.valor(linha.get("Valor Cancelado"))), zeroSeAusente(Texto.valor(linha.get("Valor Pago"))), List.of());
    }

    private static BigDecimal zeroSeAusente(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    /** "2025-03-06 09:00:00" vira "2025-03-06". */
    private static String dia(String dataEHora) {
        String t = semInformacao(dataEHora);
        return t != null && t.matches("\\d{4}-\\d{2}-\\d{2}.*") ? t.substring(0, 10) : null;
    }

    /**
     * Arquivo sem o CSV, com coluna trocada, com emenda de outro orçamento ou com bem menos empenhos que a cópia anterior é
     * recusado, e fica a cópia. A origem de cada empenho no site é o arquivo do ano da emenda.
     */
    static void conferirApoios(Path baixado, Path anterior, int ano) throws IOException {
        List<EmpenhoApoiado> lidos = lerApoios(baixado, Map.of());
        if (lidos.stream().anyMatch(e -> e.ano() != ano)) {
            throw new IOException("o arquivo de apoios de " + ano + " traz emenda de outro orçamento");
        }
        int total = lidos.size();
        int antes = anterior == null || !Files.exists(anterior) ? 0 : lerApoios(anterior, Map.of()).size();
        if (total * 100L < antes * (long) Camara.MINIMO_DA_COPIA_ANTERIOR) {
            throw new IOException("o arquivo de apoios traz " + total + " empenhos, e a cópia anterior, " + antes);
        }
    }

    /** "Sem informação" e "S/I" da fonte viram null: ausência na fonte não é dado. */
    static String semInformacao(String texto) {
        String t = Texto.vazioParaNulo(texto);
        if (t == null) {
            return null;
        }
        t = t.strip();
        return t.equalsIgnoreCase("Sem informação") || t.equals("S/I") ? null : t;
    }

    /** Somas por (ano, mês, categoria), com a quantidade de lançamentos. */
    static final class Somas {
        private final Map<String, BigDecimal> valores = new TreeMap<>();
        private final Map<String, Integer> quantidades = new LinkedHashMap<>();

        void somar(int ano, int mes, String categoria, BigDecimal valor) {
            String chave = ano + "|" + String.format("%02d", mes) + "|" + categoria;
            valores.merge(chave, valor, BigDecimal::add);
            quantidades.merge(chave, 1, Integer::sum);
        }

        List<Agregado> agregados(Prov prov) {
            List<Agregado> lista = new ArrayList<>();
            for (var soma : valores.entrySet()) {
                String[] partes = soma.getKey().split("\\|", 3);
                lista.add(new Agregado(ENTE, Integer.parseInt(partes[0]), Integer.parseInt(partes[1]), partes[2], soma.getValue(),
                        quantidades.get(soma.getKey()), prov));
            }
            return lista;
        }
    }

    /**
     * Uma transação do cartão do órgão Presidência da República. Transação sob sigilo entra pelo valor, que a fonte publica,
     * sem data nem favorecido. Portador e favorecido nunca são lidos.
     */
    static void somarCartao(Map<String, String> linha, Somas somas) {
        if (!ORGAO.equals(linha.get("CÓDIGO ÓRGÃO"))) {
            return;
        }
        Integer ano = inteiro(linha.get("ANO EXTRATO"));
        Integer mes = inteiro(linha.get("MÊS EXTRATO"));
        BigDecimal valor = Texto.valor(linha.get("VALOR TRANSAÇÃO"));
        if (ano == null || mes == null || valor == null) {
            return;
        }
        String unidade = Texto.vazioParaNulo(linha.get("NOME UNIDADE GESTORA"));
        somas.somar(ano, mes, "Cartão de pagamento" + (unidade == null ? "" : ": " + unidade), valor);
    }

    /** Uma viagem realizada do órgão Presidência da República, no mês da data de início. Viajante nunca é lido. */
    static void somarViagem(Map<String, String> linha, Somas somas) {
        if (!ORGAO.equals(linha.get("Código órgão solicitante")) || !REALIZADA.equals(linha.get("Situação"))) {
            return;
        }
        String inicio = Texto.dataBr(linha.get("Período - Data de início"));
        if (inicio == null) {
            return;
        }
        int ano = Integer.parseInt(inicio.substring(0, 4));
        int mes = Integer.parseInt(inicio.substring(5, 7));
        BigDecimal diarias = Texto.valor(linha.get("Valor diárias"));
        BigDecimal devolucao = Texto.valor(linha.get("Valor devolução"));
        BigDecimal passagens = Texto.valor(linha.get("Valor passagens"));
        BigDecimal outros = Texto.valor(linha.get("Valor outros gastos"));
        if (diarias != null) {
            somas.somar(ano, mes, "Diárias de viagem", devolucao == null ? diarias : diarias.subtract(devolucao));
        }
        if (passagens != null && passagens.signum() != 0) {
            somas.somar(ano, mes, "Passagens", passagens);
        }
        if (outros != null && outros.signum() != 0) {
            somas.somar(ano, mes, "Outros gastos de viagem", outros);
        }
    }

    private static Integer inteiro(String texto) {
        try {
            return texto == null ? null : Integer.valueOf(texto.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Para testes: percorre um CSV em memória com o mesmo leitor da coleta. */
    static void paraCada(String csv, Consumer<Map<String, String>> acao) {
        Csv.paraCada(new java.io.ByteArrayInputStream(csv.getBytes(StandardCharsets.ISO_8859_1)), StandardCharsets.ISO_8859_1, 0, acao);
    }
}
