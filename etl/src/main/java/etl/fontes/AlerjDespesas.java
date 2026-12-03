package etl.fontes;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Guarda;
import etl.Json;
import etl.Registros.Despesa;
import etl.Registros.Prov;
import etl.Texto;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Verba de gabinete da ALERJ, pelos orçamentos mensais do DOCIGP. O remote_id do parlamentar é o id do perfil na ALERJ.
 * Até novembro de 2026, a lista de meses trazia os lançamentos. Em dezembro, eles passaram para um endereço por mês
 * (ADR-0112). As páginas antigas seguem no cache, e o mês que não mudou continua vindo delas.
 */
final class AlerjDespesas {

    static final String FONTE = "alerj-docigp";
    static final String HOST = "docigp.alerj.rj.gov.br";
    static final String API = "https://" + HOST + "/api/v1";
    /** Legislatura de 2023 a 2027 no DOCIGP. */
    static final int LEGISLATURA = 2;
    /** A quem pede application/json, o DOCIGP responde 500 desde 2026-12-02. A quem aceita qualquer tipo, devolve JSON. */
    private static final String ACEITA = "*/*";
    private static final Duration INTERVALO = Duration.ofSeconds(2);
    private static final String CENTROS_DE_CUSTO = "docigp/centros-de-custo.json";
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Mapeamento de deputados em exercício cujo remote_id está nulo na base do DOCIGP:
     * - Rafael Picciani: id ALERJ 344 -> id DOCIGP 131
     * - Lilian Behring: id ALERJ 514 -> id DOCIGP 135
     * - Sarah Poncio: id ALERJ 515 -> id DOCIGP 136
     */
    static final Map<String, String> IDS_FIXOS = Map.of(
            "344", "131",
            "514", "135",
            "515", "136"
    );

    /** Centro de custo do DOCIGP. Código em algarismo romano é despesa; código numérico é movimento da conta. */
    record CentroDeCusto(String codigo, String nome) {
        boolean despesa() {
            return codigo != null && !codigo.matches("\\d+");
        }
    }

    /** Item de uma lista do DOCIGP, com a página do cache de onde veio. */
    record Item(JsonNode no, Coleta.Arquivo pagina) {
    }

    /** Lista paginada no cache: os itens por id, o total que a API informa (negativo sem cópia) e a captura mais antiga. */
    record Lista(Map<String, Item> itens, int total, Instant capturaMaisAntiga) {

        boolean completa() {
            return itens.size() == total;
        }
    }

    /** Mês nas páginas antigas: o número de lançamentos e o dia da última mudança. */
    record MesAntigo(int lancamentos, LocalDate mudouEm) {
    }

    /** Reduz um item da lista aos campos usados. */
    interface Recorte {
        ObjectNode recortar(JsonNode item) throws IOException;
    }

    private AlerjDespesas() {
    }

    static void coletar(Contexto ctx, Coleta coleta, List<HistoricoDeputados.Entrada> entradas) throws Exception {
        ctx.http().respeitar(HOST, INTERVALO);
        coleta.obterDerivado(API + "/cost-centers", CENTROS_DE_CUSTO, ACEITA, Politica.SEMANAL,
                pagina(1, false, centro -> recortar(centro, "id", "code", "name")));
        int paginas = 1;
        for (int p = 1; p <= paginas; p++) {
            Coleta.Arquivo arq = coleta.obterDerivado(API + "/congressmen?page=" + p, arquivoDeParlamentares(p), ACEITA,
                    Politica.SEMANAL_EM_LISTA, pagina(p, false, parlamentar -> recortar(parlamentar, "id", "remote_id")));
            paginas = Math.max(paginas, ultimaPagina(ctx, arq));
        }
        Map<String, String> docigpPorAlerj = parlamentares(ctx, paginas);
        List<String> ids = new ArrayList<>();
        // A fonte publica o mês meses depois do fim dele: a lista de quem saiu segue renovando (ADR-0114).
        Set<String> acompanhados = new HashSet<>();
        for (HistoricoDeputados.Entrada e : entradas) {
            if (docigpPorAlerj.containsKey(e.id())) {
                ids.add(e.id());
                if (e.acompanhado(ctx.hoje())) {
                    acompanhados.add(e.id());
                }
            }
        }
        List<String> falhas = Camara.paraCadaDeputado(ids,
                id -> coletarMeses(ctx, coleta, id, docigpPorAlerj.get(id), acompanhados.contains(id)));
        for (String falha : falhas) {
            coleta.falhaParcial("docigp", falha);
        }
    }

