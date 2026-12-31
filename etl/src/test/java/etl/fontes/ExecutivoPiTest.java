package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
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

/**
 * Decretos do Executivo do Piauí (ADR-0127). Fixture no formato do LEGIBUS de 2026-12-10. As ementas gerais são as da
 * fonte. As de pessoal trazem a fórmula da fonte com nome, matrícula e processo sintéticos.
 */
class ExecutivoPiTest {

    private static final String PASTA = "27232893-1202-421c-91df-411efeea5dc3";
    private static final String CREDITO = "Abre Crédito Suplementar no valor global de R$ 47.813.006,55 em favor dos órgãos que especifica.";
    private static final String CONFERENCIA = "Convoca a 4ª Conferência Estadual de Juventude.";
    private static final String CARGO = "Remaneja e renomeia o cargo em comissão que especifica.";
    private static final String PROGRESSAO = "Autoriza a progressão da servidora Fulana de Tal, ocupante do cargo efetivo de Professora, "
            + "do quadro de pessoal da Secretaria da Educação.";
    private static final String RESERVA = "Convoca o 3º SGT PM RR Fulano de Tal, policial militar da reserva remunerada, ao serviço ativo "
            + "da Polícia Militar do Piauí.";

    private static String no(int i) {
        return String.format("%08x-0000-4000-8000-%012x", i, i);
    }

    /** Uma linha da tabela de resultados: o nome do arquivo, a ementa na descrição e os dois links. */
    private static String linha(String arquivo, String no, String descricao) {
        return "<tr>\n <td class=\"border p-2 text-[11px]\">\n " + arquivo + " </td>\n <td class=\"border p-2\">\n"
                + " <div class=\"node-details\" data-node-id=\"" + no + "\" data-title=\"\" data-description=\"" + descricao + "\">\n"
                + " <div class=\"node-title text-[13px] uppercase\"></div>\n <div class=\"node-description text-[12px]\"></div>\n </div>\n </td>\n"
                + " <td class=\"border p-2 alfresco-actions-cell\">\n"
                + " <a href=\"https://www.pge.pi.gov.br?alfresco_download=" + no + "\" class=\"block text-blue-500\" title=\"Download\">baixar</a>\n"
                + " <a href=\"https://www.pge.pi.gov.br?alfresco_view=" + no + "\" class=\"block text-blue-500\" title=\"Visualizar\">ver</a>\n </td>\n </tr>\n";
    }

    private static String resposta(int total, String linhas) {
        return "<h4 class=\"text-2xl font-bold mb-2\">Resultados da Busca (Total de " + total + ")</h4>\n<div class=\"results-table overflow-x-auto\">\n"
                + "<table class=\"min-w-full border-collapse table-auto\">\n <thead>\n <tr>\n <th class=\"border p-2\">Arquivo</th>\n"
                + " <th class=\"border p-2\">Título e Descrição</th>\n <th class=\"border p-2\">Ações</th>\n </tr>\n </thead>\n <tbody>\n" + linhas
                + " </tbody>\n</table>\n</div>";
    }

    private static final String VAZIA = "<h4 class=\"text-2xl font-bold mb-2\">Resultados da Busca (Total de 0)</h4>\n <p>Nenhum resultado encontrado...</p>";
    /** O aviso da consulta para o token que não vale, com status 200. */
    private static final String RECUSA = "<div class=\"mb-4 rounded border border-red-300 bg-red-50 p-4 text-red-700\" role=\"alert\">\n"
            + " <p class=\"font-semibold\">A checagem de segurança falhou. Por favor, atualize a página e tente novamente.</p>\n </div>";

    private static final String LINHAS = linha("024869 - Decreto 24.869, DE 02 DE DEZEMBRI DE 2026.pdf", no(1), CREDITO)
            + linha("024400 - Decreto 24.400, DE 03 DE MARÇO DE 2026.pdf", no(2), CONFERENCIA)
            + linha("024500 - Decreto 24.500, DE 04 DE MAIO DE 2026.pdf", no(3), PROGRESSAO)
            + linha("024600 - Decreto 24.600, DE 05 DE JUNHO DE 2026.pdf", no(4), RESERVA)
            // Nome do arquivo que o leitor não reconhece: o mês com erro de digitação.
            + linha("024700 - Decreto 24.700, DE 19 DE MIO DE 2026.pdf", no(5), CARGO);

