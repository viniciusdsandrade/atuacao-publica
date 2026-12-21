package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import tools.jackson.databind.JsonNode;

/**
 * Despesa do Executivo da BA pelo painel de despesas (ADR-0083) e decretos do Legisla Bahia (ADR-0090 e ADR-0141).
 * Fixtures minimizadas do arquivo de 2026-11-21 e das páginas de 2026-12-21.
 */
class ExecutivoBaTest {

    @Test
    void somaOPagoDoExecutivoPorMesEOrgaoDesde2022() throws Exception {
        String csv = "﻿\"MES_EXERCICIO\";\"ANO_EXERCICIO\";\"NOM_PODER_ORCAMENTO\";\"NOM_ORGAO_ORCAMENTO\";\"VAL_EMPENHADO_TOTAL\";\"VAL_PAGO\"\n"
                + "\"3\";\"2026\";\"Executivo\";\"Secretaria da Saúde\";\"10,00\";\"1000,50\"\n"
                + "\"3\";\"2026\";\"Executivo\";\"Secretaria da Saúde\";\"10,00\";\"20,25\"\n"
                + "\"3\";\"2026\";\"Executivo\";\"Secretaria da Saúde\";\"10,00\";\"0,00\"\n"
                + "\"3\";\"2026\";\"Legislativo\";\"Assembleia Legislativa da Bahia\";\"10,00\";\"5,00\"\n"
                + "\"1\";\"2021\";\"Executivo\";\"Secretaria da Saúde\";\"10,00\";\"7,00\"\n";
        Map<String, BigDecimal> valor = new TreeMap<>();
        Map<String, Integer> linhas = new TreeMap<>();

        ExecutivoBa.somar(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), valor, linhas);

