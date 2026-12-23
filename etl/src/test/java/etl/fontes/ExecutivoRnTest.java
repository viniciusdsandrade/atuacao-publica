package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import etl.fontes.ExecutivoRn.Envio;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo do Rio Grande do Norte (ADR-0110 e ADR-0176). Fixture minimizada da pasta de 2022, em 2026-12-23. */
class ExecutivoRnTest {

    private static String item(String titulo, String ementa, String envio) {
        // A marcação é a do portal, com a quebra de linha dentro da etiqueta.
        return """
                <div class="list-docs">
                    <a
                        class="h5 document-link"
                        href="https://www.gabinetecivil.rn.gov.br/wp-json/nextcloud/v1/download?filePath=GAC-GOVRN%%2F%s"
                        target="_blank"
                        data-is-pdf="true"
                    >
                        %s        </a>

                    %s
                    <p class="small">
                        %s 08h59 por
                        <strong>GAC</strong>
                    </p>
                </div>
                """.formatted(titulo.replace(" ", "%20"), titulo, ementa == null ? "" : "<p>" + ementa + "</p>", envio).replace("\n", "\r\n");
    }

    private static final String PAGINA = item("Decreto Normativo 32.388 de 30.12.2022_17819.PDF", "Altera o Decreto 31.656, al&iacute;quota do ICMS – gasolina.", "02/01/2023")
            + item("Decreto Normativo 32.378 de 29.12.2022.PDF", "Retificação", "30/12/2022")
            + item("Decreto Normativo 32.378 de 29.12.2022.PDF", "Altera o Decreto 32.000, de 2022.", "30/12/2022")
            + item("Decreto Normativo 32.378 de 29.12.2022.PDF", "teste", "02/09/2024")
            + item("Deceto Nomativo 31.372, de 08.04.022 - Retificação", "Abre crédito.", "09/04/2022")
            + item("Decreto Normativo 32.387 de 30.12.2022", null, "31/12/2022")
            + item("Edição 21.12.2022", "Sem número.", "21/12/2022")
            + "<a href=\"/documentos/x/?pagina=2\">2</a> <a href=\"/documentos/x/?pagina=47\">Página 47</a>";

    @Test
    void retificacaoSaiQuandoODecretoEstaNaPasta() {
        List<Envio> envios = ExecutivoRn.envios(PAGINA, 2022, null);
        // A edição avulsa não é decreto.
        assertEquals(6, envios.size());

        // Do decreto enviado mais de uma vez fica o documento de ementa mais longa, mesmo com o envio de anos depois.
        List<Ato> atos = ExecutivoRn.atos(envios);
        assertEquals(List.of("rn-gac-32387-2022-12-30", "rn-gac-32388-2022-12-30", "rn-gac-32378-2022-12-29", "rn-gac-31372-2022-04-08"),
                atos.stream().map(Ato::idFonte).toList());
        assertNull(atos.getFirst().ementa(), "o documento sem ementa não leva a do vizinho");
        Ato a = atos.get(1);
        assertEquals("Decreto nº 32.388", a.nome());
        assertEquals("32388", a.numero());
        assertEquals("Altera o Decreto 31.656, alíquota do ICMS – gasolina.", a.ementa());
        assertEquals("Altera o Decreto 32.000, de 2022.", atos.get(2).ementa());
        assertEquals(47, ExecutivoRn.ultimaPagina(PAGINA));
        assertEquals(1, ExecutivoRn.ultimaPagina("<p>pasta vazia</p>"));
    }

