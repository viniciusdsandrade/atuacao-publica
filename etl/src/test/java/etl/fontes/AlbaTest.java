package etl.fontes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;

import etl.Coleta;
import etl.Contexto;
import etl.Json;
import etl.Ligacao;
import etl.Registros.OrgaoOuFrente;
import etl.Registros.Prov;

class AlbaTest {

    @Test
    void listaDaVerbaDaLancamentoComCompetenciaNotaEDetalhe() {
        // Trecho no formato da lista de verbas indenizatórias de 2025, com nome de exemplo.
        String html = """
                <table class="tabela-cab table table-bordered divider table-striped"><thead><tr><th>N° PROCESSO</th></tr></thead><tbody>
                <tr class="table-itens cinza">
                 <div>
                <td width="150" style="text-align: center;">220255</td>
                <td style="text-align: center;">3172</td>
                <td style="text-align: center;">11/2025</td>
                <td width="150">Deputada Exemplo</td>
                <td>Loca&ccedil;&atilde;o de ve&iacute;culo terrestre</td>
                <td width="150">R$ 4.500,00</td>
                <td width="150"><a href="/transparencia/verbas-idenizatorias/98460/"><button class="btn">DETALHES</button></a></td>
                </tr>
                </tbody></table>
                <a href="?ano=2025&amp;categoria=&amp;page=2&amp;size=20">2</a><a href="?ano=2025&amp;categoria=&amp;page=219&amp;size=20">219</a>
                """;

        var lancamentos = Alba.lancamentosDaPagina(html);

        assertEquals(1, lancamentos.size());
        var l = lancamentos.getFirst();
        assertEquals("98460", l.id());
        assertEquals("3172", l.nota());
        assertEquals(11, l.mes());
        assertEquals(2025, l.ano());
        assertEquals("Locação de veículo terrestre", l.categoria());
        assertEquals(new java.math.BigDecimal("4500.00"), l.valor());
        assertEquals(Alba.chaveDoNome("Deputada Exemplo"), Alba.chaveDoNome(l.deputado()));
        assertEquals(219, Alba.paginasDasVerbas(html));
    }

    @Test
    void proposicaoLigaPeloNomeCivilEDeixaForaAutoriaDeOrgao() {
        // Itens no formato da API do NoPaper, com nomes de exemplo.
        JsonNode resposta = Json.FONTE.readTree("""
                {"total": 3, "Data": [
                 {"id": 1, "ano": "2025", "sigla": "PL", "tipo": "PROJETO DE LEI", "numero": "26140", "data": "29/12/2025 09:50:12",
                  "assunto": "Dispõe sobre   recarga de veículos.", "situacao": "TRAMITANDO",
                  "AutorRequerenteDados": {"nomeRazao": "MARIA EXEMPLO DE SOUZA", "setor": "GAB DEP MARIA EXEMPLO"}, "CoAutores": null},
                 {"id": 2, "ano": "2025", "sigla": "MSG", "tipo": "MENSAGEM", "numero": "10", "data": "28/12/2025 10:00:00",
                  "AutorRequerenteDados": {"nomeRazao": "PODER EXECUTIVO", "setor": null}, "CoAutores": null},
                 {"id": 3, "ano": "2025", "sigla": "IND", "tipo": "INDICAÇÃO", "numero": "5", "data": "27/12/2025 10:00:00",
                  "AutorRequerenteDados": {"nomeRazao": "JOSE TESTE", "setor": "GAB DEP ZE TESTE"}, "CoAutores": null}]}
                """);
        Prov prov = new Prov(Alba.FONTE_PROPOSICOES, Alba.urlDaPagina(2025, 1, 20), Instant.parse("2026-11-10T12:00:00Z"));
        Map<String, Integer> semPerfil = new HashMap<>();

        var porId = Alba.proposicoesDaPagina(resposta, Map.of(Alba.chaveDoNome("Maria Exemplo de Souza"), "100"), prov, semPerfil,
                new Ligacao(Alba.FONTE_PROPOSICOES, "proposicoes"));

        assertEquals(Set.of("100"), porId.keySet());
        var p = porId.get("100").getFirst();
        assertEquals("PL 26140/2025", p.identificacao());
        assertEquals("Dispõe sobre recarga de veículos.", p.ementa());
        assertEquals("2025-12-29", p.dataApresentacao());
        assertTrue(p.proponente());
        // Gabinete de deputado sem perfil aparece na saída do normalize; órgão, não.
        assertEquals(Map.of("GAB DEP ZE TESTE", 1), semPerfil);
        // A fonte marca o cadastro inativo no fim do nome; a pessoa é a mesma.
        assertEquals("MARIA EXEMPLO DE SOUZA", Alba.semSituacao("MARIA EXEMPLO DE SOUZA (INATIVO)"));
    }