    /**
     * Lista de meses do deputado e os lançamentos dos meses que mudaram. A lista traz 10 meses por página, do mais novo
     * para o mais velho: um mês novo desloca todas as páginas, e por isso elas renovam no mesmo dia. A lista que ficou
     * incompleta renova na execução seguinte.
     */
    private static void coletarMeses(Contexto ctx, Coleta coleta, String id, String docigp, boolean acompanhado) throws Exception {
        String base = API + "/congressmen/" + docigp + "/legislatures/" + LEGISLATURA + "/budgets";
        Map<String, MesAntigo> antigos = new HashMap<>();
        Set<Coleta.Arquivo> paginasAntigas = new LinkedHashSet<>();
        orcamentosAntigos(ctx, id).forEach((mes, orcamento) -> {
            antigos.put(mes, new MesAntigo(orcamento.no().path("entries").size(), dia(Json.texto(orcamento.no(), "updated_at"))));
            paginasAntigas.add(orcamento.pagina());
        });
        for (Coleta.Arquivo pagina : paginasAntigas) {
            // A página antiga segue em uso e continua no cursor. A cópia vale sempre: a API não devolve mais esse conteúdo.
            coleta.obterOpcional(pagina.url(), relativo(pagina), ACEITA, Politica.SE_AUSENTE);
        }
        Lista emCache = lista(ctx, p -> arquivoDeMeses(id, p));
        boolean semMeses = antigos.isEmpty() && emCache.itens().isEmpty();
        Politica politica = Politica.SEMPRE;
        if (emCache.completa()) {
            politica = acompanhado ? Politica.SEMANAL_EM_LISTA : Politica.SE_AUSENTE;
        }
        int paginas = 1;
        for (int p = 1; p <= paginas; p++) {
            Coleta.Arquivo arq = coleta.obterDerivado(base + "?congressmanBudgetsPage=" + p, arquivoDeMeses(id, p), ACEITA, politica,
                    pagina(p, semMeses, mes -> recortar(mes, "id", "year", "month", "entries_count", "updated_at")));
            if (arq == null) {
                return;
            }
            JsonNode conteudo = Json.ler(Coleta.caminho(ctx, arq));
            paginas = conteudo.path("last_page").asInt(1);
            for (JsonNode mes : conteudo.path("data")) {
                coletarLancamentos(ctx, coleta, base, mes, arq.capturadoEm(), antigos.get(Json.texto(mes, "id")));
            }
        }
    }

    private static void coletarLancamentos(Contexto ctx, Coleta coleta, String base, JsonNode mes, Instant listadoEm,
                                           MesAntigo antigo) throws Exception {
        String id = Json.texto(mes, "id");
        int informados = mes.path("entries_count").asInt(-1);
        LocalDate mudouEm = dia(Json.texto(mes, "updated_at"));
        Lista emCache = lista(ctx, p -> arquivoDeLancamentos(id, p));
        boolean semCopia = emCache.total() < 0;
        if (semCopia && (antigo == null ? informados == 0 : antigo.equals(new MesAntigo(informados, mudouEm)))) {
            return;
        }
        Politica politica = emDia(emCache, informados, mudouEm, listadoEm) ? Politica.SE_AUSENTE : Politica.SEMPRE;
        int paginas = 1;
        for (int p = 1; p <= paginas; p++) {
            Coleta.Arquivo arq = coleta.obterDerivado(base + "/" + id + "/entries?entriesPage=" + p, arquivoDeLancamentos(id, p), ACEITA,
                    politica, pagina(p, informados == 0, AlerjDespesas::recortarLancamento));
            if (arq == null) {
                return;
            }
            paginas = ultimaPagina(ctx, arq);
        }
    }

