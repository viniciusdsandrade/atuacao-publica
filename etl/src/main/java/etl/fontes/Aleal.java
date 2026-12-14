package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
import etl.Texto;

/**
 * Assembleia Legislativa do Estado de Alagoas (ALEAL, ADR-0041).
 * Coleta os deputados estaduais em exercício na 20ª Legislatura (2023–2027, id 35 no sistema)
 * via API REST JSON do SAPL (Sistema de Apoio ao Processo Legislativo do Interlegis),
 * dados de mandato, composição da Mesa Diretora, filiações e fotografias.
 */
public final class Aleal implements Fonte {

    public static final String FONTE_DEPUTADOS = "aleal-deputados";
    public static final String FONTE_PARLAMENTARES = "aleal-parlamentares";
    public static final String FONTE_MESA_DIRETORA = "aleal-mesa-diretora";
    public static final String FONTE_FILIACAO = "aleal-filiacao";
    public static final String FONTE_PROPOSICOES = "aleal-proposicoes";
    public static final String FONTE_PORTAL = "aleal-portal";
    public static final String FONTE_EM_EXERCICIO = "aleal-em-exercicio";

    public static final String API = "https://sapl.al.al.leg.br/api";
    public static final String SITE = "https://sapl.al.al.leg.br";
    /** Página do portal com os deputados da 20ª legislatura que exercem o mandato e, no fim, os eleitos que não exercem. */
    static final String URL_EM_EXERCICIO = "https://www.al.al.leg.br/processo-legislativo/20-a-legislatura";
    public static final String UF = "AL";

    public static final LocalDate INICIO_LEG_20 = LocalDate.of(2023, 2, 1);
    public static final LocalDate FIM_LEG_20 = LocalDate.of(2027, 1, 31);
    public static final int ID_LEGISLATURA_20 = 35;
    public static final int NUMERO_LEGISLATURA = 20;
    /** Legislatura do código. A seguinte vem da fonte, a partir do início dela (ADR-0134). */
    static final SaplLegislatura.Coberta LEGISLATURA_DO_CODIGO =
            SaplLegislatura.doCodigo(NUMERO_LEGISLATURA, ID_LEGISLATURA_20, INICIO_LEG_20, FIM_LEG_20,
                    "Deputado Estadual na 20ª Legislatura (2023–2027)");

    private static final String JSON = "application/json";
    private static final int PAGINA = 100;
    private static final Pattern FICHA_NO_SAPL = Pattern.compile("sapl\\.al\\.al\\.leg\\.br/parlamentar/(\\d+)");
    private static final Pattern FORA_DO_MANDATO = Pattern.compile("(?iu)não\\s+estão\\s+exercendo");

    public record MandatoInfo(int id, int parlamentarId, boolean titular, LocalDate inicio, LocalDate fim,
                              String causaFim, Integer votos) {
    }

    public record MesaInfo(int id, String descricao, LocalDate inicio, LocalDate fim) {
    }

    public record ComposicaoMesaInfo(int parlamentarId, int mesaId, String cargo) {
    }

