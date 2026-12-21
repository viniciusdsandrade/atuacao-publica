package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class TextoTest {

    @Test
    void normalizaNomeParaJuncaoEntreFontes() {
        assertEquals("VENEZIANO VITAL DO REGO", Texto.normalizarNome("Veneziano  Vital do Rêgo "));
        assertEquals(Texto.normalizarNome("JOSÉ DA SILVA"), Texto.normalizarNome("José da Silva"));
        assertEquals("ACACIO FAVACHO", Texto.normalizarNome("Acácio\tFavacho"));
    }

    @Test
    void trocaEntidadesHtmlSemMudarConteudo() {
        assertEquals("orientou a bancada na votação", Texto.semEntidades("orientou a&nbsp;bancada na vota&#231;&atilde;o"));
        assertNull(Texto.semEntidades("&nbsp;"));
        assertEquals("Lei nº 1, art. 5º, § 2º: \u201Cprazo\u201D de 30° em 5 m³",
                Texto.semEntidades("Lei n&ordm; 1, art. 5&ordm;, &sect; 2&ordm;: &ldquo;prazo&rdquo; de 30&deg; em 5 m&sup3;&lrm;"));
    }

    @Test
    void lerValorBrasileiroEComPonto() {
        assertEquals(new BigDecimal("1234.56"), Texto.valor("1.234,56"));
        assertEquals(new BigDecimal("954.3"), Texto.valor("954.3"));
        assertNull(Texto.valor("N/D"));
    }

    @Test
    void cnpjSoComCatorzeDigitos() {
        assertEquals("12345678000195", Texto.cnpj("12.345.678/0001-95 "));
        assertNull(Texto.cnpj("123.456.789-09"));
    }

    @Test
    void converteDataBrasileira() {
        assertEquals("2026-01-20", Texto.dataBr("20/01/2026"));
        assertNull(Texto.dataBr(""));
    }

    @Test
    void enderecoComEntidadeHtmlOuLetraAcentuadaViraLinkValido() {
        assertEquals("https://exemplo.invalid/fotos/Jos%C3%A9%20Exemplo.png?t=1",
                Texto.url("https://exemplo.invalid/fotos/Jos&#233;%20Exemplo.png?t=1"), "entidade numérica dentro do caminho");
        assertEquals("https://exemplo.invalid/foto?a=1&b=2", Texto.url("https://exemplo.invalid/foto?a=1&amp;b=2"));
        assertEquals("https://exemplo.invalid/a%20b.jpg", Texto.url("https://exemplo.invalid/a b.jpg"));
        String pronto = "https://exemplo.invalid/media/parlamentar/5/fulano.png";
        assertEquals(pronto, Texto.url(pronto), "endereço que já é válido não muda");
        assertEquals("https://exemplo.invalid/a%20b.jpg", Texto.url("https://exemplo.invalid/a%20b.jpg"),
                "percent-encoding que já existe fica como está");
        assertNull(Texto.url(null));
        assertNull(Texto.url("  "));
    }

    @Test
    void capitalizarNomeConverteCaixaUniformePreservandoParticulasEMistas() {
        assertNull(Texto.capitalizarNome(null));
        assertNull(Texto.capitalizarNome("   "));
        assertEquals("André do Prado", Texto.capitalizarNome("ANDRÉ DO PRADO"));
        assertEquals("Da Penha", Texto.capitalizarNome("DA PENHA"));
        assertEquals("Luiz Philippe de Orleans e Bragança", Texto.capitalizarNome("LUIZ PHILIPPE DE ORLEANS E BRAGANÇA"));
        assertEquals("Maria das Dores dos Santos", Texto.capitalizarNome("maria das dores dos santos"));
        assertEquals("José D'Ávila", Texto.capitalizarNome("JOSÉ D'ÁVILA"));
        assertEquals("Sargento Mello-Casal", Texto.capitalizarNome("SARGENTO MELLO-CASAL"));
        assertEquals("Dr. Acilon", Texto.capitalizarNome("DR. ACILON"));
        assertEquals("Carlos Bezerra Jr.", Texto.capitalizarNome("Carlos Bezerra Jr."));
        assertEquals("João Paulo II", Texto.capitalizarNome("JOÃO PAULO II"));
        // Palavra sem vogal é sigla, fora as abreviaturas de tratamento e de patente.
        assertEquals("JHC", Texto.capitalizarNome("Jhc"));
        assertEquals("Carlinhos BNH", Texto.capitalizarNome("Carlinhos Bnh"));
        assertEquals("Dr Flávio", Texto.capitalizarNome("Dr Flávio"));
        assertEquals("Eraldo CB", Texto.capitalizarNome("ERALDO CB"));
        assertEquals("Marina JHC", Texto.capitalizarNome("MARINA JHC"));
        assertEquals("Daniel da TV", Texto.capitalizarNome("DANIEL DA TV"));
        assertEquals("Paulo Correa Jr", Texto.capitalizarNome("PAULO CORREA JR"));
        assertEquals("Sgt Cadmiel Bomfim", Texto.capitalizarNome("SGT CADMIEL BOMFIM"));
        assertEquals("Drª Eny Lynch", Texto.capitalizarNome("DRª ENY LYNCH"));
        assertEquals("B.Sá", Texto.capitalizarNome("B.SÁ"));
        assertEquals("Pr.Alcides Fernandes", Texto.capitalizarNome("PR.ALCIDES FERNANDES"));
        assertEquals("Luiz Fernando T. Ferreira", Texto.capitalizarNome("LUIZ FERNANDO T. FERREIRA"));
    }
}