    @Test
    void paginaComItemNuloERefeitaItemAItem() throws Exception {
        // A API responde {"erro": true} para a página inteira quando um item tem campo nulo.
        Map<String, String> respostas = new HashMap<>();
        respostas.put(Alba.urlDaPagina(2025, 1, 20), "{\"total\": 23, \"Data\": [" + "{\"id\": 1},".repeat(19) + "{\"id\": 20}]}");
        respostas.put(Alba.urlDaPagina(2025, 2, 20), "{\"erro\": true}");
        respostas.put(Alba.urlDaPagina(2025, 21, 1), "{\"total\": 23, \"Data\": [{\"id\": 21}]}");
        respostas.put(Alba.urlDaPagina(2025, 22, 1), "{\"erro\": true}");
        respostas.put(Alba.urlDaPagina(2025, 23, 1), "{\"total\": 23, \"Data\": [{\"id\": 23}]}");
        List<String> consultadas = new java.util.ArrayList<>();

        var validas = Alba.respostasDoAno(2025, (url, caminho) -> {
            consultadas.add(url);
            String corpo = respostas.get(url);
            return corpo == null ? null : new Alba.Resposta(Json.FONTE.readTree(corpo), null);
        });

        assertEquals(3, validas.size());
        assertEquals(5, consultadas.size());
    }

    @Test
    void postbackDaListaDeSessoesLevaOFormularioDaPaginaAnterior() {
        // Trecho no formato da lista de sessões do NoPaper (ASP.NET).
        String pagina = """
                <input type="hidden" name="__VIEWSTATE" id="__VIEWSTATE" value="abc&#43;1" />
                <input type="hidden" name="__EVENTVALIDATION" id="__EVENTVALIDATION" value="xyz" />
                <input type="hidden" name="ctl00$ContentPlaceHolder1$lvSessoes_TotalPages" id="ContentPlaceHolder1_lvSessoes_TotalPages" value="20" />
                <input type="hidden" name="ctl00$ContentPlaceHolder1$lvSessoes_CurrentPage" id="ContentPlaceHolder1_lvSessoes_CurrentPage" value="1" />
                <p><a href='sessao-parlamentares.aspx?id=106539' class='c - bitterswiit'>Presença em Plenário</a></p>
                <p><a href='sessao-parlamentares.aspx?id=106538' class='c - bitterswiit'>Presença em Plenário</a></p>
                """;

        var campos = Alba.camposDaProximaPagina(pagina, 2025);

        assertEquals("abc+1", campos.get("__VIEWSTATE"));
        // Sem a página atual no formulário, o servidor volta sempre para a segunda página.
        assertEquals("1", campos.get("ctl00$ContentPlaceHolder1$lvSessoes_CurrentPage"));
        assertEquals("ctl00$ContentPlaceHolder1$lvSessoes_lbNext", campos.get("__EVENTTARGET"));
        assertEquals("2025-12-31", campos.get("ctl00$ContentPlaceHolder1$txt_data_final"));
        assertEquals("Presença em Plenário", campos.get("ctl00$ContentPlaceHolder1$ddl_sessao_arquivo_tipo"));
        assertTrue(Alba.urlDaListaDePresenca(2025).endsWith("?arquivo_tipo=Presen%C3%A7a+em+Plen%C3%A1rio&dt_ini=01-01-2025&dt_fim=31-12-2025"));
        assertEquals(20, Alba.totalDePaginas(pagina));
        assertEquals(List.of("106539", "106538"), Alba.presencasDaLista(pagina));
    }