    @Override
    public String nome() {
        return "aleal";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        System.out.println("aleal: coleta iniciada");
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

        // 3. Mesas Diretoras, Cargos e Composição
        Coleta.Arquivo arqMesas = coleta.obterOuVazio(API + "/parlamentares/mesadiretora/?page_size=" + PAGINA + "&format=json", "mesas.json", JSON, Politica.SEMANAL);
        SaplMesa.fetch(coleta, API);
        coleta.obterOuVazio(API + "/parlamentares/cargomesa/?page_size=" + PAGINA + "&format=json", "cargos_mesa.json", JSON, Politica.SEMANAL);
        coleta.obterOuVazio(API + "/parlamentares/composicaomesa/?page_size=" + PAGINA + "&format=json", "composicao_mesa.json", JSON, Politica.SEMANAL);

        // Composições por mesa da 20ª legislatura
        if (arqMesas != null && Files.exists(Coleta.caminho(ctx, arqMesas))) {
            JsonNode mesasNode = Json.ler(Coleta.caminho(ctx, arqMesas));
            for (JsonNode m : resultados(mesasNode)) {
                String str = Json.texto(m, "__str__");
                int idMesa = m.path("id").asInt();
                if (idMesa > 0 && (str == null || (str.contains("20ª") || SaplLegislatura.mesaDaSeguinte(str, legislaturas)) || str.contains("2023") || str.contains("2024") || str.contains("2025") || str.contains("2026"))) {
                    String urlComp = API + "/parlamentares/composicaomesa/?mesa_diretora=" + idMesa + "&page_size=" + PAGINA + "&format=json";
                    coleta.obterOuVazio(urlComp, "composicao_mesa/" + idMesa + ".json", JSON, Politica.SEMANAL);
                }
            }
        }

        // 4. Quem o portal da casa lista em exercício (ADR-0118)
        ListaDoPortal.coletar(coleta, URL_EM_EXERCICIO, Aleal::idsDaPagina);
        if (arqMandatos != null && Files.exists(Coleta.caminho(ctx, arqMandatos)) && legislaturas.size() == 1) {
            String problema = listaDoPortal(ctx, parseMandatos(Json.ler(Coleta.caminho(ctx, arqMandatos)))).problema();
            if (problema != null) {
                coleta.falhaParcial(Coleta.LISTAGEM, problema);
            }
        }
    }

    /** Ids do SAPL na página do portal, sem os eleitos que não exercem o mandato. */
    static List<String> idsDaPagina(String html) {
        String pagina = Texto.semEntidades(html);
        Matcher fora = FORA_DO_MANDATO.matcher(pagina);
        Matcher ficha = FICHA_NO_SAPL.matcher(pagina);
        Set<String> ids = new LinkedHashSet<>();
        int fim = fora.find() ? fora.start() : pagina.length();
        while (ficha.find() && ficha.start() < fim) {
            ids.add(ficha.group(1));
        }
        return List.copyOf(ids);
    }

    private static ListaDoPortal listaDoPortal(Contexto ctx, List<MandatoInfo> mandatos) {
        LocalDate referencia = SaplMandato.referencia(ctx.hoje(), mandatos.stream().map(MandatoInfo::fim).toList());
        Map<String, Integer> comMandatoAberto = new HashMap<>();
        for (MandatoInfo m : mandatos) {
            if (m.fim() == null || !m.fim().isBefore(referencia)) {
                comMandatoAberto.put(String.valueOf(m.parlamentarId()), m.parlamentarId());
            }
        }
        return ListaDoPortal.ler(ctx, "aleal", FONTE_EM_EXERCICIO, comMandatoAberto);
    }

