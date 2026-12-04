package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Json;
import etl.Registros.FonteUsada;
import etl.Registros.Proposicao;

class SaplMateriaTest {

    /** base/autor/?object_id=2 da ALEAL em 2026-12-03: a comissão de mesmo object_id vem antes do deputado. */
    private static final String AUTORES_COM_COMISSAO = """
            {"pagination": {"links": {"next": null, "previous": null}, "next_page": null, "total_entries": 2, "total_pages": 1, "page": 1},
             "results": [
              {"id": 29, "__str__": "03 COFPE - 03ª Comissão de Orçamento, Finanças, Planejamento e Economia - 05 membros",
               "object_id": 2, "nome": "03ª Comissão - Orçamento, Finanças, Planejamento e Economia", "tipo": 2, "content_type": 37},
              {"id": 2, "__str__": "DEPUTADO BRUNO TOLEDO", "object_id": 2, "nome": "DEPUTADO BRUNO TOLEDO", "tipo": 1, "content_type": 26}
             ]}
            """;

    /** Recorte de base/tipoautor/ da ALEAC em 2026-12-04. */
    private static final String TIPOS_AUTOR = """
            {"pagination": {"links": {"next": null, "previous": null}, "total_entries": 5, "total_pages": 1, "page": 1},
             "results": [
              {"id": 15, "descricao": "Bancada Parlamentar", "content_type": 75},
              {"id": 17, "descricao": "Bloco Parlamentar", "content_type": 201},
              {"id": 2, "descricao": "Comissao", "content_type": 37},
              {"id": 1, "descricao": "Parlamentar", "content_type": 26},
              {"id": 6, "descricao": "Poder Executivo", "content_type": null}
             ]}
            """;

    @Test
    void anosLegislaturaCalculaIntervaloCorreto() {
        LocalDate inicio = LocalDate.of(2023, 2, 1);
        LocalDate fim = LocalDate.of(2027, 1, 31);
        LocalDate hoje = LocalDate.of(2025, 6, 1);

        List<Integer> anos = SaplMateria.anosLegislatura(inicio, fim, hoje);
        assertEquals(List.of(2023, 2024, 2025), anos);
    }

    @Test
    void autorEhODoTipoParlamentarENaoAComissaoDeMesmoObjectId() {
        JsonNode autores = Json.FONTE.readTree(AUTORES_COM_COMISSAO);
        String tipo = SaplMateria.tipoParlamentar(Json.FONTE.readTree(TIPOS_AUTOR));

        assertEquals("1", tipo, "bancada e bloco parlamentar são outros tipos");
        assertEquals("2", SaplMateria.autorId(autores, "2", tipo));
        assertNull(SaplMateria.autorId(autores, "99", tipo));
        // Sem o autor do tipo "Parlamentar", o deputado fica sem autor, e não com o da comissão.
        assertNull(SaplMateria.autorId(autores, "2", "5"));
    }

    @Test
    void semOsTiposDeAutorSoValeOCandidatoUnico() {
        assertNull(SaplMateria.autorId(Json.FONTE.readTree(AUTORES_COM_COMISSAO), "2", null));
        JsonNode unico = Json.FONTE.readTree("""
                {"results": [{"id": 19, "object_id": 16, "nome": "Cabo Bebeto", "tipo": 1}]}
                """);
        assertEquals("19", SaplMateria.autorId(unico, "16", null));
        assertNull(SaplMateria.tipoParlamentar(null));
    }

    @Test
    void proximaPaginaVemDePaginationLinks() {
        assertTrue(SaplMateria.temProxima(Json.FONTE.readTree("""
                {"pagination": {"links": {"next": "http://sapl.exemplo/api/materia/materialegislativa/?page=2", "previous": null}, "next_page": 2},
                 "results": []}
                """)));
        assertFalse(SaplMateria.temProxima(Json.FONTE.readTree("""
                {"pagination": {"links": {"next": null, "previous": "http://sapl.exemplo/?page=1"}, "next_page": null}, "results": []}
                """)));
        assertTrue(SaplMateria.temProxima(Json.FONTE.readTree("{\"next\": \"http://sapl.exemplo/?page=2\", \"results\": []}")));
        assertFalse(SaplMateria.temProxima(Json.FONTE.readTree("{\"results\": []}")));
    }

