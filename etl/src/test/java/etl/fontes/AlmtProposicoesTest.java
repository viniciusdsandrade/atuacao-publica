package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;

/** Pesquisa de proposições da ALMT (ADR-0085). Fixture minimizada da página de 2026-11-21. */
class AlmtProposicoesTest {

    private static final String HTML = """
            <div>
                <h3 class="fs-16">ESTABELECE CRITÉRIOS PARA ENTREGA DOS RECURSOS AOS MUNICÍPIOS.</h3>
                <div class="text-muted mb-2">
                    Projeto de lei nº 2/2025 Dep. Eduardo Botelho
                    -
                    Protocolo nº 3/2025 -  Processo nº 3/2025
                </div>
                <div id="collapse-group-154139"><a href="/storage/webdisco/cp/20250106104923121100.pdf">PDF</a>
                <a href="/proposicao/cpdoc/154139/visualizar">Ver</a></div>
                <h3 class="fs-16">ALTERA A LEI Nº 11.488.</h3>
                <div class="text-muted mb-2">Projeto de lei nº 1/2025 Mesa Diretora - Protocolo nº 2/2025 - Processo nº 2/2025</div>
                <div id="collapse-group-154212"></div>
            </div>
            """;

    @Test
    void itemComNumeroAutorEPdf() {
        List<AlmtProposicoes.Item> itens = AlmtProposicoes.itens(HTML);

        assertEquals(2, itens.size());
        AlmtProposicoes.Item i = itens.getFirst();
        assertEquals("154139", i.documento());
        assertEquals("ESTABELECE CRITÉRIOS PARA ENTREGA DOS RECURSOS AOS MUNICÍPIOS.", i.ementa());
        assertEquals(2, i.numero());
        assertEquals(2025, i.ano());
        assertEquals("Dep. Eduardo Botelho", i.autores());
        assertEquals("/storage/webdisco/cp/20250106104923121100.pdf", i.pdf());
        assertEquals("Mesa Diretora", itens.get(1).autores());
    }

    @Test
    void autorComTratamentoDeDeputado() {
        AutoriaPorNome autoria = new AutoriaPorNome(java.util.Map.of("1", "Eduardo Botelho", "2", "Dr. Eugênio"));

        assertEquals("1", autoria.id("Dep. Eduardo Botelho"));
        assertEquals("2", autoria.id("Dep. Dr. Eugênio"));
    }

    @Test
    void ultimoAndamentoDaTramitacao() {
        String html = """
                <turbo-frame><div class="mb-1">
                    24/02/2025 -
                    Aguardando Sanção Governamental
                </div><div class="mb-1">
                    27/02/2025 -
                    Lei n&deg; 12.809/2025 D.O. Estado(n&deg; 28940 - 27/02/2025)
                </div></turbo-frame>
                """;

        assertEquals("Lei n° 12.809/2025 D.O. Estado(n° 28940 - 27/02/2025)", AlmtProposicoes.ultimoAndamento(html));
        assertEquals(null, AlmtProposicoes.ultimoAndamento("<div>sem tramitação</div>"));
    }

    @Test
    void tramitacaoSemCopiaVemPrimeiroEDepoisACopiaMaisAntiga(@TempDir Path tempDir) throws IOException {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-12-05T06:30:00Z"), null);
        Path pasta = tempDir.resolve("data/raw/almt/tramitacoes");
        Files.createDirectories(pasta);
        gravarTramitacao(pasta, "40", Instant.parse("2026-12-01T07:00:00Z"));
        gravarTramitacao(pasta, "20", Instant.parse("2026-11-27T07:19:03Z"));
        gravarTramitacao(pasta, "10", Instant.parse("2026-11-30T07:00:00Z"));
        gravarTramitacao(pasta, "30", Instant.parse("2026-11-28T07:00:00Z"));
        // A cópia do 30 sumiu do cache e ficou só o .meta.json: conta como sem cópia.
        Files.delete(pasta.resolve("30.html"));

        // Da proposição mais nova para a mais velha. O 50 nunca foi coletado.
        List<String> ordem = AlmtProposicoes.ordemDaTramitacao(ctx, List.of("50", "40", "30", "20", "10"));

        assertEquals(List.of("50", "30", "20", "10", "40"), ordem);
    }

    private static void gravarTramitacao(Path pasta, String id, Instant capturadoEm) throws IOException {
        Files.writeString(pasta.resolve(id + ".html"), "<div class=\"mb-1\">01/12/2026 - Comissão</div>");
        Json.gravar(pasta.resolve(id + ".html.meta.json"), new Coleta.Arquivo("https://www.al.mt.gov.br/proposicao/" + id
                + "/tramitacoes", "raw/almt/tramitacoes/" + id + ".html", "abc", 46, capturadoEm), true);
    }
}
