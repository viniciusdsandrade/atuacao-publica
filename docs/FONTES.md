# Catálogo de fontes

Este documento lista as fontes usadas ou avaliadas pelo projeto.
O catálogo legível por máquina fica em `contrib/fontes.yaml`.
Os dois arquivos mudam juntos.
A descrição diz o que a fonte traz. Biografia citada na descrição não é extraída nem publicada (ADR-0054).

## Como ler

- **Nível T0**: fonte primária oficial do Estado.
- **Nível T1**: primeira parte (site do mandato, do partido). Sempre rotulada como "declaração do próprio político".
- **Nível T2**: facilitador com metodologia aberta e rastreável a uma fonte T0. O registro publicado aponta para a URL T0.
- **Status**:
  - `validado`: chamada real com resposta e formato esperados;
  - `validado com limitação`: responde, mas com restrição descrita;
  - `bloqueado`: o servidor recusa o cliente do projeto. Não contornamos bloqueios;
  - `não validado`: sem chamada bem-sucedida até agora.
- **`robots.txt`**: nas fontes já coletadas, ele não impede a leitura de dado público oficial (ADR-0113). A restrição fica anotada na fonte.
- Datas de validação em UTC.
- User-Agent usado: `atuacao-publica/0.1 (validacao de fontes)`.

## Resumo das fontes federais

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `camara-api` | Câmara dos Deputados, API v2 | T0 | JSON | nenhuma | validado com limitação | 2026-10-30 |
| `camara-arquivos` | Câmara dos Deputados, arquivos anuais | T0 | JSON (gzip) | nenhuma | validado | 2026-10-30 |
| `camara-cotas` | Câmara dos Deputados, cota parlamentar (CEAP) | T0 | JSON em ZIP | nenhuma | validado | 2026-10-30 |
| `senado-api` | Senado Federal, dados abertos | T0 | JSON (via `Accept`) | nenhuma | validado | 2026-10-30 |
| `senado-ceaps` | Senado Federal, CEAPS | T0 | CSV latin-1 | nenhuma | validado | 2026-10-30 |
| `camara-deputado-pagina` | Câmara dos Deputados, página de cada deputado (ADR-0192) | T0 | HTML | nenhuma | validado com limitação | 2026-12-24 |
| `senado-recursos` | Senado Federal, recursos por senador (ADR-0192) | T0 | JSON | nenhuma | validado | 2026-12-24 |
| `tse-dados-abertos` | TSE, portal de dados abertos (CKAN) | T0 | CSV latin-1 em ZIP | nenhuma | validado | 2026-10-30 |
| `tse-cdn` | TSE, arquivos dos dados abertos (CDN) | T0 | CSV latin-1 e PDF em ZIP | nenhuma | validado | 2026-10-30 |
| `tse-partidos` | TSE, partidos e federações registrados (ADR-0181) | T0 | HTML | nenhuma | validado com limitação | 2026-12-24 |
| `tse-divulgacand` | TSE, DivulgaCandContas | T0 | JSON | nenhuma | bloqueado | 2026-10-30 |
| `cgu-portal-api` | CGU, API do Portal da Transparência | T0 | JSON | chave `chave-api-dados` | validado com limitação | 2026-10-30 |
| `cgu-portal-arquivos` | CGU, downloads do Portal da Transparência | T0 | CSV em ZIP | nenhuma | validado | 2026-11-06 |
| `cgu-eagendas` | CGU, e-Agendas (dados abertos) | T0 | CSV em ZIP | nenhuma | validado com limitação | 2026-10-30 |
| `planalto-agenda` | Presidência, agenda oficial | T0 | HTML | nenhuma | validado com limitação | 2026-10-30 |
| `planalto-legislacao` | Presidência, legislação | T0 | HTML | nenhuma | não validado | 2026-10-30 |
| `dou` | Imprensa Nacional, Diário Oficial da União | T0 | HTML | nenhuma | validado com limitação | 2026-10-30 |
| `normas-leg` | Portal Normas (LexML) | T0 | HTML | nenhuma | validado | 2026-10-30 |
| `stf-noticias` | Supremo Tribunal Federal, notícias oficiais (ADR-0103) | T0 | HTML | nenhuma | validado | 2026-12-03 |
| `t1-site-mandato` | Site oficial do mandato ou do gabinete (genérica) | T1 | HTML | nenhuma | validado com limitação | 2026-10-30 |
| `t1-site-partido` | Site oficial do partido (genérica) | T1 | HTML | nenhuma | validado com limitação | 2026-10-30 |
| `base-dos-dados` | Base dos Dados | T2 | SQL e CSV | conta para consultas | validado com limitação | 2026-10-30 |
| `querido-diario` | Querido Diário (OKBR) | T2 | JSON | nenhuma | não validado | 2026-10-30 |
| `serenata` | Operação Serenata de Amor | T2 | código e CSV | nenhuma | validado com limitação | 2026-10-30 |

## Detalhe das fontes federais

### `camara-api`: Câmara dos Deputados, API v2

- URL base: `https://dadosabertos.camara.leg.br/api/v2`
- Endpoints validados com resposta 200:
  - `/deputados`: 513 deputados em exercício numa chamada com `itens=1000`.
  - `/deputados?idLegislatura={n}&itens=1000`: todos os que exerceram mandato na legislatura. Na 57ª, 882 registros de 648 pessoas: a pessoa se repete a cada troca de partido (validado em 2026-10-31).
  - `/legislaturas/{id}`: início e fim de uma legislatura. Responde objeto, e não lista como `/legislaturas?data=`.
  - `/deputados/{id}`: traz `cpf`, `dataNascimento`, `redeSocial`, `urlWebsite` e gabinete com telefone e e-mail.
  - `/deputados/{id}/historico`: mudanças de situação (`Exercício`, `FIM_MANDATO` e outras) com `dataHora` e `idLegislatura`.
  - `/deputados/{id}/discursos`: `sumario` oficial, `tipoDiscurso`, `dataHoraInicio`, `urlTexto` (pode vir `null`).
  - `/deputados/{id}/eventos`, `/deputados/{id}/frentes`, `/deputados/{id}/orgaos`, `/deputados/{id}/ocupacoes`.
  - `/votacoes/{id}/votos`, `/votacoes/{id}/orientacoes`, `/proposicoes/{id}/temas`, `/eventos/{id}/deputados`.
  - `/legislaturas/57`: início em 2023-02-01 e fim em 2027-01-31.
  - `/proposicoes?id={ids, separados por vírgula}&itens=100`: sigla, número, ano e ementa de até cem proposições por consulta, de qualquer ano. Em 2026-12-22, 17 consultas trouxeram as 1.606 matérias com votação nominal desde 2019, e só uma sem ementa (ADR-0150).
  - `/proposicoes/{id}/autores`: autores de uma proposição, com `nome`, `tipo`, `uri`, `ordemAssinatura` e `proponente` (1 para quem propôs, 0 para quem só apoiou). Pedida uma vez para cada matéria votada e apresentada antes de 2019: 285 em 2026-12-22 (ADR-0155). As outras vêm do arquivo `proposicoesAutores`.
- Limitações e armadilhas:
  - `/deputados/{id}/despesas` responde 200 com lista vazia para todos os deputados testados, em 2025 e 2026. Usamos `camara-cotas`.
  - Não há endpoint de presença em sessão de plenário. Publicamos "participação em votações nominais". Nunca chamamos isso de presença.
  - Presença em evento (reunião de comissão, sessão) vem de `/eventos/{id}/deputados` e do arquivo `eventosPresencaDeputados`. A lista traz só quem esteve presente. Não traz motivo de ausência.
  - `/frentes` devolve todas as legislaturas. Filtramos as legislaturas cobertas, a partir da 57ª.
  - Em 2026-10-30, `/deputados/{id}/frentes` respondeu 504 depois de 15 segundos, de forma repetida. O ETL usou a cópia da coleta anterior (ADR-0005).
  - A partir do runner do GitHub Actions, a API respondeu 504 e recusou conexão em escala nas execuções de 2026-11-01 e 2026-11-02 (326 e 212 respostas 504, 173 timeouts de conexão), enquanto respondia normalmente de outra rede. A coleta da Câmara no CI depende do cache de dados brutos e do orçamento de tempo (`ETL_ORCAMENTO_MINUTOS`).
  - O `sumario` de discurso traz entidades HTML (`&nbsp;`).
  - Dados descartados na ingestão: `cpf`, `dataNascimento`, e-mail, telefone e gabinete.
  - Redes sociais ficam para a fase 2.

### `camara-arquivos`: arquivos anuais da Câmara

- URL base: `https://dadosabertos.camara.leg.br/arquivos`
- O servidor aceita `Accept-Encoding: gzip`. O arquivo de orientações de 2026 cai de 749 KB para 19 KB.
- Os arquivos são regerados todo dia (cabeçalho `Last-Modified`).
- Arquivos validados para 2026, com tamanho sem compressão:

| Arquivo | Tamanho | Registros em 2026 |
|---|---|---|
| `votacoes/json/votacoes-{ano}.json` | 8,5 MB | 7.581 |
| `votacoesVotos/json/votacoesVotos-{ano}.json` | 32,6 MB | 53.126 |
| `votacoesOrientacoes/json/votacoesOrientacoes-{ano}.json` | 0,7 MB | 1.904 |
| `votacoesObjetos/json/votacoesObjetos-{ano}.json` | 21,8 MB | 32.649 |
| `proposicoes/json/proposicoes-{ano}.json` | 74,2 MB | não contado |
| `proposicoesAutores/json/proposicoesAutores-{ano}.json` | 31,6 MB | 59.534 |
| `proposicoesTemas/json/proposicoesTemas-{ano}.json` | 6,5 MB | 25.788 |
| `eventos/json/eventos-{ano}.json` | 1,6 MB | 1.608 |
| `eventosOrgaos/json/eventosOrgaos-{ano}.json` | não medido | 1.608 |
| `eventosPresencaDeputados/json/eventosPresencaDeputados-{ano}.json` | 16,8 MB | 61.781 |
| `orgaosDeputados/json/orgaosDeputados-L57.json` | 7,8 MB | 13.334 |
| `frentesDeputados/json/frentesDeputados.json` | 157,7 MB | todas as legislaturas |

- Observações:
  - O destino do projeto (ADR-0183) lê, em `proposicoes`, `ultimoStatus.descricaoSituacao`, `ultimoStatus.despacho` e `uriPropPrincipal`, que liga o apensado ao principal. O total de autores conta quem tem `proponente` igual a 1 em `proposicoesAutores`.
  - Em 2026, 155 votações tiveram voto nominal, 126 delas no Plenário (`siglaOrgao = PLEN`).
  - Valores de `voto`: `Sim`, `Não`, `Abstenção`, `Obstrução`, `Artigo 17` e vazio (466 registros em 2026).
  - `siglaBancada` mistura partido (`PL`), federação (`Fdr PT-PCdoB-PV`), bloco truncado (`Bl UniPpPsd...`), `Governo`, `Maioria`, `Minoria` e `Oposição`. Há rótulos truncados (`Solidaried`). Os partidos do bloco vêm de `camara-blocos`.
  - `orgaosDeputados` e `proposicoesTemas` identificam deputado e proposição só pela URI.
  - `proposicoesTemas` existe para os anos anteriores à cobertura. A coleta pede os das matérias votadas: 19 arquivos, de 1995 a 2018, validados em 2026-12-22 (ADR-0154). O tema de uma proposição pode ser conferido em `/proposicoes/{id}/temas` da `camara-api`.
  - `votacoesObjetos` lista os objetos possíveis de cada votação, e não o que foi votado. Uma votação chega a ter 885. O começo do id da votação é o id da matéria em tramitação (ADR-0144).
  - `frentesDeputados` é grande. Usamos `/deputados/{id}/frentes` da `camara-api`.

### `camara-blocos`: composição dos blocos parlamentares

- URL: `https://www.camara.leg.br/SitCamaraWS/Deputados.asmx/ObterPartidosBlocoCD?idBloco=&numLegislatura={legislatura}`
- XML, cerca de 20 KB por legislatura. Validado em 2026-12-21 com a 56ª (8 blocos) e a 57ª (4 blocos e 3 federações).
- Traz a data de criação e de extinção de cada bloco, e a data de entrada e de saída de cada partido. `codTipoBloco` 1 é bloco, e 2 é federação.
- Observações:
  - É o serviço antigo da Câmara. Na API nova, `/blocos` e `/blocos/{id}/partidos` só dizem a composição de hoje.
  - `nomeBloco` é o nome atual. No bloco extinto, sobra o último partido (`REPUBLICANOS`).
  - A federação que entra num bloco não aparece na lista de partidos dele. Só o nome a cita.
  - Legislatura sem bloco responde 404, com o texto "Blocos não encontrados.".

### `camara-cotas`: cota parlamentar (CEAP)

- URL: `https://www.camara.leg.br/cotas/Ano-{ano}.json.zip`
- Tamanho: cerca de 7,8 MB por ano (ZIP). O JSON de 2026 tem 130 MB e 119.543 registros.
- Atualização diária (`Last-Modified` às 06:24 UTC em 2026-10-29).
- Campos com dado pessoal, descartados na ingestão: `cpf` (do deputado), `passageiro`, `cnpjCPF` quando tem 11 dígitos (1.271 registros em 2026).
- O campo `fornecedor` pode conter CPF no nome de MEI (376 registros em 2026). A normalização remove a sequência de 11 dígitos.
- 555 registros de 2026 não têm `idDeputado`. São gastos de liderança partidária. Ficam fora dos perfis.
- `cnpjCPF` vem formatado. Guardamos só os 14 dígitos de CNPJ.
- Valores (`valorLiquido`, `valorDocumento`, `valorGlosa`) vêm como texto com ponto decimal.
- O sinal de `valorLiquido` mudou entre 2026-12-14 e 2026-12-21, em todos os anos. O gasto comum passou de positivo a negativo, e o auxílio-moradia e a missão oficial, de negativo a positivo. Só as passagens emitidas pela Câmara (subcotas 998 e 999) ficaram como eram (ADR-0157).
- No mesmo arquivo, `legislatura` passou a trazer o número da legislatura, e o ano dela foi para `anoLegislatura`. `codigoLegislatura` saiu, e `idDocumento` virou texto. O ETL não usa os três primeiros.
- Há dias em que o arquivo vem sem parte das passagens emitidas pela Câmara. O de 2025 tinha 37.114 em 2026-10-30 e 64.683 em 2026-12-21.
- Conferência: o total da cota na página do deputado (`https://www.camara.leg.br/deputados/{id}?ano={ano}`). Ela traz também o gasto por mês. Em 2019, só de fevereiro a novembro. Em 2023, a partir de fevereiro, com a nova legislatura. Às vezes não desconta a passagem devolvida.
- Escolhemos o JSON, e não o CSV: projetos de referência relatam aspas sem escape no CSV.

### `senado-api`: Senado Federal, dados abertos

- URL base: `https://legis.senado.leg.br/dadosabertos`
- Formato: XML por padrão. JSON com `Accept: application/json`.
- Documentação OpenAPI: `/dadosabertos/v3/api-docs` (versão 4.1.3.108, 157 caminhos).
- Endpoints validados com resposta 200:
  - `/senador/lista/atual`: 81 senadores com mandato, legislaturas e exercícios.
  - `/senador/lista/legislatura/{numero}`: titulares e suplentes da legislatura, com os períodos de exercício (`Exercicios`: início, fim e causa do afastamento). Na 57ª, 246 mandatos; 107 pessoas exerceram mandato desde 2023-02-01 (validado em 2026-10-31).
  - `/senador/{codigo}`, `/senador/{codigo}/mandatos`, `/senador/{codigo}/discursos`, `/senador/{codigo}/comissoes`, `/senador/{codigo}/licencas`, `/senador/{codigo}/cargos`.
  - `/votacao?dataInicio=AAAA-MM-DD&dataFim=AAAA-MM-DD`: array na raiz, com `votos[]` embutido (81 votos por votação) e com o código e a ementa da matéria (`codigoMateria` e `ementa`).
  - `/processo?codigoParlamentarAutor={codigo}`: todos os processos do autor, com `identificacao`, `ementa`, `situacaoAtual`, `dataApresentacao`, `urlDocumento`. O ETL filtra pela data de apresentação. O destino do projeto (ADR-0183) lê também `normaGerada`, `tramitando` e `siglaTipoDeliberacao`.
  - `/processo/classes`: árvore de 181 classes de assunto, em até três níveis, com `codigo`, `nome` e `filhos`. Validado em 2026-12-22 (ADR-0154).
  - `/processo?codigoClasse={codigo}&dataInicioDeliberacao=AAAA-MM-DD` e `/processo?codigoClasse={codigo}&tramitando=S`: processos de uma classe. Não trazem os das classes de baixo. São 362 consultas, espalhadas pela semana.
  - `/processo?sigla={sigla}&dataInicioDeliberacao=AAAA-MM-DD`: processos de um tipo, deliberados desde a data. Usada para `MSF`, `OFS` e `PDL`, que as consultas por classe não trazem: 750, 169 e 1.803 processos em 2026-12-22 (ADR-0155).
  - `/plenario/votacao/orientacaoBancada/{AAAAMMDD}/{AAAAMMDD}`: orientação por liderança. Liga com `/votacao` por `sequencialVotacao`.
  - `/legislacao/lista?tipo={LEI|DEC|MPV|LCP}&ano={ano}`: normas federais. Em 2026: 204 leis, 332 decretos, 66 medidas provisórias, 14 leis complementares.
  - `/legislacao/{id}`: detalhe da norma, com link para `normas.leg.br`.
  - `/materia/vetos/{ano}`: redireciona para `/dados/ListaVetosAnoCN{ano}.json`.
- Limitações e armadilhas:
  - Marcados como obsoletos na OpenAPI: `/senador/{codigo}/votacoes`, `/senador/{codigo}/autorias`, `/plenario/lista/votacao/...`, `/materia/votacoes/{codigo}`. Não usamos.
  - Elemento único vem como objeto, e não como array. O ETL normaliza.
  - `/votacao` aceita no máximo 1 ano por consulta (relato de projeto de referência). Consultamos por mês.
  - Códigos de voto vistos: `Sim`, `Não`, `Abstenção`, `Votou` (votação secreta), `Presidente (art. 51 RISF)`, `P-NRV`, `AP`, `LS`, `NCom`. A documentação de referência cita também `MIS`, `LP`, `LAP`.
  - A orientação usa nomes de partido diferentes da sigla do senador (`Progressistas`, `Republicanos`).
  - O campo `autoria` de `/processo` é um texto, sem o código do parlamentar: "Senador Fulano (PARTIDO/UF)", com vírgula entre os nomes. Com muitos autores, a fonte resume em "e outros". Em 14 votações de três PECs, o campo falta.
  - `/processo` não traz a classe na listagem. O detalhe, `/processo/{id}`, traz em `classificacoes`. A coleta não o lê, e ele é o endereço de conferência da medida provisória: a página dela, no portal do Congresso, não mostra o assunto.
  - O filtro `tramitouLegislaturaAtual=S` perde autorias: para um senador testado em 2026-10-31, 284 desde 2023-02-01 com o filtro e 298 sem ele. Numa legislatura nova, perderia também as da anterior. Não usamos o filtro.
  - A lista por legislatura traz suplente que nunca assumiu. O ETL só inclui quem tem período de exercício no intervalo coberto.
  - Dados descartados: e-mail, telefones, endereço, data de nascimento.

### `senado-ceaps`: Senado Federal, CEAPS

- URL: `https://www.senado.leg.br/transparencia/LAI/verba/despesa_ceaps_{ano}.csv`
- Validado para 2023, 2024, 2025 e 2026 (3,8 MB a 5,8 MB).
- Codificação ISO-8859-1. Separador `;`. Campos entre aspas. Fim de linha CRLF.
- A primeira linha é metadado (`"ULTIMA ATUALIZACAO";"29/10/2026 02:02"`). A segunda é o cabeçalho.
- Cabeçalho: `ANO;MES;SENADOR;TIPO_DESPESA;CNPJ_CPF;FORNECEDOR;DOCUMENTO;DATA;DETALHAMENTO;VALOR_REEMBOLSADO;COD_DOCUMENTO`.
- Decimal com vírgula. Data `dd/mm/aaaa`.
- O senador vem só pelo nome, em maiúsculas. A junção usa nome normalizado sem acentos.
- O arquivo de 2026 traz 90 nomes distintos (titulares e suplentes que exerceram mandato).
- Não há URL de documento fiscal publicada pela fonte.

### `camara-deputado-pagina`: página de cada deputado

- URL: `https://www.camara.leg.br/deputados/{id}?ano={ano}`.
- O `robots.txt` permite a página e veda as subpáginas (`/deputados/*/*`), que não são lidas.
- Para ano sem mandato, a página mostra outro ano. O ano marcado na linha do tempo é conferido.
- Entram a verba de gabinete por mês, a contagem de pessoas, o auxílio-moradia e o imóvel funcional.

### `senado-recursos`: recursos utilizados por senador

- URL: `https://adm.senado.gov.br/adm-dadosabertos/api/v1/senadores/{codigo}/recursos-utilizados?ano={ano}`.
- Descrição da API: `/adm-dadosabertos/v3/api-docs`.
- Ano sem mandato responde 200 com zeros. Só anos de exercício são pedidos.
- Quem não está em exercício recebe 404. Em 2026-12-25, a API respondeu pelos 81 em exercício e por nenhum dos 78 que saíram.
- Entram o pessoal por local, os benefícios de moradia e os gastos fora da cota. A cota vem de `senado-ceaps`.

### `tse-dados-abertos`: TSE, dados abertos

- Portal CKAN: `https://dadosabertos.tse.jus.br`. API: `/api/3/action/package_show?id=candidatos-{ano}`.
- Licença declarada: Creative Commons Attribution (`cc-by`).
- Arquivos validados (CDN `https://cdn.tse.jus.br/estatistica/sead/odsele`):

| Arquivo | Tamanho (ZIP) |
|---|---|
| `consulta_cand/consulta_cand_2018.zip` | 4,7 MB |
| `consulta_cand/consulta_cand_2022.zip` | 4,4 MB |
| `consulta_cand/consulta_cand_2026.zip` | 3,3 MB |
| `bem_candidato/bem_candidato_2018.zip` | 5,1 MB |
| `bem_candidato/bem_candidato_2022.zip` | 5,4 MB |
| `bem_candidato/bem_candidato_2026.zip` | 3,8 MB |
| `proposta_governo/proposta_governo_{ano}_{UF}.zip` | 8 MB a 18 MB por UF |
| `consulta_cand/rede_social_candidato_{ano}.zip` | 0,6 MB (2018) a 20,2 MB (2024) |
| `prestacao_contas/prestacao_de_contas_eleitorais_candidatos_{ano}.zip` | 306 MB (2018) a 1,33 GB (2024), lido por Range |

- Cada ZIP de candidatos traz um CSV por UF, `BR` (Presidência) e `BRASIL` (todos).
- Codificação ISO-8859-1. Separador `;`. Campos de texto entre aspas e campos numéricos sem aspas.
- O arquivo de 2026 já traz o resultado do 1º e do 2º turno em `DS_SIT_TOT_TURNO`: 1 presidente eleito, 27 governadores, 54 senadores, 513 deputados federais (385 por QP e 128 por média).
- `NR_CPF_CANDIDATO`, `NR_TITULO_ELEITORAL_CANDIDATO` e `DS_EMAIL` vêm preenchidos. São descartados na ingestão. O CPF e o título servem só de chave de vínculo em memória.
- No arquivo de 2024, `NR_CPF_CANDIDATO` vem mascarado (`-4`) nas 463.885 linhas. `NR_TITULO_ELEITORAL_CANDIDATO` vem completo, com 12 dígitos, em 463.839 delas (verificado em 2026-11-06).
- O 2º turno aparece como uma segunda linha do candidato (`NR_TURNO = 2`).
- Bens: `SQ_CANDIDATO` e `VR_BEM_CANDIDATO` com vírgula decimal. `DS_BEM_CANDIDATO` pode descrever endereço. Publicamos só o total.
- Propostas de governo: PDFs dentro do ZIP da UF, com nome `{UF}/{ANO}{UF}{SQ_CANDIDATO}.pdf`.
- Redes e sites declarados (ADR-0031): `rede_social_candidato_{ano}.zip`, validado em 2026-11-06 para 2018 a 2026. Um CSV por UF e `_BRASIL`. Colunas usadas: `SQ_CANDIDATO`, `NR_ORDEM_REDE_SOCIAL` e `DS_URL`.
- No arquivo de 2026, a maior parte dos endereços vem toda em maiúsculas (35.244 dos cerca de 55 mil com esquema), e milhares de entradas não são endereço: texto com espaço, "@perfil" solto, palavra sem ponto. De 2018 a 2024, o campo vem quase só com URLs.
- Parte dos endereços leva a telefone: conversa, link curto e convite de grupo do WhatsApp, Telegram por número. Esses ficam fora na ingestão.
- Prestação de contas (ADR-0032): validada em 2026-11-06 para 2018 a 2026. O ZIP de 2022 mudou em 2026-11-01, e os de 2018 e 2020 mudaram de tamanho desde setembro: a fonte republica anos fechados.
- Cada ZIP traz, por UF e `_BRASIL`, `receitas_candidatos`, `receitas_candidatos_doador_originario`, `despesas_contratadas_candidatos` e `despesas_pagas_candidatos`. Layout igual de 2018 a 2026: 60 colunas nas receitas e 53 nas despesas contratadas.
- A CDN aceita Range (`Accept-Ranges: bytes`). O ETL lê só receitas e despesas contratadas: `_BRASIL` na eleição geral e `_SP` na municipal. Na primeira carga, cerca de 530 MB das entradas, contra cerca de 3,8 GB dos ZIPs.
- Colunas usadas: `SQ_CANDIDATO`, `SQ_RECEITA`, `DS_FONTE_RECEITA`, `DS_ORIGEM_RECEITA` e `VR_RECEITA`; `SQ_DESPESA`, `DS_ORIGEM_DESPESA`, `NR_CPF_CNPJ_FORNECEDOR`, `NM_FORNECEDOR`, `NM_FORNECEDOR_RFB` e `VR_DESPESA_CONTRATADA`.
- A mesma chave (`SQ_RECEITA`, `SQ_DESPESA`) aparece em várias linhas: uma por item da mesma receita ou despesa, cada uma com a sua descrição e o seu valor. O valor da receita ou da despesa é a soma das linhas.
- Validado em 2026-11-15 com `despesas_pagas_candidatos`, nas candidaturas dos perfis municipais de 2018 a 2026: em 2.754 das 2.762 chaves repetidas, o total pago é igual à soma das linhas. Nas outras 8, não há pagamento ou o pagamento é parcial. Em nenhuma o total pago é o da primeira linha.
- A linha de chave `-1`, com valor zero e categorias `#NULO`, é o marcador da prestação entregue sem lançamento.
- As linhas trazem nome e CPF de doador e de fornecedor pessoa física, CPF do candidato e do vice, gênero e cor ou raça do candidato. Nenhum desses campos entra no cache nem no site.

### `tse-divulgacand`: DivulgaCandContas

- URL: `https://divulgacandcontas.tse.jus.br`
- A página e a API REST respondem 403 ao User-Agent do projeto. Não contornamos.
- O projeto usa os arquivos de `tse-dados-abertos` no lugar desta fonte.

### `cgu-portal-api` e `cgu-portal-arquivos`: Portal da Transparência

- API: `https://api.portaldatransparencia.gov.br/api-de-dados`. Chamada sem chave responde 401.
- A chave é gratuita, obtida com conta gov.br em `/api-de-dados/cadastrar-email`, e vai no cabeçalho `chave-api-dados`.
- Limites documentados: 400 requisições por minuto, 700 entre 0h e 6h.
- A documentação (`/v3/api-docs`, sem chave) lista `/api-de-dados/cartoes`, `/api-de-dados/viagens`, `/api-de-dados/viagens/{id}` e `/api-de-dados/viagens-por-cpf`.
- Downloads sem chave: `https://portaldatransparencia.gov.br/download-de-dados/cpgf/{AAAAMM}` e `/viagens/{ano}`. Redirecionam (302) para ZIP em `dadosabertos-download.cgu.gov.br`.
- Uso no projeto (ADR-0010): bloco `despesas_executivo` do presidente, com o órgão 20101 (Presidência da República) somado por mês e categoria.
- `cpgf/{AAAAMM}`: ZIP de cerca de 300 KB com um CSV (latin-1, ponto e vírgula): órgão superior, órgão, unidade gestora, ano e mês do extrato, CPF mascarado e nome do portador, CNPJ ou CPF e nome do favorecido, transação, data e valor. Na Presidência, em junho de 2025, 1.027 de 1.141 transações vieram como "Informações protegidas por sigilo", com valor e sem data.
- `viagens/{ano}`: ZIP de cerca de 160 MB com `{ano}_Viagem.csv` (814 mil linhas em 2025), `_Passagem`, `_Trecho` e `_Pagamento`. A viagem traz órgão superior e solicitante, CPF mascarado e nome do viajante, cargo, período, destinos, motivo e valores de diárias, passagens, devolução e outros gastos. O nome do ZIP muda a cada geração (`2025_20260920_Viagens.zip`), e a URL de download não.
- Velocidade variável: o mesmo ZIP levou mais de 10 minutos numa tentativa e 8 segundos em outra, em 2026-11-02. O mesmo GET às vezes responde 405 e logo depois 200; o cliente HTTP repete a chamada nesse caso.
- `emendas-parlamentares/UNICO` (ADR-0030): redireciona (302) para `dadosabertos-download.cgu.gov.br/PortalDaTransparencia/saida/emendas-parlamentares/EmendasParlamentares.zip`. Validado em 2026-11-06: 32,5 MB, regerado a cada dia, com `Accept-Ranges`.
- O ZIP traz `EmendasParlamentares.csv` (94.827 linhas, de 2014 a 2026), `EmendasParlamentares_PorFavorecido.csv` (828.756 linhas) e `EmendasParlamentares_Convenios.csv`. Em 2026-11-13, tinha mais três: `_Parcerias.csv`, `_PlanodeTrabalhoParcerias.csv` e `_PlanodeTrabalhoTransferenciasEspeciais.csv`.
- Codificação ISO-8859-1, separador `;`, campos entre aspas, fim de linha CRLF. Decimal com vírgula.
- Colunas usadas: `Código da Emenda`, `Ano da Emenda`, `Tipo de Emenda`, `Código do Autor da Emenda`, `Nome do Autor da Emenda`, `Número da emenda`, `Localidade de aplicação do recurso`, `Nome Função`, `Nome Subfunção`, `Nome Programa`, `Nome Ação` e os seis valores (`Valor Empenhado`, `Valor Liquidado`, `Valor Pago`, `Valor Restos A Pagar Inscritos`, `Valor Restos A Pagar Cancelados`, `Valor Restos A Pagar Pagos`).
- Tipos: individual com finalidade definida (80.049 linhas), individual por transferência especial (5.108), de relator (3.892), de bancada (3.588) e de comissão (2.190).
- Emendas de bancada (ADR-0187): de 2019 em diante, 2.515 linhas de 28 códigos de autor. De 7102 a 7128 são as 27 bancadas, na ordem das siglas, com o nome sem acento. O código restante é "S/I", em linhas de 2019 e 2020. Validado em 2026-12-24.
- Desde 2022, toda emenda individual tem código de emenda e código de autor. Linhas anteriores trazem "Sem informação" no código.
- O autor vem só por código e nome. O nome muda de grafia entre linhas do mesmo código, e a emenda de ex-parlamentar indicada por outro aparece como "NOVO (EX-PARLAMENTAR ANTIGO, NOS TERMOS ...)".
- No arquivo de favorecidos, a pessoa física vem com nome e documento mascarado (181.588 linhas). A leitura só conta e soma essas linhas (ADR-0159).
- `EmendasParlamentares_PorFavorecido.csv` (ADR-0159): uma linha por emenda, mês e favorecido. Colunas usadas: `Código da Emenda`, `Tipo de Emenda`, `Ano/Mês`, `Código do Favorecido`, `Favorecido`, `Natureza Jurídica`, `Tipo Favorecido`, `UF Favorecido`, `Município Favorecido` e `Valor Recebido`. O código da emenda tem 12 algarismos: ano do orçamento, código do autor e número.
- `Tipo Favorecido` é "Pessoa Jurídica", "Pessoa Fisica", "Unidade Gestora" (órgão federal, com código no lugar do CNPJ) ou "Sem informação". A UF ausente vem como "-1".
- O dicionário de dados, em `portaldatransparencia.gov.br/pagina-interna/603482-dicionario-de-dados-emendas-parlamentares`, responde 405 com verificação humana. O significado de `Valor Recebido` não foi validado nele: apoia-se na conta com `Valor Pago` e `Valor Restos A Pagar Pagos` (ADR-0159).
- `apoiamento-emendas-parlamentares-documentos/{ano}` (ADR-0186): um ZIP por orçamento, de 2020 a 2026, com 0,1 a 1,3 MB. Redireciona para `dadosabertos-download.cgu.gov.br`. `/UNICO` responde 403. Validado em 2026-12-24.
- O ZIP traz `{ano}_ApoiamentoEmendasParlamentares.csv`, ISO-8859-1, separador `;`: uma linha por empenho e apoiador. São 58.554 empenhos em 122.704 linhas. `RP8` é emenda de comissão, e `RP9`, de relator.
- Segundo a página do Portal, os dados vêm do Congresso Nacional, pelo plano de trabalho homologado pelo STF na ADPF 854, com atualização semanal.
- O código do apoiador é o do autor nas emendas individuais em 599 de 645 casos. Dois "apoiadores" são comissões (5041 e 6006).
- O arquivo cobre parte do valor. Nas emendas de relator, cerca de 18% em 2020, 24% em 2021 e 12% em 2022. Nas de comissão, 83% em 2023 e 97% em 2024.
- O apoio foi informado em 2025 ou 2026, também o dos orçamentos antigos. O Congresso explica em `congressonacional.leg.br/apoioemendas` que, nos orçamentos até 2023, o parlamentar indica as emendas que contam com o seu apoio para a continuidade da execução.
- Um empenho chega a 204 apoiadores. Em 988 empenhos, o valor cancelado é maior que o empenhado. Em 169, todos os apoios foram retirados.
- A página de cada empenho no Portal responde com verificação humana. O endereço dela não foi validado, e o site não aponta para ela.

