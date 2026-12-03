package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Meta;
import etl.Registros.Evento;
import etl.Registros.FonteUsada;
import etl.Registros.Prov;
import etl.Texto;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/**
 * Presença nas sessões plenárias da ALESP (ADR-0111), pela lista de cada deputado e mês na API do processo legislativo.
 * A lista traz todas as sessões do mês, com a situação do deputado em cada uma. O cache guarda só as sessões com presença
 * ou ausência: a licença, que dá o motivo do afastamento, sai na coleta.
 */
final class AlespPresenca {

    static final String FONTE = "alesp-plenario-presenca";

    /**
     * Situação na lista, normalizada, e a presença no schema. As demais ficam de fora: licença, afastamento para outro
     * cargo, missão ou trabalho da Casa fora do plenário, e a sessão não deliberativa, em que a lista não registra ninguém.
     */
    static final Map<String, String> PRESENCAS = Map.of("PRESENTE", "registrada", "JUSTIFICADA", "ausencia_justificada",
            "NAO JUSTIFICADA", "falta", "AUSENCIA EM SESSAO EXTRAORDINARIA", "ausencia");

    /** A lista do mês aparece com semanas de atraso: os meses mais recentes renovam uma vez por semana. */
    static final int MESES_ABERTOS = 3;

    private static final Pattern DATA = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})$");
    private static final Pattern ORDINAL = Pattern.compile("^\\d+[ªº]\\s+");

    private AlespPresenca() {
    }

    /**
     * Listas dos deputados em paralelo, do mês mais novo para o mais antigo: se o orçamento acabar, falta o mais antigo, e a
     * fonte sai parcial até a execução que o coletar.
     */
    static void fetch(Contexto ctx, Coleta coleta, Map<String, List<YearMonth>> mesesPorMatricula) throws InterruptedException {
        YearMonth primeiroAberto = YearMonth.from(ctx.hoje()).minusMonths(MESES_ABERTOS - 1);
        List<String> matriculas = new ArrayList<>(mesesPorMatricula.keySet());
        for (String falha : Camara.paraCadaDeputado(matriculas, matricula -> {
            for (YearMonth mes : mesesPorMatricula.get(matricula).reversed()) {
                coleta.obterDerivado(url(matricula, mes), caminho(matricula, mes), "application/json",
                        mes.isBefore(primeiroAberto) ? Politica.SE_AUSENTE : Politica.SEMANAL, AlespPresenca::derivar);
            }
        })) {
            System.err.println("alesp: falha na presença de " + falha);
        }
    }

    /** Grava só as sessões com presença ou ausência. A resposta que não é uma lista falha, e a cópia anterior fica. */
    static void derivar(Path baixado, Path destino) throws IOException {
        JsonNode lista = Json.ler(baixado);
        if (!lista.isArray()) {
            throw new IOException("lista de presença da ALESP fora do padrão");
        }
        ArrayNode guardadas = Json.SAIDA.createArrayNode();
        for (JsonNode sessao : lista) {
            if (presenca(Json.texto(sessao, "situacao")) != null) {
                guardadas.add(sessao);
            }
        }
        Json.gravar(destino, guardadas);
    }

    static String presenca(String situacao) {
        return situacao == null ? null : PRESENCAS.get(Texto.normalizarNome(situacao));
    }

    static void presencas(Contexto ctx, Map<String, Alesp.Acumulado> acumulados, Map<String, List<YearMonth>> mesesPorMatricula)
            throws IOException {
        for (var deputado : mesesPorMatricula.entrySet()) {
            Alesp.Acumulado ac = acumulados.get(deputado.getKey());
            if (ac == null) {
                continue;
            }
            Set<String> lidas = new HashSet<>();
            for (YearMonth mes : deputado.getValue()) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "alesp", caminho(deputado.getKey(), mes));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                    continue;
                }
                List<Evento> eventos = eventos(Json.ler(Coleta.caminho(ctx, arq)), Prov.de(FONTE, arq.url(), arq));
                eventos.removeIf(e -> !lidas.add(e.idFonte()));
                if (!eventos.isEmpty()) {
                    ac.eventos.addAll(eventos);
                    ac.fontes.computeIfAbsent("eventos", k -> new ArrayList<>()).add(FonteUsada.de(FONTE, arq));
                }
            }
            ac.eventos.sort(Comparator.comparing(Evento::data).reversed());
        }
    }

    static List<Evento> eventos(JsonNode lista, Prov prov) {
        List<Evento> eventos = new ArrayList<>();
        for (JsonNode sessao : lista) {
            String presenca = presenca(Json.texto(sessao, "situacao"));
            String titulo = Json.texto(sessao, "tituloSessaoPlenaria");
            String data = Json.texto(sessao, "data");
            Matcher d = data == null ? null : DATA.matcher(data);
            if (presenca == null || titulo == null || d == null || !d.matches() || !sessao.hasNonNull("idSessaoPlenaria")) {
                continue;
            }
            eventos.add(new Evento("sessao-" + sessao.get("idSessaoPlenaria").asLong(), d.group(3) + "-" + d.group(2) + "-" + d.group(1),
                    ORDINAL.matcher(titulo).replaceFirst(""), titulo, "Plenário", null, presenca, prov));
        }
        return eventos;
    }

    /** Meses de cada deputado, do mais antigo ao mais novo, pelas legislaturas dele dentro da cobertura. */
    static Map<String, List<YearMonth>> meses(JsonNode parlamentares, Map<Integer, Meta.Periodo> legislaturas, LocalDate inicio, LocalDate hoje) {
        Map<String, List<YearMonth>> porMatricula = new LinkedHashMap<>();
        for (JsonNode p : parlamentares) {
            String matricula = Json.texto(p, "nuMatricula");
            TreeSet<YearMonth> meses = new TreeSet<>();
            for (JsonNode l : p.path("listaLegislaturas")) {
                Meta.Periodo legislatura = legislaturas.get(l.asInt());
                if (legislatura == null) {
                    continue;
                }
                YearMonth ultimo = YearMonth.from(legislatura.fim().isBefore(hoje) ? legislatura.fim() : hoje);
                YearMonth mes = YearMonth.from(legislatura.inicio().isAfter(inicio) ? legislatura.inicio() : inicio);
                for (; !mes.isAfter(ultimo); mes = mes.plusMonths(1)) {
                    meses.add(mes);
                }
            }
            if (matricula != null && !matricula.isBlank() && !meses.isEmpty()) {
                porMatricula.put(matricula, List.copyOf(meses));
            }
        }
        return porMatricula;
    }

    static String url(String matricula, YearMonth mes) {
        return Alesp.API + "/lista-presenca-parlamentar/" + matricula + "/" + String.format("%02d", mes.getMonthValue()) + "/" + mes.getYear();
    }

    private static String caminho(String matricula, YearMonth mes) {
        return "presenca-plenario/" + matricula + "/" + mes + ".json";
    }
}