    @Test
    void dataDoTituloValeQuandoCombinaComANumeracaoVizinha() {
        String vizinhos = item("Decreto Normativo 33.130 de 09.11.2023", "a", "10/11/2023") + item("Decreto Normativo 33.131 de 09.11.2023", "b", "10/11/2023")
                + item("Decreto Normativo 33.132 de 10.11.2023", "c", "13/11/2023");
        assertEquals("2023-11-10", data(vizinhos, ", de 10.11.2023", "13/11/2023"));
        assertEquals("2023-11-10", data(vizinhos, " de 10, 11. 2023", "13/11/2023"));
        assertEquals("2023-11-10", data(vizinhos, " de 10-11-2023 - Republicação", "13/11/2023"));
        // Ano com erro de digitação: vale o da pasta.
        assertEquals("2023-11-10", data(vizinhos, " de 10.11.3023", "13/11/2023"));
        assertEquals("2023-11-10", data(vizinhos, " de 10.11.20231", "13/11/2023"));
        assertEquals("2023-11-10", data(vizinhos, " de 10.11.2022", "13/11/2023"));
        // Envio de meses depois não muda a data do ato.
        assertEquals("2023-11-10", data(vizinhos, " de 10.11.2023", "26/01/2024"));
        // Sem dia e mês legíveis, ou longe dos vizinhos, vale o dia do envio.
        assertEquals("2023-11-13", data(vizinhos, " de 1011.2023", "13/11/2023"));
        assertEquals("2023-11-13", data(vizinhos, " de 10.10.2023", "13/11/2023"));
        assertEquals("2023-11-13", data(vizinhos, " de 31.02.2023", "13/11/2023"));
        assertEquals("2023-11-13", data(vizinhos, " de 12.12.2023", "13/11/2023"));
    }

    /** Data do Decreto 33.133 com o fim de título dado, entre os vizinhos. */
    private static String data(String vizinhos, String fimDoTitulo, String envio) {
        List<Envio> envios = new ArrayList<>(ExecutivoRn.envios(vizinhos + item("Decreto Normativo 33.133" + fimDoTitulo, "d", envio), 2023, null));
        return ExecutivoRn.atos(envios).stream().filter(a -> a.numero().equals("33133")).findFirst().orElseThrow().data();
    }

    @Test
    void copiaDoAcervoAntigoCompletaOPortal() {
        String antigo = "";
        for (String numero : List.of("32.386", "32.387", "32.388")) {
            antigo += """
                    <dl>
                        <dd class="hora2">Sábado, 31 de Dezembro de 2022</dd>
                        <dd class="titulo14"><a href=//adcon.rn.gov.br/ACERVO/gac/DOC/DOC000000000299088.PDF target="_blank">Decreto Normativo %s de 30.12.2022</a></dd><dd class="resumo"><p>Ementa do acervo.</p></dd>
                    </dl>
                    """.formatted(numero);
        }
        List<Ato> copia = ExecutivoRn.atos(ExecutivoRn.enviosDoAcervoAntigo(antigo, 2022, null));
        // Antes da primeira coleta do portal, a cópia vale inteira.
        assertEquals(copia, ExecutivoRn.completar(List.of(), copia));

        // O 32.386 não está no portal, o 32.387 está sem ementa, e o 32.388 está completo.
        List<Ato> atos = ExecutivoRn.completar(ExecutivoRn.atos(ExecutivoRn.envios(PAGINA, 2022, null)), copia);
        assertEquals(List.of("32386", "32387", "32388", "32378", "31372"), atos.stream().map(Ato::numero).toList());
        assertEquals(List.of("Ementa do acervo.", "Ementa do acervo.", "Altera o Decreto 31.656, alíquota do ICMS – gasolina."),
                atos.stream().limit(3).map(Ato::ementa).toList());
    }

    @Test
    void enderecoDaPasta() {
        assertEquals("https://www.gabinetecivil.rn.gov.br/documentos/Decretos%20Normativos/DECRETOS%20NORMATIVOS%20EM%202026/", ExecutivoRn.url(2026, 1));
        assertEquals("https://www.gabinetecivil.rn.gov.br/documentos/Decretos%20Normativos/DECRETOS%20NORMATIVOS%20EM%202026/?pagina=2", ExecutivoRn.url(2026, 2));
    }
}
