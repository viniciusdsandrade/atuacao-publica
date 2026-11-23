package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Pesquisa de proposições da ALERJ (ADR-0078). Fixture minimizada da resposta de 2026-11-21. */
class AlerjProposicoesTest {

    private static final String HTML = """
            <table><tr><th>Código</th></tr>
            <tr valign="top"><td align="center"><img src="/icons/vwicnsr7.gif" alt="0%"></td><td><font size="1" face="Verdana"><a href="/scpro2327.nsf/18c1dd68f96be3e7832566ec0018d833/9624294de33c260403258a85004dd9c3?OpenDocument">20230302846</a></font></td><td><img src="/icons/vwicn112.gif"></td><td><font size="1" face="Verdana">AUTORIZA O PODER EXECUTIVO A EMPREGAR OS EGRESSOS DAS FORÇAS ARMADAS =&gt;20230302846 =&gt; {Constituição e Justiça Educação        }</font></td><td align="center"><font size="1" face="Verdana">12/15/2023</font></td><td><font size="1" face="Verdana">CLAUDIO CAIADO,RODRIGO  AMORIM</font></td></tr>
            <tr valign="top"><td></td><td><font><a href="/scpro2327.nsf/18c1dd68f96be3e7832566ec0018d833/543462cc2b1cf9ce03258a85004d17cc?OpenDocument">20230302554</a></font></td><td></td><td><font><br>
            ALTERA O ART 1º DA LEI 2562 =&gt;20230302554 =&gt; {Constituição e Justiça }</font></td><td><font>11/16/2023</font></td><td><font>LUIZ PAULO</font></td></tr>
            </table>
            """;

    @Test
    void linhaTemCodigoEmentaDataEAutoresNaOrdem() {
        List<AlerjProposicoes.Linha> linhas = AlerjProposicoes.linhas(HTML);

        assertEquals(2, linhas.size());
        AlerjProposicoes.Linha l = linhas.getFirst();
        assertEquals("20230302846", l.codigo());
        assertEquals("AUTORIZA O PODER EXECUTIVO A EMPREGAR OS EGRESSOS DAS FORÇAS ARMADAS", l.ementa());
        assertEquals("2023-12-15", l.data());
        assertEquals(List.of("CLAUDIO CAIADO", "RODRIGO AMORIM"), l.autores());
        assertEquals("9624294de33c260403258a85004dd9c3", l.documento());
        assertEquals("ALTERA O ART 1º DA LEI 2562", linhas.get(1).ementa());
    }

    @Test
    void nomeDoAutorEDoDeputadoTemAMesmaChave() {
        assertEquals(AlerjProposicoes.chave("Rodrigo Amorim"), AlerjProposicoes.chave("RODRIGO  AMORIM"));
        assertEquals(AlerjProposicoes.chave("Cláudio Caiado"), AlerjProposicoes.chave("CLAUDIO CAIADO"));
        assertEquals(AlerjProposicoes.chave("Dr. Deodalto"), AlerjProposicoes.chave("DR DEODALTO"));
        assertNull(AlerjProposicoes.chave(null));
    }

