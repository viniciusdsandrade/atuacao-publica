package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;

import org.junit.jupiter.api.Test;

class MateriaDaVotacaoTest {

    private final MateriaDaVotacao materias = new MateriaDaVotacao(Map.of("900", "MPV 9/2019", "300", "PL 3/2020"));

    @Test
    void aMateriaEOAlvoDosObjetosENaoOPrimeiroDeles() {
        materias.objeto("100-7", "11", "REQ 560/2019 => PEC 6/2019");
        materias.objeto("100-7", "12", "EMP 1/2019 => PEC 6/2019");
        materias.objeto("100-7", "13", "PRL 1 => PL 77/2001");

        assertEquals("PEC 6/2019", materias.de("100-7"), "a emenda de matéria apensada é minoria");
    }

    @Test
    void requerimentoVotadoPorSiMantemOTituloDaFonte() {
        materias.objeto("200-10", "200", "REQ 482/2019 => PDL 3/2019");
        materias.objeto("200-10", "21", "EMP 1/2019 => PDL 3/2019");

        assertEquals("REQ 482/2019 => PDL 3/2019", materias.de("200-10"));
    }

    @Test
    void semObjetoValeOArquivoDeProposicoes() {
        assertEquals("MPV 9/2019", materias.de("900-37"));
        assertNull(materias.de("901-1"), "matéria anterior aos arquivos coletados");
    }

    @Test
    void semMaioriaNaoEscolhe() {
        materias.objeto("400-1", "41", "REQ 1/2021 => PL 3763/2021 (Nº Anterior: PL 4353/2008)");
        materias.objeto("400-1", "42", "REQ 2/2021 => PL 5851/2005");
        assertNull(materias.de("400-1"));

        materias.objeto("300-1", "31", "REQ 1/2021 => PL 3/2020");
        materias.objeto("300-1", "32", "REQ 2/2021 => PL 4/2020");
        assertEquals("PL 3/2020", materias.de("300-1"), "o id da matéria desempata quando o arquivo a tem");
    }
}
