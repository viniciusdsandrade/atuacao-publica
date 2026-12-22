package etl.fontes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonInclude;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import etl.Meta;
import etl.Registros.FonteUsada;
import etl.Registros.Mandato;
import etl.Registros.Prov;

/**
 * Mantém o registro acumulado de parlamentares já observados em casas cuja listagem oficial traz apenas quem está
 * em exercício (ADR-0006, ADR-0059). Fica em {@code data/raw/{fonte}/historico-deputados.json} para acompanhar
 * o cache bruto entre execuções sem inventar perfis fora das fontes.
 */
public final class HistoricoDeputados {

    public static final String ARQUIVO = "historico-deputados.json";

    /** Legislatura que o adaptador fixa no código: UF, número e último dia. */
    record Coberta(String uf, int numero, LocalDate fim) {
    }

    /**
     * Legislatura que cada adaptador cobre (ADR-0071). Depois dela, quem aparece na listagem pela primeira vez não a exerceu.
     */
    private static final Map<String, Coberta> COBERTAS = Map.ofEntries(
            Map.entry("alap", new Coberta(Alap.UF, Alap.NUMERO_LEGISLATURA, Alap.FIM_LEG_9)),
            Map.entry("alba", new Coberta(Alba.UF, Alba.LEGISLATURA_20, Alba.FIM_LEG_20)),
            Map.entry("alece", new Coberta(Alece.UF, Alece.LEGISLATURA_31, Alece.FIM_LEG_31)),
            Map.entry("alego", new Coberta(Alego.UF, Alego.LEGISLATURA_20, Alego.FIM_LEG_20)),
            Map.entry("alema", new Coberta(Alema.UF, Alema.NUMERO_LEGISLATURA, Alema.FIM_LEG_20)),
            Map.entry("alems", new Coberta(Alems.UF, Alems.LEGISLATURA_12, Alems.FIM_LEG_12)),
            Map.entry("alep", new Coberta(Alep.UF, Alep.LEGISLATURA_20, Alep.FIM_LEG_20)),
            Map.entry("alepa", new Coberta(Alepa.UF, Alepa.LEGISLATURA_61, Alepa.FIM_LEG_61)),
            Map.entry("alepe", new Coberta(Alepe.UF, Alepe.LEGISLATURA_20, Alepe.FIM_LEG_20)),
            Map.entry("alerj", new Coberta(Alerj.UF, Alerj.LEGISLATURA_13, Alerj.FIM_LEG_13)),
            Map.entry("ales", new Coberta(Ales.UF, Ales.LEGISLATURA_20, Ales.FIM_LEG_20)),
            Map.entry("alesc", new Coberta(Alesc.UF, Alesc.LEGISLATURA_20, Alesc.FIM_LEG_20)),
            Map.entry("alese", new Coberta(Alese.UF, Alese.NUMERO_LEGISLATURA, Alese.FIM_LEG_20)),
            Map.entry("almt", new Coberta(Almt.UF, Almt.LEGISLATURA_20, Almt.FIM_LEG_20)),
            Map.entry("alrn", new Coberta(Alrn.UF, Alrn.NUMERO_LEGISLATURA, Alrn.FIM_LEG_63)),
            Map.entry("alrs", new Coberta(Alrs.UF, Alrs.LEGISLATURA_56, Alrs.FIM_LEG_56)),
            Map.entry("cldf", new Coberta(Cldf.UF, Cldf.LEGISLATURA_9, Cldf.FIM_LEG_9)));

    private HistoricoDeputados() {
    }

    /** Retrato de um parlamentar extraído da fonte oficial para consolidação no histórico. */
    public record Snapshot(String id, String nome, String partido, String fotoUrl, String extra, Prov prov, boolean licenciado) {

        public static Snapshot de(String id, String nome, String partido, String fotoUrl) {
            return new Snapshot(id, nome, partido, fotoUrl, null, null, false);
        }

        public static Snapshot de(String id, String nome, String partido, String fotoUrl, String extra, Prov prov) {
            return new Snapshot(id, nome, partido, fotoUrl, extra, prov, false);
        }

        /** Quem a listagem traz como licenciado: está nela e não exerce o mandato (ADR-0118). */
        public Snapshot comLicenca(boolean licenca) {
            return new Snapshot(id, nome, partido, fotoUrl, extra, prov, licenca);
        }
    }

