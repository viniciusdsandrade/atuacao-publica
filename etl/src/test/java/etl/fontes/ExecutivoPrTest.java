package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo do Paraná (ADR-0108). Fixture minimizada da lista de 2026-12-03; as linhas de pessoal são sintéticas. */
class ExecutivoPrTest {

    private static final String PAGINA = """
            <script>var auxiliar = document.getElementById(globalAjaxDivName);</script>
            <div width="100%" align="right"><i>4 registro(s) listado(s)</i></div>
            <table id="list_tabela">
            <tr class="list_cor_sim" onMouseOver="x" >
            <td><a href="JavaScript:exibir('/legislacao/listarAtosAno.do;jsessionid=abc?action=exibir&codAto=412784&indice=1');">x</a></td>
            <td width="25%"><div id="412784_epigrafeAto">Decreto 15959 - 1 de Dezembro de 2026</div></td>
            <td width="55%"><div id="412784_descricaoItemAto">Efetua um ajuste no Or&ccedil;amento Geral do Estado, no valor de R$ 33.894.000,00.</div></td>
            <td width="15%"><div id="412784_dataPublicacao">01/12/2026</div></td>
            </tr>
            <tr class="list_cor_nao" onMouseOver="x" >
            <td width="25%"><div id="400001_epigrafeAto">Decreto 15958 - 1 de Dezembro de 2026</div></td>
            <td width="55%"><div id="400001_descricaoItemAto">Nomea&ccedil;&atilde;o de PESSOA EXEMPLO para cargo em comiss&atilde;o.</div></td>
            </tr>
            <tr class="list_cor_sim" onMouseOver="x" >
            <td width="25%"><div id="400002_epigrafeAto">Decreto 13485- 28&nbsp; de  Janeiro de 2026</div></td>
            <td width="55%"><div id="400002_descricaoItemAto">Homologa situa&ccedil;&atilde;o de emerg&ecirc;ncia no Munic&iacute;pio de Lapa.</div></td>
            </tr>
            <tr class="list_cor_nao" onMouseOver="x" >
            <td width="25%"><div id="400003_epigrafeAto">Decreto 10655 - 1 de Abril de 202</div></td>
            <td width="55%"><div id="400003_descricaoItemAto">Altera o Decreto n&ordm; 7.871.</div></td>
            </tr>
            </table>
            """;

    @Test
    void decretoDePessoalNaoChegaAoCache(@TempDir Path tmp) throws IOException {
        Path baixado = tmp.resolve("lista.html");
        Files.writeString(baixado, PAGINA);
        Path destino = tmp.resolve("12.html.gz");

        ExecutivoPr.recortar(baixado, destino);

        String guardado = Texto.lerArquivo(destino);
        assertFalse(guardado.contains("PESSOA EXEMPLO"));
        assertTrue(guardado.startsWith("<!-- 4 -->"));
        // A epígrafe sem a data completa fica de fora.
        List<Ato> atos = ExecutivoPr.decretos(guardado, null);
        assertEquals(List.of("pr-legislacao-412784", "pr-legislacao-400002"), atos.stream().map(Ato::idFonte).toList());
        assertEquals("Decreto nº 15.959", atos.getFirst().nome());
        assertEquals("2026-12-01", atos.getFirst().data());
        assertEquals("Efetua um ajuste no Orçamento Geral do Estado, no valor de R$ 33.894.000,00.", atos.getFirst().ementa());
        assertEquals("2026-01-28", atos.get(1).data());

        // Página fora do padrão, ou com menos linhas que o total anunciado: a derivação falha, e a cópia anterior fica.
        Files.writeString(baixado, "<html><body>Manutenção</body></html>");
        assertThrows(IOException.class, () -> ExecutivoPr.recortar(baixado, destino));
        Files.writeString(baixado, PAGINA.replace("4 registro(s)", "5 registro(s)"));
        assertThrows(IOException.class, () -> ExecutivoPr.recortar(baixado, destino));
        assertEquals(2, ExecutivoPr.decretos(Texto.lerArquivo(destino), null).size());

        // O mês ainda sem decreto é uma lista vazia.
        Files.writeString(baixado, "<script>var auxiliar = document.getElementById(globalAjaxDivName);</script>");
        ExecutivoPr.recortar(baixado, destino);
        assertEquals(0, ExecutivoPr.decretos(Texto.lerArquivo(destino), null).size());
    }

    @Test
    void sumulaDePessoalFicaDeForaMesmoComComecoDeAtoGeral() {
        assertTrue(ExecutivoPr.entra("Abre um Crédito Suplementar ao Orçamento Geral do Estado."));
        assertTrue(ExecutivoPr.entra("Promove alterações no Decreto nº 9.885."));
        assertTrue(ExecutivoPr.entra("Transforma cargos de provimento em comissão no âmbito do Poder Executivo Estadual."));
        assertTrue(ExecutivoPr.entra("Decreta luto oficial em todo o território do Estado."));

        assertFalse(ExecutivoPr.entra("Exoneração, a pedido, de PESSOA EXEMPLO."));
        assertFalse(ExecutivoPr.entra("Cumprimento de decisão judicial para promoção de Oficial."));
        assertFalse(ExecutivoPr.entra("Torna sem efeito a nomeação de PESSOA EXEMPLO."));
        assertFalse(ExecutivoPr.entra("Promove, por antiguidade, PESSOA EXEMPLO, Procuradora Classe I."));
        assertFalse(ExecutivoPr.entra("Declara a perda do cargo público do servidor PESSOA EXEMPLO."));
        assertFalse(ExecutivoPr.entra("Transforma cargos de provimento em comissão e nomeia PESSOA EXEMPLO."));
        assertFalse(ExecutivoPr.entra("Suspende a transferência para a reserva remunerada do Coronel PESSOA EXEMPLO."));
        assertFalse(ExecutivoPr.entra("Fica anulada a Portaria nº 403, na parte que concedeu a Progressão ao servidor PESSOA EXEMPLO."));
        assertFalse(ExecutivoPr.entra(null));
    }
}
