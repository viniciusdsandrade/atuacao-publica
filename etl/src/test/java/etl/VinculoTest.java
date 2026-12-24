package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Publicador.Perfil;
import etl.Registros.Candidatura;
import etl.Registros.Prov;
import etl.Registros.FonteUsada;
import etl.fontes.Cgu;
import etl.fontes.Tse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Testes sintéticos das regras de vínculo entre casas legislativas, TSE e emendas CGU. */
class VinculoTest {

    private static final Instant CAPTURA = Instant.parse("2026-11-12T12:00:00Z");
    private static final Prov PROV = new Prov("tse-cdn", "https://exemplo.invalid/cand.zip", CAPTURA);

    @Test
    void senadorSemCandidaturaAoSenadoVinculaPorNomeENascimentoUnicoEFundeComCamara(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        f.pessoa("camara", "1001", "Fulano Federal", "deputado_federal", "SP", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("1001", "FULANO DA SILVA", "11122233344");

        f.pessoa("senado", "5001", "Fulano Senador", "senador", "BR", true, "2026-06-01", "2027-01-31");
        f.senadoDetalhe("5001", "FULANO DA SILVA", "1975-03-10");

        // Outro senador com nome civil e nascimento idênticos a dois CPFs distintos: não deve vincular por ambiguidade.
        f.pessoa("senado", "5002", "Homonimo Ambiguo", "senador", "BR", true, "2023-02-01", "2027-01-31");
        f.senadoDetalhe("5002", "JOSE HOMONIMO", "1980-01-01");

        f.candidatura(2022, "202201", "DEPUTADO FEDERAL", "SP", "FULANO FEDERAL", "AAA", true,
                "FULANO DA SILVA", "11122233344", "10/03/1975");
        f.candidatura(2022, "202202", "DEPUTADO FEDERAL", "RJ", "JOSE UM", "AAA", false,
                "JOSE HOMONIMO", "22233344455", "01/01/1980");
        f.candidatura(2022, "202203", "DEPUTADO FEDERAL", "MG", "JOSE DOIS", "BBB", false,
                "JOSE HOMONIMO", "33344455566", "01/01/1980");

        List<Perfil> perfis = f.vincular();
        Perfil fundido = porId(perfis, "camara", "1001");
        assertNotNull(fundido);
        assertEquals("5001", fundido.ids.get("senado"));
        assertTrue(fundido.aliases.contains("sen-5001"));
        assertTrue(fundido.tse.containsKey("2022"));
        assertEquals("202201", fundido.tse.get("2022"));
        assertTrue(fundido.nomesParlamentares.contains("Fulano Federal"));
        assertTrue(fundido.nomesParlamentares.contains("Fulano Senador"));

        Perfil ambiguo = porId(perfis, "senado", "5002");
        assertNotNull(ambiguo);
        assertTrue(ambiguo.tse.isEmpty(), "Par (nome civil, nascimento) com dois CPFs não vincula");
    }

    @Test
    void estadualPrefereCandidaturaEleitaDoCicloVigenteAntesDeSuplenteFuturo(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        f.pessoa("alesc", "paulinha", "Paulinha", "deputado_estadual", "SC", true, "2023-02-01", "2027-01-31");

        f.candidatura(2022, "240001", "DEPUTADO ESTADUAL", "SC", "PAULINHA", "AAA", true,
                "ANA PAULA SILVA", "44455566677", "05/05/1978");
        f.candidatura(2026, "240002", "DEPUTADO ESTADUAL", "SC", "PAULINHA", "BBB", false,
                "PAULA OUTRA PESSOA", "55566677788", "09/09/1982");

        List<Perfil> perfis = f.vincular();
        Perfil p = porId(perfis, "alesc", "paulinha");
        assertNotNull(p);
        assertEquals("240001", p.tse.get("2022"));
        assertNull(p.tse.get("2026"), "Candidatura de 2026 de outra pessoa com mesmo nome de urna não vence eleita de 2022");
    }

    @Test
    void nomePorPalavrasSoVinculaPessoaUnicaOuUnicaEleitaNoCiclo(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        f.pessoa("alese", "1", "Jose Luis", "deputado_estadual", "SE", true, "2023-02-01", "2027-01-31");
        f.pessoa("alese", "2", "Maria Lima", "deputado_estadual", "SE", true, "2023-02-01", "2027-01-31");
        f.pessoa("alese", "3", "Hashioka", "deputado_estadual", "SE", true, "2023-02-01", "2027-01-31");
        f.pessoa("alese", "4", "Luizão Donatrampi", "deputado_estadual", "SE", true, "2023-02-01", "2027-01-31");

        // Uma só pessoa contém as palavras do nome parlamentar: vincula.
        f.candidatura(2022, "260001", "DEPUTADO ESTADUAL", "SE", "JOSE LUIS DA FEIRA", "AAA", true,
                "JOSE LUIS SANTOS", "11122233344", "01/01/1970");
        // Duas pessoas contêm as palavras, e nenhuma foi eleita no ciclo vigente: não escolhe.
        f.candidatura(2022, "260002", "DEPUTADO ESTADUAL", "SE", "MARIA LIMA DA SAUDE", "AAA", false,
                "MARIA LIMA SOUZA", "22233344455", "02/02/1971");
        f.candidatura(2022, "260003", "DEPUTADO ESTADUAL", "SE", "PROFESSORA MARIA LIMA", "BBB", false,
                "MARIA LIMA COSTA", "33344455566", "03/03/1972");
        // Duas pessoas contêm a palavra, e só uma foi eleita no ciclo vigente: vale a eleita.
        f.candidatura(2022, "260004", "DEPUTADO ESTADUAL", "SE", "ROBERTO HASHIOKA", "AAA", true,
                "ROBERTO HASHIOKA SOARES", "44455566600", "04/04/1973");
        f.candidatura(2022, "260005", "DEPUTADO ESTADUAL", "SE", "PAULO HASHIOKA", "BBB", false,
                "PAULO HASHIOKA SOARES", "55566677700", "05/05/1974");
        // O nome de urna difere só no espaço.
        f.candidatura(2022, "260006", "DEPUTADO ESTADUAL", "SE", "LUIZAO DONA TRAMPI", "AAA", true,
                "JOSE LUIZ CRUZ", "66677788800", "06/06/1975");

        List<Perfil> perfis = f.vincular();
        assertEquals("260001", porId(perfis, "alese", "1").tse.get("2022"));
        assertTrue(porId(perfis, "alese", "2").tse.isEmpty(), "Entre dois homônimos parciais não eleitos, o vínculo não escolhe");
        assertEquals("260004", porId(perfis, "alese", "3").tse.get("2022"));
        assertEquals("260006", porId(perfis, "alese", "4").tse.get("2022"));
    }

    @Test
    void pontuacaoETitulosVinculamTseSemAmbiguidade(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        f.pessoa("alrs", "10", "Neri, O Carteiro", "deputado_estadual", "RS", true, "2023-02-01", "2027-01-31");
        f.pessoa("ales", "20", "Engenheiro José Esmeraldo", "deputado_estadual", "ES", true, "2023-02-01", "2027-01-31");
        f.pessoa("alep", "30", "Doutor Antenor", "deputado_estadual", "PR", true, "2023-02-01", "2027-01-31");
        f.pessoa("alep", "31", "Doutor Ambiguo", "deputado_estadual", "PR", true, "2023-02-01", "2027-01-31");

        f.candidatura(2022, "310001", "DEPUTADO ESTADUAL", "RS", "NERI O CARTEIRO", "AAA", true,
                "NERI SILVA", "10101010101", "01/02/1970");
        f.candidatura(2022, "320001", "DEPUTADO ESTADUAL", "ES", "JOSE ESMERALDO", "AAA", true,
                "JOSE ESMERALDO SANTOS", "20202020202", "02/03/1965");
        f.candidatura(2022, "330001", "DEPUTADO ESTADUAL", "PR", "DR. ANTENOR", "AAA", true,
                "ANTENOR LIMA", "30303030303", "03/04/1960");
        // Duas pessoas diferentes no PR cujo nome sem título colide em "AMBIGUO": não vincula via fallback sem título.
        f.candidatura(2022, "330002", "DEPUTADO ESTADUAL", "PR", "DR. AMBIGUO", "AAA", true,
                "AMBIGUO UM", "40404040404", "04/05/1971");
        f.candidatura(2022, "330003", "DEPUTADO ESTADUAL", "PR", "PROF. AMBIGUO", "BBB", false,
                "AMBIGUO DOIS", "50505050505", "05/06/1972");

        List<Perfil> perfis = f.vincular();
        assertEquals("310001", porId(perfis, "alrs", "10").tse.get("2022"));
        assertEquals("320001", porId(perfis, "ales", "20").tse.get("2022"));
        assertEquals("330001", porId(perfis, "alep", "30").tse.get("2022"));
        assertTrue(porId(perfis, "alep", "31").tse.isEmpty(), "Fallback sem título em ALEP não deve chutar entre dois candidatos");
    }

    @Test
    void emendasVinculamPorNomesAposFusaoCivilTituloEDesambiguacaoPorMandatoFederal(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        // 1. Nome parlamentar alternativo após fusão Câmara + Senado.
        f.pessoa("camara", "101", "Fulano Federal", "deputado_federal", "SP", false, "2019-02-01", "2023-01-31");
        f.camaraDetalhe("101", "FULANO OLIVEIRA", "60606060606");
        f.pessoa("senado", "501", "Fulano Senador", "senador", "BR", true, "2023-02-01", "2031-01-31");
        f.senadoDetalhe("501", "FULANO OLIVEIRA", "1970-08-15");
        f.candidatura(2022, "5012022", "SENADOR", "SP", "FULANO SENADOR", "AAA", true,
                "FULANO OLIVEIRA", "60606060606", "15/08/1970");

        // 2. Fallback por nome civil e por título.
        f.pessoa("camara", "102", "Beltrano", "deputado_federal", "PR", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("102", "BELTRANO SOUZA JUNIOR", "70707070707");

        // 3. Homônimos em períodos distintos: mandato vigente no ano da emenda desambigua.
        f.pessoa("camara", "201", "Homonimo Silva", "deputado_federal", "PI", false, "2019-02-01", "2023-01-31");
        f.camaraDetalhe("201", "HOMONIMO SILVA ANTIGO", "80808080808");
        f.pessoa("camara", "202", "Homonimo Silva", "deputado_federal", "PI", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("202", "HOMONIMO SILVA NOVO", "90909090909");

        // 4. Homônimos com mandatos sobrepostos no ano da emenda: continua ambíguo e não atribui.
        f.pessoa("camara", "301", "Duplo Caso", "deputado_federal", "RJ", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("301", "DUPLO UM", "12121212121");
        f.pessoa("camara", "302", "Duplo Caso", "deputado_federal", "MG", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("302", "DUPLO DOIS", "23232323232");

        f.emenda("A1", List.of("FULANO SENADOR"), 2024, "2024A1");
        f.emenda("A2", List.of("BELTRANO SOUZA JUNIOR"), 2024, "2024A2");
        f.emenda("A3", List.of("DR. BELTRANO"), 2025, "2025A3");
        f.emenda("A4", List.of("Homonimo Silva"), 2025, "2025A4");
        f.emenda("A5", List.of("Duplo Caso"), 2025, "2025A5");

        List<Perfil> perfis = f.vincular();
        Perfil p101 = porId(perfis, "camara", "101");
        assertEquals(List.of("2024A1"), codigosEmenda(p101));

        Perfil p102 = porId(perfis, "camara", "102");
        assertEquals(List.of("2024A2", "2025A3"), codigosEmenda(p102));

        Perfil p201 = porId(perfis, "camara", "201");
        Perfil p202 = porId(perfis, "camara", "202");
        assertTrue(codigosEmenda(p201).isEmpty());
        assertEquals(List.of("2025A4"), codigosEmenda(p202));

        assertTrue(codigosEmenda(porId(perfis, "camara", "301")).isEmpty());
        assertTrue(codigosEmenda(porId(perfis, "camara", "302")).isEmpty());
    }

    @Test
    void emendasExigemMandatoFederalEmAoMenosUmAnoDoCodigo(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        // Deputado de 2023-2027 com o mesmo nome de um ex-deputado da 55ª legislatura (fora da cobertura).
        f.pessoa("camara", "401", "Apelido Comum", "deputado_federal", "RJ", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("401", "FULANO DO RIO", "11111111111");
        // Parlamentar da 55ª que voltou na 57ª com o mesmo código de autor na CGU (emendas em 2019 e em 2024).
        f.pessoa("camara", "402", "Deputado Que Voltou", "deputado_federal", "DF", true, "2023-02-01", "2027-01-31");
        f.camaraDetalhe("402", "CICLANO DO DF", "22222222222");
        // Eleito em 2026 com posse prevista em 2027 e mesmo nome de urna de ex-deputado de 2019.
        f.legislaturaCamara(57, "2023-02-01", "2027-01-31");
        f.candidatura(2026, "990001", "DEPUTADO FEDERAL", "SC", "NOME DE FAMILIA", "AAA", true,
                "FILHO NOME DE FAMILIA", "33333333333", "01/01/1998");

        f.emenda("C1", List.of("Apelido Comum"), 2019, "2019C1");
        f.emenda("C2", List.of("Apelido Comum"), 2024, "2024C2");
        f.emendasDoAutor("C3", List.of("Deputado Que Voltou"), List.of(2019, 2024));
        f.emenda("C4", List.of("NOME DE FAMILIA"), 2019, "2019C4");

        List<Perfil> perfis = f.vincular();
        assertEquals(List.of("2024C2"), codigosEmenda(porId(perfis, "camara", "401")),
                "Código exclusivo de 2019 não entra em perfil sem mandato federal em 2019");
        assertEquals(List.of("2019C3", "2024C3"), codigosEmenda(porId(perfis, "camara", "402")),
                "Mesmo código com mandato em 2024 mantém as emendas de 2019 e 2024");
        Perfil eleito2026 = perfis.stream().filter(p -> "tse-990001".equals(p.id)).findFirst().orElseThrow();
        assertTrue(codigosEmenda(eleito2026).isEmpty(), "Eleito para 2027 não recebe emendas de 2019");
    }

    @Test
    void apoioAEmendaLigaPeloCodigoDoAutorEDepoisPeloNome(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        f.pessoa("camara", "601", "Fulana Autora", "deputado_federal", "SP", true, "2023-02-01", "2027-01-31");
        f.pessoa("camara", "602", "Beltrano Suplente", "deputado_federal", "SC", false, "2023-02-01", "2024-01-31");
        f.pessoa("camara", "603", "Homônimo Antigo", "deputado_federal", "PI", false, "2019-02-01", "2020-01-31");
        f.emenda("4001", List.of("FULANA AUTORA"), 2024, "202440010001");
        Json.gravar(f.ctx.normalizado().resolve("cgu").resolve("apoios.json"), Json.SAIDA.readTree("""
                [{"ano":2024,"empenhos":[
                  {"apoiadores":[{"codigo":"4001","nome":"OUTRA GRAFIA"},{"codigo":"4540","nome":"BELTRANO SUPLENTE"}]},
                  {"apoiadores":[{"codigo":null,"nome":"Beltrano Suplente"},{"codigo":"4541","nome":"HOMONIMO ANTIGO"},{"codigo":"5041","nome":"COMISSÃO DA SAÚDE"}]}]}]"""));

        List<Perfil> perfis = f.vincular();
        assertEquals(Set.of("4001"), porId(perfis, "camara", "601").chavesDeApoio, "o código vale mesmo com outra grafia");
        assertEquals(Set.of("4540", "BELTRANO SUPLENTE"), porId(perfis, "camara", "602").chavesDeApoio);
        assertEquals(Set.of(), porId(perfis, "camara", "603").chavesDeApoio, "sem mandato federal no ano do apoio");
    }

    @Test
    void perfilSoDoTseCapitalizaNomeDeUrnaMantendoPreposicoes(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"),
                "- cargo: governador\n  eleicao: 2022\n  inicio: '2023-01-01'\n  fim: '2026-12-31'\n");
        f.candidatura(2022, "770001", "GOVERNADOR", "SP", "MARIA DO CARMO E SILVA", "PL", true,
                "MARIA DO CARMO E SILVA", "11100011100", "01/01/1970");
        f.candidatura(2022, "770002", "GOVERNADOR", "RJ", "JOSÉ D'ÁVILA II", "PT", true,
                "JOSE DAVILA", "22200022200", "02/02/1971");
        f.candidatura(2022, "770003", "GOVERNADOR", "MG", "SARGENTO MELLO-CASAL", "MDB", true,
                "MELLO CASAL", "33300033300", "03/03/1972");

        List<Perfil> perfis = f.vincular();
        Perfil sp = perfis.stream().filter(p -> "tse-770001".equals(p.id)).findFirst().orElseThrow();
        Perfil rj = perfis.stream().filter(p -> "tse-770002".equals(p.id)).findFirst().orElseThrow();
        Perfil mg = perfis.stream().filter(p -> "tse-770003".equals(p.id)).findFirst().orElseThrow();

        assertEquals("Maria do Carmo e Silva", sp.nome);
        assertEquals("José D'Ávila II", rj.nome);
        assertEquals("Sargento Mello-Casal", mg.nome);
        assertEquals("MARIA DO CARMO E SILVA", sp.bloco("candidaturas").getFirst().get("nome_urna").stringValue());
    }

    private static final String REGRA_DEPUTADO_ESTADUAL_SP = "- cargo: deputado_estadual\n  ente: SP\n  eleicao: 2026\n"
            + "  inicio: '2027-02-01'\n  fim: '2031-02-01'\n  fonte_id: alesp-legislacao\n";

    @Test
    void deputadoEstadualEleitoGanhaPossePrevistaSoNaUfDaRegra(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), REGRA_DEPUTADO_ESTADUAL_SP);
        f.candidatura(2026, "880001", "DEPUTADO ESTADUAL", "SP", "FULANA DE TAL", "PL", true,
                "FULANA DE TAL", "44400044400", "04/04/1980");
        f.candidatura(2026, "880002", "DEPUTADO ESTADUAL", "RJ", "CICLANO SOUZA", "PT", true,
                "CICLANO SOUZA", "55500055500", "05/05/1981");
        f.candidatura(2026, "880003", "DEPUTADO ESTADUAL", "SP", "BELTRANO LIMA", "MDB", false,
                "BELTRANO LIMA", "66600066600", "06/06/1982");

        List<Perfil> perfis = f.vincular();
        Perfil sp = perfis.stream().filter(p -> "tse-880001".equals(p.id)).findFirst().orElseThrow();
        assertEquals("Eleito em 2026; posse prevista em 2027-02-01", sp.situacao);
        assertEquals(Perfil.POSSE_PREVISTA, sp.prioridade);
        JsonNode mandato = sp.bloco("mandatos").getFirst();
        assertEquals("deputado_estadual", mandato.get("cargo").stringValue());
        assertEquals("estadual", mandato.get("esfera").stringValue());
        assertEquals("SP", mandato.get("ente").stringValue());
        assertEquals("2027-02-01", mandato.get("inicio").stringValue());
        assertEquals("2031-02-01", mandato.get("fim").stringValue());
        assertEquals("alesp-legislacao", mandato.get("fonte_id").stringValue());
        assertTrue(perfis.stream().noneMatch(p -> "tse-880002".equals(p.id)), "A regra de SP não vale para o eleito do RJ");
        assertTrue(perfis.stream().noneMatch(p -> "tse-880003".equals(p.id)), "Suplente não ganha mandato");
    }

    @Test
    void deputadoDistritalEleitoGanhaPossePrevistaPelaLeiOrganica(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), "- cargo: deputado_distrital\n  ente: DF\n"
                + "  eleicao: 2026\n  inicio: '2027-01-06'\n  fim: '2031-01-06'\n  fonte_id: lei-organica-df\n");
        f.candidatura(2026, "890001", "DEPUTADO DISTRITAL", "DF", "SICRANA ALVES", "PSB", true,
                "SICRANA ALVES", "77700077700", "07/07/1983");
        f.candidatura(2026, "890002", "DEPUTADO ESTADUAL", "GO", "BELTRANO DIAS", "PL", true,
                "BELTRANO DIAS", "88800088800", "08/08/1984");

        List<Perfil> perfis = f.vincular();
        Perfil df = perfis.stream().filter(p -> "tse-890001".equals(p.id)).findFirst().orElseThrow();
        assertEquals("Eleito em 2026; posse prevista em 2027-01-06", df.situacao);
        JsonNode mandato = df.bloco("mandatos").getFirst();
        assertEquals("deputado_distrital", mandato.get("cargo").stringValue());
        assertEquals("DF", mandato.get("ente").stringValue());
        assertEquals("2027-01-06", mandato.get("inicio").stringValue());
        assertTrue(perfis.stream().noneMatch(p -> "tse-890002".equals(p.id)), "A regra distrital não vale para deputado estadual");
    }

    @Test
    void vicePresidenteEleitoSaiNaEsferaFederalSemUf(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp);
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), "- cargo: vice_presidente\n"
                + "  eleicao: 2022\n  inicio: '2023-01-01'\n  fim: '2027-01-05'\n  fonte_id: planalto-legislacao\n");
        f.candidatura(2022, "900001", "VICE-PRESIDENTE", "BR", "FULANO VICE", "PSB", true,
                "FULANO VICE", "11100011100", "01/01/1960");

        Perfil vice = f.vincular().stream().filter(p -> "tse-900001".equals(p.id)).findFirst().orElseThrow();
        assertEquals("vice_presidente", vice.cargo);
        assertEquals("Mandato vigente (eleito em 2022), até 2027-01-05", vice.situacao);
        JsonNode mandato = vice.bloco("mandatos").getFirst();
        assertEquals("federal", mandato.get("esfera").stringValue());
        assertEquals("BR", mandato.get("ente").stringValue());
        assertTrue(mandato.get("uf").isNull());
    }

    @Test
    void viceGovernadorQueConcorreAOutroCargoSegueNoMandato(@TempDir Path tmp) throws IOException {
        // O vice não precisa renunciar para concorrer (Constituição, art. 14, § 6º, só fala do chefe do Executivo).
        Fixture f = new Fixture(tmp);
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), "- cargo: vice_governador\n"
                + "  eleicao: 2022\n  inicio: '2023-01-01'\n  fim: '2027-01-06'\n  fonte_id: planalto-legislacao\n");
        f.candidatura(2022, "910001", "VICE-GOVERNADOR", "MG", "CICLANA VICE", "NOVO", true,
                "CICLANA VICE", "22200022200", "02/02/1970");
        f.candidatura(2026, "910002", "GOVERNADOR", "MG", "CICLANA VICE", "NOVO", false,
                "CICLANA VICE", "22200022200", "02/02/1970");

        Perfil vice = f.vincular().stream().filter(p -> "tse-910001".equals(p.id)).findFirst().orElseThrow();
        assertEquals("vice_governador", vice.cargo);
        assertEquals("Mandato vigente (eleito em 2022), até 2027-01-06", vice.situacao);
        JsonNode mandato = vice.bloco("mandatos").getFirst();
        assertEquals("estadual", mandato.get("esfera").stringValue());
        assertEquals("MG", mandato.get("uf").stringValue());
        assertEquals("2027-01-06", mandato.get("fim").stringValue());
    }

    @Test
    void viceQueTambemFoiEleitoDeOutroCargoMantemOIdentificadorDoPerfil(@TempDir Path tmp) throws IOException {
        // A regra do vice vem antes no arquivo, mas é aplicada depois: o perfil publicado antes não muda de id (ADR-0006).
        Fixture f = new Fixture(tmp);
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), "- cargo: vice_governador\n"
                + "  eleicao: 2022\n  inicio: '2023-01-01'\n  fim: '2027-01-06'\n  fonte_id: planalto-legislacao\n"
                + REGRA_DEPUTADO_ESTADUAL_SP);
        f.candidatura(2022, "920001", "VICE-GOVERNADOR", "SP", "FULANA VICE", "PSD", true,
                "FULANA VICE", "33300033300", "03/03/1975");
        f.candidatura(2026, "920002", "DEPUTADO ESTADUAL", "SP", "FULANA VICE", "PSD", true,
                "FULANA VICE", "33300033300", "03/03/1975");

        List<Perfil> perfis = f.vincular();
        assertTrue(perfis.stream().noneMatch(p -> "tse-920001".equals(p.id)), "O vice não ganha perfil à parte");
        Perfil p = perfis.stream().filter(q -> "tse-920002".equals(q.id)).findFirst().orElseThrow();
        assertEquals(List.of("deputado_estadual", "vice_governador"),
                p.bloco("mandatos").stream().map(m -> m.get("cargo").stringValue()).sorted().toList());
        assertEquals("Mandato vigente (eleito em 2022), até 2027-01-06", p.situacao);
    }

    @Test
    void depoisDaPosseDeputadoEstadualSemRegistroDaAssembleiaFicaSemExercicio(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp, Instant.parse("2027-03-01T12:00:00Z"));
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), REGRA_DEPUTADO_ESTADUAL_SP);
        f.candidatura(2026, "880001", "DEPUTADO ESTADUAL", "SP", "FULANA DE TAL", "PL", true,
                "FULANA DE TAL", "44400044400", "04/04/1980");

        Perfil sp = f.vincular().stream().filter(p -> "tse-880001".equals(p.id)).findFirst().orElseThrow();
        assertEquals("Eleito em 2026; sem registro de exercício na Assembleia Legislativa", sp.situacao);
        assertEquals(Perfil.FORA_DE_EXERCICIO, sp.prioridade);
    }

    @Test
    void depoisDaPosseValeOMandatoQueAAssembleiaRegistra(@TempDir Path tmp) throws IOException {
        Fixture f = new Fixture(tmp, Instant.parse("2027-03-01T12:00:00Z"));
        Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), REGRA_DEPUTADO_ESTADUAL_SP);
        f.pessoa("alesp", "77", "Fulana de Tal", "deputado_estadual", "SP", true, "2027-02-01", "2031-01-31");
        f.candidatura(2026, "880001", "DEPUTADO ESTADUAL", "SP", "FULANA DE TAL", "PL", true,
                "FULANA DE TAL", "44400044400", "04/04/1980");

        List<Perfil> perfis = f.vincular();
        Perfil p = porId(perfis, "alesp", "77");
        assertEquals("880001", p.tse.get("2026"));
        assertEquals(1, p.bloco("mandatos").stream().filter(m -> "deputado_estadual".equals(m.get("cargo").stringValue())).count());
        assertTrue(perfis.stream().noneMatch(q -> "tse-880001".equals(q.id)), "O eleito que a assembleia registra não ganha outro perfil");
    }

    @Test
    void eleitoFicaNaListaAntesEDepoisDaPosse(@TempDir Path antes, @TempDir Path depois) throws IOException {
        // Antes da posse, quem está em exercício só tem a eleição no mandato previsto. Depois, a casa já registra o mandato novo.
        Map<Path, Instant> datas = Map.of(antes, CAPTURA, depois, Instant.parse("2027-03-01T12:00:00Z"));
        for (Map.Entry<Path, Instant> data : datas.entrySet()) {
            Fixture f = new Fixture(data.getKey(), data.getValue());
            Files.writeString(f.raiz.resolve("contrib").resolve("mandatos.yaml"), REGRA_DEPUTADO_ESTADUAL_SP
                    + "- cargo: governador\n  eleicao: 2026\n  inicio: '2027-01-06'\n  fim: '2031-01-06'\n  fonte_id: planalto-legislacao\n");
            f.pessoa("alesp", "77", "Fulana de Tal", "deputado_estadual", "SP", true, "2023-03-15", "2031-01-31");
            f.candidatura(2026, "880001", "DEPUTADO ESTADUAL", "SP", "FULANA DE TAL", "PL", true,
                    "FULANA DE TAL", "44400044400", "04/04/1980");
            f.candidatura(2026, "880004", "GOVERNADOR", "SP", "SICRANA ALVES", "PT", true,
                    "SICRANA ALVES", "77700077700", "07/07/1983");
            f.candidatura(2026, "880005", "GOVERNADOR", "RJ", "BELTRANO LIMA", "MDB", false,
                    "BELTRANO LIMA", "66600066600", "06/06/1982");

            JsonNode doc = f.listaDeEleitos(f.vincular());

            boolean antesDaPosse = data.getValue().equals(CAPTURA);
            assertEquals("[{\"politico_id\":\"alesp-77\",\"nome\":\"Fulana de Tal\",\"cargo\":\"deputado_estadual\",\"uf\":\"SP\","
                    + "\"partido\":\"PL\",\"resultado\":\"ELEITO POR QP\",\"posse\":\"2027-02-01\","
                    + "\"hoje\":{\"cargo\":\"deputado_estadual\",\"ente\":\"SP\",\"uf\":\"SP\"}},"
                    + "{\"politico_id\":\"tse-880004\",\"nome\":\"Sicrana Alves\",\"cargo\":\"governador\",\"uf\":\"SP\","
                    + "\"partido\":\"PT\",\"resultado\":\"ELEITO POR QP\",\"posse\":\"2027-01-06\","
                    + "\"hoje\":" + (antesDaPosse ? "null" : "{\"cargo\":\"governador\",\"ente\":\"SP\",\"uf\":\"SP\"}") + "}]",
                    doc.get("eleitos").toString());
            assertEquals("[{\"cargo\":\"governador\",\"uf\":\"RJ\",\"candidaturas\":1}]", doc.get("sem_resultado").toString());
        }
    }

    private static ObjectNode eleita(String sq, String nomeUrna, String partido) {
        ObjectNode c = Json.SAIDA.createObjectNode();
        c.put("sq", sq);
        c.put("ano", 2024);
        c.put("eleito", true);
        c.put("nome_urna", nomeUrna);
        c.put("partido", partido);
        return c;
    }

    private static Tse.Chave pessoa(String nomeCivil, String nascimento) {
        return new Tse.Chave(null, nomeCivil, "SP", nascimento, "VEREADOR");
    }

    @Test
    void vereadorComNomeParlamentarDiferenteDoNomeDeUrnaCasaComAUnicaEleitaDoPartido() {
        List<JsonNode> eleitas = List.of(
                eleita("1", "BELTRANO", "PV"),
                eleita("2", "CICRANA", "PT"),
                eleita("3", "TADEU PRAIA", "PODE"),
                eleita("4", "ZECA", "UNIÃO"),
                eleita("5", "FULANO BELTRANO", "UNIÃO"));
        Map<String, Tse.Chave> chaves = Map.of(
                "1", pessoa("JOSE ROBERTO BELTRANO", "1960-01-01"),
                "2", pessoa("CICRANA RENATA SOUZA", "1985-02-02"),
                "3", pessoa("MARCIO TADEU LAGO", "1975-03-03"),
                "4", pessoa("JOSE CARLOS DOS SANTOS", "1970-04-04"),
                "5", pessoa("FULANO BELTRANO DA SILVA", "1980-05-05"));
        // Nome de urna contido no nome parlamentar, no mesmo partido.
        assertEquals("1", Vinculo.eleitaDoMesmoPartido(eleitas, "Roberto Beltrano", "PV", chaves).get("sq").stringValue());
        assertEquals("4", Vinculo.eleitaDoMesmoPartido(eleitas, "Zeca Leite", "União", chaves).get("sq").stringValue());
        // Nome parlamentar contido no nome civil.
        assertEquals("3", Vinculo.eleitaDoMesmoPartido(eleitas, "Tadeu Lago", "PODE", chaves).get("sq").stringValue());
        assertEquals("2", Vinculo.eleitaDoMesmoPartido(eleitas, "Cicrana Souza", "PT", chaves).get("sq").stringValue());
        // Partido diferente: o homônimo parcial de outro partido não casa.
        assertNull(Vinculo.eleitaDoMesmoPartido(eleitas, "Roberto Beltrano", "PT", chaves));
        // Sem partido ou sem nome não há vínculo.
        assertNull(Vinculo.eleitaDoMesmoPartido(eleitas, "Roberto Beltrano", null, chaves));
        assertNull(Vinculo.eleitaDoMesmoPartido(eleitas, " ", "PV", chaves));
    }

    @Test
    void doisEleitosPossiveisNoMesmoPartidoFicamSemVinculo() {
        List<JsonNode> eleitas = List.of(eleita("1", "BELTRANO", "PV"), eleita("2", "ROBERTO", "PV"));
        Map<String, Tse.Chave> chaves = Map.of(
                "1", pessoa("JOSE BELTRANO", "1960-01-01"),
                "2", pessoa("ROBERTO ALVES", "1962-01-01"));
        assertNull(Vinculo.eleitaDoMesmoPartido(eleitas, "Roberto Beltrano", "PV", chaves));
    }

    @Test
    void tituloSozinhoNaoLigaVereadorACandidatura() {
        List<JsonNode> eleitas = List.of(eleita("1", "PROFESSOR", "PV"), eleita("2", "DR. ANTONIO", "PV"));
        Map<String, Tse.Chave> chaves = Map.of(
                "1", pessoa("CARLOS LIMA", "1960-01-01"),
                "2", pessoa("ANTONIO PRADO", "1962-01-01"));
        // "Professor" é título: não liga "Professor Toninho" ao eleito de nome de urna "PROFESSOR".
        assertNull(Vinculo.eleitaDoMesmoPartido(eleitas, "Professor Toninho", "PV", chaves));
        // Sem o título, o nome de urna cabe no nome parlamentar.
        assertEquals("2", Vinculo.eleitaDoMesmoPartido(eleitas, "Dr. Antonio Prado", "PV", chaves).get("sq").stringValue());
    }

    @Test
    void eleicaoMunicipalVigenteValeDaPosseAteAPosseSeguinte() {
        assertEquals(2024, Vinculo.eleicaoMunicipalVigente(java.time.LocalDate.of(2026, 11, 15)));
        assertEquals(2020, Vinculo.eleicaoMunicipalVigente(java.time.LocalDate.of(2024, 12, 31)));
        assertEquals(2024, Vinculo.eleicaoMunicipalVigente(java.time.LocalDate.of(2025, 1, 1)));
        assertEquals(2028, Vinculo.eleicaoMunicipalVigente(java.time.LocalDate.of(2029, 1, 1)));
    }

    private static Perfil porId(List<Perfil> perfis, String casa, String id) {
        for (Perfil p : perfis) {
            if (id.equals(p.ids.get(casa))) {
                return p;
            }
        }
        return null;
    }

    private static List<String> codigosEmenda(Perfil p) {
        List<String> codigos = new ArrayList<>();
        for (JsonNode n : p.bloco("emendas")) {
            codigos.add(n.get("codigo").stringValue());
        }
        codigos.sort(null);
        return codigos;
    }

    private static final class Fixture {
        private final Path raiz;
        private final Path dados;
        private final Contexto ctx;
        private final Map<String, ArrayNode> pessoasPorCasa = new java.util.LinkedHashMap<>();
        private final List<Tse.Linha> linhasTse = new ArrayList<>();
        private final Map<String, List<String>> csvPorAno = new java.util.LinkedHashMap<>();
        private final List<Cgu.AutorDeEmendas> autoresEmendas = new ArrayList<>();
        private final Eleitos eleitos = new Eleitos();

        Fixture(Path raiz) throws IOException {
            this(raiz, CAPTURA);
        }

        Fixture(Path raiz, Instant agora) throws IOException {
            this.raiz = raiz;
            this.dados = raiz.resolve("data");
            Files.createDirectories(raiz.resolve("contrib"));
            Files.writeString(raiz.resolve("contrib").resolve("mandatos.yaml"), "[]\n");
            this.ctx = new Contexto(raiz, dados, null, null, agora, null);
        }

        void pessoa(String casa, String id, String nome, String cargo, String uf, boolean emExercicio,
                String inicio, String fim) throws IOException {
            Path dir = ctx.normalizado().resolve(casa);
            Files.createDirectories(dir.resolve("blocos"));

            ObjectNode pessoa = Json.SAIDA.createObjectNode();
            pessoa.put("fonte", casa);
            pessoa.put("id_fonte", id);
            pessoa.put("nome", nome);
            pessoa.put("cargo", cargo);
            pessoa.put("esfera", "camara".equals(casa) || "senado".equals(casa) ? "federal" : "estadual");
            pessoa.put("ente", "senado".equals(casa) ? "BR" : uf);
            pessoa.put("uf", uf);
            pessoa.put("partido", "AAA");
            pessoa.put("situacao", emExercicio ? "Exercício" : "Fim de mandato");
            pessoa.put("em_exercicio", emExercicio);
            pessoa.set("links", Json.SAIDA.createArrayNode());
            pessoasPorCasa.computeIfAbsent(casa, k -> Json.SAIDA.createArrayNode()).add(pessoa);
            Json.gravar(dir.resolve("pessoas.json"), pessoasPorCasa.get(casa));

            ObjectNode mandato = Json.SAIDA.createObjectNode();
            mandato.put("cargo", cargo);
            mandato.put("esfera", pessoa.get("esfera").stringValue());
            mandato.put("ente", pessoa.get("ente").stringValue());
            mandato.put("uf", uf);
            mandato.put("inicio", inicio);
            mandato.put("fim", fim);
            mandato.put("situacao", emExercicio ? "Exercício" : "Fim de mandato");
            mandato.put("fonte_id", casa + "-teste");
            mandato.put("url_origem", "https://exemplo.invalid/" + casa + "/" + id);
            mandato.put("capturado_em", CAPTURA.toString());

            ObjectNode blocos = Json.SAIDA.createObjectNode();
            ArrayNode mandatos = Json.SAIDA.createArrayNode().add(mandato);
            blocos.set("mandatos", mandatos);
            blocos.set("fontes", Json.SAIDA.valueToTree(Registros.fontesDosBlocos(blocos)));
            Json.gravar(dir.resolve("blocos").resolve(id + ".json"), blocos);
        }

        void camaraDetalhe(String id, String nomeCivil, String cpf) throws IOException {
            ObjectNode root = Json.SAIDA.createObjectNode();
            ObjectNode dadosDep = Json.SAIDA.createObjectNode();
            dadosDep.put("nomeCivil", nomeCivil);
            dadosDep.put("cpf", cpf);
            root.set("dados", dadosDep);
            gravarJsonRaw("camara", "deputados/" + id + ".json", "https://exemplo.invalid/camara/" + id, root);
        }

        void senadoDetalhe(String id, String nomeCompleto, String nascimento) throws IOException {
            ObjectNode ident = Json.SAIDA.createObjectNode().put("NomeCompletoParlamentar", nomeCompleto);
            ObjectNode basicos = Json.SAIDA.createObjectNode().put("DataNascimento", nascimento);
            ObjectNode parl = Json.SAIDA.createObjectNode();
            parl.set("IdentificacaoParlamentar", ident);
            parl.set("DadosBasicosParlamentar", basicos);
            ObjectNode root = Json.SAIDA.createObjectNode();
            root.set("DetalheParlamentar", Json.SAIDA.createObjectNode().set("Parlamentar", parl));
            gravarJsonRaw("senado", "senador/" + id + ".json", "https://exemplo.invalid/senado/" + id, root);
        }

        void candidatura(int ano, String sq, String cargo, String uf, String nomeUrna, String partido, boolean eleito,
                String nomeCivil, String cpf, String nascimentoBr) {
            Candidatura c = new Candidatura(ano, 1, cargo, uf, nomeUrna, partido, "1010", "APTO",
                    eleito ? "ELEITO POR QP" : "SUPLENTE", null, null, null, List.of(), PROV);
            linhasTse.add(new Tse.Linha(sq, ano, cargo, uf, nomeUrna, partido, eleito, c));
            String linhaCsv = String.join(";", q(sq), q(cargo), q(uf), q(nomeCivil), q(cpf), q("123456789012"), q(nascimentoBr));
            csvPorAno.computeIfAbsent(String.valueOf(ano), k -> new ArrayList<>()).add(linhaCsv);
        }

        void emenda(String autorCodigo, List<String> nomes, int ano, String codigoEmenda) {
            emendasDoAutor(autorCodigo, nomes, List.of(ano), List.of(codigoEmenda));
        }

        void emendasDoAutor(String autorCodigo, List<String> nomes, List<Integer> anos) {
            List<String> codigos = new ArrayList<>();
            for (int ano : anos) {
                codigos.add(ano + autorCodigo);
            }
            emendasDoAutor(autorCodigo, nomes, anos, codigos);
        }

        private void emendasDoAutor(String autorCodigo, List<String> nomes, List<Integer> anos, List<String> codigos) {
            Prov provCgu = new Prov("cgu-transparencia", "https://exemplo.invalid/emendas", CAPTURA);
            List<Cgu.Emenda> lista = new ArrayList<>();
            for (int i = 0; i < anos.size(); i++) {
                lista.add(new Cgu.Emenda(anos.get(i), "Emenda Individual", codigos.get(i), "0001", null, "BR",
                        "Saúde", "Atenção Básica", "Prog", "Acao", new BigDecimal("100.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, provCgu));
            }
            autoresEmendas.add(new Cgu.AutorDeEmendas(autorCodigo, nomes, lista));
        }

        void legislaturaCamara(int id, String inicio, String fim) throws IOException {
            ObjectNode root = Json.SAIDA.createObjectNode();
            ObjectNode leg = Json.SAIDA.createObjectNode().put("id", id).put("dataInicio", inicio).put("dataFim", fim);
            root.set("dados", Json.SAIDA.createArrayNode().add(leg));
            gravarJsonRaw("camara", "legislatura.json", "https://exemplo.invalid/camara/legislaturas/" + id, root);
        }

        List<Perfil> vincular() throws IOException {
            Files.createDirectories(ctx.normalizado().resolve("tse"));
            Json.gravar(ctx.normalizado().resolve("tse").resolve("candidaturas.json"), linhasTse);
            for (var e : csvPorAno.entrySet()) {
                gravarTseZip(e.getKey(), e.getValue());
            }
            if (!autoresEmendas.isEmpty()) {
                Files.createDirectories(ctx.normalizado().resolve("cgu"));
                Json.gravar(ctx.normalizado().resolve("cgu").resolve("emendas.json"), autoresEmendas);
            }
            return Vinculo.perfis(ctx, new Catalogo(), eleitos);
        }

        /** O que a publicação gravaria em eleitos/2026.json com estes perfis. */
        JsonNode listaDeEleitos(List<Perfil> perfis) {
            ArrayNode indice = Json.SAIDA.createArrayNode();
            for (Perfil p : perfis) {
                indice.add(Json.SAIDA.createObjectNode().put("id", p.id).put("nome", p.nome).put("cargo", p.cargo).put("ente", p.ente)
                        .put("uf", p.uf).put("em_exercicio", p.emExercicio));
            }
            Path schemas = Contexto.acharRaiz(Path.of("").toAbsolutePath()).resolve("schemas");
            Contexto comSchemas = new Contexto(raiz, dados, null, new Validador(schemas), ctx.agora(), null);
            assertEquals(List.of(), eleitos.gravar(comSchemas, dados.resolve("eleitos"), indice));
            return Json.ler(dados.resolve("eleitos").resolve("2026.json"));
        }

        private void gravarJsonRaw(String fonte, String rel, String url, JsonNode root) throws IOException {
            Path destino = ctx.raw().resolve(fonte).resolve(rel);
            Files.createDirectories(destino.getParent());
            Files.writeString(destino, Json.SAIDA.writeValueAsString(root));
            Coleta.Arquivo arq = new Coleta.Arquivo(url, "raw/" + fonte + "/" + rel, "abc", 10L, CAPTURA);
            Json.gravar(destino.resolveSibling(destino.getFileName() + ".meta.json"), arq, true);
        }

        private void gravarTseZip(String ano, List<String> linhas) throws IOException {
            String header = "\"SQ_CANDIDATO\";\"DS_CARGO\";\"SG_UF\";\"NM_CANDIDATO\";\"NR_CPF_CANDIDATO\";"
                    + "\"NR_TITULO_ELEITORAL_CANDIDATO\";\"DT_NASCIMENTO\"";
            StringBuilder csv = new StringBuilder(header).append("\r\n");
            for (String l : linhas) {
                csv.append(l).append("\r\n");
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("consulta_cand_" + ano + "_BRASIL.csv"));
                zip.write(csv.toString().getBytes(StandardCharsets.ISO_8859_1));
                zip.closeEntry();
            }
            String rel = "consulta_cand_" + ano + ".zip";
            Path destino = ctx.raw().resolve("tse").resolve(rel);
            Files.createDirectories(destino.getParent());
            Files.write(destino, bytes.toByteArray());
            Coleta.Arquivo arq = new Coleta.Arquivo("https://exemplo.invalid/" + rel, "raw/tse/" + rel,
                    "abc", bytes.size(), CAPTURA);
            Json.gravar(destino.resolveSibling(destino.getFileName() + ".meta.json"), arq, true);
        }

        private static String q(String valor) {
            return "\"" + valor + "\"";
        }
    }
}
