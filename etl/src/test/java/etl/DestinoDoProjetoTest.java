package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** As situações são as que as casas publicam. */
class DestinoDoProjetoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            PL  | Transformado em Norma Jurídica               | norma
            PRC | Transformado em Norma Jurídica               | norma
            PL  | Aguardando Apreciação pelo Senado Federal    | outra_casa
            PL  | Aguardando Envio ao Senado Federal           | tramitacao
            PL  | Aguardando Sanção                            | tramitacao
            PL  | Vetado totalmente                            | vetado
            PEC | Tramitando em Conjunto                       | apensado
            PL  | Aguardando Designação de Relator(a)          | tramitacao
            PL  | Ag. Análise de Inconstitucionalidade         | tramitacao
            PDL | Pronta para Pauta                            | tramitacao
            PLP | Arquivada                                    | encerrado
            PL  | Retirado pelo(a) Autor(a)                    | encerrado
            PL  | Devolvida ao(à) Autor(a)                     | encerrado
            PL  | Prejudicialidade                             | encerrado
            PL  | Aguardando Remessa ao Arquivo                | -
            PL  | Transformado em nova proposição              | -
            PL  | <Não Definido>                               | -
            PL  | -                                            | -
            REQ | Arquivada                                    | -
            EMC | Transformado em Norma Jurídica               | -
            -   | Arquivada                                    | -
            """)
    void naCamaraODestinoSaiDaSituacao(String tipo, String situacao, String destino) {
        assertEquals(destino, DestinoDoProjeto.naCamara(tipo, situacao, null, false).destino());
    }

    @Test
    void naCamaraOApensadoSemSituacaoContinuaApensado() {
        assertEquals("apensado", DestinoDoProjeto.naCamara("PL", null, "Designada Relatora", true).destino());
        assertEquals("apensado", DestinoDoProjeto.naCamara("PL", "Aguardando Definição Encaminhamento", null, true).destino());
        assertEquals("encerrado", DestinoDoProjeto.naCamara("PL", "Arquivada", null, true).destino());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Declarado prejudicado o PL 1050/2019, nos termos do art. 146, inciso I, do RICD.              | encerrado
            Declarado prejudicado o Projeto de Decreto Legislativon. 34/2022, nos termos do art. 164      | encerrado
            Declarado prejudicado, em decorrência da aprovação do Req. 43/2024, do Dep. Gilson Marques.   | encerrado
            Prejudicado o Requerimento de Retirada de Pauta, de autoria do Deputado José Guimarães.       | tramitacao
            Declarado prejudicado o Requerimento n. 10/2024.                                              | tramitacao
            Retirado de pauta, de ofício, em razão da ausência do Relator.                                | tramitacao
            """)
    void naCamaraODespachoDizQueOProjetoFoiPrejudicado(String despacho, String destino) {
        assertEquals(destino, DestinoDoProjeto.naCamara("PL", "Aguardando Autorização do Despacho", despacho, false).destino());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            Transformado na Lei Ordinária 15345/2026.DOU 13/01/2026 PÁG 01 COL 02. Vetado parcialmente. | Lei Ordinária 15345/2026
            Transformado na Emenda Constitucional 138/2025. DOU 01/10/2025                              | Emenda Constitucional 138/2025
            Transformado na Resolução Da Câmara Dos Deputados 10/2019                                   | Resolução Da Câmara Dos Deputados 10/2019
            Recebido Ofício nº 684/2025-SF que comunica restituição de autógrafo do PL 2/2025, sancionado. | -
            Recebido Ofício nº 1441/2023-SF que comunica promulgação dos dispositivos vetados da Lei nº 14.701/2023 | -
            -                                                                                           | -
            """)
    void naCamaraANormaSoSaiDoDespachoQueADiz(String despacho, String norma) {
        assertEquals(norma, DestinoDoProjeto.naCamara("PL", "Transformado em Norma Jurídica", despacho, false).norma());
    }

    @Test
    void semVirarNormaODespachoNaoContaComoNorma() {
        assertNull(DestinoDoProjeto.naCamara("PL", "Arquivada", "Transformado na Lei Ordinária 1/2026.", false).norma());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            PEC | REMETIDA À CÂMARA DOS DEPUTADOS | Emenda Constitucional nº 115 de 10/02/2022 | APROVADA_NO_PLENARIO | false | norma
            PL | - | Lei nº 15.301 de 22/12/2025 | APROVADA_EM_COMISSAO_TERMINATIVA | false | norma
            PL | TRANSFORMADA EM NORMA JURÍDICA COM VETO PARCIAL | - | APROVADA_NO_PLENARIO | false | norma
            PL | REMETIDA À CÂMARA DOS DEPUTADOS | - | APROVADA_NO_PLENARIO | false | outra_casa
            PL | VETADA | - | APROVADA_NO_PLENARIO | false | vetado
            PL | MATÉRIA COM A RELATORIA | - | - | true | tramitacao
            PL | - | - | - | true | tramitacao
            PL | ARQUIVADA AO FINAL DA LEGISLATURA | - | ARQUIVADO_FIM_LEGISLATURA | false | encerrado
            PL | ARQUIVADO NA CÂMARA DOS DEPUTADOS | - | APROVADA_NO_PLENARIO | false | encerrado
            PL | - | - | RETIRADO_PELO_AUTOR | false | encerrado
            PL | - | - | REJEITADO_COMISSAO_TERM | false | encerrado
            PL | APROVADA | - | APROVADA_EM_COMISSAO_TERMINATIVA | false | -
            RQS | APROVADA | - | - | false | -
            """)
    void noSenadoANormaGeradaValeMaisQueASituacao(String tipo, String situacao, String norma, String deliberacao, boolean tramitando,
                                                  String destino) {
        DestinoDoProjeto d = DestinoDoProjeto.noSenado(tipo, situacao, norma, deliberacao, tramitando);
        assertEquals(destino, d.destino());
        assertEquals(destino == null ? null : norma, d.norma());
    }
}
