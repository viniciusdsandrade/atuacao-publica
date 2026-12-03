package etl.fontes;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Guarda;
import etl.Json;
import etl.Registros.Despesa;
import etl.Registros.Prov;
import etl.Texto;
import tools.jackson.databind.JsonNode;

/** Verba de gabinete da ALERJ, pelos orçamentos mensais do DOCIGP. O remote_id do parlamentar é o id do perfil na ALERJ. */
final class AlerjDespesas {

    static final String FONTE = "alerj-docigp";
    static final String HOST = "docigp.alerj.rj.gov.br";
    static final String API = "https://" + HOST + "/api/v1";
    /** Legislatura de 2023 a 2027 no DOCIGP. */
    static final int LEGISLATURA = 2;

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

    private AlerjDespesas() {
    }

    static void coletar(Contexto ctx, Coleta coleta, List<HistoricoDeputados.Entrada> entradas) throws Exception {
        coleta.obterOpcional(API + "/cost-centers", "docigp/centros-de-custo.json", "application/json", Politica.SEMANAL);
        Coleta.Arquivo primeira = coleta.obterOpcional(API + "/congressmen?page=1", "docigp/parlamentares-1.json",
                "application/json", Politica.SEMANAL);
        int paginasDeParlamentares = ultimaPagina(ctx, primeira);
        for (int p = 2; p <= paginasDeParlamentares; p++) {
            coleta.obterOpcional(API + "/congressmen?page=" + p, "docigp/parlamentares-" + p + ".json",
                    "application/json", Politica.SEMANAL);
        }
        Map<String, String> docigpPorAlerj = parlamentares(ctx, paginasDeParlamentares);
        List<String> ids = new ArrayList<>();
        Set<String> idsEmExercicio = new HashSet<>();
        for (HistoricoDeputados.Entrada e : entradas) {
            if (docigpPorAlerj.containsKey(e.id())) {
                ids.add(e.id());
                if (e.emExercicio()) {
                    idsEmExercicio.add(e.id());
                }
            }
        }
        // A lista de orçamentos vem do mês mais novo para o mais velho, 20 por página: um mês novo desloca todas as
        // páginas. Quando a primeira página renova, as outras renovam junto, e o retrato do deputado fica consistente.
        List<String> falhas = Camara.paraCadaDeputado(ids, id -> {
            Politica politicaP1 = idsEmExercicio.contains(id) ? Politica.SEMANAL : Politica.SE_AUSENTE;
            String base = API + "/congressmen/" + docigpPorAlerj.get(id) + "/legislatures/" + LEGISLATURA + "/budgets?page=";
            Coleta.Arquivo p1 = coleta.obterOpcional(base + 1, arquivoDeOrcamentos(id, 1), "application/json", politicaP1);
            if (p1 == null) {
                return;
            }
            boolean renovada = !p1.capturadoEm().isBefore(ctx.agora());
            int paginas = ultimaPagina(ctx, p1);
            for (int p = 2; p <= paginas; p++) {
                coleta.obterOpcional(base + p, arquivoDeOrcamentos(id, p), "application/json",
                        renovada ? Politica.SEMPRE : Politica.SE_AUSENTE);
            }
        });
        for (String falha : falhas) {
            coleta.falhaParcial("docigp", falha);
        }
    }

    private static String arquivoDeOrcamentos(String id, int pagina) {
        return "docigp/orcamentos/" + id + "-" + pagina + ".json";
    }