### `cgu-eagendas`: e-Agendas

- Arquivo: `https://dadosabertos-download.cgu.gov.br/dados_e-agendas/dados_e-agendas.zip` (205 MB, 48 CSVs mensais, atualização mensal).
- CSV em UTF-8, separador vírgula.
- Limitação: setembro de 2026 não tem nenhum registro com cargo "Presidente da República". A agenda presidencial não está nesta base.

### `planalto-agenda`: agenda do Presidente da República

- URL: `https://www.gov.br/planalto/pt-br/acompanhe-o-planalto/agenda-do-presidente-da-republica`, que redireciona para a pasta do mandato vigente (`agenda-do-presidente-da-republica-lula/agenda-do-presidente-da-republica`).
- Só HTML, uma página por dia: `{base}/{AAAA-MM-DD}` (200 com agenda; 404 sem agenda publicada). A semana corrente aparece na página principal com `data-day`. Não há API.
- Estrutura por compromisso: `item-compromisso`, `compromisso-inicio` (`09h30`), `compromisso-fim` opcional, `compromisso-titulo`, `compromisso-participantes` (lista), `compromisso-local` e link `vcal_view`. Igual em 2022 e 2026.
- Mandato de 2019 a 2023: as páginas saíram do ar; o Internet Archive tem capturas por dia (`web.archive.org/web/{AAAAMMDD}120000id_/{url}`), conferido em 2026-11-02. O archive.org responde 429 a chamadas rápidas: a coleta espera 4 s entre chamadas.
- Decisão revista pelo ADR-0011: coleta automática da página de cada dia, com o endereço base na regra de mandato. Contribuição manual com snapshot continua aceita.

### `planalto-legislacao`: legislação no Planalto

- URL: `https://www.planalto.gov.br/ccivil_03/`
- A conexão foi encerrada pelo servidor (`Connection reset by peer`) a partir do ambiente de validação.
- O texto arquivado no Wayback Machine continua legível. Exemplo usado: EC 111/2021, snapshot de 2026-10-23.
- Os atos normativos da POC vêm de `senado-api` (`/legislacao` e `/materia/vetos`).

### `dou`: Diário Oficial da União

- URL: `https://www.in.gov.br/leiturajornal` (HTML, 200).
- Fora da POC. A página de dados abertos da Imprensa Nacional responde 200 e não foi avaliada a fundo.

### `normas-leg`: Portal Normas

- URL: `https://normas.leg.br/?urn={urn}`. Responde 200.
- Serve de link humano para o texto das normas listadas pela `senado-api`.

### Fontes T1 genéricas

- `t1-site-mandato`: site oficial do mandato ou do gabinete. Referência para conferir o domínio: perfil do parlamentar na casa legislativa (`https://www.camara.leg.br/deputados/quem-sao`, 200).
- `t1-site-partido`: site oficial do partido. Referência: lista de partidos do TSE (`https://www.tse.jus.br/partidos/partidos-registrados-no-tse`), que responde 403 ao User-Agent do projeto. A revisão confere no navegador.
- Registro de fonte T1 sempre aparece com o rótulo "declaração do próprio político".
- A URL de origem não precisa estar no domínio de `url_base` (`dominio_livre: true`). A revisão humana confere o domínio.

### Fontes T2

- `base-dos-dados` (`https://basedosdados.org`): responde 200. Consultas exigem conta. Não usada na POC.
- `querido-diario` (`https://api.queridodiario.ok.org.br`): falha de handshake TLS com o cliente local (LibreSSL 3.3.6). O site responde 302. Revalidar com outro cliente.
- `serenata` (`https://github.com/okfn-brasil/serenata-de-amor`): repositório ativo, último push em 2024-01-31, sem atualização frequente. Serve de referência de método.

## Governadores: portais estaduais

Na POC, o perfil de governador vem do TSE e traz dois links oficiais da UF: o portal da transparência e o diário oficial.
Gastos e agenda por estado ficam para a fase 2, com um adaptador por estado.
Todas as 54 URLs responderam ao User-Agent do projeto em 2026-10-30.
Nenhum site bloqueou o cliente.

| UF | id | Tipo | Nome | URL | HTTP | Observação |
|---|---|---|---|---|---|---|
| AC | `ac-diario-oficial` | diário oficial | Diário Oficial do Estado do Acre | https://diario.ac.gov.br/ | 200 |  |
| AC | `ac-transparencia` | transparência | Portal de Transparência do Estado do Acre | https://transparencia.ac.gov.br/ | 200 |  |
| AL | `al-diario-oficial` | diário oficial | Diário Oficial do Estado de Alagoas | https://diario.imprensaoficial.al.gov.br/ | 200 | aplicação exige JavaScript |
| AL | `al-transparencia` | transparência | Portal da Transparência de Alagoas | https://transparencia.al.gov.br/ | 200 |  |
| AM | `am-diario-oficial` | diário oficial | Diário Oficial do Estado do Amazonas | https://diario.imprensaoficial.am.gov.br/ | 200 |  |
| AM | `am-transparencia` | transparência | Portal da Transparência do Governo do Estado do Amazonas | https://www.transparencia.am.gov.br/ | 200 |  |
| AP | `ap-diario-oficial` | diário oficial | Diário Oficial do Estado do Amapá | https://diofe.portal.ap.gov.br/ | 200 | endereço antigo diariooficial.ap.gov.br não resolve DNS |
| AP | `ap-transparencia` | transparência | Portal da Transparência do Governo do Estado do Amapá | https://www.transparencia.ap.gov.br/ | 200 |  |
| BA | `ba-diario-oficial` | diário oficial | Diário Oficial do Estado da Bahia | https://dool.egba.ba.gov.br/ | 200 |  |
| BA | `ba-transparencia` | transparência | Transparência Bahia | https://www.transparencia.ba.gov.br/ | 200 |  |
| CE | `ce-diario-oficial` | diário oficial | Diário Oficial do Estado do Ceará | https://www.ce.gov.br/diario-oficial/ | 200 | página do DOE no portal do governo |
| CE | `ce-transparencia` | transparência | Ceará Transparente | https://cearatransparente.ce.gov.br/ | 200 | transparencia.ce.gov.br respondeu 502; URL linkada por ce.gov.br |
| DF | `df-diario-oficial` | diário oficial | Diário Oficial do Distrito Federal (DODF) | https://www.dodf.df.gov.br/ | 202 | GET responde 202 com o conteúdo do DODF |
| DF | `df-transparencia` | transparência | Portal da Transparência do Distrito Federal | https://www.transparencia.df.gov.br/ | 200 |  |
| ES | `es-diario-oficial` | diário oficial | Diário Oficial do Estado do Espírito Santo | https://ioes.dio.es.gov.br/ | 200 |  |
| ES | `es-transparencia` | transparência | Portal da Transparência do Espírito Santo | https://transparencia.es.gov.br/ | 200 |  |
| GO | `go-diario-oficial` | diário oficial | Diário Oficial do Estado de Goiás | https://diariooficial.abc.go.gov.br/ | 200 |  |
| GO | `go-transparencia` | transparência | Transparência Goiás | https://transparencia.go.gov.br/ | 200 |  |
| MA | `ma-diario-oficial` | diário oficial | Diário Oficial do Estado do Maranhão (DOEMA) | https://diariooficial.ma.gov.br/ | 200 |  |
| MA | `ma-transparencia` | transparência | Portal da Transparência do Maranhão | https://www.transparencia.ma.gov.br/ | 200 |  |
| MG | `mg-diario-oficial` | diário oficial | Diário Oficial de Minas Gerais (Jornal Minas Gerais) | https://www.jornalminasgerais.mg.gov.br/ | 200 |  |
| MG | `mg-transparencia` | transparência | Portal da Transparência de Minas Gerais | https://www.transparencia.mg.gov.br/ | 200 |  |
| MS | `ms-diario-oficial` | diário oficial | Diário Oficial do Estado de Mato Grosso do Sul | https://www.diariooficial.ms.gov.br/ | 200 | endereço antigo spdo.ms.gov.br não resolve DNS |
| MS | `ms-transparencia` | transparência | Portal da Transparência de Mato Grosso do Sul | https://www.transparencia.ms.gov.br/ | 200 |  |
| MT | `mt-diario-oficial` | diário oficial | Diário Oficial do Estado de Mato Grosso (IOMAT) | https://www.iomat.mt.gov.br/ | 200 |  |
| MT | `mt-transparencia` | transparência | Portal da Transparência de Mato Grosso | https://www.transparencia.mt.gov.br/ | 200 |  |
| PA | `pa-diario-oficial` | diário oficial | Diário Oficial do Estado do Pará (IOEPA) | https://www.ioepa.com.br/portal/ | 200 | domínio próprio (ioepa.com.br); a raiz redireciona para HTTP |
| PA | `pa-transparencia` | transparência | Portal da Transparência do Pará | https://www.sistemas.pa.gov.br/portaltransparencia/ | 200 | transparencia.pa.gov.br tem certificado TLS expirado; URL linkada por pa.gov.br |
| PB | `pb-diario-oficial` | diário oficial | Diário Oficial do Estado da Paraíba | https://auniao.pb.gov.br/servicos/doe | 200 |  |
| PB | `pb-transparencia` | transparência | Portal da Transparência da Paraíba | https://transparencia.pb.gov.br/ | 200 |  |
| PE | `pe-diario-oficial` | diário oficial | Diário Oficial do Estado de Pernambuco | https://diariooficial.cepe.com.br/ | 200 | domínio próprio (cepe.com.br) |
| PE | `pe-transparencia` | transparência | Portal da Transparência de Pernambuco | https://transparencia.pe.gov.br/ | 200 |  |
| PI | `pi-diario-oficial` | diário oficial | Diário Oficial do Estado do Piauí | https://www.diario.pi.gov.br/ | 200 |  |
| PI | `pi-transparencia` | transparência | Portal da Transparência do Piauí | https://transparencia.pi.gov.br/ | 200 |  |
| PR | `pr-diario-oficial` | diário oficial | Diário Oficial do Estado do Paraná | https://dioe.pr.gov.br/ | 200 |  |
| PR | `pr-transparencia` | transparência | Portal da Transparência do Paraná | https://www.transparencia.pr.gov.br/ | 200 |  |
| RJ | `rj-diario-oficial` | diário oficial | Diário Oficial do Estado do Rio de Janeiro (IOERJ) | https://www.ioerj.com.br/ | 200 | domínio próprio (ioerj.com.br) |
| RJ | `rj-transparencia` | transparência | Portal da Transparência do Estado do Rio de Janeiro | https://www.transparencia.rj.gov.br/ | 200 |  |
| RN | `rn-diario-oficial` | diário oficial | Diário Oficial do Estado do Rio Grande do Norte | https://www.diariooficial.rn.gov.br/dei/dorn3/ | 200 | a raiz redireciona para HTTP com 404; URL do sistema em HTTPS |
| RN | `rn-transparencia` | transparência | Portal da Transparência do Rio Grande do Norte | https://www.transparencia.rn.gov.br/ | 200 |  |
| RO | `ro-diario-oficial` | diário oficial | Diário Oficial do Estado de Rondônia (DIOF) | https://diof.ro.gov.br/ | 200 |  |
| RO | `ro-transparencia` | transparência | Portal da Transparência de Rondônia | https://transparencia.ro.gov.br/ | 200 |  |
| RR | `rr-diario-oficial` | diário oficial | Diário Oficial do Estado de Roraima | https://www.imprensaoficial.rr.gov.br/ | 200 |  |
| RR | `rr-transparencia` | transparência | Portal de Transparência do Estado de Roraima | https://transparencia.rr.gov.br/ | 200 |  |
| RS | `rs-diario-oficial` | diário oficial | Diário Oficial do Estado do Rio Grande do Sul | https://www.diariooficial.rs.gov.br/ | 200 |  |
| RS | `rs-transparencia` | transparência | Portal da Transparência do Rio Grande do Sul | https://www.transparencia.rs.gov.br/ | 200 |  |
| SC | `sc-diario-oficial` | diário oficial | Diário Oficial do Estado de Santa Catarina | https://portal.doe.sea.sc.gov.br/ | 200 | redireciona por JavaScript para caminho versionado |
| SC | `sc-transparencia` | transparência | Portal da Transparência do Poder Executivo de Santa Catarina | https://www.transparencia.sc.gov.br/ | 200 |  |
| SE | `se-diario-oficial` | diário oficial | Diário Oficial do Estado de Sergipe | https://iose.se.gov.br/diario-oficial | 200 | IOSE, sucessora da Segrase (domínio antigo sem DNS) |
| SE | `se-transparencia` | transparência | Portal da Transparência de Sergipe | https://www.transparencia.se.gov.br/ | 200 |  |
| SP | `sp-diario-oficial` | diário oficial | Diário Oficial do Estado de São Paulo | https://doe.sp.gov.br/ | 200 |  |
| SP | `sp-transparencia` | transparência | Portal da Transparência do Estado de São Paulo | https://www.transparencia.sp.gov.br/ | 200 |  |
| TO | `to-diario-oficial` | diário oficial | Diário Oficial do Estado do Tocantins | https://diariooficial.to.gov.br/ | 200 | PDFs servidos por doe.to.gov.br (raiz responde 403) |
| TO | `to-transparencia` | transparência | Portal da Transparência do Tocantins | https://transparencia.to.gov.br/ | 200 | aplicação exige JavaScript; www falha no TLS |

## Sucessão nos governos estaduais (ADR-0074)

Fontes de primeira parte para a posse do vice no governo e a renúncia do titular em 2026.
Os diários oficiais desses estados não têm snapshot no Internet Archive, e em vários deles a posse não sai publicada.
Validação em 2026-11-21: as páginas citadas responderam 200, e cada trecho citado foi conferido no snapshot.

| id | Fonte | Nível | Formato | Status | Validado em |
|---|---|---|---|---|---|
| `almt-noticias` | Notícias da Secretaria de Comunicação Social da ALMT (`https://www.al.mt.gov.br/midia/texto/`) | T0 | HTML | validado | 2026-11-21 |
| `pb-auniao-noticias` | Notícias de A União, jornal oficial da Paraíba (`https://auniao.pb.gov.br/noticias/`) | T0 | HTML | validado | 2026-11-21 |
| `ac-agencia-noticias` | Agência de Notícias do Acre (`https://agencia.ac.gov.br/`) | T0 | HTML | validado | 2026-11-21 |
| `es-governo-noticias` | Notícias do governo do Espírito Santo (`https://www.es.gov.br/Noticia/`) | T0 | HTML | validado | 2026-11-21 |

Não validado com snapshot:

- AM: Diário Oficial Eletrônico da Aleam, edições extras 2420 a 2422 (`https://www.aleam.gov.br/wp-content/uploads/2026/04/`), com as cartas de renúncia e o termo de assunção do governador interino. O termo traz RG e filiação: não citar esse trecho. O servidor respondeu 503 à captura do Internet Archive em 2026-11-21. No lugar, a contribuição cita o expediente do Diário Oficial do Estado (`am-diario-oficial`), edições de 2026-04-01 e 2026-04-06, que têm snapshot.
- MT: IOMAT, publicação do ATO nº 647/2026 (`https://www.iomat.mt.gov.br/apifront/portal/edicoes/publicacoes_ver_conteudo/1821838`).
- PB: Diário do Poder Legislativo nº 9.107, de 2026-04-02 (`https://www.al.pb.leg.br/wp-content/uploads/2026/04/DPL-02.04.2026.pdf`).
- MG: o Jornal Minas Gerais só entrega as edições por uma API com token. Não há URL estável de publicação.

### Sucessão de 2022 em São Paulo e no Rio Grande do Sul (ADR-0097)

Validação em 2026-11-28: as páginas citadas responderam 200, e cada trecho citado foi conferido no snapshot e na página atual.

| id | Fonte | Nível | Formato | Status | Validado em |
|---|---|---|---|---|---|
| `alesp-noticias` | Notícias da Alesp (`https://www.al.sp.gov.br/noticia/`) | T0 | HTML | validado | 2026-11-28 |
| `alrs-portal` | Portal da Assembleia do Rio Grande do Sul (`https://ww4.al.rs.gov.br/`) | T0 | HTML | validado | 2026-11-28 |

- São Paulo: notícia de 2022-04-01 (`https://www.al.sp.gov.br/noticia/?id=436383`), com snapshot de 2022-04-08.
- Rio Grande do Sul: notícia de 2022-03-31 (`https://ww4.al.rs.gov.br/noticia/327906`). O snapshot, de 2022-08-02, é da mesma matéria no endereço anterior do portal (`https://www.al.rs.gov.br/eleicoes/DetalheAgencia/tabid/789/IdMateria/327906/Default.aspx`), que hoje responde 500.
- Assinatura dos decretos de São Paulo nos dias da troca: `https://www.al.sp.gov.br/repositorio/legislacao/decreto/2022/decreto-66622-31.03.2022.html` (João Doria) e `.../decreto-66625-01.04.2022.html` (Rodrigo Garcia).
- Não validado com snapshot: a notícia do governo paulista (`www.saopaulo.sp.gov.br/spnoticias/`), que recusa cliente automatizado, e o endereço atual da notícia gaúcha.

### Sucessão de 2022 no Piauí (ADR-0194)

Validação em 2026-12-31: as páginas citadas responderam 200, e cada trecho citado foi conferido no snapshot e na página atual.

| id | Fonte | Nível | Formato | Status | Validado em |
|---|---|---|---|---|---|
| `alepi-noticias` | Notícias da Assembleia Legislativa do Piauí (`https://www.al.pi.leg.br/comunicacao/noticias/`) | T0 | HTML | validado | 2026-12-31 |

- Renúncia: notícia de 2022-03-31 (`https://www.al.pi.leg.br/comunicacao/noticias/wellington-dias-entrega-renuncia-do-cargo-de-governador-a-assembleia`), com snapshot de 2025-09-13.
- Posse: notícia de 2022-03-31 (`https://www.al.pi.leg.br/comunicacao/noticias/assembleia-legislativa-da-posse-a-regina-sousa-como-governadora-do-piaui`), com snapshot de 2025-09-13. O texto diz "na manhã desta quinta-feira", sem o dia do mês.
- As duas páginas trazem a data de publicação e a da última modificação: 31/03/2022.
- O rodapé do portal declara a licença Creative Commons 4.0, com atribuição e compartilhamento pela mesma licença.
- Assinatura dos decretos nos dias da troca, lida no arquivo de cada um no LEGIBUS: os nº 20.814 e nº 20.816, de 2022-03-29, trazem a de Wellington Dias; o nº 20.854, de 2022-03-31, e o nº 20.856, de 2022-04-01, a de Regina Sousa.
- O Decreto nº 20.895, de 2022-04-06, diz que "a Vice-Governadora sucedeu o Governador do Estado".
- Não levantado: se o Diário Oficial de 2022-03-31 publica a posse, e a notícia do governo do estado.

### Sucessão de 2026 no Distrito Federal (ADR-0098)

Validação em 2026-11-28: a página citada respondeu 200, e o trecho citado foi conferido no snapshot e na página atual.

- Fonte: `cldf-portal`, o portal da Câmara Legislativa (`https://www.cl.df.gov.br/`), que já estava na allowlist.
- Notícia de 2026-03-30 (`https://www.cl.df.gov.br/-/celina-leao-toma-posse-como-governadora-do-distrito-federal`), com snapshot de 2026-04-14.
- A notícia diz a posse, em 2026-03-30, e a renúncia do titular, em 2026-03-28, no prazo de desincompatibilização.
- Assinatura dos decretos nos dias da troca, no SINJ-DF: o Decreto nº 48.441, de 2026-03-27 (Ibaneis Rocha), e o nº 48.442, de 2026-03-30 (Celina Leão).
- O arquivo de candidaturas de 2026 do TSE não traz candidatura de Ibaneis Rocha. A contribuição não diz que ele concorreu.
- Não validado com snapshot: a edição do Diário Oficial do Distrito Federal com a renúncia.

### Sucessão no Rio de Janeiro, em Roraima e em Alagoas (ADR-0103)

Validação em 2026-12-03: as páginas citadas responderam 200 ao User-Agent do projeto, e cada trecho citado foi conferido no snapshot e na página atual.

| id | Fonte | Nível | Formato | Status | Validado em |
|---|---|---|---|---|---|
| `stf-noticias` | Notícias do Supremo Tribunal Federal (`https://noticias.stf.jus.br/`) | T0 | HTML | validado | 2026-12-03 |
| `alerr-noticias` | Notícias da Assembleia Legislativa de Roraima (`https://al.rr.leg.br/`) | T0 | HTML | validado | 2026-12-03 |

- Rio de Janeiro, renúncia do governador: notícia do STF de 2026-04-08 (`https://noticias.stf.jus.br/postsnoticias/stf-vai-decidir-forma-de-eleicao-para-mandato-tampao-de-governador-do-rio-de-janeiro/`), com snapshot do mesmo dia.
- Rio de Janeiro, renúncia do vice: notícia da Alerj de 2025-05-21 (`https://www.alerj.rj.gov.br/Visualizar/Noticia/76016`), com snapshot de 2025-05-22.
- Rio de Janeiro, posse de 2021: notícia da Alerj de 2021-05-01 (`https://www.alerj.rj.gov.br/Visualizar/Noticia/50489`), com snapshot do mesmo dia.
- O portal da Alerj só responde ao cliente que guarda os cookies. Sem eles, redireciona sem fim.
- Roraima, posse do vice: notícia da Assembleia de 2026-03-27, com snapshot de 2026-03-28. No SAPL da Assembleia, a matéria 18989 (Mensagem Governamental nº 24, de 2026-03-27) comunica a renúncia.
- Roraima, governador interino: notícia da Assembleia de 2026-04-30, com snapshot de 2026-05-11.
- Alagoas: matéria 15978 do SAPL da Assembleia (`https://sapl.al.al.leg.br/api/materia/materialegislativa/15978/`), o Ofício nº 65 de 2026, com snapshot de 2026-12-03.
- Não validado com snapshot: o Diário Oficial de Alagoas e a Lei Complementar nº 383 de Roraima.

## Piloto municipal

Prefeitura e câmara de vereadores de Campinas (SP), código IBGE 3509502.
Validação em 2026-10-31, com o User-Agent do projeto e intervalo de 2,5 s ou mais por domínio.
Nenhum servidor bloqueou o cliente.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `campinas-camara-sapl` | Câmara Municipal, SAPL (API REST) | T0 | JSON e PDF | nenhuma | validado | 2026-10-31 |
| `campinas-camara-transparencia` | Câmara Municipal, portal da transparência (API interna) | T0 | JSON | nenhuma | validado com limitação | 2026-10-31 |
| `campinas-camara-diario-oficial` | Câmara Municipal, Diário Oficial do Legislativo | T0 | HTML com JSON embutido | nenhuma | validado com limitação | 2026-10-31 |
| `campinas-camara-agenda-presidencia` | Câmara Municipal, agenda da Presidência | T0 | HTML | nenhuma | validado com limitação | 2026-10-31 |
| `campinas-pmc-diario-oficial` | Prefeitura, Diário Oficial do Município | T0 | JSON (índice) e PDF | nenhuma | validado com limitação | 2026-10-31 |
| `campinas-pmc-biblioteca-juridica` | Prefeitura, Biblioteca Jurídica (legislação municipal) | T0 | HTML (iso-8859-1) | nenhuma | validado com limitação | 2026-10-31 |
| `campinas-pmc-transparencia` | Prefeitura, portal da transparência | T0 | página e API JSON | chave `x-api-key` | não validado | 2026-10-31 |
| `tce-sp-transparencia-api` | TCE-SP, API de despesas e receitas dos municípios | T0 | JSON | nenhuma | validado com limitação | 2026-10-31 |
| `tce-sp-conjunto-dados` | TCE-SP, arquivos anuais de despesas e receitas | T0 | CSV latin-1 em ZIP | nenhuma | validado com limitação | 2026-10-31 |

As eleições municipais vêm de `tse-cdn`: `consulta_cand_2024.zip` (61,7 MiB) e `consulta_cand_2020.zip` (81,4 MiB).
Em 2024, o município (`SG_UE` 62910) tem 1 prefeito, 1 vice-prefeito e 33 vereadores eleitos, todos no 1º turno.

### `campinas-camara-sapl`: SAPL da Câmara Municipal

- URL base: `https://sapl.campinas.sp.leg.br/api/`. A raiz lista 133 endpoints.
- Endpoints validados com resposta 200:
  - `parlamentares/legislatura/`: 19 legislaturas. A vigente é a 19ª, de 2025-01-01 a 2028-12-31.
  - `parlamentares/mandato/?legislatura=19`: 38 mandatos, com `data_inicio_mandato`, `data_fim_mandato`, `titular` e `tipo_afastamento`. Cobre suplente que assumiu.
  - `parlamentares/parlamentar/?ativo=True`: 33 ativos, 327 no total.
  - `parlamentares/filiacao/`: partido com data de filiação e de desfiliação.
  - `sessao/votoparlamentar/?parlamentar={id}&votacao__gte={registro}`: votos individuais, 130.617 no total. O filtro por registro de votação restringe à legislatura vigente.
  - `sessao/registrovotacao/?ordem__gte={ordem}` e `?expediente__gte={expediente}`: registro de cada votação, com `ordem` ou `expediente` e o resultado em `__str__`.
  - `sessao/ordemdia/?sessao_plenaria={id}` e `sessao/expedientemateria/?sessao_plenaria={id}`: itens votados de cada sessão, com `data_ordem` e matéria em `__str__`.
  - `sessao/sessaoplenaria/`: lista inteira (2.102 sessões em 2026-11-01), com `data_inicio`, `hora_inicio`, `tipo`, `numero` e `legislatura_numero`.
  - `sessao/sessaoplenariapresenca/?parlamentar={id}&sessao_plenaria__gte={sessao}`: presença em sessão. `sessao/presencaordemdia/` traz a presença na ordem do dia.
  - `materia/materialegislativa/?autores={autor}&ano={ano}`: matérias de autoria. `materia/tipomaterialegislativa/` dá sigla e descrição de cada tipo. `base/autor/?object_id={id}` liga o parlamentar ao autor. A consulta traz também a comissão de mesmo `object_id`: vale o autor do tipo "Parlamentar" em `base/tipoautor/` (ADR-0120).
  - `materia/materialegislativa/?tipo={tipo}&ano={ano}&numero__gte={número}&o=numero`: a matéria de cada votação nominal, de qualquer autor (ADR-0151). Sem `o=numero`, a lista vem em ordem decrescente.
  - `base/autor/?page_size=100&page={n}`: cadastro de autores da casa, com `nome`, `tipo` e `object_id`. Dá o nome de cada autor da matéria votada, que só vem pelo número (ADR-0155). Em 2026-12-22, 405 autores em 5 consultas.
  - `materia/anexada/?materia_anexada__gte={id}&o=materia_anexada_id`: a matéria principal de cada emenda ou substitutivo, em `__str__` ("Principal: ... - Anexada: ..."). `data_desanexacao` diz quando a ligação acabou.
  - `norma/normajuridica/?ano={ano}&tipo={tipo}`: 58.068 normas. Tipos usados: 1 (lei), 2 (lei complementar) e 4 (decreto). Traz `data`, `numero`, `ementa` e `texto_integral` (PDF). Página: `/norma/{id}`.
  - `comissoes/participacao/?parlamentar={id}`, `comissoes/composicao/?periodo={id}`, `comissoes/comissao/`, `comissoes/periodo/` e `comissoes/cargocomissao/`: comissões. A lista geral de composição pagina de forma instável (330 únicos em 335); por período cabe numa página.
  - `sessao/orador/` e `sessao/oradorexpediente/`, com `?parlamentar=` e `sessao_plenaria__gte`: ordem e tempo de fala.
- Limitações e armadilhas:
  - De 2 a 6 s por chamada. Não declara limite de taxa.
  - Pagina com `page` e `page_size`, no máximo 100 por página. `sessaoplenaria` ignora `page_size` e devolve a lista inteira, inclusive sessões futuras.
  - Filtro booleano exige `True`: `ativo=true` responde 400.
  - Filtros de intervalo valem em campos diretos (`data_ordem__gte`) e em chaves (`votacao__gte`, `sessao_plenaria__gte`, `ordem__gte`). Filtro por relação indireta (`sessao_plenaria__legislatura`) e `ordering` são ignorados em silêncio.
  - `ordemdia` e `expedientemateria` vêm ordenados por data, com empate instável: a mesma lista paginada repete e omite itens entre páginas (136 de 1.754 em 2026-11-01). Por isso os itens são coletados por sessão, numa página só.
  - `materia/materialegislativa?autores=` não vem por id nem por data: a matéria nova entra no meio da lista e desloca as seguintes de página. Página renovada sozinha perde a matéria que mudou de página e repete a que voltou.
  - Por isso as páginas de cada lista renovam todas na mesma execução: no dia de rodízio da lista, ou já, quando as cópias em cache são de coletas com mais de 12 horas de diferença. O item repetido em duas páginas entra uma vez (ADR-0067).
  - Em 2026-11-15, com um dia de rodízio por página, o site tinha 351 proposições e 22 presenças repetidas nos 50 perfis, e faltavam proposições da fonte.
  - `votoparlamentar` não traz `ordem` nem `expediente`, e `data_hora` vem nula ou com a data da migração do sistema (2024-01-04). A data do voto vem do item votado: voto -> `votacao` (registro) -> `ordem` ou `expediente` -> `data_ordem`. Em 2 das 1.053 votações de 2026-11-15, o item trazia uma data anterior à sessão, num dia sem sessão: nesses casos vale a data da sessão.
  - `autoria.autor` aponta para `base/autor`, e não para o parlamentar. A ligação é por `autor.object_id`.
  - Discursos: só ordem e tempo do orador. `url_discurso` vem vazio.
  - Não há chave comum com o TSE: o vínculo é por nome, partido e legislatura.
  - Dados descartados na ingestão: telefone e e-mail de gabinete.
- Volume da coleta: cerca de 1.500 chamadas na primeira carga da legislatura (itens votados de 253 sessões, registros, votos, presenças, falas e matérias de 38 vereadores), em cerca de 10 minutos. Depois, renovação semanal em rodízio.

### `campinas-camara-transparencia`: portal da transparência da Câmara Municipal

- URL base: `https://transparencia.campinas.sp.leg.br/api/v1/`. API interna da página, sem documentação.
- Endpoints validados com resposta 200 (lidos do script da página em 2026-11-01):
  - `portal/vereadores/filtro_vereador_ativo_inativo/?status=True` (e `False`): traz `id`, `idSAPL` e `idAutoriaSAPL`, a ponte com o SAPL.
  - `despesas-parlamentares-e-administrativas/despesas-com-{categoria}-por-vereador/filtro-por-vereador-ano/?vereador={id}&ano={ano}`, com `categoria` em `combustivel`, `material-de-escritorio`, `reprografia` e `correspondencia`. `.../anos/?vereador={id}` lista os anos com lançamento.
  - `despesas-parlamentares-e-administrativas/hospedagens-e-viagens-parlamentares/por-ano/?ano={ano}`: viagens de todos os vereadores, com `valor_hospedagem` e `valor_passagens`.
- Limitações e armadilhas:
  - Pode mudar sem aviso.
  - Não há verba de gabinete nem ressarcimento.
  - "Ativo" não é "em exercício": o exercício vem do mandato no SAPL.
  - Valores vêm como texto, com ponto decimal (`"137.15"`).
  - Combustível e material de escritório trazem `custo_total`. Reprografia e correspondência trazem só quantidade.
  - Não há fornecedor, CNPJ nem documento fiscal.
  - `viagens-de-parlamentares/por-ano/` respondeu 404 em 2026-11-01.

### `campinas-camara-diario-oficial` e `campinas-camara-agenda-presidencia`

- Diário Oficial do Legislativo: `https://diario.campinas.sp.leg.br/`, com o texto integral em JSON embutido na página. Sem API formal; os filtros não estão confirmados.
- Agenda da Presidência: `https://www.campinas.sp.leg.br/comunicacao/agenda-de-eventos-da-presidencia`. Só em HTML; o iCalendar responde sem eventos. Cobre só o presidente da Câmara.

### Fontes da Prefeitura

- `campinas-pmc-diario-oficial`: índice em `https://portal-adm.campinas.sp.gov.br/api/v2/publicacoes-dom`, de 1995 a 2026, e edições em PDF. API interna, sem documentação. Sem texto estruturado.
- `campinas-pmc-biblioteca-juridica`: `https://bibliotecajuridica.campinas.sp.gov.br/`. Busca por POST, resultado em HTML iso-8859-1.
- `campinas-pmc-transparencia`: a API responde 401 sem a chave `x-api-key`. A página usa uma chave no navegador. Não usamos essa chave: o acesso deve ser pedido à Prefeitura.

### `tce-sp-transparencia-api` e `tce-sp-conjunto-dados`: Tribunal de Contas do Estado de São Paulo

