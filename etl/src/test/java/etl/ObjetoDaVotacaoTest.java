package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** As descrições são das próprias casas. */
class ObjetoDaVotacaoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "texto | Aprovado o Projeto de Lei Complementar nº 39, de 2020, ressalvados os destaques. Sim: 437; não: 34; total: 471.",
        "texto | Aprovada, em segundo turno, a Proposta de Emenda à Constituição nº 18, de 2025. Sim: 461; Não: 14; Total: 475.",
        "texto | Aprovado, em primeiro turno, nos termos do § 3º do art. 5º da Constituição Federal, o Projeto de Decreto Legislativo nº 861, de 2017. Sim: 414; não: 39.",
        "texto | Aprovado o Substitutivo do Senado Federal ao Projeto de Lei nº 2.999-C, de 2019. Sim: 300; não: 10.",
        "texto | Aprovada a Subemenda Substitutiva Global ao Projeto de Lei nº 3, de 2024, adotada pela relatora da Comissão de Indústria. Sim: 371.",
        "texto | Aprovada a Submenda Substitutiva Global ao Projeto de Lei nº 827, de 2020, adotada pelo Relator da Comissão Especial.",
        "texto | Aprovada a Medida Provisória nº 1.300, de 2025, na forma da Emenda Aglutinativa nº 1, ressalvados os destaques.",
        "parte | Mantido o texto. Sim: 223; não: 31; abstenção: 2; total: 256.",
        "parte | Suprimido o texto. Sim: 98; não: 301; total: 399.",
        "parte | Rejeitada a Emenda de Plenário n° 114. Sim: 108; não: 295; abstenção: 1; total: 404.",
        "parte | Aprovada a Emenda Aglutinativa de Plenário nº 1. Sim: 314; Não: 168; Total: 482.",
        "parte | Rejeitado o destaque. Sim: 94; não: 237; abstenção: 1; total: 332.",
        "parte | Aprovação das Emendas do Senado Federal de nºs 1 e 2. Sim 272; não 185; total 457.",
        "requerimento | Aprovado o Requerimento de Urgência (Art. 155 do RICD). Sim: 318; não: 118; abstenção: 2; total: 438.",
        "requerimento | Rejeitado o Requerimento. Sim: 100; não: 257; total: 357.",
        "outro | Aprovada a Redação Final assinada pelo Relator, Dep. Fulano de Tal. Sim: 353; Não: 76; Abstenção: 3; Total: 432.",
        "outro | Aprovado, em apreciação preliminar, o Parecer da Comissão Mista, na parte em que manifesta opinião favorável quanto ao atendimento dos pressupostos constitucionais",
        "outro | Rejeitado o Recurso. Sim: 80; não: 199; total: 279.",
        "outro | Aprovado o parecer da Comissão de Constituição e Justiça e de Cidadania à Comunicação de Medida Cautelar nº 1/2024. Sim: 277.",
    })
    void plenarioDaCamara(String objeto, String descricao) {
        assertEquals(objeto, ObjetoDaVotacao.de("camara", "PLEN", null, descricao, null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "parecer | Aprovado o Parecer com o seguinte resultado:  30 votos \"Sim\", 16 votos \"Não\". Quórum de votação: 46 votos.",
        "parecer | Rejeitado o Parecer em votação nominal.",
        "parecer | Em votação nominal ,Aprovado o Parecer contra os votos dos Deputados.",
        "parte | Mantido o texto proposto pelo Relator. Resultado: Sim, 28; Não, 9; Abstenção: 0. Total: 37.",
        "requerimento | Rejeitado, em votação nominal, o Requerimento de Retirada de Pauta. Resultado:  1 voto \"Sim\", 13 votos \"Não\".",
        "requerimento | Votação Nominal de ofício.  Rejeitado o Requerimento de Retirada de Pauta. Resultado: Sim, 9; Não, 25.",
    })
    void comissaoDaCamara(String objeto, String descricao) {
        assertEquals(objeto, ObjetoDaVotacao.de("camara", "CCJC", null, descricao, null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "indicacao | MSF 24/2025 | Votação nominal da Mensagem nº 24, de 2025.",
        "indicacao | OFS 2/2022 | Votação nominal.",
        "requerimento | RQS 988/2023 | Votação nominal do RQS 988/2023, que solicita calendário especial para a Proposta de Emenda à Constituição nº 45, de 2019.",
        "requerimento | PL 5384/2020 | Votação nominal do Requerimento nº 950, de 2023, que solicita preferência para que a Emenda nº 8 (Substitutiva) seja apreciada antes do Projeto.",
        "texto | PEC 169/2019 | Votação nominal do 1º turno da Proposta de Emenda à Constituição nº 169, de 2019, nos termos do parecer.",
        "texto | PEC 91/2019 | Proposta de Emenda à Constituição nº 91, de 2019 (2º Turno)",
        "texto | PLP 33/2020 | Votação da Emenda nº 8 - PLEN (Substitutivo) do Relator ao PLP nº 33, de 2020.",
        "texto | MPV 1040/2021 | Votação nominal da Emenda nº 351(Substitutivo) ao PLV nº 15/2021, nos termos do Parecer, com ajustes redacionais.",
        "texto | MPV 1154/2023 | Votação nominal do PLV nº 12/2023 e Pressupostos Constitucionais da MPV nº 1.154/2023, nos termos do Parecer.",
        "outro | MPV 1031/2021 | (Pressupostos de relevância e urgência, adequação financeira e orçamentária e pertinência temática da matéria.)",
        "parte | PLP 175/2024 | Votação nominal da Subemenda ao Substitutivo do Relator ao PLP nº 175/2024, destacada.",
        "parte | PEC 32/2022 | Votação nominal do art. 8º da Proposta de Emenda à Constituição nº 32, de 2022, destacado.",
    })
    void senado(String objeto, String proposicao, String descricao) {
        assertEquals(objeto, ObjetoDaVotacao.de("senado", "SF", proposicao, descricao, null));
    }

    @Test
    void descricaoQueRepeteAEmentaEOTextoPrincipal() {
        String ementa = "Modifica o sistema de previdência social, estabelece regras de transição e disposições transitórias, e dá outras providências.";

        assertEquals("texto", ObjetoDaVotacao.de("senado", "SF", "PEC 6/2019",
                "Modifica o sistema de previdência social, estabelece regras de transição, disposições transitórias, e dá outras providências. (PEC da Previdência).", ementa));
        assertNull(ObjetoDaVotacao.de("senado", "SF", "PEC 6/2019", "Abono salarial para empregados de baixa renda.", ementa),
                "o destaque descrito só pelo assunto não diz que é destaque");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "camara | CE | Rejeitado. Resultado:  15 votos \"Sim\", 23 votos \"Não\". Quórum de votação: 38 votos.",
        "camara | PLEN | Votos:  Sim: 388; Não: 22; Abstenção: 11; Total: 421.",
        "camara | PLEN |",
        "senado | SF | Votação nominal, em 2º Turno.",
        "alesp | PLEN | Aprovado o Projeto de Lei nº 1, de 2024.",
    })
    void semPalpiteQuandoOTextoNaoDizOuACasaNaoEFederal(String casa, String orgao, String descricao) {
        assertNull(ObjetoDaVotacao.de(casa, orgao, null, descricao, null));
    }
}
