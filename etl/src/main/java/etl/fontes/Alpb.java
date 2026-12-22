package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Fonte;
import etl.Json;
import etl.Registros;
import etl.Registros.LinkOficial;
import etl.Registros.Mandato;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Pessoa;
import etl.Registros.Prov;

/**
 * Assembleia Legislativa do Estado da Paraíba (ALPB, ADR-0039).
 * Coleta os deputados estaduais em exercício na 20ª Legislatura (2023–2027) via API REST JSON
 * do SAPL 3 (Sistema de Apoio ao Processo Legislativo do Interlegis), dados de mandato,
 * composição da Mesa Diretora, filiações e fotografias.
 */
public final class Alpb implements Fonte {

    public static final String FONTE_DEPUTADOS = "alpb-deputados";
    public static final String FONTE_PARLAMENTARES = "alpb-parlamentares";
    public static final String FONTE_MESA_DIRETORA = "alpb-mesa-diretora";
    public static final String FONTE_FILIACAO = "alpb-filiacao";
    public static final String FONTE_PROPOSICOES = "alpb-proposicoes";
    public static final String FONTE_VOTACOES = "alpb-votacoes";
    public static final String FONTE_PRESENCA = "alpb-presenca";
    public static final String FONTE_PORTAL = "alpb-portal";

    public static final String API = "https://sapl3.al.pb.leg.br/api";
    public static final String SITE = "https://sapl3.al.pb.leg.br";
    public static final String UF = "PB";

    public static final LocalDate INICIO_LEG_20 = LocalDate.of(2023, 2, 1);
    public static final LocalDate FIM_LEG_20 = LocalDate.of(2027, 1, 31);
    public static final int LEGISLATURA_20 = 20;
    /** Legislatura do código. A seguinte vem da fonte, a partir do início dela (ADR-0134). */
    static final SaplLegislatura.Coberta LEGISLATURA_DO_CODIGO =
            SaplLegislatura.doCodigo(LEGISLATURA_20, LEGISLATURA_20, INICIO_LEG_20, FIM_LEG_20,
                    "Deputado Estadual na 20ª Legislatura (2023–2027)");

    private static final String JSON = "application/json";
    private static final int PAGINA = 100;

    public record MandatoInfo(int id, int parlamentarId, boolean titular, LocalDate inicio, LocalDate fim,
                              String causaFim, Integer votos) {
    }

    public record MesaInfo(int id, String descricao, LocalDate inicio, LocalDate fim) {
    }

    public record ComposicaoMesaInfo(int parlamentarId, int mesaId, String cargo) {
    }