- API: `https://transparencia.tce.sp.gov.br/api/json/`. `municipios`, `despesas/{municipio}/{ano}/{mes}` e `receitas/{municipio}/{ano}/{mes}`.
- Arquivos anuais: `https://transparencia.tce.sp.gov.br/conjunto-de-dados`, de 2008 a 2025, do estado inteiro (`despesas-2025.zip` tem 1,96 GiB).
- Uso no projeto (ADR-0008): bloco `despesas_executivo` do prefeito, com o valor pago pelo órgão da administração direta, somado por mês. Nenhum lançamento individual é publicado.
- Campos da resposta: `orgao`, `mes`, `evento` (`Empenhado`, `Valor Liquidado`, `Valor Pago`, `Anulação`, `Reforço`), `nr_empenho`, `id_fornecedor`, `nm_fornecedor`, `dt_emissao_despesa` e `vl_despesa` (texto com vírgula decimal).
- Limitações e armadilhas:
  - Um mês por resposta, de 3 a 8 MB, sem paginação. Defasagem de cerca de 2 meses: em 2026-11-01, outubro e setembro de 2026 responderam lista vazia.
  - Identifica só o órgão: não separa o gabinete do prefeito nem o vereador.
  - Os eventos contábeis são etapas da mesma despesa. Somar eventos diferentes conta o mesmo gasto mais de uma vez.
  - Valores em texto, com formatos diferentes na despesa e na receita.
  - Fornecedor pessoa física aparece com parte do CPF. O dado não entra no site.
  - Os dados são declarados pelo próprio município.

### Lacunas do piloto

- A Prefeitura não tem portal de dados abertos.
- Não há agenda oficial do prefeito publicada.
- Não há registro estruturado de exercício ou licença do prefeito.
- Despesas do gabinete do prefeito e diárias do Executivo não estão abertas. Pedido por LAI sugerido.

## Assembleia Legislativa do Estado de São Paulo (ALESP)

Poder Legislativo do Estado de São Paulo (ADR-0013).
Validação em 2026-11-03, com o User-Agent do projeto.
Nenhum servidor bloqueou o cliente.
Em 2026-11-28, os arquivos de dados abertos passaram ao portal novo da ALESP, com outro endereço e outros nomes de campo (ADR-0094). Validado da rede do mantenedor.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `alesp-deputados` | ALESP, portal de parlamentares e API REST | T0 | JSON | nenhuma | validado | 2026-11-28 |
| `alesp-despesas` | ALESP, despesas de gabinete | T0 | XML | nenhuma | validado com limitação | 2026-11-28 |
| `alesp-comissoes` | ALESP, comissões e membros | T0 | JSON | nenhuma | validado | 2026-11-28 |
| `alesp-comissoes-reunioes` | ALESP, reuniões de comissões permanentes | T0 | JSON | nenhuma | validado | 2026-11-28 |
| `alesp-comissoes-votacoes` | ALESP, votações em comissões permanentes | T0 | XML | nenhuma | validado com limitação | 2026-11-28 |
| `alesp-comissoes-presenca` | ALESP, presença nas reuniões de comissão | T0 | XML | nenhuma | validado com limitação | 2026-11-28 |
| `alesp-proposituras` | ALESP, proposituras e autores | T0 | XML | nenhuma | validado com limitação | 2026-11-28 |
| `alesp-sessoes` | ALESP, sessões plenárias e pautas | T0 | JSON e PDF | nenhuma | validado com limitação | 2026-11-28 |
| `alesp-plenario-votacoes` | ALESP, votações nominais do plenário | T0 | JSON e PDF | nenhuma | validado com limitação | 2026-11-28 |
| `alesp-plenario-presenca` | ALESP, presença nas sessões plenárias | T0 | JSON | nenhuma | validado com limitação | 2026-12-03 |
| `alesp-legislacao` | ALESP, legislação estadual | T0 | HTML | nenhuma | validado | 2026-11-19 |

### Portal de dados abertos da ALESP (ADR-0094)

- Portal: `https://dadosabertos.al.sp.gov.br/` (CKAN 2.11.3), com 29 conjuntos em quatro grupos. A API do CKAN lista os conjuntos em `/api/3/action/package_search`.
- Arquivos: `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/{arquivo}.xml` e `.../output/json/{arquivo}.json`.
- Documentação de cada conjunto: `https://www3.al.sp.gov.br/repositorio/dados-abertos/documentacao/datasets.html?id={conjunto}`.
- O portal avisa que, desde 2026-10-16, os arquivos são gerados pela API de dados abertos, com outros nomes de elemento.
- Os arquivos são gerados todo dia. Em 2026-11-28, entre 10:00 e 10:12 UTC.
- Licença no rodapé do portal: Creative Commons Attribution, sem versão. Os conjuntos não trazem o campo de licença preenchido.
- O repositório anterior, `https://www.al.sp.gov.br/repositorioDados/`, responde 503 em todos os arquivos desde 2026-11-17. A última captura boa do projeto é de 2026-11-12.
- O host responde ao runner do GitHub desde a execução do `dados` de 2026-11-28 (46176766065), sem falha. Em 2026-11-28, o host e a API do processo legislativo também responderam 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.

### `alesp-deputados`: parlamentares da ALESP

- URL base da API REST: `https://legis-api-portal-prd.al.sp.gov.br/`
- Endpoints validados com resposta 200:
  - `/parlamentar-portal/todos`: lista todos os parlamentares históricos com `idParlamentar`, `nuMatricula`, `txNomeParlamentar`, `txFoto`, `isEmExercicio` e `listaLegislaturas` (153 deputados na 19ª e 20ª legislaturas).
  - `/parlamentar-portal/detalhes/{matricula}`: detalhes biográficos, partido, áreas de atuação e base eleitoral.
  - `/lista-presenca-parlamentar/{matricula}/{mes}/{ano}`: presenças em plenário por mês e ano.
- O arquivo `deputados.xml` do portal de dados abertos traz os 94 deputados em exercício, com telefone, e-mail e dia do aniversário. O ETL não o coleta mais: os outros arquivos já trazem a matrícula (ADR-0094).
- Identificador no projeto: `alesp-{matricula}` (ADR-0013).
- O detalhe traz cada mandato em `listaMandatos`, com `dtInicio` e `dtTermino`. O mandato publicado tem esse período: o suplente que assumiu duas vezes tem dois mandatos, e quem saiu antes do fim tem o mandato encerrado. Sem a lista ou sem a data, vale o período da legislatura. A fonte não diz quem é titular (ADR-0118).
- Em 2026-12-03, 104 dos 153 detalhes traziam as datas na 20ª legislatura, e dois deputados tinham mais de um mandato nela.
- Dados descartados na ingestão: telefone, sala e e-mail institucional do gabinete.

### `alesp-despesas`: despesas com verba de gabinete

- URL base: `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/despesas.xml`
- Arquivo único de 207 MB, com as despesas mensais de todos os deputados desde 2002: 623.212 lançamentos em 2026-11-28.
- Campos do XML: `id`, `ano`, `matricula`, `mes`, `valor`, `cpf`, `cnpj`, `deputado`, `tipo`, `tipoFornecedor`, `fornecedor`.
- O `id` do lançamento é único no arquivo.
- Limitações e privacidade de dados:
  - O campo `cpf` traz o CPF do fornecedor pessoa física: 5.721 lançamentos desde 2022. Em 256 lançamentos, o nome do fornecedor traz uma sequência com formato de CPF.
  - O ETL tira o CPF, do campo e do nome, antes de gravar o cache (`Alesp.recortarDespesa`). Do documento, só o CNPJ de 14 dígitos fica.
  - O cache guarda os lançamentos de 2022 em diante, compactados: 3 MB.
  - O arquivo é lido em fluxo, sem carregar na memória.

### `alesp-comissoes`, `alesp-comissoes-votacoes` e `alesp-comissoes-presenca`: comissões permanentes

- Comissões e membros: `https://legis-api-portal-prd.al.sp.gov.br/colegiado-ocupacao/todos` (JSON), com o papel e o período de cada ocupação.
- Reuniões: `https://legis-api-portal-prd.al.sp.gov.br/colegiado/reunioes?ano={ano}&page={página}&size=500` (JSON). Cada ano cabe numa página: de 211 a 442 reuniões. Campos usados: `idReuniao` e `dtReuniao`, a data e a hora locais.
- Votações: `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/votacoes-comissoes.xml` (49 MB, 212.028 votos). Campos: `idReuniao`, `idComissao`, `idProcesso`, `idDeputado`, `deputado` e `voto`.
- O campo `idDeputado` traz a matrícula do deputado. Conferido: os 57.110 votos de 2022 em diante têm matrícula que existe na API de parlamentares.
- O campo `TipoVoto` saiu do arquivo. O voto padronizado sai do começo do texto do voto (ADR-0094).
- O arquivo `reunioes-comissoes.xml` do portal de dados abertos não é usado. Ele dá a data da reunião como instante em UTC, sem o fuso: 9 reuniões da noite, com 93 votos desde 2022, sairiam com o dia seguinte.
- Conferido: as 375 reuniões com voto desde 2022 estão na API, e o dia dela é o mesmo que o site já publicava.
- O arquivo traz só o voto sobre propositura.
- Presença: `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/presenca-comissoes.xml` (8,5 MB, 28.674 registros desde 2006). Campos: `idReuniao`, `idComissao`, `idPauta`, `idDeputado` (a matrícula), `deputado`, `siglaComissao` e `dataReuniao`, em UTC (ADR-0100).
- O arquivo de presença lista só quem esteve presente. Na reunião conjunta, repete o deputado em cada comissão.
- Das 688 reuniões realizadas desde 2022 na API, 557 têm presença no arquivo: 550 das 576 de comissão permanente e 7 das 112 de CPI ou comissão especial.
- Na API, o campo `parlamentaresPresentes` das reuniões vem vazio.

### `alesp-proposituras` e `alesp-sessoes`: proposituras e plenário

- URLs base:
  - `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/proposituras.xml` (144 MB, 443.458 proposituras)
  - `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/autores.xml` (75 MB, 391.489 registros)
  - `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/tramitacao.xml` (603 MB, 2.467.091 andamentos)
  - `https://legis-api-portal-prd.al.sp.gov.br/votacao/{ano}`
  - `https://legis-api-portal-prd.al.sp.gov.br/sessoes-plenarias/`
- Campos de `proposituras.xml`: `idDocumento`, `ementa`, `nroLegislativo`, `anoLegislativo`, `idNatureza` e `dtPublicacao` (dd/mm/aaaa). O recorte guarda a ementa das proposituras de 2022 em diante e das que foram votadas em comissão, de qualquer ano (ADR-0150).
- Campos de `autores.xml`: `idProcesso`, `idAutor`, `idAutoria`, `nomeAutor`, `tipoAutor` e `tipoAutoria`. O `idAutor` do deputado é a matrícula. O recorte guarda a autoria de deputado, sem o nome, e, na propositura votada, todos os autores com o nome (ADR-0155).
- Nos dados de 2022 em diante, `tipoAutor` vem "D" nos deputados, "P" em Governador, Mesa Diretora, Tribunal de Justiça e outros órgãos, e "C" nas comissões. Só o deputado tem `idAutor`.
- Campos de `tramitacao.xml`: `idTramitacao`, `idProcesso`, `descricao`, `data` (em UTC) e `nrOrdem`. A situação da proposição é o texto do último andamento, pelo `nrOrdem` (ADR-0100).
- Dois textos da tramitação são avisos do sistema e não contam como andamento: "Esta propositura tramita exclusivamente no Alesp Sem Papel…" e "O presente processo foi convertido para o formato digital…".
- `tramitacao-atual.xml` traz só os últimos meses. O ETL usa o arquivo completo.
- Limitações:
  - A documentação da fonte não explica `tipoAutor` nem `tipoAutoria`. O conjunto se descreve como "autores e apoiadores". O ETL trata `tipoAutoria` "A" como autor e deixa "S" de fora (ADR-0094).
  - `proposituras.xml` não traz o Requerimento a Comissão (natureza 1000000003).
  - Matérias votadas em plenário estão abertas em JSON, mas os votos nominais individuais dos deputados em plenário saem só no relatório do painel, em PDF (`urlArquivoPrincipal`). A fonte `alesp-plenario-votacoes` lê o relatório (ver abaixo).
  - Conferido em 2026-11-28: `/votacao/{ano}` lista 36 votações nominais em 2022, 35 em 2023, 41 em 2024, 39 em 2025 e 12 em 2026, cada uma com o PDF. `/sessoes-plenarias/{id}/votacoes` repete a lista da sessão, sem os votos. Nenhum conjunto do portal de dados abertos traz voto de plenário.
  - A presença em plenário está na API, por deputado e mês. A fonte `alesp-plenario-presenca` a lê (ver abaixo).

### `alesp-plenario-votacoes`: votações nominais do plenário

- URLs base:
  - `https://legis-api-portal-prd.al.sp.gov.br/votacao/{ano}`: lista das votações nominais do ano, em JSON. A fonte inclui votação em ano fechado: a de 2024-04-16 entrou na lista de 2024 depois de 2026-11-30. A lista de ano fechado renova uma vez por semana (ADR-0123).
  - `https://www.al.sp.gov.br/repositorio/ementario/votacoes/{arquivo}.pdf`: relatório do painel de cada votação, pelo campo `urlArquivoPrincipal` da lista.
  - `https://www.al.sp.gov.br/legis/docs/{ano}/{mês}/{dia}/{número}.pdf`: pasta do relatório da votação de 2026-12-01, do mesmo gerador. A coleta aceita o relatório de qualquer pasta do host (ADR-0122).
- Campos da lista: `idSessao`, `tipoSessao`, `dataSessao`, `tituloSessao`, `descricao`, `idTipoProposicao` (a mesma tabela de `idNatureza`), `numeroProposicao`, `anoProposicao`, `ementaProposicao`, `resultadoVotacao` e `urlArquivoPrincipal`.
- O relatório: 161 dos 163 desde 2022 saem do FortesReport (PDF 1.2), numa página, com o conteúdo sem compressão e em WinAnsi. A tabela tem duas colunas de deputados, com marca (L, G ou P), nome, partido e voto. O pé traz os totais e o resultado (ADR-0102).
- Valores do voto: Sim, Não, Abstenção, Obstrução, Licenciado e "---" (sem voto registrado). A marca P é a do presidente da sessão.
- Conferido em 2026-11-28: nos 161 relatórios, a contagem das linhas bate com os totais impressos. Os 2 restantes, das eleições da Mesa de 2023-03-15 e 2025-03-15, são PDF 1.7, de outro gerador.
- O host dos relatórios respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha. Responde ao runner do GitHub: a execução do `dados` de 2026-11-30 baixou os relatórios sem falha.
- Limitações:
  - O relatório traz só o nome. 17 grafias diferentes da do perfil ficam numa tabela fixa. "Patrícia Bezerra" (PSDB, 2022, 24 votos) fica sem perfil.
  - O significado das marcas L e G não está no relatório.
  - Votação simbólica não tem relatório.
  - A licença não está declarada.

### `alesp-plenario-presenca`: presença nas sessões plenárias

- URL base: `https://legis-api-portal-prd.al.sp.gov.br/lista-presenca-parlamentar/{matrícula}/{mês}/{ano}`, com o mês em dois dígitos. JSON, sem autenticação. Validação em 2026-12-03.
- A API publica a própria documentação em `/v3/api-docs` (OpenAPI).
- Página pública: `https://www.al.sp.gov.br/deputado/presenca-plenario?matriculaDeputado={matrícula}`. Ela mostra a mesma lista, com o texto da API, e não traz legenda das situações.
- A lista traz todas as sessões do mês: `idSessaoPlenaria`, `tituloSessaoPlenaria`, `data` (dd/mm/aaaa), `dataDiaSemana` e `situacao`. Mês sem mandato ou ainda não publicado vem como lista vazia, com 200.
- Em 2026-12-03, novembro de 2026 ainda vinha vazio em todos os deputados, e outubro estava publicado.
- Não há consulta por sessão. `/lista-presenca-parlamentar/parlamentares` e `/lista-presenca-parlamentar/mesesAnosMandatosParlamentar/{id}` dão os deputados e os meses.
- Situações em 523 listas de cinco meses, de 2022 a 2026 (13.355 registros): "Presente" (5.722), "Sessão não Deliberativa - com quórum regimental para abertura da sessão" (5.413), "Justificada" (816), "Licença-Saúde" (502), "Ausência em Sessão Extraordinária" (300), "Em Comissão de Representação" (260), "Afastamento temporário de exercente de mandato eletivo para cargo em comissão" (195), "Licença de Interesse Particular, sem remuneração" (50), "Não Justificada" (35), "A Serviço do Poder Legislativo" (23), "Licença Maternidade" (23), "Em Audiência Pública" (10), "Em Comissão Parlamentar de Inquérito" (4) e "Licença Para Missão Cultural/Diplomática" (2).
- Dados descartados na coleta: a licença e o motivo dela, o afastamento, a missão oficial e a sessão não deliberativa. O cache guarda só presença e ausência.
- O título dá o tipo: "Sessão Ordinária", "Sessão Extraordinária", as duas do "Período Adicional" ou "Reunião". A reunião é a sessão que não abriu: a ementa da 7ª e a da 9ª de 2026 dizem "número insuficiente para a abertura dos trabalhos".
- Conferido em 2026-12-03, na coleta completa (6.331 listas): fevereiro de 2022 vem vazio em todos os deputados. Janeiro e julho também, salvo três sessões em julho de 2025 e doze em julho de 2026.

### `alesp-legislacao`: legislação estadual

- URL base: `https://www.al.sp.gov.br/repositorio/legislacao`.
- Uso: a regra de posse de deputado estadual em `contrib/mandatos.yaml` (ADR-0070) cita a Constituição do Estado compilada, em `constituicao/1989/compilacao-constituicao-0-05.10.1989.html`.
- Validação em 2026-11-19: a página respondeu 200, com o texto do art. 9º, § 2º, e do ADCT, art. 1º-A, na redação da Emenda Constitucional nº 47/2019. No mesmo dia, o repositório de dados abertos respondia 503.
- O texto compilado traz as redações anteriores no mesmo documento. A regra cita a redação vigente e o snapshot do Internet Archive de 2026-10-02.

## Constituições estaduais (ADR-0070)

Fontes da regra de posse de deputado estadual em `contrib/mandatos.yaml`.
Cada regra cita o dispositivo da posse e o snapshot do Internet Archive em que o texto foi conferido, literalmente, em 2026-11-19.
Um acervo local de legislação serviu para achar o dispositivo e o endereço oficial.

| id | Fonte | Formato | Status | Snapshot |
|---|---|---|---|---|
| `constituicao-ac` | Governo do Estado do Acre | HTML | validado | 2026-10-18 |
| `constituicao-al` | Assembleia Legislativa de Alagoas (SAPL) | PDF | validado | 2026-11-19 |
| `aleam-regimento` | Assembleia Legislativa do Amazonas (SAPL), Regimento Interno | PDF | validado | 2026-11-19 |
| `constituicao-ap` | Assembleia Legislativa do Amapá | PDF | validado | 2026-01-21 |
| `constituicao-ba` | Governo do Estado da Bahia (LegislaBahia) | HTML | validado | 2026-10-17 |
| `constituicao-ce` | Assembleia Legislativa do Ceará | PDF | validado | 2026-11-19 |
| `lei-organica-df` | Governo do Distrito Federal (SINJ-DF), Lei Orgânica | HTML | validado | 2026-11-19 |
| `constituicao-es` | Assembleia Legislativa do Espírito Santo | HTML | validado | 2025-05-12 |
| `constituicao-go` | Governo do Estado de Goiás (Casa Civil) | PDF | validado | 2025-08-01 |
| `constituicao-ma` | Assembleia Legislativa do Maranhão | PDF | validado | 2025-07-31 |
| `almg-regimento` | Assembleia Legislativa de Minas Gerais, Regimento Interno | HTML | validado com limitação: o Internet Archive não alcança a ALMG a pedido | 2026-11-12 |
| `constituicao-ms` | Governo do Estado de Mato Grosso do Sul | HTML | validado | 2026-11-19 |
| `constituicao-mt` | Assembleia Legislativa de Mato Grosso | PDF | validado com limitação: o endereço respondeu 404 | 2026-10-23 |
| `constituicao-pa` | Assembleia Legislativa do Pará | PDF | validado com limitação: o endereço respondeu 500 | 2026-05-17 |
| `constituicao-pb` | Assembleia Legislativa da Paraíba | PDF | validado | 2026-11-19 |
| `constituicao-pe` | Assembleia Legislativa de Pernambuco | HTML | validado | 2026-10-16 |
| `constituicao-pi` | Assembleia Legislativa do Piauí (SAPL) | HTML | validado | 2026-11-19 |
| `constituicao-pr` | Governo do Estado do Paraná (Casa Civil) | HTML | validado | 2026-11-19 |
| `constituicao-rj` | Governo do Estado do Rio de Janeiro (Secretaria de Fazenda), cópia do texto compilado da ALERJ | PDF | validado com limitação: a ALERJ não respondeu, e o site da Fazenda recusou a conexão | 2025-05-09 |
| `constituicao-rn` | Assembleia Legislativa do Rio Grande do Norte | PDF | validado | 2026-08-08 |
| `constituicao-ro` | Assembleia Legislativa de Rondônia (SAPL) | PDF | validado | 2026-11-19 |
| `constituicao-rr` | Assembleia Legislativa de Roraima (SAPL) | HTML | validado | 2025-10-29 |
| `constituicao-rs` | Assembleia Legislativa do Rio Grande do Sul | HTML | validado | 2023-09-28 |
| `constituicao-sc` | Assembleia Legislativa de Santa Catarina | HTML | validado | 2026-07-13 |
| `constituicao-se` | Assembleia Legislativa de Sergipe | HTML | validado | 2026-04-23 |
| `constituicao-to` | Assembleia Legislativa do Tocantins | PDF | validado | 2026-11-19 |

- Os snapshots de 2026-11-19 foram capturados a pedido do projeto, porque a fonte não tinha snapshot ou o snapshot guardava só a página, sem o texto.
- Os endereços oficiais responderam em 2026-11-19, exceto os de MT (404) e PA (500).
- No PI, o SAPL marca como desativada a redação de 2008 do § 4º. A regra cita a redação vigente.
- No PR, a visualização compilada da Casa Civil traz só a redação vigente. Em GO, o PDF compilado traz todas as redações do art. 16, § 3º, e todas fixam 1º de fevereiro; na camada de texto, o ordinal sai como a letra o.
- AL, MA e PR têm, em outros endereços, cópias que não vêm de quem publica a norma (polícia militar, universidade e secretaria de ciência e tecnologia). As regras citam a assembleia (AL e MA) e a Casa Civil (PR).
- No AM, a Constituição não fixa a data da posse, e a regra cita o Regimento Interno da ALEAM (art. 4º). A captura do PDF falhou duas vezes e deu certo na terceira, em 2026-11-19.
- Em MG, a Constituição fixa uma janela, de 1º a 15 de fevereiro, e a regra cita o Regimento Interno da ALMG (arts. 3º e 5º). A captura a pedido falhou (HTTP 520 e 523), porque a ALMG recusa conexão de fora do Brasil; a regra cita o snapshot que o Internet Archive fez em 2026-11-12, com o texto literal.
- No RJ, a base de textos da ALERJ não respondeu em 2026-11-19 e 2026-11-20, e o Internet Archive não guardou o art. 107 dela. A regra cita a cópia do texto compilado da ALERJ, com as notas dela, publicada pela Secretaria de Fazenda do estado, pelo snapshot de 2025-05-09. O PDF traz a redação original do § 3º ("a partir de 1º de janeiro"), questionada no STF, e a vigente, da Emenda Constitucional nº 06/1994 ("a partir de 1º de fevereiro"). Quando a base da ALERJ voltar, a regra passa a citá-la.
- No DF, a regra cita o texto compilado da Lei Orgânica no SINJ-DF, art. 66, na redação da Emenda à Lei Orgânica nº 135, de 11/11/2026. O SINJ mostra tachadas as redações anteriores: 1º de janeiro (original) e 6 de janeiro em incisos (Emenda à Lei Orgânica nº 131/2024).

## Governo do Estado de São Paulo (Executivo Estadual)

Poder Executivo do Estado de São Paulo (ADR-0014).
Validação em 2026-11-03, com o User-Agent do projeto.
Nenhum servidor bloqueou o cliente.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `sp-agendas` | Plataforma SP-Agendas (SGGD) | T0 | JSON e XLSX | nenhuma | validado com limitação (não coletada) | 2026-12-03 |
| `sp-transparencia` | Portal da Transparência do Estado de São Paulo | T0 | HTML | nenhuma | validado com limitação (não coletada) | 2026-12-03 |
| `sp-diario-oficial` | Diário Oficial do Estado de São Paulo | T0 | HTML e PDF | nenhuma | validado | 2026-11-03 |
| `sp-legislacao` | Normas da base de legislação da ALESP | T0 | XML | nenhuma | validado | 2026-11-28 |

### `sp-agendas`: compromissos de autoridades do Executivo paulista (não coletada)

- URL base: `https://spagendas.sp.gov.br/`
- Regulamentação: Decreto Estadual nº 69.475, sistema eletrônico de integridade e transparência da Secretaria de Gestão e Governo Digital (SGGD).
- A plataforma não traz o governador. Conferido em 2026-12-03:
  - `/Home/GetCargosPorOrgao?orgaoId=...` do Gabinete do Governador lista o cargo "GOVERNADOR";
  - `/Home/BuscarAgentes?orgaoId=...&cargoId=...` com esse cargo devolve uma lista vazia; sem o cargo, devolve uma pessoa, que não é o governador;
  - `/Home/Exportar?dataInicial=...&dataFinal=...` devolve um XLSX com as autoridades de todos os órgãos, sem o cargo. Nenhuma linha é do governador.
- O projeto deixou de coletar a fonte e retirou a agenda do perfil (ADR-0115).
- O servidor não tem `robots.txt` (HTTP 404 em 2026-12-03).

### `sp-transparencia`: despesas do Executivo estadual (não coletada)

- URL base: `https://www.transparencia.sp.gov.br/Despesas`
- A página responde 200. O endereço `/Despesas/ExportarCsv` responde HTTP 405 ao GET. A exportação não foi validada.
- O projeto nunca coletou despesas desta fonte (ADR-0115).

### `sp-legislacao`: atos normativos e decretos do Governador

- URL base: `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/normas.xml`, no portal de dados abertos da ALESP (ADR-0094).
- Arquivo único de 113 MB, com as 181.286 normas da base de legislação da ALESP, desde 1835. Gerado todo dia.
- Campos do XML: `data`, `ementa`, `idNorma`, `numero`, `complemento`, `idTipo`, `promulg`, `situacao`, `urlFicha`, a publicação no Diário Oficial e a propositura de origem.
- Filtragem no projeto: normas com `promulg` "E" (Poder Executivo) a partir de 2022, cobrindo decretos (`DEC`, `idTipo` 3), leis ordinárias (`LEI`, `idTipo` 9) e leis complementares (`LCP`, `idTipo` 2).
- O cache guarda só as normas que entram, compactadas: 0,3 MB.
- O arquivo anterior, `legislacao_normas.zip`, repetia normas. O novo traz cada norma uma vez.

## Governo do Estado de Pernambuco (Executivo Estadual)

Poder Executivo do Estado de Pernambuco (ADR-0089).
Validação em 2026-11-21, com o User-Agent do projeto, numa rede no Brasil.
O runner do GitHub, fora do país, não completa a conexão (execução de 2026-11-23). A fonte vem da semente da coleta local (ADR-0034 e ADR-0091).

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `alepe-legislacao` | Sistema de legislação estadual da Alepe | T0 | HTML | nenhuma | validado com limitação | 2026-11-21 |

### `alepe-legislacao`: decretos do Governador

- Lista: `https://legis.alepe.pe.gov.br/lista.aspx?tiponorma=6&ano={AAAA}`, uma página por ano com todos os decretos do Executivo (cerca de 9 MB e 30 s em 2025, com 2.167 decretos).
- Cada linha: "Decreto do Executivo n° 60.155", "Publicada no DOE dd/mm/AAAA", a ementa e o link do texto (`texto.aspx?id=...`).
- A data é a da publicação no Diário Oficial. Quatro decretos de 2025 saem sem publicação na lista e ficam de fora.

## Governo do Estado de Santa Catarina (Executivo Estadual)

Poder Executivo do Estado de Santa Catarina (ADR-0093).
Validação em 2026-11-23, com um cliente genérico, numa rede no Brasil.
O portal responde ao runner do GitHub: a execução do `dados` de 2026-11-24 baixou as 42 páginas em 18 s, sem falha.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `alesc-legislacao` | Pesquisa da legislação estadual da ALESC | T0 | HTML | nenhuma | validado com limitação | 2026-11-23 |
| `sc-despesa-dados-abertos` | Despesa do Portal da Transparência, arquivos mensais de dados abertos | T0 | CSV em ZIP | nenhuma | validado com limitação | 2026-12-14 |

### `alesc-legislacao`: decretos do Governador

- Pesquisa: `https://leis.alesc.sc.gov.br/executivo?tipo_ato_normativo=Decreto%20Executivo&ano={AAAA}&sort=data_asc&pageSize=50&page={n}`. A Procuradoria-Geral do Estado aponta essa pesquisa para os decretos do Chefe do Poder Executivo.
- O filtro de tipo é a descrição ("Decreto Executivo"). Com o código do tipo (16), a pesquisa volta vazia.
- O resultado vem dentro da página, nos dados que o site manda ao navegador (`self.__next_f.push`): o objeto `resultadoPesquisa`, com `pagination` (`totalItems`, `hasMoreItems`, `maxItems`) e `entries`.
- Cada ato: `ato-normativo:id` (o da página `/ato-normativo/executivo/{id}`), `ato-normativo:numero`, `ato-normativo:ano`, `ato-normativo:data-ato-normativo`, `cm:title`, `cm:description` (a ementa), `ato-normativo:tema` e `ato-normativo:tipo-ato-normativo`.
- Em 2026-11-23: 531 decretos em 2022, 304 em 2023, 282 em 2024, 485 em 2025 e 397 em 2026. Cada página leva menos de 1 s.
- O número recomeça a cada governo: 1.662 a 2.400 em 2022; 1 a 1.821 de 2023 a 2026. A base não traz todos os números da faixa.
- Outros tipos na mesma pesquisa, não coletados: Decreto-Lei, Instrução Normativa, Medida Provisória e Resolução.

### `sc-despesa-dados-abertos`: despesa do Executivo catarinense

Validação em 2026-12-14, com o User-Agent do projeto, numa rede no Brasil (ADR-0137).
Não validado: se o servidor de arquivos responde ao runner do GitHub, fora do país.

- Um ZIP por mês: `https://arquivos.transparencia.sc.gov.br/transparenciasc/dados-abertos/despesa/{AAAA}/despesa_{AAAA}_{MM}.zip`. O de outubro de 2026 tem 7 MB e saiu em 2026-11-07.
- Dentro, um CSV de cerca de 185 MB, em ISO-8859-1, separado por ponto e vírgula, com 60 colunas. O nome da entrada usa barra invertida.
- Cada linha é uma combinação de classificações do mês: órgão, unidade gestora, função, ação, fonte, elemento e credor, com dotação, empenhado, liquidado e pago. O arquivo só traz o Poder Executivo.
- Campos usados: `Ano`, `Nro Mês`, `Poder`, `Código Órgão`, `Órgão` e `Vl Pago Orçamentário`. O credor nunca é lido.
- É o movimento do mês, não o acumulado: em outubro de 2026, R$ 3,95 bilhões pagos, em 46.694 linhas com pagamento.
- Os textos vêm com espaços até a largura da coluna.
- Nome do órgão: os arquivos de 2022 trazem o nome do momento. Os de 2023 em diante escrevem o histórico ("2009, 2010: Nome antigo; 2011, ...: Nome novo"), cortado em 150 caracteres. Em outubro de 2026, o nome atual de três órgãos sumiu no corte (códigos 16000, 26000 e 54000). O ETL usa o nome inteiro do mês mais próximo (ADR-0137).
- Texto com ponto e vírgula vem entre aspas, como o nome de subação com histórico. Quase toda linha tem um: o leitor precisa respeitar as aspas.
- Sem `robots.txt` no servidor de arquivos (404, em 2026-12-14).
- O portal (`www.transparencia.sc.gov.br`) não respondeu em 60 s em 2026-12-14. O ETL não depende dele.

## Governo do Estado de Mato Grosso do Sul (Executivo Estadual)

Poder Executivo do Estado de Mato Grosso do Sul (ADR-0095).
Validação em 2026-11-28, com um cliente genérico e com o cliente do projeto, numa rede no Brasil.
A base responde ao runner do GitHub: nas execuções agendadas do `dados` de 2026-11-29 a 2026-12-01, `fetch executivoms` baixou 4 arquivos e leu 8 do cache, sem falha. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `ms-legislacao` | Base de legislação do Governo de Mato Grosso do Sul | T0 | XML | nenhuma | validado | 2026-11-28 |

### `ms-legislacao`: decretos do Governador

- Base: `https://aacpdappls.net.ms.gov.br/appls/legislacao/secoge/govato.nsf` ("Consultar Legislação", da Governadoria), em Lotus Domino.
- Visões usadas: `Decreto` (decretos numerados em sequência) e `DecretoE` (decretos "E", numerados a cada ano).
- Lista de anos: `{base}/{visão}?ReadViewEntries&Count=200`. Cada linha traz a posição (`position`), o ano (`wano`) e o total de decretos (`children`).
- Decretos de um ano: `{base}/{visão}?ReadViewEntries&Start={posição}&Expand={posição}&Count={total+1}`.
- Cada decreto: o identificador do documento (`unid`), o título (`wnumero`) e a ementa (`wementa`). O título traz o número e a data do ato.
- Documento: `{base}/{visão}/{unid}?OpenDocument`.
- Em 2026-11-28: 967 decretos numerados (230 em 2022, 280 em 2023, 187 em 2024, 179 em 2025 e 91 em 2026) e 545 decretos "E" (177, 130, 98, 47 e 93).
- A numeração dos decretos numerados é contínua, de 15.849 a 16.814, sem lacuna.
- Um decreto "E" de 2026 aparece também na visão dos numerados. O ETL fica com um.
- A base avisa que os textos são informativos e que vale o publicado no Diário Oficial.
- Outras visões da base, não coletadas: Lei Estadual, Lei Complementar, Emenda Constitucional, Decreto "E" Conjunto, Decreto-Lei, Resolução e Mensagem Vetada.

