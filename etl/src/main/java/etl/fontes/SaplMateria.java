package etl.fontes;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Json;
import etl.Registros;
import etl.Registros.FonteUsada;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Texto;

/**
 * Utilitário compartilhado para coleta e normalização de proposições legislativas
 * em casas legislativas que utilizam a API REST do SAPL 3 (ALPB, ALEAM, ALEAL, ALERO, ALEPI, etc.).
 */
public final class SaplMateria {

    private static final String JSON = "application/json";
    private static final int PAGINA = 100;
    /** Pasta das listas de matérias no cache. O dia de rodízio é o da pasta, igual para todas as listas (ADR-0063). */
    private static final String MATERIAS = "materias";
    private static final int LIMITE_DE_PAGINAS = 50;
    /** Tipos de autor da casa. O tipo "Parlamentar" separa o deputado da comissão, da frente e do órgão de mesmo object_id. */
    static final String TIPOS_AUTOR = "tipos-autor.json";
    private static final Pattern AUTOR_NA_URL = Pattern.compile("[?&]autores=(\\d+)(?:&|$)");

    private SaplMateria() {
    }

    public static List<Integer> anosLegislatura(LocalDate inicio, LocalDate fim, LocalDate hoje) {
        int anoIni = inicio.getYear();
        int anoLimite = Math.min(fim.getYear(), hoje.getYear());
        List<Integer> anos = new ArrayList<>();
        for (int a = anoIni; a <= anoLimite; a++) {
            anos.add(a);
        }
        return anos;
    }

    public static void fetchTipos(Coleta coleta, String apiUrl) throws IOException, InterruptedException {
        coleta.obterOuVazio(apiUrl + "/materia/tipomaterialegislativa/?page_size=" + PAGINA + "&format=json",
                "tipos-materia.json", JSON, Politica.SEMANAL);
        coleta.obterOpcional(apiUrl + "/base/tipoautor/?page_size=" + PAGINA + "&format=json", TIPOS_AUTOR, JSON, Politica.SEMANAL);
    }

