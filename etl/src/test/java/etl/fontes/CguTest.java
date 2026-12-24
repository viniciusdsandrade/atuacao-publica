package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Json;
import etl.Registros.Prov;

class CguTest {

    private static final Prov PROV = new Prov(Cgu.FONTE_ID, "https://exemplo.invalid/cpgf/202506", Instant.parse("2026-11-02T00:00:00Z"));

    @Test
    void cartaoSomaSoOOrgaoPresidenciaIncluindoSigiloSemLerPortador() {
        String csv = "\"CÓDIGO ÓRGÃO SUPERIOR\";\"NOME ÓRGÃO SUPERIOR\";\"CÓDIGO ÓRGÃO\";\"NOME ÓRGÃO\";\"CÓDIGO UNIDADE GESTORA\";\"NOME UNIDADE GESTORA\";"
                + "\"ANO EXTRATO\";\"MÊS EXTRATO\";\"CPF PORTADOR\";\"NOME PORTADOR\";\"CNPJ OU CPF FAVORECIDO\";\"NOME FAVORECIDO\";\"TRANSAÇÃO\";\"DATA TRANSAÇÃO\";\"VALOR TRANSAÇÃO\"\r\n"
                + "\"20000\";\"Presidência da República\";\"20101\";\"Presidência da República\";\"110322\";\"GABINETE DE SEGURANCA INSTITUCIONAL/PR\";\"2025\";\"06\";\"***.111.111-**\";\"Fulano\";\"-11\";\"Sigiloso\";\"Informações protegidas por sigilo\";\"\";\"102,00\"\r\n"
                + "\"20000\";\"Presidência da República\";\"20101\";\"Presidência da República\";\"110322\";\"GABINETE DE SEGURANCA INSTITUCIONAL/PR\";\"2025\";\"06\";\"***.222.222-**\";\"Beltrano\";\"12345678000199\";\"POSTO X\";\"COMPRA A/V - R$ - APRES\";\"14/05/2025\";\"1.000,50\"\r\n"
                + "\"20000\";\"Presidência da República\";\"20415\";\"Empresa Brasil de Comunicação\";\"115406\";\"EBC\";\"2025\";\"06\";\"***.333.333-**\";\"Sicrano\";\"-11\";\"Sigiloso\";\"Informações protegidas por sigilo\";\"\";\"8,84\"\r\n";
        Cgu.Somas somas = new Cgu.Somas();
        Cgu.paraCada(csv, linha -> Cgu.somarCartao(linha, somas));
        List<Cgu.Agregado> agregados = somas.agregados(PROV);
        assertEquals(1, agregados.size());
        Cgu.Agregado a = agregados.getFirst();
        assertEquals("Cartão de pagamento: GABINETE DE SEGURANCA INSTITUCIONAL/PR", a.categoria());
        assertEquals(new BigDecimal("1102.50"), a.valor());
        assertEquals(2, a.quantidade());
        assertEquals(6, a.mes());
        assertEquals("BR", a.ente());
        String json = Json.arvore(agregados).toString();
        assertTrue(!json.contains("Fulano") && !json.contains("Beltrano") && !json.contains("111.111"));
    }

    private static final String CABECALHO_EMENDAS = "\"Código da Emenda\";\"Ano da Emenda\";\"Tipo de Emenda\";\"Código do Autor da Emenda\";"
            + "\"Nome do Autor da Emenda\";\"Número da emenda\";\"Localidade de aplicação do recurso\";\"Código Município IBGE\";\"Município\";"
            + "\"Código UF IBGE\";\"UF\";\"Região\";\"Código Função\";\"Nome Função\";\"Código Subfunção\";\"Nome Subfunção\";\"Código Programa\";"
            + "\"Nome Programa\";\"Código Ação\";\"Nome Ação\";\"Código Plano Orçamentário\";\"Nome Plano Orçamentário\";\"Valor Empenhado\";"
            + "\"Valor Liquidado\";\"Valor Pago\";\"Valor Restos A Pagar Inscritos\";\"Valor Restos A Pagar Cancelados\";\"Valor Restos A Pagar Pagos\"\r\n";

