package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import etl.fontes.ExecutivoRn.Documento;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo do Rio Grande do Norte (ADR-0110). Fixture minimizada do acervo de 2026-12-03. */
class ExecutivoRnTest {

    private static final String PAGINA = """
            <h2>Decretos Normativos em 2022</h2>
            <dl>
            	<dd class="hora2">Sábado, 31 de Dezembro de 2022</dd>
            	<dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000299088.PDF target="_blank">Decreto Normativo 32.388 de 30.12.2022</a></dd><dd class="resumo"><p>Altera o Decreto 31.656, alíquota do ICMS – gasolina.</p></dd>
            </dl>
            <dl>
            	<dd class="hora2">Sexta-feira, 30 de Dezembro de 2022</dd>
            	<dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000299083.PDF target="_blank">Decreto Normativo 32.378 de 29.12.2022</a></dd><dd class="resumo"><p>Retificação</p></dd>
            </dl>
            <dl>
            	<dd class="hora2">Sexta-feira, 30 de Dezembro de 2022</dd>
            	<dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000299006.PDF target="_blank">Decreto Normativo 32.378 de 29.12.2022</a></dd><dd class="resumo"><p>Altera o Decreto 31.234, óleo diesel.</p></dd>
            </dl>
            <dl>
            	<dd class="hora2">Sexta-feira, 30 de Dezembro de 2022</dd>
            	<dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000299005.PDF target="_blank">Decreto Normativo 32.378 de 29.12.2022</a></dd><dd class="resumo"><p>teste</p></dd>
            </dl>
            <dl>
            	<dd class="hora2">Sábado, 9 de Abril de 2022</dd>
            	<dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000285000.DOCX target="_blank">Deceto Nomativo 31.372, de 08.04.022 - Retificação</a></dd><dd class="resumo"><p>Abre crédito suplementar.</p></dd>
            </dl>
            <dl>
            	<dd class="hora2">Quarta-feira, 21 de Dezembro de 2022</dd>
            	<dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000326835.PDF target="_blank">Edição 21.12.2022</a></dd><dd class="resumo"><p>Sem número.</p></dd>
            </dl>
            """;

    @Test
    void retificacaoSaiQuandoODecretoEstaNaPasta() {
        List<Documento> documentos = ExecutivoRn.documentos(PAGINA, null);
        // A edição avulsa não é decreto.
        assertEquals(5, documentos.size());

        // Do decreto enviado duas vezes fica o documento de ementa mais longa.
        List<Ato> atos = ExecutivoRn.atos(documentos);
        assertEquals(List.of("rn-gac-299088", "rn-gac-299006", "rn-gac-285000"), atos.stream().map(Ato::idFonte).toList());
        Ato a = atos.getFirst();
        assertEquals("Decreto nº 32.388", a.nome());
        assertEquals("32388", a.numero());
        assertEquals("2022-12-30", a.data());
        assertEquals("Altera o Decreto 31.656, alíquota do ICMS – gasolina.", a.ementa());
        // A data truncada no título dá lugar à da publicação.
        assertEquals("2022-04-09", atos.get(2).data());
    }

    @Test
    void dataComErroDeDigitacaoNoTituloDaLugarADaPublicacao() {
        LocalDate publicacao = LocalDate.of(2023, 11, 11);
        assertEquals(LocalDate.of(2023, 11, 10), ExecutivoRn.data(", de 10.11.2023", publicacao));
        assertEquals(LocalDate.of(2023, 11, 10), ExecutivoRn.data(" de 10, 11. 2023", publicacao));
        assertEquals(publicacao, ExecutivoRn.data(" de 10.11.3023", publicacao));
        assertEquals(publicacao, ExecutivoRn.data(" de 10.11.20231", publicacao));
        assertEquals(publicacao, ExecutivoRn.data(" de 1011.2023", publicacao));
        assertEquals(publicacao, ExecutivoRn.data(" de 10.11.2022", publicacao));
        assertEquals(publicacao, ExecutivoRn.data(" de 10.10.2023", publicacao));
        assertEquals(publicacao, ExecutivoRn.data(" de 31.02.2023", publicacao));
    }

    @Test
    void pastaDeCadaAnoVemDoCatalogo() {
        String catalogo = """
                <a id="6164" class="DOC" href="javascript:ClickAdcon('Conteudo.asp','PASTAC','6164',null,null,null,null);">Decretos Normativos em 2021 (923)</a>
                <a id="6558" class="DOC" href="javascript:ClickAdcon('Conteudo.asp','PASTAC','6558',null,null,null,null);">Decretos Normativos em 2022 (1159)</a>
                <a id="8201" class="DOC" href="javascript:ClickAdcon('Conteudo.asp','PASTAC','8201',null,null,null,null);">Decretos Normativos em 2026 (794)</a>
                """;
        assertEquals(Map.of(2022, "6558", 2026, "8201"), ExecutivoRn.pastas(catalogo));
        assertEquals("http://adcon.rn.gov.br/ACERVO/gac/Conteudo.asp?TRAN=PASTAC&TARG=8201&ACT=&PAGE=2&PARM=&LBL=", ExecutivoRn.url("8201", 2));
    }
}