        assertEquals(Map.of("2026|03|Secretaria da Saúde", new BigDecimal("1020.75")), valor);
        assertEquals(2, linhas.get("2026|03|Secretaria da Saúde"));
        assertEquals(List.of("1", "2013", "Legislativo"), ExecutivoBa.campos("\"1\";\"2013\";\"Legislativo\""));
    }

    @Test
    void decretoNumeradoDoLegislaBahia() {
        String html = "<tr><td><span> <a href=\"/documentos/decreto-no-23570-de-31-de-marco-de-2025\"><b class=\"clearfix\">"
                + "<a href=\"/documentos/decreto-no-23570-de-31-de-marco-de-2025\" hreflang=\"pt-br\">DECRETO Nº 23.570 DE 31 DE MARÇO DE 2025</a>"
                + "</b></a> Homologa o Decreto Municipal de &quot;Situação de Emergência” que indica. </span> </td></tr>"
                + "<tr><td><span><a href=\"/documentos/decreto-no-23001-de-1o-de-janeiro-de-2025\"><b class=\"clearfix\">"
                + "<a href=\"/documentos/decreto-no-23001-de-1o-de-janeiro-de-2025\" hreflang=\"pt-br\">DECRETO Nº 23.001 DE 1º DE JANEIRO DE 2025</a>"
                + "</b></a> Dispõe sobre o calendário. </span></td></tr>";

        List<ExecutivoSp.Ato> atos = ExecutivoBa.decretos(html, YearMonth.of(2025, 3), null);

        assertEquals(2, atos.size());
        assertEquals("ba-dec-23570", atos.get(0).idFonte());
        assertEquals("2025-03-31", atos.get(0).data());
        assertEquals("Decreto nº 23.570", atos.get(0).nome());
        assertEquals("Homologa o Decreto Municipal de \"Situação de Emergência” que indica.", atos.get(0).ementa());
        assertEquals("2025-01-01", atos.get(1).data());
    }

    @Test
    void tituloDigitadoForaDoPadraoSegueSendoDecreto() {
        String html = item("DECRETO Nº 21.274 DE 29 DE MARÇO DE\u00a0 2022")
                + item("DECRETO Nº 21.842 DE 29 DEZEMBRO DE 2022")
                + item("DECRETO Nº 22.429 DE 06 DE DEZEMBRO DE 2023vv")
                + item("DECRETO Nº 21. 231 DE 08 DE MARÇO DE 2022")
                + item("\u200b\u200bDECRETO Nº 23.181 DE 24 DE OUTUBRO DE 2024.")
                + item("\u00a0DECRETO Nº 23.205 DE 06 DE NOVEMBRO 2024")
                + item("DECRETO Nº 24.982 DE0 09 DE DEZEMBRO DE 2026")
                + item("DECRETO Nº 24.327 DE 02 DE FEVREIRO DE 2026")
                // Outra numeração, ou nem decreto: ficam de fora.
                + item("DECRETO FINANCEIRO Nº 44 DE 30 DE MAIO DE 2022")
                + item("DECRETOS SIMPLES DOE 28.07.2023")
                + item("PORTARIA Nº 09 DE 07 DE FEVEREIRO DE 2022")
                + item("LEI Nº 15.064 DE 19 DE DEZEMBRO DE 2025");

        List<String> lidos = new ArrayList<>();
        ExecutivoBa.decretos(html, YearMonth.of(2026, 2), null).forEach(a -> lidos.add(a.numero() + " " + a.data()));

        assertEquals(List.of("21274 2022-03-29", "21842 2022-12-29", "22429 2023-12-06", "21231 2022-03-08",
                "23181 2024-10-24", "23205 2024-11-06", "24982 2026-12-09", "24327 2026-02-02"), lidos);
        // Mês ilegível num título de outro ano: o índice da consulta não diz a data.
        assertEquals(List.of(), ExecutivoBa.decretos(item("DECRETO Nº 24.327 DE 02 DE FEVREIRO DE 2026"), YearMonth.of(2025, 2), null));
    }

    @Test
    void paginaCheiaComTituloIlegivelNaoEncerraOMes(@TempDir Path pasta) throws Exception {
        Contexto ctx = new Contexto(pasta, pasta.resolve("data"), null, null, Instant.parse("2026-07-01T12:00:00Z"), null);
        String paginador = "<a href=\"?categoria%5B2%5D=2&amp;data%5Bmin%5D=2026-06-01&amp;exp=&amp;page=0\" title=\"Página atual\">1</a>"
                + "<a href=\"?categoria%5B2%5D=2&amp;data%5Bmin%5D=2026-06-01&amp;exp=&amp;page=2\" rel=\"last\">Última</a>";
        assertEquals(2, ExecutivoBa.ultimaPagina(paginador));
        assertEquals(0, ExecutivoBa.ultimaPagina("<a href=\"/documentos?page=7\">sem paginador</a>"));

        gravar(ctx, "2025-01-0", item("DECRETO Nº 24.578 DE 02 DE JANEIRO DE 1975"));
        gravar(ctx, "2026-06-0", item("DECRETOS SIMPLES DOE 28.06.2026") + item("DECRETO Nº 24.601 DE 30 DE JUNHO DE 2026") + paginador);
        // A página 1 falhou na coleta: a 2 vale mesmo assim.
        gravar(ctx, "2026-06-2", item("DECRETO Nº 24.578 DE 11 DE JUNHO DE 2026") + paginador);

        new ExecutivoBa().normalize(ctx);

        List<String> lidos = new ArrayList<>();
        for (JsonNode ato : Json.ler(ctx.normalizado().resolve("executivoba/atos.json"))) {
            lidos.add(Json.texto(ato, "id_fonte") + " " + Json.texto(ato, "data"));
        }
        assertEquals(List.of("ba-dec-24601 2026-06-30", "ba-dec-24578 2026-06-11"), lidos);
    }

    private static String item(String titulo) {
        String slug = "/documentos/decreto";
        return "<tr><td><span><a href=\"" + slug + "\"><b class=\"clearfix\"><a href=\"" + slug + "\" hreflang=\"pt-br\">" + titulo
                + "</a></b></a>\n Dispõe sobre o exemplo. </span></td></tr>";
    }

    private static void gravar(Contexto ctx, String pagina, String html) throws Exception {
        Path arquivo = ctx.raw().resolve("executivoba/decretos").resolve(pagina + ".html");
        Files.createDirectories(arquivo.getParent());
        Files.writeString(arquivo, html);
        Json.gravar(arquivo.resolveSibling(pagina + ".html.meta.json"), new Coleta.Arquivo("https://exemplo.invalid/" + pagina,
                ctx.relativo(arquivo), "0".repeat(64), html.length(), ctx.agora()), true);
    }
}