    /** A página pública, com o formulário da pesquisa e o token. */
    private static String pagina(String token) {
        return "<html><head><title>Legislação Do Estado Do Piauí</title></head><body>\n"
                + "<form id=\"alfresco-search-form\" method=\"get\" action=\"https://www.pge.pi.gov.br/legislacao/\">"
                + "<input type=\"hidden\" name=\"page_id\" value=\"3278\"><input type=\"hidden\" name=\"site\" value=\"segov\">"
                + "<select name=\"folder\" id=\"folder\"><option value=\"\">Todas as Pastas</option>"
                + "<option value=\"" + PASTA + "\">Decretos (Diários Oficiais)</option></select>"
                + "<input type=\"text\" name=\"search_term\" id=\"search_term\" value=\"\">"
                + "<input type=\"hidden\" name=\"_alfresco_search_nonce\" value=\"" + token + "\"><input type=\"hidden\" name=\"submitted\" value=\"1\">"
                + "<button type=\"submit\">Buscar</button></form>\n</body></html>";
    }

    private static final String SEM_FORMULARIO = "<html><head><title>Manutenção</title></head><body></body></html>";

    @Test
    void leODecretoDaLinha() {
        Ato a = ExecutivoPi.decreto(linha("024869 - Decreto 24.869, DE 02 DE DEZEMBRI DE 2026.pdf", "0224B02E-822F-4711-A4B0-2E822F771108",
                "Altera o Decreto que &quot;institui o Programa&quot; &amp; d&aacute; outras provid&ecirc;ncias."), null);
        assertEquals("PI", a.ente());
        assertEquals("pi-legibus-0224b02e-822f-4711-a4b0-2e822f771108", a.idFonte());
        assertEquals("DEC", a.tipo());
        assertEquals("24869", a.numero());
        assertEquals("Decreto nº 24.869", a.nome());
        // O mês vale pelas três primeiras letras.
        assertEquals("2026-12-02", a.data());
        assertEquals("Altera o Decreto que \"institui o Programa\" & dá outras providências.", a.ementa());
        // A ementa passa pela remoção de CPF, telefone e e-mail.
        assertEquals("Institui o canal de denúncias da Ouvidoria-Geral do Estado.", ExecutivoPi.decreto(linha("024869 - Decreto 24.869, DE 02 DE "
                + "DEZEMBRO DE 2026.pdf", no(1), "Institui o canal de denúncias ouvidoria@exemplo.invalid da Ouvidoria-Geral do Estado."), null).ementa());

        // O nome do arquivo é digitado: com "Nº", sem ponto, sem vírgula, com espaço no número e sem o ponto antes de "pdf".
        assertEquals("21656 2022-11-29", numeroEData("021656 - Decreto Nº 21.656, DE 29 DE NOVEMBRO DE 2022.pdf"));
        assertEquals("24294 2026-01-03", numeroEData("024294 - Decreto 24294, DE 03 DE JANEIRO DE 2026.pdf"));
        assertEquals("24303 2026-01-09", numeroEData("024303 - Decretos 24.303, DE 09 DE JANEIRO DE 2026.pdf"));
        assertEquals("22108 2023-05-29", numeroEData("022018 - Decreto 22.108 DE 29 DE MAIO DE 2023.pdf"));
        assertEquals("24006 2025-08-08", numeroEData("024006 - Decreto 24. 006, DE 08 DE AGOSTO DE 2025.pdf"));
        assertEquals("22336 2023-08-23", numeroEData("022336 - Decreto 22.336. DE 23 DE AGOSTO DE 2023pdf"));
        assertEquals("22202 2023-07-06", numeroEData("022202Decreto 22.202, DE 06 DE JULHO DE 2023.pdf"));

        // Ficam de fora o mês que não existe, o nome sem o mês, o dia sem "DE" antes e a data que não existe.
        assertNull(ExecutivoPi.decreto(linha("023800 - Decreto 23.800, DE 02 DE MIO DE 2025.pdf", no(1), CREDITO), null));
        assertNull(ExecutivoPi.decreto(linha("024244 - Decreto 24.244, DE 04 DE DE 2025.pdf", no(1), CREDITO), null));
        assertNull(ExecutivoPi.decreto(linha("022055 - Decreto 22.055 10 DE MAIO DE 2023.pdf", no(1), CREDITO), null));
        assertNull(ExecutivoPi.decreto(linha("024100 - Decreto 24.100, DE 31 DE FEVEREIRO DE 2026.pdf", no(1), CREDITO), null));
        // Sem o identificador do arquivo não há link.
        assertNull(ExecutivoPi.decreto(linha("024869 - Decreto 24.869, DE 02 DE DEZEMBRO DE 2026.pdf", "", CREDITO), null));
    }