    @Test
    void paginaSoComSessoesSemPresencaTemDado() {
        // A lista filtrada por presença traz sessão especial sem o link; o ano sem sessão vem sem nenhuma.
        String especiais = """
                <h3>&nbsp;SESSÕES PLENÁRIAS - Presença em Plenário</h3>
                <table id="tabela" class="table"><tr><td>
                    <div class="col-xs-12"><strong>
                        Especial
                        N° 45
                    </strong></div>
                    <div class="col-xs-12"><strong>Data: </strong>
                        03/09/2026<br /></div>
                </td></tr></table>
                """;
        String vazia = """
                <h3>&nbsp;SESSÕES PLENÁRIAS - Presença em Plenário</h3>
                <a href="#">Anterior</a> <a href="#">Próxima</a>
                """;

        assertTrue(Alba.presencasDaLista(especiais).isEmpty());
        assertTrue(Alba.listaSessoes(especiais));
        assertFalse(Alba.listaSessoes(vazia));
    }

    @Test
    void presencaDaSessaoDaTipoDataESituacaoDeCadaDeputado() {
        // Trecho no formato da presença em plenário do NoPaper, com nomes de exemplo.
        String html = """
                <h3 class="panel-title">
                    <i class="fa fa-list-alt"></i>&nbsp; Lista de Presença da Sessão&nbsp;Ordinária&nbsp;&nbsp;&nbsp;N°50&nbsp;&nbsp;&nbsp;Data: 04/11/2026&nbsp;&nbsp;&nbsp;Horário: 14:30</h3>
                <table id="tabela" class="table">
                <tr><td>
                    <div class="col-xs-4"><a href="parlamentar.aspx?id=1" class="c-bitterswiit">
                        Deputada Exemplo</a><br /></div>
                    <div class="col-xs-2"><strong>
                        Falta
                    </strong></div>
                </td></tr>
                <tr><td>
                    <div class="col-xs-4"><a href="parlamentar.aspx?id=2" class="c-bitterswiit">
                        Deputado Teste</a><br /></div>
                    <div class="col-xs-2"><strong>
                        Falta Justificada
                    </strong></div>
                </td></tr>
                </table>
                """;

        var sessao = Alba.presencaDaSessao(html);

        assertEquals("Ordinária", sessao.tipo());
        assertEquals("50", sessao.numero());
        assertEquals(java.time.LocalDate.of(2026, 11, 4), sessao.data());
        assertEquals(2, sessao.linhas().size());
        assertEquals("Deputada Exemplo", sessao.linhas().get(0)[0]);
        assertEquals("falta", Alba.PRESENCAS.get(etl.Texto.normalizarNome(sessao.linhas().get(0)[1])));
        assertEquals("ausencia_justificada", Alba.PRESENCAS.get(etl.Texto.normalizarNome(sessao.linhas().get(1)[1])));
    }

    @Test
    void formataNomeComPreposicoesEMaiusculas() {
        assertEquals("Adolfo Menezes", Alba.formatarNome("ADOLFO MENEZES"));
        assertEquals("Alex da Piatã", Alba.formatarNome("ALEX DA PIATÃ"));
        assertEquals("Angelo Coronel Filho", Alba.formatarNome("ANGELO CORONEL FILHO"));
        assertEquals("Maria del Carmen", Alba.formatarNome("MARIA DEL CARMEN"));
        assertEquals("Zé Raimundo Fontes", Alba.formatarNome("ZÉ RAIMUNDO FONTES"));
    }