    /** Linha sintética do arquivo de emendas, com os campos que o ETL lê; os demais ficam como na fonte. */
    private static String emenda(String codigo, String ano, String tipo, String autor, String nome, String subfuncao, String empenhado) {
        return String.join(";", List.of(codigo, ano, tipo, autor, nome, "0001", "CAMPINAS - SP", "3509502", "CAMPINAS", "3500000",
                "SÃO PAULO", "Sudeste", "10", "Saúde", "301", subfuncao, "5119", "ATENÇÃO PRIMÁRIA À SAÚDE", "2E89",
                "INCREMENTO TEMPORÁRIO AO CUSTEIO", "0000", "SEM PLANO", empenhado, "100,00", "50,00", "0,00", "0,00", "0,00")
                .stream().map(c -> "\"" + c + "\"").toList()) + "\r\n";
    }

    @Test
    void emendaIndividualDesde2019AgrupaPeloCodigoDoAutorComONomeComoAFonteEscreve() {
        String csv = CABECALHO_EMENDAS
                + emenda("202640010001", "2026", "Emenda Individual - Transferências com Finalidade Definida", "4001", "FULANA EXEMPLO", "Atenção básica", "1.234.567,89")
                + emenda("202540010002", "2025", "Emenda Individual - Transferências Especiais", "4001", "FULANA EXEMPLO", "Sem informação", "500,00")
                + emenda("202640010003", "2026", "Emenda Individual - Transferências Especiais", "4001",
                        "PESSOA EXEMPLO (EX-PARLAMENTAR FULANA EXEMPLO, NOS TERMOS DO ART. 78 DA LDO)", "Atenção básica", "10,00")
                + emenda("202650000001", "2026", "Emenda de Bancada", "5000", "BANCADA DE EXEMPLO", "Atenção básica", "9.999,00")
                + emenda("201840010009", "2018", "Emenda Individual - Transferências com Finalidade Definida", "4001", "FULANA EXEMPLO", "Atenção básica", "1,00")
                + emenda("202440020001", "2024", "Emenda Individual - Transferências com Finalidade Definida", "4002", "BELTRANO EXEMPLO", "Atenção básica", "2,00");
        Prov prov = new Prov(Cgu.FONTE_ID, Cgu.EMENDAS_URL, Instant.parse("2026-11-06T00:00:00Z"));

        List<Cgu.AutorDeEmendas> autores = Cgu.emendasPorAutor(
                new java.io.ByteArrayInputStream(csv.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)), prov);

