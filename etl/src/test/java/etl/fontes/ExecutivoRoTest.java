package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import etl.Coleta;
import etl.Contexto;
import etl.Http;
import etl.Json;
import etl.Texto;
import etl.fontes.ExecutivoSp.Ato;
import tools.jackson.databind.JsonNode;

/** Decretos do Executivo de Rondônia (ADR-0125). Fixture minimizada das listas do Consulegis de 2026-12-10. */
class ExecutivoRoTest {

    private static final String ANTES = """
            <form method="post" action="./listdecnum.aspx?ano=%d" id="form1">
            <input type="hidden" name="__VIEWSTATE" id="__VIEWSTATE" value="ZCpxt+HJBXd" />
            <span id="ContentPlaceHolder1_Label1" style="font-weight: 700; color: #666666">%s</span>
            """;
    private static final String DEPOIS = """
            </td>
            </tr>
            </table>
            <a href="javascript:window.history.go(-1)"><img id="ContentPlaceHolder1_Back0" border="0" src="image/Backpage.png" /></a>
            """;
    private static final String ABRE_CREDITO = "Abre no orçamento-programa anual do estado de Rondônia crédito adicional suplementar por anulação, "
            + "até o valor de R$ 3.592.800,00, para reforço de dotações consignadas no vigente orçamento. SEI N° 0035.003658/2026-13.";
    private static final String TABELA = "<table id=\"ContentPlaceHolder1_DataList1\" cellspacing=\"0\" width=\"564\" style=\"text-align: justify\">\n"
            + item(0, "45845", "Decreto n. 32330, de 26-11-2026", "D32330.pdf",
                    "Prorroga cedência de Oficial da Polícia Militar de Rondônia e dá outras providências. SEI N° 0010.047035/2024-79.")
            + item(1, "45844", "Decreto n. 32329, de 26-11-2026", "D32329.pdf", ABRE_CREDITO)
            // O mesmo decreto, cadastrado duas vezes. A ordem dos dois na lista da fonte varia.
            + item(2, "45843", "Decreto n. 32329, de 26-11-2026", "D32329.pdf", ABRE_CREDITO)
            // Dois espaços no título, como em parte dos registros de 2025.
            + item(3, "43110", "Decreto n.  30725, de 01-09-2025", "D30725.pdf",
                    "Altera dispositivos do Decreto n° 28.343, de 18 de agosto de 2023.")
            // Registro de teste da fonte: sem "Decreto n." e sem número.
            + item(4, "43301", ", de 08-10-2025", "ct.txt", ABRE_CREDITO)
            // Data que não existe: sintético.
            + item(5, "40001", "Decreto n. 29001, de 31-02-2024", "D29001.pdf", "Regulamenta a Lei n° 5.737, de 22 de janeiro de 2024.")
            + """
            <tr>
            <td>
            <table align="center">
             <tr><td><center><strong> </strong></center></td></tr>
                   </table>""";
    private static final String VAZIA = """
            <table id="ContentPlaceHolder1_DataList1" cellspacing="0" width="564" style="text-align: justify">
            <tr>
            <td>
            <table align="center">
             <tr><td><center><strong>
             <span id="ContentPlaceHolder1_DataList1_lblEmptyData">Não foi encontrado nenhum registro.</span>
             </strong></center></td></tr>
                   </table>""";

    private static String item(int i, String codigo, String titulo, String arquivo, String ementa) {
        return "<tr>\n<td>\n<div>\n<br />\n<a id=\"ContentPlaceHolder1_DataList1_hlnk0_" + i + "\" href=\"../Livros/detalhes.aspx?coddoc=" + codigo
                + "\" style=\"color: #0000FF; font-size: 14px\">" + titulo + "</a>\n<br />\n<span class=\"style12\">Download:</span>&nbsp;"
                + "<a id=\"ContentPlaceHolder1_DataList1_HyperLink2_" + i + "\" href=\"Files/" + arquivo + "\" style=\"color: #006600\">" + arquivo
                + "</a>\n<br />\n<span id=\"ContentPlaceHolder1_DataList1_ementadoc1_" + i + "\" style=\"text-align: justify;\">" + ementa
                + "</span>\n</span></span>\n<br />\n<span class=\"style11\">cód.</span>\n<span id=\"ContentPlaceHolder1_DataList1_coddocLabel1_" + i
                + "\" style=\"color: #CC0000; font-size: 11px; \">" + codigo + "</span>\n<br />\n</div>\n</td>\n</tr>";
    }

    private static String pagina(int ano, String total, String tabela) {
        return ANTES.formatted(ano, total) + tabela + DEPOIS;
    }