    /** Última página de uma listagem paginada do DOCIGP; 1 se a listagem faltar. */
    private static int ultimaPagina(Contexto ctx, Coleta.Arquivo arquivo) {
        if (arquivo == null || arquivo.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arquivo))) {
            return 1;
        }
        JsonNode root = Json.ler(Coleta.caminho(ctx, arquivo));
        int lp = root.path("last_page").asInt(0);
        if (lp == 0) {
            lp = root.path("links").path("pagination").path("last_page").asInt(1);
        }
        return Math.max(1, lp);
    }

    private static JsonNode linhas(JsonNode root) {
        if (root == null) {
            return Json.SAIDA.createArrayNode();
        }
        if (root.has("data") && root.get("data").isArray()) {
            return root.get("data");
        }
        return root.path("rows");
    }

    /** remote_id (id do perfil na ALERJ) para o id do parlamentar no DOCIGP. */
    static Map<String, String> parlamentares(Contexto ctx, int paginas) {
        Map<String, String> mapa = new HashMap<>(IDS_FIXOS);
        for (int p = 1; p <= paginas; p++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alerj", "docigp/parlamentares-" + p + ".json");
            if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                continue;
            }
            for (JsonNode parlamentar : linhas(Json.ler(Coleta.caminho(ctx, arq)))) {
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
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alerj", "docigp/centros-de-custo.json");
        if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
            return centros;
        }
        for (JsonNode centro : linhas(Json.ler(Coleta.caminho(ctx, arq)))) {
            String id = Json.texto(centro, "id");
            if (id != null) {
                centros.put(id, new CentroDeCusto(Json.texto(centro, "code"), Json.texto(centro, "name")));
            }
        }
        return centros;
    }

    /**
     * Despesas de um orçamento mensal do DOCIGP. Só entram lançamentos de centro de custo de despesa; crédito,
     * transporte e devolução de saldo ficam fora. A despesa vem com sinal negativo na fonte e entra positiva.
     * A categoria é o nome do centro de custo, sem o código. CNPJ fica; CPF de pessoa física e endereço não entram.
     */
    static List<Despesa> despesasDoOrcamento(JsonNode orcamento, Map<String, CentroDeCusto> centros, Prov prov) {
        String competencia = Json.texto(orcamento.path("budget"), "date");
        if (competencia == null || competencia.length() < 7) {
            return List.of();
        }
        int ano = Integer.parseInt(competencia.substring(0, 4));
        int mes = Integer.parseInt(competencia.substring(5, 7));
        List<Despesa> despesas = new ArrayList<>();
        for (JsonNode lancamento : orcamento.path("entries")) {
            CentroDeCusto centro = centros.get(Json.texto(lancamento, "cost_center_id"));
            BigDecimal valor = Texto.valor(Json.texto(lancamento, "value"));
            if (centro == null || !centro.despesa() || valor == null) {
                continue;
            }
            JsonNode fornecedor = lancamento.path("provider");
            String documento = Json.texto(fornecedor, "cpf_cnpj");
            String digitos = documento == null ? "" : documento.replaceAll("\\D", "");
            String nome = Json.texto(fornecedor, "name");
            String data = Json.texto(lancamento, "date");
            LocalDate dia = null;
            try {
                dia = data == null || data.length() < 10 ? null : LocalDate.parse(data.substring(0, 10));
            } catch (java.time.format.DateTimeParseException ignorada) {
                // data fora do padrão: o lançamento fica sem data, com ano e mês do orçamento
            }
            despesas.add(new Despesa(dia, ano, mes, semCodigo(centro.nome()),
                    Guarda.semCpf(nome != null ? nome : Json.texto(lancamento, "to")),
                    digitos.length() == 14 ? digitos : null, valor.negate(), Json.texto(lancamento, "document_number"), null, prov));
        }
        return despesas;
    }

    /** "VII - Combustíveis e lubrificantes" vira "Combustíveis e lubrificantes". */
    private static String semCodigo(String nome) {
        return nome == null ? null : nome.replaceFirst("^[IVXL]+(\\.[a-z])?\\s*-\\s*", "").strip();
    }

    /** Despesas de cada deputado, pelas páginas de orçamentos em cache. Um orçamento repetido entre páginas entra uma vez. */
    static Map<String, List<Despesa>> porDeputado(Contexto ctx, List<Alerj.DeputadoBruto> deputados) {
        Map<String, CentroDeCusto> centros = centrosDeCusto(ctx);
        Map<String, List<Despesa>> porDeputado = new HashMap<>();
        int lancamentos = 0;
        for (Alerj.DeputadoBruto d : deputados) {
            Map<String, List<Despesa>> porOrcamento = new LinkedHashMap<>();
            for (int p = 1; ; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, "alerj", arquivoDeOrcamentos(d.id(), p));
                if (arq == null || arq.bytes() == 0 || !Files.exists(Coleta.caminho(ctx, arq))) {
                    break;
                }
                Prov prov = Prov.de(FONTE, arq.url(), arq);
                for (JsonNode orcamento : linhas(Json.ler(Coleta.caminho(ctx, arq)))) {
                    String id = Json.texto(orcamento, "id");
                    if (id != null && !porOrcamento.containsKey(id)) {
                        porOrcamento.put(id, despesasDoOrcamento(orcamento, centros, prov));
                    }
                }
            }
            List<Despesa> todas = new ArrayList<>();
            porOrcamento.values().forEach(todas::addAll);
            if (!todas.isEmpty()) {
                porDeputado.put(d.id(), todas);
                lancamentos += todas.size();
            }
        }
        System.out.println("alerj: " + lancamentos + " lançamentos da verba de gabinete (DOCIGP) em " + porDeputado.size() + " deputados");
        return porDeputado;
    }
}