    /** Registro persistido no arquivo bruto acumulado. */
    public record Salvo(String id, String nome, String partido, String fotoUrl, String extra, Prov prov,
                        LocalDate primeiroVistoEm, LocalDate ultimoVistoEm,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean licenciado,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean naSeguinte) {

        /** Quem já esteve numa lista da legislatura seguinte tem o mandato dela, mesmo que saia depois. */
        Salvo comSeguinte() {
            return new Salvo(id, nome, partido, fotoUrl, extra, prov, primeiroVistoEm, ultimoVistoEm, licenciado, true);
        }
    }

    /** Estrutura em disco de {@link #ARQUIVO}. */
    public record ListaSalva(List<Salvo> registros) {
    }

    /** Entrada consolidada para coleta ou normalização. */
    public record Entrada(String id, String nome, String partido, String fotoUrl, String extra, Prov prov,
                          LocalDate primeiroVistoEm, LocalDate ultimoVistoEm, boolean emExercicio, boolean licenciado,
                          boolean naCoberta, LegislaturaSeguinte seguinte) {

        /**
         * Mandatos da pessoa a partir do que o adaptador monta para a legislatura coberta. Só quem esteve na lista da
         * legislatura seguinte tem o mandato dela (ADR-0166).
         */
        public List<Mandato> mandatos(Mandato coberta) {
            return seguinte == null ? List.of(coberta) : seguinte.mandatos(coberta, naCoberta);
        }

        /** Quem saiu há até um ano segue acompanhado: a fonte ainda publica o que é do tempo no cargo (ADR-0114). */
        public boolean acompanhado(LocalDate hoje) {
            return emExercicio || ultimoVistoEm != null && !ultimoVistoEm.plusYears(1).isBefore(hoje);
        }

        public Prov provOu(Prov padrao) {
            return prov != null && prov.capturadoEm() != null ? prov : padrao;
        }

        public String situacao(String textoAtivo) {
            if (emExercicio) {
                return textoAtivo;
            }
            return licenciado ? "Fora de exercício (licença)" : "Fora de exercício";
        }

        public FonteUsada fonteUsada(Prov padrao) {
            Prov efetiva = provOu(padrao);
            return new FonteUsada(efetiva.fonteId(), efetiva.urlOrigem(), efetiva.capturadoEm());
        }
    }

    /** Registra os parlamentares atualmente em exercício no arquivo acumulado sem alterar os demais. */
    public static void registrar(Contexto ctx, String fonte, List<Snapshot> ativos, Prov provPadrao) {
        if (ctx == null || ativos == null || ativos.isEmpty()) {
            return;
        }
        mesclar(ctx, fonte, ativos, provPadrao, List.of());
    }

    /** Sobrecarga conveniente que mapeia registros brutos da fonte para {@link Snapshot}. */
    public static <T> void registrar(Contexto ctx, String fonte, List<T> ativos, Prov provPadrao,
                                     Function<T, Snapshot> mapear) {
        if (ctx == null || ativos == null || ativos.isEmpty()) {
            return;
        }
        registrar(ctx, fonte, mapearSnapshots(ativos, mapear), provPadrao);
    }

    /** Retorna os registros já salvos no histórico bruto (todos marcados como não ativos nesta leitura isolada). */
    public static List<Entrada> salvos(Contexto ctx, String fonte) {
        if (ctx == null) {
            return List.of();
        }
        List<Salvo> lista = ler(ctx.raw().resolve(fonte).resolve(ARQUIVO));
        List<Entrada> entradas = new ArrayList<>(lista.size());
        for (Salvo s : lista) {
            entradas.add(new Entrada(s.id(), s.nome(), s.partido(), s.fotoUrl(), s.extra(), s.prov(),
                    s.primeiroVistoEm(), s.ultimoVistoEm(), false, false, true, null));
        }
        return entradas;
    }

    public static List<Entrada> mesclar(Contexto ctx, String fonte, List<Snapshot> ativos, Prov provPadrao) {
        return mesclar(ctx, fonte, ativos, provPadrao, List.of());
    }