    /** Visão de tramitação (ADR-0092). Fixture minimizada da resposta de 2026-11-23, com a linha de outra proposição que a pesquisa por texto traz. */
    private static final String TRAMITACAO = """
            <table><tr><th>Cadastro de Proposições</th><th>Data Public</th><th>Autor(es)</th></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/a1?OpenDocument">Distribuição =&gt; 20230300273 =&gt; Comissão de Assuntos Municipais =&gt; Relator: RENATO MACHADO =&gt; Proposição 2023030273 =&gt; Parecer: Favorável</a></td><td>11/23/2023</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/b1?OpenDocument">ALTERA A LEI N° 5.645 =&gt; 20230302705 =&gt; {Constituição e Justiça Esporte e Lazer }</a></td><td>12/01/2023</td><td>Thiago Gagliasso</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/b2?OpenDocument">Votação =&gt; 20230302705 =&gt; Proposição =&gt; Aprovado (a) (s)</a></td><td>04/30/2024</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/b3?OpenDocument">Tramitação de Autógrafo; Envio ao Poder Executivo</a></td><td>05/03/2024</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/b4?OpenDocument">Resultado Final =&gt; 20230302705 =&gt; Lei 10387/2024</a></td><td>05/24/2024</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/b5?OpenDocument">Ofício Origem: Poder Executivo =&gt; 20230302705 =&gt; Destino: Alerj =&gt; Comunicar Sanção =&gt;</a></td><td>05/27/2024</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/b6?OpenDocument">Resultado Final =&gt; 20230302705 =&gt;</a></td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/c1?OpenDocument">INSTITUI A SEMANA DE PROMOÇÃO =&gt; 20230302719 =&gt; {Constituição e Justiça Educação }</a></td><td>12/06/2023</td><td>Munir Neto</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/c2?OpenDocument">Distribuição =&gt; 20230302719 =&gt; Comissão de Constituição e Justiça =&gt; Relator: ELIKA TAKIMOTO =&gt; Proposição 20230302719 =&gt; Parecer: Pela Prejudicabilidade</a></td><td>11/04/2025</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/c3?OpenDocument">Arquivo =&gt; 20230302719</a></td><td>03/16/2026</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/c4?OpenDocument">Ofício Origem: Comissão de Constituição e Justiça =&gt; 20230302719 =&gt; Destino: Presidente da Alerj =&gt; Pela Prejudicabilidade =&gt;</a></td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/d1?OpenDocument">ALTERA A LEI ESTADUAL Nº 2.657 =&gt; 20230302721 =&gt; {Constituição e Justiça }</a></td><td>12/06/2023</td><td>Anderson Moraes</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/d2?OpenDocument">Parecer em Plenário =&gt; 20230302721 =&gt; Comissão de Economia =&gt; Relator: VAL CEASA =&gt; Proposição =&gt; Parecer: Favorável</a></td><td>09/25/0225</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/d3?OpenDocument">Distribuição =&gt; 20230302721 =&gt; Comissão de Constituição e Justiça =&gt; Relator: RODRIGO AMORIM =&gt; Proposição 20230302721 =&gt; Parecer: Pela Legalidade</a></td><td>05/22/2025</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/d4?OpenDocument">Distribuição =&gt; 20230302721 =&gt; Comissão de Economia Indústria e Comércio =&gt; Relator: VINÍCIUS COZZOLINO =&gt; Proposição 20230302721 =&gt; Parecer:</a></td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/e1?OpenDocument">DISPÕE SOBRE O REGISTRO DE OCORRÊNCIAS =&gt; 20230302730 =&gt; {Constituição e Justiça }</a></td><td>12/06/2023</td><td>Munir Neto</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/e2?OpenDocument">Distribuição =&gt; 20230302730 =&gt; Comissão de Constituição e Justiça =&gt; Relator: CELIA JORDÃO =&gt; Proposição 20230302730 =&gt; Parecer: Redistribuído</a></td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/e3?OpenDocument">Redistribuição =&gt; 20230302730 =&gt; Comissão de Constituição e Justiça =&gt; Relator: ALEXANDRE KNOPLOCH =&gt; Proposição 20230302730 =&gt; Parecer:</a></td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/f1?OpenDocument">ALTERA A LEI Nº 9.999 =&gt; 20230302740 =&gt; {Constituição e Justiça }</a></td><td>12/06/2023</td><td>Munir Neto</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/f2?OpenDocument">Despacho =&gt; 20230302740 =&gt; Proposição =&gt; 20230302740 =&gt; Encaminhado a Secretaria Geral da Mesa Diretora</a></td><td>11/03/2026</td></tr>
            <tr valign="top"><td><a href="/scpro2327.nsf/e00a/f3?OpenDocument">Distribuição =&gt; 20230302740 =&gt; Comissão de Constituição e Justiça =&gt; Relator: LUIZ PAULO =&gt; Proposição 20230302740 =&gt; Parecer: Pela Constitucionalidade</a></td><td>16/9/2026</td></tr>
            </table>
            """;