## Governo do Distrito Federal (Executivo Distrital)

Poder Executivo do Distrito Federal (ADR-0099).
Validação em 2026-11-28, com um cliente genérico e com o cliente do projeto, numa rede no Brasil.
Não validado: se o SINJ-DF responde ao runner do GitHub, fora do país. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
De 2026-11-29 a 2026-12-01, o host serviu o certificado do TCDF (`*.tc.df.gov.br`), e a coleta falhou na verificação, no runner e na rede do mantenedor. O ETL não desliga a verificação. Em 2026-12-01, o certificado próprio voltou (ADR-0099).

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `df-sinj` | Sistema Integrado de Normas Jurídicas do Distrito Federal (SINJ-DF) | T0 | JSON e HTML | nenhuma | validado | 2026-11-28 |

### `df-sinj`: decretos do Governador

- Sistema: `https://www.sinj.df.gov.br/sinj/`.
- Pesquisa: `{base}ashx/Datatable/ResultadoDePesquisaNormaDatatable.ashx?tipo_pesquisa=norma&ch_tipo_norma=27000000&nm_tipo_norma=Decreto&ano_assinatura={ano}&iDisplayStart={início}&iDisplayLength=500&sEcho=1`. Responde a GET, em JSON.
- Cada norma vem em `aaData[]._source`: a chave (`ch_norma`), o número (`nr_norma`), a data de assinatura (`dt_assinatura`, dd/mm/aaaa), a ementa (`ds_ementa`), a situação (`nm_situacao`) e as origens (`origens`, com `nm_orgao` e `sg_orgao`).
- O total do ano vem em `iTotalDisplayRecords`. A lista vem pela data, do mais novo ao mais antigo.
- Página da norma: `{base}Norma/{ch_norma}/Decreto_{número}_{dd_mm_aaaa}.html`. O sistema acha a norma pela chave.
- Em 2026-11-28: 1.202 decretos em 2022, 1.282 em 2023, 1.333 em 2024, 1.409 em 2025 e 1.686 em 2026.
- Origem: Gabinete do Governador (`GAG`), que passa a "Gabinete da Governadora" em abril de 2026. Seis decretos de janeiro de 2023 são do Gabinete de Intervenção Federal na Secretaria de Segurança Pública (`GIF-SSP`), com numeração própria. O ETL fica só com os do `GAG`.
- A numeração vai de 42.894 a 49.815, com 16 números fora das listas.
- O Decreto nº 44.230 está cadastrado com a data de 2022-02-13. O texto diz 13 de fevereiro de 2023.
- Cada norma avisa que o texto não substitui o publicado no Diário Oficial do Distrito Federal.

## Governo do Estado do Acre (Executivo Estadual)

Poder Executivo do Estado do Acre (ADR-0101).
Validação em 2026-11-28, com um cliente genérico e com o cliente do projeto, numa rede no Brasil.
O LEGIS responde ao runner do GitHub: nas execuções agendadas do `dados` de 2026-11-29 a 2026-12-01, `fetch executivoac` baixou o arquivo do dia, sem falha. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `ac-legis` | LEGIS, Portal da Legislação do Estado do Acre | T0 | HTML | nenhuma | validado com limitação | 2026-11-28 |

### `ac-legis`: decretos do Governador

- Portal: `https://legis.ac.gov.br/`.
- Página usada: `https://legis.ac.gov.br/principal/3`, a de decretos do menu. Responde a GET, com 12 MB, e traz todas as normas do portal, numa tabela por tipo.
- Tabela de decretos (`tbody_decretos`): em cada linha, o link `detalhar/{id}`, o título ("Decreto nº 11.975, de 05/11/2026"), a data de publicação no Diário Oficial e a ementa.
- Em 2026-11-28: 1.536 decretos na tabela, 721 de 2022 a 2026.
- O portal avisa que publica só os decretos normativos editados ou alterados depois de maio de 2020, sem os de pessoal.
- Da série principal de 2022 a 2026, de 10.967 a 11.975, a tabela tem 716 números: 71% da faixa.
- Os decretos conjuntos têm numeração própria, de 1 a 4. O ETL identifica cada decreto pelo `id` do portal.
- O portal avisa que tem natureza consultiva e não substitui o Diário Oficial do Estado.

## Governo do Estado do Paraná (Executivo Estadual)

Poder Executivo do Estado do Paraná (ADR-0108).
Validação em 2026-12-03, com um cliente genérico e com o cliente do projeto, numa rede no Brasil.
O portal responde ao runner do GitHub: em 2026-12-03, o `fetch executivopr` fez as 16 consultas em 4 min, sem falha. No mesmo dia, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e não respondeu à da Hetzner, na Alemanha.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `pr-legislacao` | Sistema Estadual de Legislação do Paraná, da Casa Civil | T0 | HTML | nenhuma | validado com limitação | 2026-12-03 |

### `pr-legislacao`: decretos do Governador

- Portal: `https://www.legislacao.pr.gov.br/legislacao/`.
- Lista usada: `listarAtosAno.do?action=listarAtos&anoAto={AAAA}&mesAto={m}`, com o tipo 11 (decreto) e o órgão 1100 (Poder Executivo). O mês vai de 1 a 12, e 13 traz o ano inteiro. Responde a GET, sem sessão, em HTML.
- O ano inteiro leva de 25 s a 54 s, com 2,4 MB a 3,8 MB. Um mês leva de 2 s a 3 s.
- Cada linha: o código do ato, a epígrafe ("Decreto 15959 - 1 de Dezembro de 2026"), a súmula e a data de publicação. A página diz quantos registros listou.
- Página do ato: `pesquisarAto.do?action=exibir&codAto={código}`.
- **O portal limita a taxa**: em 2026-12-03, depois de 19 consultas em um minuto, passou a responder 403, com "Acesso temporariamente bloqueado". O ETL faz uma consulta a cada 15 s. Nesse ritmo, a coleta completa do mesmo dia fez 16 consultas em 4 min, sem bloqueio.
- Campos descartados na coleta: as linhas de decreto de pessoal, com nome e às vezes RG de servidor. O cache guarda só os decretos que entram.
- O portal não tem `robots.txt` (404).

## Governo do Estado de Sergipe (Executivo Estadual)

Poder Executivo do Estado de Sergipe (ADR-0109).
Validação em 2026-12-03, com um cliente genérico e com o cliente do projeto, numa rede no Brasil.
A API não aceita conexão de parte das redes de fora do país: em 2026-12-03, as sondas do Globalping na Microsoft, nos EUA, e na Hetzner, na Alemanha, não conectaram, e a da AWS, nos EUA, recebeu 200. A fonte vem da semente da coleta local (ADR-0034).

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `se-legison` | LegisOn, portal da legislação do Estado de Sergipe | T0 | JSON | nenhuma | validado com limitação | 2026-12-03 |

### `se-legison`: decretos do Governador

- Portal: `https://legislacao.se.gov.br/`, uma aplicação em JavaScript. A página do ato é `decreto-numerado/{número}`.
- API do portal: `https://api.legislacao.se.gov.br/api/v1/public/acts?TypeAct=4&Year={AAAA}&Order=asc&Page={n}&Quantity=50`. O tipo 4 é "Decreto Numerado". A API devolve no máximo 50 por página, e o total vai no cabeçalho `x-pagination`.
- Cada item: `id`, `number`, `actType`, `actDate`, `publicationDate` e `summary`.
- Em 2026-12-03: 1.616 decretos numerados de 2022 a 2026 (232, 317, 372, 413 e 282 por ano). A numeração recomeçou em 2022. Um número tem letra ("400-A").
- Página além do fim e ano sem decreto respondem 200, com a lista vazia. Ano futuro responde 400.
- O arquivo do ato, em PDF, está em `/api/v1/public/act/details?Number={número}&ActTypeId=4`. O ETL não o lê. Serviu para conferir quem assina, numa amostra.
- A API é a do portal, sem documentação pública. O portal e a API não têm `robots.txt`.

## Governo do Estado do Rio Grande do Norte (Executivo Estadual)

Poder Executivo do Estado do Rio Grande do Norte (ADR-0110 e ADR-0176).
Validação em 2026-12-23, com o cliente do projeto, numa rede no Brasil.
O portal não aceita conexão de fora do país: em 2026-12-23, as sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha, não conectaram. A fonte vem da semente da coleta local (ADR-0034).

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `rn-gabinete-civil` | Documentos do Gabinete Civil do Rio Grande do Norte | T0 | HTML | nenhuma | validado com limitação | 2026-12-23 |

### `rn-gabinete-civil`: decretos normativos do Governador

- Pasta do ano: `https://www.gabinetecivil.rn.gov.br/documentos/Decretos%20Normativos/DECRETOS%20NORMATIVOS%20EM%20{ano}/`, com `?pagina={n}` a partir da segunda. São 25 documentos por página, do envio mais novo para o mais antigo.
- Cada documento: o título com número e data ("Decreto Normativo 32.388 de 30.12.2022"), a ementa na maioria, o arquivo (PDF, em geral) e o dia do envio ao portal.
- O dia do envio não é o da publicação: o mesmo documento foi reenviado até anos depois.
- O título é digitado à mão: cerca de 2% têm a data com erro ("24.03.3023"). A regra da data está no ADR-0176.
- A retificação entra na pasta como outro documento, com o número do decreto que corrige.
- A pasta de ano que não existe responde 200, sem documento.
- O `robots.txt` só fecha a área administrativa.
- Até 2026-12-23, a fonte era o acervo `http://adcon.rn.gov.br/ACERVO/gac/`, sem HTTPS. Ele parou no Decreto nº 36.028, de 2026-11-12.

## Governo do Estado de Rondônia (Executivo Estadual)

Poder Executivo do Estado de Rondônia (ADR-0125).
Validação em 2026-12-10, com um cliente genérico, numa rede no Brasil. Um pedido com os cabeçalhos do ETL e outro nome recebeu 200, com a resposta compactada.
Não validado: a coleta com o cliente do projeto.
Fora do país, a resposta é instável: em 2026-12-10, a sonda do Globalping na AWS, nos EUA, recebeu 200; das cinco na Microsoft, nos EUA, duas receberam 200 e três tiveram a conexão encerrada; a da Hetzner, na Alemanha, não resolveu o nome. A fonte vem da semente da coleta local (ADR-0034).

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `ro-consulegis` | Consulegis, sistema de consulta à legislação da Casa Civil | T0 | HTML | nenhuma | validado com limitação | 2026-12-10 |

### `ro-consulegis`: decretos numerados do Governador

- Sistema: `https://ditel.casacivil.ro.gov.br/cotel/Livros/`, da Diretoria Técnica Legislativa da Casa Civil. A página "Decreto Numerado" (`decnum.aspx`) dá acesso por ano, de 1981 a 2026.
- **O endereço da pasta, sem página, responde "Request Rejected"**, com status 200, a qualquer cliente. Foi a resposta à sondagem de 2026-11-28. As páginas respondem. O ETL pede só a lista de cada ano.
- Lista de um ano: `listdecnum.aspx?ano={AAAA}`, por GET e sem sessão. A lista inteira vem numa página, de 1,8 MB a 2,3 MB, e mais da metade é o estado do formulário.
- A página diz o total ("1149 resultado(s) encontrado(s)"). O ano sem decreto responde 200, com "Não foi encontrado nenhum registro".
- Cada registro: o título com número e data ("Decreto n. 32330, de 26-11-2026"), o arquivo, a ementa e o código do documento.
- Página do decreto: `detalhes.aspx?coddoc={código}`, com o tipo, a data, o número e o arquivo. Na página conferida, a publicação vem como "Sem Data de Publicação".
- Em 2026-12-10: 5.516 registros de 2022 a 2026 (980, 981, 1.160, 1.246 e 1.149 por ano), até 2026-11-26. Da faixa de 26.804 a 32.330, faltam 30 números.
- Onze decretos estão cadastrados duas vezes, com o mesmo número e a mesma data, e a ordem dos dois na lista varia. Três registros de 2025 são de teste, sem número.
- A série mistura decretos gerais e de pessoal. A ementa do decreto de pessoal não traz o nome da pessoa.
- O nome do arquivo varia ("D32330.pdf", "DEC29000 - COMPILADO.pdf", "D27684 REVOGADO.pdf"): cerca de 6% não seguem o padrão `D{número}.pdf`. O ETL não lê o arquivo. Serviu para conferir quem assina, numa amostra.
- O portal avisa que a base de decretos numerados ainda está sendo completada.
- O servidor não tem `robots.txt` (404).

## Governo do Estado do Tocantins (Executivo Estadual)

Poder Executivo do Estado do Tocantins (ADR-0126).
Validação em 2026-12-10, com um cliente genérico, numa rede no Brasil.
Não validado: a coleta com o cliente do projeto.
Fora do país, a resposta é instável: em 2026-12-10, das sondas do Globalping, as duas no Brasil receberam a página; das quatro na Microsoft, nos EUA, uma recebeu a página, uma recebeu a página de erro do acervo e duas receberam 404; a da AWS, nos EUA, e a da Hetzner, na Alemanha, receberam 404. A fonte vem da semente da coleta local (ADR-0034).

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `to-acervo-decretos` | Acervo Digital de Decretos, da Casa Civil | T0 | HTML | nenhuma | validado com limitação | 2026-12-10 |

### `to-acervo-decretos`: decretos numerados do Governador

- Sistema: `https://servicos.casacivil.to.gov.br/decretos/`, o "Acervo Digital de Decretos". A página de legislação da Casa Civil (`https://www.to.gov.br/casacivil/legislacao/7dzeoihj9bgu`) leva a ele.
- A página inicial mostra o último decreto, os dez mais recentes e a pesquisa, em duas abas: "Por Número" e "Por Conteúdo". A segunda tem o conteúdo, a data inicial e a data final.
- **A pesquisa é um formulário com o estado na sessão.** A página dá o cookie de sessão e o estado do formulário (`javax.faces.ViewState`). A pesquisa vai por POST ao mesmo endereço, com o estado da página anterior. Cada resposta traz o estado da pesquisa seguinte.
- Campos da pesquisa por período: `formulario:tabFiltro:dataInicial_input` e `formulario:tabFiltro:dataFinal_input` (dd/mm/aaaa), o botão "Buscar" da aba, `formulario:tabFiltro_activeIndex=1` e o estado. O nome do botão é gerado pela página (`formulario:tabFiltro:j_idt41` em 2026-12-10): o ETL lê o nome no formulário.
- A lista do período vem inteira numa página, de 100 kB a 120 kB, em cerca de 5 s. A página diz o total ("182 decretos encontrados!"). O período sem decreto responde "Nem um decreto encontrado!".
- **A pesquisa com o estado que não vale responde 200, com a página de erro do acervo** ("Página não encontrada!", "Erro 500"). A página sem pesquisa traz a lista vazia, sem o aviso do total.
- Cada registro: o título com número e data ("Decreto Nº 7.282, de 02/12/2026"), o link e a ementa.
- Página do decreto: `decreto/{número}`, com o número sem o ponto. Traz a edição do Diário Oficial, o arquivo e o texto, com a assinatura. O número que o acervo não tem responde 302.
- O endereço `decretos/decretos` é a entrada da área de administração, com login. O ETL não o pede.
- Em 2026-12-10: 672 registros de 2023 a 2026 (147, 160, 183 e 182 por ano), até 2026-12-02. Da faixa de 6.561 a 7.282, faltam 51 números: 15 de 2023, 2 de 2024 e 34 de 2026.
- Um registro repete um decreto com o número errado: "Decreto Nº 6.229, de 21/08/2024" é o Decreto nº 6.829. A página dele traz "DECRETO Nº 6.829", com a mesma ementa e a mesma edição do Diário Oficial.
- Os decretos numerados são normativos: crédito adicional, estrutura de órgão, regulamento, ponto facultativo, luto oficial. Na lista de 2023 a 2026, não há decreto de nomeação nem de exoneração. Um decreto de 2023 trata de uma pessoa: releva a penalidade de um oficial reformado.
- A lista não diz quem assinou. A página do decreto diz. De 2025-09-11 a 2025-12-03, 34 dos 41 decretos trazem a assinatura do vice-governador, no exercício do cargo. Os outros sete, de abertura de crédito, com data de 2025-12-01, trazem a do governador.
- A pesquisa por conteúdo acha o termo no texto do decreto. Serviu para achar os decretos que trazem "VICE-GOVERNADOR": 35 em 2022, 7 em 2023, nenhum em 2024, 22 em 2025 e 2 em 2026. Nem todo decreto assinado pelo vice traz o termo, e nem todo decreto com o termo foi assinado por ele.
- Os servidores não têm `robots.txt`: `www.to.gov.br/robots.txt` responde 404, e `servicos.casacivil.to.gov.br/robots.txt` responde 200, com a página de erro do acervo.

## Governo do Estado do Piauí (Executivo Estadual)

Poder Executivo do Estado do Piauí (ADR-0127).
Validação em 2026-12-10, com um cliente genérico, numa rede no Brasil.
Não validado: a coleta com o cliente do projeto.
De fora do país, a página e a consulta respondem: em 2026-12-10, as oito sondas do Globalping receberam 200 nas duas. Eram quatro na Microsoft e uma na AWS, nos EUA, uma na Hetzner, na Alemanha, e duas no Brasil. A fonte é coletada no CI.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `pi-legibus` | LEGIBUS, a base de legislação da Procuradoria-Geral do Estado | T0 | HTML | nenhuma | validado com limitação | 2026-12-10 |

### `pi-legibus`: decretos numerados do Governador

- Página: `https://www.pge.pi.gov.br/legislacao/`, o "LEGIBUS — Legislação do Estado do Piauí". A página diz que é um projeto da Procuradoria-Geral do Estado com a Diretoria de Assuntos Jurídicos.
- A página traz o formulário `alfresco-search-form`: a pasta (`folder`), o tipo de arquivo (`file_type`: `both`, `pdf` ou `doc`), o termo (`search_term`) e o tamanho da página (`page_size`: 30, 50, 100, 200 ou 300). Os campos ocultos são `page_id=3278`, `site=segov`, `submitted=1` e `_alfresco_search_nonce`, o token.
- Pastas: Constituição do Estado, Decretos (Diários Oficiais), Decretos Legislativos, Legislação Compilada, Legislação da PGE-PI, Leis, Leis Complementares, Medidas Provisórias e Resoluções CGFR. A dos decretos é `27232893-1202-421c-91df-411efeea5dc3`. Ela não tem arquivo do Word.
- **A pesquisa é um GET a `https://www.pge.pi.gov.br/wp-admin/admin-ajax.php`**, com `action=alfresco_search_results`, os campos do formulário e `page`. É o endereço que o script da página usa. A resposta é a tabela dos resultados, em HTML, e não vem compactada.
- **A pesquisa só responde com o token.** A página entrega o token a qualquer visitante, sem cookie, e o token lido numa rede vale em outra. Sem ele, a resposta é 200, com o aviso "A checagem de segurança falhou. Por favor, atualize a página e tente novamente."
- O termo é procurado no nome, no título e na descrição do arquivo. O termo `DE {ano}.pdf` devolve os decretos cujo nome termina no ano. O termo só com o ano acha também o decreto que cita o ano na ementa.
- A resposta diz o total ("Resultados da Busca (Total de 481)"). A pesquisa sem resultado responde "Total de 0" e "Nenhum resultado encontrado...".
- A lista vem em ordem crescente do nome do arquivo. A página cheia, de 300 linhas, tem cerca de 960 kB e chega em 3 s a 5 s.
- Cada linha: o nome do arquivo ("024869 - Decreto 24.869, DE 02 DE DEZEMBRI DE 2026.pdf"), o identificador (`data-node-id`), a ementa (`data-description`) e os links para baixar e para ver o arquivo.
- Arquivo do decreto: `https://www.pge.pi.gov.br/?alfresco_view={identificador}`. O do Decreto nº 24.869 é a página do Diário Oficial com o decreto, em PDF com texto, com a assinatura.
- Em 2026-12-31, doze arquivos de 2022 foram lidos (ADR-0194). Três são página digitalizada, com erros no texto reconhecido. Um não tem texto legível, e foi lido na imagem.
- Em 2026-12-10: 2.563 registros de 2023 a 2026 (719, 733, 630 e 481 por ano), até 2026-12-02, e 1.267 de 2022.
- Em 2026-12-31: os mesmos totais por ano. A lista de 2022 vai do nº 20.492 ao nº 21.760. O ETL passa a publicar 2022 (ADR-0194).
- A numeração é uma só. De 2023 a 2026, vai do nº 21.761 ao nº 24.869, e faltam 559 números.
- O nome do arquivo é digitado à mão: o número vem com ou sem ponto, com ou sem "Nº", e o mês, com erro ("DEZEMBRI", "MIO"). Cinco nomes não trazem a data de forma legível.
- Quatro decretos estão cadastrados duas vezes. Três registros destoam da ordem da série: o nº 20.396, com o ano de 2023, o registro do nº 23.010 de 2024-07-04 e o nº 23.281.
- Cerca de um terço dos registros são decretos de pessoal, e a ementa deles traz o nome da pessoa: 24% de 2023 a 2026 e 62% em 2022. O ETL não guarda essas linhas.
- A lista não diz quem assinou. O arquivo do decreto diz.
- O servidor não tem `robots.txt`: o pedido responde 404. A resposta da consulta traz o cabeçalho `X-Robots-Tag: noindex`.

## Governo do Estado da Bahia (Executivo Estadual)

Poder Executivo do Estado da Bahia (ADR-0083).
Validação em 2026-11-21, com o User-Agent do projeto, numa rede no Brasil.
Não validado: se o portal responde ao runner do GitHub, fora do país.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `ba-despesas` | Painel de despesas do portal de dados abertos | T0 | CSV em ZIP (CKAN) | nenhuma | validado | 2026-11-21 |

### `ba-despesas`: despesas do Executivo baiano

- Pacote CKAN `despesas` em `https://dados.ba.gov.br/`, lido por `package_show`. Um ZIP único (`despesas.zip`, cerca de 230 MB), com o `VW_PAINEL_DESPESA.csv` (cerca de 2,4 GB descompactado). O ZIP traz também outras visões, como a de empenhos, com o credor e o CPF ou CNPJ: o ETL só lê o painel.
- CSV com ponto e vírgula, todos os campos entre aspas, UTF-8 com BOM. Cada linha já soma o mês (`MES_EXERCICIO`, `ANO_EXERCICIO`) por órgão, função, programa, ação, elemento e fonte, com orçado, empenhado, liquidado e pago. Não há favorecido.
- O ETL soma `VAL_PAGO` do poder `Executivo` (`NOM_PODER_ORCAMENTO`) por mês e por órgão (`NOM_ORGAO_ORCAMENTO`), de 2022 em diante, e conta as linhas com valor pago. A contagem é de linhas, não de pagamentos.
- A soma é feita na coleta (`obterDerivado`): o cache guarda só a soma, não o arquivo.
- O servidor aceita leitura por faixa de bytes (HTTP 206), usada só na validação.

### `ba-legisla`: decretos do Governador (ADR-0090 e ADR-0141)

- Pesquisa: `https://www.legislabahia.ba.gov.br/documentos?categoria%5B0%5D=2&data%5Bmin%5D={AAAA-MM-DD}&data%5Bmax%5D={AAAA-MM-DD}&page={n}`, categoria 2 (Decretos Numerados), 20 por página, cerca de 12 s por página.
- Cada linha: "DECRETO Nº 23.570 DE 31 DE MARÇO DE 2025", a ementa e o link do documento (`/documentos/{slug}`).
- A última página do mês vem do paginador da fonte. O título é digitado à mão e tem erros: a contagem de títulos reconhecidos não serve para saber se há outra página (ADR-0141).
- A lista traz também decreto financeiro, coletânea de decretos simples, portaria e lei, que ficam fora.
- Em 2026-12-21, 4.012 decretos de 2022 em diante, com 10 números ausentes entre o 21.010 e o 25.030.
- O servidor só negocia TLS 1.2 com troca de chave RSA (`AES256-GCM-SHA384`), sem sigilo futuro, que o Java 25 desativa por padrão. O passo `fetch executivoba` roda com `-Djava.security.properties=etl/tls-legado-ba.security`, que tira só `TLS_RSA_*` da lista de algoritmos desativados, nesse processo.
- `robots.txt`, em 2026-12-03: o grupo de `User-agent: *` e `User-agent: SemrushBot` traz `Disallow: /`. Pela leitura literal, cobre a pesquisa (ADR-0113).

### Agenda do Governador da BA: não coletada

- Agenda: `ba.gov.br/agenda` é uma aplicação sem a agenda no HTML.
- Decretos: ver `ba-legisla`, acima.

## Governo do Estado do Rio Grande do Sul (Executivo Estadual)

Poder Executivo do Estado do Rio Grande do Sul (ADR-0082).
Validação em 2026-11-21, com o User-Agent do projeto, numa rede no Brasil.
Não validado: se o portal responde ao runner do GitHub, fora do país.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `rs-despesa-do-estado` | Despesa do Estado, arquivos mensais do portal de dados abertos | T0 | CSV em ZIP (CKAN) | nenhuma | validado com limitação | 2026-11-21 |

### `rs-despesa-do-estado`: despesas do Executivo gaúcho

- Pacotes anuais "AAAA - Despesa(s) do Estado" em `https://dados.rs.gov.br/`, achados por `package_search`. O nome do pacote muda de ano para ano.
- Um ZIP por mês (`despesas-do-estado-AAAAMM.zip`), de 12 a 16 MB, com um CSV de cerca de 250 MB em ISO-8859-1, ponto e vírgula.
- Campos usados: `FaseGasto`, `Poder`, `Orgao`, `Data` e `Valor`. O favorecido, o CNPJ ou CPF, o ordenador e o histórico nunca são lidos.
- O ETL soma o valor da fase `Pagamento` do `Poder Executivo` por mês da data e por órgão, e conta os pagamentos. Em julho de 2026: R$ 6,5 bilhões em 46 órgãos.
- A soma é feita na coleta (`obterDerivado`): o cache guarda só a soma, não o arquivo.
- O mês vem do nome do arquivo. Em 2023, o recurso "Agosto" aponta para o arquivo de setembro: agosto de 2023 fica sem dado.
- Os meses mais recentes chegam incompletos: em 2026-11-21, agosto e setembro de 2026 tinham menos de 20 KB. A coleta renova os três últimos meses toda semana.
- Cerca de 0,35% das linhas de julho de 2026 têm o número de colunas errado no CSV.
- `robots.txt`, em 2026-12-03: `Disallow: /api/`, que cobre o `package_search`, e `Crawl-Delay: 10` (ADR-0113).

### Agenda e decretos do Governador do RS: não coletados

- Agenda: a lista de `estado.rs.gov.br/agenda-do-governador` vem por um serviço que o firewall da aplicação rejeita.
- Decretos: a consulta da ALRS exige sessão com cookie e devolve HTML.

## Governo do Estado do Espírito Santo (Executivo Estadual)

Poder Executivo do Estado do Espírito Santo (ADR-0077).
Validação em 2026-11-21, com o User-Agent do projeto.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `es-agenda-governador` | Calendário público "Agenda do Governador" | T0 | iCalendar | nenhuma | validado com limitação | 2026-11-21 |

### `es-agenda-governador`: agenda oficial do Governador do Espírito Santo

- Endereço: `https://calendar.google.com/calendar/ical/4oc9k18uk3p5ffmpm621hm33ig%40group.calendar.google.com/public/basic.ics`.
- O portal do governo (`https://www.es.gov.br/agenda-das-autoridades`) publica esse calendário no menu como "Agenda do Governador". O calendário se chama "Agenda do Governador" e declara o fuso `America/Sao_Paulo`.
- O calendário é do cargo: continua depois da posse de Ricardo Ferraço, em 2026-04-02.
- Campos usados: `DTSTART`, `SUMMARY` e `LOCATION`. A hora em UTC passa ao fuso declarado pelo calendário. Evento cancelado e "Feriado" ficam de fora.
- Cobre de 2018 em diante (5.111 eventos em 2026-11-21). Parte dos eventos é genérica ("Agendas Internas", "Despachos Administrativos").
- Limitação: hospedado no Google Agenda, fora do domínio do governo.
- `robots.txt` do Google Agenda, em 2026-12-03: proíbe tudo, menos a raiz (ADR-0113).

### Decretos e despesas do Executivo capixaba: não coletados

- Decretos: a consulta de legislação da Ales (`www3.al.es.gov.br/legislacao/consulta-legislacao.aspx`) não devolveu decretos do Executivo nos tipos testados.
- Despesa: o CKAN `dados.es.gov.br` publica a despesa por lançamento, com favorecido, em arquivos de até 1,5 GB por ano. Não validado: a agregação por mês sem o favorecido.

## Governo do Estado de Goiás (Executivo Estadual)

Poder Executivo do Estado de Goiás (ADR-0076).
Validação em 2026-11-21, com o User-Agent do projeto, numa rede no Brasil.
Não validado: se os dois servidores respondem ao runner do GitHub, fora do país.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `go-legisla` | Pesquisa da legislação estadual, Casa Civil | T0 | JSON | nenhuma | validado | 2026-11-21 |
| `go-execucao-orcamentaria` | Execução orçamentária por natureza da despesa, dados abertos | T0 | CSV e ZIP (CKAN) | nenhuma | validado | 2026-11-21 |

### `go-legisla`: decretos do Governador

- Endpoint: `https://legisla.casacivil.go.gov.br/api/v2/pesquisa/legislacoes?page={n}&qtd_por_pagina=100&tipo_legislacao=3&periodo_inicial_legislacao={AAAA}-01-01&periodo_final_legislacao={AAAA}-12-31&ordenarPor=data`.
- Tipo 3 é "Decreto Numerado" (`/api/v1/tipos_legislacoes`). O tipo 17, com o mesmo nome, não trouxe resultado em 2025.
- Campos usados: `numero` (com ponto de milhar), `data_legislacao` (DD/MM/AAAA), `ementa`, `tipo_legislacao`.
- A página de cada norma no portal (`/pesquisa_legislacao/{id}`) é montada por JavaScript. O registro aponta para a consulta da API.

### `go-execucao-orcamentaria`: despesas do Executivo goiano

- Pacote CKAN `execucao-orcamentaria-natureza-despesa` em `https://dadosabertos.go.gov.br/`, lido por `package_show`.
- Um ZIP por ano fechado, com um CSV por mês, e um CSV por mês do ano corrente. O ZIP de 2003 a 2025 fica de fora: repetiria 2025.
- CSV com ponto e vírgula, UTF-8 com BOM. Cada linha já soma o mês (`NUMR_ANO_MES`) por órgão, função, subfunção, elemento, subelemento e ação, com empenho, liquidado e pago. Não há favorecido.
- O ETL soma `VALOR_PAGO` por mês e por órgão (`NOME_ORGAO_REDUZIDO_ATUAL`) e conta as linhas com valor pago. A contagem é de linhas, não de pagamentos.
- Só órgãos do Poder Executivo: Assembleia, Tribunal de Justiça e Ministério Público não aparecem nos arquivos.
- `robots.txt`, em 2026-12-03: `Disallow: /api/`, que cobre o `package_show`, e `Crawl-Delay: 10` (ADR-0113).

### Agenda do Governador de Goiás: não encontrada

- `https://goias.gov.br/agenda-de-autoridades/` respondeu 200, com "Não foram encontrados dirigentes".

## Governo do Estado de Minas Gerais (Executivo Estadual)

Poder Executivo do Estado de Minas Gerais (ADR-0075).
Validação em 2026-11-21, com o User-Agent do projeto.
Nenhum servidor bloqueou o cliente.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `mg-agenda-governador` | Agenda do Governador, API da Agência Minas | T0 | JSON | nenhuma | validado com limitação | 2026-11-21 |
| `almg-legislacao` | Legislação mineira nos dados abertos da ALMG | T0 | JSON | nenhuma | validado | 2026-11-21 |

### `mg-agenda-governador`: agenda oficial do Governador de Minas Gerais

- Endpoint: `https://www.agenciaminas.mg.gov.br/api/governorSchedule?publish=1&page={n}&limit=100&orderBy=asc&orderByColumn=date&startDate={AAAA-MM-DD}&endDate={AAAA-MM-DD}`.
- Campos usados: `title`, `body` (HTML com descrição e local), `date`. O campo `author_name` não é usado.
- O `total` da resposta ignora o filtro de datas: a coleta pede um mês por vez e pagina até vir uma página incompleta.
- A hora vem com o sufixo Z, mas é a hora local publicada: a posse de 2023-01-01 sai às 09:00.
- O dia marcado "Sem agenda oficial" não vira compromisso.
- Existe também `/api/viceGovernorSchedule`, não usada.

### `almg-legislacao`: decretos do Governador

- Endpoint: `https://dadosabertos.almg.gov.br/api/v2/legislacao/mineira/pesquisa/direcionada?tp=100&p={n}&tipo=DEC&ano={AAAA}&formato=json`.
- Campos usados: `tipo`, `numero`, `ano`, `data` (AAAAMMDD), `origem`, `ementa`.
- Entram os decretos numerados (`DEC`) de origem `Executivo`, a partir de 2022. O decreto sem número (`DNE`), em geral ato de pessoal, fica de fora.
- O link de cada decreto é a página da norma no portal da ALMG: `https://www.almg.gov.br/legislacao-mineira/texto/DEC/{numero}/{ano}/`.

