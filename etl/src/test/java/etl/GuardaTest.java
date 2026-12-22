package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Dados sintéticos: os números abaixo não pertencem a ninguém. */
class GuardaTest {

    @Test
    void bloqueiaCpfFormatadoESemFormato() {
        assertEquals(List.of("CPF"), Guarda.violacoes("documento 123.456.789-09 do fornecedor"));
        assertEquals(List.of("CPF"), Guarda.violacoes("FULANO DE TAL 12345678909"));
    }

    @Test
    void naoConfundeCnpjNemIdentificadorLongoComCpf() {
        assertTrue(Guarda.violacoes("CNPJ 12345678000195").isEmpty());
        assertTrue(Guarda.violacoes("SQ_CANDIDATO 250001799989").isEmpty());
        assertTrue(Guarda.violacoes("votação 2585316-23").isEmpty());
    }

    @Test
    void bloqueiaTelefoneComDddEEmail() {
        assertEquals(List.of("telefone"), Guarda.violacoes("gabinete (61) 3215-5000"));
        assertEquals(List.of("telefone"), Guarda.violacoes("celular 61 99999-0000"));
        assertEquals(List.of("e-mail"), Guarda.violacoes("escreva para pessoa.exemplo@exemplo.invalid"));
    }

    @Test
    void textoComMaisDeUmDadoPessoalListaSempreNaMesmaOrdem() {
        // O primeiro motivo vai para o relatório da execução: a ordem é fixa.
        assertEquals(List.of("CPF", "telefone", "e-mail"),
                Guarda.violacoes("pessoa.exemplo@exemplo.invalid, (61) 3215-5000, 123.456.789-09"));
    }

    @Test
    void naoConfundeDataNemValorComTelefone() {
        assertTrue(Guarda.violacoes("sessão de 2026-10-28").isEmpty());
        assertTrue(Guarda.violacoes("valor de R$ 1.234,56").isEmpty());
    }

    @Test
    void identificadorDeVotacaoDoSenadoNaoEhTelefone() {
        var registro = Json.arvore(Map.of("votacao_id", "586477-7104", "descricao", "Votação nominal"));
        assertTrue(Guarda.violacoes(registro).isEmpty());
    }

    @Test
    void removeCpfDoNomeDeMei() {
        assertEquals("FULANO DE TAL", Guarda.semCpf("FULANO DE TAL 12345678909"));
        assertEquals("POSTO EXEMPLO LTDA", Guarda.semCpf("POSTO EXEMPLO LTDA"));
    }

    @Test
    void removeDoNomeDoFornecedorOCpfCortadoOuSemOZeroDaFrente() {
        for (String cpf : List.of("12345678909", "123.456.789-09", "1234567890", "123456789", "123.456.789", "12345678", "1234567", "012345678909", "0012345678909")) {
            assertEquals("FULANO DE TAL", Guarda.nomeDeFornecedor("FULANO DE TAL " + cpf), cpf);
            assertEquals("FULANO DE TAL", Guarda.nomeDeFornecedor("FULANO DE TAL - " + cpf), cpf);
        }
        assertEquals("POSTO EXEMPLO LTDA", Guarda.nomeDeFornecedor("123456789POSTO EXEMPLO LTDA"));
        assertEquals(null, Guarda.nomeDeFornecedor("1234567890"));
        assertEquals("FULANO DE TAL", Guarda.nomeDeFornecedor("FULANO DE TAL 12345678 123456789"));
        assertEquals("FULANO DE TAL", new Registros.Despesa(null, 2026, 1, "Alimentação", "FULANO DE TAL 1234567890", null,
                java.math.BigDecimal.ONE, null, null, null).fornecedorNome());
    }

