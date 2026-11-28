package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.StringReader;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import etl.Registros.Despesa;
import etl.Registros.Prov;

class AlespTest {

    private static final Prov PROV = new Prov(Alesp.FONTE_DESPESAS,
            Alesp.REPO + "/deputados/despesas_gabinetes.xml", Instant.parse("2026-11-03T03:00:00Z"));

    @Test
    void parseDeDespesaPreservaCnpjCom14Digitos() throws Exception {
        String xml = """
                <despesa>
                  <Ano>2023</Ano>
                  <Matricula>300607</Matricula>
                  <Mes>5</Mes>
                  <Valor>250.75</Valor>
                  <CNPJ>12345678000199</CNPJ>
                  <Deputado>DANILO BALAS</Deputado>
                  <Tipo>COMBUSTÍVEIS</Tipo>
                  <Fornecedor>AUTO POSTO CENTRAL LTDA</Fornecedor>
                </despesa>
                """;
        XMLInputFactory factory = XMLInputFactory.newInstance();
        XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(xml));
        reader.next(); // START_ELEMENT <despesa>

        Alesp.DespesaComMatricula dm = Alesp.lerDespesa(reader, PROV);
        assertNotNull(dm);
        assertEquals("300607", dm.matricula());
        Despesa d = dm.despesa();
        assertNotNull(d);
        assertEquals(2023, d.ano());
        assertEquals(5, d.mes());
        assertEquals(new BigDecimal("250.75"), d.valor());
        assertEquals("12345678000199", d.fornecedorCnpj());
        assertEquals("AUTO POSTO CENTRAL LTDA", d.fornecedorNome());
        assertEquals("COMBUSTÍVEIS", d.categoria());
        assertEquals(LocalDate.of(2023, 5, 1), d.data());
    }

    @Test
    void parseDeDespesaDescartaCpfDePessoaFisicaEAnonimizaFornecedor() throws Exception {
        String xml = """
                <despesa>
                  <Ano>2024</Ano>
                  <Matricula>300607</Matricula>
                  <Mes>8</Mes>
                  <Valor>1200.00</Valor>
                  <CNPJ>12345678901</CNPJ>
                  <Deputado>DANILO BALAS</Deputado>
                  <Tipo>LOCAÇÃO DE IMÓVEL</Tipo>
                  <Fornecedor>JOAO DA SILVA 123.456.789-01</Fornecedor>
                </despesa>
                """;
        XMLInputFactory factory = XMLInputFactory.newInstance();
        XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(xml));
        reader.next();

        Alesp.DespesaComMatricula dm = Alesp.lerDespesa(reader, PROV);
        assertNotNull(dm);
        assertEquals("300607", dm.matricula());
        Despesa d = dm.despesa();
        assertNotNull(d);
        // CPF no CNPJ vira null
        assertNull(d.fornecedorCnpj(), "CPF de 11 dígitos deve virar null");
        // CPF no nome do fornecedor é removido
        assertEquals("JOAO DA SILVA", d.fornecedorNome());
        assertEquals(2024, d.ano());
        assertEquals(8, d.mes());
    }

    @Test
    void parseDeDespesaIgnoraAnosAnterioresA2022() throws Exception {
        String xml = """
                <despesa>
                  <Ano>2021</Ano>
                  <Matricula>300607</Matricula>
                  <Mes>12</Mes>
                  <Valor>500.00</Valor>
                  <CNPJ>12345678000199</CNPJ>
                  <Deputado>DANILO BALAS</Deputado>
                  <Tipo>COMBUSTÍVEIS</Tipo>
                  <Fornecedor>AUTO POSTO</Fornecedor>
                </despesa>
                """;
        XMLInputFactory factory = XMLInputFactory.newInstance();
        XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(xml));
        reader.next();

        Alesp.DespesaComMatricula dm = Alesp.lerDespesa(reader, PROV);
        assertNull(dm, "Despesas anteriores a 2022 devem ser descartadas");
    }

    @Test
    void urlAbsolutaNormalizaEspacosEmBranco() {
        assertEquals("https://www.al.sp.gov.br/biografia/fotos/download/Aldo%20Demarchi.png",
                Alesp.urlAbsoluta("/biografia/fotos/download/Aldo Demarchi.png"));
        assertEquals("https://exemplo.org/foto%20teste.jpg",
                Alesp.urlAbsoluta("https://exemplo.org/foto teste.jpg"));
        assertNull(Alesp.urlAbsoluta("   "));
        assertNull(Alesp.urlAbsoluta(null));
    }

    @Test
    void mapeiaNaturezasDeProposicaoCorretamente() {
        var pl = Alesp.natureza("1");
        assertEquals("Projeto de Lei", pl.nome());
        assertEquals("PL", pl.sigla());

        var plc = Alesp.natureza("2");
        assertEquals("Projeto de Lei Complementar", plc.nome());
        assertEquals("PLC", plc.sigla());

        var ind = Alesp.natureza("9");
        assertEquals("Indicação", ind.nome());
        assertEquals("IND", ind.sigla());

        // Nomes da tabela da fonte: a natureza 7 não é só de congratulações.
        assertEquals("Requerimento", Alesp.natureza("7").nome());
        assertEquals("REQ", Alesp.natureza("7").sigla());
        assertEquals("Proposta de Emenda à Constituição", Alesp.natureza("5").nome());

        var desconhecida = Alesp.natureza("999");
        assertEquals("Proposição", desconhecida.nome());
        assertEquals("PROP", desconhecida.sigla());
    }

    @Test
    void carregaDatasReunioesCorretamente(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        etl.Contexto ctx = new etl.Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.now(), null);
        java.nio.file.Path rawAlesp = ctx.raw().resolve("alesp");
        java.nio.file.Files.createDirectories(rawAlesp);
        java.nio.file.Path xmlPath = rawAlesp.resolve("comissoes_permanentes_reunioes.xml");
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <ComissoesReunioes>
                  <ReuniaoComissao>
                    <IdReuniao>1000006027</IdReuniao>
                    <Data>2024-02-28T00:00:00-03:00</Data>
                  </ReuniaoComissao>
                  <ReuniaoComissao>
                    <IdReuniao>10894</IdReuniao>
                    <Data>2012-10-30T00:00:00-02:00</Data>
                  </ReuniaoComissao>
                </ComissoesReunioes>
                """;
        java.nio.file.Files.writeString(xmlPath, xml);
        var arq = new etl.Coleta.Arquivo("https://www.al.sp.gov.br", "raw/alesp/comissoes_permanentes_reunioes.xml", "hash", xml.length(), Instant.now());
        etl.Json.gravar(rawAlesp.resolve("comissoes_permanentes_reunioes.xml.meta.json"), arq, true);

        var datas = Alesp.carregarDatasReunioes(ctx);
        assertEquals("2024-02-28", datas.get("1000006027"));
        assertEquals("2012-10-30", datas.get("10894"));
    }

    @Test
    void proposicaoRepetidaNoArquivoEntraUmaVez(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        etl.Contexto ctx = new etl.Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.now(), null);
        java.nio.file.Path rawAlesp = ctx.raw().resolve("alesp");
        java.nio.file.Files.createDirectories(rawAlesp);
        String autores = """
                <?xml version="1.0" encoding="UTF-8"?>
                <DocumentosAutores>
                  <DocumentoAutor><IdAutor>900</IdAutor><IdDocumento>5001</IdDocumento><NomeAutor>Fulana</NomeAutor></DocumentoAutor>
                </DocumentosAutores>
                """;
        String registro = "<propositura><AnoLegislativo>2022</AnoLegislativo><DtPublicacao>2022-06-29T00:00:00-03:00</DtPublicacao>"
                + "<Ementa>Constitui comissão de representação.</Ementa><IdDocumento>5001</IdDocumento><IdNatureza>7</IdNatureza>"
                + "<NroLegislativo>1620</NroLegislativo></propositura>";
        // O arquivo oficial repete o mesmo documento em registros iguais.
        String proposituras = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><proposituras>" + registro + registro + "</proposituras>";
        zipar(rawAlesp, "documento_autor.zip", "documento_autor.xml", autores);
        zipar(rawAlesp, "proposituras.zip", "proposituras.xml", proposituras);
        java.util.Map<String, Alesp.Acumulado> acumulados = new java.util.HashMap<>();
        acumulados.put("300630", new Alesp.Acumulado());

        Alesp.processarProposicoes(ctx, acumulados, java.util.Map.of(900, "300630"));

        assertEquals(1, acumulados.get("300630").proposicoes.size());
        assertEquals("5001", acumulados.get("300630").proposicoes.getFirst().idFonte());
    }

    private static void zipar(java.nio.file.Path pasta, String zip, String entrada, String conteudo) throws Exception {
        java.nio.file.Path destino = pasta.resolve(zip);
        try (var zos = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(destino))) {
            zos.putNextEntry(new java.util.zip.ZipEntry(entrada));
            zos.write(conteudo.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        var arq = new etl.Coleta.Arquivo("https://www.al.sp.gov.br", "raw/alesp/" + zip, "hash", java.nio.file.Files.size(destino), Instant.now());
        etl.Json.gravar(pasta.resolve(zip + ".meta.json"), arq, true);
    }

    @Test
    void carregaIndicesDeputadosXmlCorretamente(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        java.nio.file.Path xmlPath = tempDir.resolve("deputados.xml");
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Deputados>
                  <Deputado>
                    <IdDeputado>1139</IdDeputado>
                    <IdSPL>1000000335</IdSPL>
                    <Matricula>300607</Matricula>
                    <NomeParlamentar>Agente Federal Danilo Balas</NomeParlamentar>
                  </Deputado>
                </Deputados>
                """;
        java.nio.file.Files.writeString(xmlPath, xml);
        java.util.Map<Integer, String> porId = new java.util.HashMap<>();
        java.util.Map<String, String> porNome = new java.util.HashMap<>();
        Alesp.carregarIndicesDeputadosXml(xmlPath, porId, porNome);

        assertEquals("300607", porId.get(1139));
        assertEquals("300607", porId.get(1000000335));
        assertEquals("300607", porNome.get("AGENTE FEDERAL DANILO BALAS"));
    }

    @Test
    void recorteDaDespesaTiraOCpfAntesDoCache() {
        Map<String, String> pessoaFisica = new HashMap<>(Map.of("id", "7", "ano", "2024", "mes", "8", "matricula", "300607",
                "valor", "1200", "cpf", "12345678901", "cnpj", "", "tipo", "L - LOCAÇÃO DE BENS IMÓVEIS",
                "tipoFornecedor", "PF", "fornecedor", "JOAO DA SILVA 123.456.789-01"));

        Map<String, String> fica = Alesp.recortarDespesa(pessoaFisica);

        assertEquals("JOAO DA SILVA", fica.get("fornecedor"));
        assertNull(fica.get("cnpj"));
        assertFalse(fica.containsKey("cpf"), "o CPF do fornecedor não vai para o cache");
        assertFalse(fica.containsValue("12345678901"));
        pessoaFisica.put("ano", "2021");
        assertNull(Alesp.recortarDespesa(pessoaFisica), "despesa anterior a 2022 fica fora do cache");
    }

    @Test
    void despesaDoPortalGuardaSoCnpjDe14Digitos() {
        Despesa d = Alesp.despesa(Map.of("id", "2674758", "ano", "2026", "mes", "10", "matricula", "300395",
                "valor", "257.26", "cnpj", "32706615000124", "tipo", "A - COMBUSTÍVEIS E LUBRIFICANTES",
                "fornecedor", "AUTO POSTO HEXA EIRELI"), PROV);

        assertEquals(new BigDecimal("257.26"), d.valor());
        assertEquals("32706615000124", d.fornecedorCnpj());
        assertEquals("A - COMBUSTÍVEIS E LUBRIFICANTES", d.categoria());
        assertEquals(LocalDate.of(2026, 10, 1), d.data());
        assertNull(Alesp.despesa(Map.of("ano", "2026", "mes", "10", "valor", "10", "cnpj", "12345678901",
                "fornecedor", "FULANO"), PROV).fornecedorCnpj(), "documento de 11 dígitos não é publicado");
        assertNull(Alesp.despesa(Map.of("ano", "2026", "mes", "13", "valor", "10"), PROV));
    }

    @Test
    void votoPadronizadoSaiDoComecoDoTextoOficial() {
        assertEquals("Favorável", Alesp.votoPadrao("Favorável ao voto do relator"));
        // No repositório anterior, o voto favorável à propositura vinha com o código "P" e saía como "Em separado".
        assertEquals("Favorável", Alesp.votoPadrao("Favorável ao projeto"));
        assertEquals("Favorável", Alesp.votoPadrao("favorável ao projeto e ao substitutivo nº 1, e contrário à emenda nº 1"));
        assertEquals("Contrário", Alesp.votoPadrao("Contrário à moção"));
        assertEquals("Em separado", Alesp.votoPadrao("Com o Voto em Separado"));
        assertEquals("Em separado", Alesp.votoPadrao("Com o seu Voto em Separado"));
        assertEquals("Abstenção", Alesp.votoPadrao("Abstenção"));
        assertEquals("Registrado", Alesp.votoPadrao(null));
    }

    @Test
    void votoDoPortalLigaPelaMatriculaEDataPelaReuniao(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        etl.Contexto ctx = new etl.Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-28T12:00:00Z"), null);
        // A reunião começou às 22h50 de 2026-10-27. No arquivo do portal de dados abertos, o instante em UTC já é do dia 28.
        noCache(ctx, Alesp.arquivoDasReunioes(2026, 0), "{\"content\":[{\"idReuniao\":1100000038,\"dtReuniao\":\"2026-10-27T22:50\"}],\"last\":true}");
        noCache(ctx, Alesp.arquivoDasReunioes(2022, 0), "{\"content\":[{\"idReuniao\":9000,\"dtReuniao\":\"2021-12-07T14:00\"}],\"last\":true}");
        String voto = "<reuniaoVotacao><idReuniao>1100000038</idReuniao><idComissao>12447</idComissao><idProcesso>1100004533</idProcesso>"
                + "<idDeputado>300608</idDeputado><deputado>Alex Madureira</deputado><voto>Favorável ao voto do relator</voto></reuniaoVotacao>";
        // O arquivo oficial repete o mesmo voto em registros iguais.
        noCache(ctx, Alesp.ARQ_VOTACOES, "<reunioesVotacao>" + voto + voto
                + "<reuniaoVotacao><idReuniao>9000</idReuniao><idProcesso>5</idProcesso><idDeputado>300608</idDeputado><voto>Contrário</voto></reuniaoVotacao>"
                + "<reuniaoVotacao><idReuniao>1100000038</idReuniao><idProcesso>1100004533</idProcesso><idDeputado>999999</idDeputado><voto>Abstenção</voto></reuniaoVotacao>"
                + "</reunioesVotacao>");
        Map<String, Alesp.Acumulado> acumulados = new HashMap<>();
        acumulados.put("300608", new Alesp.Acumulado());

        Alesp.votacoesDoPortal(ctx, acumulados);

        var votos = acumulados.get("300608").votos;
        assertEquals(1, votos.size(), "voto repetido entra uma vez; o de 2021 e o de outra matrícula ficam fora");
        assertEquals("comissao-1100000038-1100004533", votos.getFirst().votacaoId());
        assertEquals("Documento 1100004533", votos.getFirst().proposicao(), "sem o arquivo de proposituras, fica o número");
        assertEquals("2026-10-27", votos.getFirst().data(), "a data é a do dia local da reunião");
        assertEquals("Favorável", votos.getFirst().voto());
        assertEquals(1, acumulados.get("300608").participacao.get("2026")[0]);
    }

    @Test
    void proposicaoDoPortalSoParaOAutorComDataBrasileira(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        etl.Contexto ctx = new etl.Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.now(), null);
        // A Mesa assina como autora (sem matrícula), e os deputados entram como apoiadores (tipoAutoria "S").
        noCache(ctx, Alesp.ARQ_AUTORES, "<autores>"
                + "<autor><idProcesso>5001</idProcesso><idAutor>300630</idAutor><tipoAutoria>A</tipoAutoria></autor>"
                + "<autor><idProcesso>5001</idProcesso><idAutor>300631</idAutor><tipoAutoria>S</tipoAutoria></autor>"
                + "</autores>");
        noCache(ctx, Alesp.ARQ_PROPOSITURAS, "<proposituras><propositura><idDocumento>5001</idDocumento>"
                + "<ementa>Dispõe sobre a transparência dos gastos.</ementa><nroLegislativo>869</nroLegislativo>"
                + "<anoLegislativo>2026</anoLegislativo><idNatureza>1</idNatureza><dtPublicacao>30/11/2026</dtPublicacao>"
                + "</propositura></proposituras>");
        Map<String, Alesp.Acumulado> acumulados = new HashMap<>();
        acumulados.put("300630", new Alesp.Acumulado());
        acumulados.put("300631", new Alesp.Acumulado());

        Alesp.proposicoesDoPortal(ctx, acumulados);

        assertEquals(1, acumulados.get("300630").proposicoes.size());
        assertEquals("PL 869/2026", acumulados.get("300630").proposicoes.getFirst().identificacao());
        assertEquals("2026-11-30", acumulados.get("300630").proposicoes.getFirst().dataApresentacao());
        assertEquals("Apresentada", acumulados.get("300630").proposicoes.getFirst().situacao(), "sem a tramitação no cache");
        assertEquals(0, acumulados.get("300631").proposicoes.size(), "apoiador não é autor");
    }

    @Test
    void votoDoPortalIdentificaAProposituraMesmoAnteriorA2022(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        etl.Contexto ctx = new etl.Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-28T12:00:00Z"), null);
        noCache(ctx, Alesp.arquivoDasReunioes(2026, 0), "{\"content\":[{\"idReuniao\":1100000038,\"dtReuniao\":\"2026-10-27T14:30\"}],\"last\":true}");
        noCache(ctx, Alesp.ARQ_VOTACOES, "<reunioesVotacao><reuniaoVotacao><idReuniao>1100000038</idReuniao><idProcesso>777</idProcesso>"
                + "<idDeputado>300608</idDeputado><voto>Contrário ao projeto</voto></reuniaoVotacao></reunioesVotacao>");
        // O recorte do cache guarda a identificação do projeto antigo, sem a ementa.
        Map<String, String> antiga = Alesp.recortarPropositura(Map.of("idDocumento", "777", "idNatureza", "1", "nroLegislativo", "45",
                "anoLegislativo", "2019", "ementa", "Dispõe sobre o transporte.", "dtPublicacao", "12/02/2019"));
        assertEquals(Map.of("idDocumento", "777", "idNatureza", "1", "nroLegislativo", "45", "anoLegislativo", "2019"), antiga);
        noCache(ctx, Alesp.ARQ_PROPOSITURAS, "<proposituras><propositura><idDocumento>777</idDocumento><idNatureza>1</idNatureza>"
                + "<nroLegislativo>45</nroLegislativo><anoLegislativo>2019</anoLegislativo></propositura></proposituras>");
        Map<String, Alesp.Acumulado> acumulados = new HashMap<>();
        acumulados.put("300608", new Alesp.Acumulado());

        Alesp.votacoesDoPortal(ctx, acumulados);

        assertEquals("PL 45/2019", acumulados.get("300608").votos.getFirst().proposicao());
        assertEquals("Contrário", acumulados.get("300608").votos.getFirst().voto());
    }

    @Test
    void presencaEmComissaoEntraUmaVezPorReuniao(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        etl.Contexto ctx = new etl.Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-28T12:00:00Z"), null);
        noCache(ctx, Alesp.arquivoDasReunioes(2026, 0), "{\"content\":[{\"idReuniao\":1100000038,\"dtReuniao\":\"2026-10-27T22:50\","
                + "\"tituloReuniao\":\"5ª Reunião Conjunta\",\"status\":{\"idStatus\":3,\"txNome\":\"Realizada\"},"
                + "\"colegiadosRelacionados\":[{\"id\":12445,\"nome\":\"Comissão de Finanças, Orçamento e Planejamento\",\"sigla\":\"CFOP\"},"
                + "{\"id\":12447,\"nome\":\"Comissão de Educação e Cultura\",\"sigla\":\"CEC\"}]}],\"last\":true}");
        // Na reunião conjunta, o arquivo repete o deputado em cada comissão.
        noCache(ctx, Alesp.ARQ_PRESENCAS, "<presencasDeputadoReuniao>"
                + "<presencaDeputadoReuniao><dataReuniao>2026-10-28T01:50:00.000+00:00</dataReuniao><idComissao>12445</idComissao>"
                + "<idDeputado>300608</idDeputado><idReuniao>1100000038</idReuniao><deputado>Alex Madureira</deputado></presencaDeputadoReuniao>"
                + "<presencaDeputadoReuniao><dataReuniao>2026-10-28T01:50:00.000+00:00</dataReuniao><idComissao>12447</idComissao>"
                + "<idDeputado>300608</idDeputado><idReuniao>1100000038</idReuniao><deputado>Alex Madureira</deputado></presencaDeputadoReuniao>"
                + "<presencaDeputadoReuniao><dataReuniao>2019-05-07T17:00:00.000+00:00</dataReuniao><idComissao>12445</idComissao>"
                + "<idDeputado>300608</idDeputado><idReuniao>7000</idReuniao><deputado>Alex Madureira</deputado></presencaDeputadoReuniao>"
                + "</presencasDeputadoReuniao>");
        Map<String, Alesp.Acumulado> acumulados = new HashMap<>();
        acumulados.put("300608", new Alesp.Acumulado());

        Alesp.presencasDoPortal(ctx, acumulados);

        var eventos = acumulados.get("300608").eventos;
        assertEquals(1, eventos.size(), "uma presença por reunião; a reunião fora da cobertura fica de fora");
        assertEquals("reuniao-1100000038", eventos.getFirst().idFonte());
        assertEquals("2026-10-27", eventos.getFirst().data(), "a data é a do dia local da reunião");
        assertEquals("Comissão de Finanças, Orçamento e Planejamento; Comissão de Educação e Cultura", eventos.getFirst().orgao());
        assertEquals("registrada", eventos.getFirst().presenca());
        assertEquals("Realizada", eventos.getFirst().situacao());
    }

    @Test
    void situacaoEOUltimoAndamentoQueNaoEAviso(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir) throws Exception {
        java.nio.file.Path tramitacao = tempDir.resolve("tramitacao.xml");
        java.nio.file.Files.writeString(tramitacao, "<tramitacoes>"
                + "<tramitacao><idProcesso>5001</idProcesso><descricao>Publicado no Diário da Assembleia</descricao><nrOrdem>1</nrOrdem></tramitacao>"
                + "<tramitacao><idProcesso>5001</idProcesso><descricao>Publicada a Lei nº 18.300, de 10/03/2026</descricao><nrOrdem>12</nrOrdem></tramitacao>"
                + "<tramitacao><idProcesso>5001</idProcesso><descricao>Entrada na Comissão de Saúde</descricao><nrOrdem>3</nrOrdem></tramitacao>"
                // O aviso do sistema vem por último na lista e não é andamento.
                + "<tramitacao><idProcesso>5002</idProcesso><descricao>Publicado no Diário da Assembleia</descricao><nrOrdem>1</nrOrdem></tramitacao>"
                + "<tramitacao><idProcesso>5002</idProcesso><descricao>Esta propositura tramita exclusivamente no Alesp Sem Papel. Acesse a íntegra.</descricao><nrOrdem>2</nrOrdem></tramitacao>"
                + "<tramitacao><idProcesso>9999</idProcesso><descricao>Arquivo - Arquivado</descricao><nrOrdem>4</nrOrdem></tramitacao>"
                + "</tramitacoes>");
        java.nio.file.Path destino = tempDir.resolve("ultimo-andamento.json.gz");

        Alesp.ultimosAndamentos(tramitacao, destino, java.util.Set.of("5001", "5002"));

        var andamentos = etl.Json.ler(destino);
        assertEquals("Publicada a Lei nº 18.300, de 10/03/2026", andamentos.get("5001").stringValue());
        assertEquals("Publicado no Diário da Assembleia", andamentos.get("5002").stringValue());
        assertFalse(andamentos.has("9999"), "processo que não é propositura da cobertura fica fora do cache");
        assertEquals("Publicada a Lei nº 18.300, de 10/03/2026",
                Alesp.proposicao(Map.of("idDocumento", "5001", "anoLegislativo", "2026", "idNatureza", "1", "nroLegislativo", "7"),
                        andamentos.get("5001").stringValue(), PROV).situacao());
    }

    @Test
    void situacaoSaiNumaLinhaSemCpfECortadaNaPalavra() {
        assertEquals("Publicado o Ofício do Processo , com a resposta", Alesp.situacao("Publicado o Ofício do Processo 123.456.789-01,\n com a resposta"));
        String longa = Alesp.situacao("Publicado o Despacho de Arquivamento " + "palavra ".repeat(60));
        assertEquals(true, longa.length() <= Alesp.MAX_SITUACAO + 1 && longa.endsWith("palavra…"));
        assertNull(Alesp.situacao("   "));
    }

    /** Grava o arquivo no cache bruto da ALESP, com gzip quando o caminho termina em .gz, e o meta ao lado. */
    private static void noCache(etl.Contexto ctx, String caminho, String xml) throws Exception {
        java.nio.file.Path destino = ctx.raw().resolve("alesp").resolve(caminho);
        java.nio.file.Files.createDirectories(destino.getParent());
        byte[] bytes = xml.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (caminho.endsWith(".gz")) {
            try (var saida = new java.util.zip.GZIPOutputStream(java.nio.file.Files.newOutputStream(destino))) {
                saida.write(bytes);
            }
        } else {
            java.nio.file.Files.write(destino, bytes);
        }
        var arq = new etl.Coleta.Arquivo(Alesp.DADOS, "raw/alesp/" + caminho, "hash", bytes.length, Instant.now());
        etl.Json.gravar(destino.resolveSibling(destino.getFileName() + ".meta.json"), arq, true);
    }
}
