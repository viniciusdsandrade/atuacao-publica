package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Json;
import etl.Registros.Autor;
import etl.Registros.DadosDaVotacao;
import etl.Registros.Voto;

/** Matéria das votações nas casas do SAPL (ADR-0151). */
class SaplVotadasTest {

    private static final String LISTA = "/api/materia/materialegislativa/?";
    private static final Map<String, String> RESPOSTAS = Map.of(
            "/api/materia/tipomaterialegislativa/?page_size=100&format=json",
            "{\"results\": [{\"id\": 13, \"sigla\": \"VET\", \"descricao\": \"Veto \"}, {\"id\": 9, \"sigla\": \"PELO\", \"descricao\": \"Proposta de Emenda à Lei Orgânica\"}, "
                    + "{\"id\": 23, \"sigla\": \"EME\", \"descricao\": \"Emenda\"}]}",
            LISTA + "tipo=13&ano=2025&numero__gte=3&o=numero&page_size=100&format=json",
            "{\"results\": [" + materia(70, "Veto  nº 3 de 2025", 3, "Veto Total ao Projeto de Lei nº 10/2025.") + ","
                    + materia(71, "Veto  nº 5 de 2025", 5, "Veto Parcial.", 1, 2, 3) + ","
                    + materia(73, "Veto  nº 8 de 2025", 8, "Um veto.") + "," + materia(74, "Veto  nº 8 de 2025", 8, "Outro veto.") + "]}",
            LISTA + "tipo=13&ano=2025&numero__gte=90&o=numero&page_size=100&format=json",
            "{\"results\": [" + materia(72, "Veto  nº 90 de 2025", 90, "Veto Total\\r\\nao Projeto de Lei nº 11/2025.", 4) + "]}",
            LISTA + "tipo=9&numero__gte=167&o=numero&page_size=100&format=json",
            "{\"results\": [" + materia(80, "Proposta de Emenda à Lei Orgânica nº 167", 167, "Altera a lei orgânica.", 1, 99) + "]}",
            "/api/base/tipoautor/?page_size=100&format=json", "{\"results\": [{\"id\": 20, \"descricao\": \"Parlamentar\"}, "
                    + "{\"id\": 21, \"descricao\": \"Externo\"}, {\"id\": 22, \"descricao\": \"Comissao\"}]}",
            "/api/base/autor/?page_size=100&page=1&format=json", "{\"pagination\": {\"links\": {\"next\": \"https://sapl.exemplo/?page=2\"}}, \"results\": ["
                    + autor(1, "Ana Exemplo", 20, "311") + "," + autor(2, "Comissão Exemplo", 22, "311") + "]}",
            "/api/base/autor/?page_size=100&page=2&format=json", "{\"pagination\": {\"links\": {\"next\": null}}, \"results\": ["
                    + autor(3, "Pessoa Candidata", 21, "null") + "," + autor(4, "Poder Executivo", 21, "null") + "]}");

    private static String materia(int id, String identificacao, int numero, String ementa, Integer... autores) {
        return "{\"id\": %d, \"__str__\": \"%s\", \"numero\": %d, \"ementa\": \"%s\", \"autores\": %s}".formatted(id, identificacao, numero, ementa,
                List.of(autores));
    }

    private static String autor(int id, String nome, int tipo, String objeto) {
        return "{\"id\": %d, \"nome\": \"%s\", \"tipo\": %d, \"object_id\": %s}".formatted(id, nome, tipo, objeto);
    }

    private static Voto voto(String votacao, String proposicao) {
        return new Voto(votacao, "2025-11-05", "PLEN", proposicao, null, "Sim", null, null, null, null, null);
    }