    @Test
    void extraiDeputadosDeFragmentoHtml() {
        String html = """
                <div class="col-md-3">
                    <li class="list-item">
                        <a href="/deputados/deputado-estadual/910629">
                            <div class="cnt-img-deputado">
                                <img src="/fserver/:imagensAlbanet:fotos:AdolfoMenezes.jpg/static:images:shared:avatar.jpg" class="deputado-img"/>
                            </div>
                        </a>
                    </li>
                    <div class="campo-dados">
                        <div class="deputado-nome">
                            <a href="/deputados/deputado-estadual/910629">
                                <span>Adolfo Menezes</span>
                            </a>
                        </div>
                        <div class="partido-nome">PSD</div>
                    </div>
                </div>
                <div class="col-md-3">
                    <li class="list-item">
                        <a href="/deputados/deputado-estadual/921283">
                            <div class="cnt-img-deputado">
                                <img src="/fserver/:imagensAlbanet:fotos:Bobo.jpg/static:images:shared:avatar.jpg" class="deputado-img"/>
                            </div>
                        </a>
                    </li>
                    <div class="campo-dados">
                        <div class="deputado-nome">
                            <a href="/deputados/deputado-estadual/921283">
                                <span>Bobô</span>
                            </a>
                        </div>
                        <div class="partido-nome">PCdoB</div>
                    </div>
                </div>
                """;

        List<Alba.DeputadoBruto> deputados = Alba.extrairDeputadosDoHtml(html);
        assertEquals(2, deputados.size());

        assertEquals("910629", deputados.get(0).id());
        assertEquals("Adolfo Menezes", deputados.get(0).nome());
        assertEquals("PSD", deputados.get(0).partido());
        assertEquals("https://www.al.ba.gov.br/fserver/:imagensAlbanet:fotos:AdolfoMenezes.jpg/static:images:shared:avatar.jpg", deputados.get(0).fotoUrl());

        assertEquals("921283", deputados.get(1).id());
        assertEquals("Bobô", deputados.get(1).nome());
        assertEquals("PCdoB", deputados.get(1).partido());
    }

    @Test
    void extraiDetalhePerfilBiografico() {
        String html = """
                <div class="dados-deputado">
                    <p>
                        <strong>Nome: </strong><span>ADOLFO EMANUEL MONTEIRO DE MENEZES</span>
                    </p>
                    <p>
                        <strong>Nascimento: </strong><span>04/11/1958, Campo Formoso-BA</span>
                    </p>
                </div>
                """;

        Alba.DetalhePerfil det = Alba.extrairDetalhePerfilDoHtml(html);
        assertNotNull(det);
        assertEquals("ADOLFO EMANUEL MONTEIRO DE MENEZES", det.nomeCivil());
        assertEquals("1958-11-04", det.nascimento());
    }

    @Test
    void extraiMembrosDeComissaoDoHtml() {
        String html = """
                <div class="titulo-presidente">
                    <span>COMISSÃO DE CONSTITUIÇÃO E JUSTIÇA</span>
                </div>
                <div class="inter-title">PRESIDENTE</div>
                <div>
                    <span>ROBINSON ALMEIDA (PT)</span>
                </div>
                <div class="inter-title">VICE-PRESIDENTE</div>
                <div>
                    <span>LUCIANO RIBEIRO (UNIÃO)</span>
                </div>
                <table class="tabela-cab">
                    <tbody>
                        <tr class="table-itens">
                            <td><span>Robinson Almeida (PT)</span></td>
                            <td><span>Jurailton Santos (REPUBLICANOS)</span></td>
                        </tr>
                        <tr class="table-itens">
                            <td><span>Luciano Ribeiro (UNIÃO)</span></td>
                            <td><span></span></td>
                        </tr>
                        <tr class="table-itens">
                            <td><span>Euclides Fernandes (PT)</span></td>
                            <td><span></span></td>
                        </tr>
                    </tbody>
                </table>
                """;

        Map<String, String> idPorNomeNorm = Map.of(
                "ROBINSON ALMEIDA", "926905",
                "LUCIANO RIBEIRO", "936939",
                "EUCLIDES FERNANDES", "910635",
                "JURAILTON SANTOS", "926897"
        );

        var arq = new Coleta.Arquivo("https://exemplo", "raw/alba/comissoes/10.html", "hash", 100, Instant.now());
        Prov prov = Prov.de(Alba.FONTE_COMISSOES, "https://exemplo", arq);
        Map<String, List<OrgaoOuFrente>> mapa = new HashMap<>();
        Alba.extrairMembrosDeComissaoDoHtml(html, idPorNomeNorm, prov, mapa);

        assertTrue(mapa.containsKey("926905"));
        assertEquals("Presidente", mapa.get("926905").get(0).papel());
        assertEquals("Comissão de Constituição e Justiça", mapa.get("926905").get(0).nome());

        assertTrue(mapa.containsKey("936939"));
        assertEquals("Vice-Presidente", mapa.get("936939").get(0).papel());

        assertTrue(mapa.containsKey("910635"));
        assertEquals("Titular", mapa.get("910635").get(0).papel());

        assertTrue(mapa.containsKey("926897"));
        assertEquals("Suplente", mapa.get("926897").get(0).papel());
    }