    /** Sobrecarga conveniente que mapeia registros brutos em exercício antes de consolidar o histórico. */
    public static <T> List<Entrada> mesclar(Contexto ctx, String fonte, List<T> ativos, Prov provPadrao,
                                            Function<T, Snapshot> mapear) {
        return mesclar(ctx, fonte, mapearSnapshots(ativos, mapear), provPadrao, List.of());
    }

    /** Como na normalização, com a conferência da listagem: se ela for suspeita, a fonte fica parcial, com o motivo no cursor. */
    public static <T> List<Entrada> mesclar(Contexto ctx, Coleta coleta, String fonte, List<T> ativos, Prov provPadrao,
                                            Function<T, Snapshot> mapear) {
        List<Snapshot> retrato = mapearSnapshots(ativos, mapear);
        conferir(ctx, coleta, fonte, retrato);
        List<Entrada> entradas = mesclar(ctx, fonte, retrato, provPadrao, List.of());
        registrarEspera(ctx, coleta, fonte);
        return entradas;
    }

    /** Da posse até a lista nova aparecer, o cursor da fonte mostra a legislatura que falta. O número faz as vezes do id. */
    static void registrarEspera(Contexto ctx, Coleta coleta, String fonte) {
        if (esperaALista(ctx, fonte)) {
            LegislaturaSeguinte s = seguinte(ctx, fonte);
            coleta.legislaturaNova(new Meta.LegislaturaNova(s.numero(), s.numero(), s.inicio(), s.fim(), null));
        }
    }

    /** Deixa a fonte parcial se a listagem trouxer menos da metade das pessoas da última válida (ADR-0104). */
    public static void conferir(Contexto ctx, Coleta coleta, String fonte, List<Snapshot> ativos) {
        Set<String> daUltimaListagem = daUltimaListagem(ler(ctx.raw().resolve(fonte).resolve(ARQUIVO)));
        if (listagemSuspeita(ativos, daUltimaListagem)) {
            coleta.falhaParcial(Coleta.LISTAGEM, textoDaSuspeita(ativos, daUltimaListagem));
        }
    }

    private static <T> List<Snapshot> mapearSnapshots(List<T> itens, Function<T, Snapshot> mapear) {
        if (itens == null || itens.isEmpty()) {
            return List.of();
        }
        List<Snapshot> lista = new ArrayList<>(itens.size());
        for (T item : itens) {
            lista.add(mapear.apply(item));
        }
        return lista;
    }

