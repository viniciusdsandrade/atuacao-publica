package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Registros.Mandato;
import etl.Registros.Prov;

class HistoricoDeputadosTest {

    private static final Instant T1 = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant T2 = Instant.parse("2026-11-14T12:00:00Z");
    private static final Instant T3 = Instant.parse("2026-11-21T12:00:00Z");

    @Test
    void preservaQuemSaiDaListagemAtivaEMarcaRetornoQuandoVolta(@TempDir Path tempDir) {
        Contexto c1 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T1, null);
        Prov prov1 = new Prov("teste-deputados", "https://exemplo.leg.br/deputados", T1);
        List<HistoricoDeputados.Snapshot> ativos1 = List.of(
                HistoricoDeputados.Snapshot.de("ana", "Ana Silva", "PSOL", "https://exemplo.leg.br/ana.jpg", "ana", prov1),
                HistoricoDeputados.Snapshot.de("bruno", "Bruno Souza", "MDB", "https://exemplo.leg.br/bruno.jpg", "bruno", prov1)
        );

        List<HistoricoDeputados.Entrada> res1 = HistoricoDeputados.mesclar(c1, "alesc", ativos1, prov1);
        assertEquals(2, res1.size());
        assertTrue(res1.stream().allMatch(HistoricoDeputados.Entrada::emExercicio));
        assertTrue(Files.exists(c1.raw().resolve("alesc").resolve(HistoricoDeputados.ARQUIVO)));

