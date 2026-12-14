package etl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import etl.fontes.Agenda;
import etl.fontes.Alba;
import etl.fontes.Alerj;
import etl.fontes.Alrs;
import etl.fontes.Alece;
import etl.fontes.Alego;
import etl.fontes.Alepa;
import etl.fontes.Alepe;
import etl.fontes.Ales;
import etl.fontes.Alesc;
import etl.fontes.Alep;
import etl.fontes.Alesp;
import etl.fontes.Almg;
import etl.fontes.Almt;
import etl.fontes.Alems;
import etl.fontes.Alpb;
import etl.fontes.Aleam;
import etl.fontes.Aleal;
import etl.fontes.Alero;
import etl.fontes.Alepi;
import etl.fontes.Alrn;
import etl.fontes.Aleto;
import etl.fontes.Alese;
import etl.fontes.Alema;
import etl.fontes.Aleac;
import etl.fontes.Alerr;
import etl.fontes.Alap;
import etl.fontes.Camara;
import etl.fontes.Caraguatatuba;
import etl.fontes.Cgu;
import etl.fontes.Cldf;
import etl.fontes.Cmsp;
import etl.fontes.Contrib;
import etl.fontes.Executivo;
import etl.fontes.ExecutivoAc;
import etl.fontes.ExecutivoBa;
import etl.fontes.ExecutivoDf;
import etl.fontes.ExecutivoEs;
import etl.fontes.ExecutivoGo;
import etl.fontes.ExecutivoMg;
import etl.fontes.ExecutivoMs;
import etl.fontes.ExecutivoPe;
import etl.fontes.ExecutivoPi;
import etl.fontes.ExecutivoPr;
import etl.fontes.ExecutivoRn;
import etl.fontes.ExecutivoRo;
import etl.fontes.ExecutivoSc;
import etl.fontes.ExecutivoSe;
import etl.fontes.ExecutivoTo;
import etl.fontes.ExecutivoRs;
import etl.fontes.ExecutivoSp;
import etl.fontes.Paulinia;
import etl.fontes.Sapl;
import etl.fontes.TceSp;
import etl.fontes.Senado;
import etl.fontes.Tse;

/** Ponto de entrada: {@code java -jar etl.jar <fetch|normalize|publish> [fonte]}, a partir da raiz do repositório. */
public final class Main {

    private static final Map<String, Fonte> FONTES = new LinkedHashMap<>();

    static {
        registrar(new Camara());
        registrar(new Senado());
        registrar(new Tse());
        registrar(new Executivo());
        registrar(new Contrib());
        registrar(new Catalogo());
        registrar(new Sapl());
        registrar(new TceSp());
        registrar(new Cgu());
        registrar(new Agenda());
        registrar(new Alesp());
        registrar(new ExecutivoSp());
        registrar(new ExecutivoMg());
        registrar(new ExecutivoGo());
        registrar(new ExecutivoEs());
        registrar(new ExecutivoRs());
        registrar(new ExecutivoBa());
        registrar(new ExecutivoPe());
        registrar(new ExecutivoSc());
        registrar(new ExecutivoMs());
        registrar(new ExecutivoDf());
        registrar(new ExecutivoAc());
        registrar(new ExecutivoPr());
        registrar(new ExecutivoSe());
        registrar(new ExecutivoRn());
        registrar(new ExecutivoRo());
        registrar(new ExecutivoTo());
        registrar(new ExecutivoPi());
        registrar(new Almg());
        registrar(new Alep());
        registrar(new Alba());
        registrar(new Alerj());
        registrar(new Alrs());
        registrar(new Alece());
        registrar(new Alesc());
        registrar(new Alego());
        registrar(new Ales());
        registrar(new Alepa());
        registrar(new Alepe());
        registrar(new Cldf());
        registrar(new Almt());
        registrar(new Alems());
        registrar(new Alpb());
        registrar(new Aleam());
        registrar(new Aleal());
        registrar(new Alero());
        registrar(new Alepi());
        registrar(new Alrn());
        registrar(new Aleto());
        registrar(new Alese());
        registrar(new Alema());
        registrar(new Aleac());
        registrar(new Alerr());
        registrar(new Alap());
        registrar(new Cmsp());
        registrar(new Caraguatatuba());
        registrar(new Paulinia());
    }

    /** Fontes que rodam quando o comando não recebe fonte. contrib e fontes rodam só quando pedidas no fetch. */
    private static final List<String> FETCH_PADRAO = List.of("camara", "senado", "tse", "executivo", "sapl", "tcesp", "cgu", "agenda", "alesp", "executivosp", "executivomg", "executivogo", "executivoes", "executivors", "executivoba", "executivope", "executivosc", "executivoms", "executivodf", "executivoac", "executivopr", "executivose", "executivorn", "executivoro", "executivoto", "executivopi", "almg", "alep", "alba", "alerj", "alrs", "alece", "alesc", "alego", "ales", "alepa", "alepe", "cldf", "almt", "alems", "alpb", "aleam", "aleal", "alero", "alepi", "alrn", "aleto", "alese", "alema", "aleac", "alerr", "alap", "cmsp", "caraguatatuba", "paulinia");
    private static final List<String> NORMALIZE_PADRAO = List.of("camara", "senado", "tse", "executivo", "contrib", "sapl", "tcesp", "cgu", "agenda", "alesp", "executivosp", "executivomg", "executivogo", "executivoes", "executivors", "executivoba", "executivope", "executivosc", "executivoms", "executivodf", "executivoac", "executivopr", "executivose", "executivorn", "executivoro", "executivoto", "executivopi", "almg", "alep", "alba", "alerj", "alrs", "alece", "alesc", "alego", "ales", "alepa", "alepe", "cldf", "almt", "alems", "alpb", "aleam", "aleal", "alero", "alepi", "alrn", "aleto", "alese", "alema", "aleac", "alerr", "alap", "cmsp", "caraguatatuba", "paulinia");