    @Test
    void pedeSoOsTrechosComMateriaVotada(@TempDir Path pasta) throws Exception {
        List<String> pedidos = new CopyOnWriteArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            String caminho = troca.getRequestURI().toString();
            pedidos.add(caminho);
            byte[] corpo = RESPOSTAS.getOrDefault(caminho, "").getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(corpo.length == 0 ? 404 : 200, corpo.length == 0 ? -1 : corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String api = "http://localhost:" + servidor.getAddress().getPort() + "/api";
            Contexto ctx = new Contexto(pasta, pasta.resolve("data"), new Http("teste/0", 1), null, Instant.parse("2026-12-22T12:00:00Z"), null);
            List<Voto> votos = List.of(voto("1", "Veto  nº 90 de 2025"), voto("2", "Veto  nº 3 de 2025"), voto("3", "Veto  nº 5 de 2025"),
                    voto("4", "Proposta de Emenda à Lei Orgânica nº 167"), voto("5", "Emenda nº 19"), voto("6", null), voto("7", "Veto  nº 8 de 2025"));
            List<String> votadas = votos.stream().map(Voto::proposicao).filter(Objects::nonNull).toList();
            for (int vez = 0; vez < 2; vez++) {
                Coleta coleta = new Coleta(ctx, "casa", null);
                SaplMateria.fetchTipos(coleta, api);
                SaplVotadas.fetch(ctx, coleta, api, votadas);
            }

            // O trecho que começa no 3 já traz o 5. O ano fechado não é pedido de novo.
            List<String> dasMaterias = pedidos.stream().filter(p -> p.startsWith(LISTA)).toList();
            assertEquals(List.of(LISTA + "tipo=13&ano=2025&numero__gte=3&o=numero&page_size=100&format=json",
                    LISTA + "tipo=13&ano=2025&numero__gte=90&o=numero&page_size=100&format=json"),
                    dasMaterias.stream().filter(p -> p.contains("tipo=13")).toList());
            assertTrue(dasMaterias.contains(LISTA + "tipo=9&numero__gte=167&o=numero&page_size=100&format=json"), "tipo sem ano: " + dasMaterias);
            assertTrue(dasMaterias.stream().noneMatch(p -> p.contains("tipo=23")), "a emenda não se acha pelo nome: " + dasMaterias);

            // A votação 7 fica sem ementa: há dois vetos com o mesmo nome.
            List<DadosDaVotacao> dados = SaplVotadas.dados(ctx, "casa", "casa-proposicoes", "https://sapl.exemplo", List.of(votos, votos));
            assertEquals(List.of("1", "2", "3", "4"), dados.stream().map(DadosDaVotacao::votacaoId).toList());
            assertEquals("Veto Total ao Projeto de Lei nº 11/2025.", dados.getFirst().materia().ementa());
            assertEquals("https://sapl.exemplo/materia/72", dados.getFirst().materia().prov().urlOrigem());

            // O tipo "Externo" tem o Poder Executivo e também pessoa sem cargo público, que não sai pelo nome.
            assertEquals(List.of(new Autor("Poder Executivo", null)), dados.getFirst().autoria().autores());
            assertNull(dados.get(1).autoria(), "matéria sem autor na fonte");
            assertEquals(List.of(new Autor("Ana Exemplo", "casa:311"), new Autor("Comissão Exemplo", null), new Autor("Autor externo", null)),
                    dados.get(2).autoria().autores());
            assertNull(dados.get(3).autoria(), "um dos autores ainda não está no cadastro");
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void emendaLevaAMateriaPrincipalQuandoHaUmaSo(@TempDir Path pasta) {
        Contexto ctx = new Contexto(pasta, pasta.resolve("data"), null, null, Instant.parse("2026-12-22T12:00:00Z"), null);
        String anexada = "{\"__str__\": \"Principal: Projeto de Lei Complementar nº %d de 2025 - Anexada: Emenda fls. 23\", "
                + "\"materia_anexada\": %d, \"data_desanexacao\": %s}";
        Path arquivo = ctx.raw().resolve("casa/anexadas/501.json");
        Json.gravar(arquivo, Json.FONTE.readTree("{\"results\": [" + String.join(",", anexada.formatted(32, 501, "null"),
                anexada.formatted(49, 502, "null"), anexada.formatted(50, 502, "null"), anexada.formatted(7, 503, "\"2025-03-01\"")) + "]}"));
        Json.gravar(arquivo.resolveSibling("501.json.meta.json"),
                new Coleta.Arquivo("https://sapl.exemplo/api/materia/anexada/", "raw/casa/anexadas/501.json", "hash", 1, ctx.agora()));

        // A emenda 502 está em duas matérias, e a 503 deixou de estar anexada.
        assertEquals(Map.of(501, "Projeto de Lei Complementar nº 32 de 2025"), SaplVotadas.principais(ctx, "casa"));
        assertTrue(SaplVotadas.emenda("Emenda Modificativa fls. 23"));
        assertTrue(SaplVotadas.emenda("Emenda nº 19"));
        assertTrue(SaplVotadas.emenda("Substitutivo fls. 16-17"));
        assertFalse(SaplVotadas.emenda("Proposta de Emenda à Lei Orgânica nº 167"));
        assertFalse(SaplVotadas.emenda("Projeto de Lei Complementar nº 32 de 2025"));
    }
}
