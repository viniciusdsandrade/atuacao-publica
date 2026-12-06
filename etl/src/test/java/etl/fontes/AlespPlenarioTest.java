package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import etl.Registros.Voto;

class AlespPlenarioTest {

    /** Relatório na pasta nova, como o da votação de 2026-12-01 (ADR-0122). */
    private static final String URL = "https://www.al.sp.gov.br/legis/docs/2026/12/2/310000026569.pdf";

    @Test
    void relatorioDoHostDaAlespEmQualquerPasta() {
        assertTrue(AlespPlenario.relatorio("https://www.al.sp.gov.br/repositorio/ementario/votacoes/65ba6948.pdf"));
        assertTrue(AlespPlenario.relatorio(URL));
        assertEquals("plenario/relatorios/310000026569.json", AlespPlenario.arquivoDoRelatorio(URL));
        assertFalse(AlespPlenario.relatorio("None"), "a API grava \"None\" quando não há arquivo");
        assertFalse(AlespPlenario.relatorio(null));
        assertFalse(AlespPlenario.relatorio("https://www.al.sp.gov.br.exemplo.com/votacao.pdf"));
    }

    @Test
    void listaDeAnoFechadoRenovaPorSemana() {
        LocalDate hoje = LocalDate.of(2026, 12, 7);
        assertEquals(Coleta.Politica.SEMPRE, AlespPlenario.politicaDaLista(2026, hoje));
        assertEquals(Coleta.Politica.SEMANAL, AlespPlenario.politicaDaLista(2024, hoje), "a fonte inclui votação antiga depois");
        assertEquals(Coleta.Politica.SEMANAL, AlespPlenario.politicaDaLista(2025, hoje));
        assertEquals(Coleta.Politica.SEMPRE, AlespPlenario.politicaDaLista(2025, LocalDate.of(2026, 3, 31)), "o ano anterior fica aberto até março");
    }

    /** Texto posicionado, como o FortesReport grava. O texto vai em Latin-1: "Ã" é o byte \303. */
    private static String t(double x, double y, String texto) {
        return "BT\r\n/F2 8 Tf\r\n" + x + " " + y + " Td\r\n(" + texto + ") Tj\r\nET\r\n";
    }