    @Test
    void leOsDecretosDaTabelaSemOsDePessoal() {
        List<Ato> atos = ExecutivoRo.decretos(TABELA, null);
        // Ficam de fora o decreto de pessoal, o registro sem número e a data que não existe. O repetido sai na normalização.
        assertEquals(List.of("ro-consulegis-45844", "ro-consulegis-45843", "ro-consulegis-43110"), atos.stream().map(Ato::idFonte).toList());
        Ato a = atos.getFirst();
        assertEquals("RO", a.ente());
        assertEquals("DEC", a.tipo());
        assertEquals("32329", a.numero());
        assertEquals("Decreto nº 32.329", a.nome());
        assertEquals("2026-11-26", a.data());
        // O número do processo e o valor não são CPF nem telefone: a ementa sai inteira.
        assertEquals(ABRE_CREDITO, a.ementa());
        assertEquals("2025-09-01", atos.get(2).data());
        assertEquals("Altera dispositivos do Decreto n° 28.343, de 18 de agosto de 2023.", atos.get(2).ementa());
        assertEquals(6, ExecutivoRo.itens(TABELA));
    }

    @Test
    void decretoDePessoalSaiPelaEmenta() {
        for (String ementa : List.of(
                "Cede Praça da Polícia Militar do Estado de Rondônia e dá outras providências.",
                "Prorroga cedências de Praças da Polícia Militar do Estado de Rondônia e dá outras providências.",
                "Prorrogação cedência de Praça do Corpo de Bombeiros Militar do Estado de Rondônia e dá outras providências.",
                "Reverte Oficial do Corpo de Bombeiros Militar do Estado de Rondônia e dá outras providências.",
                "Promove, agrega e transfere para o Quadro Especial dos Militares do Estado de Rondônia - QEPM/QEBM, Oficial da Polícia Militar.",
                "Promove à Classe Especial Delegado de Polícia, pertencente ao quadro da Polícia Civil do Estado de Rondônia.",
                "Nomeia candidata aprovada em Concurso Público da Secretaria de Estado da Saúde - Sesau.",
                "Nomeia membros para compor o Conselho Estadual dos Direitos da Mulher - CEDM.",
                "Exonera, a pedido, servidor do Quadro Permanente de Pessoal Civil do Estado de Rondônia.",
                "Dispensa ex-officio de convocação para o serviço ativo, Policial Militar do Corpo Voluntário de Militares do Estado.",
                "Convoca para o Serviço Ativo, integrantes do Corpo Voluntário de Militares do Estado da Reserva Remunerada.",
                "Cessa o afastamento temporário e reverte Oficial da Polícia Militar do Estado de Rondônia e dá outras providências.",
                "Transfere Oficial da Polícia Militar do Estado de Rondônia para a Reserva Remunerada.",
                "Homologa a Avaliação de Desempenho de Estágio Probatório de servidora ocupante de cargo da carreira de Gestão Governamental.",
                "Declara, a pedido, a vacância de cargo da Procuradoria-Geral do Estado - PGE.",
                "Dispõe sobre a inclusão, a título precário, de Cadete Policial Militar no Quadro Efetivo de Pessoal da Polícia Militar de Rondônia.",
                "Torna sem efeito nomeações previstas em dispositivos do Decreto n° 25.903, de 17 de março de 2021.",
                "Nega Provimento ao recurso apresentado por Praça da Polícia Militar do Estado de Rondônia, e dá outras providências.")) {
            assertTrue(ExecutivoRo.pessoal(ementa), ementa);
        }
        for (String ementa : List.of(
                ABRE_CREDITO,
                "Altera dispositivo do Decreto n° 27.036, de 8 de abril de 2022.",
                "Transfere para o dia 3 de novembro de 2022 o ponto facultativo de 28 de outubro, alusivo ao Dia do Servidor Público.",
                "Transfere, mediante doação, nos termos da Lei n° 5.170, de 3 de dezembro de 2021, o imóvel pertencente ao estado.",
                "Reduz em um terço o interstício para a promoção dos Oficiais e Praças Militares da Polícia Militar do Estado de Rondônia.",
                "Regulamenta o processo da avaliação especial de desempenho aplicado aos servidores públicos em estágio probatório.",
                "Convoca a 10ª Conferência Estadual de Saúde.",
                "Prorroga o prazo de validade do concurso público da Polícia Civil do Estado de Rondônia.",
                "Designa o Secretário de Estado de Saúde para atuar como Ordenador de Despesas do Fundo Estadual.",
                "Exclui do Cadastro Nacional da Pessoa Jurídica - CNPJ Órgãos Públicos do Poder Executivo Estadual.",
                "Institui e nomeia membros para compor a Comissão de Acompanhamento dos Índices Constitucionais.",
                "Declara luto oficial em todo o estado de Rondônia.",
                "Homologa Resultado Final do Concurso Público da Polícia Militar do Estado de Rondônia.",
                "Cria e ativa Batalhão na Polícia Militar do Estado de Rondônia.")) {
            assertFalse(ExecutivoRo.pessoal(ementa), ementa);
        }
    }