    private static String numeroEData(String arquivo) {
        Ato a = ExecutivoPi.decreto(linha(arquivo, no(9), CREDITO), null);
        assertNotNull(a, arquivo);
        return a.numero() + " " + a.data();
    }

    @Test
    void decretoDePessoalFicaDeFora() {
        assertTrue(ExecutivoPi.entra(CREDITO));
        assertTrue(ExecutivoPi.entra(CONFERENCIA));
        assertTrue(ExecutivoPi.entra("Concede o diferimento e o crédito presumido do ICMS ao estabelecimento industrial da empresa Fábrica Modelo Ltda, "
                + "inscrito no CAGEP nº 19.000.000-0, para os produtos de sua fabricação especificados neste ato."));
        // "Renomeia" não é "nomeia", e a praça é a da cidade.
        assertTrue(ExecutivoPi.entra(CARGO));
        assertTrue(ExecutivoPi.entra("Declara de utilidade pública, para fins de desapropriação, imóvel localizado no município de Nazária-PI, "
                + "destinado à construção de praça pública, e dá outras providências."));
        // Regras sobre o pessoal, sem ninguém nomeado.
        assertTrue(ExecutivoPi.entra("Dispõe sobre a cessão de servidores da administração pública estadual para a Associação Reabilitar."));
        assertTrue(ExecutivoPi.entra("Regulamenta os procedimentos do processo administrativo de aposentadoria compulsória no âmbito do Poder "
                + "Executivo do Estado do Piauí."));
        assertTrue(ExecutivoPi.entra("Autoriza a realização de concurso público para provimento de 75 (setenta e cinco) vagas."));
        assertTrue(ExecutivoPi.entra("Torna obrigatório o uso de máscara em ambientes fechados em todo o Estado do Piauí."));
        // "Servidor" sem nome depois, a área "designada", a reserva remunerada numa enumeração e a matrícula do imóvel.
        assertTrue(ExecutivoPi.entra("Altera o Decreto nº 15.555, de 12 de março de 2014, que regulamenta a concessão de férias a servidor público "
                + "efetivo, a servidor comissionado e a militar do Estado."));
        assertTrue(ExecutivoPi.entra("Altera o Decreto que dispõe sobre os feriados e declara ponto facultativo nas datas que especifica, no ano de 2025, "
                + "nas repartições públicas do Estado do Piauí, para transferir o ponto facultativo do Dia do Servidor Público Estadual."));
        assertTrue(ExecutivoPi.entra("Dispõe sobre a Gestão das Consignações em folha de pagamento no âmbito do Sistema de Gestão de Pessoas do Poder "
                + "Executivo Estadual, institui o Cartão de Crédito e o Cartão de Benefício do Servidor, e dá outras providências"));
        assertTrue(ExecutivoPi.entra("Declara de utilidade pública, para fins de desapropriação, área adjacente ao Terminal Pesqueiro em Luís Correia - PI, "
                + "designada como \"Área Secundária\", destinada a otimizar a rota de cargas e os acessos ao Complexo Portuário."));
        assertTrue(ExecutivoPi.entra("Dispõe sobre a realização do Censo Previdenciário dos servidores civis ativos e aposentados, militares da ativa, da "
                + "reserva remunerada e reformados, pensionistas e respectivos dependentes previdenciários do Estado do Piauí."));
        assertTrue(ExecutivoPi.entra("Declara de utilidade pública, para fins de constituição de servidão administrativa em favor do Instituto de "
                + "Desenvolvimento do Piauí – IDEPI, área integrante do imóvel rural registrado sob a matrícula nº 14.699 da 1ª Serventia Extrajudicial."));
        // O luto oficial entra, como nos outros estados.
        assertTrue(ExecutivoPi.entra("Declara luto oficial por 3 (três) dias pelo falecimento de Fulano de Tal."));

        // Começo fora da lista.
        assertFalse(ExecutivoPi.entra("Progressão da servidora Fulana de Tal, do quadro de pessoal da Secretaria da Saúde."));
        assertFalse(ExecutivoPi.entra("Nomeia candidatos aprovados no concurso público regido pelo Edital nº 01/2024."));
        assertFalse(ExecutivoPi.entra("Cessa a convocação ao serviço ativo da Polícia Militar do Piauí dos policiais que especifica."));
        assertFalse(ExecutivoPi.entra("Admite na Ordem Estadual do Mérito Renascença do Piauí as personalidades que especifica."));
        // Começo da lista, com a fórmula do ato de pessoal ou com o nome de alguém.
        assertFalse(ExecutivoPi.entra(PROGRESSAO));
        assertFalse(ExecutivoPi.entra("Autoriza a progressão de servidores do quadro de pessoal da Secretaria da Fazenda, de acordo com a Lei "
                + "Complementar nº 71, de 26 de julho de 2006."));
        assertFalse(ExecutivoPi.entra(RESERVA));
        assertFalse(ExecutivoPi.entra("Altera o Decreto nº 22.194, de 04 de julho de 2023, que nomeia membros do Conselho que especifica."));
        assertFalse(ExecutivoPi.entra("Dispõe sobre a redistribuição de cargo público de Agente Técnico de Serviços ocupado pelo servidor Fulano de Tal, "
                + "matrícula nº 000000-0, do quadro de pessoal da Secretaria de Estado da Cultura."));
        assertFalse(ExecutivoPi.entra("Dispõe sobre a agregação de praça estável em razão de deserção, no âmbito da Polícia Militar do Piauí."));
        assertFalse(ExecutivoPi.entra("Autoriza o afastamento do Secretário de Estado da Saúde em virtude de missão oficial internacional e designa "
                + "seu substituto no período que especifica."));
        assertFalse(ExecutivoPi.entra("Autoriza o afastamento da Secretária de Estado da Cultura em virtude de missão oficial internacional, no "
                + "período de 4 a 11 de abril."));
        assertFalse(ExecutivoPi.entra("Torna sem efeito as nomeações de candidatos que não tomaram posse dentro do prazo legal."));
        // O nome depois de "servidor", na caixa da fonte, e a matrícula com dígito verificador.
        assertFalse(ExecutivoPi.entra("Autoriza a cessão da servidora Fulana de Tal ao Tribunal de Justiça do Estado do Piauí."));
        assertFalse(ExecutivoPi.entra("AUTORIZA A CESSÃO DO SERVIDOR PÚBLICO ESTADUAL FULANO DE TAL."));
        assertFalse(ExecutivoPi.entra("Altera o Decreto nº 24.000, de 2 de janeiro de 2026, relativo a Fulano de Tal, matrícula nº 000000-0."));
        assertFalse(ExecutivoPi.entra("Institui o Comitê Gestor do Programa e designa seus componentes para o período de 2023/2026."));
        assertFalse(ExecutivoPi.entra("Altera o Decreto nº 24.459, de 14 de abril de 2026, para dar cumprimento, sub judice, à decisão judicial "
                + "proferida no cumprimento de sentença nº 0000000-00.2024.8.18.0000."));
        // "Convoca" e "Concede" só entram com o objeto que não é pessoa.
        assertFalse(ExecutivoPi.entra("Convoca Fulano de Tal e Beltrano de Tal para o Curso de Formação."));
        assertFalse(ExecutivoPi.entra("Concede a Medalha do Mérito da Segurança Pública às personalidades que especifica."));
        // Sem ementa não dá para saber.
        assertFalse(ExecutivoPi.entra(null));
        assertFalse(ExecutivoPi.entra(" "));
    }