### Despesas do Executivo mineiro: não coletadas

- O pacote `despesa` do CKAN `dados.mg.gov.br` traz os arquivos de todos os anos só com o cabeçalho.
- O pacote `portal_despesa_empenho` publica a despesa por empenho, com o credor e o CPF ou CNPJ. Agregar por mês exige descartar o credor na coleta. Fica para uma etapa seguinte.

## Assembleia Legislativa do Estado de Minas Gerais (ALMG)

Poder Legislativo do Estado de Minas Gerais (ADR-0015).
Validação em 2026-11-03 com o User-Agent do projeto.
Licença Creative Commons Atribuição 4.0 Internacional.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `almg-deputados` | ALMG, deputados e legislaturas | T0 | JSON | nenhuma | validado | 2026-11-03 |
| `almg-deputados-detalhes` | ALMG, biografia e comissões | T0 | JSON | nenhuma | validado | 2026-11-03 |
| `almg-despesas` | ALMG, verbas indenizatórias | T0 | JSON | nenhuma | validado | 2026-11-03 |
| `almg-portal` | ALMG, portal oficial e fotos | T0 | HTML e JPG | nenhuma | validado | 2026-11-03 |
| `almg-proposicoes` | ALMG, proposições por ano | T0 | CSV | nenhuma | validado | 2026-11-07 |

### `almg-deputados`: catálogo e legislaturas

- URL base: `https://dadosabertos.almg.gov.br/api/v2/legislaturas/`
- Endpoints validados com resposta 200:
  - `/pesquisa_deputados?leg=19&formato=json`: 79 parlamentares que exerceram mandato na 19ª legislatura (2019-2023).
  - `/pesquisa_deputados?leg=20&formato=json`: 86 parlamentares que exerceram mandato na 20ª legislatura (2023-2027).
- Identificador canônico no projeto: `almg-{id}`.

### `almg-deputados-detalhes`: perfil biográfico e comissões

- URL base: `https://dadosabertos.almg.gov.br/api/v2/deputados/`
- Endpoints validados:
  - `/{id}?formato=json`: dados biográficos completos com `nome`, `nomeServidor` (nome civil), `dataNascimento`, `naturalidadeMunicipio`, `naturalidadeUf` e histórico de legislaturas. Permite vínculo determinístico com o repositório do TSE.
  - `/{id}/participacoes_comissoes?formato=json`: órgãos e comissões permanentes e especiais com cargo (`Presidente`, `Vice-Presidente`, `Efetivo`, `Suplente`) e datas de vigência.
- Fotos oficiais: `https://www.almg.gov.br/export/sites/portal/a-assembleia/deputados/fotos/{id}.jpg`.

### `almg-despesas`: verbas indenizatórias parlamentares

- URL base: `https://dadosabertos.almg.gov.br/api/v2/prestacao_contas/verbas_indenizatorias/`
- Endpoints validados:
  - `/deputados/{id}/datas?formato=json`: meses de competência fechados.
  - `/deputados/{id}/{ano}/{mes}?formato=json`: prestações de contas individuais com data de emissão, tipo de despesa, valor reembolsado, nome do emitente, documento fiscal e CPF/CNPJ.
- Proteção de privacidade: o ETL retém apenas CNPJ válido de 14 dígitos e descarta sequências de 11 dígitos referentes a CPFs de pessoas físicas.

### `almg-proposicoes`: proposições

- URL base: `https://dadosabertos.almg.gov.br/arquivo/proposicoes/download?ano={ano}&tipo=CSV`. Um arquivo por ano, de 2,6 MB (2022) a 10 MB (2025). Validação em 2026-11-07.
- O servidor responde 204, sem corpo, a `Accept: text/csv`. Com `Accept: */*`, entrega o arquivo.
- CSV em UTF-8, com vírgula e aspas. Campo entre aspas pode ter quebra de linha.
- Campos usados: `SiglaTipoProposicao`, `TipoProposicao`, `Numero`, `Ano`, `Ementa`, `Indexacao`, `Situacao`, `DataPublicacao` e `Autores`.
- `Autores` é JSON, com `id`, `nome` e `partido` de cada autor. O `id` é o mesmo do deputado na API. Na validação, todas as 58.861 autorias de 2022 a 2026 casaram com deputados das legislaturas 19 e 20: 108 dos 110 têm proposição.
- Requerimentos (RQC, RQN e RQO), 85% das 50.478 linhas de 2022 a 2026, vêm sem ementa.
- Linha sem autor fica fora. É o caso de todas as mensagens, vetos, ofícios, indicações, propostas de ação legislativa e relatórios.
- Temas: primeiro nível de cada termo `/Tema/` da coluna `Indexacao` (23 áreas, como "Educação" e "Saúde Pública"). Termos de destinatário, localidade e tempo ficam fora.
- Página oficial de cada proposição: `https://www.almg.gov.br/projetos-de-lei/{sigla}/{numero}/{ano}`. Validada para os 13 tipos do CSV. Número inexistente responde 200 com a página "Erro 404".
- Recusa conexão de fora do Brasil, como o resto da ALMG (ADR-0029). Entra pela coleta local cifrada (ADR-0034).
- `robots.txt`, em 2026-12-03: libera a documentação e a API v2 e proíbe o resto, que inclui este CSV (ADR-0113).

## Assembleia Legislativa do Estado do Paraná (ALEP)

Poder Legislativo do Estado do Paraná (ADR-0016).
Validação em 2026-11-03 com o User-Agent do projeto.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `alep-deputados` | ALEP, deputados estaduais | T0 | HTML | nenhuma | validado | 2026-11-03 |
| `alep-deputados-detalhes` | ALEP, perfis individuais e biografias | T0 | HTML | nenhuma | validado | 2026-11-03 |
| `alep-comissoes` | ALEP, comissões permanentes e temporárias | T0 | HTML | nenhuma | validado | 2026-11-03 |
| `alep-transparencia` | ALEP, portal da transparência | T0 | HTML e XLSX | nenhuma | validado | 2026-11-03 |
| `alep-ressarcimento` | ALEP, verbas de ressarcimento dos deputados | T0 | JSON | reCAPTCHA v3 | bloqueado | 2026-11-06 |
| `alep-portal` | ALEP, portal institucional e fotos | T0 | HTML e JPG | nenhuma | validado | 2026-11-03 |
| `alep-proposicoes` | ALEP, proposições pela API pública | T0 | JSON (POST) | nenhuma | validado | 2026-11-07 |

### `alep-deputados`: catálogo e legislaturas

- URL base: `https://www.assembleia.pr.leg.br/deputados/conheca`
- 54 deputados estaduais em exercício na 20ª legislatura (2023–2027), com slug, nome parlamentar, partido e foto institucional oficial.
- Identificador canônico no projeto: `alep-{slug}`.

### `alep-deputados-detalhes`: perfil biográfico e comissões

- URL base: `https://www.assembleia.pr.leg.br/deputados/perfil/`
- Trajetória pública, dados biográficos, temas de atuação e histórico de atuação.
- Comissões parlamentares: `https://www.assembleia.pr.leg.br/atividade-parlamentar/comissoes-permanentes-e-temporarias`, com composição de membros efetivos e presidências.
- Fotografias oficiais: hospedadas em `https://storage2.assembleia.pr.leg.br/img/`.

### `alep-transparencia`: execução orçamentária e despesas

- URL base: `https://transparencia.assembleia.pr.leg.br/`
- Demonstrativos consolidados de despesas orçamentárias e pagamentos em `https://storage2.assembleia.pr.leg.br/file/public-media/transparencia/despesas/consolidados/`.

### `alep-ressarcimento`: verbas de ressarcimento (bloqueado)

- URL base: `https://transparencia.assembleia.pr.leg.br/receitas-e-despesas/verbas-de-ressarcimento`
- O script da página (`assets/js/ressarcimento.min.js`) lista os meses em `api/ressarcimento_meses` sem token. A consulta em `api/ressarcimento` (POST) envia `X-Recaptcha-Token` com reCAPTCHA v3. Verificado em 2026-11-06.
- O ETL não contorna CAPTCHA. Por isso as despesas por deputado da ALEP não são coletadas.

### `alep-proposicoes`: proposições

- URL base: `http://webservices.assembleia.pr.leg.br/api/public/proposicao/filtrar`. POST com o filtro em JSON no corpo, por exemplo `{"ano": 2025, "numeroMaximoRegistro": 50000}`. GET responde 400. Validação em 2026-11-07.
- Uma consulta traz o ano inteiro: 5.476 proposições em 2025, cerca de 4 MB.
- Campos usados: `codigo`, `tipoProposicao`, `numero`, `ano`, `ementa`, `status` (TRAMITANDO ou ARQUIVADA), `dataRecebimento` e `autor`. A `siglaTipoProposicao` vem nula, e o tipo fica por extenso.
- `autor` é texto, com vários autores separados por vírgula ("DEPUTADO FULANO, DEPUTADA BELTRANA"). O vínculo usa o nome parlamentar sem o cargo, sem acento e pontuação, e com "DR" e "DRA" por extenso. Casa com o nome do perfil ou com o slug.
- Dois autores usam nome diferente do perfil e do slug ("ARILSON CHIORATO" e "BAZANA"). Uma tabela no adaptador liga cada um ao único deputado da lista da ALEP com esse nome.
- Uma proposição: GET `http://webservices.assembleia.pr.leg.br/api/public/proposicao/{codigo}`, em JSON. É o endereço que cada registro cita, porque abre no navegador (ADR-0167). Validação em 2026-12-22: 24 códigos sorteados, de 2023 a 2026, trouxeram o mesmo número, ano e ementa da lista.
- `tipoProposicao`, `numero` e `ano` formam o nome que a planilha de votação usa, como "PROJETO DE LEI 243/2024". É por ele que a votação ganha a matéria.
- Na validação, 24.238 autorias de 2023 a 2026 nos 54 deputados em exercício. Autores que não são deputados em exercício (Poder Executivo, comissões, ex-deputados) ficam fora.
- Em 2026-12-11, a API respondeu 200, com `"sucesso": true` e a lista de 2026 vazia. No dia seguinte, a mesma consulta trouxe 4.009 proposições. A lista vazia não troca a cópia com dado (ADR-0131).
- O HTTPS do host tem certificado autoassinado, e a URL documentada é HTTP. Respondeu a provas nos EUA (Azure e AWS) e no Brasil.

### `alep-votacoes`: votações nominais

- URL base: `https://transparencia.assembleia.pr.leg.br/api/votacoes`. A API exige `Accept: application/json`; sem ele, responde 403. Validação em 2026-11-07.
- `robots.txt`, em 2026-12-03: `Disallow: /api/`, que cobre a API (ADR-0113).
- `/sessoes?ano={ano}&mes={mes}` lista as sessões do mês (id e nome); mês sem sessão vem como lista vazia. `/dados-abertos?sessao={id}` aponta um ZIP em `storage2.assembleia.pr.leg.br` com um XLSX por item votado; sessão sem arquivo responde 404. A pesquisa principal (`/api/votacoes`) exige reCAPTCHA v3 e não é usada.
- O XLSX traz item, autores, sessão, data, tipo de votação, ementa e resultado, e uma linha por parlamentar com nome civil, partido e voto (SIM, NÃO, ABSTENÇÃO ou NÃO VOTOU). Só entra votação de tipo NOMINAL.
- A linha `AUTORES` dá a autoria de cada item (ADR-0167). Na emenda, é quem apresentou a emenda, e o número do item às vezes é o dela e às vezes é o do projeto.
- O voto vem pelo nome civil, e o perfil da ALEP usa o nome parlamentar. A ponte é o TSE: o `Vinculo` liga o perfil à candidatura, e o nome civil dessa candidatura liga o arquivo de votos ao perfil. Nada é casado por palavra solta.
- Na validação: 527 sessões de 2023 a 2026, 456 com ZIP, 4.135 itens com votação nominal e 197.559 votos em 51 dos 54 deputados em exercício. Os 3 sem vínculo com o TSE ficam sem votos.
- O bloco de votos cita o ZIP de cada sessão, como cada voto: o perfil de um deputado da ALEP chega a 130 KB.
- Em 2026-12-31, as 34 sessões de id 2111 a 2144, de 2026-10-19 a 2026-12-15, seguem sem arquivo: a API responde 404, com "Dados abertos não encontrados para esta sessão". A última votação com dado é de 2026-10-06. A coleta pede cada uma de novo uma vez por semana, até 31 de março de 2027, quando o ano de 2026 fecha. O alerta de dado parado tem o caso na lista de conhecidos (ADR-0117).

## Fontes da Bahia (ALBA & Governo do Estado)

### `alba-deputados`: parlamentares em exercício

- URL base: `https://www.al.ba.gov.br/deputados/deputados-estaduais`
- 63 deputados estaduais em exercício na 20ª legislatura (2023–2027), com ID numérico, nome parlamentar, partido e foto oficial.
- Identificador canônico no projeto: `alba-{id}` (ex.: `alba-910629`).

### `alba-deputados-detalhes`: perfil biográfico e histórico

- URL base: `https://www.al.ba.gov.br/deputados/deputado-estadual/`
- Nome civil completo oficial, data de nascimento, naturalidade, formação educacional, mandatos eletivos anteriores, filiação partidária e histórico parlamentar.
- Dados de gabinete e contato descartados na ingestão por regra estrita de privacidade.

### `alba-comissoes`: comissões permanentes e temporárias

- URL base: `https://www.al.ba.gov.br/comissoes/composicao`
- Composição detalhada por comissão (`/comissoes/composicao/{id}`), identificando Presidente, Vice-Presidente, Membros Titulares e Membros Suplentes.

### `alba-despesas`: verba indenizatória

- URL base: `https://www.al.ba.gov.br/transparencia/verbas-idenizatorias?ano={ano}&categoria=&page={p}&size=20`. HTML por GET, sem autenticação. Validação em 2026-11-10. A grafia "idenizatorias" é a do endereço do site.
- Lista por ano de competência, do lançamento mais novo para o mais antigo, com 20 por página: o site ignora tamanho maior. De 2022 a 2026, de 161 a 219 páginas por ano.
- Cada linha traz o número do processo, o número da nota, a competência (mês e ano), o deputado pelo nome parlamentar, a categoria e o valor.
- O fornecedor, o CPF ou CNPJ e a glosa ficam só no detalhe de cada lançamento (`/transparencia/verbas-idenizatorias/{id}/`), uma página por lançamento. O projeto não coleta o detalhe: são cerca de 20 mil páginas. Cada despesa publicada aponta para o seu detalhe.
- O levantamento de 2026-11-06 registrou uma planilha XLSX anual. Em 2026-11-10 a página não oferecia planilha, e a coleta usa a lista.
- O vínculo é pelo nome parlamentar do perfil, sem acento e sem pontuação. Os 32 nomes sem perfil em exercício são de deputados da legislatura anterior ou que deixaram a Casa, e as linhas deles ficam fora.
- A lista desloca a cada lançamento novo: o ano aberto renova inteiro uma vez por semana, todas as páginas no mesmo dia; os fechados ficam no cache.
- Na coleta de 2026-11-10, 17.426 lançamentos de janeiro de 2022 a novembro de 2026 nos 63 deputados, em 14 categorias, somando R$ 130.228.729,08.

### `alba-proposicoes`: proposições

- URL base: `https://albalegis.nopapercloud.com.br/api/publico/proposicao/?pag={n}&qtd=20&ano={ano}`. API pública do NoPaper, em JSON, sem autenticação. Validação em 2026-11-10.
- Mesma API da ALES, com o mesmo defeito: página com item de campo nulo responde `{"erro": true}` inteira, e quantidade acima de 20 também. A página com erro é refeita item a item, e só o item com defeito fica fora.
- O autor e os coautores vêm pelo nome civil (`AutorRequerenteDados.nomeRazao`), ligado ao nome civil do perfil. O gabinete (`setor`) não serve de vínculo: há item de outra pessoa no gabinete de um deputado. A fonte pode marcar o cadastro do autor com "(INATIVO)" no fim do nome; a marca sai antes do vínculo.
- Autoria de órgão (Poder Executivo, tribunais) não tem perfil e fica fora.
- Cada consulta leva cerca de 2 s. A primeira carga, de 2022 a 2026, tem cerca de 700 consultas.
- Em 2026-11-10, a API respondeu HTTP 403 ao runner do GitHub Actions e 200 à rede do mantenedor. A ALBA entra pela coleta local cifrada (ADR-0034).
- Na coleta de 2026-11-10, 9.750 autorias de 2022-01-03 a 2026-11-10 nos 63 deputados. Os tipos mais comuns são moção, indicação, projeto de lei e requerimento.

### Votações nominais da ALBA: não encontradas

- Validação em 2026-11-10. As sessões no NoPaper (`/spl/sessoes.aspx`) publicam ata, ordem do dia, notas taquigráficas, áudio, vídeo e a presença em plenário, sem votação nominal com voto individual.

### `alba-presenca`: presença em sessões plenárias

- URL base: `https://albalegis.nopapercloud.com.br/spl/sessoes.aspx` (lista) e `https://albalegis.nopapercloud.com.br/spl/sessao-parlamentares.aspx?id={id}` (presença por sessão). HTML, sem autenticação. Validação em 2026-11-10.
- A lista de sessões é filtrada por ano e pelo documento "Presença em Plenário". A primeira página abre por GET; as seguintes usam postback ASP.NET (`__VIEWSTATE`, `__EVENTVALIDATION` e página atual).
- Cada página de sessão lista os deputados com a situação: "Presente", "Falta" ou "Falta Justificada". A fonte lista também "Licenciado" (39 registros no total da legislatura), que fica fora por corresponder a afastamento do mandato, e não a presença ou falta em sessão plenária.
- O deputado vem pelo nome parlamentar com link para a página do perfil no NoPaper.
- Cada sessão vira um evento no perfil, com a presença: `registrada`, `ausencia_justificada` ou `falta`. O bloco cita a lista de sessões como fonte, e cada registro aponta para a página de presença da sessão.
- Na coleta de 2026-11-10, 481 sessões de 2023-02-01 a 2026-11-09, com 27.972 registros nos 63 deputados: 21.917 presenças, 259 faltas justificadas e 5.796 faltas. Os registros de 9 nomes sem perfil em exercício (ex-deputados ou suplentes que deixaram a Casa) ficam fora.

### `ba-transparencia` e `ba-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.ba.gov.br/`
- Diário Oficial: `https://dool.egba.ba.gov.br/`
- Mandato do Governador Jerônimo Rodrigues integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes do Rio de Janeiro (ALERJ & Governo do Estado)

### `alerj-deputados`: parlamentares em exercício

- URL base: `https://www.alerj.rj.gov.br/Deputados/QuemSao`
- 70 deputados estaduais em exercício na 13ª legislatura (2023–2027), com ID numérico oficial, nome parlamentar, partido e foto oficial.
- Identificador canônico no projeto: `alerj-{id}` (ex.: `alerj-505`).
- Desde 2026-12-24, a lista e os perfis só respondem ao cliente que devolve o cookie do portal. Sem ele, o HTTP 302 leva à mesma página, sem fim (atualização do ADR-0018).

### `alerj-deputados-detalhes`: perfil biográfico e atuação

- URL base: `https://www.alerj.rj.gov.br/Deputados/PerfilDeputado/`
- Data formal de posse na legislatura atual, histórico partidário, mandatos em legislaturas anteriores e biografia oficial.
- Dados de gabinete, telefones e e-mails descartados na ingestão por regra estrita de privacidade.

### `alerj-portal`: portal institucional e fotos

- URL base: `https://www.alerj.rj.gov.br/`
- Fotos oficiais dos parlamentares hospedadas em `/Uploads/PerfilDeputado/Imagem/`.
- Despesas e verba de gabinete por deputado: ver `alerj-docigp`.

### `alerj-docigp`: verba de gabinete (DOCIGP)

- URL base: `https://docigp.alerj.rj.gov.br/api/v1`. JSON, sem autenticação. Validação do formato atual em 2026-12-03 (ADR-0112).
- Com `Accept: application/json`, o servidor responde 500 desde 2026-12-02, em todos os endereços. Com `Accept: */*`, responde 200, em JSON.
- `/congressmen?page={n}`: 137 parlamentares em 14 páginas. O `remote_id` é o id do perfil na ALERJ (`alerj-{id}`). A resposta traz o e-mail do usuário do sistema, que não vai para o cache.
- `/congressmen/{id}/legislatures/2/budgets?congressmanBudgetsPage={n}`: um orçamento por mês da legislatura de 2023 a 2027, do mais novo para o mais velho, 10 por página. Traz o número de lançamentos (`entries_count`) e o dia da última mudança (`updated_at`). Os parâmetros `page`, `per_page` e `pageSize` são ignorados.
- `/congressmen/{id}/legislatures/2/budgets/{mês}/entries?entriesPage={n}`: lançamentos do mês, 10 por página, com data, valor, objeto, centro de custo, número do documento e fornecedor.
- `/cost-centers`: os centros de custo. Os de código em algarismo romano (I a XI e subitens) são as despesas da verba. Os de código numérico são crédito, transporte de saldo e devolução de saldo, e ficam fora.
- A despesa vem com valor negativo e entra positiva. A categoria é o nome do centro de custo, sem o código.
- O fornecedor traz CNPJ ou CPF e endereço. Só o CNPJ entra; o CPF e o endereço não vão para o cache novo.
- `sum_debit` e `sum_credit` incluem transportes que a lista de lançamentos não mostra. Não servem de conferência.
- Até 2026-12-01, `/budgets?page={n}` trazia os lançamentos dentro de cada mês, 20 meses por página. Essas cópias seguem no cache: o mês que não mudou vem delas, e o que mudou é pedido no formato novo.
- A fonte retira meses da lista. Em 2026-12-03, dois meses publicados em novembro de 2026 tinham saído dela, e saem do site.
- A lista de um deputado renova uma vez por semana, com todas as páginas no mesmo dia. Os pedidos têm 2 segundos de intervalo.
- A lista de quem saiu do cargo continua na fonte e renova por mais um ano (ADR-0114). O mês sai depois do fim dele: em 2.552 meses publicados, a mediana é de 63 dias, 99% saíram em até 188 dias, e o maior atraso foi de 421.
- `robots.txt`, em 2026-12-03: `Disallow: /` (ADR-0113).
- Três deputados em exercício têm `remote_id` nulo no DOCIGP (ids ALERJ 344, 514 e 515). O adaptador liga esses ids aos ids DOCIGP 131, 135 e 136.
- Na publicação de 2026-12-03, 31.800 lançamentos de despesa de 2023 a 2026 em 70 deputados em exercício, R$ 67.551.195,06.
- A conexão oscila. Na validação de 2026-11-07, 12 tentativas esgotaram o tempo e foram repetidas. Entre provas do Globalping, a Azure (eastus), a AWS em São Paulo e uma rede residencial receberam resposta; a AWS nos EUA e o Google Cloud e a Oracle em São Paulo não. Em 2026-12-03, às 13:04 UTC, o servidor não aceitava conexão de nenhuma de oito provas (seis no Brasil e duas nos EUA).

### `alerj-proposicoes`: proposições (ADR-0078)

- Sistema de processo legislativo da 13ª legislatura, em Lotus Domino: `https://alerjln1.alerj.rj.gov.br/scpro2327.nsf/`. Validação em 2026-11-21.
- Pesquisa por visão de tipo: `{visão}?SearchView&Query=FIELD%20prop_cod_prop%20CONTAINS%20{prefixo}*&SearchMax=0&SearchOrder=4`. HTML, no máximo 1.000 linhas por consulta.
- Visões usadas: PEC `e156baa31cae7158832566ec0018d83c`, PLC `34c4e2da9b17c0d3832566ec0018d830`, PL `18c1dd68f96be3e7832566ec0018d833`, PDL `b3156862637ed3b7832566ec0018d82d` e PR `10d6d451b00fd42b832566ec0018d836`.
- O código da proposição é `AAAATTNNNNN`: ano, tipo e o número, que corre pela legislatura inteira (PL 2849/2023, PL 8525/2026). A consulta começa pelo ano e tipo e, no limite de 1.000 linhas, se divide pelo dígito seguinte.
- Cada linha traz o código com o link do documento, a ementa (com as comissões de destino depois de `=>`), a data em MM/DD/AAAA e os autores separados por vírgula, na ordem.
- A autoria vem pelo nome, sem identificador. O ETL liga o nome ao deputado sem acento e sem pontuação e, sem ligação exata, sem o tratamento ("Dr.", "Prof.", "Delegado"), quando só um deputado tem o nome. Na amostra de 1.000 PLs de 2023, 1.223 de 1.409 autorias se ligam. As outras são de quem saiu da Assembleia antes do início da coleta, de comissões e de outros Poderes, ou nomes parciais ("YURI", "POUBEL").
- O nome do servidor resolve para dois endereços. Em 2026-11-23, um deles não aceitava conexão, e o outro respondia em 0,2 s. A demora de 15 s a 1 min, medida em 2026-11-21, era a espera pelo endereço parado. O ETL prefere o endereço que responde (ADR-0092). O mesmo vale para `docigp.alerj.rj.gov.br`.
- Consulta com `Start=` ou `Count=` recebe resposta vazia: a coleta não usa esses parâmetros.
- Tramitação (ADR-0092): visão `e00a7c3c8652b69a83256cca00646ee5`, com a pesquisa `?SearchView&Query={prefixo}*&SearchMax=0&SearchOrder=4`. O prefixo de nove dígitos (`AAAATTNNN`) traz o cadastro e os andamentos de cem proposições: 634 linhas para os PLs 2700 a 2799 de 2023. O limite é de 1.000 linhas. Validação em 2026-11-23.
- Cada linha de andamento: "Tipo => código => detalhe" e a data. Tipos mais comuns: Distribuição, Votação, Despacho, Arquivo, Parecer em Plenário, Resultado Final ("Lei 10387/2024", "Resolução 2439/2026") e Ofício do Poder Executivo ("Comunicar Sanção", "Comunicar Veto Parcial").
- A linha "Tramitação de Autógrafo; Envio ao Poder Executivo" não traz o código: vem logo depois das linhas da mesma proposição. A pesquisa é por texto e traz também linha de outra proposição que cita o prefixo.
- A data sai em MM/DD/AAAA. Em 664 das distribuições, a data do parecer é texto digitado em dia e mês ("16/9/2026"). Há data com o ano errado na fonte ("09/25/0225").
- As linhas sem data (distribuição que aguarda parecer, parte dos ofícios) vêm depois das datadas, fora da ordem do tempo.
- Não encontrado: voto por deputado. A tramitação traz só o total da votação nominal. A presença sai por mês, pelo nome, sem a data de cada sessão (`ordemdia.nsf`), e não é coletada.

### `rj-transparencia` e `rj-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.rj.gov.br/`
- Diário Oficial (IOERJ): `https://www.ioerj.com.br/`
- Mandato do Governador Cláudio Castro integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes do Rio Grande do Sul (ALRS & Governo do Estado)

### `alrs-deputados`: parlamentares em exercício

- URL base: `https://ww4.al.rs.gov.br:5000/listarDestaqueDeputados`
- 55 deputados estaduais em exercício na 56ª legislatura (2023–2027), com ID numérico oficial (`idDeputado`), nome parlamentar, partido e foto oficial.
- Identificador canônico no projeto: `alrs-{id}` (ex.: `alrs-2144`).
- A listagem renova todo dia: quem sai do cargo some dos gastos e dos votos do portal (ADR-0114).

### `alrs-deputados-detalhes`: perfil biográfico e comissões

- URL base: `https://ww4.al.rs.gov.br/deputados/`
- Páginas institucionais dos deputados estaduais e comissões parlamentares integradas (`/deputados/{id}/comissoes`).
- Nas comissões, `situacaoComissao` "SIM" marca a comissão encerrada, que pode ser de outra legislatura. A fonte não dá o papel nem as datas: a participação sai sem data, e a da comissão encerrada sai como "Membro (comissão encerrada)" (ADR-0119).
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `alrs-portal`: portal institucional e fotos

- URL base: `https://ww4.al.rs.gov.br/`
- Repositório de fotos oficiais dos parlamentares em alta resolução hospedadas em `https://ww2.al.rs.gov.br/filerepository/fotografias/`.

### `alrs-votos-plenario`: votos em plenário

- URL base: `https://transparencia.al.rs.gov.br/parlamentares/votos-plenario/pesquisa?solicitante={id}&ano={ano}`. O `solicitante` é o id do perfil (`alrs-{id}`). Validação em 2026-11-07.
- Uma página HTML por deputado e ano, de cerca de 1 MB (58 KB comprimida). Cada voto é um JSON no atributo `data-item`, com as entidades HTML do atributo e os escapes do JSON (`\u00e3`).
- Campos: `nomeDeputado`, `dataVotacao`, `tipoProjeto`, `numProposicao`, `anoProposicao`, `materia`, `voto` e `resultadoVotacao`.
- A página só lista o voto dado: Sim ou Não. Não informa ausência nem abstenção. Por isso o perfil não tem bloco de participação.
- A votação não tem id na fonte, e a hora vem sempre 00:00. O id junta proposição, data e o resumo da matéria (8 dígitos do SHA-256). A mesma proposição pode ter mais de uma votação no dia, como a do projeto e a do requerimento de preferência, e é a matéria que distingue uma da outra. A mesma matéria votada de novo no dia leva o sufixo `-2` (ADR-0142).
- A página de 2022 existe para quem já era deputado. Entram 2022 a 2026: 275 páginas para os 55 deputados.
- Por quem saiu do cargo, o portal responde "Não foram encontradas ocorrências", com status 200. A resposta sem dado não troca a cópia que tem dado (ADR-0114).
- Na validação, 33.204 votos nos 55 deputados: 30.909 Sim e 2.295 Não. Por ano: 4.856 (2022), 7.819 (2023), 7.697 (2024), 8.090 (2025) e 4.742 (2026). 4.556 votos são a segunda votação ou seguinte da mesma proposição no dia.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `alrs-proposicoes`: proposições

- URL base: `https://ww4.al.rs.gov.br/deputados/{id}/proposicoes`, com o id do perfil. Uma página por deputado, com todas as da legislatura. Cerca de 8 s por página. Validação em 2026-11-08.
- Tabela com proposição (link com tipo, número, ano e um identificador), proponente, situação, tramitação (o órgão onde está) e ementa. Não traz data de apresentação: o ano da identificação, como em "RAP 1/2026", vale como ano. O `publish` agrupa por esse ano quando a data falta.
- O tipo é a sigla da fonte (PL, REQ, RAP). A situação leva o órgão entre parênteses, quando existe. Entram 2022 em diante.
- Na validação, 4.507 proposições nos 55 deputados.
- A página de cada proposição (`/proposicao/{tipo}/{número}/{ano}/{id}`) respondeu 200.
- A mesma página abre sem o id, como em `/proposicao/PL/321/2025` (validado em 2026-12-22). O bloco `drupal-settings-json` dela traz `proposicaoId`, `proponente` e `ementa`, usados na matéria de cada votação (ADR-0163). A matéria que não existe responde 200, com os três vazios.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `alrs-gastos`: gastos da cota parlamentar

- URL base: `https://transparencia.al.rs.gov.br/parlamentares/gastos/pesquisa?ano={ano}&mes={mes}&solicitante={id}`, com o id do perfil. Uma página por deputado e mês. Validação em 2026-11-08.
- A página traz saldo, cota do mês e, em "Despesas do Mês", o total por categoria ("Passagens Aereas", "Telefones", "Indenização por Uso de Veículo Particular em Serviço"). Não há fornecedor nem nota. Cada categoria e mês vira uma linha, sem CNPJ: é um total, não uma nota.
- Mês anterior ao mandato vem sem o bloco de despesas e não gera linha.
- Por quem saiu do cargo, o portal responde "Não foram encontradas ocorrências", com status 200, até nos meses do mandato. Em 2026-12-03, foi assim em 12 páginas de 10 ex-deputados. A lista de gabinetes do mês (`/ajax-gastosParlamentaresListarGabinete?ano={ano}&mes={mes}`) ainda traz os nomes deles.
- A resposta sem dado não troca a cópia que tem dado (ADR-0114). O que o portal publicar depois da saída não entra.
- Na validação, 27.684 linhas de 2022 a 2026, R$ 35.820.754,75, em 23 categorias. Em 4 dos cerca de 3 mil meses, o total da própria página difere da soma das categorias (de R$ 2,39 a R$ 575,43), e o ETL mantém as categorias como a página as dá.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `rs-transparencia` e `rs-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.rs.gov.br/` e `https://transparencia.al.rs.gov.br/`
- Diário Oficial: `https://www.diariooficial.rs.gov.br/`
- Mandato do Governador Eduardo Leite integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes do Ceará (ALECE & Governo do Estado)

### `alece-deputados`: parlamentares em exercício

- URL base: `https://www.al.ce.gov.br/deputados`
- Deputados estaduais da 31ª legislatura (2023–2027), com slug textual oficial, nome parlamentar, partido e foto oficial.
- A página lista primeiro quem ocupa a cadeira e depois, sob o título "Suplentes em Exercício", os suplentes. A condição do mandato vem da seção (ADR-0118).
- O cartão do licenciado tem a classe `licenciado`. Ele segue na lista e sai como "Fora de exercício (licença)" (ADR-0118).
- Identificador canônico no projeto: `alece-{slug}` (ex.: `alece-agenor-neto`).

### `alece-deputados-detalhes`: perfil biográfico e atuação