    public static void main(String[] args) {
        // O validador de schema usa SLF4J sem provedor; o aviso de "no providers" não interessa aqui.
        System.setProperty("slf4j.internal.verbosity", "ERROR");
        if (args.length == 0 || !List.of("fetch", "normalize", "publish", "dumps", "conferir").contains(args[0])
                || (args.length > 1 && !FONTES.containsKey(args[1]))) {
            System.err.println("uso: java -jar etl/target/etl.jar <fetch|normalize|publish|dumps|conferir> [fonte]");
            System.err.println("fontes: " + String.join(", ", FONTES.keySet()));
            System.exit(2);
        }
        String agoraFixo = System.getenv("ETL_AGORA");
        if (args[0].equals("fetch") && agoraFixo != null && !agoraFixo.isBlank()) {
            System.err.println("ETL_AGORA vale só para normalize e publish: o fetch não pede às fontes dados de uma data simulada");
            System.exit(2);
        }
        Contexto ctx = Contexto.doAmbiente();
        String filtro = args.length > 1 ? args[1] : null;
        int codigo = switch (args[0]) {
            case "fetch" -> fetch(ctx, selecionar(filtro, FETCH_PADRAO));
            case "normalize" -> normalize(ctx, selecionar(filtro, NORMALIZE_PADRAO));
            case "dumps" -> new Publicador(ctx).gerarDumpsDoIndiceExistente();
            case "conferir" -> Conferencia.executar(ctx);
            default -> new Publicador(ctx).publicar();
        };
        System.exit(codigo);
    }

    private static void registrar(Fonte fonte) {
        FONTES.put(fonte.nome(), fonte);
    }

    private static List<Fonte> selecionar(String filtro, List<String> padrao) {
        List<Fonte> selecionadas = new ArrayList<>();
        for (String nome : filtro == null ? padrao : List.of(filtro)) {
            selecionadas.add(FONTES.get(nome));
        }
        return selecionadas;
    }

    /** Cada fonte roda isolada: a falha de uma não impede as outras. O cursor registra o resultado. */
    static int fetch(Contexto ctx, List<Fonte> fontes) {
        int falhas = 0;
        for (Fonte fonte : fontes) {
            if (Coleta.prazoDoJobEsgotado()) {
                // Sem coleta, o cursor não muda: a data da última coleta válida não anda sem dado novo.
                System.err.println(fonte.nome() + ": prazo do job esgotado; coleta não iniciada, vale o cache");
                continue;
            }
            Meta.Cursor anterior = Meta.cursor(ctx, fonte.nome());
            Coleta coleta = new Coleta(ctx, fonte.nome());
            String status = "ok";
            List<String> erros = List.of();
            System.out.println(fonte.nome() + ": coleta iniciada");
            // Processo encerrado no meio da coleta (limite de tempo do CI): o cursor registra a falha.
            Thread interrompida = new Thread(() -> {
                System.err.println(coleta.resumo() + "; coleta interrompida antes do fim");
                Meta.gravar(ctx, cursor(ctx, fonte, coleta, anterior, "falha", List.of("coleta interrompida antes do fim")));
            });
            Runtime.getRuntime().addShutdownHook(interrompida);
            try {
                fonte.fetch(ctx, coleta);
                if (!coleta.reservasUsadas().isEmpty()) {
                    status = "parcial";
                    erros = coleta.reservasUsadas();
                    erros.forEach(e -> System.err.println(fonte.nome() + ": coleta parcial: " + e));
                }
            } catch (Exception e) {
                status = "falha";
                erros = List.of(mensagem(e));
                falhas++;
                System.err.println(fonte.nome() + ": falha na coleta: " + mensagem(e));
            } finally {
                Runtime.getRuntime().removeShutdownHook(interrompida);
            }
            System.out.println(coleta.resumo());
            Meta.gravar(ctx, cursor(ctx, fonte, coleta, anterior, status, erros));
        }
        return falhas == 0 ? 0 : 1;
    }

    /** Em falha, o cursor mantém a última coleta válida e o que ela trouxe. */
    private static Meta.Cursor cursor(Contexto ctx, Fonte fonte, Coleta coleta, Meta.Cursor anterior, String status,
                                      List<String> erros) {
        boolean coletou = !"falha".equals(status);
        return new Meta.Cursor(fonte.nome(), status, ctx.agora(),
                coletou ? ctx.agora() : anterior.ultimaColetaOk(),
                coletou ? periodo(coleta, anterior) : anterior.periodo(),
                coletou ? coleta.contagens() : anterior.contagens(),
                coletou ? coleta.arquivos() : anterior.arquivos(), erros,
                coletou ? coleta.parciais(anterior.parciais()) : anterior.parciais(),
                coletou ? coleta.legislaturaNova() : anterior.legislaturaNova());
    }

    static int normalize(Contexto ctx, List<Fonte> fontes) {
        int falhas = 0;
        for (Fonte fonte : fontes) {
            try {
                fonte.normalize(ctx);
            } catch (Exception e) {
                falhas++;
                System.err.println(fonte.nome() + ": falha na normalização: " + mensagem(e));
            }
        }
        return falhas == 0 ? 0 : 1;
    }

    private static Meta.Periodo periodo(Coleta coleta, Meta.Cursor anterior) {
        return coleta.periodo() != null ? coleta.periodo() : anterior.periodo();
    }

    static String mensagem(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
