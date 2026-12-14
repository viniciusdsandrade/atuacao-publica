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
 * Assembleia Legislativa do Estado do Tocantins (ALETO, ADR-0046).
 * Coleta os deputados estaduais em exercício na 10ª Legislatura (2023 a 2027) via API REST JSON
 * do SAPL 3 (Sistema de Apoio ao Processo Legislativo do Interlegis), dados de mandato,
 * composição da Mesa Diretora, fotografias oficiais e proposições legislativas.
 */
public final class Aleto implements Fonte {

    public static final String FONTE_DEPUTADOS = "aleto-deputados";
    public static final String FONTE_PARLAMENTARES = "aleto-parlamentares";
    public static final String FONTE_MESA_DIRETORA = "aleto-mesa-diretora";
    public static final String FONTE_FILIACAO = "aleto-filiacao";
    public static final String FONTE_PROPOSICOES = "aleto-proposicoes";
    public static final String FONTE_PORTAL = "aleto-portal";
    public static final String FONTE_EM_EXERCICIO = "aleto-em-exercicio";

    public static final String API = "https://sapl.al.to.leg.br/api";
    public static final String SITE = "https://sapl.al.to.leg.br";
    /** Página do portal com os deputados em exercício. */
    static final String URL_EM_EXERCICIO = "https://www.al.to.leg.br/perfil";
    public static final String UF = "TO";

    public static final LocalDate INICIO_LEG_10 = LocalDate.of(2023, 2, 1);
    public static final LocalDate FIM_LEG_10 = LocalDate.of(2027, 1, 31);
    public static final int ID_LEGISLATURA_10 = 11;
    public static final int NUMERO_LEGISLATURA = 10;
    /** Legislatura do código. A seguinte vem da fonte, a partir do início dela (ADR-0134). */
    static final SaplLegislatura.Coberta LEGISLATURA_DO_CODIGO =
            SaplLegislatura.doCodigo(NUMERO_LEGISLATURA, ID_LEGISLATURA_10, INICIO_LEG_10, FIM_LEG_10,
                    "Deputado Estadual na 10ª Legislatura (2023 a 2027)");

    private static final String JSON = "application/json";
    private static final int PAGINA = 100;
    private static final Pattern DEPUTADO_NA_PAGINA = Pattern.compile("class=\"quadro-deputado-container\"\\s+data-search=\"([^\"]+)\"");

    public record MandatoInfo(int id, int parlamentarId, boolean titular, LocalDate inicio, LocalDate fim,
                              String causaFim, Integer votos) {
    }

    public record MesaInfo(int id, String descricao, LocalDate inicio, LocalDate fim) {
    }

    public record ComposicaoMesaInfo(int parlamentarId, int mesaId, String cargo) {
    }

    @Override
    public String nome() {
        return "aleto";
    }

    @Override
    public void fetch(Contexto ctx, Coleta coleta) throws Exception {
        System.out.println("aleto: coleta iniciada");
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

        // Composições por mesa da 10ª legislatura
        if (arqMesas != null && Files.exists(Coleta.caminho(ctx, arqMesas))) {
            JsonNode mesasNode = Json.ler(Coleta.caminho(ctx, arqMesas));
            for (JsonNode m : resultados(mesasNode)) {
                String str = Json.texto(m, "__str__");
                int idMesa = m.path("id").asInt();
                if (str != null && (str.contains("10ª") || SaplLegislatura.mesaDaSeguinte(str, legislaturas)) && idMesa > 0) {
                    coleta.obterOuVazio(API + "/parlamentares/composicaomesa/?mesa_diretora=" + idMesa + "&page_size=" + PAGINA + "&format=json",
                            "composicao_mesa_" + idMesa + ".json", JSON, Politica.SEMANAL);
                }
            }
        }

        // 4. Quem o portal da casa lista em exercício (ADR-0118). Depois da legislatura, a lista já é a da seguinte.
        ListaDoPortal.coletar(coleta, URL_EM_EXERCICIO, Aleto::nomesDaPagina);
        if (arqMandatos != null && Files.exists(Coleta.caminho(ctx, arqMandatos)) && !ctx.hoje().isAfter(FIM_LEG_10)) {
            String problema = listaDoPortal(ctx, parseMandatos(Json.ler(Coleta.caminho(ctx, arqMandatos)))).problema();
            if (problema != null) {
                coleta.falhaParcial(Coleta.LISTAGEM, problema);
            }
        }
    }