    /**
     * Lançamentos em dia: a cópia está completa e é de depois da última mudança do mês. A fonte informa só o dia da
     * mudança, no horário dela, e por isso a captura do dia seguinte ainda não basta. Com outro número de lançamentos, a
     * cópia só vale se é de depois da lista.
     */
    static boolean emDia(Lista emCache, int informados, LocalDate mudouEm, Instant listadoEm) {
        if (!emCache.completa() || mudouEm == null) {
            return false;
        }
        boolean depoisDaMudanca = LocalDate.ofInstant(emCache.capturaMaisAntiga(), ZoneOffset.UTC).isAfter(mudouEm.plusDays(1));
        return depoisDaMudanca && (emCache.total() == informados || !emCache.capturaMaisAntiga().isBefore(listadoEm));
    }

    /**
     * Página de uma lista, só com os campos usados. A resposta que não é JSON, que é de outra página, que veio vazia sem
     * poder ou que perdeu um campo não troca a cópia: vale a anterior, e a fonte fica parcial.
     */
    static Coleta.Derivacao pagina(int numero, boolean podeSerVazia, Recorte recorte) {
        return (baixado, destino) -> {
            JsonNode resposta;
            try {
                resposta = Json.ler(baixado);
            } catch (RuntimeException e) {
                throw new IOException("a resposta do DOCIGP não é JSON", e);
            }
            JsonNode itens = resposta.path("data");
            if (!itens.isArray() || resposta.path("current_page").asInt() != numero || itens.isEmpty() && !podeSerVazia) {
                throw new IOException("a resposta do DOCIGP não é a página " + numero + " da lista, com " + itens.size() + " itens");
            }
            ObjectNode pagina = recortar(resposta, "current_page", "last_page", "total");
            ArrayNode recortados = pagina.putArray("data");
            for (JsonNode item : itens) {
                recortados.add(recorte.recortar(item));
            }
            Json.gravar(destino, pagina);
        };
    }

    private static ObjectNode recortar(JsonNode item, String... campos) throws IOException {
        ObjectNode recorte = Json.SAIDA.createObjectNode();
        for (String campo : campos) {
            if (!item.has(campo)) {
                throw new IOException("a resposta do DOCIGP não tem o campo " + campo);
            }
            recorte.set(campo, item.get(campo));
        }
        return recorte;
    }

    /** Lançamento na forma das páginas antigas. Do fornecedor, só o nome e o CNPJ: CPF e endereço não vão para o cache. */
    static ObjectNode recortarLancamento(JsonNode lancamento) throws IOException {
        ObjectNode recorte = recortar(lancamento, "id", "date", "value", "cost_center_id", "to", "document_number");
        recorte.putObject("provider")
                .put("name", Json.texto(lancamento, "provider_name"))
                .put("cpf_cnpj", cnpj(Json.texto(lancamento, "provider_cpf_cnpj")));
        return recorte;
    }

    private static String arquivoDeParlamentares(int pagina) {
        return "docigp/deputados-" + pagina + ".json";
    }

    /** Página antiga, com os lançamentos dentro de cada mês. */
    private static String arquivoDeOrcamentos(String id, int pagina) {
        return "docigp/orcamentos/" + id + "-" + pagina + ".json";
    }

    private static String arquivoDeMeses(String id, int pagina) {
        return "docigp/meses/" + id + "/" + pagina + ".json";
    }

    private static String arquivoDeLancamentos(String mes, int pagina) {
        return "docigp/lancamentos/" + mes + "-" + pagina + ".json";
    }

    /** Caminho do arquivo dentro da pasta da fonte: raw/alerj/docigp/x.json → docigp/x.json. */
    private static String relativo(Coleta.Arquivo arquivo) {
        return arquivo.caminho().substring("raw/alerj/".length());
    }