- URL base: `https://www.al.ce.gov.br/deputados/` e `https://www.al.ce.gov.br/comissoes-permanentes/{slug}/composicao`
- Biografia parlamentar detalhada contendo nome civil, data e município de nascimento, e histórico político.
- Da página do deputado, o projeto usa só o campo "Nome Completo", para o vínculo com as listas da casa e com o TSE (ADR-0116). Ele não é publicado.
- Comissões permanentes: 20 órgãos temáticos com presidente, vice-presidente, titulares e suplentes populando `orgaos_e_frentes`. A página traz a composição atual, sem data, e a participação sai sem data (ADR-0119).
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `alece-portal`: portal institucional e fotos

- URL base: `https://www.al.ce.gov.br/`
- Repositório de fotos oficiais dos parlamentares hospedadas em `https://www.al.ce.gov.br/image/`.

### `alece-despesas`: verba de desempenho parlamentar

- URL base: `https://transparencia.al.ce.gov.br/despesas/verba-desempenho-parlamentar/csv?mes={mm}&ano={aaaa}`. CSV com `;`, UTF-8 com BOM. Validação em 2026-11-07.
- O mês precisa de dois dígitos: com `mes=5`, o CSV vem vazio.
- Colunas: `DEPUTADO;PERIODO;EMPENHO;DESCRICAO;CNPJ;CREDOR;VALOR`. A primeira linha do arquivo vem vazia, antes do cabeçalho.
- O deputado vem pelo nome ("DEP FULANO"). O vínculo ignora acento e pontuação e tira o complemento que a fonte às vezes junta ao nome (" - SERVICOS POSTAIS"). Erro de digitação não casa e é descartado.
- As listas guardam o nome parlamentar da época. Sem deputado com esse nome, vale o nome completo da página oficial, se o nome da lista tiver a primeira e a última palavra dele e servir a uma só pessoa (ADR-0116).
- A descrição do empenho é texto livre, um por lançamento, e não vira categoria. A categoria é o nome da verba.
- A coluna `CNPJ` traz CPF no reembolso a pessoa física, inclusive ao próprio deputado. O CPF é descartado.
- Na validação: 15.444 lançamentos de 2023 a 2026 nos 54 deputados em exercício, 80% com CNPJ. 1.657 linhas de quem não está em exercício, ou com nome digitado errado, ficaram fora. 673 lançamentos negativos (estornos) entram como vieram.
- Em 2026-12-03, 16.346 lançamentos, 329 deles pelo nome completo. 1.333 linhas ficaram fora.
- O servidor responde 403 ao User-Agent padrão do curl e 200 ao do projeto. Respondeu a provas nos EUA (Azure e AWS) e no Brasil.

### `alece-votacoes`: votações nominais

- URL base: `https://transparencia.al.ce.gov.br/consultas-gerais/votacao-nominal`. Validação em 2026-11-07.
- A página lista, numa tabela, legislatura, sessão, data (dd/mm/aaaa) e matéria de cada votação nominal, com um PDF e uma planilha XLSX (`/uploads/votacao_nominal_materia_csv/{id}.xlsx`). O índice em CSV (`votacaoNominalcsv`) não traz a data.
- A planilha traz sessão, presidente e matéria no topo e depois uma linha por deputado: número, nome parlamentar, partido e o voto marcado numa das colunas SIM, NÃO e ABSTENÇÃO. A marca "(P)" ou "(V)" junto ao voto não entra.
- Deputado listado sem coluna marcada vira "Sem voto registrado" e conta na participação como votação sem registro.
- O vínculo usa a mesma chave de nome das despesas (`alece-despesas`).
- O nome da matéria traz a autoria, como em "06/2026 - Autoria do Poder Executivo – Altera..." (ADR-0167).
- Na validação: 61 votações de 2023 a 2026 e 2.427 votos nos 54 deputados em exercício. 377 linhas de quem não está em exercício ficaram fora.
- Em 2026-12-03, 2.473 votos, 46 deles pelo nome completo.
- A lista renova todo dia desde 2026-12-23. Antes, renovava uma vez por semana, e nesse dia o portal tinha 63 planilhas, contra 61 no site.
- O ETL lê a planilha com `Planilha.java`: só a primeira aba, sem DTD nem entidade externa.

### `alece-proposicoes`: proposições

- URL base: `https://www2.al.ce.gov.br/legislativo/proposicoes/numero.php?nome=31_legislatura&tabela={tabela}&opcao={opcao}&absolutepage={page}`. Validação em 2026-11-08.
- Tabelas: projetos de lei (`projeto_lei`), projetos de indicação (`projeto_indi`), projetos de decreto legislativo (`projeto_decre`), projetos de lei complementar (`projeto_compl`), propostas de emenda constitucional (`projeto_emen`) e projetos de resolução (`projeto_reso`).
- Situação: tramitando (`opcao=T`) e deliberado (`opcao=D`).
- Cada página HTML traz 20 proposições em blocos com número/ano, autoria, data de entrada, ementa e endereço da tramitação oficial. A lista é digitada à mão, e qualquer campo pode vir vazio: a leitura é por bloco (ADR-0116).
- A data vem em vários formatos (`02.02.23`, `05.11.2026`, `04/02/25`, `25..09.25`) e, em parte das linhas, com o ano trocado (`18.03.86`). Data de outro ano que não o do número, anterior à legislatura ou depois da captura não é publicada.
- O ano do número também tem erro (`75/75`, `572/256`): fora do período da legislatura, a proposição sai com a identificação como a fonte escreve e sem ano.
- O campo do autor traz um ou mais nomes, com vírgula, "e" ou rótulo de coautoria. Desde agosto de 2026, parte das linhas vem como `AUTORIA: DEPUTADO FULANO.`. Cada deputado entra, e o primeiro é o proponente.
- Autores são vinculados pela mesma chave de nome das despesas e votações nominais. Autor sem perfil na casa é descartado. Ementas passam pela guarda de privacidade.
- A listagem é UTF-8 com BOM e, em algumas páginas, um byte Windows-1252 (0x96) no meio do texto. O ETL lê com substituição, para não perder a paginação nem a página.
- No site em 2026-11-09, 5.573 proposições em 53 deputados da 31ª legislatura. Com a leitura nova, sobre as 328 páginas de 2026-12-03, 6.422 em 54.

### `ce-transparencia` e `ce-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.ce.gov.br/`
- Diário Oficial: `https://www.doe.seplag.ce.gov.br/`
- Mandato do Governador Elmano de Freitas integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes de Santa Catarina (ALESC & Governo do Estado)

### `alesc-deputados`: parlamentares em exercício

- URL base: `https://www.alesc.sc.gov.br/deputados/`
- 40 deputados estaduais em exercício na 20ª legislatura (2023–2027), com slug textual oficial, nome parlamentar, partido e foto oficial.
- Identificador canônico no projeto: `alesc-{slug}` (ex.: `alesc-alex-brasil`, `alesc-altair-silva`).

### `alesc-deputados-detalhes`: perfil biográfico e comissões

- URL base: `https://www.alesc.sc.gov.br/deputado/` e `https://portalelegis.alesc.sc.gov.br/comissoes-permanentes`
- Biografia parlamentar contendo dados de nascimento, formação educacional e atuação parlamentar.
- Comissões permanentes e temporárias com identificação de Presidente, Vice-Presidente e Membros via Portal e-Legis.
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `alesc-portal`: portal institucional e fotos

- URL base: `https://www.alesc.sc.gov.br/`
- Repositório de fotos oficiais dos parlamentares em alta resolução hospedadas no portal institucional.

### `alesc-despesas`: despesas dos gabinetes parlamentares

- URL base: `https://transparencia.alesc.sc.gov.br/gabinetes-parlamentares/csv/{ano}`
- Demonstrativos anuais em CSV (2023–2026), UTF-8 com BOM e separador `;`. Colunas: verba, descrição, conta, favorecido, trecho, data de referência e valor.
- Verbas como diárias, reembolsos, passagens, telefone, veículos, almoxarifado e aluguel. Valor negativo é estorno e entra como veio.
- O vínculo com o deputado usa o nome da conta (nome parlamentar ou civil, com mapa de apelidos no adaptador). Conta que não corresponde a um dos 40 deputados em exercício é descartada, e a contagem aparece na saída do `normalize`.
- Privacidade: o favorecido MEI vem como nome e CPF. O ETL remove a sequência de 11 dígitos (`Guarda.semCpf`). A coluna `trecho` não é usada.
- A fonte não traz CNPJ nem número de documento, e o favorecido vem vazio em cerca de 21% das linhas.

### `alesc-proposicoes`: proposições dos deputados estaduais

- URL base: `https://portalelegis.alesc.sc.gov.br/proposicoes/processo-legislativo?iniciativa={slug}&page={p}`
- Ingestão das listagens em HTML paginadas do portal e-Legis para os 40 parlamentares da 20ª legislatura (2023–2027).
- Mapeamento de apelidos e patentes institucionais de iniciativa (`SLUG_PARA_INICIATIVA`) para garantir 100% de cobertura dos deputados em exercício.
- O portal não recusa a iniciativa que não conhece: devolve a lista da casa inteira. A lista só vale quando a página traz marcada a iniciativa pedida (ADR-0177).
- Paginador interrompe a coleta de páginas anteriores assim que a última data da listagem for anterior ao início da legislatura (01/02/2023), economizando requisições.
- Extração de tipo, número, ano, identificação oficial, data de apresentação, ementa, situação e autores com detecção de proponente principal.
- No site em 2026-11-09, 2.103 proposições da 20ª legislatura em 40 deputados.

### `alesc-votacoes`: votações nominais em plenário

- URL base: `https://portalelegis.alesc.sc.gov.br/sessoes-plenarias?page={p}`. HTML por GET, sem autenticação. Validação em 2026-11-10.
- A lista traz as sessões plenárias da 20ª legislatura, da mais nova para a mais antiga, 10 por página, com título, data e situação. Em 2026-11-10, 64 páginas, de 2023-02-02 a 2026-11-10.
- Ordem do dia da sessão: `/sessoes-plenarias/{id}/ordem-do-dia`. Cada item traz a proposição, com o endereço dela, a autoria, o resultado, o tipo de votação (simbólica ou nominal) e a ementa.
- Extrato da votação nominal: `/extrato-votacao/{id}`, aberto pelo botão "Extrato de votação" da ordem do dia. Só responde com o cabeçalho `X-Requested-With: XMLHttpRequest`, que a própria página manda. Sem ele, a resposta é 405.
- O extrato traz o nome e o voto de quem votou. Não lista ausentes nem partido.
- O registro aponta para a ordem do dia da sessão, que o leitor consegue abrir.
- O deputado vem pelo nome, com o mesmo mapa de nomes das despesas (`NOMES_ALTERNATIVOS`).
- Votação simbólica não tem voto individual e fica fora.
- A lista desloca a cada sessão nova. As 3 primeiras páginas renovam todo dia, e as outras só são baixadas quando faltam. A sessão fica pelo id, que não muda.
- O id do e-Legis diferencia maiúsculas. No nome do arquivo em cache, cada maiúscula vira `_` e a minúscula, para o cache funcionar em disco que não diferencia maiúsculas.
- Na coleta de 2026-11-10, 226 votações nominais em 111 sessões, de 2023-03-21 a 2026-06-16, com 5.674 votos em 39 dos 40 deputados. Das 44 sessões realizadas de julho a novembro de 2026, nenhuma teve votação nominal.
- Carolline Sardá não aparece em nenhum extrato e fica sem votos. Os votos de 18 nomes sem perfil em exercício, de suplentes e de deputados que deixaram a Casa, ficam fora.

### `alesc-presenca`: presença em sessões plenárias

- URL base: `https://portalelegis.alesc.sc.gov.br/sessoes-plenarias/{id}/presenca`. HTML por GET, sem autenticação. Validação em 2026-11-10.
- A sessão vem da mesma lista de `alesc-votacoes`. Só a sessão ordinária tem a aba de presença aberta; na extraordinária, a aba vem desativada.
- Cada página lista os deputados da sessão com a situação: "Presente" ou "Ausência justificada". Não há outra situação nas 459 sessões coletadas.
- O deputado vem pelo nome, com o mesmo mapa de nomes das despesas e das votações.
- Cada sessão vira um evento no perfil, com a presença: `registrada` ou `ausencia_justificada`. O bloco cita a lista de sessões como fonte, e cada registro aponta para a página de presença da sessão.
- Na coleta de 2026-11-10, 459 sessões ordinárias de 2023-02-02 a 2026-11-05, com 16.707 registros nos 40 deputados: 12.307 presenças e 4.400 ausências justificadas. Os registros de 21 nomes sem perfil em exercício, de suplentes e de deputados que deixaram a Casa, ficam fora.

### `sc-transparencia` e `sc-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.sc.gov.br/`
- Diário Oficial: `https://portal.doe.sea.sc.gov.br/`
- Mandato do Governador Jorginho Mello integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes de Goiás (ALEGO & Governo do Estado)

### `alego-deputados`: parlamentares em exercício

- URL base: `https://portal.al.go.leg.br/deputados/em-exercicio`
- Deputados estaduais da 20ª legislatura (2023–2027), com ID numérico oficial, nome parlamentar e partido.
- Identificador canônico no projeto: `alego-{id}` (ex.: `alego-808`, `alego-51`, `alego-137`).

### `alego-deputados-detalhes`: perfil individual, biografia e comissões

- URL base: `https://portal.al.go.leg.br/deputados/perfil/`, `https://portal.al.go.leg.br/deputados/perfil-biografico/` e `https://portal.al.go.leg.br/comissoes/`
- Perfil com nome civil completo (`Nome Civil: ...`), data e município de nascimento, e histórico de legislaturas.
- Comissões permanentes e frentes parlamentares populando `orgaos_e_frentes` com papéis oficiais (Presidente, Vice-Presidente, Titular, Suplente).
- Dados de gabinete, telefones, e-mails institucionais e informações de parentesco descartados na ingestão por regra estrita de privacidade.

### `alego-portal`: portal institucional e fotos

- URL base: `https://portal.al.go.leg.br/`
- Repositório de fotos oficiais dos parlamentares em alta resolução hospedadas no servidor institucional `https://saba.al.go.leg.br/`.

### `alego-despesas`: verba indenizatória

- URL base: `https://transparencia.al.go.leg.br/api/transparencia/verbas_indenizatorias`. JSON, sem autenticação. Validação em 2026-11-06.
- Resumo do mês: `.json?ano={ano}&mes={mes}&todos=true`, com `deputado.id`, `valor_apresentado` e `valor_indenizado` por deputado.
- Detalhe: `/exibir.json?ano={ano}&mes={mes}&deputado_id={id}`. Grupos e subgrupos de despesa, e em cada lançamento o fornecedor (`nome`, `cnpj_cpf`), a data do documento, o número e os valores apresentado e indenizado.
- O `deputado.id` é o mesmo id do portal institucional (`alego-{id}`).
- O projeto usa o valor indenizado, que é o que a Casa pagou. Ano e mês são os da verba; a data é a do documento.
- `/periodos` lista os meses publicados: de 2014 a 2026, com 2026 até setembro na validação.
- O detalhe traz também o e-mail e as redes do gabinete. O projeto não guarda esses campos.
- Respondeu a provas nos EUA (Azure e AWS) e no Brasil em 2026-11-06. Em 2026-11-09 o mesmo host deixou de completar a conexão TCP na porta 443; as 51.156 despesas no site vêm da cópia em cache.
- Em 2026-11-28, responde à rede do mantenedor, e o runner segue sem completar a conexão. A coleta local trouxe 51.292 lançamentos em 43 deputados. A ALEGO entra pela coleta local cifrada (ADR-0034 e ADR-0096).

### `alego-votacoes`: votações nominais em plenário

- URL base: `https://transparencia.al.go.leg.br/api/transparencia/votacoes.json`. JSON anual com `?todos=true&ano={ano}&tipo=detalhes`.
- Detalhes nominais por pauta com `parlamentar`, `data_sessao`, `nome_sessao`, `ementa_projeto`, `pauta_id`, `tipo_voto` e `partido_sigla`.
- `ementa_projeto` traz a linha do autor e a do assunto: "AUTOR - DEPUTADO FULANO" e "ASSUNTO - INSTITUI...". Os rótulos têm erros de digitação. O autor escrito depois do assunto é de outro projeto, o vetado ou o apensado (ADR-0167).
- Não há número do projeto nem identificador da matéria.
- Casamento com deputados em exercício pelo nome normalizado (`chaveDoNome`), removendo títulos e patentes (Dr., Dra., Delegado, Coronel, Major, Professor, Pr.).
- Alimenta os blocos `votos` e `participacao_votacoes` dos parlamentares da 20ª legislatura (2023–2026).
- Desde 2025, cada voto vem em duas linhas iguais, uma com o nome em maiúsculas e outra com as iniciais maiúsculas. Em 2026-12-21, o arquivo de 2025 tinha 39.305 linhas para 19.962 votos. O ETL conta um voto por pessoa e votação (ADR-0142).
- Em 2026-11-09 o DNS de `transparencia.al.go.leg.br` resolvia e a conexão TCP na porta 443 expirava sem completar, a partir do runner do GitHub Actions e de sondas no Brasil e no exterior (`HttpConnectTimeoutException`, tempo de conexão 0). Aumentar o timeout de conexão não obtém o JSON enquanto o SYN for descartado.
- Os JSON anuais de votações ficaram inalcançáveis. No site em 2026-11-09, às 00:32 UTC, os perfis da ALEGO ficam sem bloco de votos. Não há total conferido na fonte.
- Em 2026-11-28, da rede do mantenedor, os quatro arquivos anuais (2023 a 2026) responderam 200: o de 2026 tem 18 MB e veio em 17 s. A coleta local trouxe 82.400 votos nominais em 42 deputados, e 1.700 linhas de quem não tem perfil em exercício.
- Os votos chegam ao site pela semente desde a publicação de 2026-12-01: 82.400 votos nominais em 42 deputados (ADR-0096), com a repetição da fonte. Sem ela, são 53.609 votos em 2.334 votações, no ensaio de 2026-12-21.

### `go-transparencia` e `go-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.go.gov.br/`
- Diário Oficial: `https://diariooficial.abc.go.gov.br/`
- Mandato do Governador Ronaldo Caiado integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes do Espírito Santo (ALES & Governo do Estado)

### `ales-deputados`: parlamentares em exercício

- URL base: `https://www.al.es.gov.br/Deputado/Lista`
- Deputados estaduais da 20ª legislatura (2023–2027), com ID numérico oficial (`idDeputado`) e nome parlamentar.
- Identificador canônico no projeto: `ales-{id}` (ex.: `ales-305`, `ales-27`, `ales-349`).
- A listagem renova todo dia: o perfil e o gabinete de quem sai do cargo mudam de resposta (ADR-0114).

### `ales-deputados-detalhes`: perfil individual, biografia e comissões

- URL base: `https://www.al.es.gov.br/Deputado/` e `https://www.al.es.gov.br/Comissao/`
- Perfil com nome civil completo, data e município de nascimento, partido e histórico parlamentar ("Sobre").
- 18 comissões permanentes populando `orgaos_e_frentes` com papéis oficiais (Presidente, Vice-Presidente, Membro Efetivo, Membro Suplente).
- O endereço do perfil de quem saiu do cargo leva a outra página, com status 200 e sem nome civil. Ela não troca a cópia do perfil (ADR-0114).
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `ales-portal`: portal institucional e fotos

- URL base: `https://www.al.es.gov.br/`
- Repositório de fotos oficiais dos parlamentares em alta resolução hospedadas no portal institucional `/appdata/anexos_internet/portal/deputados/`.

### `ales-proposicoes`: proposições

- URL base: `https://www3.al.es.gov.br/api/publico/proposicao/?pag={n}&qtd=20&ano={ano}&sigla={sigla}`. API NoPaper. Validação em 2026-11-07.
- Entram os tipos de autoria parlamentar: PL, PLC, PEC, PR, PDL, IND e REQ. Em 2024: 696 PL, 1.699 indicações, 140 PDL, 63 requerimentos, 58 PLC, 24 PR e 2 PEC. O ano tem 8.386 itens de todos os tipos, como pareceres e boletins de votação.
- Campos usados: `id`, `sigla`, `tipo`, `numero`, `ano`, `assunto` (ementa), `data`, `situacao` (Tramitando, Arquivado ou Apensado), `arquivo` (PDF do texto) e `AutorRequerenteDados.nomeRazao`. Nas amostras, `CoAutores` veio sempre nulo.
- Cada item traz a tramitação inteira, de 5 a 20 KB. O tempo do servidor cresce com o número de itens: a página de 200 leva cerca de 20 s.
- Quando um item tem campo nulo, a API responde 200 com `{"erro": true, "mensagem": "Nullable object must have a value."}` para a página inteira. Em 2022, o PL na posição 124 derrubava a página. O ETL usa página de 20 e refaz a página com erro item a item (`qtd=1`); só o item com defeito fica fora. A consulta sem tipo, em página grande, também responde erro.
- O autor vem pelo nome. O vínculo usa o nome sem acento e sem pontuação, igual ao nome do perfil. O gabinete (`setor`) não serve de vínculo: há proposição cujo autor não é o titular do gabinete.
- Duas grafias diferem do perfil e têm um só deputado possível: "Engenherio José Esmeraldo", com erro de digitação, e "Fábio Duarte de Almeida", nome completo registrado no gabinete do próprio deputado. Uma tabela no adaptador liga as duas.
- Na validação, 17.273 itens distintos de 2022 a 2026 nos sete tipos. 12.311 são de deputado em exercício, e os 30 têm proposição. Os outros 4.962 são de comissões, do Governador, de ex-deputados e de suplentes.
- 29 páginas vieram com erro e foram refeitas item a item. 52 itens não abrem nem sozinhos e ficam fora: 26 PL, 11 PR, 8 PDL e 5 PLC de 2023, e um PL e um PR de 2022.
- A primeira coleta levou 36 minutos. Depois, só o ano corrente atualiza, uma vez por semana.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `ales-cotas`: cotas parlamentares

- URL base: `https://www.al.es.gov.br/Transparencia/Api/CotasParlamentaresNovoTable/{mês inicial}/{mês final}/{ano}/{gabinete}/false`, na página `https://www.al.es.gov.br/Transparencia/CotasParlamentares`. O ETL pede um mês por vez. Validação em 2026-11-08.
- O gabinete é um id de setor do seletor da página (30 opções "Gab. Dep. ..."), diferente do id do deputado. O fragmento traz o nome civil do deputado, que o ETL compara com o nome civil do perfil. O perfil traz o nome com entidades HTML, e o ETL as decodifica antes de comparar.
- O id do gabinete é da pessoa: em 2026-12-03, cada um dos 30 tinha um só nome civil em todos os meses. O seletor só traz o gabinete de quem está no cargo.
- O gabinete fora do seletor segue respondendo pelos meses dele, sem o nome civil (conferido no 352). O ETL guarda o último ocupante de cada gabinete, e as despesas de quem saiu ficam com ele (ADR-0114).
- Por produto, o fragmento traz quantidade e "Valor Solicitado": é o valor que o gabinete pediu, não necessariamente o pago. Não há fornecedor. Produto de valor zero não vira linha. Em "Devolução de diária", o valor vem na coluna da quantidade.
- O fragmento também traz telefone e e-mail do deputado, que o ETL não lê.
- Mês sem registro responde "Nenhuma despesa encontrada". Em 2026-11-08, 70 de 70 meses assim, sorteados desde 2023-02, seguiram vazios na fonte.
- Na validação, 3.108 linhas de 2022 a 2026 nos 30 deputados, R$ 7.724.090,96: 486 em 2022, 1.004 em 2023, 645 em 2024, 587 em 2025 e 386 em 2026. A soma dos produtos bateu com o total de cada mês.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `es-transparencia` e `es-dioe`: Executivo estadual

- Transparência orçamentária: `https://transparencia.es.gov.br/`
- Diário Oficial: `https://ioes.dio.es.gov.br/`
- Mandato do Governador Renato Casagrande integrado ao modelo e ao arquivo histórico via candidaturas do TSE.
- O portal institucional da ALES (`www.al.es.gov.br`) descarta conexões de datacenters estrangeiros (timeout de conexão em runners internacionais do GitHub Actions); a coleta em ambiente nacional e a suíte de testes operam normalmente.


## Fontes do Pará (ALEPA & Governo do Estado)

### `alepa-deputados`: parlamentares em exercício

- URL base: `https://www.alepa.pa.gov.br/Home/Page/Deputados`
- Deputados estaduais da 61ª legislatura (2023–2027), com ID numérico oficial (`IdApPortAgentePolitico`), nome parlamentar, foto oficial e partido.
- Identificador canônico no projeto: `alepa-{id}` (ex.: `alepa-1024`, `alepa-1011`).

### `alepa-deputados-detalhes`: perfil individual, biografia e comissões

- URL base: `https://www.alepa.pa.gov.br/Institucional/Deputado/` e `https://www.alepa.pa.gov.br/Home/Page/ComissoeseRepresentacoes`
- Perfil com nome civil completo, data de nascimento, partido e biografia oficial ("bioContent").
- Comissões permanentes e representações populando `orgaos_e_frentes` com vínculos determinísticos pelos identificadores oficiais dos parlamentares (Presidente, Vice-Presidente, Titular e Suplente).
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `alepa-votacoes`: votações nominais em plenário

- URL base: `https://www.alepa.pa.gov.br/Legislativo/VotacoesNominais`. HTML por GET, sem autenticação. Validação em 2026-11-09.
- Lista do mês: `?ano={ano}&mes={mes}`, 12 votações por página. Cada item leva ao detalhe `/Legislativo/DetalhesVotacaoNominal?IdProposicao={id}&IdVotacao={id}`.
- A primeira página declara quantas há (`pageCount`). As seguintes vêm por POST de `/Legislativo/CardViewVotacoesNominais`, com o comando `NEXTPAGE`, o estado da página anterior e o cookie da sessão (ADR-0087). Validação em 2026-12-22, com os quatro meses que têm duas páginas. Nenhum tem três.
- Detalhe: cabeçalho com sessão, projeto, data, autor, turno e resultado. Depois vêm as seções SIM, NÃO, ABSTENÇÃO e NÃO VOTARAM, com o nome e o partido de cada deputado.
- Cada detalhe lista os 41 deputados em exercício na data. Quem não votou fica na seção NÃO VOTARAM.
- Não há ementa. O projeto aparece pelo tipo e pelo número.
- O deputado vem pelo nome, sem id. O vínculo é pelo nome do perfil, sem acento e sem pontuação.
- Quatro deputados em exercício aparecem com outra grafia, como "CARLOS BORDALO" para o perfil "Deputado Bordalo". A tabela `GRAFIAS_DAS_VOTACOES` liga cada grafia a um perfil. Cada uma foi conferida pelo nome completo, pelo partido e pelo período dos votos.
- Votos de quem não tem perfil em exercício ficam fora. Na coleta de 2026-11-10, foram 21 nomes: 18 da legislatura anterior, com votos só em 2022, e 3 que deixaram a Casa depois, com o último voto em dezembro de 2024 ou em março de 2026.
- O partido é o da página de votos, às vezes como federação (`FE PT PV PCdoB`).
- Lista vazia e detalhe sem voto são confirmados com novas consultas quando baixados, e não trocam a cópia que tem dado (ADR-0131). O servidor responde 200 sem os votos quando falha.
- Na coleta de 2026-12-22, 217 votações de 2022-03-22 a 2026-12-16. Em 22 dos 60 meses não houve votação nominal, entre eles janeiro e julho de todos os anos.
- Mesmo host dos perfis, que o CI coleta desde 2026-11-06.

### `alepa-proposicoes`: proposições (ADR-0087)

- Primeira página: POST `https://www.alepa.pa.gov.br/Legislativo/CallbackPanelProposicoes` com `DXCallbackName=cbpProposicoes`, `__DXCallbackArgument=c0:`, `model[IdTipoProposicao]={tipo}` e `model[Ano]={AAAA}`. Validação em 2026-11-21.
- Tipos (`/Legislativo/GetTipoProposicoes`): 1 PDL, 2 PEC, 3 PL ordinária, 4 PLC, 5 PR.
- Páginas seguintes: POST `/Legislativo/CardViewProposicoes` com `DXCallbackName=cardViewProposicoes`, o argumento prefixado pelos tamanhos ("c0:GB|20;12|PAGERONCLICK3|PN1;" para a página 2) e o `stateObject` da página anterior em `cardViewProposicoes`. Exige o cookie `ASP.NET_SessionId` do primeiro callback.
- Cada cartão: autor em `<h3>`, "TIPO Nº n/AAAA, DE dd/mm/AAAA" em `<span>`, ementa em `<p>` e o link do detalhe (`DetalhesProposicao?IdProposicao=...`). Dez por página.
- Em 2026-11-21: 880 PLs em 2023, 739 em 2024, 882 em 2025 e 710 em 2026.
- PEC e PLC vêm desde 2019, para a ementa das votações nominais, que começam em 2022 e às vezes são de projeto de anos antes (ADR-0151).
- O painel também responde 200 com "Não foi encontrada nenhuma proposição" quando falha. O ano sem nenhum cartão é pedido de novo a cada coleta (ADR-0131).
- As proposições de cada deputado seguem de 2023 em diante.
- O link do detalhe traz três códigos, que a fonte não documenta: `situacao`, `decisao` e `veto` (ADR-0092). Conferido em 44 páginas de detalhe, em 2026-11-23: `decisao=0` é a sanção, `decisao=1` é o veto, total com `veto=0` e parcial com `veto=1`, e `decisao=-1` é a falta de decisão do Governo. `situacao=1` aparece em PEC, PDL e PR, que não vão à sanção. Nas 3.680 proposições: 1.806 com sanção, 72 com veto total e 58 com veto parcial.
- A página de detalhe traz a situação ("EM ANDAMENTO", "ARQUIVADO", "RETIRADO") e a tramitação. Leva cerca de 7 s no servidor e não é coletada.

### `alepa-portal`: portal institucional e fotos

- URL base: `https://www.alepa.pa.gov.br/`
- Repositório de fotos oficiais dos parlamentares em alta resolução hospedadas no portal institucional `https://alepa.quartertec.com.br/Content/Portal/PerfilAgentePolitico/`.

### `pa-transparencia` e `pa-ioepa`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.pa.gov.br/`
- Diário Oficial: `https://www.ioepa.com.br/`
- Mandato do Governador Helder Barbalho integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes de Pernambuco (ALEPE & Governo do Estado)

### `alepe-deputados`: parlamentares em exercício

- URL base: `https://www.alepe.pe.gov.br/parlamentares/`
- Deputados estaduais da 20ª legislatura (2023–2027), com slug oficial, nome parlamentar, foto oficial e sigla partidária.
- Identificador canônico no projeto: `alepe-{slug}` (ex.: `alepe-abimael-santos`, `alepe-dani-portela`).

### `alepe-deputados-detalhes`: perfil individual, biografia e comissões

- URL base: `https://www.alepe.pe.gov.br/parlamentar/` e `https://www.alepe.pe.gov.br/comissao/`
- Perfil com nome civil completo, naturalidade, partido, redes sociais oficiais e biografia parlamentar oficial.
- Comissões permanentes e especiais populando `orgaos_e_frentes` com vínculos determinísticos pelos identificadores dos parlamentares (Presidente, Vice-Presidente e Titular).
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `alepe-portal`: portal institucional e fotos

- URL base: `https://www.alepe.pe.gov.br/`
- Repositório de fotos oficiais dos parlamentares em WebP e JPEG de alta resolução hospedadas no portal em `wp-content`.

### `alepe-proposicoes`: proposições

- URL base: `https://dadosabertos.alepe.pe.gov.br/api/v1/proposicoes/{lista}/?ano={ano}`, com `lista` igual a `projetos`, `indicacoes` ou `requerimentos`. Validação em 2026-11-07.
- XML em UTF-8. Cada item traz `docid`, `numero`, `ano`, `tipo`, `subtipo`, `ementa` e `dataPublicacao`, e a lista de autores com `nome` e `tipo` (DEPUTADO, COMISSAO ou EXTERNO). A lista não traz situação de tramitação.
- Em 2024: 945 projetos, 3.220 indicações e 1.322 requerimentos. A ementa de indicações e requerimentos é o texto em HTML, com entidades. O ETL tira a marcação e troca as entidades pelo caractere.
- O autor vem só pelo nome parlamentar. O vínculo usa o nome sem acento e sem pontuação, igual ao nome do perfil. Os 49 deputados em exercício casaram. Na validação, 26.920 autorias de 2022 a 2026; as 3.045 de 30 ex-deputados ficam fora.
- Página oficial de cada proposição: `https://proposicoes.alepe.pe.gov.br/proposicoes/detalhes?docid={docid}&tipoprop={p, i ou r}`. É a rota da aplicação oficial de consulta, lida no código dela. A página carrega o item por `.../api/v1/proposicoes/projetos/?docid={docid}&tipoprop={p, i ou r}`, que respondeu 200 para os três tipos.
- O arquivo de indicações passa de 100 mil caracteres de entidades, o limite do leitor XML do JDK desde a versão 24. O leitor recusa DTD, e o ETL sobe esse limite só para essas listas.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `alepe-despesas`: verba indenizatória