    /**
     * Combina os parlamentares do retrato atual, eventuais suplementares descobertos em índice oficial (como o sitemap da
     * ALESC) e os parlamentares vistos em coletas anteriores. Persiste o histórico atualizado e devolve a lista unificada
     * indicando quem segue em exercício nesta leitura: quem está no retrato e não está licenciado.
     */
    public static List<Entrada> mesclar(Contexto ctx, String fonte, List<Snapshot> ativos, Prov provPadrao,
                                        List<Snapshot> suplementares) {
        Path arquivo = ctx.raw().resolve(fonte).resolve(ARQUIVO);
        List<Salvo> anteriores = ler(arquivo);
        Map<String, Salvo> porId = new LinkedHashMap<>();
        for (Salvo s : anteriores) {
            if (s.id() != null && !s.id().isBlank()) {
                porId.put(s.id(), s);
            }
        }

        LocalDate hoje = hoje(ctx);
        Set<String> naListagem = new HashSet<>();
        Set<String> daUltimaListagem = daUltimaListagem(anteriores);
        if (listagemSuspeita(ativos, daUltimaListagem)) {
            System.err.println(fonte + ": " + textoDaSuspeita(ativos, daUltimaListagem));
            naListagem.addAll(daUltimaListagem);
        } else if (ativos != null) {
            for (Snapshot a : ativos) {
                if (a == null || a.id() == null || a.id().isBlank()) {
                    continue;
                }
                naListagem.add(a.id());
                Salvo prev = porId.get(a.id());
                LocalDate primeiro = prev != null && prev.primeiroVistoEm() != null ? prev.primeiroVistoEm() : hoje;
                String nome = naoVazio(a.nome(), prev == null ? null : prev.nome());
                String partido = naoVazio(a.partido(), prev == null ? null : prev.partido());
                String foto = naoVazio(a.fotoUrl(), prev == null ? null : prev.fotoUrl());
                String extra = naoVazio(a.extra(), prev == null ? null : prev.extra());
                Prov prov = a.prov() != null ? a.prov() : (provPadrao != null ? provPadrao : (prev == null ? null : prev.prov()));
                porId.put(a.id(), new Salvo(a.id(), nome, partido, foto, extra, prov, primeiro, hoje, a.licenciado() ? true : null,
                        prev == null ? null : prev.naSeguinte()));
            }
        }

        Coberta coberta = COBERTAS.get(fonte);
        LegislaturaSeguinte seguinte = seguinte(ctx, fonte);
        LocalDate primeiroDiaDepois = seguinte != null ? seguinte.inicio() : coberta != null ? coberta.fim().plusDays(1) : null;
        if (seguinte != null && listaDaSeguinte(porId.values(), naListagem, seguinte, hoje)) {
            for (String id : naListagem) {
                porId.computeIfPresent(id, (chave, s) -> s.comSeguinte());
            }
        }

        if (suplementares != null) {
            for (Snapshot sup : suplementares) {
                if (sup == null || sup.id() == null || sup.id().isBlank() || naListagem.contains(sup.id())) {
                    continue;
                }
                Salvo prev = porId.get(sup.id());
                if (prev == null) {
                    Prov prov = sup.prov() != null ? sup.prov() : provPadrao;
                    porId.put(sup.id(), new Salvo(sup.id(), sup.nome(), sup.partido(), sup.fotoUrl(), sup.extra(),
                            prov, null, null, null, null));
                } else {
                    String nome = naoVazio(prev.nome(), sup.nome());
                    String partido = naoVazio(prev.partido(), sup.partido());
                    String foto = naoVazio(prev.fotoUrl(), sup.fotoUrl());
                    String extra = naoVazio(prev.extra(), sup.extra());
                    Prov prov = prev.prov() != null ? prev.prov() : (sup.prov() != null ? sup.prov() : provPadrao);
                    porId.put(sup.id(), new Salvo(sup.id(), nome, partido, foto, extra, prov,
                            prev.primeiroVistoEm(), prev.ultimoVistoEm(), prev.licenciado(), prev.naSeguinte()));
                }
            }
        }

        List<Salvo> atualizados = List.copyOf(porId.values());
        if (!atualizados.isEmpty() && (!Files.exists(arquivo) || !Objects.equals(anteriores, atualizados))) {
            Json.gravar(arquivo, new ListaSalva(atualizados), true);
        }

        List<Entrada> resultado = new ArrayList<>(atualizados.size());
        int vistosDepoisDoFim = 0;
        for (Salvo s : atualizados) {
            boolean naSeguinte = seguinte != null && Boolean.TRUE.equals(s.naSeguinte());
            boolean naCoberta = !vistoSoDepois(s, primeiroDiaDepois);
            if (!naCoberta && !naSeguinte) {
                // Segue no arquivo acumulado, para quando a listagem for reconhecida como a da legislatura nova.
                vistosDepoisDoFim++;
                continue;
            }
            boolean presente = naListagem.contains(s.id());
            boolean licenciado = presente && Boolean.TRUE.equals(s.licenciado());
            resultado.add(new Entrada(s.id(), s.nome(), s.partido(), s.fotoUrl(), s.extra(), s.prov(),
                    s.primeiroVistoEm(), s.ultimoVistoEm(), presente && !licenciado, licenciado, naCoberta, naSeguinte ? seguinte : null));
        }
        if (vistosDepoisDoFim > 0) {
            System.out.println(fonte + ": " + vistosDepoisDoFim + " parlamentares vistos só depois da legislatura"
                    + " coberta ficam fora até a listagem ser a da legislatura nova (ADR-0166)");
        }
        return resultado;
    }

    /** Quem estava na última listagem válida: os que têm a data mais recente em que alguém foi visto. */
    private static Set<String> daUltimaListagem(List<Salvo> anteriores) {
        LocalDate ultima = null;
        for (Salvo s : anteriores) {
            if (s.ultimoVistoEm() != null && (ultima == null || s.ultimoVistoEm().isAfter(ultima))) {
                ultima = s.ultimoVistoEm();
            }
        }
        Set<String> ids = new HashSet<>();
        for (Salvo s : anteriores) {
            if (ultima != null && ultima.equals(s.ultimoVistoEm())) {
                ids.add(s.id());
            }
        }
        return ids;
    }

