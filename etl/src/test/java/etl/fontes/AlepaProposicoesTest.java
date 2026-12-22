package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;

/** Painel de proposições da ALEPA (ADR-0087). Fixture minimizada da resposta de 2026-11-21. */
class AlepaProposicoesTest {

    private static final String HTML = """
            /*DX*/({'id':0,'result':{'stateObject':{'keys':['15501','15500'],'callbackState':'dXfe28lc+abc/=='},'html':'
            Página 2 de 89 (882 itens)
            <div onclick='onCardClick("/Legislativo/DetalhesProposicao?IdProposicao=15501&tipo=PROJETO%20DE%20LEI%20ORDIN%C3%81RIA&situacao=0&decisao=0&veto=-1")' class='card-proposicao'><h3 style="font-weight: 700; font-size: 1.25rem">DEP. FÁBIO FREITAS</h3><span>PROJETO DE LEI ORDINÁRIA Nº 873/2025, DE 16/12/2025</span><p>Declara e reconhece como de Utilidade Pública a ASPEGRAT.(Parecer FAVORÁVEL da Comissão de JUSTIÇA)</p></div>
            <div onclick='onCardClick("/Legislativo/DetalhesProposicao?IdProposicao=15511&tipo=PROJETO%20DE%20LEI%20ORDIN%C3%81RIA&situacao=0&decisao=0&veto=-1")' class='card-proposicao'><h3 style="font-weight: 700">PODER EXECUTIVO</h3><span>PROJETO DE LEI ORDINÁRIA Nº 882/2025, DE 18/12/2025</span><p>Cria cargos.</p></div>
            '}})
            """;

    @Test
    void cartaoComAutorNumeroDataEDetalhe() {
        List<AlepaProposicoes.Cartao> cartoes = AlepaProposicoes.cartoes(HTML);

        assertEquals(2, cartoes.size());
        AlepaProposicoes.Cartao c = cartoes.getFirst();
        assertEquals("15501", c.id());
        assertEquals("DEP. FÁBIO FREITAS", c.autores());
        assertEquals(873, c.numero());
        assertEquals(2025, c.ano());
        assertEquals("2025-12-16", c.data());
        assertEquals("/Legislativo/DetalhesProposicao?IdProposicao=15501&tipo=PROJETO%20DE%20LEI%20ORDIN%C3%81RIA&situacao=0&decisao=0&veto=-1",
                c.detalhe());
        assertEquals(89, AlepaProposicoes.paginas(HTML));
        assertEquals(88, AlepaProposicoes.paginas("<b class=\"dxp-lead dxp-summary\">P&#225;gina 1 de 88 (880 itens)</b>"));
    }

    @Test
    void materiaPeloIdDaFonteEPelaIdentificacao(@TempDir Path pasta) throws Exception {
        Contexto ctx = new Contexto(pasta, pasta.resolve("data"), null, null, Instant.parse("2026-12-22T12:00:00Z"), null);
        primeiraPagina(ctx, HTML);

        Map<String, AlepaProposicoes.Votada> materias = AlepaProposicoes.materias(ctx, new AutoriaPorNome(Map.of("77", "Fábio Freitas")));
        assertEquals("Cria cargos.", materias.get("15511").materia().ementa());
        assertEquals("PL-15511", materias.get("15511").materia().idFonte(), "o mesmo id da proposição no perfil");
        assertEquals(materias.get("15511"), materias.get("PL 882/2025"));
        assertEquals("alepa:77", materias.get("15501").autoria().autores().getFirst().pessoa());
        assertEquals("https://www.alepa.pa.gov.br/Legislativo/DetalhesProposicao?IdProposicao=15511&tipo=PROJETO%20DE%20LEI%20ORDIN%C3%81RIA"
                + "&situacao=0&decisao=0&veto=-1", materias.get("15511").materia().prov().urlOrigem());
    }

