package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import etl.Registros.FonteUsada;

class ListaDoPortalTest {

    private static final Map<String, Integer> COM_MANDATO_ABERTO = Map.of("ANA", 1, "BRUNO", 2, "CARLA", 3, "DORA", 4, "ELI", 5);

    @Test
    void listaInteiraDizQuemEstaNoCargoMesmoContraOSapl(@TempDir Path tempDir) throws IOException {
        ListaDoPortal lista = lista(tempDir, "ANA", "BRUNO", "CARLA");

        assertNull(lista.problema());
        assertTrue(lista.emExercicio(1, false));
        assertFalse(lista.emExercicio(4, true));
        assertEquals(List.of("teste-em-exercicio"), lista.comPagina(Map.of()).get("mandatos").stream().map(FonteUsada::fonteId).toList());
    }

    @Test
    void semAListaOuComElaIncompletaValeOSapl(@TempDir Path tempDir) throws IOException {
        ListaDoPortal semArquivo = ListaDoPortal.ler(contexto(tempDir), "teste", "teste-em-exercicio", COM_MANDATO_ABERTO);
        assertNull(semArquivo.problema());
        assertTrue(semArquivo.emExercicio(4, true));
        assertFalse(semArquivo.emExercicio(1, false));

        // Um nome sem par pode ser de quem está no cargo com outra grafia.
        ListaDoPortal comNomeNovo = lista(tempDir, "ANA", "BRUNO", "CARLA", "FABIO");
        assertEquals("a lista do portal traz quem não tem mandato aberto no SAPL (FABIO)", comNomeNovo.problema());
        assertTrue(comNomeNovo.emExercicio(4, true));
        assertEquals(Map.of(), comNomeNovo.comPagina(Map.of()));

        // Cinco mandatos abertos e dois nomes: a página veio cortada.
        ListaDoPortal cortada = lista(tempDir, "ANA", "BRUNO");
        assertEquals("a lista do portal traz 2 pessoa(s), e o SAPL tem 5 com mandato aberto", cortada.problema());
        assertTrue(cortada.emExercicio(4, true));
    }

    @Test
    void oCacheGuardaSoAChaveDeCadaDeputado(@TempDir Path tempDir) throws IOException {
        Path pagina = tempDir.resolve("pagina.html");
        Path destino = tempDir.resolve("em-exercicio.json");
        Files.writeString(pagina, """
                <div class="quadro-deputado-container" data-search="Ana Lima">ana.lima@exemplo.leg.br (00) 0000-0000</div>
                """);
        ListaDoPortal.recorte(Aleto::nomesDaPagina).derivar(pagina, destino);
        assertEquals("[\"ANA LIMA\"]", Files.readString(destino).strip());

        // A página sem nenhum deputado não troca a cópia anterior.
        Files.writeString(pagina, "<p>em manutenção</p>");
        assertThrows(IOException.class, () -> ListaDoPortal.recorte(Aleto::nomesDaPagina).derivar(pagina, destino));
        assertEquals("[\"ANA LIMA\"]", Files.readString(destino).strip());
    }

    private static ListaDoPortal lista(Path tempDir, String... chaves) throws IOException {
        Contexto ctx = contexto(tempDir);
        Path arquivo = ctx.raw().resolve("teste").resolve(ListaDoPortal.ARQUIVO);
        Files.createDirectories(arquivo.getParent());
        Json.gravar(arquivo, List.of(chaves));
        Json.gravar(arquivo.resolveSibling(arquivo.getFileName() + ".meta.json"), new Coleta.Arquivo("https://exemplo.leg.br/deputados",
                "raw/teste/" + ListaDoPortal.ARQUIVO, "abc", 10, Instant.parse("2026-12-03T12:00:00Z")), true);
        return ListaDoPortal.ler(ctx, "teste", "teste-em-exercicio", COM_MANDATO_ABERTO);
    }

    private static Contexto contexto(Path tempDir) {
        return new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-12-03T12:00:00Z"), null);
    }
}