- URL base: `https://www.alepe.pe.gov.br/servicos/transparencia/adm/`. Os endereços saíram do código do Portal da Transparência (`transparencia.alepe.pe.gov.br`), uma aplicação de página única. Validação em 2026-11-07.
- `../dep/deputados.php?leg=-16` lista 163 deputados de várias legislaturas, com `id` do portal e `nome`. O `id` não é o do perfil. A lista traz e-mail, que o ETL não lê.
- `verbaindenizatoria-rubricas.php?ano={ano}`: a legenda das rubricas do ano. A rubrica de cada nota é o `numero_categoria`. O portal usa a posição na lista, que dá o mesmo resultado.
- `verbaindenizatoria-dep-meses.php?dep={id}&ano={ano}`: os meses com documento.
- `verbaindenizatoria.php?dep={id}&ano={ano}&mes={mes}`: os documentos do mês. `tipo` P é o pedido; outro valor é complemento. Traz `docid`, `numero` e `total` (com vírgula decimal). O campo `mes` vem com acento quebrado, e o ETL usa o mês da consulta.
- `verbaindenizatorianotas.php?docid={docid}`: as notas do documento, com `rubrica`, `sequencial`, `data` (dd/mm/aaaa), `cnpj`, `empresa` e `valor`. Não traz número de nota fiscal: o campo de documento da despesa leva "Pedido {número}" ou "Complemento {número}".
- No Abimael Santos, de 2023 a 2026, a soma das notas bateu com o total de cada um dos 51 documentos, e todos os CNPJs tinham 14 dígitos. A verba atual, com rubricas por ano, começa em maio de 2022.
- O vínculo com o perfil é pelo nome, sem acento e sem pontuação. Nome repetido na lista do portal fica fora. "João Paulo do PT" (nome do perfil) não casa com "João Paulo" (PT, id 4496), que não tem verba de 2022 a 2026 e pode ser um homônimo antigo. "Cayo Albino" e "Junior Matuto" não estão na lista. Os três ficam sem despesa.
- Na validação, 3.335 documentos de 44 deputados, de 2022 a 2026, com R$ 104.790.852,37 no total: 409 documentos (R$ 8,44 milhões) em 2022, a partir de maio; 748 (R$ 18,15 milhões) em 2023; 827 (R$ 26,50 milhões) em 2024; 807 (R$ 29,37 milhões) em 2025; e 544 (R$ 22,34 milhões) em 2026, até outubro. São 10.450 lançamentos: 1.067, 2.207, 2.755, 2.665 e 1.756 por ano. Delegada Gleide Ângelo e Izaías Régis têm id no portal e nenhum documento no período.
- O servidor responde 200 com lista vazia, em vez de erro, em parte das consultas. Na primeira coleta, a 4 consultas por segundo (o ritmo padrão do ETL), 39 de 74 listas de meses vieram vazias, e 166 de 2.311 documentos vieram sem nota, embora a fonte tivesse dado para todos. O ETL guardou as vazias, e o site chegou a publicar 6.696 lançamentos e R$ 68,19 milhões, com R$ 6,07 milhões numa categoria "Sem detalhamento na fonte". Depois da correção, são 10.450 lançamentos e R$ 104,79 milhões. A vazia é intermitente: 7 documentos seguiram vazios em três consultas seguidas e voltaram com dado cerca de uma hora depois.
- O ETL espaça as consultas a esse host em 0,9 s. Toda lista vazia é consultada de novo, até 3 vezes no total, inclusive a vazia já guardada em coleta anterior. O que segue vazio é consultado mais uma vez no fim, depois de 45 s. Em 2026-11-08, só seguiram vazias 35 listas de meses de deputados sem verba no ano, e a fonte também as devolve vazias.
- Auditoria de 2026-11-08, a 1 consulta por segundo: as 230 listas de meses, 250 listas de documentos e 200 notas amostradas do cache são iguais às da fonte, exceto os 7 documentos acima, que foram refeitos.
- Documento com total e sem nenhuma nota entra como linha única, com a categoria "Sem detalhamento na fonte" e a fonte no próprio documento, para o total do deputado não ficar abaixo do que a fonte declara. Depois das confirmações, nenhum documento ficou assim.
- 182 notas ficam sem CNPJ: o campo vem vazio ou com CPF, e o ETL descarta o CPF. A fonte grafa o mesmo fornecedor com caixa diferente ("DAVIDSON MENDONÇA FIGUEIROA", "Davidson Mendonça Figueiroa"), e o ETL mantém o texto.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `pe-transparencia` e `pe-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://web.transparencia.pe.gov.br/`
- Diário Oficial: `https://diariooficial.cepe.com.br/` (CEPE)
- Mandato da Governadora Raquel Lyra integrado ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes do Distrito Federal (CLDF & Governo do Distrito Federal)

### `cldf-deputados`: parlamentares distritais em exercício

- URL base: `https://www.cl.df.gov.br/deputados`. Validação em 2026-12-03.
- Deputados distritais da 9ª legislatura (2023–2026), com o endereço da página de cada um, nome parlamentar, foto oficial e partido.
- O portal foi refeito entre 2026-11-21 e 2026-11-28 (ADR-0104). O endereço `deputados-2023-2026` redireciona para a lista da legislatura atual.
- A lista diz a legislatura ("9ª legislatura"). O ETL só lê a da 9ª: depois da posse de 2027-01-06, a mesma página passa a trazer a 10ª.
- O portal dá o período de exercício da 9ª legislatura como 01/01/2023 a 31/12/2026 (`https://www.cl.df.gov.br/todos-os-deputados`).
- Identificador canônico no projeto: `cldf-{slug}`. O slug é o endereço que a página tinha no portal anterior (ex.: `cldf-chico-vigilante-2019-2022`). O portal redireciona cada endereço antigo para o novo, e 13 mudaram.

### `cldf-deputados-detalhes`: perfil individual, biografia e comissões

- URL base: `https://www.cl.df.gov.br/{slug}?legislatura=9` e `https://www.cl.df.gov.br/comissoes-permanentes`
- Perfil biográfico individual e atuação parlamentar no portal Liferay da CLDF.
- A 8ª legislatura (2019 a 2022) vem de `https://www.cl.df.gov.br/todos-os-deputados?legislatura=8` e da ficha `{slug}?legislatura=8`, que traz o "Histórico de substituição por suplente" com os períodos (ADR-0164). Validação em 2026-12-22.
- As redes sociais saem da lista de redes da pessoa. A página traz também as redes da Câmara Legislativa e os botões de compartilhar, que ficam fora.
- 16 comissões permanentes populando `orgaos_e_frentes` com vínculos determinísticos pelos identificadores e nomes dos parlamentares (Presidente, Vice-Presidente, Membro e Suplente).
- Dados de gabinete, telefones e e-mails institucionais descartados na ingestão por regra estrita de privacidade.

### `cldf-portal`: portal institucional e fotos

- URL base: `https://www.cl.df.gov.br/`
- Repositório de fotos oficiais dos parlamentares em alta resolução hospedadas no portal em `/documents/`.

### `cldf-proposicoes`: proposições

- URL base: `https://ple.cl.df.gov.br/pleservico/api/public/proposicao/filter?page={n}&size=2000&sort=id,asc`. POST com o filtro no corpo, por exemplo `{"ano": 2024}`. Validação em 2026-11-07.
- A página tem no máximo 2.000 itens. O campo `last` vem sempre falso, e a página além do total responde 500. O ETL calcula o número de páginas pelo `totalElements` da primeira. Com a ordem por `id`, as páginas de 2022 a 2026 não repetem item, e a soma bate com o total.
- Itens por ano: 3.339 (2022), 6.903 (2023), 4.931 (2024), 4.921 (2025) e 3.133 (2026, até a validação).
- Campos usados: `id`, `tipoProposicao`, `siglaNumeroAno`, `ementa`, `autoria`, `etapa`, `temaNome` e `dataLeitura`. A lista não traz situação: a etapa da tramitação entra como situação, como a fonte escreve. Os temas vêm entre `#` ("#Educação#Urbanismo#").
- `autoria` é texto, com os autores separados por vírgula e às vezes repetidos. Só entra autor "Deputado" ou "Deputada" cujo nome, sem o cargo e sem acento, é o de um deputado em exercício. Os 24 casaram. Nome de comissão com vírgula conta como dois autores na `ordem_assinatura`.
- Na validação, 26.090 autorias de 2022 a 2026. As de 15 ex-deputados, do Poder Executivo, da Mesa e das comissões ficam fora. Uma autoria grafa "Roosevelt Vilela Pires", nome diferente do perfil, e também fica fora.
- Página oficial de cada proposição: `https://ple.cl.df.gov.br/#/proposicao/{id}/consultar`. É o link que a própria aplicação do PLe monta, lido no código dela. Os dados vêm de `.../api/public/proposicao/{id}/detalhe`, que respondeu 200 com o item.
- A aplicação usa reCAPTCHA só na verificação de autenticidade de documento. A consulta de proposições não pede token.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).

### `df-transparencia` e `df-dodf`: Executivo distrital

- Transparência orçamentária: `https://www.transparencia.df.gov.br/`
- Diário Oficial: `https://dodf.df.gov.br/`
- Mandato do Governador Ibaneis Rocha integrado ao modelo e ao arquivo histórico via candidaturas do TSE.
- Desde 2026-03-30, a governadora é Celina Leão, por contribuição (ADR-0098).


## Fontes de Mato Grosso (ALMT & Governo do Estado)

### `almt-deputados`: parlamentares estaduais em exercício

- URL base: `https://www.al.mt.gov.br/parlamento/deputados`
- Relação oficial dos 24 deputados estaduais em exercício na 20ª Legislatura (2023–2027), com id numérico oficial, nome parlamentar, foto oficial e sigla partidária.
- Identificador canônico no projeto: `almt-{id}` (ex.: `almt-129`, `almt-401`, `almt-56`).
- Aberto a conexões nacionais e internacionais sem restrição geográfica.

### `almt-deputados-detalhes`: perfil individual, biografia e links oficiais

- URL base: `https://www.al.mt.gov.br/parlamento/deputados/{id}/perfil`
- Perfil biográfico individual contendo nome civil completo, filiação partidária, votação na eleição de 2022, biografia oficial e canais oficiais de comunicação.
- Dados de contato pessoal, telefones e e-mails institucionais descartados na normalização por regra estrita de privacidade.

### `almt-mesa-diretora`: composição da Mesa Diretora por sessão legislativa

- URL base: `https://www.al.mt.gov.br/parlamento/legislatura/21/sessao-legislativa`
- Relação dos cargos da Mesa Diretora (Presidente, Vice-Presidentes e Secretários) nas 4 sessões legislativas da 20ª Legislatura (2023 a 2026), populando `orgaos_e_frentes` com vínculos determinísticos pelos identificadores e nomes dos parlamentares.

### `almt-proposicoes`: proposições (ADR-0085)

- Pesquisa do portal: `https://www.al.mt.gov.br/proposicao?almt_form_proposicao_search_proposicao%5BtipoPropositura%5D={tipo}&almt_form_proposicao_search_proposicao%5Bano%5D={AAAA}&page={n}`. HTML, dez itens por página, em ordem de número. Validação em 2026-11-21.
- Tipos usados: 11 (PEC), 2 (PLC), 1 (PL), 3 (PDL) e 4 (PR). O formulário tem também indicação, moção, ofício, requerimento e veto.
- Cada item: a ementa em `<h3 class="fs-16">`, a linha "{tipo} nº {n}/{ano} {autor} - Protocolo nº ...", o id do documento (`collapse-group-{id}`) e o PDF em `/storage/webdisco/`.
- Tramitação em `/proposicao/{id}/tramitacoes`, uma página por proposição, coletada para o último andamento (ADR-0088). Cada página renova uma vez por semana. A coleta lê primeiro a tramitação sem cópia e depois a de cópia mais antiga (ADR-0121).
- Detalhe em `/proposicao/cpdoc/{id}/visualizar`, não coletado.
- Em 2026-12-03 e 2026-12-04, o portal respondeu HTTP 429 com a coleta a 2,1 pedidos por segundo, e nenhum 429 a 2,0. A coleta espaça os pedidos em 600 ms (ADR-0121).
- Desde 2026-12-05, a pesquisa e a tramitação respondem HTTP 302 para `/challenge`, a página de um desafio do Cloudflare Turnstile, com HTTP 200. Conferido em 2026-12-10. O projeto não contorna o desafio (ADR-0124).
- A coleta só guarda a página pedida: a lista com o formulário `almt_form_proposicao_search_proposicao`, e a tramitação com o quadro `proposicao-tramitacoes-{id}`. Outra resposta é falha: vale a última cópia válida, com a data dela, e a fonte fica parcial (ADR-0124).
- Com o desafio, a coleta pede até três páginas da pesquisa e três da tramitação por execução.
- A API oficial (`api.al.mt.gov.br/api/v1/ssl/proposicao/`) responde 401: exige OAuth com credencial da Casa.
- `robots.txt`, em 2026-12-03: `Disallow: /proposicao?`, que é a pesquisa (ADR-0113).

### `almt-portal`: fotos oficiais em alta resolução

- URL base: `https://storage.al.mt.gov.br/`
- Servidor institucional de mídia da Assembleia Legislativa de Mato Grosso com fotografias oficiais dos parlamentares em alta definição.

### `mt-transparencia` e `mt-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://www.transparencia.mt.gov.br/`
- Diário Oficial: `https://www.iomat.mt.gov.br/`
- Mandatos do Governador Mauro Mendes (2019–2022 e 2023–2026) integrados ao modelo e ao arquivo histórico via candidaturas do TSE.


## Fontes de Mato Grosso do Sul (ALEMS & Governo do Estado)

### `alems-deputados`: parlamentares estaduais em exercício

- URL base: `https://al.ms.gov.br/Partidos/Lista`
- Relação oficial dos 24 deputados estaduais em exercício na 12ª Legislatura (2023–2027) por bancada partidária, com id numérico oficial, nome parlamentar, foto oficial e sigla partidária.
- Identificador canônico no projeto: `alems-{id}` (ex.: `alems-35`, `alems-6`, `alems-2043`).
- Aberto a conexões nacionais e internacionais sem restrição geográfica.

### `alems-deputados-detalhes`: perfil individual, biografia e fotos oficiais

- URL base: `https://al.ms.gov.br/Deputados/Visualizar/{id}`
- Perfil biográfico individual contendo nome parlamentar, filiação partidária, fotografia oficial em alta resolução, biografia oficial e canais oficiais de comunicação.
- Dados de contato pessoal, telefones e e-mails institucionais descartados na normalização por regra estrita de privacidade.

### `alems-mesa-diretora`: composição da Mesa Diretora e legislatura

- URL base: `https://al.ms.gov.br/Paginas/783/12-legislatura`
- Relação dos cargos da Mesa Diretora da 12ª Legislatura (Presidente, Vice-Presidentes e Secretários), populando `orgaos_e_frentes` com vínculos determinísticos pelos identificadores e nomes dos parlamentares.
- O período do cargo é o que a página escreve entre o título da Mesa e a tabela. Em 2026-12-03: "Fevereiro de 2023 a Janeiro de 2025". Sem o texto, o cargo sai sem data (ADR-0119).

### `alems-portal`: fotos oficiais em alta resolução

- URL base: `https://al.ms.gov.br/upload/Deputy/`
- Repositório institucional de imagens da Assembleia Legislativa de Mato Grosso do Sul com fotografias oficiais dos parlamentares.

### `ms-transparencia` e `ms-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.ms.gov.br/`
- Diário Oficial: `https://diariooficial.al.ms.gov.br/`
- Mandato do Governador Eduardo Riedel (2023–2026) e histórico estadual integrados ao modelo via candidaturas do TSE.


## Fontes da Paraíba (ALPB & Governo do Estado)

### `alpb-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl3.al.pb.leg.br/api/parlamentares/mandato/?legislatura=20`
- Relação oficial dos deputados estaduais da 20ª Legislatura (2023–2027) via API REST JSON do SAPL 3, identificando deputados titulares (36 vagas) e suplentes com mandato exercido.
- Identificador canônico no projeto: `alpb-{id}` (ex.: `alpb-89`, `alpb-157`).
- Aberto internacionalmente a requisições diretas via HTTPS sem restrição de rede.

### `alpb-parlamentares`: perfis parlamentares e fotografias

- URL base: `https://sapl3.al.pb.leg.br/api/parlamentares/parlamentar/`
- Cadastro individual contendo nome parlamentar, nome civil completo, biografia oficial e link para a foto institucional.
- Telefones e e-mails institucionais de gabinete descartados na normalização por regra de privacidade.

### `alpb-mesa-diretora`: composição da Mesa Diretora por sessão legislativa

- URL base: `https://sapl3.al.pb.leg.br/api/parlamentares/composicaomesa/`
- Composição dos cargos da Mesa Diretora nas sessões legislativas da 20ª Legislatura (Presidente, Vice-Presidentes, Secretários e Corregedores).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).
- A lista geral tem 186 linhas em duas páginas. A composição é pedida por Mesa. A de 2026 está vazia na fonte (conferido em 2026-12-03).

### `alpb-filiacao`: histórico partidário e filiação vigente

- URL base: `https://sapl3.al.pb.leg.br/api/parlamentares/filiacao/`
- Filiações partidárias e determinação da legenda vigente do parlamentar.

### `alpb-proposicoes`: matérias legislativas dos deputados estaduais

- URL base: `https://sapl3.al.pb.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Catálogo de matérias e proposições legislativas (projetos de lei, requerimentos, indicações) apresentadas pelos deputados estaduais na 20ª Legislatura.
- Metadados incluem tipo, número, ano, ementa, situação de tramitação, data de apresentação e link oficial do inteiro teor.
- Matéria de cada votação nominal, de qualquer autor (ADR-0151): `?tipo={tipo}&ano={ano}&numero__gte={número}&o=numero`. Em 2026-12-22, 10 consultas acharam a matéria das 301 votações.
- Cadastro de autores, `base/autor/?page_size=100&page={n}`, para o nome de quem assina a matéria votada (ADR-0155). Em 2026-12-22, 239 autores em 3 consultas.

### `alpb-portal`: fotografias oficiais

- URL base: `https://sapl3.al.pb.leg.br/media/sapl/public/parlamentar/`
- Repositório de imagens oficiais dos parlamentares hospedadas no SAPL da Assembleia Legislativa da Paraíba.

### `alpb-votacoes`: votações nominais em plenário

- URL base: `https://sapl3.al.pb.leg.br/api/sessao/votoparlamentar/`
- Registros individuais de voto nominal na 20ª Legislatura, com campos `ip` e `user` removidos antes de gravar no cache bruto.

### `alpb-presenca`: presença em sessões plenárias

- URL base: `https://sapl3.al.pb.leg.br/api/sessao/sessaoplenariapresenca/`
- Lista presenças registradas em sessões plenárias da 20ª Legislatura via `sessao/sessaoplenaria/` e `sessao/sessaoplenariapresenca/`.

### `pb-transparencia` e `pb-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.pb.gov.br/`
- Diário Oficial: `https://auniao.pb.gov.br/`
- Mandato do Governador João Azevêdo (2019–2022 e 2023–2026) e candidaturas integrados via TSE.


## Fontes do Amazonas (ALEAM & Governo do Estado)

### `aleam-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.am.leg.br/api/parlamentares/mandato/?legislatura=20`
- Relação oficial dos deputados estaduais da 20ª Legislatura (2023–2027) via API REST JSON do SAPL, identificando deputados titulares (24 vagas) e suplentes com mandato exercido.

### `aleam-parlamentares`: perfis parlamentares e biografias

- URL base: `https://sapl.al.am.leg.br/api/parlamentares/parlamentar/`
- Cadastro individual contendo identificador numérico, nome parlamentar, nome civil completo, biografia oficial e URL da fotografia oficial.

### `aleam-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.am.leg.br/api/parlamentares/composicaomesa/`
- Cargos da Mesa Diretora nas sessões legislativas da 20ª Legislatura (Presidente, Vice-Presidentes, Secretários, etc.).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `aleam-filiacao`: filiação partidária oficial

- URL base: `https://sapl.al.am.leg.br/api/parlamentares/filiacao/`
- Filiações partidárias e determinação da legenda vigente do parlamentar.

### `aleam-proposicoes`: matérias legislativas dos deputados estaduais

- URL base: `https://sapl.al.am.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Catálogo de matérias e proposições legislativas apresentadas pelos deputados estaduais na 20ª Legislatura.
- Metadados incluem tipo, número, ano, ementa, situação de tramitação, data de apresentação e link oficial do inteiro teor.
- Sob carga, a API responde 503 e, às vezes, 404 a uma página que existe (2026-12-04). O 404 conta como falha da coleta, e a página volta na execução seguinte (ADR-0120).
- Matéria de cada votação nominal, de qualquer autor (ADR-0151): `?tipo={tipo}&ano={ano}&numero__gte={número}&o=numero`. Em 2026-12-22, 93 consultas acharam a matéria das 3.397 votações.
- Cadastro de autores, `base/autor/?page_size=100&page={n}`, para o nome de quem assina a matéria votada (ADR-0155). Em 2026-12-22, 134 autores em 2 consultas.

### `aleam-portal`: fotografias oficiais

- URL base: `https://sapl.al.am.leg.br/media/sapl/public/parlamentar/`
- Repositório de imagens oficiais dos parlamentares hospedadas no SAPL da Assembleia Legislativa do Amazonas.

### `aleam-votacoes`: votações nominais em plenário

- URL base: `https://sapl.al.am.leg.br/api/sessao/votoparlamentar/`
- Registros individuais de voto nominal na 20ª Legislatura, com campos `ip` e `user` removidos antes de gravar no cache bruto.

### `aleam-presenca`: presença em sessões plenárias

- URL base: `https://sapl.al.am.leg.br/api/sessao/sessaoplenariapresenca/`
- Lista presenças registradas em sessões plenárias da 20ª Legislatura via `sessao/sessaoplenaria/` e `sessao/sessaoplenariapresenca/`.

### `am-transparencia` e `am-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.am.gov.br/`
- Diário Oficial: `https://diario.imprensaoficial.am.gov.br/`
- Mandato do Governador Wilson Lima (2019–2022 e 2023–2026) e candidaturas integrados via TSE.


## Fontes de Alagoas (ALEAL & Governo do Estado)

### `aleal-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.al.leg.br/api/parlamentares/mandato/?legislatura=35`
- Relação oficial dos deputados estaduais da 20ª Legislatura (2023–2027, identificada como legislatura 35 no sistema) via API REST JSON do SAPL, identificando deputados titulares (27 vagas) e suplentes com mandato exercido.
- O SAPL mantém aberto o mandato de quem já saiu. Em 2026-12-03, a regra só do SAPL dava 33 deputados em exercício para 27 cadeiras. Em exercício é quem também está na página da legislatura do portal (`aleal-em-exercicio`, ADR-0118).

### `aleal-parlamentares`: perfis parlamentares e biografias

- URL base: `https://sapl.al.al.leg.br/api/parlamentares/parlamentar/`
- Cadastro individual contendo identificador numérico, nome parlamentar, nome civil completo, biografia oficial e URL da fotografia oficial.

### `aleal-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.al.leg.br/api/parlamentares/composicaomesa/`
- Cargos da Mesa Diretora nas sessões legislativas da 20ª Legislatura (Presidente, Vice-Presidentes, Secretários e Suplentes).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `aleal-filiacao`: filiação partidária oficial

- URL base: `https://sapl.al.al.leg.br/api/parlamentares/filiacao/`
- Filiações partidárias e determinação da legenda vigente do parlamentar.

### `aleal-proposicoes`: matérias legislativas dos deputados estaduais

- URL base: `https://sapl.al.al.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Catálogo de matérias e proposições legislativas apresentadas pelos deputados estaduais na 20ª Legislatura.
- Metadados incluem tipo, número, ano, ementa, situação de tramitação, data de apresentação e link oficial do inteiro teor.

### `aleal-portal`: fotografias oficiais

- URL base: `https://sapl.al.al.leg.br/media/sapl/public/parlamentar/`
- Repositório de imagens oficiais dos parlamentares hospedadas no SAPL da Assembleia Legislativa de Alagoas.

### `aleal-em-exercicio`: deputados que exercem o mandato (ADR-0118)

- URL base: `https://www.al.al.leg.br/processo-legislativo/20-a-legislatura`. Validação em 2026-12-03.
- A página lista os deputados que exercem o mandato, cada um com o link da ficha no SAPL (`sapl.al.al.leg.br/parlamentar/{id}`). No fim, sob o título "Parlamentares eleitos mas que não estão exercendo o mandato", vêm os eleitos fora do cargo.
- O ETL lê os ids do SAPL antes desse título. Em 2026-12-03: 27 ids, um por cadeira.
- O cache guarda só a lista de ids, renovada uma vez por semana.
- A lista só vale inteira. Se um id dela não tem mandato aberto no SAPL, ou se ela traz menos da metade dos que têm, vale o SAPL, e a fonte fica `parcial` no grupo `listagem`.
- A URL traz o número da legislatura e muda na virada de 2027.

### `al-transparencia` e `al-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.al.gov.br/`
- Diário Oficial: `https://diario.imprensaoficial.al.gov.br/`
- Mandato do Governador Paulo Dantas (2022 e 2023–2026) e candidaturas integrados via TSE.


## Fontes de Rondônia (ALERO & Governo do Estado)

### `alero-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.ro.leg.br/api/parlamentares/mandato/?legislatura=11`
- Relação oficial dos deputados estaduais da 11ª Legislatura (2023–2027) via API REST JSON do SAPL, identificando deputados titulares (24 vagas) e suplentes com mandato exercido.

### `alero-parlamentares`: perfis parlamentares e biografias

- URL base: `https://sapl.al.ro.leg.br/api/parlamentares/parlamentar/`
- Cadastro individual contendo identificador numérico, nome parlamentar, nome civil completo, biografia oficial e URL da fotografia oficial.

### `alero-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.ro.leg.br/api/parlamentares/composicaomesa/`
- Cargos da Mesa Diretora nas sessões legislativas da 11ª Legislatura (Presidente, Vice-Presidentes e Secretários).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `alero-filiacao`: filiação partidária oficial

- URL base: `https://sapl.al.ro.leg.br/api/parlamentares/filiacao/`
- Filiações partidárias e determinação da legenda vigente do parlamentar.

### `alero-proposicoes`: matérias legislativas dos deputados estaduais

- URL base: `https://sapl.al.ro.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Catálogo de matérias e proposições legislativas apresentadas pelos deputados estaduais na 11ª Legislatura.
- Metadados incluem tipo, número, ano, ementa, situação de tramitação, data de apresentação e link oficial do inteiro teor.
- Matéria de cada votação nominal, de qualquer autor (ADR-0151): `?tipo={tipo}&ano={ano}&numero__gte={número}&o=numero`. Em 2026-12-22, 22 consultas acharam a matéria das 371 votações.
- Cadastro de autores, `base/autor/?page_size=100&page={n}`, para o nome de quem assina a matéria votada (ADR-0155). Em 2026-12-22, 164 autores em 2 consultas.

### `alero-portal`: fotografias oficiais

- URL base: `https://sapl.al.ro.leg.br/media/sapl/public/parlamentar/`
- Repositório de imagens oficiais dos parlamentares hospedadas no SAPL da Assembleia Legislativa de Rondônia.

### `alero-votacoes`: votações nominais em plenário

- URL base: `https://sapl.al.ro.leg.br/api/sessao/votoparlamentar/`
- Registros individuais de voto nominal na 11ª Legislatura, com campos `ip` e `user` removidos antes de gravar no cache bruto.

### `alero-presenca`: presença em sessões plenárias

- URL base: `https://sapl.al.ro.leg.br/api/sessao/sessaoplenariapresenca/`
- Lista presenças registradas em sessões plenárias da 11ª Legislatura via `sessao/sessaoplenaria/` e `sessao/sessaoplenariapresenca/`.

### `ro-transparencia` e `ro-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.ro.gov.br/`
- Diário Oficial: `https://diof.ro.gov.br/`
- Mandato do Governador Marcos Rocha (2019–2022 e 2023–2026) e candidaturas integrados via TSE.


## Fontes do Piauí (ALEPI & Governo do Estado)

### `alepi-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.pi.leg.br/api/parlamentares/mandato/?legislatura=20`
- Relação oficial dos deputados estaduais da 20ª Legislatura (2023–2027) via API REST JSON do SAPL, identificando deputados titulares (30 vagas) e suplentes com mandato exercido.

### `alepi-parlamentares`: perfis parlamentares e biografias

- URL base: `https://sapl.al.pi.leg.br/api/parlamentares/parlamentar/`
- Cadastro individual contendo identificador numérico, nome parlamentar, nome civil completo, biografia oficial e URL da fotografia oficial.

### `alepi-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.pi.leg.br/api/parlamentares/composicaomesa/`
- Cargos da Mesa Diretora nas sessões legislativas da 20ª Legislatura (Presidente, Vice-Presidentes e Secretários).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `alepi-filiacao`: filiação partidária oficial

- URL base: `https://sapl.al.pi.leg.br/api/parlamentares/filiacao/`
- Filiações partidárias e determinação da legenda vigente do parlamentar.

### `alepi-proposicoes`: matérias legislativas dos deputados estaduais

- URL base: `https://sapl.al.pi.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Catálogo de matérias e proposições legislativas apresentadas pelos deputados estaduais na 20ª Legislatura.
- Metadados incluem tipo, número, ano, ementa, situação de tramitação, data de apresentação e link oficial do inteiro teor.
- Matéria de cada votação nominal, de qualquer autor (ADR-0151): `?tipo={tipo}&ano={ano}&numero__gte={número}&o=numero`. Em 2026-12-22, 19 consultas acharam a matéria das 160 votações.
- Cadastro de autores, `base/autor/?page_size=100&page={n}`, para o nome de quem assina a matéria votada (ADR-0155). Em 2026-12-22, 200 autores em 2 consultas.

### `alepi-portal`: fotografias oficiais

- URL base: `https://sapl.al.pi.leg.br/media/sapl/public/parlamentar/`
- Repositório de imagens oficiais dos parlamentares hospedadas no SAPL da Assembleia Legislativa do Piauí.

### `alepi-votacoes`: votações nominais em plenário

- URL base: `https://sapl.al.pi.leg.br/api/sessao/votoparlamentar/`
- Registros individuais de voto nominal na 20ª Legislatura, com campos `ip` e `user` removidos antes de gravar no cache bruto.

### `alepi-presenca`: presença em sessões plenárias

- URL base: `https://sapl.al.pi.leg.br/api/sessao/sessaoplenariapresenca/`
- Lista presenças registradas em sessões plenárias da 20ª Legislatura via `sessao/sessaoplenaria/` e `sessao/sessaoplenariapresenca/`.

### `pi-transparencia` e `pi-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.pi.gov.br/`
- Diário Oficial: `https://www.diariooficial.pi.gov.br/`
- Mandato do Governador Rafael Fonteles (2023–2026) e candidaturas integrados via TSE.


## Fontes do Rio Grande do Norte (ALRN & Governo do Estado)

### `alrn-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://www.al.rn.leg.br/deputados`
- Relação oficial dos deputados estaduais da 63ª Legislatura (2023–2027), identificando 24 deputados estaduais, partido e foto institucional.

### `alrn-parlamentares`: perfis parlamentares e biografias

- URL base: `https://www.al.rn.leg.br/deputado/{id}/{slug}`
- Cadastro individual contendo identificador numérico, nome parlamentar, nome civil completo e biografia oficial.

### `alrn-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://www.al.rn.leg.br/deputados/mesadiretora`
- Composição oficial da Mesa Diretora da 63ª Legislatura (Presidente, Vice-Presidentes e Secretários).
- A página traz a Mesa atual, sem data. O cargo sai sem data (ADR-0119).

### `alrn-elegis`: proposições (ADR-0080)

- API de transparência do e-Legis: `https://api-transparencialegislativa.al.rn.leg.br/elegis-api-transp-legislativa/`. Validação em 2026-11-21, numa rede no Brasil.
- Lista: `processo?pagina={n}&tamanhoPagina=200&dataInicio=2023-02-01&dataFinal={AAAA-MM-DD}`, do mais novo para o mais velho, páginas a partir de 0. Em 2026-11-21: 15.968 processos.
- Campos usados: `id`, `propositura.tipo.sigla`, `propositura.numero`, `propositura.ano`, `ementa`, `dataEntrada`, `iniciativa.parlamentar.nomeParlamentar` e `documento.id`.
- Texto: `documento/{id}/conteudo` (PDF).
- Os ids do e-Legis (parlamentar e iniciativa) não são os do portal: a ligação é pelo nome.
- O endpoint `parlamentar/{id}` traz CPF e data de nascimento. Não é usado.
- Votos por deputado (ADR-0081): `processo/ultimas-votacoes?pagina={n}&tamanhoPagina=200` e `processo/{id}/detalhamento-votacao/{reuniao}`. O código do voto vem do portal de transparência (0 Não, 1 Sim, 2 Abstenção), e o tipo da votação também (A aberta, O ostensiva, S secreta, X simbólica). A lista traz só a votação mais recente de cada processo, de 2024 em diante.
- Presença (ADR-0084): `reuniao?situacao=R&dataInicio={AAAA}-01-01&dataFim=...&pagina={n}&tamanhoPagina=200` e `reuniao/presenca/{id}`, com o evento `presenca`, `ausencia-justificada` ou nulo. Entram as sessões deliberativas (tipos 1, 2 e 12). As sessões de 2023 e parte das de 2024 respondem HTTP 500.

### `alrn-portal`: fotografias oficiais

- URL base: `https://www.al.rn.leg.br/storage/deputados/`
- Repositório de imagens oficiais dos parlamentares hospedadas no storage institucional da ALRN.

### `rn-transparencia` e `rn-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.rn.gov.br/`
- Diário Oficial: `https://www.diariooficial.rn.gov.br/`
- Mandato da Governadora Fátima Bezerra (2019–2022 e 2023–2026) e candidaturas integrados via TSE.


## Fontes do Tocantins (ALETO & Governo do Estado)

### `aleto-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.to.leg.br/api/parlamentares/mandato/?legislatura=11&page_size=100`
- Relação oficial dos mandatos da 10ª Legislatura (2023–2027), identificando 27 mandatos (titulares e suplentes), tipo de causa de fim de mandato, votos e parlamentar associado.
- O SAPL mantém aberto o mandato de um suplente que já saiu. Em exercício é quem também está na página de deputados do portal (`aleto-em-exercicio`, ADR-0118).