    private static Coleta.Arquivo noCache(Contexto ctx, String caminho) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alerj", caminho);
        return arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq)) ? null : arq;
    }

    /** Última página da lista; 1 se a página faltar. */
    private static int ultimaPagina(Contexto ctx, Coleta.Arquivo arquivo) {
        return arquivo == null ? 1 : Json.ler(Coleta.caminho(ctx, arquivo)).path("last_page").asInt(1);
    }

    /** Itens de uma página: "data" no formato novo e "rows" nas cópias de antes dele. */
    private static JsonNode itens(JsonNode pagina) {
        return pagina.has("data") ? pagina.get("data") : pagina.path("rows");
    }

    private static Lista lista(Contexto ctx, IntFunction<String> caminhoDaPagina) {
        Map<String, Item> itens = new LinkedHashMap<>();
        int total = -1;
        Instant maisAntiga = null;
        int paginas = 1;
        for (int p = 1; p <= paginas; p++) {
            Coleta.Arquivo arq = noCache(ctx, caminhoDaPagina.apply(p));
            if (arq == null) {
                break;
            }
            JsonNode conteudo = Json.ler(Coleta.caminho(ctx, arq));
            paginas = conteudo.path("last_page").asInt(1);
            total = p == 1 ? conteudo.path("total").asInt(-1) : total;
            maisAntiga = maisAntiga == null || arq.capturadoEm().isBefore(maisAntiga) ? arq.capturadoEm() : maisAntiga;
            for (JsonNode item : conteudo.path("data")) {
                itens.putIfAbsent(Json.texto(item, "id"), new Item(item, arq));
            }
        }
        return new Lista(itens, total, maisAntiga);
    }

    /**
     * Meses das páginas antigas do deputado, por id. Um mês repetido entre páginas entra uma vez. O mês sem o campo dos
     * lançamentos veio do formato novo e não serve de base.
     */
    private static Map<String, Item> orcamentosAntigos(Contexto ctx, String id) {
        Map<String, Item> orcamentos = new LinkedHashMap<>();
        for (int p = 1; ; p++) {
            Coleta.Arquivo arq = noCache(ctx, arquivoDeOrcamentos(id, p));
            if (arq == null) {
                return orcamentos;
            }
            for (JsonNode orcamento : itens(Json.ler(Coleta.caminho(ctx, arq)))) {
                if (orcamento.has("entries")) {
                    orcamentos.putIfAbsent(Json.texto(orcamento, "id"), new Item(orcamento, arq));
                }
            }
        }
    }

    /** remote_id (id do perfil na ALERJ) para o id do parlamentar no DOCIGP. */
    static Map<String, String> parlamentares(Contexto ctx, int paginas) {
        Map<String, String> mapa = new HashMap<>(IDS_FIXOS);
        for (int p = 1; p <= paginas; p++) {
            Coleta.Arquivo arq = noCache(ctx, arquivoDeParlamentares(p));
            if (arq == null) {
                continue;
            }
            for (JsonNode parlamentar : Json.ler(Coleta.caminho(ctx, arq)).path("data")) {
                String alerj = Json.texto(parlamentar, "remote_id");
                String docigp = Json.texto(parlamentar, "id");
                if (alerj != null && docigp != null) {
                    mapa.put(alerj, docigp);
                }
            }
        }
        return mapa;
    }

    /** Centros de custo por id, da cópia em cache. */
    private static Map<String, CentroDeCusto> centrosDeCusto(Contexto ctx) {
        Map<String, CentroDeCusto> centros = new HashMap<>();
        Coleta.Arquivo arq = noCache(ctx, CENTROS_DE_CUSTO);
        if (arq == null) {
            return centros;
        }
        for (JsonNode centro : itens(Json.ler(Coleta.caminho(ctx, arq)))) {
            String id = Json.texto(centro, "id");
            if (id != null) {
                centros.put(id, new CentroDeCusto(Json.texto(centro, "code"), Json.texto(centro, "name")));
            }
        }
        return centros;
    }

    /** Despesas de um mês das páginas antigas. */
    static List<Despesa> despesasDoOrcamento(JsonNode orcamento, Map<String, CentroDeCusto> centros, Prov prov) {
        LocalDate competencia = dia(Json.texto(orcamento.path("budget"), "date"));
        if (competencia == null) {
            return List.of();
        }
        List<Despesa> despesas = new ArrayList<>();
        for (JsonNode lancamento : orcamento.path("entries")) {
            Despesa despesa = despesa(lancamento, competencia.getYear(), competencia.getMonthValue(), centros, prov);
            if (despesa != null) {
                despesas.add(despesa);
            }
        }
        return despesas;
    }

    /**
     * Despesa de um lançamento; nula quando o centro de custo não é de despesa: crédito, transporte e devolução de saldo
     * ficam fora. A despesa vem com sinal negativo na fonte e entra positiva. A categoria é o nome do centro de custo, sem
     * o código. CNPJ fica; CPF de pessoa física e endereço não entram.
     */
    private static Despesa despesa(JsonNode lancamento, int ano, int mes, Map<String, CentroDeCusto> centros, Prov prov) {
        CentroDeCusto centro = centros.get(Json.texto(lancamento, "cost_center_id"));
        BigDecimal valor = Texto.valor(Json.texto(lancamento, "value"));
        if (centro == null || !centro.despesa() || valor == null) {
            return null;
        }
        JsonNode fornecedor = lancamento.path("provider");
        String nome = Json.texto(fornecedor, "name");
        return new Despesa(dia(Json.texto(lancamento, "date")), ano, mes, semCodigo(centro.nome()),
                Guarda.semCpf(nome != null ? nome : Json.texto(lancamento, "to")),
                cnpj(Json.texto(fornecedor, "cpf_cnpj")), valor.negate(), Json.texto(lancamento, "document_number"), null, prov);
    }

    /** Só os dígitos do CNPJ; nulo quando o documento é outro. */
    private static String cnpj(String documento) {
        String digitos = documento == null ? "" : documento.replaceAll("\\D", "");
        return digitos.length() == 14 ? digitos : null;
    }

    /** Dia de uma data da fonte: 2026-06-30, com ou sem hora, ou 30/06/2026. Nulo fora desses formatos. */
    private static LocalDate dia(String texto) {
        if (texto == null || texto.length() < 10) {
            return null;
        }
        String data = texto.substring(0, 10);
        try {
            return data.indexOf('/') > 0 ? LocalDate.parse(data, DATA_BR) : LocalDate.parse(data);
        } catch (DateTimeException ignorada) {
            return null;
        }
    }

    /** "VII - Combustíveis e lubrificantes" vira "Combustíveis e lubrificantes". */
    private static String semCodigo(String nome) {
        return nome == null ? null : nome.replaceFirst("^[IVXL]+(\\.[a-z])?\\s*-\\s*", "").strip();
    }

    /** Despesas de cada deputado, pelas cópias em cache. */
    static Map<String, List<Despesa>> porDeputado(Contexto ctx, List<Alerj.DeputadoBruto> deputados) {
        Map<String, CentroDeCusto> centros = centrosDeCusto(ctx);
        Map<String, List<Despesa>> porDeputado = new HashMap<>();
        int lancamentos = 0;
        for (Alerj.DeputadoBruto d : deputados) {
            List<Despesa> todas = new ArrayList<>();
            porMes(ctx, d.id(), centros).values().forEach(todas::addAll);
            if (!todas.isEmpty()) {
                porDeputado.put(d.id(), todas);
                lancamentos += todas.size();
            }
        }
        System.out.println("alerj: " + lancamentos + " lançamentos da verba de gabinete (DOCIGP) em " + porDeputado.size() + " deputados");
        return porDeputado;
    }

    /**
     * Despesas do deputado por mês. As páginas antigas são a base, e o mês com os lançamentos completos no formato novo
     * substitui o delas. O mês que a fonte tirou da lista sai: a lista incompleta ou vazia não tira nenhum.
     */
    static Map<String, List<Despesa>> porMes(Contexto ctx, String id, Map<String, CentroDeCusto> centros) {
        Map<String, List<Despesa>> porMes = new LinkedHashMap<>();
        orcamentosAntigos(ctx, id).forEach((mes, orcamento) ->
                porMes.put(mes, despesasDoOrcamento(orcamento.no(), centros, prov(orcamento.pagina()))));
        Lista meses = lista(ctx, p -> arquivoDeMeses(id, p));
        meses.itens().forEach((idDoMes, mes) -> {
            Lista lancamentos = lista(ctx, p -> arquivoDeLancamentos(idDoMes, p));
            if (!lancamentos.completa()) {
                return;
            }
            int ano = Json.inteiro(mes.no(), "year");
            int numeroDoMes = Json.inteiro(mes.no(), "month");
            List<Despesa> despesas = new ArrayList<>();
            for (Item lancamento : lancamentos.itens().values()) {
                Despesa despesa = despesa(lancamento.no(), ano, numeroDoMes, centros, prov(lancamento.pagina()));
                if (despesa != null) {
                    despesas.add(despesa);
                }
            }
            porMes.put(idDoMes, despesas);
        });
        if (meses.completa() && !meses.itens().isEmpty()) {
            porMes.keySet().retainAll(meses.itens().keySet());
        }
        return porMes;
    }

    private static Prov prov(Coleta.Arquivo arquivo) {
        return Prov.de(FONTE, arquivo.url(), arquivo);
    }
}
