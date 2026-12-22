package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import etl.Registros.Autor;
import etl.Registros.Prov;

class AutoresNoTextoTest {

    @Test
    void separaSoOndeAFonteSeparaAutores() {
        assertEquals(List.of("ANA EXEMPLO", "BRUNO MODELO", "CARLA AMOSTRA"),
                AutoresNoTexto.nomes("DEPUTADOS ANA EXEMPLO, BRUNO MODELO e CARLA AMOSTRA."));
        assertEquals(List.of("DEP. ANA EXEMPLO", "DEP. BRUNO MODELO"), AutoresNoTexto.nomes("DEP. ANA EXEMPLO E DEP. BRUNO MODELO."));
        assertEquals(List.of("ANA EXEMPLO", "DEPUTADA CARLA AMOSTRA"),
                AutoresNoTexto.nomes("AUTORIA DOS DEPUTADOS ANA EXEMPLO E DA DEPUTADA CARLA AMOSTRA."));
        assertEquals(List.of("Comissão de Orçamento, Finanças e Tributação"),
                AutoresNoTexto.nomes("Comissão de Orçamento, Finanças e Tributação"));
        assertEquals(List.of("COMISSÃO EXECUTIVA", "DEPUTADA ANA EXEMPLO"), AutoresNoTexto.nomes("COMISSÃO EXECUTIVA, DEPUTADA ANA EXEMPLO"));
        assertEquals(List.of("DEPUTADO BRUNO MODELO - RELATOR NA COMISSÃO DE INDÚSTRIA, COMÉRCIO E RENDA"),
                AutoresNoTexto.nomes("DEPUTADO BRUNO MODELO - RELATOR NA COMISSÃO DE INDÚSTRIA, COMÉRCIO E RENDA"));
        assertEquals(List.of("C.C.J."), AutoresNoTexto.nomes("C.C.J."));
        assertEquals(List.of("DANIEL EXEMPLO", "CRIADOR MODELO"), AutoresNoTexto.nomes("DANIEL EXEMPLO E CRIADOR MODELO"),
                "o nome que começa como um verbo continua sendo nome");
    }

    @Test
    void semNomeDeNinguemNaoHaAutoria() {
        for (String texto : List.of("", "DEPUTADOS...", "DEPUTADO", "VÁRIOS DEPUTADOS(AS).", "ALTERA A LEI N. 1, DE 1991, E DÁ OUTRAS PROVIDÊNCIAS",
                "TRIBUNAL DE JUSTIÃƒÆ’")) {
            assertEquals(List.of(), AutoresNoTexto.nomes(texto), texto);
        }
        assertEquals(List.of(), AutoresNoTexto.nomes(null));
        assertNull(AutoresNoTexto.autoria(List.of(), nome -> null, new Prov("teste", "https://exemplo.test", Instant.EPOCH)));
    }

    @Test
    void leAAutoriaDaDescricaoDaAlece() {
        assertEquals(List.of("Poder Executivo"), AutoresNoTexto.daDescricao(
                "46/2025 - PL oriundo da Mens. n.º 9.378 - Autoria do P. Executivo - Autoriza o P. Executivo a pagar"));
        assertEquals(List.of("Poder Executivo"), AutoresNoTexto.daDescricao("Projeto de Lei - Autoria do Poder Executivo –Dispõe sobre"));
        assertEquals(List.of("Deputado Bruno Modelo", "Ana Exemplo", "Carla Amostra"), AutoresNoTexto.daDescricao(
                "1/2023 - PL de Autoria do Deputado Bruno Modelo e coautoria dos Deputados Ana Exemplo e Carla Amostra - Dispõe sobre"));
        assertEquals(List.of("Mesa Diretora"), AutoresNoTexto.daDescricao("Projeto de autoria da Mesa Diretora que institui a comenda"));
        assertEquals(List.of(), AutoresNoTexto.daDescricao("BLOCO DE MATÉRIAS - 49/2026 e 50/2026."));
        assertEquals(List.of(), AutoresNoTexto.daDescricao("Dispõe sobre a investigação da autoria de crimes - Altera a lei"));
    }

    @Test
    void leESeparaAsLinhasDaAlego() {
        String texto = "AUTOR - DEPUTADO BRUNO MODELO\nASSUNTO - INSTITUI O DIA DO EXEMPLO.";
        assertEquals(List.of("DEPUTADO BRUNO MODELO"), AutoresNoTexto.dasLinhas(texto));
        assertEquals("INSTITUI O DIA DO EXEMPLO.", AutoresNoTexto.semAsLinhas(texto));

        assertNull(AutoresNoTexto.semAsLinhas("AUTOR - DEPUTADO BRUNO MODELO\nASSUNTO - "), "sem assunto, não há descrição");

        assertEquals("DECLARA O EXEMPLO PATRIMÔNIO.", AutoresNoTexto.semAsLinhas("AUTOR - MESA DIRETORA\nASSUNRO - DECLARA O EXEMPLO PATRIMÔNIO."));

        String rotuloTrocado = "AUTOR - DEPUTADA ANA EXEMPLO\nAUTOR - DÁ DENOMINAÇÃO AO PRÓPRIO PÚBLICO QUE ESPECIFICA.";
        assertEquals(List.of("DEPUTADA ANA EXEMPLO"), AutoresNoTexto.dasLinhas(rotuloTrocado));
        assertEquals("DÁ DENOMINAÇÃO AO PRÓPRIO PÚBLICO QUE ESPECIFICA.", AutoresNoTexto.semAsLinhas(rotuloTrocado));

        String bloco = "PROCESSOS - 1/2025 E 2/2025.\nAUTORES - ANA EXEMPLO E BRUNO MODELO\nASSUNTO - UTILIDADE PÚBLICA";
        assertEquals(List.of("ANA EXEMPLO", "BRUNO MODELO"), AutoresNoTexto.dasLinhas(bloco));
        assertEquals("PROCESSOS - 1/2025 E 2/2025.\nASSUNTO - UTILIDADE PÚBLICA", AutoresNoTexto.semAsLinhas(bloco));
        assertEquals(List.of(), AutoresNoTexto.dasLinhas("AUTORIZA O PODER EXECUTIVO A DOAR O IMÓVEL QUE ESPECIFICA."));
    }

    @Test
    void noVetoOAutorDoProjetoVetadoNaoEAutorDoVeto() {
        String veto = "AUTOR - GOVERNADORIA \nASSUNTO - VETA INTEGRALMENTE O AUTÓGRAFO DE LEI Nº 1, DE 2023.\n\nAUTOR - DEPUTADO BRUNO MODELO\nPROCESSO - 2023000001";
        assertEquals(List.of("GOVERNADORIA"), AutoresNoTexto.dasLinhas(veto));
        assertEquals("VETA INTEGRALMENTE O AUTÓGRAFO DE LEI Nº 1, DE 2023.\nAUTOR - DEPUTADO BRUNO MODELO\nPROCESSO - 2023000001",
                AutoresNoTexto.semAsLinhas(veto));
    }

    @Test
    void ligaOPerfilPeloNomeSemOTratamento() {
        var autoria = AutoresNoTexto.autoria(List.of("DEP. BRUNO MODELO", "MESA DIRETORA"),
                nome -> nome.equals("BRUNO MODELO") ? "casa:1" : null, new Prov("teste", "https://exemplo.test", Instant.EPOCH));
        assertEquals(List.of(new Autor("DEP. BRUNO MODELO", "casa:1"), new Autor("MESA DIRETORA", null)), autoria.autores());
    }
}
