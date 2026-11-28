package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import etl.Json;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo do Distrito Federal no SINJ-DF (ADR-0099). Fixture minimizada da pesquisa de 2026-11-28. */
class ExecutivoDfTest {

    private static final String PAGINA = """
            {"aaData":[
              {"_index":"sinj_norma","_id":"134946","_source":{"ch_norma":"403895f5340b4a1daf49d14fa1a5367f","nr_norma":"49809",
                "dt_assinatura":"26/11/2026","ds_ementa":"Abre crédito suplementar no valor de R$ 100.000,00 (cem mil reais).",
                "nm_tipo_norma":"Decreto","nm_situacao":"Sem Revogação Expressa",
                "origens":[{"ch_orgao":"6b60","nm_orgao":" Gabinete da Governadora","sg_orgao":"GAG"}]}},
              {"_index":"sinj_norma","_id":"120001","_source":{"ch_norma":"aaaa1111bbbb2222cccc3333dddd4444","nr_norma":"46.991",
                "dt_assinatura":"19/03/2025","ds_ementa":"Dispõe sobre a alteração da estrutura administrativa. Contato: (61) 3333-4444.",
                "nm_tipo_norma":"Decreto","origens":[{"nm_orgao":"Gabinete do Governador","sg_orgao":"GAG"}]}},
              {"_index":"sinj_norma","_id":"110004","_source":{"ch_norma":"eeee5555ffff6666aaaa7777bbbb8888","nr_norma":"4",
                "dt_assinatura":"25/01/2023","ds_ementa":"Cria Grupos de Trabalho para revisar as normas e protocolos.",
                "nm_tipo_norma":"Decreto","origens":[{"nm_orgao":"Gabinete de Intervenção Federal na Secretaria de Estado da Segurança Pública","sg_orgao":"GIF-SSP"}]}},
              {"_index":"sinj_norma","_id":"110009","_source":{"ch_norma":"cccc9999dddd0000eeee1111ffff2222","nr_norma":"",
                "dt_assinatura":"20/01/2023","ds_ementa":"Torna sem efeito o decreto anterior.",
                "nm_tipo_norma":"Decreto","origens":[{"nm_orgao":"Gabinete do Governador","sg_orgao":"GAG"}]}}
            ],"sEcho":"1","offset":"0","iTotalRecords":"4","iTotalDisplayRecords":1686}
            """;

    @Test
    void decretoDoGabineteDoGovernadorComNumeroEDataDaAssinatura() {
        List<Ato> atos = ExecutivoDf.decretos(Json.FONTE.readTree(PAGINA), null);

        // O decreto do Gabinete de Intervenção Federal e o decreto sem número ficam de fora.
        assertEquals(2, atos.size());
        Ato a = atos.getFirst();
        assertEquals("df-dec-49809", a.idFonte());
        assertEquals("49809", a.numero());
        assertEquals("2026-11-26", a.data());
        assertEquals("Decreto nº 49.809", a.nome());
        assertEquals("Abre crédito suplementar no valor de R$ 100.000,00 (cem mil reais).", a.ementa());
        // O número com ponto é o mesmo número; o telefone sai da ementa.
        assertEquals("df-dec-46991", atos.get(1).idFonte());
        assertEquals("2025-03-19", atos.get(1).data());
        assertEquals("Dispõe sobre a alteração da estrutura administrativa. Contato: .", atos.get(1).ementa());
    }

    @Test
    void pesquisaPorTipoEAnoDeAssinaturaComQuinhentosPorPagina() {
        assertEquals("https://www.sinj.df.gov.br/sinj/ashx/Datatable/ResultadoDePesquisaNormaDatatable.ashx?tipo_pesquisa=norma"
                + "&ch_tipo_norma=27000000&nm_tipo_norma=Decreto&ano_assinatura=2026&iDisplayStart=1000&iDisplayLength=500&sEcho=1",
                ExecutivoDf.url(2026, 2));
    }
}
