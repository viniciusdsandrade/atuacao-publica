package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaplMesaTest {

    @Test
    void mesaSemDataFicaComADaSessaoLegislativa(@TempDir Path tmp) throws Exception {
        Contexto ctx = new Contexto(tmp, tmp.resolve("data"), null, null, Instant.parse("2026-12-03T00:00:00Z"), null);
        Path arquivo = ctx.raw().resolve("aleac").resolve(SaplMesa.ARQUIVO);
        Files.createDirectories(arquivo.getParent());
        Files.writeString(arquivo, """
                {"results": [
                  {"id": 67, "__str__": "4º (2026 - 2026) (Atual)", "data_inicio": "2026-02-03", "data_fim": "2026-12-31", "legislatura": 16},
                  {"id": 64, "__str__": "1º (2023 - 2023)", "data_inicio": "2023-02-01", "data_fim": "2023-12-31", "legislatura": 16}]}
                """);
        Json.gravar(arquivo.resolveSibling(SaplMesa.ARQUIVO + ".meta.json"),
                new Coleta.Arquivo("https://exemplo.invalid/", "raw/aleac/" + SaplMesa.ARQUIVO, "x", 300, Instant.now()), true);
        Map<Integer, SaplMesa.Periodo> sessoes = SaplMesa.sessoes(ctx, "aleac");

        // O texto da fonte traz também o período da legislatura. Ele não é o período da Mesa.
        assertEquals(new SaplMesa.Periodo(LocalDate.of(2026, 2, 3), LocalDate.of(2026, 12, 31)), SaplMesa.periodo(Json.FONTE.readTree("""
                {"id": 56, "__str__": "Mesa da 4º (2026 - 2026) (Atual) sessao da 16ª (2023 - 2027) (Atual) Legislatura",
                 "data_inicio": null, "data_fim": null, "sessao_legislativa": 67}
                """), sessoes));
        assertEquals(new SaplMesa.Periodo(LocalDate.of(2019, 2, 5), LocalDate.of(2019, 12, 23)), SaplMesa.periodo(Json.FONTE.readTree("""
                {"id": 47, "data_inicio": "2019-02-05", "data_fim": "2019-12-23", "sessao_legislativa": 60}
                """), sessoes));
        assertEquals(new SaplMesa.Periodo(null, null), SaplMesa.periodo(Json.FONTE.readTree("""
                {"id": 1, "data_inicio": null, "data_fim": null, "sessao_legislativa": 999}
                """), sessoes));
    }
}