    private static Ato ato(int numero, String data) {
        return new Ato("PI", "pi-legibus-" + numero + "-" + data, "DEC", String.valueOf(numero), data, "Decreto nº " + numero, "Abre crédito.", null);
    }

    @Test
    void registroForaDaOrdemDaSerieFicaDeFora() {
        List<Ato> atos = new ArrayList<>();
        // Vinte decretos, um a cada dois dias, de 2 de janeiro a 9 de fevereiro de 2026.
        LocalDate inicio = LocalDate.of(2026, 1, 2);
        for (int i = 0; i < 20; i++) {
            atos.add(ato(24300 + i, inicio.plusDays(2L * i).toString()));
        }
        // A base tem dois decretos de 2021 com o ano digitado como 2023: o número é menor que os de todo o ano.
        atos.add(ato(20396, "2026-12-23"));
        // O número digitado errado: a data é de meses depois da dos vizinhos.
        atos.add(ato(24305, "2026-07-04"));
        // O mês digitado errado: 31 dias antes dos vizinhos.
        atos.add(ato(24315, inicio.plusDays(30).minusDays(31).toString()));
        // Dez dias depois dos vizinhos: fica.
        atos.add(ato(24310, inicio.plusDays(20).plusDays(10).toString()));
        List<Ato> certos = ExecutivoPi.naOrdemDaSerie(atos);
        assertEquals(21, certos.size());
        assertFalse(certos.stream().anyMatch(a -> a.numero().equals("20396")));
        assertEquals(1, certos.stream().filter(a -> a.numero().equals("24305")).count());
        assertEquals(1, certos.stream().filter(a -> a.numero().equals("24315")).count());
        assertEquals(2, certos.stream().filter(a -> a.numero().equals("24310")).count());
        // O primeiro e o último da série ficam.
        assertTrue(certos.stream().anyMatch(a -> a.numero().equals("24300")));
        assertTrue(certos.stream().anyMatch(a -> a.numero().equals("24319")));

        // Com poucos vizinhos não há referência, e nada sai.
        assertEquals(3, ExecutivoPi.naOrdemDaSerie(List.of(ato(24300, "2026-01-02"), ato(20396, "2026-12-23"), ato(24301, "2026-01-04"))).size());
    }

