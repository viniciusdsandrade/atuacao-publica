package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;

class ExecutivoSpTest {

    @Test
    void atoDoPortalSoDoExecutivoEDe2022EmDiante(@TempDir Path tempDir) throws Exception {
        Path arquivo = tempDir.resolve("normas.xml");
        String decreto = "<norma><data>2026-11-24</data><ementa>Dispõe sobre o expediente 123.456.789-01</ementa>"
                + "<idNorma>213140</idNorma><idsTemas><idsTemas>12</idsTemas></idsTemas><numero>70999</numero><idTipo>3</idTipo>"
                + "<promulg>E</promulg><urlFicha>https://www.al.sp.gov.br/norma/213140</urlFicha></norma>";
        // O arquivo anterior repetia a mesma norma em registros iguais.
        Files.writeString(arquivo, "<normas>" + decreto + decreto
                + "<norma><data>2026-11-24</data><ementa>Ato do Presidente</ementa><idNorma>213138</idNorma><numero>166</numero>"
                + "<idTipo>22</idTipo><promulg>L</promulg></norma>"
                + "<norma><data>2026-03-10</data><ementa>Lei promulgada pela Assembleia</ementa><idNorma>212000</idNorma>"
                + "<numero>18300</numero><idTipo>9</idTipo><promulg>L</promulg></norma>"
                + "<norma><data>2021-12-30</data><ementa>Decreto antigo</ementa><idNorma>200000</idNorma><numero>66000</numero>"
                + "<idTipo>3</idTipo><promulg>E</promulg></norma>"
                + "<norma><data>2025-07-01</data><ementa>Institui programa</ementa><idNorma>211900</idNorma><numero>1410</numero>"
                + "<idTipo>2</idTipo><promulg>E</promulg><urlFicha>https://www.al.sp.gov.br/norma/211900</urlFicha></norma>"
                + "</normas>");
        Coleta.Arquivo arq = new Coleta.Arquivo(ExecutivoSp.URL_NORMAS, "normas.xml", "hash", 100, Instant.now());

        List<ExecutivoSp.Ato> atos = ExecutivoSp.atosDoPortal(arquivo, arq);

        assertEquals(2, atos.size(), "norma repetida entra uma vez; a da Assembleia e a anterior a 2022 ficam fora");
        ExecutivoSp.Ato dec = atos.getFirst();
        assertEquals("sp-dec-70999", dec.idFonte());
        assertEquals("Decreto nº 70999", dec.nome());
        assertEquals("2026-11-24", dec.data());
        assertEquals("Dispõe sobre o expediente", dec.ementa());
        assertEquals("https://www.al.sp.gov.br/norma/213140", dec.prov().urlOrigem());
        assertEquals("sp-lcp-1410", atos.get(1).idFonte());
        assertEquals("Lei Complementar nº 1410", atos.get(1).nome());
    }
}