    @Test
    void recorteGuardaSoATabelaEConfereOTotal(@TempDir Path tmp) throws Exception {
        Path baixado = tmp.resolve("baixado.html");
        Path destino = tmp.resolve("decretos/2026.html.gz");
        Files.writeString(baixado, pagina(2026, "6 resultado(s) encontrado(s)</BR>", TABELA));
        ExecutivoRo.recortar(2026, baixado, destino);
        assertEquals(TABELA, Texto.lerArquivo(destino));

        // Menos decretos que o total anunciado: a página veio cortada, e a cópia fica.
        Files.writeString(baixado, pagina(2026, "7 resultado(s) encontrado(s)</BR>", TABELA));
        assertTrue(assertThrows(IOException.class, () -> ExecutivoRo.recortar(2026, baixado, destino)).getMessage().contains("incompleta: 6 de 7"));
        // A lista de outro ano e a página sem a lista.
        Files.writeString(baixado, pagina(2025, "6 resultado(s) encontrado(s)</BR>", TABELA));
        assertTrue(assertThrows(IOException.class, () -> ExecutivoRo.recortar(2026, baixado, destino)).getMessage().contains("ausente"));
        // A recusa do portal vem com status 200: é uma página sem a lista.
        Files.writeString(baixado, "<html><head><title>Request Rejected</title></head><body>The requested URL was rejected.</body></html>");
        assertTrue(assertThrows(IOException.class, () -> ExecutivoRo.recortar(2026, baixado, destino)).getMessage().contains("\"Request Rejected\""));
        // A lista vazia não troca a cópia que tem decretos.
        Files.writeString(baixado, pagina(2026, "", VAZIA));
        assertTrue(assertThrows(IOException.class, () -> ExecutivoRo.recortar(2026, baixado, destino)).getMessage().contains("vazia"));
        assertEquals(TABELA, Texto.lerArquivo(destino));

        // No ano que começa, a lista vazia vale.
        Path novo = tmp.resolve("decretos/2027.html.gz");
        Files.writeString(baixado, pagina(2027, "", VAZIA));
        ExecutivoRo.recortar(2027, baixado, novo);
        assertEquals(0, ExecutivoRo.itens(Texto.lerArquivo(novo)));
        ExecutivoRo.recortar(2027, baixado, novo);
    }

    @Test
    void coletaPedeUmaListaPorAnoEOAnoFechadoVemDoCache(@TempDir Path tmp) throws Exception {
        List<String> pedidos = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", troca -> {
            String consulta = troca.getRequestURI().getQuery();
            pedidos.add(troca.getRequestURI().getPath() + "?" + consulta);
            int ano = Integer.parseInt(consulta.substring("ano=".length()));
            String pagina = ano == 2026 ? pagina(ano, "6 resultado(s) encontrado(s)</BR>", TABELA) : pagina(ano, "", VAZIA);
            // O portal compacta a resposta quando o cliente aceita, e o ETL aceita.
            ByteArrayOutputStream compactado = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(compactado)) {
                gzip.write(pagina.getBytes(StandardCharsets.UTF_8));
            }
            byte[] corpo = compactado.toByteArray();
            troca.getResponseHeaders().add("Content-Encoding", "gzip");
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            String site = "http://localhost:" + servidor.getAddress().getPort() + "/cotel/Livros/";
            Http http = new Http("teste/0", 1);
            http.respeitar("localhost", Duration.ofMillis(1));
            Contexto ctx = new Contexto(tmp, tmp.resolve("data"), http, null, Instant.parse("2026-12-10T06:30:00Z"), null);
            ExecutivoRo.coletar(ctx, new Coleta(ctx, "executivoro", null), site);
            assertEquals(List.of("/cotel/Livros/listdecnum.aspx?ano=2022", "/cotel/Livros/listdecnum.aspx?ano=2023",
                    "/cotel/Livros/listdecnum.aspx?ano=2024", "/cotel/Livros/listdecnum.aspx?ano=2025",
                    "/cotel/Livros/listdecnum.aspx?ano=2026"), pedidos);
            assertEquals(TABELA, Texto.lerArquivo(tmp.resolve("data/raw/executivoro/decretos/2026.html.gz")));

            // Na coleta seguinte, só o ano aberto é pedido de novo.
            Coleta segunda = new Coleta(ctx, "executivoro", null);
            ExecutivoRo.coletar(ctx, segunda, site);
            assertEquals(6, pedidos.size());
            assertEquals("/cotel/Livros/listdecnum.aspx?ano=2026", pedidos.getLast());
            assertEquals(List.of(), segunda.reservasUsadas());

            new ExecutivoRo().normalize(ctx);
            JsonNode atos = Json.ler(tmp.resolve("data/normalizado/executivoro/atos.json"));
            // O decreto cadastrado duas vezes entra uma vez, com o menor código, e o link leva à página dele no Consulegis.
            assertEquals(2, atos.size());
            assertEquals("ro-consulegis-45843", atos.get(0).get("id_fonte").stringValue());
            assertEquals("https://ditel.casacivil.ro.gov.br/cotel/Livros/detalhes.aspx?coddoc=45843", atos.get(0).get("url_origem").stringValue());
            assertEquals("ro-consulegis-43110", atos.get(1).get("id_fonte").stringValue());
        } finally {
            servidor.stop(0);
        }
    }
}