    /** Nomes da página do portal, na forma em que casam com o nome parlamentar do SAPL. */
    static List<String> nomesDaPagina(String html) {
        Set<String> nomes = new LinkedHashSet<>();
        Matcher m = DEPUTADO_NA_PAGINA.matcher(html);
        while (m.find()) {
            nomes.add(chaveDoNome(Texto.semEntidades(m.group(1))));
        }
        return List.copyOf(nomes);
    }

    /** Sem acento, ponto nem título: o portal escreve "Dr Danilo" e o SAPL, "DR. DANILO". */
    static String chaveDoNome(String nome) {
        return Texto.normalizarNome(nome.replace(".", "")).replaceFirst("^DEPUTAD[OA] ", "");
    }

    private static ListaDoPortal listaDoPortal(Contexto ctx, List<MandatoInfo> mandatos) {
        LocalDate referencia = SaplMandato.referencia(ctx.hoje(), mandatos.stream().map(MandatoInfo::fim).toList());
        Map<String, Integer> comMandatoAberto = new HashMap<>();
        Set<String> repetidos = new HashSet<>();
        for (MandatoInfo m : mandatos) {
            Coleta.Arquivo ficha = Coleta.metadados(ctx, "aleto", "parlamentares/" + m.parlamentarId() + ".json");
            if (m.fim() != null && m.fim().isBefore(referencia) || ficha == null || !Files.exists(Coleta.caminho(ctx, ficha))) {
                continue;
            }
            String nome = Json.texto(Json.ler(Coleta.caminho(ctx, ficha)), "nome_parlamentar");
            if (nome == null) {
                continue;
            }
            Integer outro = comMandatoAberto.put(chaveDoNome(nome), m.parlamentarId());
            if (outro != null && outro != m.parlamentarId()) {
                repetidos.add(chaveDoNome(nome));
            }
        }
        comMandatoAberto.keySet().removeAll(repetidos);
        return ListaDoPortal.ler(ctx, "aleto", FONTE_EM_EXERCICIO, comMandatoAberto);
    }