    @Override
    public String nome() {
        return "alpb";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        System.out.println("alpb: coleta iniciada");
        List<SaplLegislatura.Coberta> legislaturas = SaplLegislatura.cobrir(ctx, coleta, nome(), API, LEGISLATURA_DO_CODIGO);

        // 1. Mandatos de cada legislatura coberta (ADR-0134)
        // A da legislatura do código renova por semana. A da seguinte, todo dia: a casa registra os mandatos aos poucos.
        Set<Integer> parlamentarIds = new HashSet<>();
        Coleta.Arquivo arqMandatos = null;
        for (SaplLegislatura.Coberta leg : legislaturas) {
            boolean doCodigo = leg == legislaturas.getFirst();
            Coleta.Arquivo arq = coleta.obter(leg.urlMandatos(API) + "&page_size=" + PAGINA + "&format=json", leg.arquivoMandatos(),
                    JSON, doCodigo ? Politica.SEMANAL : Politica.SEMPRE);
            if (doCodigo) {
                arqMandatos = arq;
            }
            if (arq != null && Files.exists(Coleta.caminho(ctx, arq))) {
                for (JsonNode m : resultados(Json.ler(Coleta.caminho(ctx, arq)))) {
                    if (m.hasNonNull("parlamentar")) {
                        parlamentarIds.add(m.get("parlamentar").asInt());
                    }
                }
            }
        }

        // 2. Detalhes de cada parlamentar, filiações, autorias e proposições legislativas
        SaplMateria.fetchTipos(coleta, API);
        List<Integer> anos = SaplLegislatura.anos(legislaturas, ctx.hoje());

        for (int pid : parlamentarIds) {
            String urlParl = API + "/parlamentares/parlamentar/" + pid + "/?format=json";
            coleta.obterOuVazio(urlParl, "parlamentares/" + pid + ".json", JSON, Politica.SEMANAL);

            String urlFil = API + "/parlamentares/filiacao/?parlamentar=" + pid + "&format=json";
            coleta.obterOuVazio(urlFil, "filiacoes/" + pid + ".json", JSON, Politica.SEMANAL);

            SaplMateria.fetchAutorEMaterias(ctx, coleta, API, pid, anos);
        }

        // 3. Mesas Diretoras e Composição
        Coleta.Arquivo arqMesas = coleta.obterOuVazio(API + "/parlamentares/mesadiretora/?page_size=" + PAGINA + "&format=json", "mesas.json", JSON, Politica.SEMANAL);
        SaplMesa.fetch(coleta, API);
        coleta.obterOuVazio(API + "/parlamentares/cargomesa/?format=json", "cargos_mesa.json", JSON, Politica.SEMANAL);
        coleta.obterOuVazio(API + "/parlamentares/composicaomesa/?page_size=" + PAGINA + "&format=json", "composicao_mesa.json", JSON, Politica.SEMANAL);

        // Composições por mesa da 20ª legislatura. A lista geral tem mais de uma página.
        if (arqMesas != null && arqMesas.bytes() > 0 && Files.exists(Coleta.caminho(ctx, arqMesas))) {
            for (JsonNode m : resultados(Json.ler(Coleta.caminho(ctx, arqMesas)))) {
                String str = Json.texto(m, "__str__");
                int idMesa = m.path("id").asInt();
                if (idMesa > 0 && str != null && (str.contains("20ª") || SaplLegislatura.mesaDaSeguinte(str, legislaturas))) {
                    coleta.obterOuVazio(API + "/parlamentares/composicaomesa/?mesa_diretora=" + idMesa + "&page_size=" + PAGINA + "&format=json",
                            "composicao_mesa/" + idMesa + ".json", JSON, Politica.SEMANAL);
                }
            }
        }

        // 4. Sessões plenárias, presenças e votações nominais (ADR-0063)
        SaplSessao.fetch(ctx, coleta, API, INICIO_LEG_20, anos);
    }