    @Test
    void normalizaDeputadoEComissoes(@TempDir Path tempDir) throws Exception {
        Path raiz = tempDir;
        Path dados = tempDir.resolve("data");
        Contexto ctx = new Contexto(raiz, dados, null, null, Instant.parse("2026-11-04T12:00:00Z"), null);

        Path rawAlba = ctx.raw().resolve("alba");
        Files.createDirectories(rawAlba.resolve("deputados"));
        Files.createDirectories(rawAlba.resolve("perfil"));
        Files.createDirectories(rawAlba.resolve("comissoes"));

        String deputadosHtml = """
                <div class="col-md-3">
                    <li class="list-item">
                        <a href="/deputados/deputado-estadual/910629">
                            <div class="cnt-img-deputado">
                                <img src="/fserver/:imagensAlbanet:fotos:AdolfoMenezes.jpg/static:images:shared:avatar.jpg" class="deputado-img"/>
                            </div>
                        </a>
                    </li>
                    <div class="campo-dados">
                        <div class="deputado-nome">
                            <a href="/deputados/deputado-estadual/910629">
                                <span>Adolfo Menezes</span>
                            </a>
                        </div>
                        <div class="partido-nome">PSD</div>
                    </div>
                </div>
                """;
        Files.writeString(rawAlba.resolve("deputados/deputados-estaduais.html"), deputadosHtml);
        gravarMetadado(rawAlba, "deputados/deputados-estaduais.html", "https://www.al.ba.gov.br/deputados/deputados-estaduais");

        String perfilHtml = """
                <div class="dados-deputado">
                    <p><strong>Nome: </strong><span>ADOLFO EMANUEL MONTEIRO DE MENEZES</span></p>
                    <p><strong>Nascimento: </strong><span>04/11/1958, Campo Formoso-BA</span></p>
                </div>
                """;
        Files.writeString(rawAlba.resolve("perfil/910629.html"), perfilHtml);
        gravarMetadado(rawAlba, "perfil/910629.html", "https://www.al.ba.gov.br/deputados/deputado-estadual/910629");

        String comissoesCompHtml = """
                <li><a href="/comissoes/composicao/10" class="sub-title-com"><span>CCJ</span></a></li>
                """;
        Files.writeString(rawAlba.resolve("comissoes/composicao.html"), comissoesCompHtml);
        gravarMetadado(rawAlba, "comissoes/composicao.html", "https://www.al.ba.gov.br/comissoes/composicao");

        String comissao10Html = """
                <div class="titulo-presidente"><span>COMISSÃO DE CONSTITUIÇÃO E JUSTIÇA</span></div>
                <div class="inter-title">PRESIDENTE</div>
                <div><span>ADOLFO MENEZES (PSD)</span></div>
                <table class="tabela-cab">
                    <tbody>
                        <tr class="table-itens">
                            <td><span>Adolfo Menezes (PSD)</span></td>
                            <td><span></span></td>
                        </tr>
                    </tbody>
                </table>
                """;
        Files.writeString(rawAlba.resolve("comissoes/10.html"), comissao10Html);
        gravarMetadado(rawAlba, "comissoes/10.html", "https://www.al.ba.gov.br/comissoes/composicao/10");

        Alba alba = new Alba();
        alba.normalize(ctx);

        // Verifica pessoas.json
        Path pessoasPath = ctx.normalizado().resolve("alba/pessoas.json");
        assertTrue(Files.exists(pessoasPath));
        JsonNode pessoas = Json.ler(pessoasPath);
        assertEquals(1, pessoas.size());
        JsonNode p = pessoas.get(0);
        assertEquals("alba", p.path("fonte").asText());
        assertEquals("910629", p.path("id_fonte").asText());
        assertEquals("Adolfo Menezes", p.path("nome").asText());
        assertEquals("deputado_estadual", p.path("cargo").asText());
        assertEquals("BA", p.path("uf").asText());
        assertEquals("PSD", p.path("partido").asText());
        assertTrue(p.path("em_exercicio").asBoolean());

        // Verifica blocos/910629.json
        Path blocosPath = ctx.normalizado().resolve("alba/blocos/910629.json");
        assertTrue(Files.exists(blocosPath));
        JsonNode blocos = Json.ler(blocosPath);

        JsonNode mandatos = blocos.path("mandatos");
        assertEquals(1, mandatos.size());
        assertEquals("deputado_estadual", mandatos.get(0).path("cargo").asText());
        assertEquals("BA", mandatos.get(0).path("uf").asText());

        JsonNode orgaos = blocos.path("orgaos_e_frentes");
        assertEquals(1, orgaos.size());
        assertEquals("Presidente", orgaos.get(0).path("papel").asText());
        assertEquals("Comissão de Constituição e Justiça", orgaos.get(0).path("nome").asText());
    }