        // Semana 2: Ana sai da listagem ativa e Carlos assume a vaga.
        Contexto c2 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T2, null);
        Prov prov2 = new Prov("teste-deputados", "https://exemplo.leg.br/deputados", T2);
        List<HistoricoDeputados.Snapshot> ativos2 = List.of(
                HistoricoDeputados.Snapshot.de("bruno", "Bruno Souza", "MDB", "https://exemplo.leg.br/bruno.jpg", "bruno", prov2),
                HistoricoDeputados.Snapshot.de("carlos", "Carlos Lima", "PT", "https://exemplo.leg.br/carlos.jpg", "carlos", prov2)
        );
        List<HistoricoDeputados.Entrada> res2 = HistoricoDeputados.mesclar(c2, "alesc", ativos2, prov2);
        Map<String, HistoricoDeputados.Entrada> mapa2 = res2.stream()
                .collect(Collectors.toMap(HistoricoDeputados.Entrada::id, e -> e));

        assertEquals(3, mapa2.size());
        assertFalse(mapa2.get("ana").emExercicio());
        assertEquals("Fora de exercício", mapa2.get("ana").situacao("Em exercício"));
        assertEquals("PSOL", mapa2.get("ana").partido());
        assertEquals(T1, mapa2.get("ana").provOu(prov2).capturadoEm());
        assertEquals(LocalDate.of(2026, 11, 1), mapa2.get("ana").ultimoVistoEm());
        assertTrue(mapa2.get("carlos").emExercicio());

        // Semana 3: Ana retorna ao exercício.
        Contexto c3 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T3, null);
        Prov prov3 = new Prov("teste-deputados", "https://exemplo.leg.br/deputados", T3);
        List<HistoricoDeputados.Entrada> res3 = HistoricoDeputados.mesclar(c3, "alesc", List.of(
                HistoricoDeputados.Snapshot.de("ana", "Ana Silva", "PSOL", "https://exemplo.leg.br/ana.jpg", "ana", prov3),
                HistoricoDeputados.Snapshot.de("bruno", "Bruno Souza", "MDB", null, "bruno", prov3)
        ), prov3);
        Map<String, HistoricoDeputados.Entrada> mapa3 = res3.stream()
                .collect(Collectors.toMap(HistoricoDeputados.Entrada::id, e -> e));

        assertTrue(mapa3.get("ana").emExercicio());
        assertEquals("Em exercício", mapa3.get("ana").situacao("Em exercício"));
        assertEquals(LocalDate.of(2026, 11, 1), mapa3.get("ana").primeiroVistoEm());
        assertEquals(LocalDate.of(2026, 11, 21), mapa3.get("ana").ultimoVistoEm());
        // Mantém a foto anterior se uma renovação vier sem URL de foto.
        assertEquals("https://exemplo.leg.br/bruno.jpg", mapa3.get("bruno").fotoUrl());
        assertFalse(mapa3.get("carlos").emExercicio());
    }

    @Test
    void suplementaresEntramForaDeExercicioENaoApagamPartidoSalvo(@TempDir Path tempDir) {
        Contexto c1 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T1, null);
        Prov provLista = new Prov("alesc-deputados", "https://www.alesc.sc.gov.br/deputados/", T1);
        HistoricoDeputados.registrar(c1, "alesc", List.of(
                HistoricoDeputados.Snapshot.de("carol", "Carol Exemplo", "PSOL", "https://exemplo.jpg", "carol", provLista)
        ), provLista);

        // Na execução seguinte, Carol saiu da lista ativa e o perfil do sitemap vem sem o crachá de partido.
        Contexto c2 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T2, null);
        Prov provDetalhe = new Prov("alesc-deputados-detalhes", "https://www.alesc.sc.gov.br/deputado/carol/", T2);
        List<HistoricoDeputados.Entrada> mesclado = HistoricoDeputados.mesclar(
                c2, "alesc",
                List.of(HistoricoDeputados.Snapshot.de("titular", "Titular Exemplo", "PL", null, "titular", provLista)),
                provLista,
                List.of(
                        HistoricoDeputados.Snapshot.de("carol", "Carol Exemplo", null, null, "carol", provDetalhe),
                        HistoricoDeputados.Snapshot.de("outro-suplente", "Outro Suplente", null, null, "outro-suplente", provDetalhe)
                ));

        Map<String, HistoricoDeputados.Entrada> porId = mesclado.stream()
                .collect(Collectors.toMap(HistoricoDeputados.Entrada::id, e -> e));

        assertEquals(3, porId.size());
        assertTrue(porId.get("titular").emExercicio());
        assertFalse(porId.get("carol").emExercicio());
        assertEquals("PSOL", porId.get("carol").partido());
        assertEquals("https://exemplo.jpg", porId.get("carol").fotoUrl());
        assertFalse(porId.get("outro-suplente").emExercicio());
        assertNull(porId.get("outro-suplente").ultimoVistoEm());
        assertEquals(T2, porId.get("outro-suplente").provOu(provLista).capturadoEm());
    }

    @Test
    void quemApareceSoDepoisDoFimDaLegislaturaFicaForaMasSegueNoArquivo(@TempDir Path tempDir) {
        // ADR-0071: a 12ª legislatura da ALEMS termina em 2027-01-31.
        Instant antes = Instant.parse("2027-01-20T12:00:00Z");
        Instant depois = Instant.parse("2027-02-02T12:00:00Z");
        Prov provAntes = new Prov("alems-deputados", "https://exemplo.leg.br/deputados", antes);
        Prov provDepois = new Prov("alems-deputados", "https://exemplo.leg.br/deputados", depois);
        Contexto c1 = new Contexto(tempDir, tempDir.resolve("data"), null, null, antes, null);
        HistoricoDeputados.mesclar(c1, "alems", List.of(
                HistoricoDeputados.Snapshot.de("reeleita", "Ana Silva", "PSOL", null, null, provAntes),
                HistoricoDeputados.Snapshot.de("saiu", "Bruno Souza", "MDB", null, null, provAntes)), provAntes);

        // Depois do fim, a listagem traz a legislatura nova: a reeleita e uma estreante.
        Contexto c2 = new Contexto(tempDir, tempDir.resolve("data"), null, null, depois, null);
        List<HistoricoDeputados.Entrada> res = HistoricoDeputados.mesclar(c2, "alems", List.of(
                HistoricoDeputados.Snapshot.de("reeleita", "Ana Silva", "PSOL", null, null, provDepois),
                HistoricoDeputados.Snapshot.de("estreante", "Carla Lima", "PT", null, null, provDepois)), provDepois);
        Map<String, HistoricoDeputados.Entrada> porId = res.stream()
                .collect(Collectors.toMap(HistoricoDeputados.Entrada::id, e -> e));

        assertEquals(Set.of("reeleita", "saiu"), porId.keySet());
        assertTrue(porId.get("reeleita").emExercicio());
        assertFalse(porId.get("saiu").emExercicio());
        // A estreante fica no arquivo acumulado, com a data em que apareceu.
        assertTrue(HistoricoDeputados.salvos(c2, "alems").stream()
                .anyMatch(e -> e.id().equals("estreante") && e.primeiroVistoEm().equals(LocalDate.of(2027, 2, 2))));
    }

    @Test
    void listaComVariosEstreantesDepoisDaPosseEADaLegislaturaNova(@TempDir Path tempDir) throws Exception {
        // ADR-0166: posse da CLDF em 2027-01-06, com a legislatura do código acabando em 2026-12-31.
        gravarRegra(tempDir, "deputado_distrital", "DF", "2027-01-06", "2031-01-06");
        List<HistoricoDeputados.Entrada> antes = naData(tempDir, "cldf", "2027-01-05", "a b c d e f g h i j suplente");
        assertEquals(Set.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "suplente"), ids(antes), "até a posse, a legislatura é a do código");
        assertEquals(List.of("9: Em exercício"), mandatos(antes, "a"));

        // A lista antiga segue no ar no dia da posse, com um suplente a mais: não é a da legislatura nova.
        List<HistoricoDeputados.Entrada> noDia = naData(tempDir, "cldf", "2027-01-06", "a b c d e f g h i j outro");
        assertEquals(List.of("9: Em exercício"), mandatos(noDia, "a"));
        assertFalse(ids(noDia).contains("outro"));

        // No mesmo dia, a lista nova: a reeleita tem os dois mandatos, a estreante só o novo, e quem saiu só o antigo.
        List<HistoricoDeputados.Entrada> nova = naData(tempDir, "cldf", "2027-01-06", "a b c d e f g x y z");
        assertEquals(List.of("9: Encerrado", "10: Em exercício"), mandatos(nova, "a"));
        assertEquals(List.of("10: Em exercício"), mandatos(nova, "x"));
        assertEquals(List.of("9: Fora de exercício"), mandatos(nova, "j"));
        assertFalse(ids(nova).contains("outro"));
        Mandato mandato = nova.stream().filter(e -> e.id().equals("x")).findFirst().orElseThrow().mandatos(DA_NONA).getFirst();
        assertEquals("2027-01-06 a 2031-01-05, eleição de 2026, Deputado Distrital na 10ª Legislatura (2027–2031)", mandato.inicio() + " a "
                + mandato.fim() + ", eleição de " + mandato.eleicao() + ", " + mandato.textoOficial());

        // Meses depois, quem deixa o cargo segue com o mandato novo, e o suplente que entra também o tem.
        List<HistoricoDeputados.Entrada> depois = naData(tempDir, "cldf", "2027-06-10", "a b c d e f x y z novo");
        assertEquals(List.of("9: Encerrado", "10: Fora de exercício"), mandatos(depois, "g"));
        assertEquals(List.of("10: Em exercício"), mandatos(depois, "novo"));
    }

    @Test
    void semNinguemVistoAntesDaPosseAListaNaoDizQuemEEstreante(@TempDir Path tempDir) throws Exception {
        gravarRegra(tempDir, "deputado_distrital", "DF", "2027-01-06", "2031-01-06");
        assertTrue(naData(tempDir, "cldf", "2027-01-07", "a b c d e").isEmpty());
    }

    @Test
    void daPosseAteAListaNovaAListagemRenovaSempreEOCursorMostraOQueFalta(@TempDir Path tempDir) throws Exception {
        gravarRegra(tempDir, "deputado_estadual", "RS", "2027-01-31", "2031-01-31");
        naData(tempDir, "alrs", "2027-01-30", "a b c d e");
        assertEquals(Coleta.Politica.SEMANAL, HistoricoDeputados.politicaDaLista(em(tempDir, "2027-01-30"), "alrs"));
        assertEquals(Coleta.Politica.SEMPRE, HistoricoDeputados.politicaDaLista(em(tempDir, "2027-01-31"), "alrs"));
        Coleta espera = new Coleta(em(tempDir, "2027-01-31"), "alrs", null);
        HistoricoDeputados.registrarEspera(em(tempDir, "2027-01-31"), espera, "alrs");
        assertEquals(57, espera.legislaturaNova().numero());

        naData(tempDir, "alrs", "2027-01-31", "a b x y z");
        assertEquals(Coleta.Politica.SEMANAL, HistoricoDeputados.politicaDaLista(em(tempDir, "2027-02-01"), "alrs"));
        Coleta coberta = new Coleta(em(tempDir, "2027-02-01"), "alrs", null);
        HistoricoDeputados.registrarEspera(em(tempDir, "2027-02-01"), coberta, "alrs");
        assertNull(coberta.legislaturaNova());
    }

    private static final Mandato DA_NONA = new Mandato("deputado_distrital", "estadual", "DF", "DF", Cldf.INICIO_LEG_9, Cldf.FIM_LEG_9,
            "Em exercício", null, 9, 2022, "Deputado Distrital na 9ª Legislatura (2023–2026)", null);

    private static void gravarRegra(Path raiz, String cargo, String uf, String inicio, String fim) throws Exception {
        Files.createDirectories(raiz.resolve("contrib"));
        Files.writeString(raiz.resolve("contrib/mandatos.yaml"), "- cargo: " + cargo + "\n  ente: " + uf + "\n  eleicao: 2026\n  inicio: "
                + inicio + "\n  fim: " + fim + "\n");
    }

    private static Contexto em(Path raiz, String dia) {
        return new Contexto(raiz, raiz.resolve("data"), null, null, Instant.parse(dia + "T12:00:00Z"), null);
    }

    private static List<HistoricoDeputados.Entrada> naData(Path raiz, String fonte, String dia, String lista) {
        Prov prov = new Prov(fonte + "-deputados", "https://exemplo.leg.br/deputados", Instant.parse(dia + "T12:00:00Z"));
        return HistoricoDeputados.mesclar(em(raiz, dia), fonte, List.of(lista.split(" ")), prov,
                id -> HistoricoDeputados.Snapshot.de(id, id, "PV", null));
    }

    private static Set<String> ids(List<HistoricoDeputados.Entrada> entradas) {
        return entradas.stream().map(HistoricoDeputados.Entrada::id).collect(Collectors.toSet());
    }

    private static List<String> mandatos(List<HistoricoDeputados.Entrada> entradas, String id) {
        HistoricoDeputados.Entrada e = entradas.stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
        Mandato base = new Mandato("deputado_distrital", "estadual", "DF", "DF", Cldf.INICIO_LEG_9, Cldf.FIM_LEG_9,
                e.situacao("Em exercício"), null, 9, 2022, null, null);
        return e.mandatos(base).stream().map(m -> m.legislatura() + ": " + m.situacao()).toList();
    }

    @Test
    void listagemComMenosDaMetadeDasPessoasNaoTiraNinguemDoCargo(@TempDir Path tempDir) {
        // ADR-0104: o portal da CLDF mudou, a lista veio vazia, e os 24 distritais saíram como "Fora de exercício".
        Contexto c1 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T1, null);
        Prov prov = new Prov("cldf-deputados", "https://exemplo.leg.br/deputados", T1);
        HistoricoDeputados.Snapshot ana = HistoricoDeputados.Snapshot.de("ana", "Ana Silva", "PSOL", null, null, prov);
        HistoricoDeputados.Snapshot bruno = HistoricoDeputados.Snapshot.de("bruno", "Bruno Souza", "MDB", null, null, prov);
        HistoricoDeputados.Snapshot carla = HistoricoDeputados.Snapshot.de("carla", "Carla Lima", "PT", null, null, prov);
        HistoricoDeputados.mesclar(c1, "cldf", List.of(ana, bruno, carla), prov);

        Contexto c2 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T2, null);
        List<HistoricoDeputados.Entrada> vazia = HistoricoDeputados.mesclar(c2, "cldf", List.of(), prov);
        assertEquals(3, vazia.stream().filter(HistoricoDeputados.Entrada::emExercicio).count());

        // A listagem pela metade não vira a última válida: na execução seguinte, a conferência segue pela de três pessoas.
        Contexto c3 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T3, null);
        assertEquals(3, HistoricoDeputados.mesclar(c3, "cldf", List.of(ana), prov).stream()
                .filter(HistoricoDeputados.Entrada::emExercicio).count());
        assertEquals(3, HistoricoDeputados.mesclar(c3, "cldf", List.of(ana), prov).stream()
                .filter(HistoricoDeputados.Entrada::emExercicio).count());

        // Quem sai sozinho da listagem continua saindo do cargo.
        List<HistoricoDeputados.Entrada> semCarla = HistoricoDeputados.mesclar(c3, "cldf", List.of(ana, bruno), prov);
        assertEquals(Set.of("ana", "bruno"), semCarla.stream().filter(HistoricoDeputados.Entrada::emExercicio)
                .map(HistoricoDeputados.Entrada::id).collect(Collectors.toSet()));
    }

    @Test
    void listagemSuspeitaDeixaAFonteParcial(@TempDir Path tempDir) {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, T1, null);
        Prov prov = new Prov("cldf-deputados", "https://exemplo.leg.br/deputados", T1);
        HistoricoDeputados.mesclar(ctx, "cldf", List.of(
                HistoricoDeputados.Snapshot.de("ana", "Ana Silva", "PSOL", null, null, prov),
                HistoricoDeputados.Snapshot.de("bruno", "Bruno Souza", "MDB", null, null, prov)), prov);

        Coleta boa = new Coleta(ctx, "cldf", null);
        HistoricoDeputados.conferir(ctx, boa, "cldf", List.of(
                HistoricoDeputados.Snapshot.de("ana", "Ana Silva", "PSOL", null, null, prov)));
        Coleta vazia = new Coleta(ctx, "cldf", null);
        HistoricoDeputados.conferir(ctx, vazia, "cldf", List.of());

        assertTrue(boa.reservasUsadas().isEmpty());
        assertEquals(1, vazia.reservasUsadas().size());
        assertTrue(vazia.reservasUsadas().getFirst().contains("a última válida tinha 2"));
    }

    @Test
    void quemSaiuSegueAcompanhadoPorUmAno() {
        LocalDate saida = LocalDate.parse("2027-01-31");
        assertTrue(entrada(saida, false).acompanhado(LocalDate.parse("2027-02-01")));
        assertTrue(entrada(saida, false).acompanhado(LocalDate.parse("2028-01-31")));
        assertFalse(entrada(saida, false).acompanhado(LocalDate.parse("2028-02-01")));
        assertFalse(entrada(null, false).acompanhado(LocalDate.parse("2027-02-01")), "nunca visto na listagem");
        assertTrue(entrada(null, true).acompanhado(LocalDate.parse("2027-02-01")));
    }

    private static HistoricoDeputados.Entrada entrada(LocalDate ultimoVistoEm, boolean emExercicio) {
        return new HistoricoDeputados.Entrada("1", "Ana Silva", "PV", null, null, null, ultimoVistoEm, ultimoVistoEm, emExercicio, false, true, null);
    }

    @Test
    void licenciadoFicaNaListagemENaoExerceOMandato(@TempDir Path tempDir) {
        // ADR-0118: a ALECE e a ALEMA listam também quem está de licença.
        Prov prov = new Prov("alema-deputados", "https://exemplo.leg.br/deputados", T1);
        HistoricoDeputados.Snapshot ana = HistoricoDeputados.Snapshot.de("ana", "Ana Silva", "PSOL", null, null, prov);
        HistoricoDeputados.Snapshot bruno = HistoricoDeputados.Snapshot.de("bruno", "Bruno Souza", "MDB", null, null, prov);
        Contexto c1 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T1, null);
        assertEquals(Map.of("ana", "Em exercício", "bruno", "Fora de exercício (licença)"),
                situacoes(HistoricoDeputados.mesclar(c1, "alema", List.of(ana, bruno.comLicenca(true)), prov)));

        // A listagem suspeita mantém a última válida, com a licença dela.
        Contexto c2 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T2, null);
        assertEquals(Map.of("ana", "Em exercício", "bruno", "Fora de exercício (licença)"),
                situacoes(HistoricoDeputados.mesclar(c2, "alema", List.of(), prov)));

        Contexto c3 = new Contexto(tempDir, tempDir.resolve("data"), null, null, T3, null);
        assertEquals(Map.of("ana", "Em exercício", "bruno", "Em exercício"),
                situacoes(HistoricoDeputados.mesclar(c3, "alema", List.of(ana, bruno), prov)));
        // Quem sai da listagem durante a licença sai do cargo: a licença não fica.
        HistoricoDeputados.mesclar(c3, "alema", List.of(ana, bruno.comLicenca(true)), prov);
        assertEquals(Map.of("ana", "Em exercício", "bruno", "Fora de exercício"),
                situacoes(HistoricoDeputados.mesclar(c3, "alema", List.of(ana), prov)));
    }

    private static Map<String, String> situacoes(List<HistoricoDeputados.Entrada> entradas) {
        return entradas.stream().collect(Collectors.toMap(HistoricoDeputados.Entrada::id, e -> e.situacao("Em exercício")));
    }

    @Test
    void casaSemFimDeLegislaturaRegistradoNaoCorta(@TempDir Path tempDir) {
        Instant depois = Instant.parse("2027-02-02T12:00:00Z");
        Prov prov = new Prov("teste", "https://exemplo.leg.br/vereadores", depois);
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, depois, null);
        List<HistoricoDeputados.Entrada> res = HistoricoDeputados.mesclar(ctx, "cmsp", List.of(
                HistoricoDeputados.Snapshot.de("nova", "Dora Reis", "PV", null, null, prov)), prov);

        assertEquals(1, res.size());
    }
}
