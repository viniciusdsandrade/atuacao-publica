package etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class XmlTest {

    @Test
    void leCamposDeTextoEDeixaForaOCampoComElementos() throws Exception {
        String xml = "<normas><norma><data>2026-11-24</data><ementa>Lei &amp; ordem, com \"aspas\"</ementa><complemento></complemento>"
                + "<idsTemas><idsTemas>12</idsTemas><idsTemas>31</idsTemas></idsTemas><numero> 166 </numero></norma>"
                + "<norma><numero>167</numero></norma></normas>";
        List<Map<String, String>> lidos = new ArrayList<>();

        Xml.paraCada(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "norma", lidos::add);

        assertEquals(2, lidos.size());
        assertEquals("Lei & ordem, com \"aspas\"", lidos.getFirst().get("ementa"));
        assertEquals("", lidos.getFirst().get("complemento"));
        assertEquals("166", lidos.getFirst().get("numero"));
        assertFalse(lidos.getFirst().containsKey("idsTemas"), "lista de elementos não é campo de texto");
        assertEquals(Map.of("numero", "167"), lidos.get(1));
    }

    /** XML de terceiros: o DOCTYPE que manda ler um arquivo da máquina é recusado, e o conteúdo do arquivo não entra. */
    @Test
    void recusaEntidadeExterna(@TempDir Path pasta) throws Exception {
        Path fora = Files.writeString(pasta.resolve("fora.txt"), "CONTEUDO-DE-FORA");
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE normas [<!ENTITY fora SYSTEM \"" + fora.toUri() + "\">]>"
                + "<normas><norma><ementa>&fora;</ementa></norma></normas>";
        List<Map<String, String>> lidos = new ArrayList<>();

        assertThrows(IOException.class, () -> Xml.paraCada(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "norma", lidos::add));
        assertEquals(List.of(), lidos);
    }

    @Test
    void registroComCampoDeMesmoNomeNaoEncerraAntes() throws Exception {
        // situacoes-normas.xml: o registro e um campo dele têm o mesmo nome.
        String xml = "<situacoesNormas><situacao><idSituacao>1</idSituacao><situacao>Sem revogação expressa</situacao></situacao></situacoesNormas>";
        List<Map<String, String>> lidos = new ArrayList<>();

        Xml.paraCada(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "situacao", lidos::add);

        assertEquals(List.of(Map.of("idSituacao", "1", "situacao", "Sem revogação expressa")), lidos);
    }

    @Test
    void recorteGuardaSoOQueORecorteDevolve(@TempDir Path pasta) throws Exception {
        Path origem = pasta.resolve("despesas.xml");
        Files.writeString(origem, "<despesas>"
                + "<despesa><ano>2021</ano><cpf>12345678901</cpf><fornecedor>ANTIGO</fornecedor></despesa>"
                + "<despesa><ano>2026</ano><cpf>12345678901</cpf><fornecedor>PAPELARIA A &amp; B &lt;MATRIZ&gt;</fornecedor></despesa>"
                + "</despesas>");
        Path destino = pasta.resolve("cache/despesas.xml.gz");

        int mantidos = Xml.recortar(origem, destino, "despesas", "despesa", d -> {
            if (!"2026".equals(d.get("ano"))) {
                return null;
            }
            Map<String, String> fica = new LinkedHashMap<>();
            fica.put("ano", d.get("ano"));
            fica.put("fornecedor", d.get("fornecedor"));
            fica.put("cnpj", null);
            return fica;
        });

        List<Map<String, String>> lidos = new ArrayList<>();
        Xml.paraCada(destino, "despesa", lidos::add);
        assertEquals(1, mantidos);
        assertEquals(List.of(Map.of("ano", "2026", "fornecedor", "PAPELARIA A & B <MATRIZ>")), lidos);
        assertFalse(Files.exists(pasta.resolve("cache/despesas.xml.gz.parcial")));
    }

    @Test
    void recorteSemRegistroNaoTrocaACopiaAnterior(@TempDir Path pasta) throws Exception {
        // A fonte trocou o nome dos elementos: nenhum registro é reconhecido.
        Path origem = pasta.resolve("despesas.xml");
        Files.writeString(origem, "<Despesas><Despesa><Ano>2026</Ano></Despesa></Despesas>");
        Path destino = pasta.resolve("despesas.xml.gz");
        Files.writeString(destino, "cópia anterior");

        assertThrows(java.io.IOException.class, () -> Xml.recortar(origem, destino, "despesas", "despesa", d -> d));

        assertEquals("cópia anterior", Files.readString(destino));
        assertFalse(Files.exists(pasta.resolve("despesas.xml.gz.parcial")));
    }
}