    private static final LocalDate HOJE = LocalDate.of(2026, 11, 23);

    private static String situacaoDe(String codigo) {
        return AlerjProposicoes.situacao(AlerjProposicoes.andamentos(TRAMITACAO, HOJE).stream().filter(a -> a.codigo().equals(codigo)).toList());
    }

    @Test
    void andamentoSemCodigoEDaProposicaoDaLinhaAnterior() {
        List<AlerjProposicoes.Andamento> andamentos = AlerjProposicoes.andamentos(TRAMITACAO, HOJE);

        assertEquals(16, andamentos.size());
        AlerjProposicoes.Andamento autografo = andamentos.get(2);
        assertEquals("20230302705", autografo.codigo());
        assertEquals("Tramitação de Autógrafo; Envio ao Poder Executivo", autografo.texto());
        assertEquals(LocalDate.of(2024, 5, 3), autografo.data());
        assertEquals("20230300273", andamentos.getFirst().codigo());
        assertEquals(21, AlerjProposicoes.linhasDaTramitacao(TRAMITACAO));
    }

    @Test
    void resultadoFinalValeMaisQueOAndamentoPosterior() {
        assertEquals("Resultado Final: Lei 10387/2024", situacaoDe("20230302705"));
    }

    @Test
    void semResultadoFinalValeOUltimoAndamentoComData() {
        assertEquals("Arquivo", situacaoDe("20230302719"));
    }

    @Test
    void dataForaDaLegislaturaNaoContaETextoSaiSemOCodigo() {
        // O parecer em plenário traz o ano 0225 na fonte: fica sem data, e vale a distribuição de 2025.
        assertEquals("Distribuição: Comissão de Constituição e Justiça; Relator: RODRIGO AMORIM; Parecer: Pela Legalidade",
                situacaoDe("20230302721"));
        assertNull(AlerjProposicoes.situacao(List.of()));
    }

    @Test
    void semAndamentoComDataValeADistribuicaoQueAguardaParecer() {
        assertEquals("Redistribuição: Comissão de Constituição e Justiça; Relator: ALEXANDRE KNOPLOCH", situacaoDe("20230302730"));
        // Com andamento datado, a distribuição pendente não conta: na visão, ela vem depois até do arquivamento.
        assertEquals("Distribuição: Comissão de Constituição e Justiça; Relator: RODRIGO AMORIM; Parecer: Pela Legalidade",
                situacaoDe("20230302721"));
    }

    @Test
    void dataDigitadaEmDiaEMesEntraNaOrdemDoTempo() {
        // "16/9/2026" é 16 de setembro: o despacho de 3 de novembro é o mais recente, embora venha antes na visão.
        assertEquals(LocalDate.of(2026, 9, 16), AlerjProposicoes.andamentos(TRAMITACAO, HOJE).getLast().data());
        assertEquals("Despacho: Proposição; Encaminhado a Secretaria Geral da Mesa Diretora", situacaoDe("20230302740"));
    }

    @Test
    void tramitacaoPeloPrefixoDeNoveDigitos() {
        assertEquals("https://alerjln1.alerj.rj.gov.br/scpro2327.nsf/e00a7c3c8652b69a83256cca00646ee5?SearchView&Query=202303027*"
                + "&SearchMax=0&SearchOrder=4", AlerjProposicoes.urlDaTramitacao("202303027"));
        assertEquals(List.of("202303027", "202303028"),
                List.copyOf(AlerjProposicoes.prefixosDaTramitacao(java.util.Set.of("20230302705", "20230302719", "20230302846"))));
    }

    @Test
    void consultaPeloPrefixoDoCodigo() {
        assertEquals("https://alerjln1.alerj.rj.gov.br/scpro2327.nsf/18c1dd68f96be3e7832566ec0018d833?SearchView&Query=FIELD%20prop_cod_prop"
                + "%20CONTAINS%20202303*&SearchMax=0&SearchOrder=4", AlerjProposicoes.url(AlerjProposicoes.TIPOS.get(2), "202303"));
    }
}