    @Test
    void normalizaTodasAsPaginasDoAutorSemRepetirEIgnoraListaDeOutroAutor(@TempDir Path tempDir) throws IOException {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-12-04T12:00:00Z"), null);
        Path raw = ctx.raw().resolve("alpb");
        Files.createDirectories(raw.resolve("materias"));
        Files.createDirectories(raw.resolve("autores"));
        String api = "https://sapl3.al.pb.leg.br/api";

        gravar(raw, "tipos-materia.json", api + "/materia/tipomaterialegislativa/", """
                {"results": [{"id": 1, "sigla": "PL", "descricao": "Projeto de Lei"}, {"id": 2, "sigla": "REQ", "descricao": "Requerimento"}]}
                """);
        gravar(raw, SaplMateria.TIPOS_AUTOR, api + "/base/tipoautor/?page_size=100&format=json", TIPOS_AUTOR);
        gravar(raw, "autores/16.json", api + "/base/autor/?object_id=16&format=json", """
                {"results": [{"id": 40, "object_id": 16, "nome": "Comissão de Saúde", "tipo": 2},
                             {"id": 19, "object_id": 16, "nome": "Cabo Bebeto", "tipo": 1}]}
                """);
        // A lista de 2023 tem duas páginas. A matéria 102 mudou de página entre as duas coletas e aparece nas duas.
        gravar(raw, "materias/16-2023-p1.json", api + "/materia/materialegislativa/?autores=19&ano=2023&page_size=100&page=1&format=json",
                pagina("http://sapl3.al.pb.leg.br/api/materia/materialegislativa/?ano=2023&autores=19&format=json&page=2&page_size=100",
                        materia(101, 1, 12, "2023-03-15", "Aprovado", false) + "," + materia(102, 2, 45, "2023-08-20", null, true)));
        gravar(raw, "materias/16-2023-p2.json", api + "/materia/materialegislativa/?autores=19&ano=2023&page_size=100&page=2&format=json",
                pagina(null, materia(102, 2, 45, "2023-08-20", null, true) + "," + materia(103, 2, 46, "2023-09-01", null, true)));
        // A lista de 2024 ficou no cache com o autor da comissão, de antes da escolha pelo tipo: não entra.
        gravar(raw, "materias/16-2024-p1.json", api + "/materia/materialegislativa/?autores=40&ano=2024&page_size=100&page=1&format=json",
                pagina(null, materia(201, 1, 1, "2024-02-10", null, true)));

        Map<String, String[]> tipos = SaplMateria.carregarTipos(ctx, "alpb");
        Map<String, List<FonteUsada>> fontesUsadas = new LinkedHashMap<>();
        List<Proposicao> proposicoes = SaplMateria.normalizarProposicoes(
                ctx, "alpb", "alpb-proposicoes", "https://sapl3.al.pb.leg.br", 16, List.of(2023, 2024), tipos, fontesUsadas);

        assertEquals(List.of("103", "102", "101"), proposicoes.stream().map(Proposicao::idFonte).toList());
        Proposicao req = proposicoes.get(1);
        assertEquals("REQ", req.tipo());
        assertEquals("Requerimento nº 45 de 2023", req.identificacao());
        assertEquals("Em tramitação", req.situacao());
        assertNull(req.urlTexto());
        assertNotNull(req.prov());
        assertEquals("alpb-proposicoes", req.prov().fonteId());
        Proposicao pl = proposicoes.get(2);
        assertEquals("PL", pl.tipo());
        assertEquals("Aprovado", pl.situacao());
        assertEquals("https://sapl3.al.pb.leg.br/media/sapl/public/materialegislativa/2023/101/texto.pdf", pl.urlTexto());
        assertEquals(2, fontesUsadas.get("proposicoes").size());
    }