        assertEquals(List.of("4001", "4002", "5000"), autores.stream().map(Cgu.AutorDeEmendas::codigo).toList(),
                "a bancada tem as mesmas páginas, e 2018 fica fora");
        Cgu.AutorDeEmendas fulana = autores.getFirst();
        assertEquals(List.of("FULANA EXEMPLO", "PESSOA EXEMPLO (EX-PARLAMENTAR FULANA EXEMPLO, NOS TERMOS DO ART. 78 DA LDO)"), fulana.nomes());
        assertEquals(List.of("202640010001", "202640010003", "202540010002"), fulana.emendas().stream().map(Cgu.Emenda::codigo).toList());
        Cgu.Emenda primeira = fulana.emendas().getFirst();
        assertNull(primeira.autorNaFonte(), "nome principal do código não se repete no registro");
        assertEquals(new BigDecimal("1234567.89"), primeira.valorEmpenhado());
        assertEquals(new BigDecimal("50.00"), primeira.valorPago());
        assertEquals("CAMPINAS - SP", primeira.localidade());
        assertEquals("PESSOA EXEMPLO (EX-PARLAMENTAR FULANA EXEMPLO, NOS TERMOS DO ART. 78 DA LDO)", fulana.emendas().get(1).autorNaFonte());
        assertNull(fulana.emendas().get(2).subfuncao(), "\"Sem informação\" da fonte vira nulo");
        assertEquals(2025, fulana.emendas().get(2).ano());
    }

    @Test
    void emendaColetivaSomaPorAutorEOrcamentoSemJuntarCampos() {
        String csv = CABECALHO_EMENDAS
                + emenda("202650000001", "2026", "Emenda de Bancada", "7102", "BANCADA DO ACRE", "Custeio", "1.000,00")
                + emenda("202650000001", "2026", "Emenda de Bancada", "7102", "BANCADA DO ACRE", "Obras", "500,00")
                + emenda("202650000002", "2026", "Emenda de Bancada", "7102", "BANCADA DO ACRE", "Custeio", "1,00")
                + emenda("Sem informação", "2026", "Emenda de Comissão", "5041", "COM. DA SAUDE", "Custeio", "10,00")
                + emenda("202540010001", "2025", "Emenda Individual - Transferências Especiais", "4001", "FULANA EXEMPLO", "Custeio", "7,00")
                + emenda("201850000001", "2018", "Emenda de Bancada", "7102", "BANCADA DO ACRE", "Custeio", "9,00");

        List<Cgu.Coletiva> somas = Cgu.coletivas(new java.io.ByteArrayInputStream(csv.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)));

        assertEquals(List.of(
                new Cgu.Coletiva("bancada", "7102", "BANCADA DO ACRE", 2026, 2, new BigDecimal("1501.00"), new BigDecimal("150.00"), new BigDecimal("0.00")),
                new Cgu.Coletiva("comissao", "5041", "COM. DA SAUDE", 2026, 0, new BigDecimal("10.00"), new BigDecimal("50.00"), new BigDecimal("0.00"))),
                somas, "individual e 2018 ficam fora, e linha sem código soma o valor sem contar emenda");
    }

    private static String recebido(String codigo, String mes, String documento, String nome, String natureza, String quem, String uf,
                                   String municipio, String valor) {
        return String.join(";", List.of(codigo, "4001", "FULANA EXEMPLO", "0001", "Emenda Individual - Transferências Especiais", mes, documento,
                nome, natureza, quem, uf, municipio, valor).stream().map(c -> "\"" + c + "\"").toList()) + "\r\n";
    }

    private static final String CABECALHO_RECEBEDORES = "\"Código da Emenda\";\"Código do Autor da Emenda\";\"Nome do Autor da Emenda\";\"Número da emenda\";"
            + "\"Tipo de Emenda\";\"Ano/Mês\";\"Código do Favorecido\";\"Favorecido\";\"Natureza Jurídica\";\"Tipo Favorecido\";\"UF Favorecido\";"
            + "\"Município Favorecido\";\"Valor Recebido\"\r\n";

    @Test
    void quemRecebeuSaiSomadoPorEmendaESemNomeDePessoa() {
        String csv = CABECALHO_RECEBEDORES
                + recebido("202640010001", "202603", "00360305000104", "MUNICIPIO DE EXEMPLO", "Município", "Pessoa Jurídica", "SP", "EXEMPLO", "1.000,50")
                + recebido("202640010001", "202605", "00360305000104", "MUNICIPIO DE EXEMPLO", "Município", "Pessoa Jurídica", "SP", "EXEMPLO", "-0,50")
                + recebido("202640010001", "202604", "153061", "UNIVERSIDADE FEDERAL DE EXEMPLO", "Sem informação", "Unidade Gestora", "-1", "Sem informação", "7,00")
                + recebido("202640010001", "202604", "***.111.111-**", "FULANO EXEMPLO", "Sem informação", "Pessoa Fisica", "SP", "EXEMPLO", "10,00")
                + recebido("202640010001", "202605", "***.111.111-**", "FULANO EXEMPLO", "Sem informação", "Pessoa Fisica", "SP", "EXEMPLO", "10,00")
                + recebido("202640010001", "202604", "33000167000101", "BELTRANO EXEMPLO", "Empresário (Individual)", "Pessoa Jurídica", "SP", "EXEMPLO", "5,00")
                + recebido("202640010001", "202604", "11111111111", "SICRANO EXEMPLO", "Sem informação", "Sem informação", "SP", "EXEMPLO", "3,00")
                + recebido("Sem informação", "202604", "00360305000104", "MUNICIPIO DE EXEMPLO", "Município", "Pessoa Jurídica", "SP", "EXEMPLO", "9,00")
                + recebido("201840010001", "202604", "00360305000104", "MUNICIPIO DE EXEMPLO", "Município", "Pessoa Jurídica", "SP", "EXEMPLO", "9,00");

        List<Cgu.RecebedoresDoAutor> autores = Cgu.recebedoresPorAutor(
                new java.io.ByteArrayInputStream(csv.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)));

        assertEquals(List.of("4001"), autores.stream().map(Cgu.RecebedoresDoAutor::codigo).toList());
        assertEquals(1, autores.getFirst().emendas().size(), "a emenda sem código e a de 2018 ficam fora");
        Cgu.RecebedoresDaEmenda emenda = autores.getFirst().emendas().getFirst();
        assertEquals(List.of(
                new Cgu.Recebedor("Emenda Individual - Transferências Especiais", "00360305000104", "MUNICIPIO DE EXEMPLO", "Município", "SP", "EXEMPLO",
                        new BigDecimal("1000.00"), "2026-05"),
                new Cgu.Recebedor("Emenda Individual - Transferências Especiais", null, "UNIVERSIDADE FEDERAL DE EXEMPLO", null, null, null,
                        new BigDecimal("7.00"), "2026-04")), emenda.recebedores());
        assertEquals(2, emenda.pessoas(), "quem recebeu em dois meses conta uma vez");
        assertEquals(new BigDecimal("25.00"), emenda.valorDasPessoas());
        assertEquals(new BigDecimal("3.00"), emenda.valorSemCnpj());
        String json = Json.arvore(autores).toString();
        assertTrue(!json.contains("FULANO") && !json.contains("BELTRANO") && !json.contains("SICRANO") && !json.contains("111"));
    }

    @Test
    void zipDeEmendasIncompletoERecusado(@TempDir Path pasta) throws IOException {
        Path anterior = zipDeEmendas(pasta, "anterior.zip", 200, CABECALHO_RECEBEDORES, 200);
        Cgu.conferirEmendas(zipDeEmendas(pasta, "primeiro.zip", 1, CABECALHO_RECEBEDORES, 1), null);
        Cgu.conferirEmendas(zipDeEmendas(pasta, "maior.zip", 210, CABECALHO_RECEBEDORES, 199), anterior);

        Path semRecebedores = zipDeEmendas(pasta, "sem-recebedores.zip", 200, null, 0);
        Path menosEmendas = zipDeEmendas(pasta, "menos-emendas.zip", 150, CABECALHO_RECEBEDORES, 200);
        Path menosRecebedores = zipDeEmendas(pasta, "menos-recebedores.zip", 200, CABECALHO_RECEBEDORES, 150);
        Path colunaTrocada = zipDeEmendas(pasta, "coluna-trocada.zip", 200, CABECALHO_RECEBEDORES.replace("Natureza Jurídica", "Natureza"), 200);
        Path cortado = Files.write(pasta.resolve("cortado.zip"), Arrays.copyOf(Files.readAllBytes(anterior), 60));
        for (Path incompleto : List.of(semRecebedores, menosEmendas, menosRecebedores, colunaTrocada, cortado)) {
            assertThrows(IOException.class, () -> Cgu.conferirEmendas(incompleto, anterior), incompleto.getFileName().toString());
        }
        assertThrows(IOException.class, () -> Cgu.conferirEmendas(colunaTrocada, null), "nem na primeira coleta");
    }

    /** ZIP como o da fonte. Sem cabeçalho de recebedores, sai sem esse arquivo. */
    private static Path zipDeEmendas(Path pasta, String nome, int emendas, String cabecalhoDosRecebedores, int recebedores) throws IOException {
        StringBuilder primeiro = new StringBuilder(CABECALHO_EMENDAS);
        for (int i = 0; i < emendas; i++) {
            primeiro.append(emenda("202640010001", "2026", "Emenda Individual - Transferências Especiais", "4001", "FULANA EXEMPLO", "Atenção básica", "1,00"));
        }
        StringBuilder segundo = new StringBuilder(cabecalhoDosRecebedores == null ? "" : cabecalhoDosRecebedores);
        for (int i = 0; i < recebedores; i++) {
            segundo.append(recebido("20264001" + String.format("%04d", i), "202603", "00360305000104", "MUNICIPIO DE EXEMPLO", "Município", "Pessoa Jurídica",
                    "SP", "EXEMPLO", "1,00"));
        }
        Path zip = pasta.resolve(nome);
        try (ZipOutputStream saida = new ZipOutputStream(Files.newOutputStream(zip))) {
            saida.putNextEntry(new ZipEntry(Cgu.EMENDAS_CSV));
            saida.write(primeiro.toString().getBytes(StandardCharsets.ISO_8859_1));
            if (cabecalhoDosRecebedores != null) {
                saida.putNextEntry(new ZipEntry(Cgu.RECEBEDORES_CSV));
                saida.write(segundo.toString().getBytes(StandardCharsets.ISO_8859_1));
            }
        }
        return zip;
    }

    private static final String CABECALHO_APOIOS = "\"Código Apoiador\";\"Apoiador\";\"Data do Apoio\";\"Data Retirada do Apoio\";\"Empenho\";"
            + "\"Data última movimentação Empenho\";\"Código favorecido\";\"Favorecido\";\"Tipo Favorecido\";\"UF Favorecido\";\"Município Favorecido\";"
            + "\"Código da Emenda\";\"Tipo de Emenda\";\"Ano da Emenda\";\"Nome do Autor da Emenda\";\"Órgão Superior\";\"Ação\";\"Valor Empenhado\";"
            + "\"Valor Cancelado\";\"Valor Pago\"\r\n";

    private static String apoio(String codigo, String nome, String data, String retirada, String numero, String documento, String favorecido, String quem) {
        return String.join(";", List.of(codigo, nome, data, retirada, "257001000012025NE" + numero, "21/05/2025", documento, favorecido, quem, "SP", "EXEMPLO",
                "202550410002", "RP8", "2025", "COM. DA SAUDE", "Ministério da Saúde", "CUSTEIO DA SAUDE", "1.000,00", "0,00", "600,00")
                .stream().map(c -> "\"" + c + "\"").toList()) + "\r\n";
    }

    @Test
    void apoioRepetidoContaUmaVezEOValorDoEmpenhoNaoSeDivide() throws IOException {
        String caixa = "00360305000104";
        String csv = CABECALHO_APOIOS
                + apoio("4001", "FULANA EXEMPLO", "2025-06-13 12:18:16", "", "000001", caixa, "FUNDO MUNICIPAL DE SAUDE", "Pessoa Jurídica")
                + apoio("4001", "FULANA EXEMPLO", "2025-03-06 09:00:00", "2025-05-02 10:00:00", "000001", caixa, "FUNDO MUNICIPAL DE SAUDE", "Pessoa Jurídica")
                + apoio("4002", "BELTRANO EXEMPLO", "2025-03-06 09:00:00", "2025-04-02 10:00:00", "000001", caixa, "FUNDO MUNICIPAL DE SAUDE", "Pessoa Jurídica")
                + apoio("", "SICRANO EXEMPLO", "2025-03-06 09:00:00", "", "000002", "***.111.111-**", "PESSOA QUE RECEBEU", "Pessoa Fisica")
                + apoio("4001", "FULANA EXEMPLO", "2025-03-06 09:00:00", "", "000003", "-1", "Sem informação", "Sem informação")
                + apoio("4001", "FULANA EXEMPLO", "2025-03-06 09:00:00", "", "000004", caixa, "PESSOA COM CNPJ", "Pessoa Jurídica");
        List<Cgu.EmpenhoApoiado> empenhos = Cgu.apoios(new java.io.ByteArrayInputStream(csv.getBytes(StandardCharsets.ISO_8859_1)),
                java.util.Map.of(caixa, new Cgu.Sede("Município", "SP", "SÃO EXEMPLO")));

        assertEquals(4, empenhos.size());
        Cgu.EmpenhoApoiado primeiro = empenhos.getFirst();
        assertEquals("257001000012025NE000001", primeiro.empenho());
        assertEquals(List.of(new Cgu.Apoiador("4001", "FULANA EXEMPLO", "2025-03-06", false), new Cgu.Apoiador("4002", "BELTRANO EXEMPLO", "2025-03-06", true)),
                primeiro.apoiadores(), "o apoio informado de novo depois da retirada segue de pé");
        assertEquals(new BigDecimal("1000.00"), primeiro.empenhado());
        assertEquals("SÃO EXEMPLO", primeiro.municipio(), "a sede vem do arquivo dos recebedores, com acento");
        assertNull(empenhos.get(1).nome());
        assertNull(empenhos.get(1).apoiadores().getFirst().codigo());
        assertNull(empenhos.get(2).cnpj());
        String json = Json.arvore(empenhos).toString();
        assertTrue(!json.contains("PESSOA QUE RECEBEU") && !json.contains("111"), json);

        List<Cgu.EmpenhoApoiado> individual = Cgu.apoios(new java.io.ByteArrayInputStream(csv.getBytes(StandardCharsets.ISO_8859_1)),
                java.util.Map.of(caixa, new Cgu.Sede("Empresário (Individual)", "SP", "SÃO EXEMPLO")));
        assertNull(individual.getFirst().nome(), "a razão social do empresário individual é o nome da pessoa");
        assertNull(individual.getFirst().cnpj());
    }

    @Test
    void arquivoDeApoiosIncompletoERecusado(@TempDir Path pasta) throws IOException {
        Path anterior = zipDeApoios(pasta, "anterior.zip", CABECALHO_APOIOS, 100);
        Cgu.conferirApoios(anterior, null, 2025);
        Cgu.conferirApoios(zipDeApoios(pasta, "maior.zip", CABECALHO_APOIOS, 101), anterior, 2025);
        Path menor = zipDeApoios(pasta, "menor.zip", CABECALHO_APOIOS, 60);
        Path trocada = zipDeApoios(pasta, "trocada.zip", CABECALHO_APOIOS.replace("Valor Pago", "Pago"), 100);
        Path vazio = zipDeApoios(pasta, "vazio.zip", CABECALHO_APOIOS, 0);
        for (Path recusado : List.of(menor, trocada, vazio)) {
            assertThrows(IOException.class, () -> Cgu.conferirApoios(recusado, anterior, 2025), recusado.getFileName().toString());
        }
        assertThrows(IOException.class, () -> Cgu.conferirApoios(anterior, null, 2024), "emenda de outro orçamento no arquivo do ano");
    }

    private static Path zipDeApoios(Path pasta, String nome, String cabecalho, int empenhos) throws IOException {
        StringBuilder csv = new StringBuilder(cabecalho);
        for (int i = 0; i < empenhos; i++) {
            csv.append(apoio("4001", "FULANA EXEMPLO", "2025-03-06 09:00:00", "", String.format("%06d", i), "00360305000104", "MUNICIPIO DE EXEMPLO", "Pessoa Jurídica"));
        }
        Path zip = pasta.resolve(nome);
        try (ZipOutputStream saida = new ZipOutputStream(Files.newOutputStream(zip))) {
            saida.putNextEntry(new ZipEntry("2025_ApoiamentoEmendasParlamentares.csv"));
            saida.write(csv.toString().getBytes(StandardCharsets.ISO_8859_1));
        }
        return zip;
    }

    @Test
    void viagemRealizadaEntraNoMesDeInicioComDiariasLiquidasDeDevolucao() {
        String csv = "\"Identificador do processo de viagem\";\"Número da Proposta (PCDP)\";\"Situação\";\"Viagem Urgente\";\"Justificativa Urgência Viagem\";"
                + "\"Código do órgão superior\";\"Nome do órgão superior\";\"Código órgão solicitante\";\"Nome órgão solicitante\";\"CPF viajante\";\"Nome\";\"Cargo\";\"Função\";\"Descrição Função\";"
                + "\"Período - Data de início\";\"Período - Data de fim\";\"Destinos\";\"Motivo\";\"Valor diárias\";\"Valor passagens\";\"Valor devolução\";\"Valor outros gastos\"\r\n"
                + "\"1\";\"000001/25-1C\";\"Realizada\";\"SIM\";\"\";\"20000\";\"Presidência da República\";\"20101\";\"Presidência da República\";\"***.111.111-**\";\"Fulano\";\"\";\"CCX\";\"CCX\";\"14/01/2025\";\"20/01/2025\";\"Praia/Cabo Verde\";\"Fórum\";\"11039,88\";\"20231,46\";\"39,88\";\"165,16\"\r\n"
                + "\"2\";\"000002/25-1C\";\"Não realizada\";\"NAO\";\"\";\"20000\";\"Presidência da República\";\"20101\";\"Presidência da República\";\"***.222.222-**\";\"Beltrano\";\"\";\"\";\"\";\"03/02/2025\";\"04/02/2025\";\"Brasília/DF\";\"Reunião\";\"500,00\";\"0,00\";\"0,00\";\"0,00\"\r\n"
                + "\"3\";\"000003/25-1C\";\"Realizada\";\"NAO\";\"\";\"20000\";\"Presidência da República\";\"60000\";\"Gabinete da Vice-Presidência da República\";\"***.333.333-**\";\"Sicrano\";\"\";\"\";\"\";\"05/03/2025\";\"06/03/2025\";\"São Paulo/SP\";\"Evento\";\"400,00\";\"900,00\";\"0,00\";\"0,00\"\r\n";
        Cgu.Somas somas = new Cgu.Somas();
        Cgu.paraCada(csv, linha -> Cgu.somarViagem(linha, somas));
        List<Cgu.Agregado> agregados = somas.agregados(PROV);
        assertEquals(3, agregados.size());
        assertEquals(List.of("Diárias de viagem", "Outros gastos de viagem", "Passagens"), agregados.stream().map(Cgu.Agregado::categoria).sorted().toList());
        Cgu.Agregado diarias = agregados.stream().filter(a -> a.categoria().equals("Diárias de viagem")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("11000.00"), diarias.valor());
        assertEquals(1, diarias.mes());
        assertEquals(1, diarias.quantidade());
    }
}
