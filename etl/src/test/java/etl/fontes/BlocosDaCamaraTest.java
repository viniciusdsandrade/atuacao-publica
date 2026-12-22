package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Trecho da resposta de ObterPartidosBlocoCD para a 57ª legislatura, vista em 2026-12-21, com os rótulos do arquivo de orientações. */
class BlocosDaCamaraTest {

    @TempDir
    Path tmp;
    private final BlocosDaCamara blocos = new BlocosDaCamara();

    @BeforeEach
    void preparar() throws IOException {
        Path arquivo = tmp.resolve("L57.xml");
        Files.writeString(arquivo, "<?xml version=\"1.0\" encoding=\"utf-8\"?><blocos>"
                + bloco("2", partido("PT", "01/02/2023", ""), partido("PCdoB", "01/02/2023", ""), partido("PV", "01/02/2023", ""))
                + bloco("2", partido("PSDB", "01/02/2023", ""), partido("CIDADANIA", "01/02/2023", ""))
                + bloco("1", partido("PL", "01/02/2023", "16/03/2023"), partido("MDB", "01/02/2023", "31/01/2025"), partido("PSD", "01/02/2023", "31/01/2025"),
                        partido("REPUBLICANOS", "01/02/2023", "31/01/2025"), partido("PODE", "01/02/2023", "31/01/2025"), partido("PSC", "01/02/2023", "22/08/2023"))
                + bloco("1", partido("UNIÃO", "19/04/2023", "31/01/2025"), partido("PP", "19/04/2023", "31/01/2025"), partido("PSB", "19/04/2023", "05/02/2024"),
                        partido("PRD", "07/02/2024", "31/01/2025"))
                + bloco("1", partido("PL", "01/02/2025", "28/10/2025"), partido("UNIÃO", "01/02/2025", ""), partido("PP", "01/02/2025", ""),
                        partido("PSD", "01/02/2025", ""), partido("MDB", "01/02/2025", ""))
                + bloco("1", partido("AVANTE", "27/05/2025", "15/05/2026"), partido("SOLIDARIEDADE", "27/05/2025", "15/05/2026"), partido("PRD", "27/05/2025", "15/05/2026"))
                + "</blocos>");
        blocos.ler(arquivo);
    }

    /** Resposta de terceiros: o DOCTYPE que manda ler um arquivo da máquina é recusado. */
    @Test
    void respostaComDoctypeERecusada() throws IOException {
        Path fora = Files.writeString(tmp.resolve("fora.txt"), "CONTEUDO-DE-FORA");
        Path arquivo = tmp.resolve("com-doctype.xml");
        Files.writeString(arquivo, "<?xml version=\"1.0\" encoding=\"utf-8\"?><!DOCTYPE blocos [<!ENTITY fora SYSTEM \"" + fora.toUri() + "\">]>"
                + "<blocos><bloco><codTipoBloco>&fora;</codTipoBloco></bloco></blocos>");

        assertThrows(IllegalStateException.class, () -> new BlocosDaCamara().ler(arquivo));
    }

    @Test
    void rotuloTruncadoTrazOsPartidosDoBlocoNaData() {
        assertEquals(List.of("CIDADANIA", "PP", "PSB", "PSDB", "UNIÃO"), partidos("Bl UniPpFdrPsdbCid...", "2023-08-22"));
        assertEquals(List.of("CIDADANIA", "PP", "PRD", "PSDB", "UNIÃO"), partidos("Bl UniPpFdrPsdbCid...", "2024-12-19"));
        assertEquals(List.of("AVANTE", "PRD", "SOLIDARIEDADE"), partidos("Bl AvanSolidPrd...", "2026-05-13"));
    }

    @Test
    void federacaoSoEntraQuandoORotuloACita() {
        assertEquals(List.of("MDB", "PCdoB", "PL", "PP", "PSD", "PT", "PV", "UNIÃO"), partidos("Bl PlFdrPTUniPp...", "2025-02-11"));
        assertEquals(List.of("MDB", "PP", "PSD", "UNIÃO"), partidos("Bl UniPpPsd...", "2025-10-29"));
    }

    @Test
    void diaDaSaidaAindaContaNoBloco() {
        assertEquals(List.of("MDB", "PL", "PP", "PSD", "UNIÃO"), partidos("Bl PlUniPpPsd...", "2025-10-28"));
        assertEquals(List.of(), partidos("Bl PlUniPpPsd...", "2025-10-29"), "o PL já não estava no bloco");
    }

    @Test
    void rotuloCompletoNaoTrazQuemEleNaoCita() {
        assertEquals(List.of("MDB", "PODE", "PSC", "PSD", "REPUBLICANOS"), partidos("Bl MdbPsdRepPodePsc", "2023-08-16"));
        assertEquals(List.of("MDB", "PODE", "PSD", "REPUBLICANOS"), partidos("Bl MdbPsdRepPode", "2023-08-22"));
    }

    @Test
    void rotuloDePartidoDeLiderancaOuForaDaDataNaoEBloco() {
        for (String rotulo : List.of("PCdoB", "Republican", "PSDB", "Governo", "GOV.", "Bloco Parlamentar", "Fdr PSOL-REDE")) {
            assertEquals(List.of(), partidos(rotulo, "2023-08-22"), rotulo);
        }
        assertEquals(List.of(), partidos("Bl UniPpPsd...", "2023-03-14"));
    }

    @Test
    void paginaDeErroEListaSemBlocoNaoEntramNoCache() throws IOException {
        assertDoesNotThrow(() -> BlocosDaCamara.conferir(tmp.resolve("L57.xml")));
        for (String resposta : List.of("<html><body><p>Manutenção<br></body></html>", "Blocos não encontrados.", "<blocos/>",
                "<blocos>" + bloco("1", partido("PL", "", "")) + "</blocos>")) {
            Path recusada = tmp.resolve("recusada.xml");
            Files.writeString(recusada, resposta);
            assertThrows(IOException.class, () -> BlocosDaCamara.conferir(recusada), resposta);
        }
    }

    private List<String> partidos(String rotulo, String dia) {
        return blocos.partidos(rotulo, LocalDate.parse(dia));
    }

    private static String bloco(String tipo, String... partidos) {
        return "<bloco><idBloco>1</idBloco><codTipoBloco>" + tipo + "</codTipoBloco><Partidos>" + String.join("", partidos) + "</Partidos></bloco>";
    }

    /** A fonte escreve a data vazia com quebra de linha. */
    private static String partido(String sigla, String entrada, String saida) {
        return "<partido><siglaPartido>" + sigla + "</siglaPartido><dataAdesaoPartido>" + entrada + "</dataAdesaoPartido><dataDesligamentoPartido>\n        "
                + saida + "</dataDesligamentoPartido></partido>";
    }
}