    @Test
    void recorteGuardaSoOQueEntraEConfereALista(@TempDir Path tmp) throws Exception {
        Path destino = tmp.resolve("decretos/2026-1.html.gz");
        ExecutivoPi.recortar(2026, 1, -1, resposta(5, LINHAS), destino);
        String guardado = Texto.lerArquivo(destino);
        assertEquals(5, ExecutivoPi.anunciados(guardado));
        // Entram o crédito, a conferência e o cargo em comissão. O nome de quem o ato de pessoal movimenta não vai para o cache.
        assertEquals(3, ExecutivoPi.linhas(guardado).size());
        assertFalse(guardado.contains("Fulan"));
        assertTrue(guardado.contains(CONFERENCIA));

        // Menos linhas que o total anunciado: a resposta veio cortada, e a cópia fica.
        IOException cortada = assertThrows(IOException.class, () -> ExecutivoPi.recortar(2026, 1, -1, resposta(6, LINHAS), destino));
        assertTrue(cortada.getMessage().contains("incompleta: a página 1 tem 5 de 6"), cortada.getMessage());
        // O aviso da consulta para o token que não vale.
        IOException recusa = assertThrows(IOException.class, () -> ExecutivoPi.recortar(2026, 1, -1, RECUSA, destino));
        assertTrue(recusa.getMessage().contains("ausente; a resposta veio como \"A checagem de segurança falhou."), recusa.getMessage());
        // A lista de outro ano.
        IOException outroAno = assertThrows(IOException.class, () -> ExecutivoPi.recortar(2025, 1, -1, resposta(5, LINHAS), destino));
        assertTrue(outroAno.getMessage().contains("com decreto de outro ano: o nº 24869, de 2026-12-02"), outroAno.getMessage());
        // A segunda página com outro total: a base mudou no meio da coleta.
        IOException mudou = assertThrows(IOException.class, () -> ExecutivoPi.recortar(2026, 2, 304, resposta(305, LINHAS), destino));
        assertTrue(mudou.getMessage().contains("mudou durante a coleta: 304 na página 1 e 305 na página 2"), mudou.getMessage());
        // A lista vazia não troca a cópia que tem decretos.
        IOException vazia = assertThrows(IOException.class, () -> ExecutivoPi.recortar(2026, 1, -1, VAZIA, destino));
        assertTrue(vazia.getMessage().contains("vazia"), vazia.getMessage());
        assertEquals(guardado, Texto.lerArquivo(destino));

        // A segunda página traz o resto do total.
        Path segunda = tmp.resolve("decretos/2026-2.html.gz");
        ExecutivoPi.recortar(2026, 2, 305, resposta(305, LINHAS), segunda);
        assertEquals(3, ExecutivoPi.linhas(Texto.lerArquivo(segunda)).size());
        // No ano que começa, a lista vazia vale.
        Path novo = tmp.resolve("decretos/2027-1.html.gz");
        ExecutivoPi.recortar(2027, 1, -1, VAZIA, novo);
        assertEquals(0, ExecutivoPi.anunciados(Texto.lerArquivo(novo)));
        ExecutivoPi.recortar(2027, 1, -1, VAZIA, novo);
    }