    @Test
    void anoFechadoFicaNoCacheMenosOQueVeioSemCartao(@TempDir Path pasta) throws Exception {
        Contexto ctx = new Contexto(pasta, pasta.resolve("data"), null, null, Instant.parse("2026-12-22T12:00:00Z"), null);
        AlepaProposicoes.Tipo pl = new AlepaProposicoes.Tipo("PL", 3, 2023);
        assertTrue(AlepaProposicoes.precisaRenovar(ctx, pl, 2025));

        primeiraPagina(ctx, HTML.replace("Página 2 de 89 (882 itens)", "Página 1 de 1 (2 itens)"));
        assertFalse(AlepaProposicoes.precisaRenovar(ctx, pl, 2025));

        // Resposta 200 do painel em 2026-12-22, também para anos com centenas de projetos.
        primeiraPagina(ctx, "/*DX*/({'id':0,'result':'<div>Não foi encontrada nenhuma proposição</div>'})");
        assertTrue(AlepaProposicoes.precisaRenovar(ctx, pl, 2025));
    }

    private static void primeiraPagina(Contexto ctx, String html) throws Exception {
        Path pagina = ctx.raw().resolve("alepa/proposicoes/PL-2025-1.html");
        Files.createDirectories(pagina.getParent());
        Files.writeString(pagina, html);
        Json.gravar(pagina.resolveSibling("PL-2025-1.html.meta.json"),
                new Coleta.Arquivo(AlepaProposicoes.PAINEL, "raw/alepa/proposicoes/PL-2025-1.html", "hash", 1, ctx.agora()));
    }

    @Test
    void estadoDaListaEmJson() {
        assertEquals("{\"keys\":[\"15501\",\"15500\"],\"callbackState\":\"dXfe28lc+abc/==\"}", AlepaProposicoes.estado(HTML));
        assertNull(AlepaProposicoes.estado("sem estado"));
    }

    @Test
    void argumentoDaPaginaComOsTamanhosDoProtocolo() {
        assertEquals("c0:GB|20;12|PAGERONCLICK3|PN1;", AlepaProposicoes.argumentoDaPagina(2));
        assertEquals("c0:GB|21;12|PAGERONCLICK4|PN10;", AlepaProposicoes.argumentoDaPagina(11));
        assertEquals("c0:GB|22;12|PAGERONCLICK5|PN100;", AlepaProposicoes.argumentoDaPagina(101));
    }

    @Test
    void decisaoDoGovernoPelosCodigosDoLink() {
        String base = "/Legislativo/DetalhesProposicao?IdProposicao=1&tipo=PROJETO%20DE%20LEI%20ORDIN%C3%81RIA";
        assertEquals("Decisão do Governo: sanção", AlepaProposicoes.decisaoDoGoverno(base + "&situacao=0&decisao=0&veto=-1"));
        assertEquals("Decisão do Governo: veto total", AlepaProposicoes.decisaoDoGoverno(base + "&situacao=0&decisao=1&veto=0"));
        assertEquals("Decisão do Governo: veto parcial", AlepaProposicoes.decisaoDoGoverno(base + "&situacao=0&decisao=1&veto=1"));
        // Sem decisão do Governo, e os tipos que não vão à sanção (PEC, PDL e PR).
        assertNull(AlepaProposicoes.decisaoDoGoverno(base + "&situacao=0&decisao=-1&veto=-1"));
        assertNull(AlepaProposicoes.decisaoDoGoverno(base + "&situacao=1&decisao=-1&veto=-1"));
        assertNull(AlepaProposicoes.decisaoDoGoverno(base));
        assertNull(AlepaProposicoes.decisaoDoGoverno(null));
    }

    @Test
    void grafiaDoPerfilComoNosVotos() {
        assertEquals("DEPUTADO BORDALO", AlepaProposicoes.grafiaDoPerfil("DEP. CARLOS BORDALO"));
        assertEquals("DEP. LÍVIA DUARTE", AlepaProposicoes.grafiaDoPerfil("DEP. LÍVIA DUARTE"));
    }
}
