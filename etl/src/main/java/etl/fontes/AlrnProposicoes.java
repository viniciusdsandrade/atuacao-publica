package etl.fontes;

import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import etl.Coleta;
import etl.Coleta.Politica;
import etl.Contexto;
import etl.Guarda;
import etl.Json;
import etl.Ligacao;
import etl.Registros.Proposicao;
import etl.Registros.Prov;
import etl.Texto;
import tools.jackson.databind.JsonNode;

/**
 * Proposições da ALRN na 63ª legislatura, pela API de transparência do e-Legis (ADR-0080).
 * Cada processo traz a propositura (tipo, número e ano), a ementa, a data de entrada e a iniciativa, com o deputado autor.
 * O endpoint de parlamentar da API traz CPF e data de nascimento: a coleta não o chama.
 */
final class AlrnProposicoes {

    static final String FONTE = "alrn-elegis";
    static final String API = "https://api-transparencialegislativa.al.rn.leg.br/elegis-api-transp-legislativa/";
    static final int POR_PAGINA = 200;
    static final int MAX_PAGINAS = 400;
    static final LocalDate INICIO = LocalDate.of(2023, 2, 1);

    /** Tipos legislativos: emenda constitucional, leis e resoluções (inclusive a de título honorífico). */
    static final Set<String> TIPOS = Set.of("PEC", "PLC", "PL", "PDL", "PRES", "PRTH");

    private AlrnProposicoes() {
    }

    static void coletar(Contexto ctx, Coleta coleta) throws Exception {
        // A lista vem da entrada mais nova para a mais velha: um processo novo desloca as páginas, que renovam juntas.
        Coleta.Arquivo primeira = coleta.obterOpcional(url(ctx, 0), caminho(0), "application/json", Politica.SEMANAL_EM_LISTA);
        if (primeira == null || !Files.exists(Coleta.caminho(ctx, primeira))) {
            return;
        }
        int total = Json.ler(Coleta.caminho(ctx, primeira)).path("total").asInt();
        int paginas = Math.min(MAX_PAGINAS, (total + POR_PAGINA - 1) / POR_PAGINA);
        for (int p = 1; p < paginas && !coleta.orcamentoExaurido(); p++) {
            coleta.obterOpcional(url(ctx, p), caminho(p), "application/json", Politica.SEMANAL_EM_LISTA);
        }
        // A situação só sai na tramitação de cada processo (ADR-0088). Do mais novo para o mais velho; cada arquivo renova
        // uma vez por semana, no seu dia de rodízio, e a carga inicial se espalha pelas execuções.
        for (long id : idsLegislativos(ctx)) {
            if (coleta.orcamentoExaurido()) {
                break;
            }
            coleta.obterOpcional(API + "processo/" + id + "/tramitacao", caminhoDaTramitacao(id), "application/json", Politica.SEMANAL);
        }
    }