    /**
     * Listagem com menos da metade das pessoas da última válida: a página mudou ou veio pela metade. A ausência nela não
     * diz que alguém deixou o cargo, e vale a listagem anterior (ADR-0104).
     */
    private static boolean listagemSuspeita(List<Snapshot> ativos, Set<String> daUltimaListagem) {
        return (ativos == null ? 0 : ativos.size()) * 2 < daUltimaListagem.size();
    }

    private static String textoDaSuspeita(List<Snapshot> ativos, Set<String> daUltimaListagem) {
        return "a listagem trouxe " + (ativos == null ? 0 : ativos.size()) + " pessoa(s), e a última válida tinha "
                + daUltimaListagem.size() + "; vale a anterior (ADR-0104)";
    }

    /** Quem foi visto pela primeira vez quando a legislatura coberta já tinha acabado é da legislatura seguinte. */
    static boolean vistoSoDepois(Salvo salvo, LocalDate primeiroDiaDepois) {
        return primeiroDiaDepois != null && salvo.primeiroVistoEm() != null && !salvo.primeiroVistoEm().isBefore(primeiroDiaDepois);
    }

    private static LegislaturaSeguinte seguinte(Contexto ctx, String fonte) {
        Coberta coberta = COBERTAS.get(fonte);
        return coberta == null ? null : LegislaturaSeguinte.da(ctx, coberta.uf(), coberta.numero(), coberta.fim());
    }

    /**
     * A listagem é a da legislatura seguinte se, depois da posse, traz de uma vez vários nomes que a casa não tinha
     * (ADR-0166). Sem ninguém visto antes da posse, o arquivo acumulado foi refeito e não dá para saber quem é estreante.
     */
    private static boolean listaDaSeguinte(Collection<Salvo> registros, Set<String> naListagem, LegislaturaSeguinte seguinte,
                                           LocalDate hoje) {
        if (!seguinte.comecou(hoje)) {
            return false;
        }
        int estreantes = 0;
        boolean haAnteriores = false;
        for (Salvo s : registros) {
            boolean depois = vistoSoDepois(s, seguinte.inicio());
            haAnteriores |= !depois && s.primeiroVistoEm() != null;
            if (depois && naListagem.contains(s.id())) {
                estreantes++;
            }
        }
        return haAnteriores && LegislaturaSeguinte.reconhecida(naListagem.size(), estreantes);
    }

    /**
     * Renovação da listagem: semanal e, da posse até a lista da legislatura nova aparecer, a cada execução. Sem isso, a virada
     * esperaria até uma semana pelo dia do rodízio.
     */
    static Coleta.Politica politicaDaLista(Contexto ctx, String fonte) {
        return esperaALista(ctx, fonte) ? Coleta.Politica.SEMPRE : Coleta.Politica.SEMANAL;
    }

    private static boolean esperaALista(Contexto ctx, String fonte) {
        LegislaturaSeguinte seguinte = seguinte(ctx, fonte);
        if (seguinte == null || !seguinte.comecou(hoje(ctx))) {
            return false;
        }
        for (Salvo s : ler(ctx.raw().resolve(fonte).resolve(ARQUIVO))) {
            if (Boolean.TRUE.equals(s.naSeguinte())) {
                return false;
            }
        }
        return true;
    }

    private static List<Salvo> ler(Path arquivo) {
        if (!Files.exists(arquivo)) {
            return List.of();
        }
        try {
            ListaSalva salva = Json.ler(arquivo, ListaSalva.class);
            return salva == null || salva.registros() == null ? List.of() : salva.registros();
        } catch (Exception e) {
            System.err.println("historico-deputados: aviso ao ler " + arquivo + ": " + e.getMessage());
            return List.of();
        }
    }

    private static LocalDate hoje(Contexto ctx) {
        return ctx != null && ctx.agora() != null ? ctx.hoje() : LocalDate.now(ZoneOffset.UTC);
    }

    private static String naoVazio(String preferido, String reserva) {
        return preferido != null && !preferido.isBlank() ? preferido : reserva;
    }
}
