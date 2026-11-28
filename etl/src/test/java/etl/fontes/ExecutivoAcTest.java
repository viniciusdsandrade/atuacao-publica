package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo do Acre no LEGIS (ADR-0101). Fixture minimizada da página de 2026-11-28. */
class ExecutivoAcTest {

    private static final String PAGINA = """
            <table><tbody id="tbody_ordinarias"><tr class="visaoQuadrosTr"><td><a href="https://legis.ac.gov.br/detalhar/9001">
            Lei nº 4.500, de 10/11/2026 </a></td><td>Lei que não é decreto.</td></tr></tbody></table>
            <table class="table table-laws"><thead><tr><th>Nº do Decreto</th><th>Ementa</th></tr></thead>
            <tbody id="tbody_decretos">
            <tr class="visaoQuadrosTr"> <td> <a href="https://legis.ac.gov.br/detalhar/6908"> Decreto nº 11.975, de 05/11/2026 </a>
            <small>Publicado no DOE de 09/11/2026</small> </td> <td> Altera o Decreto nº 7.793, de 20 de janeiro de 2021, que regulamenta
            a Lei nº 3.673, de 31 de dezembro de 2020, para dispor sobre prazos. </td> </tr>
            <tr class="visaoQuadrosTr"> <td> <a href="https://legis.ac.gov.br/detalhar/6895"> Decreto nº 04, de 20/08/2026 </a>
            <small>Publicado no DOE de 27/08/2026</small> </td> <td> Altera o Decreto Conjunto nº 02. Contato: (68) 3215-0000. </td> </tr>
            <tr class="visaoQuadrosTr"> <td> <a href="https://legis.ac.gov.br/detalhar/5075"> Decreto nº 10.986, de 01/02/2022 </a>
            <small>Publicado no DOE de 02/02/2022</small> </td> <td>  </td> </tr>
            <tr class="visaoQuadrosTr"> <td> <a href="https://legis.ac.gov.br/detalhar/4000"> Ato sem o título de decreto </a> </td> <td> x </td> </tr>
            </tbody></table>
            """;

    @Test
    void decretoDaTabelaComNumeroDataEEmenta() {
        List<Ato> atos = ExecutivoAc.decretos(PAGINA, null);

        // A lei de outra tabela e a linha fora do padrão ficam de fora.
        assertEquals(3, atos.size());
        Ato a = atos.getFirst();
        assertEquals("ac-legis-6908", a.idFonte());
        assertEquals("11975", a.numero());
        assertEquals("2026-11-05", a.data());
        assertEquals("Decreto nº 11.975", a.nome());
        assertEquals("Altera o Decreto nº 7.793, de 20 de janeiro de 2021, que regulamenta a Lei nº 3.673, de 31 de dezembro de 2020, "
                + "para dispor sobre prazos.", a.ementa());
        // O decreto conjunto tem numeração própria: o identificador é o da norma no portal. O telefone sai da ementa.
        assertEquals("ac-legis-6895", atos.get(1).idFonte());
        assertEquals("Decreto nº 04", atos.get(1).nome());
        assertFalse(atos.get(1).ementa().contains("3215"));
        // Sem ementa, null.
        assertEquals(null, atos.get(2).ementa());
    }

    @Test
    void recorteGuardaSoATabelaEFalhaSemEla(@TempDir Path tmp) throws IOException {
        Path baixado = tmp.resolve("principal.html");
        Files.writeString(baixado, PAGINA);
        Path destino = tmp.resolve("decretos.html.gz");

        ExecutivoAc.recortar(baixado, destino);

        String guardado = Texto.lerArquivo(destino);
        assertFalse(guardado.contains("Lei nº 4.500"));
        assertEquals(3, ExecutivoAc.decretos(guardado, null).size());

        // Página sem a tabela de decretos: falha, e o recorte anterior fica.
        Files.writeString(baixado, "<html><body>Manutenção</body></html>");
        assertThrows(IOException.class, () -> ExecutivoAc.recortar(baixado, destino));
        assertEquals(3, ExecutivoAc.decretos(Texto.lerArquivo(destino), null).size());
    }
}