    @Test
    void tokenVemDoFormularioDaPagina() {
        assertEquals("2932b05bde", ExecutivoPi.token(pagina("2932b05bde")));
        assertNull(ExecutivoPi.token(SEM_FORMULARIO));
        // O formulário sem a pasta dos decretos, ou com um token que não é só de letras e números, não serve.
        assertNull(ExecutivoPi.token(pagina("2932b05bde").replace(PASTA, "outra-pasta")));
        assertNull(ExecutivoPi.token(pagina("29&x=1")));
    }

    private static Map<String, String> consulta(HttpExchange troca) {
        Map<String, String> campos = new HashMap<>();
        for (String par : troca.getRequestURI().getRawQuery().split("&")) {
            int igual = par.indexOf('=');
            campos.put(URLDecoder.decode(par.substring(0, igual), StandardCharsets.UTF_8), URLDecoder.decode(par.substring(igual + 1), StandardCharsets.UTF_8));
        }
        return campos;
    }

    private static void responder(HttpExchange troca, int status, String corpo) throws IOException {
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
        troca.sendResponseHeaders(status, bytes.length);
        troca.getResponseBody().write(bytes);
        troca.close();
    }

    private static Contexto contexto(Path tmp) {
        Http http = new Http("teste/0", 1);
        http.respeitar("localhost", Duration.ofMillis(1));
        return new Contexto(tmp, tmp.resolve("data"), http, null, Instant.parse("2026-12-10T06:30:00Z"), null);
    }

