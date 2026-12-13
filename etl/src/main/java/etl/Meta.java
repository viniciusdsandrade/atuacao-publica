package etl;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Cursor por fonte (_meta/{fonte}.json) e relatório de execução (_meta/execucao.json). */
public final class Meta {

    public record Periodo(LocalDate inicio, LocalDate fim) {
    }

    /**
     * Grupo de arquivos que a coleta não atualizou. A data é a da cópia mais antiga em uso ou, no grupo sem cópia, a da
     * primeira das execuções seguidas em que ele faltou (ADR-0107).
     */
    public record Parcial(String grupo, int arquivos, Instant desde, String erro) {
    }

    /**
     * Legislatura que a fonte publicou depois da coberta pelo adaptador (ADR-0132). Mandatos nulos quando a consulta deles
     * falhou.
     */
    public record LegislaturaNova(int numero, int id, LocalDate inicio, LocalDate fim, Integer mandatos) {
    }

    public record Cursor(String fonte, String status, Instant ultimaExecucao, Instant ultimaColetaOk, Periodo periodo,
                         Map<String, Integer> contagens, List<Coleta.Arquivo> arquivos, List<String> erros, List<Parcial> parciais,
                         LegislaturaNova legislaturaNova) {

        public Cursor {
            // O cursor gravado antes do ADR-0107 não tem o campo.
            parciais = parciais == null ? List.of() : List.copyOf(parciais);
        }

        public static Cursor vazio(String fonte) {
            return new Cursor(fonte, "nao_executada", null, null, null, Map.of(), List.of(), List.of(), List.of(), null);
        }

        /** Data do dado mais antigo sem atualização. Nula quando a última coleta não foi parcial. */
        public Instant parcialDesde() {
            Instant primeira = null;
            for (Parcial p : "parcial".equals(status) ? parciais : List.<Parcial>of()) {
                if (primeira == null || p.desde().isBefore(primeira)) {
                    primeira = p.desde();
                }
            }
            return primeira;
        }

        /** Falha na coleta ou coleta parcial: parte dos dados pode vir de coleta anterior. */
        public boolean desatualizado() {
            return "falha".equals(status) || "parcial".equals(status);
        }
    }

    public record Projeto(String nome, String versao, String repositorioUrl) {
    }

    public record StatusFonte(String fonte, String status, Instant ultimaColetaOk, String mensagem, Instant parcialDesde) {
    }

    /** Cargo e ente com menos da metade dos perfis em exercício da publicação anterior (ADR-0107). */
    public record Queda(String cargo, String ente, int antes, int depois) {
    }

    public record Rejeitado(String arquivo, String motivo) {
    }

    public record Execucao(Projeto projeto, Instant iniciadoEm, Instant terminadoEm, List<StatusFonte> fontes,
                           int publicados, List<Rejeitado> rejeitados, List<Queda> quedas) {
    }

    private Meta() {
    }

    public static Path pasta(Contexto ctx) {
        return ctx.publicado().resolve("_meta");
    }

    public static Cursor cursor(Contexto ctx, String fonte) {
        Path arquivo = pasta(ctx).resolve(fonte + ".json");
        return Files.exists(arquivo) ? Json.ler(arquivo, Cursor.class) : Cursor.vazio(fonte);
    }

    public static void gravar(Contexto ctx, Cursor cursor) {
        Json.gravar(pasta(ctx).resolve(cursor.fonte() + ".json"), cursor, true);
    }
}