    /** Ids dos processos de tipo legislativo das listas em cache, na ordem da lista (do mais novo para o mais velho). */
    static List<Long> idsLegislativos(Contexto ctx) {
        List<Long> ids = new ArrayList<>();
        for (int p = 0; p < MAX_PAGINAS; p++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alrn", caminho(p));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                break;
            }
            for (JsonNode item : Json.ler(Coleta.caminho(ctx, arq)).path("dados")) {
                if (proposicao(item, null) != null) {
                    ids.add(item.get("id").asLong());
                }
            }
        }
        return ids;
    }

    /** Situação do processo: a da tramitação mais recente, a primeira da lista. Nula sem a tramitação em cache. */
    static String situacao(Contexto ctx, String idFonte) {
        Coleta.Arquivo arq = Coleta.metadados(ctx, "alrn", caminhoDaTramitacao(Long.parseLong(idFonte)));
        if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
            return null;
        }
        JsonNode lista = Json.ler(Coleta.caminho(ctx, arq));
        JsonNode primeira = lista.isArray() && !lista.isEmpty() ? lista.get(0) : null;
        return primeira == null ? null : Texto.semEntidades(Json.texto(primeira.path("situacaoProcesso"), "nome"));
    }

    private static String caminhoDaTramitacao(long id) {
        return "tramitacoes/" + id + ".json";
    }

    static Map<String, List<Proposicao>> porDeputado(Contexto ctx, AutoriaPorNome autoria) {
        Map<String, List<Proposicao>> porDeputado = new LinkedHashMap<>();
        Set<String> vistas = new LinkedHashSet<>();
        Set<String> semPerfil = new LinkedHashSet<>();
        Ligacao ligacao = new Ligacao(FONTE, "proposicoes");
        int autorias = 0;
        for (int p = 0; p < MAX_PAGINAS; p++) {
            Coleta.Arquivo arq = Coleta.metadados(ctx, "alrn", caminho(p));
            if (arq == null || !Files.exists(Coleta.caminho(ctx, arq))) {
                break;
            }
            Prov prov = Prov.de(FONTE, arq.url(), arq);
            for (JsonNode item : Json.ler(Coleta.caminho(ctx, arq)).path("dados")) {
                Proposicao base = proposicao(item, prov);
                if (base == null || !vistas.add(base.idFonte())) {
                    continue;
                }
                JsonNode parlamentar = item.path("iniciativa").path("parlamentar");
                String nome = Json.texto(parlamentar, "nomeParlamentar");
                if (nome == null) {
                    continue;
                }
                String id = ligacao.contar(base.dataApresentacao(), autoria.id(nome));
                if (id == null) {
                    semPerfil.add(nome);
                    continue;
                }
                String situacao = situacao(ctx, base.idFonte());
                porDeputado.computeIfAbsent(id, k -> new ArrayList<>()).add(situacao == null ? base : new Proposicao(base.idFonte(),
                        base.tipo(), base.numero(), base.ano(), base.identificacao(), base.ementa(), situacao, base.temas(),
                        base.dataApresentacao(), base.ordemAssinatura(), base.proponente(), base.urlTexto(), base.prov()));
                autorias++;
            }
        }
        porDeputado.values().forEach(lista -> lista.sort(Comparator.comparing(
                (Proposicao p) -> p.dataApresentacao() == null ? "" : p.dataApresentacao()).reversed().thenComparing(Proposicao::idFonte)));
        ligacao.gravar(ctx, "alrn");
        System.out.println("alrn: " + vistas.size() + " proposições e " + autorias + " autorias em " + porDeputado.size()
                + " deputados; " + semPerfil.size() + " nome(s) de autor sem perfil de deputado");
        return porDeputado;
    }

    /** Proposição de tipo legislativo, com o deputado da iniciativa como único autor; nula para os outros tipos. */
    static Proposicao proposicao(JsonNode item, Prov prov) {
        JsonNode propositura = item.path("propositura");
        String sigla = Json.texto(propositura.path("tipo"), "sigla");
        if (sigla == null || !TIPOS.contains(sigla.strip()) || !item.hasNonNull("id")) {
            return null;
        }
        Integer numero = propositura.hasNonNull("numero") ? propositura.get("numero").asInt() : null;
        Integer ano = propositura.hasNonNull("ano") ? propositura.get("ano").asInt() : null;
        String ementa = ementa(item);
        String data = Json.texto(item, "dataEntrada");
        String texto = item.path("documento").hasNonNull("id") ? API + "documento/" + item.path("documento").get("id").asLong() + "/conteudo" : null;
        return new Proposicao(String.valueOf(item.get("id").asLong()), sigla.strip(), numero, ano,
                sigla.strip() + " " + (numero == null ? "s/n" : numero) + "/" + (ano == null ? "" : ano),
                ementa == null ? null : Guarda.sanitizar(ementa), null, null,
                data == null || data.length() < 10 ? null : data.substring(0, 10), 1, true, texto, prov);
    }

    /**
     * Ementa do processo. O e-Legis corta o código das aspas curvas e do travessão ao último byte: U+201C chega como 0x1C.
     * Nenhum texto usa esses caracteres de controle, e a troca devolve o sinal.
     */
    static String ementa(JsonNode processo) {
        String ementa = Texto.semEntidades(Json.texto(processo, "ementa"));
        return ementa == null ? null : ementa.replace('\u0013', '\u2013').replace('\u0014', '\u2014').replace('\u0018', '\u2018')
                .replace('\u0019', '\u2019').replace('\u001C', '\u201C').replace('\u001D', '\u201D');
    }

    static String url(Contexto ctx, int pagina) {
        return API + "processo?pagina=" + pagina + "&tamanhoPagina=" + POR_PAGINA + "&dataInicio=" + INICIO + "&dataFinal=" + ctx.hoje();
    }

    private static String caminho(int pagina) {
        return "proposicoes/pagina-" + pagina + ".json";
    }
}
