package etl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O que a Câmara e o Senado publicam, por parlamentar e por ano, sobre o que o mandato custa além da cota: verba de gabinete,
 * pessoal, moradia e outros gastos (ADR-0192). O subsídio é o mesmo para todos e não passa por aqui.
 */
public final class CustoDoMandato {

    private static final List<String> MESES = List.of("JAN", "FEV", "MAR", "ABR", "MAI", "JUN", "JUL", "AGO", "SET", "OUT", "NOV", "DEZ");
    private static final Pattern PESSOAS = Pattern.compile("^(\\d+) pessoa");
    private static final Pattern CELULA = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL);
    private static final Pattern MARCA = Pattern.compile("<[^>]*>");
    private static final Pattern INFORMACAO = Pattern.compile("class=\"beneficio__info[^\"]*\"[^>]*>(.*?)</(?:a|span)>", Pattern.DOTALL);

    /** A página do deputado é lida desde a legislatura de 2023. */
    public static final int PRIMEIRO_ANO_DA_CAMARA = 2023;
    /** O Senado publica os recursos por senador desde o início da cobertura federal. */
    public static final int PRIMEIRO_ANO_DO_SENADO = 2019;
    private static final Pattern ANO_DA_PAGINA = Pattern.compile("linha-tempo__item--selecionado[^>]*data-ano=\"(\\d{4})\"");
    /** O texto do Senado para o benefício sem uso. É também o que a API devolve quando não tem dado do ano. */
    private static final String SEM_USO = "Não utilizou";

    private CustoDoMandato() {
    }

    /** Derivação da coleta: guarda do HTML só o que o site usa. */
    public static void derivarDaCamara(Path baixado, Path destino, int ano) throws IOException {
        // O download chega compactado quando o servidor compacta.
        try (InputStream entrada = Json.abrir(baixado)) {
            Json.gravar(destino, daCamara(new String(entrada.readAllBytes(), StandardCharsets.UTF_8), ano));
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    /** Um ano de uma pessoa, com a fonte e a data de captura. */
    public static ObjectNode comProveniencia(ObjectNode custo, String casa, String fonteId, Coleta.Arquivo arquivo) {
        ObjectNode registro = Json.SAIDA.createObjectNode().put("casa", casa);
        registro.setAll(custo);
        return registro.put("fonte_id", fonteId).put("url_origem", arquivo.url()).put("capturado_em", arquivo.capturadoEm().toString());
    }

    /** Grava os anos de uma pessoa no normalizado. Sem ano nenhum, não grava. */
    public static void gravar(Path saida, String id, List<ObjectNode> anos) {
        if (!anos.isEmpty()) {
            Json.gravar(saida.resolve("custo").resolve(id + ".json"), Json.arvore(anos));
        }
    }

    /** Os anos de um perfil, das duas casas, do mais antigo ao mais novo. null quando não há nenhum. */
    static ObjectNode doPerfil(Path normalizado, String perfil, Map<String, String> ids, Instant agora) {
        List<JsonNode> anos = new ArrayList<>();
        for (String casa : List.of("camara", "senado")) {
            String id = ids.get(casa);
            Path arquivo = id == null ? null : normalizado.resolve(casa).resolve("custo").resolve(id + ".json");
            if (arquivo != null && Files.exists(arquivo)) {
                anos.addAll(Json.lista(Json.ler(arquivo)));
            }
        }
        if (anos.isEmpty()) {
            return null;
        }
        anos.sort(Comparator.comparingInt((JsonNode a) -> a.path("ano").asInt()).thenComparing(a -> a.path("casa").asString("")));
        ObjectNode doc = Json.SAIDA.createObjectNode().put("id", perfil).put("gerado_em", agora.toString());
        doc.putArray("anos").addAll(anos);
        return doc;
    }

    /** Junta os anos de um período de exercício, do primeiro ano publicado em diante. */
    public static void anos(Set<Integer> anos, LocalDate de, LocalDate ate, int primeiro) {
        for (int ano = Math.max(de.getYear(), primeiro); ano <= ate.getYear(); ano++) {
            anos.add(ano);
        }
    }

    /**
     * Lê a página do deputado de um ano. Vazio quando a Câmara não tem o ano: para ano sem mandato ela entrega a página de
     * outro, sem avisar. Página sem a linha do tempo é recusada, e também a que tem a seção da verba e não tem a tabela:
     * é outra página ou o formato mudou, e a falta não pode virar gasto zero.
     */
    public static ObjectNode daCamara(String html, int ano) {
        Matcher mostrado = ANO_DA_PAGINA.matcher(html);
        if (!mostrado.find()) {
            throw new IllegalArgumentException("página sem a linha do tempo do deputado");
        }
        ObjectNode custo = Json.SAIDA.createObjectNode();
        if (Integer.parseInt(mostrado.group(1)) != ano) {
            return custo;
        }
        String pessoas = beneficio(html, "Pessoal de gabinete");
        Matcher numero = PESSOAS.matcher(pessoas == null ? "" : pessoas);
        Integer quantas = numero.find() ? Integer.valueOf(numero.group(1)) : null;
        int tabela = html.indexOf("id=\"gastomensalverbagabinete\"");
        // Quem passou o ano fora do cargo não tem a seção de recursos, ou ela vem com "0 pessoas" e sem a verba.
        if (tabela < 0 && (quantas == null || quantas == 0)) {
            if (pessoas == null && html.contains("beneficio__titulo\">Pessoal de gabinete")) {
                throw new IllegalArgumentException("página sem a contagem do pessoal de gabinete");
            }
            return custo;
        }
        if (tabela < 0 && html.contains("gastos__titulo\">Verba de gabinete")) {
            throw new IllegalArgumentException("página sem a tabela da verba de gabinete");
        }
        custo.put("ano", ano);
        ArrayNode meses = custo.putArray("verba_de_gabinete");
        // Há ano com pessoal e sem a seção da verba, como o de quem só ficou em janeiro.
        String corpo = tabela < 0 ? "" : html.substring(tabela, Math.max(tabela, html.indexOf("</table>", tabela)));
        Matcher celulas = CELULA.matcher(corpo);
        while (celulas.find()) {
            int mes = MESES.indexOf(texto(celulas.group(1))) + 1;
            if (mes > 0 && celulas.find()) {
                meses.addObject().put("mes", mes).put("valor", reais(texto(celulas.group(1))));
            }
        }
        if (quantas != null) {
            custo.put("pessoas_no_gabinete", quantas.intValue());
        }
        custo.put("auxilio_moradia", beneficio(html, "Auxílio-moradia"));
        custo.put("imovel_funcional", beneficio(html, "Imóvel funcional"));
        return custo;
    }

    /**
     * Lê a resposta de recursos utilizados de um senador em um ano. null quando o Senado não tem o ano: a resposta vem sem
     * ele, ou vem sem pessoal, sem benefício em uso e com todos os valores em zero. É o que a API devolve para o ano sem
     * mandato e para o ano que acabou de começar, e a falta de dado não pode virar "Não utilizou".
     */
    public static ObjectNode doSenado(JsonNode resposta) {
        JsonNode dados = resposta.path("data").path(0);
        if (!dados.path("ano").canConvertToInt() || semDado(dados)) {
            return null;
        }
        ObjectNode custo = Json.SAIDA.createObjectNode().put("ano", dados.path("ano").asInt());
        for (JsonNode local : dados.path("pessoal")) {
            // O rótulo do Senado é "Gabinete" ou "Escritório(s) de Apoio".
            String campo = local.path("local").asString("").startsWith("Gabinete") ? "pessoas_no_gabinete" : "pessoas_nos_escritorios";
            custo.put(campo, local.path("quantidade").asInt());
        }
        for (JsonNode b : dados.path("beneficios")) {
            String campo = switch (b.path("beneficio").asString("")) {
                case "Auxílio-Moradia" -> "auxilio_moradia";
                case "Imóvel Funcional" -> "imovel_funcional";
                default -> null;
            };
            if (campo != null) {
                custo.put(campo, Json.texto(b, "utilizacao"));
            }
        }
        ArrayNode outros = custo.putArray("outros_gastos");
        for (JsonNode g : dados.path("gastosNaoInclusos").path("despesas")) {
            BigDecimal valor = g.path("valor").decimalValue();
            if (valor.signum() != 0) {
                outros.addObject().put("item", Json.texto(g, "recurso")).put("valor", valor);
            }
        }
        return custo;
    }

    /** Sem pessoal, sem benefício em uso e sem valor: o Senado ainda não tem dado do ano. */
    private static boolean semDado(JsonNode dados) {
        if (!dados.path("pessoal").isEmpty()) {
            return false;
        }
        for (JsonNode b : dados.path("beneficios")) {
            if (!SEM_USO.equals(Json.texto(b, "utilizacao"))) {
                return false;
            }
        }
        for (String grupo : List.of("cotas", "gastosNaoInclusos")) {
            for (JsonNode g : dados.path(grupo).path("despesas")) {
                // O valor que não é número conta como ausente: a regra não pode derrubar a leitura do ano.
                if (g.path("valor").isNumber() && g.path("valor").decimalValue().signum() != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Texto da informação que segue o título de um benefício na página da Câmara. */
    private static String beneficio(String html, String titulo) {
        int inicio = html.indexOf("beneficio__titulo\">" + titulo);
        if (inicio < 0) {
            return null;
        }
        Matcher informacao = INFORMACAO.matcher(html);
        return informacao.find(inicio) ? texto(informacao.group(1)) : null;
    }

    private static String texto(String marcacao) {
        return MARCA.matcher(marcacao).replaceAll(" ").replace("&nbsp;", " ").strip().replaceAll("\\s+", " ");
    }

    /** "1.140.033,68" em número. */
    private static BigDecimal reais(String texto) {
        return new BigDecimal(texto.replace(".", "").replace(",", "."));
    }
}