    @Override
    public void normalize(Contexto ctx) {
        Coleta.Arquivo arqMandatos = Coleta.metadados(ctx, nome(), "mandatos.json");
        if (arqMandatos == null || !Files.exists(Coleta.caminho(ctx, arqMandatos))) {
            System.out.println("aleto: mandatos.json não encontrado");
            return;
        }

        List<SaplLegislatura.Coberta> legislaturas = SaplLegislatura.cobertas(ctx, nome(), LEGISLATURA_DO_CODIGO);

        Path pastaBlocos = ctx.normalizado().resolve("aleto/blocos");
        try {
            Files.createDirectories(pastaBlocos);
        } catch (Exception e) {
            throw new RuntimeException("aleto: erro ao criar pasta de blocos", e);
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

        ListaDoPortal lista = listaDoPortal(ctx, mandatos);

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
            String urlParl = API + "/parlamentares/parlamentar/" + pid + "/";
            Prov provParl = Prov.de(FONTE_PARLAMENTARES, urlParl, arqParl);

            String nomeParlamentar = null;
            String nomeCompleto = null;
            String fotoUrl = null;
            boolean ativo = true;

            if (arqParl != null && Files.exists(Coleta.caminho(ctx, arqParl))) {
                JsonNode parlNode = Json.ler(Coleta.caminho(ctx, arqParl));
                nomeParlamentar = Json.texto(parlNode, "nome_parlamentar");
                nomeCompleto = Json.texto(parlNode, "nome_completo");
                ativo = parlNode.path("ativo").asBoolean(true);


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
            String partido = extrairPartido(ctx, pid);

            String urlFicha = SITE + "/parlamentar/" + pid;
            List<LinkOficial> links = List.of(new LinkOficial("Ficha no SAPL", urlFicha, provParl));

            // Verifica se está em exercício
            boolean emExercicio = lista.emExercicio(pid, ativo)
                    && listaMandatos.stream().anyMatch(m -> m.fim() == null || !m.fim().isBefore(referencia));
            String situacao = emExercicio ? "Em exercício" : "Fora de exercício";

            Pessoa pessoa = new Pessoa("aleto", idStr, nomeParlamentar, "deputado_estadual", "estadual", UF, UF,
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
                throw new RuntimeException("aleto: erro ao gravar bloco de " + idStr, e);
            }
        }

        pessoas.sort(Comparator.comparing(Pessoa::nome));
        try {
            Json.gravar(ctx.normalizado().resolve("aleto/pessoas.json"), Json.SAIDA.valueToTree(pessoas));
            if (!nomesCivisPorId.isEmpty()) {
                Json.gravar(ctx.normalizado().resolve("aleto/nomes-civis.json"), Json.SAIDA.valueToTree(nomesCivisPorId));
            }
        } catch (Exception e) {
            throw new RuntimeException("aleto: erro ao gravar pessoas.json", e);
        }
    }

    public static List<MandatoInfo> parseMandatos(JsonNode root) {
        List<MandatoInfo> lista = new ArrayList<>();
        if (root == null) {
            return lista;
        }
        for (JsonNode m : resultados(root)) {
            int id = m.path("id").asInt();
            int parlamentarId = m.path("parlamentar").asInt();
            boolean titular = m.path("titular").asBoolean(true);

            LocalDate inicio = parseData(Json.texto(m, "data_inicio_mandato"));
            LocalDate fim = parseData(Json.texto(m, "data_fim_mandato"));
            String causaFim = Json.texto(m, "tipo_causa_fim_mandato");
            Integer votos = m.hasNonNull("votos_recebidos") ? m.get("votos_recebidos").asInt() : null;

            if (parlamentarId > 0) {
                lista.add(new MandatoInfo(id, parlamentarId, titular, inicio, fim, causaFim, votos));
            }
        }
        return lista;
    }

    private Map<Integer, MesaInfo> carregarMesas(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "mesas.json");
        Map<Integer, MesaInfo> mapa = new HashMap<>();
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return mapa;
        }
        Map<Integer, SaplMesa.Periodo> sessoes = SaplMesa.sessoes(ctx, nome());
        JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
        for (JsonNode m : resultados(root)) {
            int id = m.path("id").asInt();
            String desc = Json.texto(m, "descricao");
            if (desc == null || desc.isBlank()) {
                desc = Json.texto(m, "__str__");
            }
            SaplMesa.Periodo periodo = SaplMesa.periodo(m, sessoes);
            if (id > 0) {
                mapa.put(id, new MesaInfo(id, desc, periodo.inicio(), periodo.fim()));
            }
        }
        return mapa;
    }

    private Map<Integer, String> carregarCargosMesa(Contexto ctx) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "cargos_mesa.json");
        Map<Integer, String> mapa = new HashMap<>();
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return mapa;
        }
        JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
        for (JsonNode c : resultados(root)) {
            int id = c.path("id").asInt();
            String desc = Json.texto(c, "descricao");
            if (id > 0 && desc != null) {
                mapa.put(id, desc.trim());
            }
        }
        return mapa;
    }

    private Map<Integer, List<OrgaoOuFrente>> carregarMesaDiretora(Contexto ctx, Map<Integer, MesaInfo> mesas, Map<Integer, String> cargos) {
        Map<Integer, List<OrgaoOuFrente>> resultado = new HashMap<>();

        // Arquivo geral e específicos por mesa
        List<String> arquivos = new ArrayList<>();
        arquivos.add("composicao_mesa.json");
        for (int idMesa : mesas.keySet()) {
            arquivos.add("composicao_mesa_" + idMesa + ".json");
        }

        Set<String> vistos = new HashSet<>();

        for (String arqNome : arquivos) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), arqNome);
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
            Prov prov = Prov.de(FONTE_MESA_DIRETORA, API + "/parlamentares/composicaomesa/", arq);

            for (JsonNode item : resultados(root)) {
                int pid = item.path("parlamentar").asInt();
                int idMesa = item.path("mesa_diretora").asInt();
                int idCargo = item.path("cargo").asInt();
                String chave = pid + "-" + idMesa + "-" + idCargo;

                if (pid <= 0 || !vistos.add(chave)) {
                    continue;
                }

                String cargoNome = cargos.get(idCargo);
                if (cargoNome == null || cargoNome.isBlank()) {
                    String str = Json.texto(item, "__str__");
                    cargoNome = extrairCargoDaString(str);
                }

                MesaInfo mesa = mesas.get(idMesa);
                LocalDate inicio = mesa == null ? null : mesa.inicio();
                LocalDate fim = mesa == null ? null : mesa.fim();

                OrgaoOuFrente orgao = new OrgaoOuFrente("orgao", "Mesa Diretora", null,
                        cargoNome != null ? cargoNome : "Membro da Mesa", inicio, fim, prov);

                resultado.computeIfAbsent(pid, k -> new ArrayList<>()).add(orgao);
            }
        }
        return resultado;
    }

    public static String extrairCargoDaString(String str) {
        if (str == null || str.isBlank()) {
            return "Membro da Mesa";
        }
        if (str.contains("-")) {
            String[] partes = str.split("-");
            return partes[partes.length - 1].trim();
        }
        return str.trim();
    }

    private String extrairPartido(Contexto ctx, int pid) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, nome(), "filiacoes/" + pid + ".json");
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return "S/P";
        }
        JsonNode root = Json.ler(Coleta.caminho(ctx, arq));
        for (JsonNode f : resultados(root)) {
            String dataDesfiliacao = Json.texto(f, "data_desfiliacao");
            if (dataDesfiliacao == null || dataDesfiliacao.isBlank()) {
                String partidoStr = Json.texto(f, "partido");
                if (partidoStr != null && !partidoStr.isBlank()) {
                    return formatarSiglaPartido(partidoStr);
                }
                String str = Json.texto(f, "__str__");
                if (str != null && !str.isBlank()) {
                    return formatarSiglaPartido(str);
                }
            }
        }
        return "S/P";
    }

    public static String formatarSiglaPartido(String partidoRaw) {
        if (partidoRaw == null || partidoRaw.isBlank()) {
            return "S/P";
        }
        Matcher m = Pattern.compile("^[0-9]+\\s*-\\s*([A-Za-z0-9_-]+)").matcher(partidoRaw.trim());
        if (m.find()) {
            return m.group(1).toUpperCase(Locale.ROOT);
        }
        Matcher m2 = Pattern.compile("\\(([^)]+)\\)").matcher(partidoRaw);
        if (m2.find()) {
            return m2.group(1).trim().toUpperCase(Locale.ROOT);
        }
        return partidoRaw.trim().toUpperCase(Locale.ROOT);
    }

    public static String formatarUrlFoto(String fotoRaw) {
        if (fotoRaw == null || fotoRaw.isBlank()) {
            return null;
        }
        String foto = fotoRaw.trim();
        if (foto.startsWith("http://")) {
            foto = "https://" + foto.substring(7);
        } else if (!foto.startsWith("http")) {
            foto = SITE + (foto.startsWith("/") ? "" : "/") + foto;
        }
        return foto;
    }

    private static LocalDate parseData(String txt) {
        if (txt == null || txt.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(txt.substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }

    public static List<JsonNode> resultados(JsonNode raiz) {
        if (raiz == null) {
            return List.of();
        }
        JsonNode r = raiz.get("results");
        return r != null && r.isArray() ? Json.lista(r) : List.of();
    }
}
