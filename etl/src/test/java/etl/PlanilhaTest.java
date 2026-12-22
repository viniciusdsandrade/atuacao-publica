package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** XLSX mínimo montado em memória: texto compartilhado, texto na célula e número. */
class PlanilhaTest {

    @Test
    void leTextoCompartilhadoTextoNaCelulaENumero() throws IOException {
        String compartilhados = "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<si><t>DEPUTADOS</t></si><si><r><t>FULANA </t></r><r><t>DE TAL</t></r></si></sst>";
        String planilha = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + "<row r=\"1\"><c r=\"B1\" t=\"s\"><v>0</v></c></row>"
                + "<row r=\"2\"><c r=\"A2\"><v>1</v></c><c r=\"B2\" t=\"s\"><v>1</v></c><c r=\"C2\" t=\"inlineStr\"><is><t>PT</t></is></c>"
                + "<c r=\"D2\" t=\"s\"></c></row></sheetData></worksheet>";

        List<Map<String, String>> linhas = Planilha.linhas(xlsx(compartilhados, planilha));

        assertEquals(2, linhas.size());
        assertEquals("DEPUTADOS", linhas.get(0).get("B"));
        assertEquals("1", linhas.get(1).get("A"));
        assertEquals("FULANA DE TAL", linhas.get(1).get("B"));
        assertEquals("PT", linhas.get(1).get("C"));
        // Célula vazia não entra.
        assertFalse(linhas.get(1).containsKey("D"));
    }

    /** Planilha de terceiros: o DOCTYPE que manda ler um arquivo da máquina é recusado. */
    @Test
    void recusaEntidadeExterna(@TempDir Path pasta) throws IOException {
        Path fora = Files.writeString(pasta.resolve("fora.txt"), "CONTEUDO-DE-FORA");
        String compartilhados = "<?xml version=\"1.0\"?><!DOCTYPE sst [<!ENTITY fora SYSTEM \"" + fora.toUri() + "\">]>"
                + "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><si><t>&fora;</t></si></sst>";
        String planilha = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c></row></sheetData></worksheet>";

        assertThrows(IOException.class, () -> Planilha.linhas(xlsx(compartilhados, planilha)));
    }

    private static byte[] xlsx(String compartilhados, String planilha) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));
            zip.write(compartilhados.getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            zip.write(planilha.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }
}