    @Test
    void coletaPesquisaPaginaAPaginaComOTokenDaPagina(@TempDir Path tmp) throws Exception {
        // 303 registros de 2026, em duas páginas: a conferência, dois de pessoal, 298 créditos, o cargo e a repetição dele.
        StringBuilder primeira = new StringBuilder(linha("024300 - Decreto 24.300, DE 02 DE JANEIRO DE 2026.pdf", no(0), CONFERENCIA)
                + linha("024301 - Decreto 24.301, DE 02 DE JANEIRO DE 2026.pdf", no(1), PROGRESSAO));
        for (int i = 2; i < 300; i++) {
            primeira.append(linha(String.format("0%d - Decreto %d, DE 05 DE JANEIRO DE 2026.pdf", 24300 + i, 24300 + i), no(i), CREDITO));
        }
        // O decreto 24.600 está cadastrado duas vezes, com o mesmo número e a mesma data: entra o de menor identificador.
        String segunda = linha("024600 - Decreto 24.600, DE 06 DE JANEIRO DE 2026.pdf", no(302), CARGO)
                + linha("024600 - Decreto 24.600, DE 06 DE JANEIRO DE 2026.pdf", no(300), CARGO)
                + linha("024601 - Decreto 24.601, DE 06 DE JANEIRO DE 2026.pdf", no(301), RESERVA);
        List<String> pedidos = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/legislacao/", troca -> {
            pedidos.add("página");
            responder(troca, 200, pagina("token" + pedidos.size()));
        });
        servidor.createContext("/wp-admin/admin-ajax.php", troca -> {
            Map<String, String> campos = consulta(troca);
            String ano = campos.get("search_term").replace("DE ", "").replace(".pdf", "");
            // O token é o da última abertura da página, e a consulta é a do formulário.
            boolean certa = "alfresco_search_results".equals(campos.get("action")) && PASTA.equals(campos.get("folder"))
                    && "pdf".equals(campos.get("file_type")) && "300".equals(campos.get("page_size")) && "1".equals(campos.get("submitted"))
                    && ("token" + (pedidos.lastIndexOf("página") + 1)).equals(campos.get("_alfresco_search_nonce"));
            pedidos.add(ano + " p" + campos.get("page") + (certa ? "" : " fora do formulário"));
            String corpo = !certa ? RECUSA : !"2026".equals(ano) ? VAZIA
                    : "1".equals(campos.get("page")) ? resposta(303, primeira.toString()) : resposta(303, segunda);
            responder(troca, 200, corpo);
        });
        servidor.start();
        try {
            String base = "http://localhost:" + servidor.getAddress().getPort();
            Contexto ctx = contexto(tmp);
            Coleta primeiraColeta = new Coleta(ctx, "executivopi", null);
            ExecutivoPi.coletar(ctx, primeiraColeta, base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            // Uma abertura da página, uma pesquisa por ano e, em 2026, as duas páginas.
            assertEquals(List.of("página", "2022 p1", "2023 p1", "2024 p1", "2025 p1", "2026 p1", "2026 p2"), pedidos);
            assertEquals(List.of(), primeiraColeta.reservasUsadas());
            // O token não fica no cache: o endereço da cópia é o da consulta sem ele.
            String meta = Files.readString(tmp.resolve("data/raw/executivopi/decretos/2026-2.html.gz.meta.json"));
            assertTrue(meta.contains("page=2&search_term=DE+2026.pdf&page_size=300\""), meta);
            assertFalse(meta.contains("nonce"), meta);
            assertFalse(Texto.lerArquivo(tmp.resolve("data/raw/executivopi/decretos/2026-1.html.gz")).contains("Fulan"));

            // Na coleta seguinte, só o ano aberto é pesquisado de novo, com o token novo.
            Coleta segundaColeta = new Coleta(ctx, "executivopi", null);
            ExecutivoPi.coletar(ctx, segundaColeta, base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            assertEquals(List.of("página", "2026 p1", "2026 p2"), pedidos.subList(7, pedidos.size()));
            assertEquals(List.of(), segundaColeta.reservasUsadas());

            new ExecutivoPi().normalize(ctx);
            JsonNode atos = Json.ler(tmp.resolve("data/normalizado/executivopi/atos.json"));
            // Os dois decretos de pessoal não entram, e o repetido entra uma vez.
            assertEquals(300, atos.size());
            assertEquals("pi-legibus-" + no(300), atos.get(0).get("id_fonte").stringValue());
            assertEquals("2026-01-06", atos.get(0).get("data").stringValue());
            // O link abre o decreto no Diário Oficial.
            assertEquals("https://www.pge.pi.gov.br/?alfresco_view=" + no(300), atos.get(0).get("url_origem").stringValue());
            assertEquals(CARGO, atos.get(0).get("ementa").stringValue());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void tokenRecusadoEncerraAsPesquisas(@TempDir Path tmp) throws Exception {
        List<String> pedidos = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/legislacao/", troca -> {
            pedidos.add("página");
            responder(troca, 200, pagina("token1"));
        });
        servidor.createContext("/wp-admin/admin-ajax.php", troca -> {
            pedidos.add("pesquisa");
            responder(troca, 200, RECUSA);
        });
        servidor.start();
        try {
            String base = "http://localhost:" + servidor.getAddress().getPort();
            Contexto ctx = contexto(tmp);
            Coleta coleta = new Coleta(ctx, "executivopi", null);
            ExecutivoPi.coletar(ctx, coleta, base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            // A consulta recusou o token: a coleta não abre a página de novo nem pesquisa os outros anos.
            assertEquals(List.of("página", "pesquisa"), pedidos);
            assertEquals(1, coleta.reservasUsadas().size());
            assertTrue(coleta.reservasUsadas().getFirst().contains("lista de decretos de 2022 ausente; a resposta veio como \"A checagem de segurança falhou."),
                    coleta.reservasUsadas().getFirst());
            assertFalse(Files.exists(tmp.resolve("data/raw/executivopi/decretos/2022-1.html.gz")));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void semOTokenAColetaNaoPesquisa(@TempDir Path tmp) throws Exception {
        List<String> pedidos = new ArrayList<>();
        boolean[] manutencao = new boolean[1];
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/legislacao/", troca -> {
            pedidos.add("página");
            responder(troca, 200, manutencao[0] ? SEM_FORMULARIO : pagina("token1"));
        });
        servidor.createContext("/wp-admin/admin-ajax.php", troca -> {
            Map<String, String> campos = consulta(troca);
            pedidos.add("pesquisa");
            responder(troca, 200, "DE 2026.pdf".equals(campos.get("search_term")) ? resposta(5, LINHAS) : VAZIA);
        });
        servidor.start();
        try {
            String base = "http://localhost:" + servidor.getAddress().getPort();
            Contexto ctx = contexto(tmp);
            ExecutivoPi.coletar(ctx, new Coleta(ctx, "executivopi", null), base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            assertEquals(6, pedidos.size());

            // A página vem sem o formulário: uma abertura, nenhuma pesquisa. Só o ano aberto fica sem atualização, com o motivo.
            manutencao[0] = true;
            Coleta coleta = new Coleta(ctx, "executivopi", null);
            ExecutivoPi.coletar(ctx, coleta, base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            assertEquals(List.of("página"), pedidos.subList(6, pedidos.size()));
            assertEquals(1, coleta.reservasUsadas().size());
            assertTrue(coleta.reservasUsadas().getFirst().startsWith("decretos: 1 arquivo(s) sem atualização"), coleta.reservasUsadas().getFirst());
            assertTrue(coleta.reservasUsadas().getFirst().contains("sem o token da pesquisa: a página veio como \"Manutenção\""),
                    coleta.reservasUsadas().getFirst());
            assertEquals(5, ExecutivoPi.anunciados(Texto.lerArquivo(tmp.resolve("data/raw/executivopi/decretos/2026-1.html.gz"))));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void decretoComDataFuturaFicaDeFora(@TempDir Path tmp) throws Exception {
        // O nome do arquivo traz uma data depois da coleta: o mês ou o dia digitado errado.
        String lista = linha("024300 - Decreto 24.300, DE 02 DE JANEIRO DE 2026.pdf", no(1), CREDITO)
                + linha("024301 - Decreto 24.301, DE 28 DE DEZEMBRO DE 2026.pdf", no(2), CREDITO)
                + linha("024302 - Decreto 24.302, DE 05 DE JANEIRO DE 2026.pdf", no(3), CONFERENCIA);
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/legislacao/", troca -> responder(troca, 200, pagina("token1")));
        servidor.createContext("/wp-admin/admin-ajax.php",
                troca -> responder(troca, 200, "DE 2026.pdf".equals(consulta(troca).get("search_term")) ? resposta(3, lista) : VAZIA));
        servidor.start();
        try {
            String base = "http://localhost:" + servidor.getAddress().getPort();
            Contexto ctx = contexto(tmp);
            ExecutivoPi.coletar(ctx, new Coleta(ctx, "executivopi", null), base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            new ExecutivoPi().normalize(ctx);
            JsonNode atos = Json.ler(tmp.resolve("data/normalizado/executivopi/atos.json"));
            assertEquals(2, atos.size());
            assertEquals("24302", atos.get(0).get("numero").stringValue());
            assertEquals("24300", atos.get(1).get("numero").stringValue());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void falhaDaConsultaNaoLevaOTokenAoCursor(@TempDir Path tmp) throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/legislacao/", troca -> responder(troca, 200, pagina("segredo123")));
        servidor.createContext("/wp-admin/admin-ajax.php", troca -> responder(troca, 404, "não encontrado"));
        servidor.start();
        try {
            String base = "http://localhost:" + servidor.getAddress().getPort();
            Contexto ctx = contexto(tmp);
            Coleta coleta = new Coleta(ctx, "executivopi", null);
            ExecutivoPi.coletar(ctx, coleta, base + "/legislacao/", base + "/wp-admin/admin-ajax.php");
            // O motivo da falha vai para o cursor, que é publicado, com o endereço da consulta sem o token.
            String motivo = String.join(" ", coleta.reservasUsadas());
            assertTrue(motivo.contains("HTTP 404 em " + base + "/wp-admin/admin-ajax.php?action=alfresco_search_results"), motivo);
            assertTrue(motivo.contains("page_size=300"), motivo);
            assertFalse(motivo.contains("segredo123"), motivo);
            assertFalse(motivo.contains("nonce"), motivo);
        } finally {
            servidor.stop(0);
        }
    }
}
