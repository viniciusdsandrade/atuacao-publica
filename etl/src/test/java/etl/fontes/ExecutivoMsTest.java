package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import etl.fontes.ExecutivoMs.Ano;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo de Mato Grosso do Sul na base de legislação do Governo (ADR-0095). Fixture minimizada da visão de 2026-11-28. */
class ExecutivoMsTest {

    private static final String ANOS = """
            <?xml version="1.0" encoding="UTF-8"?>
            <viewentries toplevelentries="48">
            <viewentry position="1" noteid="8000040C" children="92" descendants="92" siblings="48">
            <entrydata columnnumber="0" name="wano" category="true">
            <number>2026</number></entrydata>
            <entrydata columnnumber="2" name="wnumero">
            <text></text></entrydata>
            <entrydata columnnumber="4" name="wtotal">
            <number>92</number></entrydata>
            </viewentry>
            <viewentry position="5" noteid="800003D4" children="230" descendants="230" siblings="48">
            <entrydata columnnumber="0" name="wano" category="true">
            <number>2022</number></entrydata>
            <entrydata columnnumber="4" name="wtotal">
            <number>230</number></entrydata>
            </viewentry>
            <viewentry position="49" noteid="80000001" siblings="48">
            <entrydata columnnumber="4" name="wtotal">
            <number>11854</number></entrydata>
            </viewentry>
            </viewentries>
            """;

    private static final String NUMERADOS = """
            <?xml version="1.0" encoding="UTF-8"?>
            <viewentries toplevelentries="48">
            <viewentry position="5" noteid="800003D4" children="230" descendants="230" siblings="48">
            <entrydata columnnumber="0" name="wano" category="true">
            <number>2022</number></entrydata>
            </viewentry>
            <viewentry position="5.1" unid="B8EB06C319462B3D04258928006E32D1" noteid="4D362" siblings="230">
            <entrydata columnnumber="1" name="wico1">
            <number>1</number></entrydata>
            <entrydata columnnumber="2" name="wnumero">
            <text>DECRETO  Nº 16.077, DE 29 DE DEZEMBRO DE 2022.</text></entrydata>
            <entrydata columnnumber="3" name="wementa">
            <text>Altera o Regimento Interno da &quot;Fundação&quot; &amp; dá outras providências.</text></entrydata>
            </viewentry>
            <viewentry position="5.2" unid="C7DC448F8AE74D1704258928006F2A1B" noteid="4D366" siblings="230">
            <entrydata columnnumber="2" name="wnumero">
            <text>DECRETO  Nº 16.077-A, DE 29 DE DEZEMBRO DE 2022.</text></entrydata>
            <entrydata columnnumber="3" name="wementa">
            <text>Dispõe sobre o fim do prazo para a cedência de servidores.</text></entrydata>
            </viewentry>
            <viewentry position="5.3" unid="4CE694B45EB3F20504258E8000417791" noteid="52152" siblings="230">
            <entrydata columnnumber="2" name="wnumero">
            <text>DECRETO  Nº 68, DE 1º DE MARÇO DE 2022.</text></entrydata>
            <entrydata columnnumber="3" name="wementa">
            <text>Declara de utilidade pública a área que menciona.</text></entrydata>
            </viewentry>
            <viewentry position="5.4" unid="AAAA06C319462B3D04258928006E32D1" noteid="4D370" siblings="230">
            <entrydata columnnumber="2" name="wnumero">
            <text>Republicação do anexo do decreto anterior</text></entrydata>
            </viewentry>
            </viewentries>
            """;

    private static final String DECRETOS_E = """
            <viewentries toplevelentries="24">
            <viewentry position="5.110" unid="C25BAC1C0805134F04258E800041BBA4" noteid="52100" siblings="177">
            <entrydata columnnumber="2" name="wnumero">
            <text>DECRETO &quot;E&quot;  Nº 68, DE 1º DE MARÇO DE 2022.</text></entrydata>
            <entrydata columnnumber="3" name="wementa">
            <text>Declara de utilidade pública a área que menciona.</text></entrydata>
            </viewentry>
            </viewentries>
            """;

    @Test
    void decretoComNumeroDataDoTituloEEmenta() {
        List<Ato> atos = ExecutivoMs.decretos(NUMERADOS, ExecutivoMs.NUMERADOS, null);

        // A linha do ano e o título fora do padrão ficam de fora.
        assertEquals(3, atos.size());
        Ato a = atos.getFirst();
        assertEquals("ms-dec-16077", a.idFonte());
        assertEquals("16077", a.numero());
        assertEquals("2022-12-29", a.data());
        assertEquals("Decreto nº 16.077", a.nome());
        assertEquals("Altera o Regimento Interno da \"Fundação\" & dá outras providências.", a.ementa());
        // O número com letra é outro decreto.
        assertEquals("ms-dec-16077-a", atos.get(1).idFonte());
        assertEquals("Decreto nº 16.077-A", atos.get(1).nome());
        assertEquals("2022-03-01", atos.get(2).data());
    }

    @Test
    void decretoENumeradoPorAnoLevaOAnoNoIdentificador() {
        Ato a = ExecutivoMs.decretos(DECRETOS_E, ExecutivoMs.DECRETOS_E, null).getFirst();

        assertEquals("ms-dece-2022-68", a.idFonte());
        assertEquals("Decreto \"E\" nº 68", a.nome());
        assertEquals("2022-03-01", a.data());
    }

    @Test
    void decretoELancadoNasDuasVisoesFicaUmaVez() {
        List<Ato> atos = new ArrayList<>(ExecutivoMs.decretos(NUMERADOS, ExecutivoMs.NUMERADOS, null));
        atos.addAll(ExecutivoMs.decretos(DECRETOS_E, ExecutivoMs.DECRETOS_E, null));

        List<String> ids = ExecutivoMs.semRepetidoEntreSeries(atos).stream().map(Ato::idFonte).toList();

        assertEquals(List.of("ms-dec-16077", "ms-dec-16077-a", "ms-dece-2022-68"), ids);
    }

    @Test
    void anosDaVisaoComPosicaoETotal() {
        List<Ano> anos = ExecutivoMs.anos(ANOS);

        // A linha de total, sem ano, fica de fora.
        assertEquals(List.of(new Ano(2026, "1", 92), new Ano(2022, "5", 230)), anos);
        assertEquals("https://aacpdappls.net.ms.gov.br/appls/legislacao/secoge/govato.nsf/Decreto?ReadViewEntries&Start=5&Expand=5&Count=231",
                ExecutivoMs.url(ExecutivoMs.NUMERADOS, anos.get(1)));
    }
}
