package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import etl.Contexto;
import etl.Json;
import etl.Registros.Mandato;
import tools.jackson.databind.JsonNode;

/**
 * Legislatura que vem depois da fixada no adaptador, nas casas fora do SAPL (ADR-0166). As datas são as da posse na
 * constituição do estado ou na Lei Orgânica do DF, de contrib/mandatos.yaml (ADR-0070). O número é o seguinte ao da coberta.
 */
public record LegislaturaSeguinte(int numero, int eleicao, LocalDate inicio, LocalDate fim) {

    /** Mínimo de estreantes na lista para reconhecer a legislatura nova: 15% dela, e nunca menos de três pessoas. */
    private static final int ESTREANTES_POR_CEM = 15;
    private static final int MINIMO_DE_ESTREANTES = 3;

    /** A primeira posse da UF depois do início da legislatura coberta. Nula sem regra para a UF. */
    static LegislaturaSeguinte da(Contexto ctx, String uf, int numeroDaCoberta, LocalDate fimDaCoberta) {
        Path arquivo = ctx.contrib() == null ? null : ctx.contrib().resolve("mandatos.yaml");
        if (arquivo == null || !Files.exists(arquivo)) {
            return null;
        }
        LegislaturaSeguinte seguinte = null;
        for (JsonNode regra : Json.lerYaml(arquivo)) {
            String cargo = Json.texto(regra, "cargo");
            if (!"deputado_estadual".equals(cargo) && !"deputado_distrital".equals(cargo) || !uf.equals(Json.texto(regra, "ente"))) {
                continue;
            }
            LocalDate inicio = LocalDate.parse(Json.texto(regra, "inicio"));
            // No Rio Grande do Sul, a posse é no último dia da legislatura coberta.
            if (inicio.isBefore(fimDaCoberta) || seguinte != null && !inicio.isBefore(seguinte.inicio())) {
                continue;
            }
            // Na regra, o fim é o dia da posse seguinte. No mandato da casa, é o último dia.
            seguinte = new LegislaturaSeguinte(numeroDaCoberta + 1, regra.path("eleicao").asInt(), inicio,
                    LocalDate.parse(Json.texto(regra, "fim")).minusDays(1));
        }
        return seguinte;
    }

    boolean comecou(LocalDate hoje) {
        return !hoje.isBefore(inicio);
    }

    /** Em todas as UFs, ao menos um quarto dos eleitos em 2026 não estava na casa. Um suplente ou outro não muda a legislatura. */
    static boolean reconhecida(int naLista, int estreantes) {
        return estreantes >= MINIMO_DE_ESTREANTES && estreantes * 100 >= naLista * ESTREANTES_POR_CEM;
    }

    /** O mandato desta legislatura, com o cargo e a fonte do mandato da coberta. */
    Mandato mandato(Mandato coberta) {
        String descricao = coberta.textoOficial() == null ? null
                : ("deputado_distrital".equals(coberta.cargo()) ? "Deputado Distrital" : "Deputado Estadual") + " na " + numero
                        + "ª Legislatura (" + inicio.getYear() + "–" + fim.getYear() + ")";
        return new Mandato(coberta.cargo(), coberta.esfera(), coberta.ente(), coberta.uf(), inicio, fim, coberta.situacao(),
                coberta.condicao(), numero, eleicao, descricao, coberta.prov());
    }

    /** O mandato da legislatura coberta, depois da virada. A condição que a lista nova dá é a da legislatura nova. */
    static Mandato encerrado(Mandato coberta) {
        return new Mandato(coberta.cargo(), coberta.esfera(), coberta.ente(), coberta.uf(), coberta.inicio(), coberta.fim(), "Encerrado",
                null, coberta.legislatura(), coberta.eleicao(), coberta.textoOficial(), coberta.prov());
    }

    List<Mandato> mandatos(Mandato coberta, boolean naCoberta) {
        return naCoberta ? List.of(encerrado(coberta), mandato(coberta)) : List.of(mandato(coberta));
    }
}