    public static void fetchAutorEMaterias(Contexto ctx, Coleta coleta, String apiUrl, int parlamentarId, List<Integer> anos)
            throws Exception {
        // Sob carga, o SAPL responde 404 a página que existe. O 404 conta como falha, e o arquivo volta na execução seguinte:
        // guardado vazio, fecharia a lista de um ano fechado para sempre (ADR-0120).
        String caminhoAutor = "autores/" + parlamentarId + ".json";
        coleta.obterOpcional(apiUrl + "/base/autor/?object_id=" + parlamentarId + "&format=json", caminhoAutor, JSON,
                semVazio(ctx, coleta, caminhoAutor, Politica.SEMANAL));
        String autorId = autorDoParlamentar(ctx, coleta.fonte(), String.valueOf(parlamentarId));
        if (autorId == null) {
            return;
        }
        for (int ano : anos) {
            // A lista vem por tipo e número: a matéria nova desloca as seguintes. As páginas renovam juntas: no rodízio, ou já,
            // quando as cópias em cache são de coletas diferentes, como no piloto municipal (ADR-0067 e ADR-0120).
            String caminhoBase = MATERIAS + "/" + parlamentarId + "-" + ano;
            Politica politica = Sapl.politicaDaLista(Sapl.capturasDaLista(ctx, coleta.fonte(), caminhoBase), MATERIAS,
                    Politica.porAnoSemanalEmLista(ano, ctx.hoje()), ctx.agora());
            for (int p = 1; p <= LIMITE_DE_PAGINAS; p++) {
                String url = apiUrl + "/materia/materialegislativa/?autores=" + autorId + "&ano=" + ano
                        + "&page_size=" + PAGINA + "&page=" + p + "&format=json";
                String caminho = caminhoBase + "-p" + p + ".json";
                Coleta.Arquivo arq = coleta.obterOpcional(url, caminho, JSON, semVazio(ctx, coleta, caminho, politica));
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq)) || !temProxima(Json.ler(Coleta.caminho(ctx, arq)))) {
                    break;
                }
            }
        }
    }

    /** Arquivo que a coleta anterior guardou vazio, por um 404: renova já. Pela política, no ano fechado, ficaria vazio. */
    private static Politica semVazio(Contexto ctx, Coleta coleta, String caminho, Politica politica) {
        Coleta.Arquivo anterior = Coleta.metadados(ctx, coleta.fonte(), caminho);
        return anterior != null && anterior.bytes() == 0 ? Politica.SEMPRE : politica;
    }

    /** A página indica a seguinte: em pagination.links.next no SAPL 3, ou em next no formato antigo da API. */
    static boolean temProxima(JsonNode pagina) {
        return pagina != null && (Json.texto(pagina.path("pagination").path("links"), "next") != null
                || Json.texto(pagina, "next") != null);
    }

    /** Autor do parlamentar, pelos arquivos em cache: base/autor do parlamentar e os tipos de autor da casa. */
    static String autorDoParlamentar(Contexto ctx, String fonte, String parlamentarId) {
        return autorId(lerEmCache(ctx, fonte, "autores/" + parlamentarId + ".json"), parlamentarId,
                tipoParlamentar(lerEmCache(ctx, fonte, TIPOS_AUTOR)));
    }

    /**
     * A consulta base/autor/?object_id= traz todo autor com aquele número: o parlamentar, e também a comissão, a frente
     * ou o órgão de mesmo object_id. Vale o autor do tipo "Parlamentar". Sem esse tipo, só o candidato único (ADR-0120).
     */
    static String autorId(JsonNode raiz, String parlamentarId, String tipoParlamentar) {
        List<JsonNode> candidatos = new ArrayList<>();
        for (JsonNode a : resultados(raiz)) {
            if (parlamentarId.equals(Json.texto(a, "object_id"))) {
                candidatos.add(a);
            }
        }
        if (tipoParlamentar == null) {
            return candidatos.size() == 1 ? Json.texto(candidatos.getFirst(), "id") : null;
        }
        for (JsonNode a : candidatos) {
            if (tipoParlamentar.equals(Json.texto(a, "tipo"))) {
                return Json.texto(a, "id");
            }
        }
        return null;
    }

    /** Id do tipo de autor "Parlamentar" em base/tipoautor, ou nulo. Bancada, bloco e frente parlamentar são outros tipos. */
    static String tipoParlamentar(JsonNode tiposAutor) {
        for (JsonNode t : resultados(tiposAutor)) {
            if ("PARLAMENTAR".equals(Texto.normalizarNome(Json.texto(t, "descricao")))) {
                return Json.texto(t, "id");
            }
        }
        return null;
    }

    /** Diz se a página de matérias é a do autor: a de outro autor, de antes da correção, fica fora. */
    static boolean doAutor(Coleta.Arquivo pagina, String autorId) {
        Matcher m = AUTOR_NA_URL.matcher(pagina.url());
        return m.find() && m.group(1).equals(autorId);
    }

    private static JsonNode lerEmCache(Contexto ctx, String fonte, String caminho) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, fonte, caminho);
        return arq == null || !Files.exists(Coleta.caminho(ctx, arq)) ? null : Json.ler(Coleta.caminho(ctx, arq));
    }

    public static Map<String, String[]> carregarTipos(Contexto ctx, String fonte) {
        Coleta.Arquivo arqTipos = Coleta.metadados(ctx, fonte, "tipos-materia.json");
        Map<String, String[]> tipos = new HashMap<>();
        if (arqTipos != null && Files.exists(Coleta.caminho(ctx, arqTipos))) {
            JsonNode raiz = Json.ler(Coleta.caminho(ctx, arqTipos));
            for (JsonNode t : resultados(raiz)) {
                String id = Json.texto(t, "id");
                if (id != null) {
                    tipos.put(id, new String[] { Json.texto(t, "sigla"), Json.texto(t, "descricao") });
                }
            }
        }
        return tipos;
    }

    public static List<Proposicao> normalizarProposicoes(Contexto ctx, String fonte, String fonteProposicoesId,
                                                         String siteUrl, int parlamentarId, List<Integer> anos,
                                                         Map<String, String[]> tipos,
                                                         Map<String, List<FonteUsada>> fontesUsadas) {
        List<Proposicao> proposicoes = new ArrayList<>();
        List<FonteUsada> usadas = new ArrayList<>();
        String autorId = autorDoParlamentar(ctx, fonte, String.valueOf(parlamentarId));
        if (autorId == null) {
            return proposicoes;
        }
        // A matéria que mudou de página entre duas coletas aparece nas duas: entra uma vez.
        Set<String> vistas = new HashSet<>();

        for (int ano : anos) {
            String caminhoBase = MATERIAS + "/" + parlamentarId + "-" + ano;
            for (int p = 1; p <= LIMITE_DE_PAGINAS; p++) {
                Coleta.Arquivo arq = Coleta.metadados(ctx, fonte, caminhoBase + "-p" + p + ".json");
                if (arq == null || !Files.exists(Coleta.caminho(ctx, arq)) || !doAutor(arq, autorId)) {
                    break;
                }
                JsonNode pagNode = Json.ler(Coleta.caminho(ctx, arq));
                List<JsonNode> materias = resultados(pagNode);
                for (JsonNode m : materias) {
                    String idMateria = Json.texto(m, "id");
                    if (idMateria == null || !vistas.add(idMateria)) {
                        continue;
                    }
                    String[] tipo = tipos.get(Json.texto(m, "tipo"));
                    String siglaTipo = tipo != null ? tipo[0] : Json.texto(m, "tipo_descricao");
                    String descTipo = tipo != null ? tipo[1] : (siglaTipo != null ? siglaTipo : "Matéria");
                    String numeroStr = Json.texto(m, "numero");
                    String anoStr = Json.texto(m, "ano");
                    String identificacao = primeiro(Json.texto(m, "__str__"),
                            descTipo + " nº " + numeroStr + " de " + anoStr);

                    Boolean emTramitacao = m.path("em_tramitacao").isBoolean() ? m.path("em_tramitacao").asBoolean() : null;
                    String situacao = primeiro(Json.texto(m, "resultado"),
                            emTramitacao == null ? null : (emTramitacao ? "Em tramitação" : "Tramitação encerrada"));

                    String dataApresentacao = Json.texto(m, "data_apresentacao");
                    String urlTexto = urlValida(Json.texto(m, "texto_original"));

                    String urlMateria = siteUrl + "/materia/" + idMateria;
                    Prov prov = Prov.de(fonteProposicoesId, urlMateria, arq);

                    proposicoes.add(new Proposicao(idMateria, siglaTipo, Json.inteiro(m, "numero"),
                            Json.inteiro(m, "ano"), identificacao, Json.texto(m, "ementa"), situacao, List.of(),
                            dataApresentacao, null, null, urlTexto, prov));
                }
                usadas.add(FonteUsada.de(fonteProposicoesId, arq));
                if (!temProxima(pagNode)) {
                    break;
                }
            }
        }

        if (!usadas.isEmpty() && fontesUsadas != null) {
            proposicoes.sort(Comparator.comparing((Proposicao pr) -> pr.dataApresentacao() == null ? "" : pr.dataApresentacao()).reversed());
            fontesUsadas.put("proposicoes", usadas);
        }

        return proposicoes;
    }

    /**
     * Fontes dos blocos do deputado. As proposições citam as páginas da API que a normalização leu, como no piloto
     * municipal, e não uma fonte por matéria: com todas as páginas, o perfil passaria de milhares de fontes (ADR-0120).
     */
    public static Map<String, List<FonteUsada>> fontesDosBlocos(JsonNode blocos, Map<String, List<FonteUsada>> declaradas) {
        Map<String, List<FonteUsada>> fontes = Registros.fontesDosBlocos(blocos);
        fontes.putAll(declaradas);
        return fontes;
    }

    public static List<JsonNode> resultados(JsonNode raiz) {
        if (raiz == null) {
            return List.of();
        }
        JsonNode r = raiz.get("results");
        return r != null && r.isArray() ? Json.lista(r) : List.of();
    }

    private static String urlValida(String texto) {
        return texto != null && texto.startsWith("http") ? texto : null;
    }

    private static String primeiro(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }
}