    /** Relatório no layout do painel: duas colunas de deputados e os totais ao pé. */
    private static byte[] relatorio(String sim) {
        String conteudo = "%PDF-1.2\r\n1 0 obj <<\r\n/Creator(FortesReport v0.3.10e)\r\n>> endobj\r\n"
                + t(31.5, 759.75, "PL 407/26 SALVO SUBEMENDAS E EMENDAS")
                + t(30.75, 706.5, "Parlamentar") + t(315.0, 706.5, "Parlamentar")
                + t(31.5, 693.75, "L") + t(42.75, 693.75, "\\301TILA JACOMUSSI") + t(181.5, 693.75, "FED PRD/SOLID") + t(232.5, 693.0, "Licenciado")
                + t(312.0, 693.75, "P") + t(323.25, 693.75, "ANDR\\311 DO PRADO") + t(462.0, 693.75, "PL") + t(513.0, 693.0, "---")
                + t(31.5, 681.75, "") + t(42.75, 681.75, "ALEX  MADUREIRA") + t(181.5, 681.75, "PL") + t(232.5, 681.0, "Sim")
                + t(312.0, 681.75, "") + t(323.25, 681.75, "CARLA S. MORANDO") + t(462.0, 681.75, "PSD") + t(513.0, 681.0, "N\\343o")
                + t(31.5, 669.75, "") + t(42.75, 669.75, "EDIANE MARIA") + t(181.5, 669.75, "FED PSOL/REDE") + t(232.5, 669.0, "---")
                + t(312.0, 669.75, "G") + t(323.25, 669.75, "ENIO TATTO") + t(462.0, 669.75, "PT") + t(513.0, 669.0, "Obstru\\347\\343o")
                + t(118.5, 123.75, sim) + t(31.5, 123.0, "Votos Sim")
                + t(118.5, 108.75, "1") + t(31.5, 108.0, "Votos N\\343o")
                + t(121.5, 93.75, "0") + t(31.5, 93.0, "Absten\\347\\343o")
                + t(181.5, 80.25, "Aprovado")
                + "%%EOF\r\n";
        return conteudo.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void leNomePartidoEVotoPelasColunasEConfereOsTotais() throws Exception {
        AlespPlenario.Relatorio r = AlespPlenario.ler(relatorio("1"));

        assertTrue(r.lido());
        assertEquals("Aprovado", r.resultado());
        assertEquals(6, r.votos().size());
        var atila = r.votos().getFirst();
        assertEquals("ÁTILA JACOMUSSI", atila.nome());
        assertEquals("L", atila.marca());
        assertEquals("FED PRD/SOLID", atila.partido());
        assertEquals("Licenciado", atila.voto(), "o voto sai 0,75 ponto abaixo do nome e é da mesma linha");
        assertEquals("ALEX MADUREIRA", r.votos().get(1).nome(), "sem espaço duplo");
        assertEquals("Não", r.votos().get(4).voto());
        assertEquals("P", r.votos().get(3).marca());
        assertNull(r.votos().get(1).marca());
    }

    @Test
    void totalImpressoDiferenteDasLinhasFalha() {
        IOException e = assertThrows(IOException.class, () -> AlespPlenario.ler(relatorio("2")));
        assertTrue(e.getMessage().contains("Votos Sim"));
    }

    @Test
    void relatorioDeOutroGeradorFicaComoNaoLido() throws Exception {
        AlespPlenario.Relatorio r = AlespPlenario.ler("%PDF-1.7\n%qualquer\n".getBytes(StandardCharsets.ISO_8859_1));

        assertFalse(r.lido());
        assertTrue(r.votos().isEmpty());
    }

    @Test
    void literalDoPdfComEscapesEOctais() {
        assertEquals("Sessão (29ª)", AlespPlenario.literal("Sess\\343o \\(29\\252\\)"));
        assertEquals("a\\b", AlespPlenario.literal("a\\\\b"));
    }

    @Test
    void votoDoPlenarioLigaPeloNomeEContaNaParticipacao(@TempDir Path tempDir) throws Exception {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-28T12:00:00Z"), null);
        gravar(ctx, AlespPlenario.arquivoDaLista(2026), ("[{\"idSessao\":24103,\"dataSessao\":\"2026-07-21\",\"descricao\":"
                + "\"PL 407/26 SALVO SUBEMENDAS E EMENDAS\",\"idTipoProposicao\":1,\"numeroProposicao\":407,\"anoProposicao\":2026,"
                + "\"urlArquivoPrincipal\":\"" + URL + "\"}]").getBytes(StandardCharsets.UTF_8), Alesp.API + "/votacao/2026");
        Path pdf = tempDir.resolve("baixado.pdf");
        Files.write(pdf, relatorio("1"));
        Path destino = ctx.raw().resolve("alesp").resolve(AlespPlenario.arquivoDoRelatorio(URL));
        AlespPlenario.derivar(pdf, destino);
        Json.gravar(destino.resolveSibling(destino.getFileName() + ".meta.json"),
                new Coleta.Arquivo(URL, "raw/alesp/" + AlespPlenario.arquivoDoRelatorio(URL), "hash", Files.size(destino), Instant.now()), true);

        Map<String, Alesp.Acumulado> acumulados = new HashMap<>();
        for (String m : List.of("300600", "300608", "300614", "300640", "300440")) {
            acumulados.put(m, new Alesp.Acumulado());
        }
        Map<String, String> indice = new HashMap<>();
        AlespPlenario.indexar(indice, "ÁTILA JACOMUSSI", "300600");
        AlespPlenario.indexar(indice, "André do Prado", "300640");
        AlespPlenario.indexar(indice, "Alex Madureira", "300608");
        AlespPlenario.indexar(indice, "Enio Tatto", "300440");
        // Dois deputados com o mesmo nome: o voto fica sem perfil.
        AlespPlenario.indexar(indice, "Ediane Maria", "300700");
        AlespPlenario.indexar(indice, "EDIANE MARIA", "300701");

        AlespPlenario.votosDoPlenario(ctx, acumulados, indice, 2022);

        assertTrue(acumulados.get("300600").votos.isEmpty(), "licenciado não estava em exercício");
        Voto presidente = acumulados.get("300640").votos.getFirst();
        assertEquals("Presidente", presidente.voto());
        Voto alex = acumulados.get("300608").votos.getFirst();
        assertEquals("Sim", alex.voto());
        assertEquals("2026-07-21", alex.data());
        assertEquals("Plenário", alex.orgao());
        assertEquals("PL 407/2026", alex.proposicao());
        assertEquals("PL 407/26 SALVO SUBEMENDAS E EMENDAS (Aprovado)", alex.descricao());
        assertEquals("PL", alex.partidoNaData());
        assertEquals(URL, alex.prov().urlOrigem());
        assertEquals("Não", acumulados.get("300614").votos.getFirst().voto(), "grafia da tabela fixa");
        assertEquals(1, acumulados.get("300608").participacao.get("2026")[1]);
        assertEquals(1, acumulados.get("300640").participacao.get("2026")[0]);
        assertEquals(0, acumulados.get("300640").participacao.get("2026")[1], "o presidente não vota por regra");
        assertEquals(Map.of("Obstrução", 1), acumulados.get("300440").porTipo.get("2026"));
        assertEquals(Alesp.API + "/votacao/2026", acumulados.get("300608").provParticipacao.get("2026").urlOrigem());
    }

    private static void gravar(Contexto ctx, String caminho, byte[] conteudo, String url) throws Exception {
        Path destino = ctx.raw().resolve("alesp").resolve(caminho);
        Files.createDirectories(destino.getParent());
        Files.write(destino, conteudo);
        Json.gravar(destino.resolveSibling(destino.getFileName() + ".meta.json"),
                new Coleta.Arquivo(url, "raw/alesp/" + caminho, "hash", conteudo.length, Instant.now()), true);
    }
}
