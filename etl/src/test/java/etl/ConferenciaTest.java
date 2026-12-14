package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.Matcher;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ConferenciaTest {

    private static Conferencia.Tipo tipo(String nome) {
        return Conferencia.TIPOS.stream().filter(t -> t.nome().equals(nome)).findFirst().orElseThrow();
    }

    private static JsonNode json(String texto) throws Exception {
        return Json.FONTE.readTree(texto);
    }

    @Test
    void espacoEQuebraDeLinhaNaoSaoDivergencia() {
        assertTrue(Conferencia.diferencas(List.of(new Conferencia.Divergencia("ementa", "Altera a Lei nº 1.",
                "Altera  a Lei\nnº 1. "))).isEmpty());
    }

    @Test
    void textoSemCpfETelefoneDoPublicadoConfereComAFonte() {
        // O site tira CPF e telefone da ementa (Guarda.sanitizar): o texto limpo da fonte é o publicado.
        assertTrue(Conferencia.diferencas(List.of(new Conferencia.Divergencia("ementa", "Concede título a Fulano, CPF .",
                "Concede título a Fulano, CPF 123.456.789-09."))).isEmpty());
    }

    @Test
    void ementaTrocadaDiverge() {
        List<Conferencia.Divergencia> d = Conferencia.diferencas(List.of(
                new Conferencia.Divergencia("ementa", "Texto antigo.", "Texto novo."),
                new Conferencia.Divergencia("numero", "12", "12")));
        assertEquals(List.of(new Conferencia.Divergencia("ementa", "Texto antigo.", "Texto novo.")), d);
    }

    @Test
    void votoDaCamaraVemDaListaDaVotacaoPeloIdDoDeputado() throws Exception {
        Conferencia.Tipo voto = tipo("camara-voto");
        Matcher m = voto.url().matcher("https://dadosabertos.camara.leg.br/api/v2/votacoes/2423268-40");
        assertTrue(m.matches());
        assertEquals("https://dadosabertos.camara.leg.br/api/v2/votacoes/2423268-40/votos", voto.consulta().apply(m));

        JsonNode resposta = json("""
                {"dados": [{"tipoVoto": "Não", "deputado_": {"id": 1}}, {"tipoVoto": "Sim", "deputado_": {"id": 74283}}]}
                """);
        JsonNode perfil = json("{\"ids_externos\": {\"camara\": \"74283\"}}");
        assertTrue(voto.comparador().comparar(json("{\"voto\": \"Sim\"}"), resposta, perfil).isEmpty());
        assertEquals(List.of(new Conferencia.Divergencia("voto", "Não", "Sim")),
                voto.comparador().comparar(json("{\"voto\": \"Não\"}"), resposta, perfil));
        // O deputado fora da lista da votação aparece como divergência, sem voto na fonte.
        assertEquals(List.of(new Conferencia.Divergencia("voto", "Sim", null)),
                voto.comparador().comparar(json("{\"voto\": \"Sim\"}"), resposta, json("{\"ids_externos\": {\"camara\": \"9\"}}")));
    }

    @Test
    void materiaDoSaplVaiParaAApiPeloEnderecoDaPagina() throws Exception {
        Conferencia.Tipo materia = tipo("sapl-materia");
        Matcher m = materia.url().matcher("https://sapl3.al.pb.leg.br/materia/153291");
        assertTrue(m.matches());
        assertEquals("https://sapl3.al.pb.leg.br/api/materia/materialegislativa/153291/?format=json", materia.consulta().apply(m));
        JsonNode resposta = json("{\"tipo\": 1, \"numero\": 8042, \"ano\": 2026, \"ementa\": \"Reconhece de Utilidade Pública.\"}");
        assertTrue(materia.comparador().comparar(json("""
                {"tipo": "PL", "numero": 8042, "ano": 2026, "ementa": "Reconhece de Utilidade Pública."}
                """), resposta, json("{}")).isEmpty());
    }

    @Test
    void proposicaoDoSenadoComparaSiglaNumeroAnoEEmenta() throws Exception {
        Conferencia.Tipo proposicao = tipo("senado-proposicao");
        JsonNode resposta = json("""
                {"sigla": "PL", "numero": "6231", "ano": 2023, "conteudo": {"ementa": "Altera a Lei nº 11.664."}}
                """);
        assertTrue(proposicao.comparador().comparar(json("""
                {"tipo": "PL", "numero": 6231, "ano": 2023, "ementa": "Altera a Lei nº 11.664."}
                """), resposta, json("{}")).isEmpty());
        assertEquals(List.of(new Conferencia.Divergencia("ano", "2022", "2023")), proposicao.comparador().comparar(json("""
                {"tipo": "PL", "numero": 6231, "ano": 2022, "ementa": "Altera a Lei nº 11.664."}
                """), resposta, json("{}")));
    }
}