    @Override
    public void normalize(Contexto ctx) {
        Coleta.Arquivo arqMandatos = Coleta.metadados(ctx, nome(), "mandatos.json");
        if (arqMandatos == null || !Files.exists(Coleta.caminho(ctx, arqMandatos))) {
            System.out.println("alpb: mandatos.json não encontrado");
            return;
        }

        List<SaplLegislatura.Coberta> legislaturas = SaplLegislatura.cobertas(ctx, nome(), LEGISLATURA_DO_CODIGO);

        Path pastaBlocos = ctx.normalizado().resolve("alpb/blocos");
        try {
            Files.createDirectories(pastaBlocos);
        } catch (Exception e) {
            throw new RuntimeException("alpb: erro ao criar pasta de blocos", e);
        }

        // Carrega mapas de mesas, cargos e tipos de matéria
        Map<Integer, MesaInfo> mesasPorId = carregarMesas(ctx);
        Map<Integer, String> cargosMesaPorId = carregarCargosMesa(ctx);
        Map<Integer, List<OrgaoOuFrente>> orgaosPorParlamentar = carregarMesaDiretora(ctx, mesasPorId, cargosMesaPorId);
        Map<String, String[]> tiposMateria = SaplMateria.carregarTipos(ctx, nome());
        List<Integer> anosLeg = SaplLegislatura.anos(legislaturas, ctx.hoje());

        // Mandatos de cada legislatura coberta, com a legislatura e a proveniência de cada um (ADR-0134).
        List<MandatoInfo> mandatos = new ArrayList<>();
        Map<Integer, SaplLegislatura.Coberta> legislaturaDoMandato = new HashMap<>();
        Map<SaplLegislatura.Coberta, Prov> provMandatos = new HashMap<>();
        for (SaplLegislatura.Coberta leg : legislaturas) {
            Coleta.Arquivo arq = leg == legislaturas.getFirst() ? arqMandatos : Coleta.metadados(ctx, nome(), leg.arquivoMandatos());
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            provMandatos.put(leg, Prov.de(FONTE_DEPUTADOS, leg.urlMandatos(API), arq));
            for (MandatoInfo m : parseMandatos(Json.ler(Coleta.caminho(ctx, arq)))) {
                mandatos.add(m);
                legislaturaDoMandato.put(m.id(), leg);
            }
        }
        LocalDate referencia = SaplMandato.referencia(ctx.hoje(), mandatos.stream().map(MandatoInfo::fim).toList());

        // Agrupa mandatos por parlamentar
        Map<Integer, List<MandatoInfo>> mandatosPorParlamentar = new LinkedHashMap<>();
        for (MandatoInfo m : mandatos) {
            mandatosPorParlamentar.computeIfAbsent(m.parlamentarId(), k -> new ArrayList<>()).add(m);
        }

        SaplSessao.DadosNormalizados sessoes = SaplSessao.normalize(
                ctx, nome(), API, FONTE_VOTACOES, FONTE_PRESENCA, INICIO_LEG_20, anosLeg,
                mandatosPorParlamentar.keySet(), pid -> extrairPartido(ctx, pid));
        Json.gravar(ctx.normalizado().resolve("alpb/votacoes.json"),
                SaplVotadas.dados(ctx, nome(), FONTE_PROPOSICOES, SITE, sessoes.votosPorParlamentar().values()));

        List<Pessoa> pessoas = new ArrayList<>();
        Map<String, String> nomesCivisPorId = new HashMap<>();

        for (var entry : mandatosPorParlamentar.entrySet()) {
            int pid = entry.getKey();
            String idStr = String.valueOf(pid);
            List<MandatoInfo> listaMandatos = entry.getValue();

            Coleta.Arquivo arqParl = Coleta.metadados(ctx, nome(), "parlamentares/" + pid + ".json");
            String urlOrigemParl = API + "/parlamentares/parlamentar/" + pid + "/";
            Prov provParl = Prov.de(FONTE_PARLAMENTARES, urlOrigemParl, arqParl);

            String nomeParlamentar = null;
            String nomeCompleto = null;
            String fotoUrl = null;
            boolean ativo = true;

            if (arqParl != null && Files.exists(Coleta.caminho(ctx, arqParl))) {
                JsonNode parlNode = Json.ler(Coleta.caminho(ctx, arqParl));
                nomeParlamentar = Json.texto(parlNode, "nome_parlamentar");
                nomeCompleto = Json.texto(parlNode, "nome_completo");
                ativo = parlNode.hasNonNull("ativo") ? parlNode.get("ativo").asBoolean() : true;


                String fotoRaw = Json.texto(parlNode, "fotografia");
                if (fotoRaw != null && !fotoRaw.isBlank()) {
                    fotoUrl = formatarUrlFoto(fotoRaw);
                }
            }

            if (nomeParlamentar == null || nomeParlamentar.isBlank()) {
                nomeParlamentar = "Deputado " + pid;
            }
            if (nomeCompleto != null && !nomeCompleto.isBlank()) {
                nomesCivisPorId.put(idStr, nomeCompleto);
            }

            // Filiação partidária
            String partido = sessoes.partido(pid);

            String urlFicha = SITE + "/parlamentar/" + pid;
            List<LinkOficial> links = List.of(new LinkOficial("Ficha no SAPL", urlFicha, provParl));

            // Verifica se está em exercício
            boolean emExercicio = ativo && listaMandatos.stream().anyMatch(m -> m.fim() == null || !m.fim().isBefore(referencia));
            String situacao = emExercicio ? "Em exercício" : "Fora de exercício";

            Pessoa pessoa = new Pessoa("alpb", idStr, nomeParlamentar, "deputado_estadual", "estadual", UF, UF,
                    partido, fotoUrl, situacao, emExercicio, links);
            pessoas.add(pessoa);

            List<Mandato> mandatosFormatados = new ArrayList<>();
            for (MandatoInfo mi : listaMandatos) {
                SaplLegislatura.Coberta leg = legislaturaDoMandato.get(mi.id());
                LocalDate ini = mi.inicio() != null ? mi.inicio() : leg.inicio();
                LocalDate fim = mi.fim() != null ? mi.fim() : leg.fim();
                String titularidade = mi.titular() ? "Titular" : "Suplente";
                // Depois da virada, o mandato da legislatura anterior que já acabou não leva a situação de hoje.
                String situacaoDoMandato = leg != legislaturas.getLast() && fim.isBefore(ctx.hoje()) ? "Encerrado" : situacao;
                mandatosFormatados.add(new Mandato("deputado_estadual", "estadual", UF, UF,
                        ini, fim, situacaoDoMandato, titularidade, leg.numero(), leg.eleicao(),
                        leg.descricao(), provMandatos.get(leg)));
            }

            List<OrgaoOuFrente> orgaos = orgaosPorParlamentar.getOrDefault(pid, List.of());

            Map<String, List<Registros.FonteUsada>> fontesDeclaradas = new HashMap<>();
            List<Registros.Proposicao> proposicoes = SaplMateria.normalizarProposicoes(
                    ctx, nome(), FONTE_PROPOSICOES, SITE, pid, anosLeg, tiposMateria, fontesDeclaradas);

            var blocosNode = Json.SAIDA.createObjectNode();
            blocosNode.set("mandatos", Json.SAIDA.valueToTree(mandatosFormatados));
            blocosNode.set("orgaos_e_frentes", Json.SAIDA.valueToTree(orgaos));
            blocosNode.set("despesas", Json.SAIDA.createArrayNode());
            blocosNode.set("proposicoes", Json.SAIDA.valueToTree(proposicoes));
            blocosNode.set("votos", Json.SAIDA.valueToTree(sessoes.votos(pid)));
            blocosNode.set("participacao_votacoes", Json.SAIDA.valueToTree(sessoes.participacoes(pid)));
            blocosNode.set("eventos", Json.SAIDA.valueToTree(sessoes.eventos(pid)));
            blocosNode.set("fontes", Json.SAIDA.valueToTree(SaplMateria.fontesDosBlocos(blocosNode, fontesDeclaradas)));

            try {
                Path arquivoBloco = pastaBlocos.resolve(idStr + ".json");
                Json.gravar(arquivoBloco, blocosNode);
            } catch (Exception e) {
                throw new RuntimeException("alpb: erro ao gravar bloco de " + idStr, e);
            }
        }

        pessoas.sort(Comparator.comparing(Pessoa::nome));
        try {
            Json.gravar(ctx.normalizado().resolve("alpb/pessoas.json"), Json.SAIDA.valueToTree(pessoas));
            if (!nomesCivisPorId.isEmpty()) {
                Json.gravar(ctx.normalizado().resolve("alpb/nomes-civis.json"), Json.SAIDA.valueToTree(nomesCivisPorId));
            }
        } catch (Exception e) {
            throw new RuntimeException("alpb: erro ao gravar pessoas.json", e);
        }
    }