    @Test
    void coletaPeloAutorParlamentarTodasAsPaginas(@TempDir Path tempDir) throws Exception {
        List<String> pedidos = new CopyOnWriteArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            String caminho = troca.getRequestURI().toString();
            pedidos.add(caminho);
            String corpo;
            if (caminho.startsWith("/api/base/tipoautor/")) {
                corpo = TIPOS_AUTOR;
            } else if (caminho.startsWith("/api/materia/tipomaterialegislativa/")) {
                corpo = "{\"results\": []}";
            } else if (caminho.startsWith("/api/base/autor/")) {
                corpo = AUTORES_COM_COMISSAO;
            } else if (caminho.contains("&page=1&")) {
                corpo = pagina("http://sapl.exemplo/api/materia/materialegislativa/?page=2", materia(1, 1, 1, "2026-03-01", null, true));
            } else {
                corpo = pagina(null, materia(2, 1, 2, "2026-04-01", null, true));
            }
            byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String api = "http://localhost:" + servidor.getAddress().getPort() + "/api";
            Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), new Http("teste/0", 1), null,
                    Instant.parse("2026-12-04T12:00:00Z"), null);
            Coleta coleta = new Coleta(ctx, "aleal", null);
            SaplMateria.fetchTipos(coleta, api);
            SaplMateria.fetchAutorEMaterias(ctx, coleta, api, 2, List.of(2026));

            List<String> materias = pedidos.stream().filter(p -> p.startsWith("/api/materia/materialegislativa/")).toList();
            assertEquals(2, materias.size(), pedidos.toString());
            assertTrue(materias.stream().allMatch(p -> p.contains("autores=2&")), "nunca pelo autor 29, da comissão: " + materias);
            assertEquals(List.of("1", "2"), SaplMateria.normalizarProposicoes(ctx, "aleal", "aleal-proposicoes", "https://sapl.exemplo",
                    2, List.of(2026), Map.of(), null).stream().map(Proposicao::idFonte).sorted().toList());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void naoEncontradoPassageiroNaoFechaAListaDoAnoFechado(@TempDir Path tempDir) throws Exception {
        AtomicInteger pedidosDaSegundaPagina = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            String caminho = troca.getRequestURI().toString();
            int status = 200;
            String corpo;
            if (caminho.startsWith("/api/base/tipoautor/")) {
                corpo = TIPOS_AUTOR;
            } else if (caminho.startsWith("/api/materia/tipomaterialegislativa/")) {
                corpo = "{\"results\": []}";
            } else if (caminho.startsWith("/api/base/autor/")) {
                corpo = AUTORES_COM_COMISSAO;
            } else if (caminho.contains("&ano=2024&")) {
                corpo = pagina(null, materia(10, 1, 10, "2024-05-02", null, false));
            } else if (caminho.contains("&page=1&")) {
                corpo = pagina("http://sapl.exemplo/api/materia/materialegislativa/?page=2", materia(1, 1, 1, "2025-03-01", null, false));
            } else if (pedidosDaSegundaPagina.getAndIncrement() == 0) {
                // Sob carga, o SAPL responde 404 a uma página que existe.
                status = 404;
                corpo = "{\"detail\": \"Página inválida.\"}";
            } else {
                corpo = pagina(null, materia(2, 1, 2, "2025-04-01", null, false));
            }
            byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(status, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String api = "http://localhost:" + servidor.getAddress().getPort() + "/api";
            Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), new Http("teste/0", 1), null,
                    Instant.parse("2026-12-04T12:00:00Z"), null);
            // A coleta anterior guardou vazia, por um 404, a primeira página de 2024. O ano está fechado.
            Path raw = ctx.raw().resolve("aleal");
            Files.createDirectories(raw.resolve("materias"));
            Files.write(raw.resolve("materias/2-2024-p1.json"), new byte[0]);
            Json.gravar(raw.resolve("materias/2-2024-p1.json.meta.json"), new Coleta.Arquivo(
                    api + "/materia/materialegislativa/?autores=2&ano=2024&page_size=100&page=1&format=json",
                    "raw/aleal/materias/2-2024-p1.json", "", 0, Instant.parse("2026-11-20T06:00:00Z")), true);

            Coleta primeira = new Coleta(ctx, "aleal", null);
            SaplMateria.fetchTipos(primeira, api);
            SaplMateria.fetchAutorEMaterias(ctx, primeira, api, 2, List.of(2024, 2025));
            assertTrue(Coleta.metadados(ctx, "aleal", "materias/2-2024-p1.json").bytes() > 0, "a página vazia de antes é refeita");
            assertNull(Coleta.metadados(ctx, "aleal", "materias/2-2025-p2.json"), "o 404 não fica guardado como página vazia");

            Coleta segunda = new Coleta(ctx, "aleal", null);
            SaplMateria.fetchAutorEMaterias(ctx, segunda, api, 2, List.of(2024, 2025));
            assertEquals(List.of("1", "10", "2"), SaplMateria.normalizarProposicoes(ctx, "aleal", "aleal-proposicoes",
                    "https://sapl.exemplo", 2, List.of(2024, 2025), Map.of(), null).stream().map(Proposicao::idFonte).sorted().toList());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void listaComPaginasDeColetasDiferentesRenovaInteiraNoAnoFechado(@TempDir Path tempDir) throws Exception {
        AtomicInteger pedidosDe2025 = new AtomicInteger();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            String caminho = troca.getRequestURI().toString();
            String corpo;
            if (caminho.startsWith("/api/base/tipoautor/")) {
                corpo = TIPOS_AUTOR;
            } else if (caminho.startsWith("/api/materia/tipomaterialegislativa/")) {
                corpo = "{\"results\": []}";
            } else if (caminho.startsWith("/api/base/autor/")) {
                corpo = AUTORES_COM_COMISSAO;
            } else if (caminho.contains("&ano=2025&")) {
                pedidosDe2025.incrementAndGet();
                corpo = pagina(null, materia(20, 1, 20, "2025-03-01", null, false));
            } else if (caminho.contains("&page=1&")) {
                // A matéria 2 saiu da lista depois da coleta antiga: a 3 subiu para a primeira página.
                corpo = pagina("http://sapl.exemplo/api/materia/materialegislativa/?page=2",
                        materia(1, 1, 1, "2024-03-01", null, false) + "," + materia(3, 1, 3, "2024-03-03", null, false));
            } else {
                corpo = pagina(null, materia(4, 1, 4, "2024-03-04", null, false));
            }
            byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String api = "http://localhost:" + servidor.getAddress().getPort() + "/api";
            Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), new Http("teste/0", 1), null,
                    Instant.parse("2026-12-04T12:00:00Z"), null);
            Path raw = ctx.raw().resolve("aleal");
            Files.createDirectories(raw.resolve("materias"));
            String lista = api + "/materia/materialegislativa/?autores=2&ano=%d&page_size=100&page=%d&format=json";
            String segunda = "http://sapl.exemplo/api/materia/materialegislativa/?page=2";
            // 2024: a primeira página é de uma coleta antiga, e a segunda, de hoje. A matéria 3 não está em nenhuma das duas.
            gravar(raw, "materias/2-2024-p1.json", lista.formatted(2024, 1), pagina(segunda,
                    materia(1, 1, 1, "2024-03-01", null, false) + "," + materia(2, 1, 2, "2024-03-02", null, false)),
                    Instant.parse("2026-11-12T20:00:00Z"));
            gravar(raw, "materias/2-2024-p2.json", lista.formatted(2024, 2), pagina(null, materia(4, 1, 4, "2024-03-04", null, false)),
                    Instant.parse("2026-12-04T10:00:00Z"));
            // 2025: as duas páginas são da mesma coleta e ficam no cache.
            gravar(raw, "materias/2-2025-p1.json", lista.formatted(2025, 1), pagina(segunda, materia(21, 1, 21, "2025-03-01", null, false)),
                    Instant.parse("2026-11-20T06:00:00Z"));
            gravar(raw, "materias/2-2025-p2.json", lista.formatted(2025, 2), pagina(null, materia(22, 1, 22, "2025-03-02", null, false)),
                    Instant.parse("2026-11-20T06:01:00Z"));

            Coleta coleta = new Coleta(ctx, "aleal", null);
            SaplMateria.fetchTipos(coleta, api);
            SaplMateria.fetchAutorEMaterias(ctx, coleta, api, 2, List.of(2024, 2025));

            assertEquals(0, pedidosDe2025.get(), "a lista de uma só coleta fica no cache");
            assertEquals(List.of("1", "21", "22", "3", "4"), SaplMateria.normalizarProposicoes(ctx, "aleal", "aleal-proposicoes",
                    "https://sapl.exemplo", 2, List.of(2024, 2025), Map.of(), null).stream().map(Proposicao::idFonte).sorted().toList());
        } finally {
            servidor.stop(0);
        }
    }

    private static String pagina(String proxima, String materias) {
        String next = proxima == null ? "null" : "\"" + proxima + "\"";
        return "{\"pagination\": {\"links\": {\"next\": " + next + ", \"previous\": null}, \"next_page\": " + (proxima == null ? "null" : "2")
                + "}, \"results\": [" + materias + "]}";
    }

    private static String materia(int id, int tipo, int numero, String data, String resultado, boolean emTramitacao) {
        String texto = id == 101 ? "\"https://sapl3.al.pb.leg.br/media/sapl/public/materialegislativa/2023/101/texto.pdf\"" : "null";
        return """
                {"id": %d, "tipo": %d, "numero": %d, "ano": %s, "ementa": "Ementa %d.", "resultado": %s, "em_tramitacao": %b,
                 "data_apresentacao": "%s", "texto_original": %s, "__str__": "%s nº %d de %s"}
                """.formatted(id, tipo, numero, data.substring(0, 4), id, resultado == null ? "null" : "\"" + resultado + "\"",
                emTramitacao, data, texto, tipo == 1 ? "Projeto de Lei" : "Requerimento", numero, data.substring(0, 4));
    }

    private static void gravar(Path dir, String arquivo, String url, String conteudo) throws IOException {
        gravar(dir, arquivo, url, conteudo, Instant.parse("2026-12-04T10:00:00Z"));
    }

    private static void gravar(Path dir, String arquivo, String url, String conteudo, Instant capturadoEm) throws IOException {
        Files.writeString(dir.resolve(arquivo), conteudo);
        Coleta.Arquivo arq = new Coleta.Arquivo(url, "raw/" + dir.getFileName() + "/" + arquivo, "abc", conteudo.length(), capturadoEm);
        Json.gravar(dir.resolve(arquivo + ".meta.json"), arq, true);
    }
}
