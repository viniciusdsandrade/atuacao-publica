package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import etl.Json;
import etl.fontes.ExecutivoSp.Ato;

/** Decretos do Executivo de Sergipe no LegisOn (ADR-0109). Fixture minimizada da API de 2026-12-03; as linhas de pessoal são sintéticas. */
class ExecutivoSeTest {

    private static final String PAGINA = """
            {"success":true,"data":[
              {"id":34482,"summary":"Dispõe sobre transformação de cargos em comissão\\ndo Quadro de Pessoal. ","number":"1334",
                "actType":"Decreto Numerado","actDate":"2026-01-06T00:00:00","publicationDate":"2026-01-07T00:00:00","tags":[{"name":"Ato Original"}]},
              {"id":28737,"summary":"Dispõe sobre transformação de cargos. Contato: (79) 3179-1900.","number":"400-A",
                "actType":"Decreto Numerado","actDate":"2023-08-28T00:00:00","publicationDate":"2023-08-29T00:00:00"},
              {"id":1,"summary":"Convoca o 2º Sargento PM R/R Pessoa Exemplo, e outros, da Reserva Remunerada.","number":"548",
                "actType":"Decreto Numerado","actDate":"2024-01-05T00:00:00"},
              {"id":2,"summary":"Altera o art. 1º do Decreto nº 40.457, que convoca o Major PM R/R Pessoa Exemplo.","number":"549",
                "actType":"Decreto Numerado","actDate":"2024-01-05T00:00:00"},
              {"id":3,"summary":"Nomeia membro titular do Conselho Estadual de Educação.","number":"550",
                "actType":"Decreto Numerado","actDate":"2024-01-05T00:00:00"},
              {"id":4,"summary":"Convoca a 3ª Conferência Estadual de Cultura de Sergipe.","number":"551",
                "actType":"Decreto Numerado","actDate":"2024-01-08T00:00:00"},
              {"id":5,"summary":"Autoriza a doação de bens.","number":"9001","actType":"Lei Ordinária","actDate":"2024-01-08T00:00:00"},
              {"id":6,"summary":"Sem número.","number":"","actType":"Decreto Numerado","actDate":"2024-01-08T00:00:00"},
              {"id":28302,"summary":"Dispõe sobre remanejamento de cargos em comissão.","number":"29030","actType":"Decreto Numerado",
                "actDate":"2023-02-05T00:00:00"}
            ]}
            """;

    @Test
    void decretoNumeradoSemOsDePessoal() {
        List<Ato> atos = ExecutivoSe.decretos(Json.FONTE.readTree(PAGINA), null);

        // O nº 29.030 é de 2013, da série anterior, e está cadastrado como de 2023.
        assertEquals(List.of("se-legison-34482", "se-legison-28737", "se-legison-4"), atos.stream().map(Ato::idFonte).toList());
        Ato a = atos.getFirst();
        assertEquals("1334", a.numero());
        assertEquals("2026-01-06", a.data());
        assertEquals("Decreto nº 1.334", a.nome());
        assertEquals("Dispõe sobre transformação de cargos em comissão do Quadro de Pessoal.", a.ementa());
        // O sufixo do número fica; o telefone sai da ementa.
        assertEquals("Decreto nº 400-A", atos.get(1).nome());
        assertEquals("Dispõe sobre transformação de cargos. Contato: .", atos.get(1).ementa());
    }
}
