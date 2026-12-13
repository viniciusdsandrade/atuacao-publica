package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Meta;
import tools.jackson.databind.JsonNode;

/**
 * Legislatura que a casa em SAPL publicou depois da coberta pelo adaptador (ADR-0132). Vai para o cursor da fonte, e o
 * alerta abre issue quando ela tiver mandatos. O adaptador segue na legislatura do código até alguém apontar a nova
 * (ADR-0071).
 */
final class SaplLegislatura {

    private static final String JSON = "application/json";

    private SaplLegislatura() {
    }

    static void conferir(Contexto ctx, Coleta coleta, String api, LocalDate fimDaCoberta) throws IOException, InterruptedException {
        Coleta.Arquivo arq = coleta.obterOpcional(api + "/parlamentares/legislatura/?page_size=100&format=json",
                "legislaturas.json", JSON, Politica.SEMPRE);
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return;
        }
        Meta.LegislaturaNova nova = seguinte(Json.ler(Coleta.caminho(ctx, arq)), fimDaCoberta);
        if (nova == null) {
            return;
        }
        Coleta.Arquivo arqMandatos = coleta.obterOpcional(
                api + "/parlamentares/mandato/?legislatura=" + nova.id() + "&page_size=1&format=json",
                "legislatura-nova/mandatos.json", JSON, Politica.SEMPRE);
        Integer mandatos = arqMandatos == null || !Files.exists(Coleta.caminho(ctx, arqMandatos)) ? null
                : total(Json.ler(Coleta.caminho(ctx, arqMandatos)));
        coleta.legislaturaNova(new Meta.LegislaturaNova(nova.numero(), nova.id(), nova.inicio(), nova.fim(), mandatos));
    }

    /** A primeira legislatura que começa depois do fim da coberta. Nula se a fonte ainda não publicou nenhuma. */
    static Meta.LegislaturaNova seguinte(JsonNode lista, LocalDate fimDaCoberta) {
        Meta.LegislaturaNova primeira = null;
        for (JsonNode l : Json.lista(lista.path("results"))) {
            Integer id = Json.inteiro(l, "id");
            Integer numero = Json.inteiro(l, "numero");
            LocalDate inicio = data(Json.texto(l, "data_inicio"));
            if (id == null || numero == null || inicio == null || !inicio.isAfter(fimDaCoberta)) {
                continue;
            }
            if (primeira == null || inicio.isBefore(primeira.inicio())) {
                primeira = new Meta.LegislaturaNova(numero, id, inicio, data(Json.texto(l, "data_fim")), null);
            }
        }
        return primeira;
    }

    /** Total da consulta paginada; sem a paginação, os itens da página. */
    static Integer total(JsonNode resposta) {
        Integer total = Json.inteiro(resposta.path("pagination"), "total_entries");
        return total != null ? total : Json.lista(resposta.path("results")).size();
    }

    private static LocalDate data(String texto) {
        try {
            return texto == null ? null : LocalDate.parse(texto);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