    @Test
    void normalizePreservaDeputadoQueSaiuDaLista(@TempDir Path tempDir) throws Exception {
        Contexto ctx = new Contexto(tempDir, tempDir.resolve("data"), null, null, Instant.parse("2026-11-08T12:00:00Z"), null);
        Path rawAlba = ctx.raw().resolve("alba");
        Files.createDirectories(rawAlba.resolve("deputados"));

        String html1 = """
                <div class="box-deputado">
                    <li><a href="/deputados/deputado-estadual/910629"><img src="/foto/1.jpg" class="deputado-img"/></a></li>
                    <div class="campo-dados">
                        <div class="deputado-nome"><a href="/deputados/deputado-estadual/910629"><span>Adolfo Menezes</span></a></div>
                        <div class="partido-nome">PSD</div>
                    </div>
                </div>
                """;
        Files.writeString(rawAlba.resolve("deputados/deputados-estaduais.html"), html1);
        gravarMetadado(rawAlba, "deputados/deputados-estaduais.html", "https://www.al.ba.gov.br/deputados/deputados-estaduais");

        Alba alba = new Alba();
        alba.normalize(ctx);

        String html2 = """
                <div class="box-deputado">
                    <li><a href="/deputados/deputado-estadual/999000"><img src="/foto/2.jpg" class="deputado-img"/></a></li>
                    <div class="campo-dados">
                        <div class="deputado-nome"><a href="/deputados/deputado-estadual/999000"><span>Novo Deputado</span></a></div>
                        <div class="partido-nome">PT</div>
                    </div>
                </div>
                """;
        Files.writeString(rawAlba.resolve("deputados/deputados-estaduais.html"), html2);
        alba.normalize(ctx);

        JsonNode pessoas = Json.ler(ctx.normalizado().resolve("alba/pessoas.json"));
        assertEquals(2, pessoas.size());
        java.util.Map<String, JsonNode> porId = new java.util.HashMap<>();
        pessoas.forEach(p -> porId.put(p.path("id_fonte").asText(), p));

        org.junit.jupiter.api.Assertions.assertFalse(porId.get("910629").path("em_exercicio").asBoolean());
        assertEquals("Fora de exercício", porId.get("910629").path("situacao").asText());
        assertTrue(porId.get("999000").path("em_exercicio").asBoolean());
    }

    private static void gravarMetadado(Path pastaFonte, String relativo, String url) throws IOException {
        Path arquivo = pastaFonte.resolve(relativo);
        Path meta = arquivo.resolveSibling(arquivo.getFileName() + ".meta.json");
        var arq = new Coleta.Arquivo(url, "raw/alba/" + relativo, "hash-teste", 100, Instant.now());
        Json.gravar(meta, arq, true);
    }
}
