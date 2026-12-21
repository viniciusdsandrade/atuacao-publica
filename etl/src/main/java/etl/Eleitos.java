package etl;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import etl.Publicador.Perfil;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Eleitos de uma eleição geral (ADR-0145): cargo, UF e partido da candidatura, data da posse e o cargo que a pessoa exerce
 * hoje. O vínculo anota cada um ao ligar a candidatura ao perfil, e a publicação grava só quem tem perfil publicado.
 */
final class Eleitos {

    /** Antes de 2026, o site só tem quem exerceu mandato, e a lista sairia incompleta. */
    private static final int PRIMEIRA_ELEICAO = 2026;
    /** Cargos com data de posse conhecida pelo projeto. Suplente de senador não é eleito para exercer o cargo. */
    private static final List<String> CARGOS = List.of("presidente", "vice_presidente", "governador", "vice_governador", "senador",
            "deputado_federal", "deputado_estadual", "deputado_distrital");
    private static final String CABECALHO_CSV = "politico_id,nome,cargo,uf,partido,resultado,posse,cargo_hoje,ente_hoje,uf_hoje";

    private record Eleito(Perfil perfil, String cargo, JsonNode candidatura, LocalDate posse) {
    }

    private record Disputa(int eleicao, String cargo, String uf) {
    }

    private final Map<Integer, List<Eleito>> porEleicao = new TreeMap<>();
    private final Map<Integer, List<ObjectNode>> semResultado = new HashMap<>();

    /** Eleição geral. A municipal só cobre quatro municípios. */
    private static boolean coberta(int eleicao) {
        return eleicao >= PRIMEIRA_ELEICAO && eleicao % 4 == 2;
    }

    void anotar(Perfil perfil, JsonNode candidatura, int eleicao, String cargo, LocalDate posse) {
        if (coberta(eleicao)) {
            porEleicao.computeIfAbsent(eleicao, k -> new ArrayList<>()).add(new Eleito(perfil, cargo, candidatura, posse));
        }
    }

    /** Cargo e UF com candidatura e nenhum eleito: a fonte ainda não publicou o resultado, e a página precisa dizer isso. */
    void conferirResultados(List<JsonNode> candidaturas) {
        Map<Disputa, Integer> total = new HashMap<>();
        Map<Disputa, Integer> eleitos = new HashMap<>();
        for (JsonNode c : candidaturas) {
            String cargo = Vinculo.cargoDaCandidatura(c);
            int eleicao = c.get("ano").asInt();
            if (coberta(eleicao) && CARGOS.contains(cargo)) {
                Disputa disputa = new Disputa(eleicao, cargo, Json.texto(c, "uf"));
                total.merge(disputa, 1, Integer::sum);
                eleitos.merge(disputa, c.get("eleito").asBoolean() ? 1 : 0, Integer::sum);
            }
        }
        total.keySet().stream().filter(d -> eleitos.get(d) == 0)
                .sorted(Comparator.comparing((Disputa d) -> CARGOS.indexOf(d.cargo())).thenComparing(Disputa::uf))
                .forEach(d -> semResultado.computeIfAbsent(d.eleicao(), k -> new ArrayList<>()).add(Json.SAIDA.createObjectNode()
                        .put("cargo", d.cargo()).put("uf", ufOuNulo(d.uf())).put("candidaturas", total.get(d))));
    }

    /** Grava um JSON e um CSV por eleição, e devolve as listas rejeitadas. O nome e o cargo de hoje são os do índice publicado. */
    List<Meta.Rejeitado> gravar(Contexto ctx, Path pasta, ArrayNode indice) {
        List<Meta.Rejeitado> rejeitados = new ArrayList<>();
        Map<String, JsonNode> publicados = new HashMap<>();
        indice.forEach(p -> publicados.put(Json.texto(p, "id"), p));
        for (var eleicao : porEleicao.entrySet()) {
            List<Eleito> eleitos = new ArrayList<>(eleicao.getValue());
            eleitos.removeIf(e -> !publicados.containsKey(e.perfil().id));
            if (eleitos.isEmpty()) {
                continue;
            }
            eleitos.sort(Comparator.comparing((Eleito e) -> Texto.normalizarNome(e.perfil().nome)).thenComparing(e -> e.perfil().id));
            JsonNode fonte = eleitos.getFirst().candidatura().path("registro");
            ObjectNode doc = Json.SAIDA.createObjectNode().put("eleicao", eleicao.getKey()).put("total", eleitos.size())
                    .put("fonte_id", Json.texto(fonte, "fonte_id")).put("url_origem", Json.texto(fonte, "url_origem"))
                    .put("capturado_em", Json.texto(fonte, "capturado_em")).put("gerado_em", ctx.agora().toString());
            ArrayNode pendentes = doc.putArray("sem_resultado");
            semResultado.getOrDefault(eleicao.getKey(), List.of()).forEach(pendentes::add);
            ArrayNode lista = doc.putArray("eleitos");
            List<String> csv = new ArrayList<>(List.of(CABECALHO_CSV));
            for (Eleito e : eleitos) {
                ObjectNode linha = linha(e, publicados.get(e.perfil().id));
                lista.add(linha);
                csv.add(csv(linha));
            }
            List<String> erros = ctx.validador().validar("eleitos", doc);
            if (!erros.isEmpty()) {
                rejeitados.add(new Meta.Rejeitado("eleitos/" + eleicao.getKey() + ".json",
                        "schema: " + String.join("; ", erros.subList(0, Math.min(3, erros.size())))));
                continue;
            }
            Json.gravar(pasta.resolve(eleicao.getKey() + ".json"), doc);
            try {
                Files.writeString(pasta.resolve(eleicao.getKey() + ".csv"), String.join("\n", csv) + "\n");
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            System.out.println("publish: " + eleitos.size() + " eleitos em " + eleicao.getKey() + "; disputas sem resultado na fonte: "
                    + pendentes.size());
        }
        return rejeitados;
    }

    private static ObjectNode linha(Eleito e, JsonNode publicado) {
        ObjectNode linha = Json.SAIDA.createObjectNode().put("politico_id", e.perfil().id).put("nome", Json.texto(publicado, "nome"))
                .put("cargo", e.cargo()).put("uf", ufOuNulo(Json.texto(e.candidatura(), "uf")))
                .put("partido", Json.texto(e.candidatura(), "partido"))
                .put("resultado", Json.texto(e.candidatura().path("registro"), "resultado")).put("posse", e.posse().toString());
        if (!publicado.get("em_exercicio").asBoolean()) {
            return linha.putNull("hoje");
        }
        return linha.set("hoje", Json.SAIDA.createObjectNode().<ObjectNode>set("cargo", publicado.get("cargo"))
                .<ObjectNode>set("ente", publicado.get("ente")).set("uf", publicado.get("uf")));
    }

    private static String csv(JsonNode linha) {
        List<String> valores = new ArrayList<>();
        for (String campo : List.of("politico_id", "nome", "cargo", "uf", "partido", "resultado", "posse")) {
            valores.add(Publicador.escaparCsv(Json.texto(linha, campo)));
        }
        for (String campo : List.of("cargo", "ente", "uf")) {
            valores.add(Publicador.escaparCsv(Json.texto(linha.path("hoje"), campo)));
        }
        return String.join(",", valores);
    }

    /** A chapa presidencial não tem UF: o TSE escreve BR. */
    private static String ufOuNulo(String uf) {
        return "BR".equals(uf) ? null : uf;
    }
}