    public static List<MandatoInfo> parseMandatos(JsonNode root) {
        List<MandatoInfo> resultado = new ArrayList<>();
        for (JsonNode m : resultados(root)) {
            int id = m.path("id").asInt();
            int parlamentarId = m.path("parlamentar").asInt();
            boolean titular = m.path("titular").asBoolean(true);
            LocalDate inicio = m.hasNonNull("data_inicio_mandato") ? LocalDate.parse(m.get("data_inicio_mandato").stringValue()) : null;
            LocalDate fim = m.hasNonNull("data_fim_mandato") ? LocalDate.parse(m.get("data_fim_mandato").stringValue()) : null;
            String causaFim = Json.texto(m, "tipo_causa_fim_mandato");
            Integer votos = m.hasNonNull("votos_recebidos") ? m.get("votos_recebidos").asInt() : null;

            resultado.add(new MandatoInfo(id, parlamentarId, titular, inicio, fim, causaFim, votos));
        }
        return resultado;
    }

    private String extrairPartido(Contexto ctx, int pid) {
        Coleta.Arquivo arqFil = Coleta.metadados(ctx, nome(), "filiacoes/" + pid + ".json");
        if (arqFil == null || !Files.exists(Coleta.caminho(ctx, arqFil))) {
            return "S/P";
        }
        try {
            JsonNode root = Json.ler(Coleta.caminho(ctx, arqFil));
            for (JsonNode f : resultados(root)) {
                if (f.path("data_desfiliacao").isNull()) {
                    String str = Json.texto(f, "__str__");
                    if (str != null) {
                        String[] partes = str.split(" - ");
                        if (partes.length >= 2) {
                            return partes[1].trim();
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("alpb: aviso ao ler filiação de " + pid + ": " + e.getMessage());
        }
        return "S/P";
    }

    private Map<Integer, MesaInfo> carregarMesas(Contexto ctx) {
        Map<Integer, MesaInfo> mapa = new HashMap<>();
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "mesas.json");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return mapa;
        }
        Map<Integer, SaplMesa.Periodo> sessoes = SaplMesa.sessoes(ctx, nome());
        try {
            JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
            for (JsonNode m : resultados(root)) {
                int id = m.path("id").asInt();
                String desc = Json.texto(m, "descricao");
                String str = Json.texto(m, "__str__");
                SaplMesa.Periodo periodo = SaplMesa.periodo(m, sessoes);
                mapa.put(id, new MesaInfo(id, desc != null ? desc : str, periodo.inicio(), periodo.fim()));
            }
        } catch (Exception e) {
            System.err.println("alpb: erro ao carregar mesas: " + e.getMessage());
        }
        return mapa;
    }

    private Map<Integer, String> carregarCargosMesa(Contexto ctx) {
        Map<Integer, String> mapa = new HashMap<>();
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "cargos_mesa.json");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return mapa;
        }
        try {
            JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
            for (JsonNode c : resultados(root)) {
                int id = c.path("id").asInt();
                String desc = Json.texto(c, "descricao");
                if (desc != null) {
                    mapa.put(id, desc.trim());
                }
            }
        } catch (Exception e) {
            System.err.println("alpb: erro ao carregar cargos mesa: " + e.getMessage());
        }
        return mapa;
    }