    @Test
    void numeroDoDocumentoQueECpfNaoSai() {
        for (String cpf : List.of("12345678909", "123.456.789-09", "123456789/09", "012345678909", "00012345678909", "RECIBO 12345678909", "12345678909 05/2026")) {
            assertEquals(null, Guarda.numeroDeDocumento(cpf), cpf);
        }
        for (String numero : List.of("12345678900", "00000000000", "00000000000191", "20260512345", "NF 1234", "1234567/89")) {
            assertEquals(numero, Guarda.numeroDeDocumento(numero));
        }
        assertEquals(null, new Registros.Despesa(null, 2026, 1, "Locação de imóveis", null, null, java.math.BigDecimal.ONE, "12345678909", null, null)
                .documentoNumero());
    }

    @Test
    void guardaDaPublicacaoTambemVeOCpfNaDespesa() {
        assertEquals(List.of("CPF em /documento_numero"), Guarda.violacoes(Json.arvore(Map.of("documento_numero", "012345678909"))));
        assertEquals(List.of("CPF em /fornecedor_nome"), Guarda.violacoes(Json.arvore(Map.of("fornecedor_nome", "FULANO DE TAL 123456789"))));
        assertEquals(List.of(), Guarda.violacoes(Json.arvore(Map.of("documento_numero", "20260512345", "fornecedor_nome", "POSTO EXEMPLO"))));
    }

    @Test
    void preservaCnpjEOutrosNumerosDoNomeDoFornecedor() {
        for (String nome : List.of("POSTO EXEMPLO LTDA:12345678000195", "12345678000195POSTO EXEMPLO", "12.345.678 FULANO DE TAL",
                "EXEMPLO S/A 12.345.678/0001-95", "HOTEL EXEMPLO 2000", "AUTO POSTO 123456 LTDA", "EXEMPLO - SEI 23.0.000012345-6", "EXEMPLO -")) {
            assertEquals(nome, Guarda.nomeDeFornecedor(nome));
        }
    }

    @Test
    void sanitizaCpfTelefoneEEmailDoTextoOficial() {
        assertEquals("PRESTADOR X", Guarda.sanitizar("PRESTADOR X 999.888.777-66"));
        assertEquals("EMPRESA EXEMPLO LTDA",
                Guarda.sanitizar("EMPRESA EXEMPLO LTDA (96) 3222-1000 pessoa.exemplo@exemplo.invalid"));
        assertEquals("POSTO EXEMPLO LTDA", Guarda.sanitizar("POSTO EXEMPLO LTDA"));
        assertEquals(null, Guarda.sanitizar("123.456.789-09"));
    }

    @Test
    void varreArvoreEIgnoraIdentificadoresEUrls() {
        var registro = Json.arvore(Map.of(
                "id_fonte", "12345678909",
                "url_origem", "https://exemplo.invalid/doc?id=12345678909",
                "fornecedor_nome", "FULANO 12345678909"));
        assertEquals(List.of("CPF em /fornecedor_nome"), Guarda.violacoes(registro));
    }

    @Test
    void caractereInvisivelNaoEscondeDadoPessoal() {
        // A gravação tira o caractere invisível (ADR-0171). A guarda avalia o texto como ele vai ser publicado.
        assertEquals(List.of("CPF"), Guarda.violacoes("documento 123.456\u200B.789-09"));
        assertEquals(List.of("e-mail"), Guarda.violacoes("pessoa.exemplo@exem\u00ADplo.invalid"));
        assertEquals("PRESTADOR X", Guarda.sanitizar("PRESTADOR X 999.888\u200B.777-66"));
        assertEquals("FULANO DE TAL", Guarda.nomeDeFornecedor("FULANO DE TAL 123\u200B45678909"));
        var registro = Json.arvore(Map.of("ementa", "Concede título, CPF 123.456\u2060.789-09"));
        assertEquals(List.of("CPF em /ementa"), Guarda.violacoes(registro));
        // Hífen opcional no nome do fornecedor não é CPF: a despesa não sai por engano.
        assertTrue(Guarda.violacoes(Json.arvore(Map.of("fornecedor_nome", "POSTO\u00AD EXEMPLO LTDA"))).isEmpty());
    }
}