### `aleto-parlamentares`: cadastro individual e biografias

- URL base: `https://sapl.al.to.leg.br/api/parlamentares/parlamentar/{id}/`
- Cadastro detalhado do parlamentar com nome completo civil, nome parlamentar, fotografia oficial e forma de tratamento. A biografia da ficha não é usada (ADR-0054).

### `aleto-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.to.leg.br/api/parlamentares/composicaomesa/?sessao_legislativa={id}`
- Composição da Mesa Diretora nas sessões legislativas da 10ª Legislatura (Presidente, Vice-Presidentes e Secretários).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `aleto-filiacao`: filiação partidária

- URL base: `https://sapl.al.to.leg.br/api/parlamentares/filiacao/?parlamentar={id}`
- Histórico partidário e sigla oficial vigente do parlamentar na legislatura.

### `aleto-proposicoes`: matérias legislativas via SAPL

- URL base: `https://sapl.al.to.leg.br/api/materia/materialegislativa/?ano={ano}`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Matérias legislativas e proposições estaduais com autorias mapeadas aos deputados estaduais.

### `aleto-portal`: fotografias oficiais

- URL base: `https://sapl.al.to.leg.br/media/sapl/public/parlamentar/`
- Repositório de imagens oficiais dos parlamentares hospedadas no SAPL da ALETO.

### `aleto-em-exercicio`: deputados em exercício (ADR-0118)

- URL base: `https://www.al.to.leg.br/perfil`. Validação em 2026-12-03.
- Cada deputado é um bloco `quadro-deputado-container` com o nome parlamentar no atributo `data-search`.
- O nome casa com o nome parlamentar do SAPL sem acento, sem ponto e sem o título "Deputado": o portal escreve "Dr Danilo", e o SAPL, "DR. DANILO". Em 2026-12-03: 24 nomes, os 24 com par.
- A página traz telefone e e-mail. O cache guarda só a lista de nomes, renovada uma vez por semana.
- A lista só vale inteira, com a mesma regra da `aleal-em-exercicio`. Depois do fim da legislatura, a página já é a da seguinte, e a lista deixa de valer.

### `to-transparencia` e `to-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.to.gov.br/`
- Diário Oficial: `https://diariooficial.to.gov.br/`
- Mandato do Governador Wanderlei Barbosa (2023–2026) e candidaturas integrados via TSE.


## Fontes de Sergipe (ALESE & Governo do Estado)

### `alese-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://al.se.leg.br/deputados/`
- Relação oficial dos 24 deputados estaduais da 20ª Legislatura (2023–2027), identificando parlamentares em exercício, partidos e vínculos institucionais.

### `alese-parlamentares`: cadastro individual e biografias

- URL base: `https://aleselegis.al.se.leg.br/spl/parlamentar.aspx?id={id}`
- Ficha institucional individual no sistema legislativo com nome civil, mandatos, e cargos em comissões. A biografia da ficha não é usada (ADR-0054).

### `alese-proposicoes`: produção legislativa por autor

- URL base: `https://aleselegis.al.se.leg.br/spl/consulta-producao.aspx?tipo={tipo}&autor={autor}`
- Listagem HTML das proposições por autor e tipo, no sistema legislativo da ALESE. A ficha do parlamentar dá os pares de tipo e autor e a contagem de cada um.
- Formulário ASP.NET: a listagem com mais de 10 itens é pedida com 100 itens por página e paginada por `__doPostBack`, com o `__VIEWSTATE` da página anterior.
- Entram as proposições apresentadas desde 2022. O sistema não aceita conexão do runner do GitHub Actions: a casa vem da coleta local cifrada (ADR-0034).
- O sistema responde também por autor que saiu da lista. A produção de quem saiu do cargo renova por mais um ano (ADR-0114).

### `alese-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://al.se.leg.br/mesa-diretora/`
- Composição oficial da Mesa Diretora da 20ª Legislatura (Presidente, Vice-Presidente e Secretários).
- A página põe os dois biênios lado a lado, com as datas no título de cada coluna: "01/02/2023 à 31/01/2025" e "01/02/2025 à 31/01/2027". O cargo leva o período do biênio da coluna (ADR-0119).
- Em 2026-12-03, o segundo biênio vinha sem nomes.

### `alese-portal`: fotografias oficiais

- URL base: `https://al.se.leg.br/wp-content/uploads/`
- Repositório de imagens oficiais dos parlamentares hospedadas no portal da ALESE.

### `se-transparencia` e `se-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.se.gov.br/`
- Diário Oficial: `https://diariooficial.se.gov.br/`
- Mandato do Governador Fábio Mitidieri (2023–2026) e candidaturas integrados via TSE.


## Fontes do Maranhão (ALEMA & Governo do Estado)

### `alema-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://www.al.ma.leg.br/sitealema/deputados/`
- Relação oficial dos 42 deputados estaduais em exercício na 20ª Legislatura (2023–2027), identificando parlamentares em exercício, partidos e vínculos institucionais.
- Os licenciados ficam no fim da página, sob o título "Deputados licenciados". Eles saem como "Fora de exercício (licença)" (ADR-0118). Em 2026-12-03, a página tinha 41 deputados em exercício, para 42 cadeiras, e dois licenciados.

### `alema-parlamentares`: fichas individuais e biografias

- URL base: `https://www.al.ma.leg.br/sitealema/deputados/detalhes/{slug}`
- Ficha institucional individual com foto oficial e partido. A profissão e a biografia da ficha não são usadas (ADR-0054).

### `alema-mesa-diretora`: composição da Mesa Diretora

- API pública do sistema legislativo, a mesma das proposições: `https://alemalegis.al.ma.leg.br/api/v1/public/`. Validação em 2026-12-03, numa rede no Brasil (ADR-0119).
- Sessões legislativas: `legislative-session/filter/legislature/20`, com `id`, `startDate` e `endDate`. Mesa de cada sessão: `board-directors/filter/legislative-session/{id}`. Composição: `composition-board-directors/filter/board-directors/{id}`, com `parliamentaryName` e `positionBoardDescription`.
- O cargo leva o período da sessão legislativa. O deputado casa pelo nome parlamentar, como nas proposições.
- Em 2026-12-03: quatro sessões, de 2023 a 2026, com 9, 9, 8 e 9 cargos. A de 2025 não tem o terceiro vice-presidente. A sessão de 2023 começa em 2023-01-01 na fonte, antes da posse.
- O 2º secretário de 2023 e 2024 não tem perfil, e os dois cargos dele ficam fora. Saem 33 cargos.
- Antes do ADR-0119, a Mesa era uma lista fixa no código. A página `/sitealema/mesa-diretora/` não é mais usada.

### `alema-legis`: proposições (ADR-0079)

- API pública do sistema legislativo: `https://alemalegis.al.ma.leg.br/api/v1/public/`. Validação em 2026-11-21, numa rede no Brasil.
- Lista: `legislative-matter/filter/access?page={n}&size=200&initialPresentationPeriod=2023-02-01T00:00:00&finalPresentationPeriod={AAAA-MM-DD}T23:59:59&sort=id,asc`. As datas precisam de hora; só a data responde 400. Em 2026-11-21: 22.575 matérias em 113 páginas.
- Campos usados: `id`, `matterTypeSigla`, `number`, `year`, `ement`, `situation`, `presentationDate`, `authorNames` e `files[].id`.
- Texto: `legislative-matter/download/{id do arquivo}`.
- Os endpoints de parlamentar (`parliamentary/{id}`) trazem CPF, RG, endereço e e-mail. Não são usados.
- Sessões, presença (`plenary-session-presence/plenary-session/{id}`) e votos (`votes/plenary-session/{id}`) existem, mas só com sessões de 2026-10 em diante.

### `alema-portal`: fotografias oficiais

- URL base: `https://www.al.ma.leg.br/`
- Fotografias oficiais de perfil dos deputados estaduais hospedadas no portal da ALEMA.

### `ma-transparencia` e `ma-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.ma.gov.br/`
- Diário Oficial: `https://diariooficial.ma.gov.br/`
- Mandato do Governador Carlos Brandão (2023–2026) e candidaturas integrados via TSE.


## Fontes do Acre (ALEAC & Governo do Estado)

### `aleac-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.ac.leg.br/api/parlamentares/mandato/?legislatura=17`
- Relação oficial dos 24 deputados estaduais titulares da 16ª Legislatura (2023–2027), via API REST JSON do SAPL 3.

### `aleac-parlamentares`: cadastro individual e biografias

- URL base: `https://sapl.al.ac.leg.br/api/parlamentares/parlamentar/{id}/`
- Cadastro individual no SAPL com nome civil, mandatos e fotografia oficial. A biografia do cadastro não é usada (ADR-0054).

### `aleac-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.ac.leg.br/api/parlamentares/composicaomesa/`
- Composição oficial da Mesa Diretora da 16ª Legislatura (Presidente, Vice-Presidentes e Secretários por sessão legislativa).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `aleac-filiacao`: filiação partidária oficial

- URL base: `https://sapl.al.ac.leg.br/api/parlamentares/filiacao/?parlamentar={id}`
- Histórico partidário oficial no SAPL.

### `aleac-proposicoes`: matérias legislativas

- URL base: `https://sapl.al.ac.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Proposições legislativas com autores mapeados por legislatura e ano via `SaplMateria`.
- Matéria de cada votação nominal, de qualquer autor (ADR-0151): `?tipo={tipo}&ano={ano}&numero__gte={número}&o=numero`. Em 2026-12-22, 6 consultas acharam a matéria das 42 votações.
- Cadastro de autores, `base/autor/?page_size=100&page={n}`, para o nome de quem assina a matéria votada (ADR-0155). Em 2026-12-22, 199 autores em 2 consultas.

### `aleac-portal`: fotografias oficiais

- URL base: `https://sapl.al.ac.leg.br/media/sapl/public/parlamentar/`
- Imagens oficiais dos parlamentares hospedadas no SAPL da ALEAC.

### `aleac-votacoes`: votações nominais em plenário

- URL base: `https://sapl.al.ac.leg.br/api/sessao/votoparlamentar/`
- Registros individuais de voto nominal na 16ª Legislatura, com campos `ip` e `user` removidos antes de gravar no cache bruto.

### `aleac-presenca`: presença em sessões plenárias

- URL base: `https://sapl.al.ac.leg.br/api/sessao/sessaoplenariapresenca/`
- Lista presenças registradas em sessões plenárias da 16ª Legislatura via `sessao/sessaoplenaria/` e `sessao/sessaoplenariapresenca/`.

### `ac-transparencia` e `ac-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.ac.gov.br/`
- Diário Oficial: `https://diario.ac.gov.br/`
- Mandato do Governador Gladson Cameli (2023–2026) e candidaturas integrados via TSE.


## Fontes de Roraima (ALERR & Governo do Estado)

### `alerr-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://sapl.al.rr.leg.br/api/parlamentares/mandato/?legislatura=9`
- Relação oficial dos 24 deputados estaduais titulares da 9ª Legislatura (2023–2026), via API REST JSON do SAPL 3.

### `alerr-parlamentares`: cadastro individual e biografias

- URL base: `https://sapl.al.rr.leg.br/api/parlamentares/parlamentar/{id}/`
- Cadastro individual no SAPL com nome civil, mandatos e fotografia oficial. A biografia do cadastro não é usada (ADR-0054).

### `alerr-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://sapl.al.rr.leg.br/api/parlamentares/composicaomesa/`
- Composição oficial da Mesa Diretora da 9ª Legislatura (Presidente, Vice-Presidentes e Secretários por sessão legislativa).
- As datas do cargo são as da Mesa ou, quando a Mesa vem sem data, as da sessão legislativa dela, em `/parlamentares/sessaolegislativa/` (ADR-0106).

### `alerr-filiacao`: filiação partidária oficial

- URL base: `https://sapl.al.rr.leg.br/api/parlamentares/filiacao/?parlamentar={id}`
- Histórico partidário oficial no SAPL.

### `alerr-proposicoes`: matérias legislativas

- URL base: `https://sapl.al.rr.leg.br/api/materia/materialegislativa/`
- O autor é o do tipo "Parlamentar" em `base/tipoautor/`, e a lista de cada ano vem com todas as páginas (ADR-0120).
- Proposições legislativas com autores mapeados por legislatura e ano via `SaplMateria`.

### `alerr-portal`: fotografias oficiais

- URL base: `https://sapl.al.rr.leg.br/media/sapl/public/parlamentar/`
- Imagens oficiais dos parlamentares hospedadas no SAPL da ALERR.

### `rr-transparencia` e `rr-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.rr.gov.br/`
- Diário Oficial: `https://www.imprensaoficial.rr.gov.br/`
- Mandato do Governador Antonio Denarium (2023–2026) e candidaturas integrados via TSE.


## Fontes do Amapá (ALAP & Governo do Estado)

### `alap-deputados`: mandatos e deputados estaduais da legislatura

- URL base: `https://www.al.ap.leg.br/pagina.php?pg=exibir_legislatura`
- Relação oficial dos 24 deputados estaduais da 9ª Legislatura (2023–2027), identificando parlamentares em exercício, partidos, profissões e vínculos institucionais.

### `alap-parlamentares`: cadastro individual e biografias

- URL base: `https://www.al.ap.leg.br/pagina.php?pg=exibir_parlamentar&iddeputado={id}`
- Ficha institucional individual com foto oficial e partido. A profissão e a biografia da ficha não são usadas (ADR-0054).

### `alap-mesa-diretora`: composição da Mesa Diretora

- URL base: `https://www.al.ap.leg.br/pagina.php?pg=exibir_mesadiretora`
- Composição oficial da Mesa Diretora da 9ª Legislatura (Presidente Alliny Serrão, Vice-Presidentes e Secretários).
- A página traz a Mesa atual, sem data. O cargo sai sem data (ADR-0119).

### `alap-ceap`: verba indenizatória parlamentar (CEAP)

- URL base: `https://www.al.ap.leg.br/transparencia/`. Endpoints PHP do portal: `mes_ceap_json.php`, `gabinete_ceap_json.php`, `pagina.php?pg=ceap&acao=buscar` e `ceap_exibir_detalhado.php`. Validação em 2026-11-12.
- A CEAP começa em 2023-02. Cada mês lista os gabinetes; cada gabinete lista subelementos; cada subelemento traz os lançamentos com fornecedor, número de documento e valor.
- O portal responde em ISO-8859-1 e, em parte dos campos, UTF-8 lido como latin-1 ou UTF-8 duplo. O ETL repara token a token e preserva o símbolo nativo `Nº`.
- O vínculo com o perfil em exercício é pelo nome do gabinete (nome parlamentar ou tokens do nome civil). Gabinetes sem perfil em exercício ficam fora; a lista aparece na saída do `normalize`.
- CNPJ entra só com 14 dígitos. CPF no nome do fornecedor pessoa física é removido (`Guarda.sanitizar`).
- A competência dá o ano e o mês. A data fica vazia.
- Recusa conexão de fora do Brasil (ADR-0029). Entra pela coleta local cifrada (ADR-0034).
- No ensaio local de 2026-11-12: 1.053 buscas de gabinete/mês e 4.796 detalhamentos, de 2023-02 a 2026-09. 6.013 lançamentos nos 24 deputados em exercício, R$ 39.368.932,56. Por ano: 1.347 (2023), 1.791 (2024), 1.693 (2025) e 1.182 (2026, até setembro). 5.662 com CNPJ e 5.392 com número de documento. Quatro gabinetes sem perfil em exercício ficaram de fora: CARLOS LOBATO - MDB, DELEGADO INÁCIO - PDT, KAKA BARBOSA - PL e PAULO NOGUEIRA - PT. Dois lançamentos de 2025 reproduzem a categoria já corrompida no HTML do portal (`Aparelhos, Equipamentos e Mquinas para uso em Escritrrrio`).

### `alap-portal`: fotografias oficiais

- URL base: `https://www.al.ap.leg.br/fotodeputado/`
- Fotografias oficiais de perfil dos deputados estaduais hospedadas no portal da ALAP.

### `ap-transparencia` e `ap-diario-oficial`: Executivo estadual

- Transparência orçamentária: `https://transparencia.ap.gov.br/`
- Diário Oficial: `https://diofe.portal.ap.gov.br/`
- Mandato do Governador Clécio Luís (2023–2026) e candidaturas integrados via TSE.


## Segundo município piloto: São Paulo (CMSP & Prefeitura)

Capital do estado, código IBGE `3550308` e unidade eleitoral `71072` no TSE (ADR-0027).
Validação em 2026-11-06.

### `cmsp-splegisws`: vereadores, gabinetes, comissões e proposições

- URL base: `https://splegisws.saopaulo.sp.leg.br/ws/ws2.asmx`. Serviço ASMX com operações `*JSON` por GET, sem autenticação.
- `VereadoresCMSPJSON`: 364 vereadores desde a década de 1990, com `chave`, nome, mandatos, filiações e cargos em comissões e na Mesa. Não traz CPF, telefone nem e-mail.
- `OcupacaoGabineteJSON`: ocupação dos 55 gabinetes por legislatura. O `codigo` é a `chave` do vereador. É o que diz quem está em exercício: a lista de mandatos vigentes traz 64 nomes, com 9 suplentes sem exercício.
- `ComissoesCMSPJSON`: comissões, com sigla.
- Identificador canônico no projeto: `cmsp-{chave}`.
- A fonte deixa cargo antigo da Mesa sem data de fim quando há sucessor. Em cargo exclusivo (Mesa, presidência e vice-presidência de comissão), vale o de início mais recente entre os vereadores em exercício.
- O serviço não tem operação de voto nominal por vereador.
- Proposições, validadas em 2026-11-06:
  - `LeisAprovadasPorPromoventeJSON`, `ProjetosVetadosPorPromoventeJSON` e `ProjetosEmTramitacaoPorPromoventeJSON`, com `Codigo` igual à `chave` do vereador. Trazem os projetos de que o vereador é promovente, autor ou coautor: os que viraram lei (com número e data de publicação), os vetados (com o tipo de veto) e os em tramitação.
  - `ProjetosPorAnoJSON?Ano={ano}`: todos os documentos do ano, com `tipo`, `numero`, `ano`, `data` e `ementa`, sem autor. Dá a ementa e a data dos projetos das listas de autoria.
  - O projeto que virou norma traz, na lista anual, `tipoNorma`, `numeroNorma`, `anoNorma` e `dataNorma`.
  - A lista de tramitação segue trazendo o projeto que já virou decreto ou resolução. Nesse caso a situação é a norma da lista anual, como "Decreto nº 90/2024, de 2024-10-29". O tipo sai como a fonte grafa.
  - Em 2026-11-15, isso valia para 380 das 6.514 proposições: 366 PDL e 14 PR. Nenhum PL: os que viraram lei estão na lista de leis.
  - As listas anuais renovam toda semana, inclusive as de anos passados. A fonte registra a norma e acrescenta nota à ementa anos depois da apresentação.
  - O projeto encerrado sem virar lei fica fora. `ProjetosEncerradosJSON` não traz o autor, e `ProjetosAutoresJSON` pede uma chamada por projeto.
  - A fonte não separa autor de coautor. O campo `proponente` fica nulo.
  - As listas de autoria de quem saiu do cargo seguem na fonte e renovam toda semana (ADR-0114).
  - Na validação: 6.495 proposições de 2022 a 2026 nos 55 vereadores em exercício, de 4.084 projetos distintos (PL, PDL, PLO e PR). Situação: 5.501 em tramitação, 951 viraram lei e 43 com veto total.

### `cmsp-portal`: portal institucional

- URL base: `https://www.saopaulo.sp.leg.br/`
- A página de membros (`/vereadores/membros/`) é o link oficial de cada perfil.
- Os cartões individuais, com foto, não vêm no HTML estático, e o projeto não executa JavaScript de terceiros. Por isso os perfis ficam sem foto.

### `sp-capital-transparencia`: Executivo municipal

- URL base: `https://transparencia.prefeitura.sp.gov.br/`
- Prefeito e vice entram pelas candidaturas do TSE de 2024. A eleição de 2020 não entra: o eleito prefeito deixou o cargo em 2021 e o vice assumiu, e a regra de mandato do projeto supõe os quatro anos do eleito.
- Despesa do Executivo: a API do TCE-SP devolve lista vazia para a capital (2026-11-06). Sem fonte validada.
- O Diário Oficial da Cidade (`diariooficial.prefeitura.sp.gov.br`) respondeu 403 à requisição direta de teste. Não foi catalogado.

## Terceiro município: Caraguatatuba (Câmara e Prefeitura)

Código IBGE `3510500` e unidade eleitoral `63118` no TSE (ADR-0057).
Validação em 2026-11-13, com o cliente do projeto: 199 arquivos na primeira coleta, sem falha.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `caraguatatuba-camara-sagl` | Câmara Municipal de Caraguatatuba, sistema legislativo (SAGL) | T0 | HTML | nenhuma | validado com limitação | 2026-11-13 |
| `caraguatatuba-camara-portal` | Câmara Municipal de Caraguatatuba, portal institucional | T0 | HTML e JSON | nenhuma | validado com limitação | 2026-11-13 |
| `caraguatatuba-transparencia` | Município de Caraguatatuba, Portal da Transparência | T0 | JSON | nenhuma | validado com limitação | 2026-11-13 |
| `caraguatatuba-pmc-diario-oficial` | Prefeitura de Caraguatatuba, Diário Oficial | T0 | HTML e PDF | nenhuma | validado com limitação | 2026-11-13 |

Ritmo da coleta: no mínimo 1 segundo entre chamadas a cada servidor.

### `caraguatatuba-camara-sagl`: vereadores, mandatos, Mesa, comissões e matérias

- URL base: `https://sistema.camaracaragua.sp.gov.br/`. É o SAGL, da OpenLegis. Não é SAPL e não tem API.
- O servidor não tem `robots.txt` (404). O portal da Câmara, que embute este sistema, libera tudo no dele.
- O servidor não aceitou conexão do runner do GitHub Actions em 2026-11-13: cinco tentativas, todas com tempo esgotado. Da rede do mantenedor, respondeu. A casa vem da coleta local cifrada (ADR-0034).
- `consultas/parlamentar/parlamentar_index_html?hdn_num_legislatura={n}`: vereadores de uma legislatura. O seletor da página lista as legislaturas com os anos.
- `consultas/parlamentar/parlamentar_mostrar_proc?cod_parlamentar={cod}`: ficha do vereador. Traz nome parlamentar, nome civil, a marca "Em exercício" ou "Inativo", foto, filiações com data, mandatos por legislatura (titular ou suplente, início e fim), cargos na Mesa com período e cargos em comissões com período.
- A ficha também traz telefone, e-mail e biografia. Os três são retirados antes de o arquivo ir para o cache (ADR-0054 e ADR-0057).
- A ficha liga o parlamentar ao código de autor (`hdn_cod_autor`), que é outro número.
- `consultas/materia/materia_pesquisar_proc?hdn_cod_autor={autor}&txt_ano={ano}&step=200&page={n}`: matérias de um autor num ano, 200 por página. A página anuncia o total da pesquisa.
- Cada matéria tem tipo, número, ano, ementa, data de apresentação e link do texto integral. O código da URL (`cod_materia`) é o identificador numérico em base64.
- A pesquisa devolve as matérias em que o vereador é autor ou coautor, sem separar. O campo `proponente` fica nulo.
- **A situação de tramitação não é mantida.** Em 2026-11-13, 69 dos 70 projetos de lei de 2024 e 577 dos 580 requerimentos de 2025 constavam "em tramitação". O campo não é publicado.
- A exportação RSS da pesquisa (`generico/RSS2_materias`) só responde com o tipo de matéria informado. Não é usada.
- Comissões: a ficha tem registros até 2022. As de 2025 em diante vêm do portal.
- Sessões: o calendário tem uma sessão cadastrada, de 2023. Sem votação nominal.
- Normas: a pesquisa de legislação não tem lei, lei complementar nem decreto de 2025 e de 2026.
- Identificador canônico no projeto: `sagl-3510500-{cod_parlamentar}`. Chave `caraguatatuba` em `ids_externos`.
- Medidas da primeira coleta: 25 fichas, 24 vereadores com mandato a partir de 2022 (15 em exercício) e 3.859 proposições.

### `caraguatatuba-camara-portal`: comissões e listas de presença

- URL base: `https://caraguatatuba.sp.leg.br/`. `robots.txt`: `Disallow:` vazio.
- Termos de uso de 2026-07-06: é permitido "acessar e consultar conteúdos para fins informativos, educacionais, jornalísticos e de transparência".
- `vereadores/comissoes`: composição atual das comissões permanentes, com nome do vereador e papel. Sem data de início e de fim.
- `api/table-list/data?table=LegislativeAttendances&limit=100&page={n}`: listagem das listas de presença. Cada item traz o identificador da lista e a sessão: tipo, número e data.
- `api/legislative/attendances/{id}/view`: a lista, em HTML dentro de JSON. Uma linha por vereador, com `P` (presença), `L` (licença), `FJ` (falta justificada) ou `F` (falta).
- `api/legislative/attendances/{id}/pdf`: a mesma lista em PDF, com o timbre da Câmara. É o endereço de origem de cada registro de presença. O ETL lê a versão `view`.
- A tabela da lista só traz dia e mês. O ano vem da listagem. Lista com mais de uma sessão não é lida, e não havia nenhuma em 2026-11-13.
- Sessão futura já tem lista, vazia. Só entra a lista de sessão já realizada.
- Medidas da primeira coleta: 86 listas, de 2025 e de 2026. 82 de sessão já realizada, 80 com marcação: 1.178 presenças, 11 faltas justificadas, 1 falta e 10 licenças.
- A lista de vereadores (`vereadores-da-casa`) traz telefone e e-mail. Não é coletada.
- O portal grafa o nome civil de um vereador com uma letra a menos que o sistema legislativo. A ligação entre os dois segue o ADR-0057.

### `caraguatatuba-transparencia`: diárias

- URL base: `https://portaldatransparencia.caraguatatuba.sp.gov.br/`. API documentada em `/api-docs` (Swagger).
- O portal atende quatro entidades (`api/sis_entidade`): o Município, a Câmara (`id_entidade=1`), a fundação cultural e o instituto de previdência.
- `api/execucao/diarias/diarias?id_entidade=1&cp_ano={ano}-01-01`: diárias da Câmara no ano. O parâmetro do ano é uma data. Só com o ano, a API responde 500.
- Campos: beneficiário, matrícula, cargo, empenho, motivo, destino, quantidade, valor e datas de concessão, empenho, saída e retorno.
- A maior parte das diárias é de servidor. O cache guarda só as de vereador, sem nome e sem matrícula: código do parlamentar, valor, datas, número do empenho, destino e motivo.
- O beneficiário vem só pelo nome. Em 2025 o cargo está em branco em 47 de 96 registros.
- Medidas da primeira coleta: nenhuma diária em 2022; 215 em 2023 e 200 em 2024, nenhuma de vereador; 96 em 2025, 1 de vereador; 183 em 2026, 45 de vereador.
- Uma diária de 2026 tem cargo "vereadora" e nome que não é de vereador. Fica fora e é contada na saída do `normalize`.
- O bloco de despesas publica a categoria "Diária", o valor, a data de concessão, o número do empenho e a descrição, com destino e motivo. Em 2025, o motivo vem em branco ou com traço em 70 de 96 registros.
- O portal é o link oficial de transparência nos perfis do prefeito e do vice.

### Executivo municipal

- Prefeito e vice entram pelas candidaturas do TSE de 2020 e de 2024.
- A galeria de ex-prefeitos (`a-camara/galeria-de-ex-prefeitos`) e a página de legislaturas (`a-camara/legislatura`) do portal da Câmara registram o prefeito eleito em 2020 no cargo de 01/01/2021 a 31/12/2024 e o vice de 2021 a 2024. Por isso a eleição de 2020 entra.
- Despesa do Executivo: `despesas/caraguatatuba/{ano}/{mes}` do TCE-SP. O órgão é "PREFEITURA MUNICIPAL DE CARAGUATATUBA". A fonte traz também a Câmara, a fundação cultural e o instituto de previdência, que ficam fora (ADR-0008).
- `caraguatatuba-pmc-diario-oficial` (`https://diariooficial.caraguatatuba.sp.gov.br/public/consulta`): edições em PDF e ODT. Não é coletado. Entra como link oficial.
- Agenda do prefeito (`www.caraguatatuba.sp.gov.br/pmc/agenda-do-prefeito`): é um calendário do Google embutido. O endereço do calendário tem e-mail. Fica fora.
- Legislação compilada: fica em serviço de terceiro (`leisonline.org` e `legislacaocompilada.com.br`). Não foi validada, e o bloco de atos do prefeito fica vazio.


## Quarto município: Paulínia (Câmara e Prefeitura)

Código IBGE `3536505` e unidade eleitoral `68314` no TSE (ADR-0066).
Validação em 2026-11-15, com o cliente do projeto: 4 arquivos na primeira coleta, sem falha.

| id | Fonte | Nível | Formato | Autenticação | Status | Validado em |
|---|---|---|---|---|---|---|
| `paulinia-camara-portal` | Câmara Municipal de Paulínia, portal institucional | T0 | HTML | nenhuma | validado com limitação | 2026-11-15 |
| `paulinia-camara-siscam` | Câmara Municipal de Paulínia, sistema legislativo SISCAM | T0 | HTML | nenhuma | bloqueado | 2026-11-15 |

Ritmo da coleta: no mínimo 1 segundo entre chamadas ao portal.

### `paulinia-camara-portal`: vereadores, legislaturas, Mesa e comissões

- URL base: `https://www.camarapaulinia.sp.gov.br/`. É um site em WordPress. O `robots.txt` só fecha a área administrativa.
- `vereadores/`: "Vereadores em Exercício", com o cabeçalho da legislatura ("15ª Legislatura – 01/01/2025 a 31/12/2028") e, para cada vereador, partido, nome parlamentar e telefone.
- `legislaturas/`: uma lista por legislatura, com o período. Cada linha traz nome civil, nome parlamentar e partido. A marca "– Suplente" aparece em legislaturas antigas.
- `mesa-diretora/`: partido, nome e cargo de cada membro da Mesa, e depois o texto do regimento.
- `comissoes/`: cada comissão, com partido, nome e cargo de cada membro.
- As páginas são texto editado à mão. A de legislaturas separa nome civil e nome parlamentar ora com travessão, ora com vírgula, e junta dois vereadores num item.
- O cache guarda só as linhas de texto de cada página. Telefone, e-mail e linha com mais de 200 caracteres saem antes.
- A página de cada vereador é uma biografia. Não é coletada (ADR-0054).
- Sem data de posse por vereador, sem data de início e de fim nos cargos, sem foto usada pelo projeto.
- Página fora do formato: se os pares de partido e nome não fecham, nada é normalizado.
- Identificador canônico no projeto: `portal-3536505-{nome parlamentar em minúsculas, sem acento e com hífen}`. Chave `paulinia` em `ids_externos`.
- Medidas da primeira coleta: 17 vereadores em exercício, os 17 com linha na página de legislaturas, 4 cargos na Mesa e 15 em cinco comissões.
- O portal respondeu ao runner do GitHub Actions em 2026-11-15: 4 páginas, sem falha.
- `verbaindenizatoria/`, lida em 2026-11-15: a Câmara informa que não há cotas parlamentares nem gastos com verba indenizatória, com base no art. 94, § 4º, da Lei Orgânica do Município. A página não é coletada: a nota do bloco de despesas repete a declaração, com a data.
- Proposituras, pauta das sessões, votações e lista de frequência: o portal só traz o link para o SISCAM.

### `paulinia-camara-siscam`: não coletado

- URL base: `https://paulinia.siscam.com.br/`. É o SISCAM, da Sino Informática.
- Tem vereadores (`vereadores`), proposituras por vereador (`Vereadores/Proposituras/{id}`), sessões (`sessoes`), votações (`votacoes`) e lista de frequência (`frequencias`).
- **O `robots.txt` libera só buscadores nomeados e proíbe os demais agentes** (`User-agent: *`, `Disallow: /`). O projeto não contorna. Em 2026-11-15 foram lidas quatro páginas para o levantamento. Nenhuma é coletada.
- Sem esta fonte, o perfil do vereador fica sem proposições, votações e presença. A tela diz "não coletado pelo site".
- O que destrava: a Câmara liberar o `robots.txt`, publicar os dados em formato aberto ou responder a um pedido pela Lei de Acesso à Informação.

### Executivo municipal

- Prefeito e vice entram pelas candidaturas do TSE de 2024.
- O mandato dos eleitos em 2020 fica fora: o projeto não achou fonte oficial que registre o exercício dos quatro anos.
- Despesa do Executivo: `despesas/paulinia/{ano}/{mes}` do TCE-SP. O órgão é "PREFEITURA MUNICIPAL DE PAULÍNIA". A fonte traz também a Câmara e o instituto de previdência, que ficam fora (ADR-0008).
- Portal da transparência da Câmara (`transparencia-cmpaulinia.smarapd.com.br`): é uma aplicação que monta as páginas no navegador. Não foi avaliado.
- Legislação do município: fica em serviço de terceiro (`legislacaodigital.com.br`). Não foi validada, e o bloco de atos do prefeito fica vazio.


## Fora da política de fontes

Imprensa, blogs, agregadores sem metodologia, redes sociais de terceiros, mensagens, vídeos não oficiais, Wikipedia e rankings de terceiros.

## Pendências de validação

- `querido-diario`: revalidar com cliente TLS atualizado.
- `planalto-legislacao`: revalidar a partir de outro ambiente.
- `cgu-portal-api`: validar com chave real antes da fase 2.
- Licenças da Câmara e do Senado: confirmar o termo de uso publicado por cada casa.