    @Override
    public void normalize(Contexto ctx) {
        Coleta.Arquivo arqMandatos = Coleta.metadados(ctx, nome(), "mandatos.json");
        if (arqMandatos == null || !Files.exists(Coleta.caminho(ctx, arqMandatos))) {
            System.out.println("aleal: mandatos.json não encontrado");
            return;
        }

        List<SaplLegislatura.Coberta> legislaturas = SaplLegislatura.cobertas(ctx, nome(), LEGISLATURA_DO_CODIGO);

        Path pastaBlocos = ctx.normalizado().resolve("aleal/blocos");
        try {
            Files.createDirectories(pastaBlocos);
        } catch (Exception e) {
            throw new RuntimeException("aleal: erro ao criar pasta de blocos", e);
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

        // A página do portal é a da 20ª legislatura. Depois da virada, vale a regra do SAPL (ADR-0134).
        ListaDoPortal lista = legislaturas.size() == 1 ? listaDoPortal(ctx, mandatos) : ListaDoPortal.nenhuma();

        // Agrupa mandatos por parlamentar
        Map<Integer, List<MandatoInfo>> mandatosPorParlamentar = new LinkedHashMap<>();
        for (MandatoInfo m : mandatos) {
            mandatosPorParlamentar.computeIfAbsent(m.parlamentarId(), k -> new ArrayList<>()).add(m);
        }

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

            if (nomeParlamentar != null) {
                nomeParlamentar = limparNomeParlamentar(nomeParlamentar);
            }
            if (nomeParlamentar == null || nomeParlamentar.isBlank()) {
                nomeParlamentar = "Deputado " + pid;
            }
            if (nomeCompleto != null && !nomeCompleto.isBlank()) {
                nomesCivisPorId.put(idStr, nomeCompleto);
            }

            // Filiação partidária
            String partido = extrairPartido(ctx, pid);

            String urlFicha = SITE + "/parlamentar/" + pid;
            List<LinkOficial> links = List.of(new LinkOficial("Ficha no SAPL", urlFicha, provParl));

            // Verifica se está em exercício
            boolean emExercicio = lista.emExercicio(pid, ativo)
                    && listaMandatos.stream().anyMatch(m -> m.fim() == null || !m.fim().isBefore(referencia));
            String situacao = emExercicio ? "Em exercício" : "Fora de exercício";

            Pessoa pessoa = new Pessoa("aleal", idStr, nomeParlamentar, "deputado_estadual", "estadual", UF, UF,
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
            blocosNode.set("fontes", Json.SAIDA.valueToTree(lista.comPagina(SaplMateria.fontesDosBlocos(blocosNode, fontesDeclaradas))));

            try {
                Path arquivoBloco = pastaBlocos.resolve(idStr + ".json");
                Json.gravar(arquivoBloco, blocosNode);
            } catch (Exception e) {
                throw new RuntimeException("aleal: erro ao gravar bloco de " + idStr, e);
            }
        }

        pessoas.sort(Comparator.comparing(Pessoa::nome));
        try {
            Json.gravar(ctx.normalizado().resolve("aleal/pessoas.json"), Json.SAIDA.valueToTree(pessoas));
            if (!nomesCivisPorId.isEmpty()) {
                Json.gravar(ctx.normalizado().resolve("aleal/nomes-civis.json"), Json.SAIDA.valueToTree(nomesCivisPorId));
            }
        } catch (Exception e) {
            throw new RuntimeException("aleal: erro ao gravar pessoas.json", e);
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

    public static String limparNomeParlamentar(String nome) {
        if (nome == null || nome.isBlank()) {
            return nome;
        }
        String n = nome.trim();
        if (n.toUpperCase(Locale.ROOT).startsWith("DEPUTADO ")) {
            n = n.substring("DEPUTADO ".length()).trim();
        } else if (n.toUpperCase(Locale.ROOT).startsWith("DEPUTADA ")) {
            n = n.substring("DEPUTADA ".length()).trim();
        }
        return n;
    }

    public static String formatarUrlFoto(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String limpa = url.trim();
        if (limpa.startsWith("http://sapl.al.al.leg.br/")) {
            limpa = "https://sapl.al.al.leg.br/" + limpa.substring("http://sapl.al.al.leg.br/".length());
        } else if (limpa.startsWith("/")) {
            limpa = SITE + limpa;
        } else if (!limpa.startsWith("http://") && !limpa.startsWith("https://")) {
            limpa = SITE + "/" + limpa;
        }
        return limpa;
    }

    private String extrairPartido(Contexto ctx, int pid) {
        Coleta.Arquivo arqFil = Coleta.metadados(ctx, nome(), "filiacoes/" + pid + ".json");
        if (arqFil == null || !Files.exists(Coleta.caminho(ctx, arqFil))) {
            return "S/P";
        }
        try {
            JsonNode filNode = Json.ler(Coleta.caminho(ctx, arqFil));
            List<JsonNode> filiacoes = resultados(filNode);
            // Procura filiação sem data_desfiliacao ou com data mais recente
            for (JsonNode f : filiacoes) {
                if (!f.hasNonNull("data_desfiliacao")) {
                    String str = Json.texto(f, "__str__");
                    if (str != null) {
                        String[] partes = str.split(" - ");
                        if (partes.length >= 2) {
                            return partes[1].trim();
                        }
                    }
                }
            }
            if (!filiacoes.isEmpty()) {
                JsonNode f = filiacoes.get(0);
                String str = Json.texto(f, "__str__");
                if (str != null) {
                    String[] partes = str.split(" - ");
                    if (partes.length >= 2) {
                        return partes[1].trim();
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("aleal: aviso ao ler filiação de " + pid + ": " + e.getMessage());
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
            System.err.println("aleal: erro ao carregar mesas: " + e.getMessage());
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
            System.err.println("aleal: erro ao carregar cargos mesa: " + e.getMessage());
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

        List<JsonNode> todasComposicoes = new ArrayList<>();
        try {
            todasComposicoes.addAll(resultados(Json.ler(Coleta.caminho(ctx, arq))));
        } catch (Exception e) {
            System.err.println("aleal: erro ao ler composicao_mesa.json: " + e.getMessage());
        }

        // Também carrega composições salvas individualmente sob composicao_mesa/{idMesa}.json
        for (int idMesa : mesas.keySet()) {
            Coleta.Arquivo arqMesa = Coleta.metadados(ctx, nome(), "composicao_mesa/" + idMesa + ".json");
            if (arqMesa != null && Files.exists(Coleta.caminho(ctx, arqMesa))) {
                try {
                    todasComposicoes.addAll(resultados(Json.ler(Coleta.caminho(ctx, arqMesa))));
                } catch (Exception e) {
                    // ignora
                }
            }
        }

        Set<String> jaVistos = new HashSet<>();
        for (JsonNode comp : todasComposicoes) {
            int pid = comp.path("parlamentar").asInt();
            int mesaId = comp.path("mesa_diretora").asInt();
            int cargoId = comp.path("cargo").asInt();

            if (pid <= 0) {
                continue;
            }

            String chaveVisto = pid + ":" + mesaId + ":" + cargoId;
            if (!jaVistos.add(chaveVisto)) {
                continue;
            }

            String cargo = cargosMesa.get(cargoId);
            if (cargo == null) {
                String str = Json.texto(comp, "__str__");
                if (str != null && str.contains(" - ")) {
                    String[] partes = str.split(" - ");
                    if (partes.length >= 2) {
                        cargo = partes[1].trim();
                    }
                }
            }
            if (cargo == null || cargo.isBlank()) {
                cargo = "Membro da Mesa";
            }

            MesaInfo mesa = mesas.get(mesaId);
            LocalDate inicio = mesa == null ? null : mesa.inicio();
            LocalDate fim = mesa == null ? null : mesa.fim();

            OrgaoOuFrente orgao = new OrgaoOuFrente("orgao", "Mesa Diretora", null, cargo, inicio, fim, provMesa);
            resultado.computeIfAbsent(pid, k -> new ArrayList<>()).add(orgao);
        }

        // Ordena órgãos por data de início
        for (List<OrgaoOuFrente> lista : resultado.values()) {
            lista.sort(Comparator.comparing(OrgaoOuFrente::inicio, Comparator.nullsLast(Comparator.naturalOrder())));
        }

        return resultado;
    }

    private static List<JsonNode> resultados(JsonNode root) {
        List<JsonNode> lista = new ArrayList<>();
        if (root == null) {
            return lista;
        }
        if (root.isArray()) {
            root.forEach(lista::add);
        } else if (root.has("results") && root.get("results").isArray()) {
            root.get("results").forEach(lista::add);
        }
        return lista;
    }
}