    private Map<Integer, List<OrgaoOuFrente>> carregarMesaDiretora(Contexto ctx, Map<Integer, MesaInfo> mesas,
                                                                   Map<Integer, String> cargosMesa) {
        Map<Integer, List<OrgaoOuFrente>> resultado = new HashMap<>();
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "composicao_mesa.json");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return resultado;
        }

        Prov provMesa = Prov.de(FONTE_MESA_DIRETORA, API + "/parlamentares/composicaomesa/", arq);

        try {
            List<JsonNode> composicoes = new ArrayList<>();
            resultados(Json.ler(Coleta.caminho(ctx, arq))).forEach(composicoes::add);
            for (int idMesa : mesas.keySet()) {
                Coleta.Arquivo daMesa = Coleta.metadados(ctx, nome(), "composicao_mesa/" + idMesa + ".json");
                if (daMesa != null && daMesa.bytes() > 0 && Files.exists(Coleta.caminho(ctx, daMesa))) {
                    resultados(Json.ler(Coleta.caminho(ctx, daMesa))).forEach(composicoes::add);
                }
            }
            Set<String> jaVistos = new HashSet<>();
            for (JsonNode c : composicoes) {
                int pid = c.path("parlamentar").asInt();
                int mesaId = c.path("mesa_diretora").asInt();
                int cargoId = c.path("cargo").asInt();
                if (!jaVistos.add(pid + ":" + mesaId + ":" + cargoId)) {
                    continue;
                }

                MesaInfo mesa = mesas.get(mesaId);
                // Considera mesas da 20ª legislatura (2023 a 2027)
                if (mesa != null && mesa.inicio() != null && !mesa.inicio().isBefore(INICIO_LEG_20)) {
                    String cargo = cargosMesa.getOrDefault(cargoId, "Membro");
                    String str = Json.texto(c, "__str__");
                    if (str != null && str.contains(" - ")) {
                        String[] partes = str.split(" - ");
                        if (partes.length >= 2) {
                            cargo = partes[1].trim();
                        }
                    }

                    OrgaoOuFrente orgao = new OrgaoOuFrente(
                            "orgao",
                            "Mesa Diretora",
                            null,
                            cargo,
                            mesa.inicio(),
                            mesa.fim(),
                            provMesa);

                    resultado.computeIfAbsent(pid, k -> new ArrayList<>()).add(orgao);
                }
            }
        } catch (Exception e) {
            System.err.println("alpb: erro ao carregar composição mesa: " + e.getMessage());
        }
        return resultado;
    }

    public static String formatarUrlFoto(String raw) {
        String foto = raw.trim();
        if (foto.startsWith("http://")) {
            foto = "https://" + foto.substring(7);
        } else if (!foto.startsWith("https://")) {
            foto = SITE + (foto.startsWith("/") ? "" : "/") + foto;
        }
        return foto;
    }

    private static Iterable<JsonNode> resultados(JsonNode root) {
        if (root == null) {
            return List.of();
        }
        if (root.isArray()) {
            return root;
        }
        if (root.has("results") && root.get("results").isArray()) {
            return root.get("results");
        }
        return List.of();
    }
}
