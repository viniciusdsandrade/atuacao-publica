package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Meta;
import tools.jackson.databind.JsonNode;

/**
 * Legislaturas das casas em SAPL. O adaptador cobre a legislatura do código e, a partir do início, a seguinte que a fonte
 * publicou, com o id, o número e as datas dela (ADR-0134). A legislatura publicada e ainda não coberta vai para o cursor da
 * fonte, e o alerta abre issue quando ela tiver mandatos (ADR-0132).
 */
final class SaplLegislatura {

    static final String ARQUIVO = "legislaturas.json";
    private static final String JSON = "application/json";

    /**
     * Legislatura coberta. Os mandatos da do código ficam em mandatos.json, como antes; os da seguinte, num arquivo próprio. A
     * descrição da do código é a que o adaptador já publicava.
     */
    record Coberta(int numero, int id, LocalDate inicio, LocalDate fim, String arquivoMandatos, String descricao) {

        /** A eleição é a do ano anterior ao início: 2022 para a legislatura de 2023, 2026 para a de 2027. */
        int eleicao() {
            return inicio.getYear() - 1;
        }

        String urlMandatos(String api) {
            return api + "/parlamentares/mandato/?legislatura=" + id;
        }
    }

    private SaplLegislatura() {
    }

    static Coberta doCodigo(int numero, int id, LocalDate inicio, LocalDate fim, String descricao) {
        return new Coberta(numero, id, inicio, fim, "mandatos.json", descricao);
    }

    /**
     * Baixa a lista de legislaturas, grava no cursor a que ainda não é coberta e devolve as cobertas. A seguinte entra no dia
     * do início dela.
     */
    static List<Coberta> cobrir(Contexto ctx, Coleta coleta, String fonte, String api, Coberta doCodigo)
            throws IOException, InterruptedException {
        coleta.obterOpcional(api + "/parlamentares/legislatura/?page_size=100&format=json", ARQUIVO, JSON, Politica.SEMPRE);
        List<Coberta> cobertas = cobertas(ctx, fonte, doCodigo);
        conferir(ctx, coleta, api, cobertas.getLast().fim());
        return cobertas;
    }

    /** As legislaturas cobertas, pela lista em cache. Sem a lista, só a do código. */
    static List<Coberta> cobertas(Contexto ctx, String fonte, Coberta doCodigo) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, fonte, ARQUIVO);
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return List.of(doCodigo);
        }
        return cobertas(Json.ler(Coleta.caminho(ctx, arq)), doCodigo, ctx.hoje());
    }

    static List<Coberta> cobertas(JsonNode lista, Coberta doCodigo, LocalDate hoje) {
        List<Coberta> cobertas = new ArrayList<>(List.of(doCodigo));
        Meta.LegislaturaNova seguinte = seguinte(lista, doCodigo.fim());
        if (seguinte != null && seguinte.fim() != null && !hoje.isBefore(seguinte.inicio())) {
            cobertas.add(new Coberta(seguinte.numero(), seguinte.id(), seguinte.inicio(), seguinte.fim(),
                    "mandatos/" + seguinte.id() + ".json", "Deputado Estadual na " + seguinte.numero() + "ª Legislatura ("
                    + seguinte.inicio().getYear() + " a " + seguinte.fim().getYear() + ")"));
        }
        return List.copyOf(cobertas);
    }

    /** Anos das matérias e das sessões: do início da primeira coberta ao fim da última, até o ano corrente. */
    static List<Integer> anos(List<Coberta> cobertas, LocalDate hoje) {
        return SaplMateria.anosLegislatura(cobertas.getFirst().inicio(), cobertas.getLast().fim(), hoje);
    }

    /** Mesa de uma legislatura coberta depois da do código, pelo texto da fonte: "21ª" ou um ano dela. */
    static boolean mesaDaSeguinte(String texto, List<Coberta> cobertas) {
        if (texto == null) {
            return false;
        }
        for (Coberta c : cobertas.subList(1, cobertas.size())) {
            if (texto.contains(c.numero() + "ª")) {
                return true;
            }
            for (int ano = c.inicio().getYear(); ano <= c.fim().getYear(); ano++) {
                if (ano > cobertas.getFirst().fim().getYear() && texto.contains(String.valueOf(ano))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void conferir(Contexto ctx, Coleta coleta, String api, LocalDate fimDaCoberta) throws IOException, InterruptedException {
        Coleta.Arquivo arq = Coleta.metadados(ctx, coleta.fonte(), ARQUIVO);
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
