# Roadmap

Estado real de cada fase. Atualizado ao fechar cada fase.

## POC (esfera federal)

| Fase | Entrega | Estado |
|---|---|---|
| 0 | Reconhecimento das fontes, `docs/FONTES.md`, ADR-0001 e ADR-0002 | concluída |
| 1 | Esqueleto do monorepo, documentos, templates, CI | concluída: CI verde no GitHub Actions |
| 2 | JSON Schemas do modelo e de `contrib/`, exemplos, validação | concluída: 10 schemas, 32 exemplos, `normalize contrib` no CI |
| 3 | ETL da Câmara | concluída: 513 deputados; votos, participação, despesas, proposições, discursos, eventos, órgãos e frentes |
| 4 | ETL do Senado | concluída: 81 senadores; votos, participação, CEAPS, autorias, discursos, comissões |
| 5 | Executivo e TSE | concluída: candidaturas de 2018, 2022 e 2026; Presidente e 27 governadores; 3.317 atos normativos |
| 6 | Site | concluída: lista com busca e filtros, perfil com proveniência por bloco, detalhe anual, Metodologia, Fontes e Contribuir |
| 7 | Pipeline agendado, deploy, relatório de execução | concluída: workflow `dados` verificado no GitHub Actions, com as quatro fontes coletadas e 622 perfis publicados; agendamento diário e deploy no GitHub Pages ativos desde 2026-11-01 |
| 8 | Contribuição de ponta a ponta | concluída: registro real de agenda oficial validado no CI do pull request #1 e integrado após revisão humana |

## Arquivo histórico (ADR-0006)

| Etapa | Estado |
|---|---|
| Trava do publish, identificadores estáveis e aliases | concluída |
| Ensaio de data futura (`ETL_AGORA`) | concluída |
| Presidente e governadores: mandato vigente, encerrado ou com posse prevista | concluída: ensaio de 5 e 6 de janeiro de 2027 sem perfil perdido |
| Eleitos em 2026 que aguardam posse | concluída: 240 perfis novos (209 deputados, 18 senadores, 13 governadores), 862 no total |
| Senado: todos os que exerceram mandato desde 2023, não só quem está no cargo | concluída: 107 senadores, 26 deles fora de exercício (suplentes que exerceram, renúncias, licenças) |
| Câmara: todos os que exerceram mandato desde 2023, não só quem está no cargo | concluída: 648 deputados, 135 deles fora de exercício (renúncia, licença, suplentes que assumiram) |
| Site: situação, filtro de quem está em exercício e redirecionamento de aliases | concluída: filtro por em exercício, eleitos aguardando posse e fora de exercício |
| Cobertura desde 2022-01-01 (ADR-0009): 56ª legislatura pela parte a partir dessa data, mandato presidencial de 2019 | concluída em 2026-11-02 |

## Limitações conhecidas

- `/deputados/{id}/despesas` da Câmara responde vazio. O ETL usa o arquivo anual de cotas.
- `/deputados/{id}/frentes` respondeu 504 seguidamente em 2026-10-30. O ETL manteve a cópia da coleta anterior e marcou a fonte como parcial (ADR-0005).
- A API da Câmara responde 504 e recusa conexões em escala a partir do runner do GitHub Actions (execuções de 2026-11-01 e 2026-11-02), e também respondeu 504 em 2026-10-30 de outra rede. Com o cache preenchido, os blocos usam a cópia anterior e ficam marcados como desatualizados. Desde 2026-11-02 a coleta tem orçamento de tempo, discursos são complementares e a falha em poucos deputados deixa a fonte parcial, não em falha. A execução diária roda às 06:17 UTC. Em 2026-11-10 o orçamento de 75 minutos se esgotou, mas as requisições que já esperavam vaga no cliente HTTP seguiram tentando contra os 504, e o passo foi encerrado no limite de 90 minutos. A Câmara saiu parcial, com a cópia anterior de 93 arquivos de discursos. Corrigido: o cliente HTTP também respeita o prazo da coleta.
- Proposições da ALES no ano aberto: em 2026-11-10, o cache tinha todas as páginas de 2026, mas menos itens únicos que o total da API (1.549 de 1.626 indicações, 540 de 550 projetos de lei). As páginas do ano aberto renovam em rodízio semanal, uma por dia, e a lista desloca a cada proposição nova: item que muda de página entre duas renovações fica de fora até o rodízio seguinte. No site, 2.195 autorias de 2026, contra 2.241 na publicação anterior. Corrigido no mesmo dia: as páginas de uma lista que desloca (proposições da ALES, da ALECE e da ALESC, verba e proposições da ALBA) renovam todas no mesmo dia da semana (`SEMANAL_EM_LISTA`). No ensaio local, os 2.374 itens de 2026 da API da ALES voltaram a bater com o total declarado. No site desde a publicação de 2026-11-10 às 19:48 UTC: 2.298 autorias de 2026 e 12.331 no total. O deploy do Pages expirou quatro vezes antes de passar, sem incidente no status do GitHub.
- DivulgaCandContas bloqueia o User-Agent do projeto. O ETL usa os arquivos do TSE.
- Entidade HTML sem decodificar em dado publicado, observada em 2026-11-13 no índice de 2026-11-11: 4 perfis da ALES com o partido `UNI&#227;O` e 4 `foto_url` com entidade no nome do arquivo (2 da ALEPA e 2 da ALERJ). O site mostrava o texto como vinha. Corrigido em 2026-11-14 (ADR-0058): a publicação troca a entidade pelo caractere no partido e no endereço da foto, e põe em percent-encoding o que não é ASCII no endereço.
- A agenda presidencial existe só em HTML, uma página por dia. Desde 2026-11-02 é coletada pela página do dia (ADR-0011); 2022 vem do Internet Archive, e dias sem captura ficam sem registro.
- O e-Agendas não traz a Presidência da República.
- O Planalto recusou conexão a partir do ambiente de validação. Os atos normativos vêm da API do Senado.
- A listagem de autorias do Senado (`/processo`) não traz temas.
- O Senado não publica presença em evento equivalente à da Câmara.
- O TSE registra a eleição, não o exercício do cargo. Renúncia ou sucessão de governador entra por contribuição com fonte T0.
- Oito governadores eleitos em 2022 têm candidatura a outro cargo em 2026 no próprio TSE: senador no AC, AM, ES, MT, PA e PB e presidente em GO e MG. Para concorrer a outro cargo, o governador renuncia até seis meses antes do pleito (CF, art. 14, § 6º). Corrigido em 2026-11-07 pelo ADR-0033: quem tem candidatura a outro cargo na eleição seguinte sai de em exercício, com o mandato encerrado no prazo legal de renúncia. A regra também corrige cinco governadores eleitos em 2018 que concorreram ao Senado em 2022. Quem assumiu esses governos segue sem perfil, e a data exata da renúncia só vem por contribuição com fonte T0.
- Planos de governo: eleições gerais de 2018, 2022 e 2026 e municipais a partir de 2022. A de 2020 fica fora. A de 2018 entrou no código em 2026-11-14. A coleta de 2018 rodou no CI em 2026-11-15, e o dado publicado traz plano de governo em candidatura de 2018. Não validado: o link na página do perfil.
- O site não embute fotos oficiais, para não gerar requisição do navegador do visitante a terceiros.
- SAPL do piloto: `ordemdia` e `expedientemateria` paginam de forma instável. A coleta vai por sessão. Os votos sem registro de votação ou sem item votado ficam fora e aparecem na saída do `normalize`.
- SAPL do piloto: a fonte não publica orientação de partido nem texto de discurso. Matérias com sequência de 11 dígitos na ementa (número de protocolo) são removidas pela regra de bloqueio de CPF e contam como rejeição em `_meta/execucao.json`.
- TCE-SP: um mês por chamada, com cerca de 2 meses de defasagem. A fonte identifica só o órgão, não o gabinete do prefeito.
- Portal da transparência da câmara do piloto: reprografia e correspondência vêm sem valor e ficam fora.
- O arquivo de candidaturas do TSE de 2024 vem com o CPF mascarado. Desde 2026-11-06, o título de eleitor, completo no arquivo, liga essa eleição às demais da mesma pessoa (ADR-0003). Quando o título é ambíguo (9 candidaturas em 2026-11-06), o vínculo usa nome civil e data de nascimento. Tudo em memória.
- SAPL do piloto: o filtro de votos por registro de votação admite votos anteriores a 2022, porque os ids de registro não seguem a ordem das sessões. Esses votos ficam fora, e a quantidade aparece na saída do `normalize`.
- Até 2026-11-02, o bloco de órgãos e frentes saía vazio para deputados e senadores por um erro no nome do campo normalizado. Corrigido.
- Agenda da Presidência: a primeira carga no CI foi concluída em execuções sucessivas com coleta em lotes de 40 dias. Dias já coletados ficam no cache; dias sem captura no arquivo ficam sem registro ou com cópia anterior preservada em caso de timeout. No site, 5.480 compromissos no presidente vigente (2023 a 2026) e 721 no presidente de 2019 a 2023.
- Portal da Transparência: o ZIP anual de viagens respondeu 405 intermitente ao runner do GitHub Actions em 2026-11-02 (2024 a 2026). Corrigido com repetição automática em caso de 405; viagens de 2024 a 2026 publicadas no site com passagens e diárias.
- Emendas parlamentares (ADR-0030): no ensaio local de 2026-11-06, 7 códigos de autor, com 122 emendas, ficaram fora do vínculo. Quatro têm dois perfis com o mesmo nome: "ATILA LIRA" (dois códigos), "MARIANA CARVALHO" e "ELMANO FERRER". Três não casam com nome nem nome de urna de perfil: "REINHOLD STEPHANES JUNIOR", "PROFESSORA DORINHA SEABRA" e "DR. ALLAN GARCES". Corrigido em 2026-11-13 pelo ADR-0052: o vínculo passa a usar o nome civil da casa e o nome sem título, e desempata homônimos pelo mandato federal nos anos das emendas. No ensaio local de 2026-11-13, os 886 códigos de autor ficaram ligados (29.772 emendas), e nenhum ficou fora. No site desde a publicação de 2026-11-13 das 07:18 UTC: 29.695 emendas de 886 códigos ligadas, e nenhum código fora.
- Emendas parlamentares: o arquivo não atribui a um parlamentar as emendas de bancada, de comissão e de relator. Elas ficam fora do perfil.
- Redes declaradas ao TSE (ADR-0031): em 2026, a fonte publicou a maior parte dos endereços todo em maiúsculas. O site normaliza só o esquema e o domínio; link cujo caminho diferencia maiúsculas pode não abrir. Não validado quais.
- Elmano Férrer tem dois perfis não fundidos: `sen-5531` (senador de 2015 a 2023) e `cam-234406` (deputado desde 2025-11-04). Nome civil e data de nascimento conferem no TSE e no Senado. O vínculo do Senado procura só candidaturas a senador da cobertura, e a eleição dele ao Senado foi em 2014. Corrigido em 2026-11-13 pelo ADR-0052: sem candidatura a senador, vale o CPF da única pessoa do TSE com o mesmo nome civil e a mesma data de nascimento. No ensaio local, os dois perfis viraram um (`cam-234406`, com `sen-5531` como alias), e doze senadores ganharam candidaturas do TSE. No site desde a publicação de 2026-11-13 das 07:18 UTC: `sen-5531`, `tse-10002544107` e `tse-240002538368` são aliases, 135 dos 142 perfis do Senado têm candidaturas do TSE, e a trava do ADR-0006 não disparou (2.523 perfis, 118 aliases).
- Em 2026-11-02 o `publish` do CI parou com "dois perfis com o identificador sapl-3509502-306": um ex-deputado novo no arquivo era o mesmo vereador já publicado, e o vínculo entre casas não os fundiu, porque o TSE mascara o CPF de 2024. Corrigido em dois pontos. O vínculo passa a usar também nome civil e data de nascimento. E o id publicado só passa a um perfil se não for o id derivado de outro, o que vale mesmo quando a fusão falha.
- A lista da página inicial exibe 48 cartões por vez. A busca do navegador (Ctrl+F) só acha o que está na tela. Use a busca do site.
- Não validado: leitor de tela real (VoiceOver, NVDA, TalkBack) e aparelhos móveis físicos. A auditoria de acessibilidade foi automatizada e por teclado.
- A auditoria de acessibilidade (axe) roda no CI sobre dados sintéticos e só no Chromium (ADR-0028). Desde 2026-11-14 usa as regras da WCAG 2.2 AA, nos temas claro e escuro, no desktop e no celular emulado, e varre também o perfil com os blocos expandidos (ADR-0064). Dado real longo, outros navegadores e os demais estados interativos seguem sem varredura automática.
- Órgãos e frentes (ADR-0062): perfil com mais de 40 registros mostra de início todos os órgãos e comissões, as frentes com cargo de liderança e as 20 frentes mais recentes. As demais frentes vêm sob demanda, no arquivo completo. Frente sem data de início na fonte entra na ordem pelo nome.
- Assembleias em SAPL (ADR-0063): `votoparlamentar` lista só quem tem voto individual registrado. O projeto não infere ausência, e `sem_registro` sai nulo. A fonte não publica orientação de bancada. ALEAL, ALERR e ALETO seguem sem votações e sem presença: na ALEAL os registros de sessão terminam em 2019, na ALERR o SAPL não tem votação, e na ALETO a sondagem de 2026-11-14 parou na verificação do certificado do servidor.
- Reconferido em 2026-12-13, pela API do SAPL de cada casa: na ALETO, 376 sessões plenárias desde 2023-02-01 e nenhum voto, registro de votação ou presença; na ALERR, 205 sessões, nenhum voto nem registro de votação e 24 presenças no total; na ALEAL, nenhuma sessão desde 2023-02-01, e os 2.003 votos são de 2018 e 2019. A falta é da fonte.
- Assembleias em SAPL (ADR-0063): só a ALEAC teve ensaio local completo. A primeira carga no CI rodou em 2026-11-15 nas cinco casas. A da ALEAM levou 19 minutos, dentro do orçamento de 25. Uma página de votos de 2023 da ALEAM respondeu 404 na primeira carga; no pacote de 2026-11-17, o bloco já não sai desatualizado. Os votos de ALPB, ALEAM, ALERO e ALEPI foram conferidos contra a fonte em 2026-11-17 (ADR-0068).
- ALESE: o sistema legislativo (`aleselegis.al.se.leg.br`) não aceitou conexão do runner do GitHub Actions nas execuções de 2026-11-12 (15 tentativas, todas com tempo esgotado). O portal (`al.se.leg.br`) respondeu. Sem as fichas no cache, a normalização parava com erro, e a publicação de 2026-11-13 das 00:19 UTC não tinha nenhum perfil de Sergipe. Corrigido em 2026-11-13: a normalização aceita a ficha ausente, e a casa vem da coleta local cifrada (ADR-0034). Os dados atualizam só quando a coleta local roda. Na publicação das 07:18 UTC, ainda sem a semente, entraram os 24 perfis só com mandato e candidaturas. Na das 13:04 UTC, com a semente coletada às 12:54 UTC, entraram comissões e proposições.
- ALESE: 21.576 das 27.800 proposições do ensaio local de 2026-11-13 são do tipo "Requerimento de Voto". O tipo vem da fonte e entra como os demais.
- ALESE: no ensaio local de 2026-11-13, 22 dos 24 deputados ficaram ligados a candidaturas do TSE, e não os 24 registrados em 2026-11-11. Em dois, o nome parlamentar difere do nome de urna: "Carminha Paiva" (urna "CARMINHA") e "Luizão Donatrampi" (urna "LUIZAO DONA TRAMPI"). O vínculo não casa por palavras soltas. No site em 2026-11-13, os mesmos 22 de 24. O ADR-0053 passa a aceitar o nome igual a menos dos espaços: no ensaio local de 2026-11-13, "Luizão Donatrampi" ficou ligado, e a casa foi a 23 de 24. No site desde a publicação de 2026-11-13 das 15:27 UTC. "Carminha Paiva" segue sem vínculo. Decidido pelo mantenedor em 2026-11-13: os três deputados em exercício sem vínculo por nome ("Carminha Paiva", "Cristiano D’Angelo" e "Andreia M. Rezende") ficam assim, sem tabela manual.
- Vínculo por palavras do nome (ADR-0053): até 2026-11-13, 23 assembleias ligavam o deputado à primeira candidatura cujo nome continha as palavras do nome parlamentar, sem conferir se havia outra. Nos 824 perfis ligados dessas casas no site, nenhum vínculo errado foi achado. Corrigido: só vale com pessoa única, ou com a única eleita no ciclo vigente. No ensaio local com 22 das 23 casas, nenhum perfil perdeu vínculo. Na publicação de 2026-11-13 das 15:27 UTC, com as 23 casas, os 2.523 perfis foram comparados com os da publicação das 13:04 UTC: um ganhou vínculo com o TSE (`alese-569`), e nenhum perdeu vínculo, trocou de candidaturas, sumiu ou mudou de situação.
- TSE, Amapá, eleição de 2026: o arquivo `consulta_cand_2026_AP.csv` regerado em 2026-11-13 às 11:34 UTC traz `#NULO` no resultado da totalização (`DS_SIT_TOT_TURNO`) das 285 candidaturas a cargo proporcional (194 a deputado estadual e 91 a deputado federal). O cargo vem preenchido. A cópia de 2026-11-02 trazia 24 eleitos a deputado estadual e 8 a deputado federal. Os cargos majoritários seguem com resultado. Nas outras 26 unidades, o arquivo traz eleitos a deputado federal. Sem resultado na fonte, o projeto não afirma quem foi eleito: três eleitos sem outro perfil (`tse-30002530514`, `tse-30002536305` e `tse-30002536306`) saíram do site em 2026-11-12, com liberação explícita, e as candidaturas de 2026 dos demais aparecem sem resultado. Os endereços antigos dos três respondem 404. Não validado: o motivo da mudança na fonte. Se o resultado voltar, os perfis voltam com o mesmo identificador, que deriva do número da candidatura. Reconferido no arquivo regerado às 15:35 UTC do mesmo dia: as 285 candidaturas seguem com `#NULO`.
- Em exercício acima do número de vagas, na publicação de 2026-11-13 das 13:04 UTC: ALEAL com 33 para 27 vagas, ALEPI com 31 para 30, ALETO com 25 para 24 e ALEMA com 43 para 42. Na ALEAL, na ALEPI e na ALETO, a regra é o cadastro do SAPL: parlamentar ativo, com mandato sem data de fim ou com fim futuro. Seis dos 33 da ALEAL têm resultado "SUPLENTE" no TSE em 2022. Na ALEMA, todo nome da lista de deputados do portal entra como em exercício, e a lista traz 43. O projeto reproduz a fonte. Não validado: quais não estão no cargo.
- Biografia: até 2026-11-13, 16 adaptadores de assembleias gravavam o campo `biografia` no bloco normalizado, sem que o modelo publicado tivesse o campo. Decidido em 2026-11-13 (ADR-0054): o projeto não extrai, não guarda e não publica biografia. No ensaio local, 464 blocos de 17 casas deixaram de trazer o campo, e pessoas e nomes civis ficaram iguais. A publicação de 2026-11-13 das 15:27 UTC saiu com esse código, e o índice não mudou por causa dele. As entradas deste roadmap deixaram de citar perfis biográficos.
- ALEAM e ALEMA: na publicação de 2026-11-13, um deputado em exercício de cada casa está sem vínculo com o TSE ("Cristiano D’Angelo" e "Andreia M. Rezende"). As entradas de 2026-11-11 registravam todos ligados.
- ALEGO em 2026-11-13: `portal.al.go.leg.br` e `transparencia.al.go.leg.br` não completam a conexão TCP a partir de dez sondas do Globalping (oito no Brasil, em redes residenciais e de datacenter, e duas nos EUA), nem da rede do mantenedor. O DNS resolve. Nas execuções de 2026-11-12 e 2026-11-13, a coleta não baixou nenhum arquivo, gastou os 15 minutos do orçamento em 27 tentativas e publicou o que estava no cache (1.872 e 1.877 arquivos). A semente e o túnel não resolvem: a fonte não responde a nenhuma rede testada. As votações nominais seguem fora do site. Reconferido no mesmo dia, às 15:50 UTC, da rede do mantenedor e com o próprio coletor: o portal voltou a responder (136 arquivos de perfis, biografias e comissões baixados, sem falha), e a API de transparência passou a responder HTTP 403 às 47 consultas de despesas e às 4 de votações. O projeto não contorna a recusa. Não validado: se o portal responde ao runner do CI. Em 2026-11-28, o portal e a API de transparência respondem à rede do mantenedor: a coleta completa baixou 1.953 arquivos em 23 min, sem falha e sem 403. O runner segue sem completar a conexão. A ALEGO passou à semente da coleta local (ADR-0096).
- ALAP CEAP: no ensaio local de 2026-11-12, quatro gabinetes da fonte não casam com deputado em exercício e ficam fora das despesas: CARLOS LOBATO - MDB, DELEGADO INÁCIO - PDT, KAKA BARBOSA - PL e PAULO NOGUEIRA - PT. Conferido em 2026-11-13: a página da legislatura, de onde saem os perfis da casa, não traz nenhum dos quatro nomes. Sem lista oficial de quem deixou o cargo na legislatura, os gabinetes seguem fora.
- ALAP CEAP: dois lançamentos de 2025 (setembro e outubro) trazem a categoria já corrompida no HTML do portal (`Aparelhos, Equipamentos e Mquinas para uso em Escritrrrio`). O ETL reproduz o texto da fonte.
- O site só vai ao ar pelo workflow `dados` (agendado ou manual). Mudança só de interface espera a próxima execução.
- ALMG, ALRS, ALES, ALEPE e CLDF não aceitam conexão do runner do GitHub Actions: a conexão TCP expira. Nenhuma das cinco teve coleta válida no CI até 2026-11-06 (issues #5, #6 e #7 para as três primeiras). A coleta local funciona. Desde a publicação de 2026-11-07 das 19:04 UTC, as cinco estão no site pela coleta local cifrada (ADR-0034).
- Teste de 2026-11-06 com provas do Globalping, nos endereços que o ETL usa. Nenhuma das cinco responde à Azure (eastus) nem à AWS (us-east-1).
  - ALRS (API na porta 5000 e portal), ALES e CLDF respondem a todas as redes testadas no Brasil: residenciais e datacenters da AWS, do Google Cloud e da Oracle em São Paulo. ALRS e ALES também respondem à Vultr em São Paulo.
  - A ALMG, em São Paulo, recusa AWS e Oracle e responde a Google Cloud e Vultr. Redes residenciais funcionam.
  - A ALEPE recusa todos os datacenters testados, inclusive os de São Paulo. Só a rede residencial testada respondeu.
  - A ALEPA respondeu a todas as redes, nos EUA e no Brasil.
  - Um proxy numa nuvem no Brasil, fora da AWS e da Oracle, resolve quatro casas. Só um runner em rede residencial resolve as cinco.
  - Caminho escolhido em 2026-11-06: túnel SSH por uma máquina no Google Cloud em São Paulo, para ALMG, ALRS, ALES e CLDF (ADR-0029). O passo do workflow e o script estão prontos. Pendente: o mantenedor criar a máquina e os segredos (`docs/MAINTAINER_CHECKLIST.md`). A ALEPE segue fora. Em 2026-11-13, o mantenedor adiou de novo a máquina: as dez casas da semente (ALMG, ALRS, ALES, ALEPE, CLDF, ALBA, ALEMA, ALERR, ALAP e ALESE) seguem pela coleta local cifrada, e os dados delas atualizam só quando a coleta local roda.
  - Em 2026-11-07, os endereços alternativos dessas casas também recusaram conexão dos EUA. Enquanto a máquina não existe, as cinco casas vêm da coleta local do mantenedor, enviada ao CI num pacote cifrado (ADR-0034, `scripts/semente-enviar.sh`). Os dados delas atualizam só quando a coleta local roda.
- ALRS: até 2026-11-07, 112 votos de quatro projetos ficavam fora do site. A matéria cita processo SEI ("000005461-01.00/21"), cuja sequência tem a forma de CPF, e a guarda do `publish` descartava o voto. O adaptador passou a tirar essa sequência da matéria, como já se faz nas ementas das outras casas.
- Coleta local de 2026-11-07: o DNS da rede do mantenedor deixou de resolver `al.rs.gov.br`, e a ALRS saiu parcial, com cópia anterior. A semente foi refeita com a JVM lendo um arquivo de hosts (`-Djdk.net.hosts.file`) com os endereços de um resolvedor público. O TLS seguiu validando o nome.
- Em 2026-11-07, o deploy do Pages estourou o tempo de 10 minutos quatro vezes com o mesmo artefato, que estava correto. O deploy anterior, de outro artefato, levou 30 s. Uma execução nova, com artefato novo, publicou.
- ALEPE: o servidor da verba indenizatória responde 200 com lista vazia, em vez de erro, em parte das consultas. A coleta de 2026-11-07, a 4 consultas por segundo, guardou 39 de 74 listas de meses e 166 de 2.311 notas como vazias, e o site publicou 6.696 lançamentos (R$ 68,19 milhões), com R$ 6,07 milhões em "Sem detalhamento na fonte" que a fonte detalha. A causa foi corrigida em 2026-11-08: intervalo de 0,9 s por consulta, confirmação de toda lista vazia (inclusive a já guardada) e varredura final. Uma auditoria a 1 consulta por segundo achou o cache igual à fonte. O defeito foi achado por conferência manual: nenhum teste automático detecta resposta vazia que o servidor dá por engano.
- Outras fontes de despesa por deputado e mês, conferidas contra a fonte depois do defeito da ALEPE, em 2026-11-08: na ALMG, as 28 respostas vazias do cache (27 listas de comissões e 1 de datas de verba) são vazias na fonte também. Na ALEGO, 30 pares deputado e mês sorteados entre os 1.765 que o resumo da fonte lista têm o mesmo número de lançamentos e o mesmo valor no site; uma amostra pequena não prova que não haja lacuna. Na ALRS e na ALES, uma amostra de 8 respostas vazias de cada uma, consultada a 1 requisição por segundo em 2026-11-08, confirmou que são vazias na fonte oficial. A ALERJ não foi conferida.
- ALRS: nas despesas parlamentares por categoria (`alrs-gastos`), em quatro consultas mensais (em dois deputados) a página da própria fonte apresenta divergência de centavos entre o total informado no resumo e a soma dos itens da tabela. O adaptador registra o aviso no log e publica a soma calculada das categorias.
- ALEPE, ALES e ALRS (a CLDF saiu desta lista em 2026-12-22, com o ADR-0164): o bloco de mandatos traz só a legislatura atual (2023 a 2027), mas proposições e votos começam em 2022 para quem já era deputado. O perfil mostra a atuação de 2022 sem o mandato daquele ano. Sondagem de 2026-11-13, sem implementação: a CLDF publica a página da legislatura anterior (`/deputados-2019-2022`, HTTP 200). Na ALEPE, `deputados.php?leg=-15` devolve 175 nomes, e `leg=-16`, 163, todos entre os 175: não é uma lista por legislatura. Na ALES, `/Deputado/Lista` não mostra filtro de legislatura. Na ALRS, `listarDeputados` responde 404. Nenhuma das respostas traz o período de exercício de cada deputado, e o projeto não publica como mandato inteiro o que a fonte não data. Decidido pelo mantenedor em 2026-11-13: a limitação fica.
- A API da ALMG restringe certos recursos como `/proposicoes/pesquisa` (`Access Denied`). Deputados, comissões e verbas indenizatórias são abertos e funcionam via API v2. As proposições vêm do CSV anual dos dados abertos (`almg-proposicoes`).
- ALESC: as despesas dos gabinetes (`alesc-despesas`) cobrem 2023 a 2026 e entram só para os 40 deputados em exercício. Em 2026-11-06, 4.355 de 54.524 linhas não correspondiam a nenhum deles e foram descartadas; a contagem aparece na saída do `normalize`. A fonte não traz CNPJ nem número de documento, e o favorecido vem vazio em cerca de 21% das linhas.
- ALESC: o favorecido MEI vem como nome e CPF. A sequência de 11 dígitos é removida na normalização (`Guarda.semCpf`), como na Câmara, no Senado, na ALESP e na ALMG.
- ALEP: a consulta das verbas de ressarcimento por deputado (`api/ressarcimento`) exige reCAPTCHA v3, conforme o script da própria página (2026-11-06). O ETL não contorna CAPTCHA, então essas despesas não são coletadas (`alep-ressarcimento`, bloqueado). Destrava com um pedido pela Lei de Acesso à Informação, que é do mantenedor: o rascunho está em `docs/PEDIDOS_DE_ACESSO.md` desde 2026-11-19.
- ALERJ: as despesas vêm da API do DOCIGP desde 2026-11-07 (`alerj-docigp`). Três deputados em exercício têm `remote_id` nulo (ids 344, 514 e 515) e entram pelo mapa fixo 344→131, 514→135 e 515→136, com o envelope `data` ou `rows`. Em 2026-12-02 a API mudou de formato, e o adaptador acompanhou (ADR-0112). No site em 2026-11-09, às 00:32 UTC, 31.062 lançamentos em 70 deputados. A conexão oscila: nesta execução 4 perfis ficaram sem atualização, com cópia anterior. A Azure (eastus) recebeu resposta, e a AWS nos EUA e o Google Cloud e a Oracle em São Paulo não.
- ALEGO: as votações nominais (`alego-votacoes`) estão no adaptador. Em 2026-11-09 o DNS de `transparencia.al.go.leg.br` resolvia e a conexão TCP na porta 443 expirava sem completar, a partir do runner do GitHub Actions e de sondas no Brasil e no exterior. Os JSON anuais de votações ficaram inalcançáveis. O bloco de votos não entrou no site. As 51.156 despesas saíram da cópia em cache. Em 2026-11-28, a coleta local trouxe 82.400 votos nominais em 42 deputados: chegam ao site pela semente (ADR-0096).
- CMSP (capital): só vereadores em exercício entram. Os 9 suplentes sem exercício e quem deixou a vereança na legislatura ficam fora. O serviço não tem voto nominal por vereador, e os perfis ficam sem votações e sem foto. As proposições cobrem, desde 2022, só o que está em tramitação, virou lei ou foi vetado: o serviço não informa o autor do projeto encerrado sem virar lei, nem separa autor de coautor.
- CMSP: 4 dos 55 vereadores ficaram sem vínculo com o TSE porque o nome parlamentar difere do nome de urna (por exemplo, uma palavra só). O vínculo ignora só a pontuação ("Jr.", "Dra."), porque casar por palavras soltas ligaria homônimos parciais e atribuiria candidaturas e bens a outra pessoa.
- CMSP: a fonte deixa cargo antigo da Mesa sem data de fim quando há sucessor. Em cargo exclusivo (Mesa, presidência e vice-presidência de comissão), vale o de início mais recente entre os vereadores em exercício.
- Capital: a eleição de 2020 não entra, porque o eleito prefeito deixou o cargo em 2021 e a regra de mandato do projeto supõe os quatro anos do eleito. A despesa do Executivo também não: a API do TCE-SP devolve lista vazia para a capital, e o Diário Oficial da Cidade respondeu 403 à requisição direta.
- Caraguatatuba (ADR-0057): o sistema legislativo da Câmara não mantém a situação de tramitação (69 de 70 projetos de lei de 2024 constavam "em tramitação" em 2026-11-13). O campo sai vazio, e a nota do bloco diz por quê.
- Caraguatatuba: sem votação nominal, sem discurso e sem ato do prefeito com fonte validada. A agenda do prefeito é um calendário do Google, cujo endereço tem e-mail, e fica fora.
- Caraguatatuba: presença só de 2025 e 2026, e comissões sem registro em 2023 e 2024. A composição atual das comissões vem sem data.
- Caraguatatuba: o bloco de despesas do vereador traz só diárias, ligadas pelo nome do beneficiário. Em 2025 a fonte deixa o cargo em branco em 47 de 96 registros; neles só vale o nome idêntico ao nome civil. Destino e motivo saem na descrição da despesa desde 2026-11-14; o motivo é texto livre da Câmara e vem em branco em 70 dos 96 registros de 2025.
- Caraguatatuba: o sistema legislativo da Câmara (`sistema.camaracaragua.sp.gov.br`) não aceitou conexão do runner do GitHub Actions em 2026-11-13 (cinco tentativas, todas com tempo esgotado). A casa vem da coleta local cifrada (ADR-0034), e os dados dos vereadores só atualizam quando a coleta local roda. O portal da Câmara e o portal da transparência não chegaram a ser chamados pelo runner. Em 2026-12-03, o sistema não aceitava conexão de nenhuma rede testada (seção "Fontes parciais em 2026-12-03").
- Caraguatatuba: a leitura do sistema legislativo e do portal é de HTML sem contrato. Mudança de marcação quebra a coleta, e o perfil fica com a última cópia válida. A saída do `normalize` conta a matéria anunciada pela pesquisa e não lida.
- Até 2026-11-13, o recorte da prestação de contas do TSE ficava no cache para sempre nas eleições fechadas, e quem entrava na cobertura depois ficava sem o bloco de financiamento. No site daquele dia, deputados estaduais do AP, de RR e de MT tinham candidaturas e nenhum registro de financiamento. O `fetch tse` passou a refazer o recorte da eleição quando as candidaturas cobertas mudam (ADR-0057). Na publicação de 2026-11-13 das 21:42 UTC, as candidaturas com prestação de contas foram de 63.534 a 77.877, e os perfis com o bloco de financiamento, de 2.077 a 2.457.
- Cartão "Total no período" das despesas: até 2026-11-13, valor com dez dígitos antes da vírgula quebrava a linha no meio do número, na largura de 1366 px. Corrigido em 2026-11-14: de R$ 100 milhões para cima, o cartão usa letra menor.
- Sigla de partido (ADR-0058): o partido na data de cada voto não é unificado, e a linha do voto mostra a grafia da casa. A tabela de nomes por extenso e abreviações é mantida à mão; grafia nova de uma casa volta a partir o filtro até entrar na tabela, e a saída do `publish` a lista.
- Cache do GitHub Actions, conferido em 2026-11-13: o cache `dados-*` guarda em claro o cache bruto de todas as fontes (1 GB), com CPF e contato de gabinete que as fontes publicam e o projeto não. O cache é da `main`, o `ci.yml` roda em pull request, e a aprovação de workflow de fork só é exigida de quem contribui pela primeira vez. Um pull request de fork que altere o workflow conseguiria restaurar esse cache. O pacote da coleta local é cifrado por esse motivo (ADR-0034); o cache não é. Em 2026-11-14, a aprovação passou a ser exigida de todo colaborador externo (`all_external_contributors`, nas configurações do repositório). Desde 2026-12-03, o cache sai cifrado, com o segredo `CACHE_CHAVE` (seção "Cache cifrado e padrões de privacidade no CI"). Os caches em claro anteriores seguem no repositório até o GitHub os remover: até lá, quem aprova a execução de um pull request de fork precisa ler antes a mudança no workflow.
- Coleta local agendada (ADR-0034): depende de a máquina do mantenedor estar ligada, com a sessão aberta. Desde 2026-11-19, a coleta perdida com a máquina desligada roda na entrada seguinte da sessão. Sem coleta por mais de três dias, o alerta de coleta abre uma issue para cada uma das onze casas. Uma casa com falha aborta o envio das outras.
- Até 2026-11-06, nove adaptadores (ALECE, ALEGO, ALEPE, ALERJ, ALEPA, ALES, ALRS, ALESC e CLDF) gravavam o bloco `fontes` como lista, e o `Vinculo` lê um objeto por bloco. Os perfis dessas casas saíam com os blocos sem fonte e com `atualizado_em` nulo (verificado no perfil `alerj-505` publicado). Corrigido: as fontes de cada bloco vêm da proveniência dos registros (`Registros.fontesDosBlocos`), e o `Vinculo` interrompe o `publish` se receber uma lista. No ensaio local das treze casas, nenhum bloco com registro ficou sem fonte.
- Até 2026-11-07, a ALESP repetia a mesma fonte a cada registro (um perfil citava 2.106 vezes o mesmo arquivo de despesas), e o bloco de participação em votações saía sem fonte. Corrigido no adaptador. O `publish` passou a tirar fontes repetidas de qualquer bloco e, se um adaptador não declarar a fonte de um bloco com registro, a citar a proveniência dos registros, com o caso contado no log.
- Até 2026-11-06, o cargo `deputado_distrital` não estava na tabela de blocos do `Publicador`, e os perfis da CLDF saíam sem bloco nenhum, nem mandato. Corrigido, com um teste que confere os blocos de todo cargo do schema.
- ALESP: o repositório de dados abertos (`www.al.sp.gov.br/repositorioDados`) responde HTTP 503 desde 2026-11-17, à máquina do mantenedor e ao CI. A ALESP e o `executivosp`, que lia o arquivo de normas desse repositório, saíram com status "parcial" e com a cópia anterior. Em 2026-11-28, a causa: a ALESP trocou o repositório por um portal novo. Os dois adaptadores passaram ao endereço novo (ADR-0094, seção "Portal de dados abertos da ALESP").


## Publicação

- Pages e execução diária ativos desde 2026-11-01 (`ETL_AGENDADO` e `PUBLICAR_PAGES` em `true`). Passos em `docs/MAINTAINER_CHECKLIST.md`.

## Casas estaduais e municipais no site

Estado da publicação de 2026-11-10, às 23:06 UTC, com 2.116 perfis. "Perfis" conta os perfis com o identificador da casa, inclusive os fundidos com outra casa.
As linhas de ALMT a ALAP foram medidas na publicação de 2026-11-13, às 13:04 UTC, com 2.523 perfis: os 424 perfis dessas 14 casas foram baixados do site e contados. Até 2026-11-13, essas linhas repetiam o número de vagas da casa, e não o que estava publicado.
A linha da Câmara de Caraguatatuba foi medida na publicação de 2026-11-13, às 22:58 UTC, com 2.551 perfis: os 28 perfis do município foram baixados do site e contados.

| Casa | Coleta no CI | Perfis | Vínculo com o TSE | Blocos além de mandato e candidaturas |
|---|---|---|---|---|
| ALESP (SP) | ok | 153 | 140 | votações em comissão, proposições, despesas e comissões |
| ALMG (MG) | ok, pela coleta local cifrada | 110 | 109 | comissões, despesas (118.453 lançamentos em 107 deputados) e proposições (58.861 autorias em 108 deputados) |
| ALEP (PR) | parcial: 4 sessões passaram a responder 404, com cópia anterior | 54 | 51 | comissões, proposições (24.343) e votações nominais (197.815 votos em 51 deputados) |
| ALBA (BA) | ok, pela coleta local cifrada | 63 | 63 | comissões, verba indenizatória (17.430 lançamentos em 63 deputados, R$ 130,27 milhões, sem fornecedor), proposições (9.753 autorias em 63 deputados) e presença em sessão plenária (27.972 registros em 63 deputados, sendo 21.917 presenças, 259 faltas justificadas e 5.796 faltas) |
| ALERJ (RJ) | ok; o DOCIGP oscila e já deixou perfis sem atualização, com cópia anterior | 70 | 70 | despesas (31.062 lançamentos em 70 deputados) |
| ALRS (RS) | ok, pela coleta local cifrada | 55 | 54 | comissões, proposições (4.504 em 55 deputados), gastos por categoria e mês (27.690 linhas em 55 deputados, R$ 35,82 milhões, sem fornecedor) e votos em plenário (33.204 votos em 55 deputados, sem bloco de participação) |
| ALECE (CE) | ok | 54 | 51 | comissões, despesas (15.511 lançamentos), votações nominais (2.439 votos) e proposições (5.553 em 53 deputados) |
| ALESC (SC) | ok | 40 | 40 | despesas, comissões, proposições (2.103 da 20ª legislatura em 40 deputados) votações nominais (5.674 votos em 39 deputados, sem bloco de participação) e presença em sessão plenária (16.707 registros em 40 deputados, 4.400 deles de ausência justificada) |
| ALEGO (GO) | parcial: a conexão TCP 443 da API de votações expirou sem completar; despesas da cópia em cache | 43 | 43 | comissões e frentes e despesas (51.156 lançamentos) |
| ALES (ES) | ok, pela coleta local cifrada | 30 | 29 | comissões, proposições (12.331 autorias em 30 deputados) e cotas por produto e mês (3.108 linhas em 30 deputados, R$ 7,72 milhões em valor solicitado, sem fornecedor) |
| ALEPA (PA) | ok | 41 | 40 | comissões e votações nominais (7.044 votos em 41 deputados, com participação por ano) |
| ALEPE (PE) | ok, pela coleta local cifrada | 49 | 49 | comissões, proposições (26.911 autorias em 49 deputados) e despesas (10.464 lançamentos em 44 deputados, R$ 104,85 milhões) |
| CLDF (DF) | ok, pela coleta local cifrada | 24 | 24 | comissões e proposições (26.067 autorias em 24 deputados) |
| ALMT (MT) | ok | 24 | 24 | cargos em órgãos (34 em 14 deputados) |
| ALEMS (MS) | ok | 24 | 24 | cargos em órgãos (7 em 7 deputados) |
| ALPB (PB) | ok | 56, com 35 em exercício | 56 | cargos em órgãos (30 em 14 deputados) e proposições (14.010 em 56 deputados) |
| ALEAM (AM) | ok | 26, com 24 em exercício | 25 | cargos em órgãos (65 em 13 deputados) e proposições (7.762 em 25 deputados) |
| ALEAL (AL) | ok | 34, com 33 em exercício para 27 vagas | 34 | cargos em órgãos (39 em 15 deputados) e proposições (3.807 em 29 deputados) |
| ALERO (RO) | ok | 26, com 24 em exercício | 26 | cargos em órgãos (39 em 13 deputados) e proposições (7.294 em 26 deputados) |
| ALEPI (PI) | ok | 42, com 31 em exercício para 30 vagas | 42 | cargos em órgãos (69 em 19 deputados) e proposições (3.468 em 39 deputados) |
| ALRN (RN) | ok | 24 | 24 | cargos em órgãos (7 em 7 deputados) |
| ALETO (TO) | ok | 27, com 25 em exercício para 24 vagas | 27 | cargos em órgãos (43 em 16 deputados) e proposições (4.902 em 21 deputados) |
| ALESE (SE) | ok, pela coleta local cifrada | 24 | 22 | cargos em órgãos e comissões (329 em 24 deputados) e proposições (27.801 em 24 deputados) |
| ALEMA (MA) | ok, pela coleta local cifrada | 43, todos em exercício, para 42 vagas | 42 | cargos em órgãos (8 em 8 deputados) |
| ALEAC (AC) | parcial: uma ficha de parlamentar respondeu 404, com cópia anterior | 25, com 24 em exercício | 25 | cargos em órgãos (67 em 12 deputados) e proposições (2.817 em 25 deputados) |
| ALERR (RR) | ok, pela coleta local cifrada | 25, com 24 em exercício | 25 | cargos em órgãos (53 em 16 deputados) e proposições (1.134 em 11 deputados) |
| ALAP (AP) | ok, pela coleta local cifrada | 24 | 24 | cargos em órgãos (6 em 6 deputados) e despesas da CEAP (6.013 lançamentos em 24 deputados) |
| CMSP (capital) | ok | 55 | 51 | comissões e proposições (6.547) |
| Câmara de Caraguatatuba | ok, pela coleta local cifrada | 24, com 15 em exercício | 24 | Mesa e comissões (44 cargos), proposições (3.859 em 24 vereadores), presença em sessão plenária (1.190 registros em 15 vereadores, sendo 1.178 presenças, 11 faltas justificadas e 1 falta) e diárias (46 em 9 vereadores) |
| Câmara do piloto (SAPL) | ok | 50 | 50 | votos, presença, falas, matérias, despesas e comissões |

Conferido nos 841 perfis das 14 casas da tabela, inclusive os fundidos com outra casa: os 5.175 blocos com registro citam fonte e data. As linhas de ALMG e CLDF repetem a conferência anterior: perfis fundidos com a Câmara somam os blocos das duas casas, e a contagem só da casa não foi refeita. Os 9 registros da ALEPE (e-mail na ementa), os 23 da CLDF e os 3 da ALRS (número de telefone na ementa) que a guarda do `publish` removeu não entram nas contagens. A participação em votações da ALESP saía sem fonte até 2026-11-07 (ver "Limitações conhecidas"). Os oito governadores eleitos em 2022 que concorreram a outro cargo saíram de em exercício (ADR-0033), e restam 19 governadores em exercício.

## Cobertura 2022 a 2026 (ADR-0009)

Alvo fixado em 2026-11-02: nível federal e município piloto, de 2022-01-01 a 2026-10-31. Cobertura após as etapas A a F: o que tem fonte publicada está coletado; resta só a defasagem das próprias fontes (TCE-SP e cartão de pagamento, cerca de 2 meses).

| Etapa | Entrega | Estimativa | Estado |
|---|---|---|---|
| A | 2022 federal: Câmara e Senado desde 2022-01-01 (56ª legislatura), Presidência com mandato de 2019 a 2023 | 4 a 5 h | concluída em 2026-11-02: 896 deputados (33 da 56ª sem exercício desde 2022 ficam fora), 146 senadores, 4.076 atos; 9 pessoas com perfil em duas casas fundidas num perfil só |
| B | Campinas 2022 a 2024: SAPL com 18ª legislatura, transparência, TSE 2020, prefeito anterior, vice-prefeito, TCE | 4 a 5 h | concluída em 2026-11-02: 50 vereadores, 35.647 votos, 20.253 lançamentos de despesa, prefeito com os mandatos de 2021 e 2025 e 56 meses de despesas, vice-prefeito publicado |
| C | Atos normativos municipais no prefeito (SAPL) | 2 h | concluída em 2026-11-02: 3.904 normas de 2022 a 2026, 3.902 no período dos mandatos |
| D | Comissões dos vereadores (SAPL) | 2 h | concluída em 2026-11-02: 1.161 participações em comissão desde 2022 |
| E | Cartão de pagamento e viagens da Presidência (Portal da Transparência, ZIPs sem chave) | 4 a 5 h | concluída em 2026-11-02: 12 meses no mandato de 2019 a 2023 e 45 no vigente; cartão por unidade gestora, diárias, passagens e outros gastos; viagens de 2024 a 2026 validadas e publicadas no site |
| F | Agenda da Presidência: validação do padrão por dia e do arquivo de 2022; adaptador só se passar | 1 h, depois 4 a 6 h | concluída em 2026-11-02: 6.201 compromissos no site (5.480 no presidente vigente de 2023 a 2026 e 721 no de 2019 a 2023); 2022 pelo Internet Archive |

Sem fonte publicada, fora do alvo: agenda do prefeito, presença em evento no Senado, verba de gabinete da câmara municipal.

### Cobertura federal desde 2019 (ADR-0135, 2026-12-14)

A esfera federal passa a começar em 2019: a 56ª legislatura inteira e o mandato presidencial de 2019 a 2023 desde o início. Municípios, assembleias, governos estaduais e a agenda da Presidência seguem em 2022.

| Frente | Entrega | Estado |
|---|---|---|
| Câmara | 2019 a 2021: arquivos anuais, cota e detalhe por deputado; 34 deputados que saíram antes de 2022 | concluída no CI: 930 deputados normalizados; carga inicial concluída em 2026-12-16 (em 2026-12-20, 15 min sem falha) |
| Senado | 2019 a 2021; 12 senadores que saíram antes de 2022 | concluída no CI: 158 senadores publicados em 2026-12-14 (159 normalizados em 2026-12-20, 2 min sem falha) |
| Presidência | Atos, cartão de pagamento e viagens desde 2019 | concluída no CI: 2.931 atos de 2019 a 2022 e 83.991 registros de despesa publicados no mandato de 2019 a 2023 |
| Emendas | Orçamentos de 2019 em diante | concluída no CI: 51.872 emendas individuais de 1.205 autores normalizadas; vínculo corrigido em 2026-12-20 (ADR-0140) |
| Agenda da Presidência | 2019 a 2021 | não feito: sem fonte (a página arquivada de 2019 responde 302) |
| Site | Texto da página inicial e da metodologia | concluída |

Conferido em 2026-12-20 sobre a publicação de 2026-12-14 (execução 49229119601, 3.081 perfis) e os logs de 2026-12-15 a 2026-12-20: os perfis novos de 2019 a 2021 (como `cam-74305`, `cam-204397` e `sen-751`) entraram no site com votos, despesas, proposições, discursos, órgãos e emendas. A conferência achou dois defeitos ligados a 2019, corrigidos em 2026-12-20: `orientacao_governo` (`GOV.` na Câmara e `sequencialVotacao` nulo no Senado, issues #35 e #36, ADR-0139) e emendas de 2019 ligadas a homônimos sem mandato federal no período (ADR-0140).

## Interface do site (ADR-0012)

Concluída em 2026-11-02. A interface foi refeita sem mudar dado, rota nem fonte.

| Etapa | Entrega | Estado |
|---|---|---|
| Casca | Cabeçalho e rodapé novos, alternância manual de tema (Auto, Claro e Escuro) com persistência em storage, anel de foco com contraste, foco movido ao conteúdo na troca de página, título de aba por perfil, rolagem restaurada ao voltar | concluída |
| Página inicial | Apresentação do site com números do índice, busca por palavras, situação e esfera com contagem, filtros no endereço, "Mostrar mais", estados de carga e de erro | concluída |
| Estado das coletas | Página própria (`/estado`) e resumo na página inicial | concluída |
| Perfil | Sumário por blocos com o bloco em leitura, endereço por bloco, blocos sem registro mais baixos, cabeçalho fixo nas tabelas (sticky header), tabelas em cartões no celular, despesas por ano, link para o JSON do perfil | concluída |
| Detalhe anual | Migalhas, troca de ano, filtro em todos os campos, paginação e cabeçalho fixo nas tabelas | concluída |
| Documentos | Tipografia de leitura, sumário por seção, links externos em outra aba, tabelas e código rolantes por teclado | concluída |
| Impressão | Perfil e documentos em preto sobre branco, com o endereço de cada fonte | concluída |

Verificação de 2026-11-02, com scripts locais (Playwright e axe-core, fora do repositório):

- axe-core sem achados em 96 combinações de página, largura (1366, 390 e 320 px) e tema, no Chromium. Sem achados também nas amostras de Firefox e WebKit.
- Fluxos de lista, perfil, detalhe, documentos e teclado passam no Chromium, no Firefox e no WebKit, também na versão de produção servida em subcaminho.
- Nenhuma requisição a terceiros e nenhum erro de console, com a CSP intacta.

## Revisão de UX e UI (ADR-0035 e ADR-0036)

Concluída em 2026-11-07, sem mudar dado, rota nem parâmetro de URL.

| Fase | Entrega | Estado |
|---|---|---|
| 1. CSS e tokens | Tokens de cor novos nos dois temas, rótulo de seção único, mínimo de 13 px, alvo de 32 px em filtros e selos clicáveis, barra de despesa com contraste, coluna de leitura de 40 rem nos documentos, degradê na faixa de blocos do celular | concluída |
| 2. Estrutura | Cabeçalho de uma linha com menu abaixo de 64 rem e dois grupos a partir daí; busca na apresentação da inicial; data dos dados na linha de resultados; esfera à vista no celular; partidos em ordem alfabética só em recortes de até 12; perfil em três níveis; anos no topo de cada bloco; lado a lado corrigido; dados abertos com tabela por estado; estado das coletas com marcador por estado e nome de todas as coletas; links de fonte com texto próprio | concluída |
| 3. Interações | Link de endereço por bloco, impressão pelo perfil, tema em três opções no menu, sumário fixo dos documentos no celular, busca nas páginas internas, ADR-0036 do lado a lado | concluída |

Também corrigido: o clique no sumário do perfil e dos documentos deixava o bloco ou o título embaixo da faixa fixa do celular.
O roteador passa a usar o `scroll-padding-top` do CSS como deslocamento.

Depois da publicação, o controle de tema virou um interruptor entre claro e escuro: trilho em pílula e bolinha, à esquerda no tema escuro e à direita no claro.
Ele substitui o botão de três estados (Auto, Claro e Escuro) e as três opções do menu do celular (ADR-0035, item 26).
Sem escolha salva, o site segue o aparelho. Quando o interruptor volta ao tema do aparelho, a escolha salva some.

Medidas no Chromium, com o CSS e o HTML novos sobre o site publicado:

| Medida | Antes | Depois |
|---|---|---|
| Altura do cabeçalho em 390 px | 193 px | 61 px |
| Topo do campo de busca em 390 px | 726 px | 360 px |
| Topo do campo de busca em 1366 px | 509 px | 331 px |
| Primeiro bloco do perfil de referência em 390 px | 972 px | 737 px |
| Chips de filtro na inicial com dados reais | 19 | 8 |

Verificação de 2026-11-07:

- Antes do push: checagem de tipos dos templates com `ngc --noEmit`, em modo estrito, sem erro. Testes unitários de `rotulos` e `tema`: 20 de 20. Novos: casa legislativa do lado a lado e período dos anos.
- CI do commit `0fe78e0`: build, testes unitários e E2E com axe passaram (69 testes, 1 pulado: o de teclado no celular emulado).
- Publicado no mesmo dia pelo workflow `dados`, com a fonte `contrib` e as demais do cache.
- No site publicado, no Chromium: axe-core (WCAG 2.0 e 2.1, A e AA) sem achados em 10 rotas, em 390 e 1366 px, nos dois temas.
- No site publicado: Esc fecha o menu e devolve o foco ao botão; o título do bloco e o do documento param abaixo da faixa fixa; o foco vai ao lado a lado montado; a busca do cabeçalho leva à lista com `?q=`.
- Sem transbordo horizontal em 320 px em nenhuma rota. Nenhuma requisição a terceiros e nenhum erro de console.

Limitações:

- Em 1366 px, a busca da inicial ficou a 331 px do topo. A meta do ADR-0035 era abaixo de 300 px.
- Não validado: teste com pessoas (roteiro no ADR-0035), leitor de tela real, Firefox e WebKit.
- Fica fora: link de cada coleta para a seção dela em Fontes (ver ADR-0035).

## Refino da experiência (ADR-0055)

Concluído e publicado em 2026-11-13, sem mudar dado, rota nem parâmetro de URL.
A estrutura do ADR-0035 fica. A revisão trata de carga, retorno da busca, erros, toque, movimento e leitura das tabelas.

| Frente | Entrega | Estado |
|---|---|---|
| Carga | Perfil pedido sem esperar o índice; cabeçalho do perfil imediato a partir do índice em memória; índice pedido antes de o site iniciar; tema salvo aplicado antes da primeira pintura; páginas secundárias em arquivos separados, baixados em segundo plano; perfil pedido com o mouse parado sobre o cartão | concluída |
| Busca | Contagem e "Ver na lista" ao lado do campo; Enter leva a tela e o foco à contagem e fecha o teclado do celular; termo marcado no cartão; estado na busca, pela sigla e pelo nome | concluída |
| Erros | Falha de rede separada de perfil inexistente; "Tentar de novo" no perfil, no detalhe anual e nos documentos | concluída |
| Toque e movimento | Estado pressionado em botões, chips, cartões e menu; troca de página e de tema com esmaecer de 160 ms; sanfona com altura animada onde há suporte; ícone de sol ou lua no interruptor de tema | concluída |
| Leitura | Valor ausente em tom mais baixo, com a mesma frase; cabeçalho de coluna numérica alinhado aos valores; "ver na fonte" em uma linha; `text-wrap: pretty` | concluída |
| Compartilhar e inclusão | Botão "Compartilhar" no perfil; metadados Open Graph de título e descrição; `prefers-contrast: more`; lugar reservado para a barra de rolagem | concluída |

Medidas no Chromium, com build de produção e os dados publicados em 2026-11-11.
Carga: servidor local com HTTP/2 e gzip, processador 4 vezes mais lento, cache frio, mediana de 5 execuções.
Rede lenta: 1,6 Mbit/s e 150 ms. Rede típica: 9 Mbit/s e 85 ms.

| Medida | Antes | Depois |
|---|---|---|
| JS inicial (bruto / transferido) | 451,68 kB / 116,51 kB | 375,08 kB / 101,13 kB |
| CSS (bruto / transferido) | 45,83 kB / 7,88 kB | 49,63 kB / 8,43 kB |
| Perfil por link direto até o primeiro bloco, rede lenta | 2.494 ms | 1.532 ms |
| Perfil por link direto até o primeiro bloco, rede típica | 941 ms | 910 ms |
| Bytes transferidos no perfil por link direto | 257 kB | 137 kB |
| Página inicial até o primeiro cartão, rede lenta | 1.991 ms | 1.982 ms |
| Página inicial até o primeiro cartão, rede típica | 948 ms | 909 ms |
| Bytes transferidos na página inicial | 244 kB | 225 kB |
| Do clique no cartão ao nome no perfil, rede lenta | 229 ms | 74 ms |
| Do clique no cartão ao nome no perfil, rede típica | 158 ms | 76 ms |
| Topo do campo de busca em 390 px | 360 px | 382 px |
| Topo da contagem em 1366 px | 805 px | 839 px |
| Topo da contagem em 390 px | 1.007 px | 1.063 px |

Verificação de 2026-11-13, antes do push:

- Build de produção sem aviso. Testes unitários: 21 de 21. Novos: marcação do termo da busca e chave do tema no script de arranque.
- E2E com axe: 73 testes passaram e 1 foi pulado (o de teclado no celular emulado). Novos: Enter na busca e nova tentativa no perfil.
- Roteiro local com 27 conferências, no Chromium, no WebKit e no Firefox: índice baixado uma vez na inicial; perfil por link direto sem baixar o índice; identificador antigo leva ao perfil vigente; cabeçalho imediato vindo da lista; rolagem restaurada ao voltar; tema aplicado antes de o site iniciar; "Compartilhar" copia o endereço; falha de rede recupera com "Tentar de novo"; sem transbordo lateral em 320 px em 6 rotas.
- axe-core (WCAG 2.0, 2.1 e 2.2, A e AA) sem achados nos estados novos, em 390 e 1366 px, nos dois temas: busca digitada com marcação, busca sem resultado, prévia do perfil, perfil com falha de rede e perfil carregado.
- Nenhuma requisição a terceiros e nenhum erro de console.

Publicação de 2026-11-13:

- CI do commit `7e65616`: build, testes unitários e E2E com axe passaram (73 testes, 1 pulado).
- Publicado pelo workflow `dados`, com a fonte `contrib` e as demais do cache.
- No site publicado, o roteiro de 27 conferências passou no Chromium, no WebKit e no Firefox.
- No site publicado, no Chromium: axe-core (WCAG 2.0, 2.1 e 2.2, A e AA) sem achados em 12 rotas, em 390 e 1366 px, nos dois temas. Nenhuma requisição a terceiros e nenhum erro de console.

Limitações:

- Na página inicial o ganho de carga é pequeno: nenhum em rede lenta e 4 % em rede típica. O tempo depende do total de bytes, que quase não mudou.
- A linha de retorno da busca e o rótulo mais longo desceram a lista: 34 px em 1366 px e 56 px em 390 px. Enter leva à lista.
- `withViewTransitions` do Angular 21.2 está marcado como prévia para desenvolvedores. Sem a API no navegador, a troca de página é direta.
- Não validado: teste com pessoas, leitor de tela real, aparelho real e a prévia do link em aplicativos de mensagem.
- Fica fora: sugestões abaixo da busca do cabeçalho, filtros em coluna lateral e uso sem rede (ver ADR-0055).

## Ponto de partida na página inicial (ADR-0056)

Concluído e publicado em 2026-11-13, sem mudar dado nem rota.
Sem busca e sem recorte, a página inicial deixa de listar políticos e mostra portas de entrada.

| Etapa | Entrega | Estado |
|---|---|---|
| Ponto de partida | Índice "Pelo estado" (ordem alfabética) e índice "Pelo cargo" (por esfera, ordem institucional), com a contagem de quem está em exercício; "Ver todos", "aguardando posse" e "fora de exercício" logo abaixo; data dos dados e estado das coletas | concluída |
| Lista sob pedido | A lista aparece com busca, recorte ou "Ver todos" (`lista=completa` no endereço); "Limpar tudo" e a remoção do último filtro voltam ao ponto de partida | concluída |
| Histórico | Escolher uma porta de entrada cria entrada no histórico; Voltar retorna ao ponto de partida na mesma rolagem; a tela vai aos filtros e o foco vai à contagem | concluída |
| Cargo depois do estado | Com um estado escolhido, os cargos do recorte viram chips com contagem, no lugar da esfera | concluída |

Medidas no Chromium. Antes: site publicado, com os dados de 2026-11-13. Depois: build novo, com os dados de 2026-11-11.

| Medida | Antes | Depois |
|---|---|---|
| Altura da página inicial em 390 px | 7.795 px | 3.071 px |
| Altura da página inicial em 1366 px | 3.275 px | 1.679 px |
| Cartões de políticos ao abrir a página | 48, todos de nomes com "A" | 0 |
| Portas de entrada ao abrir a página | 0 | 36 (27 estados e 9 cargos) |

Verificação de 2026-11-13, na cópia de trabalho:

- Build de produção sem aviso. Testes unitários: 21 de 21.
- E2E com axe: 87 testes passaram e 1 foi pulado (o de teclado no celular emulado). Novos: ponto de partida sem cartões; estado abre a lista e Voltar retorna; "Ver todos" e "Limpar tudo"; chips de cargo com estado escolhido. A varredura do axe cobre o ponto de partida, a lista completa e a lista de um estado, nos dois temas.
- Roteiro local com os dados de 2026-11-11: índice baixado uma vez; cada porta com endereço próprio; Voltar e Avançar; mesmo estado de novo depois de "Limpar tudo"; voltar de um perfil reabre a lista; digitar na busca abre a lista; sem transbordo lateral em 320 px; nenhum erro de console.

Publicação de 2026-11-13:

- CI do commit `c54b10a`: build, testes unitários e E2E com axe passaram (87 testes, 1 pulado).
- Publicado pelo workflow `dados`, com a fonte `contrib` e as demais do cache.
- No site publicado, em 390 e 1366 px, no Chromium, no WebKit e no Firefox: ponto de partida com 27 estados e nenhum cartão; índice baixado uma vez; o estado abre a lista com o foco na contagem e os chips de cargo; Voltar retorna ao ponto de partida na mesma rolagem; "Ver todos" abre a lista completa; digitar na busca abre a lista.
- No site publicado, no Chromium: axe-core (WCAG 2.0, 2.1 e 2.2, A e AA) sem achados em 14 rotas, em 390 e 1366 px, nos dois temas. Nenhuma requisição a terceiros e nenhum erro de console.

Limitações:

- Quem usava a lista completa dá um clique a mais.
- "Limpar tudo" não cria entrada no histórico: depois dele, o primeiro Voltar pode parecer não fazer nada.
- No celular, o índice de estados tem 14 linhas em duas colunas.
- Não validado: teste com pessoas, leitor de tela real e aparelho real.

## Logotipo do site (ADR-0060)

Concluído e publicado em 2026-11-14, sem mudar dado, rota nem texto.
O frontão com colunas dá lugar ao plenário entre colchetes.

| Peça | Entrega | Estado |
|---|---|---|
| Assinatura | Hemiciclo de 27 pontos iguais, um por unidade da federação, em três fileiras, com o ponto da tribuna, entre colchetes de citação; no cabeçalho e no rodapé | concluída |
| Redução | Colchetes e ponto sobre quadrado de cantos arredondados, no favicon, com versão para o tema escuro | concluída |

Verificação de 2026-11-14, na cópia de trabalho:

- Build de produção sem aviso. Testes unitários: 23 de 23.
- E2E com axe: 95 testes passaram e 1 foi pulado (o de teclado no celular emulado).
- No build com dados sintéticos, no Chromium, no Firefox e no WebKit, em 320, 390 e 1366 px, nos dois temas: marca e botão "Menu" na mesma linha em 320 px; cabeçalho com os mesmos 61 px de altura; sem transbordo lateral; nenhum erro de console.
- Com cores forçadas, no Chromium: o desenho usa a cor de texto do sistema.
- Favicon servido como `image/svg+xml` e desenhado igual nos três motores, nos esquemas de cor claro e escuro.

Publicação de 2026-11-14:

- CI do commit `89de0bd`: build, 396 testes do ETL, 23 testes unitários do site e E2E com axe passaram (95 testes, 1 pulado).
- Publicado pelo workflow `dados`, com a fonte `alesc` e as demais do cache. A publicação estava bloqueada desde a coleta agendada do dia, e o ADR-0059 depende da coleta da ALESC para destravar.
- No site publicado, no Chromium, no Firefox e no WebKit, em 1366 px nos dois temas, em 320 px no tema claro e em 390 px no tema escuro: logotipo novo no cabeçalho e no rodapé, favicon novo, sem transbordo lateral e nenhuma requisição a terceiros.
- A primeira carga depois do deploy teve uma resposta 503. Não se repetiu nas 17 cargas seguintes.

Limitações:

- Não validado: teste com pessoas, favicon no Safari e aparelho real.
- O site segue sem ícone em PNG para a tela inicial do celular e sem imagem de prévia de link.

## Identidade visual (ADR-0130)

Concluída em 2026-12-11, sem mudar dado, rota nem parâmetro de URL.
O site deixa a aparência de painel administrativo e assume a direção "papel e tinta" do ADR-0035.

| Frente | Entrega | Estado |
|---|---|---|
| Paleta | Papel quente no tema claro, folhas brancas, filetes quentes; faixa de tinta no rodapé dos dois temas; tema escuro sem mudança | concluída |
| Tipografia | Serifa do sistema (Charter, Sitka ou Cambria) em títulos, nome do site, nomes de pessoa e números em destaque; corpo e interface na fonte do sistema; nenhum arquivo de fonte | concluída |
| Casca | Filete de tinta no alto, cabeçalho sobre o papel e `theme-color` do papel; rodapé em faixa de tinta | concluída |
| Página inicial | Apresentação sem caixa; marca grande com os números do índice como legenda, no computador; portas de entrada como índice de livro, com pontilhado e colunas de jornal | concluída |
| Perfil | Cabeçalho sem caixa; sumário na margem, com pontilhado e contagem à direita; números de despesa e de emendas entre filetes; anos de despesa numa lista só | concluída |
| Estado das coletas | "Coletas com aviso" primeiro, em cartões; "Coletas concluídas" depois, em lista compacta | concluída |
| Acabamento | Separador de milhar em "Mais recentes"; liderança em linha corrida; selos na largura toda no celular; "R$" menor nos números em destaque; nome do site em 17 px em 320 px | concluída |

Medidas no Chromium, tema claro, com os dados de 2026-11-28 nas duas versões (detalhes no ADR-0130):

| Medida | Antes | Depois |
|---|---|---|
| Altura do estado das coletas em 1366 px | 7.241 px | 2.770 px |
| Altura do estado das coletas em 390 px | 9.636 px | 6.390 px |
| Topo do campo de busca em 1366 px | 331 px | 330 px |
| Topo do campo de busca em 390 px | 382 px | 333 px |
| Primeiro bloco do perfil de referência em 390 px | 913 px | 849 px |
| Topo da contagem na lista de SP em 1366 px | 956 px | 975 px |
| CSS (bruto / transferido) | 51,88 kB / 8,74 kB | 56,93 kB / 9,53 kB |

Verificação de 2026-12-11, na cópia de trabalho:

- Build de produção sem aviso. Testes unitários: 29 de 29.
- E2E com axe: 109 testes passaram e 1 foi pulado (o de teclado no celular emulado). O E2E não mudou.
- Com os dados reais de 2026-11-28, no Chromium: axe-core (WCAG 2.0, 2.1 e 2.2, A e AA) sem achados em 11 rotas, em 390 e 1366 px, nos dois temas.
- Em 320 px, 13 rotas sem transbordo lateral, sem erro de console e sem requisição a terceiros.
- Com cores forçadas, no Chromium: marca, pontilhado e filetes na cor de texto do sistema.
- Contraste de todos os pares de tokens conferido por script, nos dois temas (tabela no ADR-0130).

Publicação de 2026-12-11:

- CI do commit `6d615a7`: segredos e privacidade, build e testes do ETL, build do site, testes unitários e E2E com axe passaram.
- Publicado pelo workflow `dados`, com a fonte `contrib` e as demais do cache. Coleta, publicação e deploy no GitHub Pages terminaram com sucesso.
- No site publicado, no Chromium: o CSS servido é o do build conferido, com o papel, a serifa e a marca grande.
- No site publicado, no Chromium: axe-core (WCAG 2.0, 2.1 e 2.2, A e AA) sem achados em 13 rotas, em 390 e 1366 px, nos dois temas.
- No site publicado, em 320, 390 e 1366 px: sem transbordo lateral, sem erro de console e nenhuma requisição a terceiros.

Conferência de 2026-12-12 no Firefox e no WebKit, o motor do Safari, pelo Playwright:

- E2E com axe, no build local: 163 de 165 testes passaram e 1 foi pulado (o de teclado no celular emulado). O que falhou é o do primeiro Tab no WebKit: como no Safari, o Tab só para em link com a preferência do sistema ligada. Com Option+Tab, o foco chega ao link de pular, e o Enter leva ao conteúdo.
- No site publicado, nove rotas em 320, 390 e 1366 px, nos dois motores: sem transbordo lateral, sem erro de console e sem requisição a terceiros. O axe-core não achou nada, em 390 px no tema escuro e em 1366 px no claro.
- Árvore de acessibilidade da página inicial, de um perfil e do estado das coletas, no WebKit: idioma, título da página, um só título de nível 1, níveis sem salto e busca com rótulo. Ela não substitui o teste com leitor de tela.
- Os testes do repositório seguem só no Chromium.

Atualização em 2026-12-13:

- O teste do primeiro Tab usa Option+Tab no WebKit, como o Safari. Com isso, a suíte passa no Firefox, no WebKit e no iPhone 13 emulado: 164 de 165 testes, e 1 pulado (o de teclado no celular).
- `E2E_MOTORES=todos npx playwright test` acrescenta os projetos `firefox`, `webkit` e `iphone`. O CI segue só no Chromium (ADR-0028).
- axe-core em 320 px, com os dados sintéticos, no Firefox e no WebKit: sem achados nas 15 varreduras de cada tema, nos dois motores (60 testes).

Limitações:

- A serifa depende do sistema. Só a Charter foi vista na tela.
- Não validado: Sitka, Cambria, a serifa padrão de outros sistemas, leitor de tela real, aparelho real e teste com pessoas.
- Na lista de SP em 1366 px, a contagem desceu 19 px.
- O cabeçalho ganhou 4 px, do filete de tinta: 65 px em todas as larguras.

## Revisão dos municípios e quarto município (ADR-0065 e ADR-0066)

Feito, aceito e publicado em 2026-11-15.

| Frente | Entrega | Estado |
|---|---|---|
| Piloto | Em exercício passa a ser quem a câmara lista como ativo; mandato vigente de quem não está na lista sai como "Fora de exercício"; afastamento pela descrição do tipo | concluída |
| Piloto, votos | "Sim", "Não" e "Abstenção" numa grafia só; valor sem letra vira ausência; item "Não votado" fora dos votos; tipo "Sessão de Julgamento" sem palavra repetida | concluída |
| Capital | Condição do mandato vazia, sem "Titular" que a fonte não diz; vínculo com o TSE pela única eleita do mesmo partido, quando o nome de urna não é o nome parlamentar | concluída |
| Caraguatatuba | Conferida, sem mudança de código | concluída |
| Paulínia | Adaptador `paulinia`: vereadores em exercício, Mesa e comissões pelo portal da Câmara; prefeito e vice de 2024 pelo TSE; despesas da prefeitura pelo TCE-SP | concluída |
| Tela | Bloco vazio do vereador de Paulínia diz "Não coletado pelo site" onde o dado fica no sistema legislativo da câmara | concluída |
| Catálogo | `fetch fontes` não consulta fonte com status "bloqueado" | concluída |

Conferência de 2026-11-15, nos 137 perfis municipais publicados, contra as fontes:

- Piloto: 36 vereadores em exercício no site, 33 na lista de ativos da câmara. Um perfil com "Fora de exercício (3)".
- Capital: 55 em exercício, igual ao número de cadeiras. 4 sem candidatura ligada, todos eleitos em 2024. Dois com resultado "SUPLENTE" no TSE e condição "Titular" no site.
- Caraguatatuba: 15 em exercício, os 15 eleitos em 2024.
- Piloto, votos: 169 votos "Nao" ao lado de 1.860 "Não", 86 votos com marca sem letra ("[", "]" e "-1") e 33 presenças em "Sessão Sessão de Julgamento".

Conferência por amostra de 2026-11-15, registro a registro, contra as fontes:

- Piloto: 40 de 40 votos iguais, 23 de 23 presenças e datas de sessão, 20 de 20 proposições com número, ano, ementa e autoria. Duas consultas ficaram sem resposta. Combustível e material de escritório de um vereador em 2026: contagem e soma iguais.
- Capital: 80 de 80 proposições presentes na lista do vereador no serviço da câmara.
- Caraguatatuba: 6 de 6 listas de presença iguais, 9 de 9 ementas iguais, 16 de 16 comissões atuais e 8 de 8 cargos com data de início. Diárias de 2026 reproduzidas linha a linha: 45 diárias e R$ 37.150,00 na fonte e no site.
- Piloto, demais blocos: 41 de 41 comissões com início e fim iguais, 8 de 8 discursos, 6 de 6 atos normativos e a despesa da prefeitura de um mês com contagem e soma iguais.
- Capital: 11 de 11 órgãos e comissões presentes no serviço da câmara.
- Despesa da prefeitura de Caraguatatuba em dois meses: contagem e soma iguais às do TCE-SP.
- Financiamento de campanha de 2024 nos 125 perfis municipais que têm o bloco: 250 de 250 totais iguais aos dos arquivos do TSE no cache.

Verificação de 2026-11-15, na cópia de trabalho:

- Testes do ETL: 429, sem falha. Novos: em exercício e afastamento no piloto, vínculo pela eleita do mesmo partido e leitura das páginas de Paulínia.
- Site: build de produção sem aviso, 28 testes unitários e 109 de E2E com axe (1 pulado). Novos: perfil de vereador de Paulínia e a rota dele na varredura de acessibilidade.
- Ensaio local com coleta do piloto, do TCE-SP e de Paulínia, normalização e publicação: 2.388 perfis publicados, com os 19 de Paulínia validados contra o schema.
  - Piloto: 33 em exercício. Os três a mais saem como "Fora de exercício", e o perfil cassado como "Fora de exercício (Cassação)".
  - Piloto, votos: 2.023 "Não", nenhum "Nao" e nenhuma marca sem letra. Os votos sem valor caem de 1.240 para 6, com a saída dos itens não votados.
  - Capital: os 4 vereadores ganharam a candidatura de 2024. Nenhum mandato com "Titular".
  - Paulínia: 17 vereadores em exercício, os 17 ligados à candidatura eleita de 2024. 4 cargos na Mesa e 15 em comissões. Prefeito e vice de 2024, com as despesas da prefeitura.
- A primeira coleta de Paulínia baixou 4 páginas, sem falha. O cache não tem telefone nem e-mail.

Publicação de 2026-11-15:

- CI do commit `3d66088`: build, testes do ETL, testes unitários do site e E2E com axe passaram.
- Publicado pelo workflow `dados`, com todas as fontes, das 22:50 às 23:41 UTC: 2.591 perfis, 156 deles municipais.
- A coleta de Paulínia rodou no runner do GitHub Actions: 4 páginas, sem falha.
- No site: 19 perfis de Paulínia (17 vereadores em exercício, prefeito e vice), os 19 com candidaturas e financiamento de campanha, e 19 cargos na Mesa e em comissões.
- No site: piloto com 33 vereadores em exercício, três como "Fora de exercício" e um como "Fora de exercício (Cassação)"; votos sem "Nao" e sem marca sem letra; "Sessão de Julgamento" sem palavra repetida.
- No site: nenhum vereador da capital sem candidatura ligada.
- No Chromium, no Firefox e no WebKit, em 7 páginas: perfil de vereador e de prefeito de Paulínia, busca por Paulínia com 19 cartões, perfil do piloto fora de exercício, estado das coletas e fontes. Nenhum erro de console, nenhuma resposta com erro e nenhuma requisição a terceiros. O bloco de votos do vereador de Paulínia diz "Não coletado pelo site".

Limitações:

- No ensaio local, a publicação anterior era de 2026-11-11 e três perfis dela, sem relação com esta mudança, foram liberados à mão para a trava do ADR-0006 passar.
- Paulínia sem proposições, votações e presença: a Câmara publica os três no SISCAM, cujo `robots.txt` recusa o projeto. Destrava com a liberação pela Câmara ou com um pedido pela Lei de Acesso à Informação, que é do mantenedor. Revisto em 2026-11-19: o `robots.txt` segue com `User-agent: *` e `Disallow: /`, e Paulínia não tem SAPL (`sapl.paulinia.sp.leg.br` não resolve). O rascunho do pedido está em `docs/PEDIDOS_DE_ACESSO.md`.
- Paulínia sem a 14ª legislatura e sem o mandato dos eleitos para a prefeitura em 2020.
- A conferência dos registros foi por amostra, fora o financiamento de campanha de 2024, conferido em todos os perfis. A conferência completa veio depois (ADR-0067).

## Conferência completa dos dados municipais (ADR-0067)

Feita em 2026-11-15, sobre o pacote publicado no mesmo dia: 156 perfis municipais e 1.256 arquivos de detalhe.
Aceita em 2026-11-17, depois de conferidas as correções no site.

| Frente | Entrega | Estado |
|---|---|---|
| Conferência | Todos os registros dos quatro municípios comparados com as fontes, numa leitura separada da coleta | concluída |
| Financiamento de campanha | O valor soma todos os itens de cada receita e despesa; a quantidade conta cada chave uma vez; a prestação sem lançamento sai com zero | concluída |
| Piloto | As páginas de cada lista renovam juntas; o item repetido em duas páginas entra uma vez | concluída |
| Piloto | O voto de item com data anterior à sessão sai com a data da sessão | concluída |
| Capital | O projeto que virou decreto ou resolução sai com a norma; as listas anuais renovam toda semana | concluída |
| Paulínia | A nota de despesas repete a declaração da Câmara sobre cota e verba indenizatória | concluída |

Verificação em 2026-11-15:

- Iguais à fonte no piloto: 74 mandatos, 34.666 votos, 1.051 de 1.053 votações, 11.660 presenças, 408 sessões, 3.589 discursos, 1.161 cargos em comissão, 87.582 proposições, 20.561 despesas e 3.911 atos normativos.
- Iguais à fonte na capital: 55 vereadores, 161 cargos e 6.505 de 6.515 proposições. As outras 10 saíram das listas da fonte depois da captura.
- Iguais à fonte em Caraguatatuba: 32 mandatos, 28 cargos na Mesa, 16 em comissões, 1.190 presenças, 3.859 proposições e 46 diárias.
- Iguais à fonte em Paulínia: 17 vereadores e 19 cargos.
- Nos quatro: 135 de 135 meses de despesa de prefeitura, 327 de 327 candidaturas e 12 de 12 mandatos de prefeito e vice.
- Defeitos achados e corrigidos: os sete do ADR-0067.
- Financiamento: nas quatro candidaturas de prova, o total com a correção é igual ao total pago da fonte.
- Ensaio local com as correções: 2.388 perfis publicados, sem erro de schema. Capital com 366 decretos e 14 resoluções no lugar de "Em tramitação".
- ETL: 434 testes. Site: 28 testes unitários e 109 E2E.

Verificação no site em 2026-11-17, sobre o pacote publicado às 07:10 UTC, depois de três coletas com as correções:

- Piloto: nenhum registro repetido em proposições, presenças e atos normativos. São 88.165 proposições, 11.841 presenças e 3.927 atos normativos. Os 3.927 atos são os 3.911 distintos da conferência, mais os 5 decretos que faltavam e os 11 que entraram na fonte depois.
- Piloto, votos: os 35.145 votos estão em 1.442 votações. Todas caem em dia de sessão. Três dias não têm presença no site: 2024-12-12 e 2025-05-08 são reuniões extraordinárias sem presença registrada na fonte, e 2022-03-11 é a sessão do dia 10 que passou da meia-noite.
- Capital: 372 PDL com decreto e 14 PR com resolução, no lugar de "Em tramitação".
- Financiamento: nos 136 perfis municipais presentes também no ensaio local, os totais e as quantidades publicados são iguais aos do ensaio com a correção. Nenhum registro com um lançamento de valor zero.
- Paulínia: a nota de despesas do site repete a declaração da Câmara.
- Não é repetição: 937 despesas do piloto aparecem iguais no site em data, categoria e valor. Na fonte, são itens distintos, com `id` e descrição próprios. Exemplo: em 2025-11-26, um apontador e um pacote de envelopes, de R$ 1,10 cada. O site não mostra a descrição do item.

Limitações:

- Paulínia segue sem proposições, votações e presença (ADR-0066).
- As demais limitações estão no ADR-0067.

## Conferência das assembleias em SAPL e dos perfis fundidos (ADR-0068)

Feita em 2026-11-17, sobre o pacote publicado às 07:10 UTC.
Aceita em 2026-11-19. Os blocos de Janaina Paschoal na ALESP foram conferidos em 2026-11-20, pelas cópias do Internet Archive.

| Frente | Entrega | Estado |
|---|---|---|
| Votos de ALPB, ALEAM, ALERO e ALEPI | Cada voto publicado comparado com a leitura por parlamentar na API do SAPL | concluída |
| Perfil municipal com mandato federal | Mandato, votos, participação, presenças, despesas, proposições, discursos, órgãos, frentes e emendas de Roberto Alves | concluída |
| Perfil municipal com mandato estadual | Mandato de Janaina Paschoal na ALESP | concluída |
| Perfil municipal com mandato estadual | Votos em comissão, despesas e proposições na ALESP | concluída em 2026-11-20, pelas cópias do Internet Archive dos arquivos oficiais |
| Eleitos deputado federal em 2026 | Mandato com posse prevista nos sete vereadores da capital | concluída |
| Câmara | O cargo em órgão que vem no arquivo de duas legislaturas entra uma vez | concluída |
| ALESP | A proposição que o arquivo repete entra uma vez | concluída; no site desde a publicação de 2026-11-20 às 21:48 UTC |

Verificação em 2026-11-17:

- Iguais à fonte em voto, data, matéria e resultado: ALPB 4.554 votos, ALEAM 61.309, ALERO 7.740 e ALEPI 3.172. Na ALEPI, 76 votos dados depois da captura de 2026-11-15 entram na renovação semanal.
- Roberto Alves, contra os arquivos e a API da Câmara e o arquivo da CGU: 389 votos, 427 votações na participação, 146 presenças, 382 despesas, 42 proposições, 6 discursos, 262 frentes e 32 emendas iguais. Nos órgãos, um cargo da CMO aparecia duas vezes.
- Nos arquivos de órgãos da 56ª e da 57ª legislatura, 53 linhas se repetem, de 53 deputados.
- No site, em 2026-11-18, depois da execução 44209066071: o bloco de órgãos e frentes de Roberto Alves tem 298 registros, 25 deles cargos em órgãos da Câmara, sem repetição. A CMO de 2022-05-04 a 2023-02-01 aparece uma vez.
- ETL: 435 testes.

Verificação em 2026-11-20, dos blocos de Janaina Paschoal na ALESP, sobre o pacote publicado às 07:26 UTC:

- O repositório de dados abertos da ALESP seguia em HTTP 503. A conferência usou as cópias do Internet Archive dos arquivos oficiais: votações em comissão de 2025-11-01, reuniões de 2026-01-23, despesas de 2024-05-21, autores de 2024-05-31 e proposituras de 2024-06-17.
- 38 votos em comissão iguais em votação, data e voto, todos os dela a partir de 2022-01-01 no arquivo. O IdDeputado dela é 1000000339.
- 16 despesas iguais em ano, mês, categoria, valor, fornecedor e CNPJ, com o mesmo total de R$ 5.143,65. O arquivo não tem despesa dela em 2023.
- 52 proposições publicadas: 51 iguais em documento, ano, número, ementa e data, e a RCN 1620/2022 duas vezes. O `proposituras.xml` repete o documento em dois registros iguais. Na captura de 2024, 197 dos 30.603 documentos de 2022 em diante vêm repetidos, nenhum com conteúdo diferente (defeito 5 do ADR-0068).
- Correção: cada documento entra uma vez. Teste novo no `AlespTest`, que falha sem a correção. ETL: 441 testes.
- No site, na publicação de 2026-11-20 às 21:48 UTC (execução manual 44822212535): 51 proposições da ALESP no perfil dela, nenhuma repetida, além das 36 da Câmara Municipal.

Limitações:

- Eleito deputado estadual em 2026 não ganhava mandato com posse prevista (ADR-0006 e ADR-0068). Nos perfis municipais, eram quatro casos, todos em São Paulo. Resolvido para São Paulo em 2026-11-19 (ADR-0070).
- As demais limitações estão no ADR-0068.

## Parada da coleta quando a restauração do cache falha (ADR-0069)

Em 2026-11-17, a execução manual do `dados` não baixou o cache: "Egress is over the account limit".
A coleta recomeçou do zero, estourou o limite de 3 horas na ALEP e não publicou.
O passo final guardou um cache parcial, sem as fontes que não rodaram.

| Frente | Entrega | Estado |
|---|---|---|
| Workflow | Passo que para a coleta quando existe cache e nenhum foi baixado | concluída |
| Workflow | Nenhum cache guardado depois dessa parada | concluída |
| Cache | Cache parcial de 2026-11-17 apagado, para a execução seguinte partir do completo | concluída |

Limitações:

- Se o limite de tráfego da conta persistir, nenhuma execução coleta até ele ceder.

## Coleta local na entrada da sessão (ADR-0034, atualização de 2026-11-19)

Em 2026-11-19, as onze casas da coleta local estavam com dado de 2026-11-14.
O alerta de coleta tinha aberto as issues #16 a #26 em 2026-11-17.
De 2026-11-14 a 2026-11-19, o agendamento rodou pelo horário uma vez só, em 2026-11-18, e essa execução foi encerrada antes do envio.
Nos outros dias, a máquina estava desligada no horário, e o launchd não recupera o horário perdido nesse caso.

| Frente | Entrega | Estado |
|---|---|---|
| Semente | Coleta das onze casas e envio, disparados pelo launchd em 2026-11-19 | concluída |
| Agendamento | Coleta também na entrada da sessão (`RunAtLoad`) | concluída |
| Agendamento | Registro do último envio, sem coleta repetida | concluída |
| Agendamento | Máquina acordada durante a coleta (`caffeinate -is`) | concluída |
| Instalação | O clone vai para a `main` remota antes de o agente ser carregado | concluída |

Verificação em 2026-11-19:

- Regra do registro de envio ensaiada em onze casos, num repositório descartável. O envio recente pula a coleta. Envio antigo, registro corrompido, hora inválida, falta de registro e simulação coletam. A folga de seis horas foi conferida dos dois lados do limite.
- Instalação ensaiada com `launchctl` falso: plist válido, com `caffeinate -is`, `RunAtLoad`, `SEMENTE_HORA` e `SEMENTE_ESTADO`, registro inicial lido da release e clone levado de um ramo local para a `main` remota. A remoção não deixou o agente.
- Coleta de 2026-11-19, disparada pelo launchd: as onze casas renovaram, dez com status "ok". A Câmara de Caraguatatuba saiu "parcial": 7 arquivos do sistema legislativo ficaram com a cópia anterior, por tempo esgotado na conexão. A ALBA levou 55 minutos, com um HTTP 500 repetido com sucesso.
- Semente enviada às 21:29 UTC, com 22 itens (177 MB) e a impressão da chave no nome. A release guarda o pacote novo e o de 2026-11-14. O pacote de nome fixo saiu.
- Agente regravado na máquina do mantenedor: a carga rodou a versão nova do script, sob `caffeinate -is`, e não coletou, porque o envio do dia cobre o horário. Saída 0.
- Em 2026-11-20, a execução disparada pelo horário do launchd rodou a versão nova do script (`58fbc8d`): coletou as onze casas, enviou a semente (22 itens, 177 MB) e gravou o registro de envio. O agente soma duas execuções, as duas com saída 0.
- O `dados` agendado de 2026-11-20 (execução 44687859170) restaurou essa semente e publicou às 07:26 UTC. As issues #16 a #26 fecharam sozinhas no mesmo minuto ("voltou; issue fechada"). No site, as onze casas saíram com coleta de 2026-11-20: nove com status "ok", e ALEPE e Câmara de Caraguatatuba com "parcial".

Limitações:

- O fim da sessão e o desligamento ainda encerram a coleta em andamento. Ela recomeça na entrada seguinte, com o cache.
- Uma casa com falha aborta o envio das outras dez.

## Posse prevista de deputado estadual (ADR-0070)

Feita em 2026-11-19.
Aceita em 2026-11-20, depois da conferência no site.
A posse de deputado estadual vem de `contrib/mandatos.yaml`, por UF, com o texto da constituição estadual.

| Frente | Entrega | Estado |
|---|---|---|
| Regra | `deputado_estadual` em `contrib/mandatos.yaml`, com a UF obrigatória no schema | concluída |
| São Paulo | Eleitos em 2026: posse em 2027-02-01 e fim em 2031-02-01, pela Emenda Constitucional estadual nº 47/2019 | concluída |
| Depois da posse | Vale o mandato que a assembleia registra; sem ele, "sem registro de exercício" | concluída |
| Outras 23 UFs | AC, AL, AM, AP, BA, CE, ES, GO, MA, MS, MT, PA, PB, PE, PI, PR, RN, RO, SC, SE e TO com posse em 2027-02-01, RS em 2027-01-31 e RR em 2027-01-05 | concluída |
| DF | `deputado_distrital` no código e no schema; posse em 2027-01-06 pela Lei Orgânica, art. 66 | concluída |
| MG | Regimento Interno da ALMG, art. 3º, com posse em 2027-02-01 | concluída em 2026-11-20 |
| RJ | Art. 107, § 3º, pela cópia do texto compilado da ALERJ publicada pela Secretaria de Fazenda, com posse em 2027-02-01 | concluída em 2026-11-20, com limitação |

Verificação em 2026-11-19:

- Texto lido no portal de legislação da ALESP (`alesp-legislacao`): art. 9º, § 2º, e ADCT, art. 1º-A, na redação da EC 47/2019. O snapshot do Internet Archive de 2026-10-02 traz os dois trechos literais.
- No site publicado em 2026-11-19, os quatro perfis municipais sem posse prevista: Keit Lima, Marina Bragante e Thammy Miranda, da capital, e Mariana Conti, do piloto.
- ETL: 439 testes, com três novos de vínculo (posse prevista só na UF da regra, sem registro de exercício depois da posse, mandato registrado pela assembleia) e um exemplo inválido de schema.
- Ensaio local de publicação sobre os dados normalizados de 2026-11-15, que não têm a ALESP: os quatro vereadores ganham o mandato estadual de 2027-02-01 a 2031-02-01, com posse prevista, e seguem em exercício como vereadores. Entram 87 perfis novos do TSE, todos de São Paulo, e nada mais muda: de 2.388 para 2.475 perfis.
- No site, na publicação de 2026-11-20 às 07:26 UTC (execução 44687859170, com as 43 regras de mandato válidas): 2.937 perfis, eram 2.591. Os quatro vereadores têm o mandato estadual de São Paulo com posse prevista em 2027-02-01 e seguem em exercício como vereadores. Há 357 perfis novos com papel principal de deputado estadual ou distrital aguardando posse, em 24 UFs, 40 deles de São Paulo. O DF sai com posse em 2027-01-06, RR em 2027-01-05, RS em 2027-01-31 e AM em 2027-02-01.
- Amostra de 12 deputados da ALESP com candidatura em 2026: os 7 eleitos deputado estadual têm o mandato de 2027 e seguem em exercício. Os outros 5 não ganharam o mandato estadual: um foi eleito deputado federal, um senador, e três ficaram suplentes.
- Outras 17 UFs: o dispositivo de cada constituição foi achado num acervo local de legislação e conferido, literalmente, no snapshot do Internet Archive da fonte oficial. Seis snapshots foram capturados a pedido do projeto em 2026-11-19: CE, MS, PB, PI, RO e TO. As 17 citações batem com o snapshot de cada regra.
- `normalize contrib`: 36 regras de mandato válidas, com schema, allowlist e domínio. ETL: 439 testes.
- Ensaio local com as 18 UFs, sobre os mesmos dados: 652 mandatos com posse prevista, o mesmo número de eleitos do TSE em cada UF. Deputados reeleitos de ALBA, ALRS e ALEPE ganham o mandato novo e seguem em exercício. Entram 300 perfis novos do TSE, 87 deles de São Paulo: de 2.388 para 2.688 perfis.
- AP: o TSE de 2026 não marca nenhuma candidatura a deputado, estadual ou federal, como eleita. A regra do AP só tem efeito quando a totalização entrar. A falta atinge também os oito deputados federais do AP.
- Mais cinco UFs no mesmo dia: AL pela Constituição no SAPL da Assembleia, GO pelo PDF compilado da Casa Civil, MA pela edição anotada de 2025 da Assembleia, PR pela visualização compilada da Casa Civil e RR pelo texto articulado do SAPL da Assembleia, na redação da Emenda Constitucional estadual nº 91/2023. AL e PR ganharam snapshot a pedido do projeto. As cinco citações batem com o snapshot de cada regra; em GO, com o ordinal da camada de texto do PDF (1o) lido como 1º.
- RR: segundo o STF, as ADIs 6654, 6658 e 6703, citadas em nota no texto oficial, tratam da reeleição da Mesa da Assembleia, e não da data da posse.
- `normalize contrib`: 41 regras de mandato válidas. Ensaio local com as 23 UFs: 840 mandatos com posse prevista, o mesmo número de eleitos do TSE em cada UF; RR com posse em 2027-01-05 e RS em 2027-01-31. De 2.388 para 2.793 perfis, com 405 perfis novos do TSE (87 de São Paulo, número que cai com a ALESP).
- Trava do `publish` (ADR-0006): dois ensaios com o índice publicado em 2026-11-19 como publicação anterior, um com o código de antes da regra e outro com o de agora. Nenhum id publicado some só com a regra nova, e todo perfil do código anterior segue com o mesmo id ou como alias. Os ids que somem nos dois ensaios são da ALESP, da ALEGO e da ALESC, que os dados locais não têm completas.
- AM: a Constituição não fixa a data, e a regra cita o Regimento Interno da ALEAM, art. 4º ("A primeira reunião preparatória se realiza no dia primeiro de fevereiro"). O snapshot foi capturado na terceira tentativa, com o texto literal. `normalize contrib`: 42 regras válidas.
- DF: o SINJ-DF traz a Lei Orgânica compilada, com o art. 66 na redação da Emenda à Lei Orgânica nº 135, de 11/11/2026 ("reúne-se no dia 6 de janeiro do primeiro ano de cada legislatura para posse dos deputados distritais"). Snapshot capturado em 2026-11-19, com o texto literal. O cargo `deputado_distrital` entrou no código e no schema, com um teste novo de vínculo. `normalize contrib`: 43 regras válidas.
- Ensaio com o índice publicado como publicação anterior e as 25 UFs: 888 mandatos com posse prevista em 24 UFs (o AP não tem eleito no TSE), com os 24 distritais em 2027-01-06 e os 24 do AM em 2027-02-01. Nenhum id publicado some só com a regra nova. 346 perfis novos do TSE, de 2.809.
- MG, em 2026-11-20: a Constituição fixa só uma janela, de 1º a 15 de fevereiro. O Regimento Interno da ALMG traz, literalmente, o art. 3º (reuniões preparatórias para a posse "a partir do dia 1º de fevereiro") e o art. 5º (a primeira delas "no dia 1º de fevereiro, às 14 horas"), no snapshot que o Internet Archive fez em 2026-11-12. A captura a pedido falhou, porque a ALMG recusa conexão de fora do Brasil. `normalize contrib`: 44 regras válidas.
- RJ: nenhum dos 13 documentos da Constituição arquivados no Internet Archive traz o art. 107, e a base de textos da ALERJ não respondeu de 2026-11-19 a 2026-11-20. A regra cita a cópia do texto compilado da ALERJ publicada pela Secretaria de Fazenda do estado, no snapshot de 2025-05-09: art. 107, § 3º, na redação da EC 06/1994, com o texto literal. O site da Fazenda recusou a conexão do ambiente de validação. `normalize contrib`: 45 regras válidas, 27 delas de deputado estadual ou distrital, uma por UF.

Limitações:

- A regra do RJ cita a cópia da Secretaria de Fazenda. Quando a base de textos da ALERJ voltar, a regra passa a citá-la.
- Ensaio de 2026-11-20 com as 27 UFs, contra o índice publicado às 07:26 UTC como publicação anterior: 1.035 mandatos com posse prevista, o total de eleitos deputado estadual ou distrital de 2026 no TSE, com MG em 77 e RJ em 70, os dois em 2027-02-01. Nenhum id publicado some só com a regra nova.
- No site, na publicação de 2026-11-20 às 21:48 UTC (execução manual 44822212535, 2.989 perfis): 1.035 mandatos com posse prevista em 26 UFs (o AP não tem eleito no TSE), com MG em 77 e RJ em 70, os dois em 2027-02-01.
- Depois da posse, cada adaptador de assembleia precisa da legislatura nova. Até lá, os eleitos ficam sem registro de exercício.
- O adaptador da ALRS usa 2023-02-01 a 2027-01-31 para a 56ª legislatura. Pela Constituição do RS, a posse é em 31 de janeiro. As datas do adaptador não foram mudadas.
- O adaptador da CLDF terminava a 9ª legislatura em 2027-01-31. Pela Lei Orgânica, a posse seguinte é em 6 de janeiro. Desde 2026-12-03, o fim é 2026-12-31, como o portal publica (ADR-0104).

## Virada de legislatura nas assembleias (ADR-0071)

Feita em 2026-11-20, antes das posses de 2027.
Os adaptadores das assembleias fixam a legislatura de 2023 a 2027 no código.
Sem a mudança, depois da posse o site publicaria o reeleito em exercício num mandato encerrado e o estreante com um mandato de 2023 a 2027 que ele não exerceu.

| Frente | Entrega | Estado |
|---|---|---|
| Publish | Perfil de casa legislativa só fica em exercício com algum mandato da casa ainda vigente | concluída |
| Publish | Na assembleia, a trava espera a posse dos sucessores da regra de `contrib/mandatos.yaml` | concluída |
| Histórico | Quem aparece na listagem só depois do fim da legislatura coberta fica fora dela, e segue no arquivo acumulado | concluída |
| ALESC | Ficha do portal conta para a legislatura só com data de publicação dentro dela | concluída |
| Adaptadores | Legislatura nova em cada casa, com a fonte validada | pendente: depende da posse |

Verificação em 2026-11-20:

- ETL: 448 testes, sete deles novos (trava, espera da posse e corte no histórico).
- Ensaio de `publish` sobre os dados normalizados locais de 2026-11-15 e o cache bruto local, sem a ALESP, com o código anterior e com o novo: 2.861 perfis nos dois. Uma primeira rodada, sem o cache bruto, deu 3.333 perfis, porque sem as chaves do TSE nenhum perfil se funde; os números abaixo são da rodada com o cache.
- Com `ETL_AGORA=2026-11-20`, nenhum perfil muda de situação.
- Com `ETL_AGORA=2027-01-20`, só os 24 da ALERR saem de em exercício (posse em RR em 2027-01-05). Os 30 da ALEPI, cujo SAPL encerra o mandato em 2026-12-31, seguem em exercício até 2027-02-01.
- Com `ETL_AGORA=2027-02-02`, 1.501 perfis saem de em exercício: 935 de 24 assembleias e da CLDF (a ALESP não está nos dados locais), 513 da Câmara e 53 do Senado. Câmara e Senado mudam porque os dados locais são anteriores à posse: a legislatura nova delas vem da API. Com o cache bruto, parte dos reeleitos passa a "Eleito em 2026; sem registro de exercício", pelo ADR-0070.

Limitações:

- Entre a posse e a atualização de cada adaptador, os deputados estaduais aparecem fora de exercício, e os eleitos, sem registro de exercício (ADR-0070).
- CLDF e ALRS: a trava agia só em 2027-02-01, depois da posse. Resolvido pelo ADR-0073.
- Não validado: se os adaptadores em SAPL incluem a legislatura nova pelo filtro da fonte.

## Vice-presidente e vice-governador (ADR-0072)

Feito em 2026-11-20.
Oito governadores eleitos em 2022 saíram para concorrer em 2026 (ADR-0033), e quem assumiu esses governos não tinha perfil.

| Frente | Entrega | Estado |
|---|---|---|
| Modelo | Cargos `vice_presidente` e `vice_governador` no schema, nas regras de mandato, no caminho de contribuição e no site | concluída |
| Regras | Seis regras em `contrib/mandatos.yaml` (2018, 2022 e 2026), com o texto conferido literalmente nos snapshots | concluída |
| Vínculo | Chapa presidencial federal, sem UF; vice sem a regra de renúncia para concorrer; vices numa passada própria, depois dos demais eleitos | concluída |
| Regra de governador de 2018 | Texto citado trocado pela redação literal da EC 16/1997, como está no snapshot | concluída |
| Sucessão nos oito estados | Posse do vice no governo por contribuição com fonte T0 | concluída nos oito estados (ADR-0074) |

Verificação em 2026-11-20:

- ETL: 451 testes, três novos de vínculo (vice-presidente federal sem UF, vice-governador que concorre e segue no mandato, vice eleito de outro cargo que mantém o id). Site: 28 testes unitários e a checagem de tipos.
- `normalize contrib`: 51 regras de mandato válidas.
- Ensaio de `publish` sobre os dados locais e o cache bruto, com a publicação do código anterior como publicação anterior: a trava do ADR-0006 não disparou. De 2.861 para 2.913 perfis, nenhum id some, e 13 perfis passam a ter o vice como papel principal.
- Os 27 vice-governadores eleitos em 2022 e o vice-presidente saem com "Mandato vigente (eleito em 2022)". Nos oito estados sem o titular: Mailza Gomes (AC), Tadeu de Souza (AM), Ricardo Ferraço (ES), Daniel Vilela (GO), Professor Mateus (MG), Otaviano Pivetta (MT), Hana (PA) e Lucas Ribeiro (PB).
- Uma primeira versão aplicava a regra do vice antes da de deputado estadual. No ensaio, três ids já publicados sumiam sem alias (vices de 2022 eleitos deputado estadual em 2026, como Jade Romero, no CE). A passada própria dos vices corrigiu.

Limitações:

- O perfil não dizia que o vice assumiu o governo. Resolvido pelo ADR-0074.
- O vice não tem agenda, despesas nem atos próprios.

## Posse dos sucessores encerra o mandato (ADR-0073)

Feito em 2026-11-21.
Na CLDF e na ALRS, o fim da legislatura registrado pelo adaptador era posterior à posse dos sucessores. Na CLDF, mudou em 2026-12-03 (ADR-0104).

| Frente | Entrega | Estado |
|---|---|---|
| Publish | A posse dos eleitos numa eleição posterior, pela regra de `contrib/mandatos.yaml`, encerra o mandato da assembleia | concluída |

Verificação em 2026-11-21:

- ETL: 453 testes, dois novos (posse antes do fim da fonte e comparação pela eleição).
- Ensaio de `publish` sobre os dados locais e o cache bruto:
  - com `ETL_AGORA=2027-01-05`, só os 24 da ALERR saem de em exercício, pelo ADR-0071;
  - com `ETL_AGORA=2027-01-06`, saem também os 24 da CLDF;
  - com `ETL_AGORA=2027-01-31`, saem também os 55 da ALRS.

## Grafia única da situação (2026-11-21)

As casas escreviam o mesmo estado de três formas: "Exercício" (Câmara, ALESP, SAPL do piloto), "em exercício" (ALBA, ALEP, ALMG) e "Em exercício".
Na ALMG, a situação de quem saiu vinha em minúscula ("mandato encerrado", "renúncia").

| Frente | Entrega | Estado |
|---|---|---|
| Publish | Situação do perfil com grafia única no índice, no perfil e nos dumps | concluída |

Verificação em 2026-11-21:

- ETL: 454 testes, um novo.
- Ensaio de `publish` sobre os dados locais e o cache bruto: 1.652 perfis em exercício, todos com "Em exercício". Antes eram 874, 719 e 194 nas três grafias, na publicação de produção.

Limitação: a situação de cada mandato, no bloco de mandatos, segue com a grafia da fonte.

## Sucessão nos governos estaduais (ADR-0074)

Feito em 2026-11-21.

| Frente | Entrega | Estado |
|---|---|---|
| Contribuições | Posse do vice no governo e fim do mandato de vice em AC, ES, GO, MG, MT, PA e PB; data da saída do titular nos sete | concluída |
| Allowlist | `almt-noticias`, `pb-auniao-noticias`, `ac-agencia-noticias` e `es-governo-noticias` | concluída |
| Publish | Mandato de contribuição vigente de outro cargo vira o papel principal; a contribuição substitui o mandato da regra do mesmo período | concluída |
| AM | Saída do governador e do vice em 2026-04-04, pelo expediente do Diário Oficial do Estado (com snapshot); o dia vem do diário da Aleam, sem snapshot | concluída |
| AM, governo em exercício | Roberto Cidade, presidente da Assembleia, como governador desde 2026-04-05 (ADR-0086); 27 governos com governador em exercício | concluída |
| MT | Data da saída do titular: a posse do sucessor, 2026-03-31, pela ALMT; o IOMAT (sem snapshot) diz efeito em 2026-04-01 | concluída |
| SP, sucessão de 2022 | João Doria até 2022-04-01 e Rodrigo Garcia de 2022-04-01 a 2023-01-01, pela notícia da Alesp (ADR-0097) | concluída |
| RS, sucessão de 2022 | Eduardo Leite até 2022-03-31 e Ranolfo Vieira Júnior de 2022-03-31 a 2023-01-01, pela notícia da Assembleia (ADR-0097) | concluída |
| DF, sucessão de 2026 | Ibaneis Rocha até 2026-03-30 e Celina Leão de 2026-03-30 em diante, pela notícia da Câmara Legislativa (ADR-0098) | concluída |
| RJ, sucessão de 2026 | Cláudio Castro até 2026-03-23, pela notícia do STF; Thiago Pampolha até 2025-05-21, pela notícia da Alerj. O interino não tem perfil (ADR-0103) | concluída |
| RJ, sucessão de 2021 | Wilson Witzel até 2021-05-01 e Cláudio Castro de 2021-05-01 em diante, pela notícia da Alerj (ADR-0103) | concluída |
| RR, sucessão de 2026 | Antonio Denarium até 2026-03-27, Edilson Damião de 2026-03-27 a 2026-04-30 e Soldado Sampaio, interino, desde 2026-04-30, pelas notícias da Assembleia (ADR-0103) | concluída |
| AL, vice | Ronaldo Lessa até 2026-10-09, pelo ofício à Assembleia (ADR-0103) | concluída |
| PI, sucessão de 2022 | Wellington Dias até 2022-03-31 e Regina Sousa de 2022-03-31 a 2023-01-01, pelas notícias da Assembleia (ADR-0194) | concluída; ainda não publicada no site |

Verificação em 2026-11-21:

- ETL: 458 testes, quatro novos de contribuição (sucessão, troca do mandato da regra, sucessão encerrada e papel principal).
- `normalize contrib`: 24 registros manuais e 51 regras de mandato válidos. Cada trecho citado foi conferido no snapshot.
- Ensaio de `publish` sobre os dados locais e o cache bruto, com o índice de produção como publicação anterior (sem as casas ausentes dos dados locais): a trava do ADR-0006 não disparou.
  - Com `ETL_AGORA=2026-11-21`, os sete vices saem como governador em exercício, e 26 governos têm governador em exercício. No AM, governador e vice saem fora de exercício desde 2026-04-04; 19 vices seguem em exercício.
  - Com `ETL_AGORA=2027-01-07`, Mailza Gomes, Daniel Vilela, Otaviano Pivetta e Lucas Ribeiro saem com o mandato vigente da eleição de 2026. Ricardo Ferraço, Mateus Simões e Hana Ghassan saem com o mandato encerrado em 2027-01-06.
- Uma primeira versão tirava de exercício, em 2027, o vice eleito governador em 2026: a correção da sucessão mudava o papel principal do mesmo cargo. O ensaio em 2027-01-07 achou o erro.

Verificação em 2026-11-28 (ADR-0097, sucessão de 2022):

- Os atos de São Paulo de 2022 saíam todos no perfil de João Doria, e a despesa gaúcha de 2022, toda no de Eduardo Leite.
- Decretos de São Paulo conferidos no repositório de legislação da Alesp: os de 2022-03-31 trazem a assinatura de João Doria, e os de 2022-04-01, a de Rodrigo Garcia.
- `normalize contrib`: 31 registros manuais e 51 regras de mandato válidos. As 62 URLs de `contrib` responderam. Cada trecho citado foi conferido no snapshot e na página atual.
- Ensaio de `publish`: 3.004 perfis, sem rejeição nova. João Doria sai com 236 atos, até 2022-03-31; Rodrigo Garcia, com 904, de 2022-04-01 a 2022-12-30.
- No mesmo ensaio, Eduardo Leite segue com o mandato vigente e 43 meses de despesa; Ranolfo Vieira Júnior sai com 9 meses, de março a dezembro de 2022.
- Não levantado: os outros estados com troca de governador em 2022. Nenhum tem bloco do Executivo de 2022 no site.

Verificação em 2026-11-28 (ADR-0098, sucessão de 2026 no Distrito Federal):

- O site mostrava Ibaneis Rocha como governador em exercício, e Celina Leão, como vice. Ele renunciou em 2026-03-28, e ela tomou posse em 2026-03-30.
- O ADR-0033 não pegou o caso: o arquivo de candidaturas de 2026 do TSE não traz candidatura de Ibaneis Rocha.
- Decretos conferidos no SINJ-DF: o nº 48.441, de 2026-03-27, traz a assinatura de Ibaneis Rocha; o nº 48.442, de 2026-03-30, a de Celina Leão.
- `normalize contrib`: 34 registros manuais e 51 regras de mandato válidos. As 68 URLs de `contrib` responderam. O trecho citado foi conferido no snapshot e na página atual.
- Ensaio de `publish`: Celina Leão sai como governadora em exercício, e Ibaneis Rocha, fora de exercício. Seguem 27 governos com governador em exercício.
- De 2023-01-09 a 2023-03-15, 205 dos 206 decretos trazem a assinatura de Celina Leão, a maioria como "Governadora em exercício". O site não registra substituição temporária: saem no perfil do titular.
- Outros nove governadores em exercício no site também não tinham candidatura em 2026 no arquivo do TSE (AL, MA, PR, RJ, RN, RO, RR, RS e TO). Conferidos em 2026-12-03 (ADR-0103).

Verificação em 2026-12-03 (ADR-0103, sucessão no Rio de Janeiro, em Roraima e em Alagoas):

- O site mostrava Cláudio Castro e Antonio Denarium como governadores em exercício, e Thiago Pampolha, Edilson Damião e Ronaldo Lessa, como vice-governadores em exercício. Os cinco deixaram o cargo.
- Seguem no cargo, em fonte oficial, os governadores de AL, MA, PR, RN, RO, RS e TO, e os vice-governadores de PR, RN e RS.
- `normalize contrib`: 44 registros manuais e 51 regras de mandato válidos. As 88 URLs de `contrib` responderam. Cada trecho citado foi conferido no snapshot e na página atual.
- ETL: 529 testes, um novo de contribuição. Ele falha sem a correção.
- Ensaio de `publish` sobre os dados locais, com o índice de produção como publicação anterior. A trava do ADR-0006 parou em 20 perfis que os dados locais, mais antigos, não têm (19 da ALESC e um da ALAP). O ensaio seguiu com a remoção deles permitida.
  - Com `ETL_AGORA=2026-12-03`, 26 governos têm governador em exercício, e o Rio de Janeiro não tem. São 15 os vices em exercício. Soldado Sampaio sai como governador interino.
  - Com `ETL_AGORA=2027-01-07`, os 27 governos têm governador e vice em exercício. Soldado Sampaio sai com o mandato encerrado em 2027-01-06.
- O teste novo reproduz o caso de Edilson Damião. Sem a correção, quem deixou de ser vice e já deixou o governo sai com "vice-governador" como cargo principal.
- Não conferido em fonte oficial recente: os vice-governadores de MA, RO e TO, e os de AP, BA, CE, MS, PE, PI, SC, SE e SP.
- No site, na publicação de 2026-12-03 às 02:53 UTC (execução 47022150428, 3.041 perfis): 26 governos com governador em exercício, só o Rio de Janeiro sem; 15 vices; Soldado Sampaio como governador interino de Roraima; e os governadores de AL, MA, PR, RN, RO, RS e TO no cargo.

Verificação em 2026-12-31 (ADR-0194, sucessão de 2022 no Piauí):

- O site mostrava Wellington Dias como governador até 2022-04-02, o prazo da Constituição. Daí ao fim de 2022, não tinha governador do Piauí.
- A Assembleia Legislativa do Piauí publicou a renúncia e a posse em duas notícias de 2022-03-31, com snapshot de 2025-09-13. Cada trecho citado foi conferido no snapshot e na página atual.
- Decretos conferidos no LEGIBUS: os nº 20.814 e nº 20.816, de 2022-03-29, trazem a assinatura de Wellington Dias; o nº 20.854, de 2022-03-31, e o nº 20.856, de 2022-04-01, a de Regina Sousa.
- `normalize contrib`: 47 registros manuais e 51 regras de mandato válidos. O registro com CPF no trecho citado e o registro com o endereço fora do domínio da fonte são recusados.
- As quatro URLs novas responderam 200 ao pedido que o `fetch contrib` faz.
- Ensaio de `publish` sobre os dados locais de 2026-12-14, antes e depois da mudança: 3.062 perfis nos dois, com os mesmos 1.021 registros tirados pela guarda de CPF, telefone e e-mail. Nenhum é dos perfis do governo do Piauí.
  - Wellington Dias sai com o mandato de governador até 2022-03-31 e com a renúncia na situação.
  - Regina Sousa sai com governador como cargo principal, com o mandato encerrado em 2023-01-01, e com o mandato de vice encerrado em 2022-03-31.
  - Entre os dois ensaios, só mudam os dois perfis, as linhas deles no índice e nos CSVs, a lista de fontes e os arquivos de `_meta`.
- A tela dos dois perfis foi conferida com os dados do ensaio, em desktop e celular.
- Não levantado: se o Diário Oficial de 2022-03-31 publica a posse. A sucessão de 2022 no Tocantins.
- Não validado: o `fetch contrib` inteiro, pelo ETL, e a publicação no site.

## Executivo de Minas Gerais (ADR-0075)

Feito em 2026-11-21. Primeiro governo estadual depois de São Paulo.

| Frente | Entrega | Estado |
|---|---|---|
| Levantamento | Fontes de agenda, decretos e despesa testadas em MG, RJ, BA, PR, RS, PE, CE, GO, SC e ES | concluída |
| Adaptador | `executivomg`: agenda do governador (Agência Minas) e decretos numerados (ALMG) | concluída |
| Vínculo | Dados do governo estadual por UF, ligados depois das contribuições de sucessão | concluída |
| Despesa de MG | Agregar o empenho por mês, sem o credor | descartada: a fonte não informa o mês do pagamento (ADR-0075) |
| Goiás | `executivogo`: decretos numerados e despesa mensal por órgão (ADR-0076) | concluída |
| Espírito Santo | `executivoes`: agenda do governador no calendário público do governo (ADR-0077) | concluída |
| Rio Grande do Sul | `executivors`: despesa paga por mês e órgão, somada na coleta (ADR-0082) | concluída |
| Bahia | `executivoba`: despesa paga por mês e órgão, somada na coleta (ADR-0083) | concluída; `dados.ba.gov.br` deixou de completar conexão do runner desde 2026-12-04 (issue #37), e a fonte passou à semente da coleta local em 2026-12-20 (ADR-0034) |
| Despesa do ES | Despesa do Executivo capixaba | não feito: o CKAN publica a despesa por lançamento, com favorecido, em arquivos de até 1,5 GB por ano, sem agregado mensal; a busca filtrada do datastore não soma |
| Pernambuco | `executivope`: decretos do Executivo pela legislação da Alepe (ADR-0089): 9.576 decretos | adaptador concluído; a Alepe recusa o runner, e a fonte passou à semente da coleta local em 2026-11-23 (ADR-0091); no site desde 2026-11-24 |
| Decretos da BA | Legisla Bahia, com exceção de TLS só no passo da BA, autorizada pelo mantenedor em 2026-11-21 (ADR-0090): 4.012 decretos | concluída; em 2026-12-21, a coleta passou a seguir o paginador da fonte, e entram 955 decretos que faltavam (ADR-0141) |
| Santa Catarina | `executivosc`: decretos do Executivo pela pesquisa da legislação da ALESC (ADR-0093): 1.999 decretos | concluída; no site desde 2026-11-24 |
| Despesa de SC | `executivosc`: valor pago por mês e órgão, somado na coleta, de 2022-01 em diante (ADR-0137) | concluída no CI: 1.715.099 lançamentos somados em Jorginho Mello e 635.245 em Comandante Moisés na publicação de 2026-12-14; em 2026-12-20, coleta sem falha no runner (0 min, 1.079 agregados) |
| Mato Grosso do Sul | `executivoms`: decretos do Executivo pela base de legislação do Governo do Estado (ADR-0095): 1.512 decretos | concluída; a base responde ao runner desde 2026-11-29 |
| Distrito Federal | `executivodf`: decretos do Governador pelo SINJ-DF (ADR-0099): 6.906 decretos | concluída; ficou fora do site de 2026-11-29 a 2026-12-02, com o certificado errado no SINJ-DF |
| Acre | `executivoac`: decretos normativos pelo LEGIS (ADR-0101): 721 decretos, base parcial | concluída; o LEGIS responde ao runner desde 2026-11-29 |
| Amazonas e Mato Grosso | Decretos do Executivo | não feito: o Legisla.AM tem 38 decretos de 2022 a 2026; a base da ALMT não tem decreto do Executivo, e a do governo de MT pede o desafio do Cloudflare (ADR-0101) |
| Paraná | `executivopr`: decretos do Executivo pelo Sistema Estadual de Legislação, sem os de pessoal (ADR-0108): 5.522 decretos | concluída; coletada no runner em 2026-12-03 |
| Sergipe | `executivose`: decretos numerados pelo LegisOn, sem os de pessoal (ADR-0109): 1.401 decretos | concluída; chega pela semente da coleta local |
| Rio Grande do Norte | `executivorn`: decretos normativos pelo acervo do Gabinete Civil (ADR-0110): 4.744 decretos | concluída; chega pela semente da coleta local |
| Pará | Decretos do Executivo | não feito: o SISLEIS do Pará termina no Decreto nº 2.323, de 2022-05-02 (ADR-0110); o Banco de Leis da Alepa lista os decretos de 2026 sem a data de cada um (levantamento de 2026-12-10) |
| Rondônia | `executivoro`: decretos numerados pelo Consulegis, da Casa Civil, sem os de pessoal (ADR-0125): 3.302 decretos | concluída; o CI coletou o portal em 2026-12-10, com 5 arquivos, e o site publicou os 3.302 decretos; desde 2026-12-11, chega pela semente da coleta local |
| Tocantins | `executivoto`: decretos numerados pelo Acervo Digital de Decretos, da Casa Civil, de 2023 em diante (ADR-0126): 670 decretos | `ok`: chega pela semente da coleta local; em 2026-12-11, a semente baixou 4 arquivos, o CI pulou a coleta própria, e o site publicou os 670 decretos, sem o bloco desatualizado |
| Piauí | `executivopi`: decretos numerados pelo LEGIBUS, da Procuradoria-Geral do Estado, de 2022 em diante, sem os de pessoal (ADR-0127 e ADR-0194): 2.422 decretos | concluída de 2023 em diante: o CI coletou o portal em 2026-12-10, com a página e 11 pesquisas, e o site publicou os 1.940 decretos; os 482 de 2022 foram coletados fora do CI em 2026-12-31 e ainda não passaram pela coleta do CI |
| Tocantins, decretos de 2022 | Dependem de o site ter a sucessão de 2022 no governo, com fonte de primeira parte, como em São Paulo e no Rio Grande do Sul (ADR-0097) e no Piauí (ADR-0194). A sucessão do Tocantins não foi levantada | pendente |
| Alagoas | Decretos do Executivo | não feito: o sistema de legislação que o portal do Gabinete Civil abre responde 403, de um firewall de aplicação, e o projeto não contorna recusa (ADR-0113); o `robots.txt` do portal tem `Disallow: /` (levantamento de 2026-12-10) |
| Roraima | Decretos do Executivo | não feito: a legislação do portal da transparência é uma lista de trechos do Diário Oficial, montada à mão, com poucos decretos numerados e com nome de servidor na descrição (levantamento de 2026-12-10) |
| Amapá, Ceará, Maranhão, Paraíba e Rio de Janeiro | Decretos do Executivo | não feito: não foi achada lista de decretos com número, data e ementa; os decretos saem no Diário Oficial, em PDF (levantamento de 2026-12-10, não exaustivo) |

Verificação em 2026-11-21:

- ETL: 461 testes, três novos do adaptador. Site: 28 testes unitários e a checagem de tipos.
- Coleta real: 72 arquivos, 3.530 compromissos e 977 decretos de 2022 a 2026.
- Ensaio de `publish`: Romeu Zema com 3.058 compromissos e 852 decretos até 2026-03-21; Mateus Simões com 472 e 125 desde 2026-03-22.
- Goiás, na mesma data: coleta real de 26 arquivos, 982 decretos e 3.737 somas de mês e órgão, de 2022-01 a 2026-09. No ensaio, Ronaldo Caiado sai com 869 decretos e 51 meses de despesa; Daniel Vilela, com 113 decretos e 7 meses. ETL com 464 testes, três novos do adaptador de Goiás.
- Site: a nota do bloco do governo estadual passa a ser por UF, e a contagem da despesa de Goiás sai como lançamentos.
- Espírito Santo, na mesma data: coleta real do calendário, 2.624 compromissos de 2022 a 2026. No ensaio, Renato Casagrande sai com 2.203 e Ricardo Ferraço com 421. ETL com 466 testes, dois novos do adaptador.
- RS e BA, na mesma data: 51 meses de despesa do Executivo gaúcho (2022-01 a 2026-07, sem 2022-04, 2023-02, 2023-06 e 2023-08) e 59 meses do baiano (2022-01 a 2026-11). No ensaio, Eduardo Leite sai com 51 meses e Jerônimo Rodrigues com 47. ETL com 481 testes.

Verificação em 2026-11-23 (ADR-0093, Santa Catarina):

- Filtros da pesquisa validados: tipo pela descrição, ano, ordem por data, 50 por página. Com o código do tipo, a pesquisa volta vazia.
- Coleta real pelo ETL: 42 páginas em 18 s, 1.999 decretos de 2022 a 2026. Em cada ano, os decretos lidos são o total que a fonte informa. Uma coleta feita fora do ETL, com as mesmas consultas, deu os mesmos 1.999 identificadores.
- Ensaio de `publish`: 2.913 perfis, sem rejeição de Santa Catarina. Carlos Moisés sai com 531 decretos, de 2022; Jorginho Mello, com 1.468, de 2023 em diante.
- ETL com 505 testes, três novos do adaptador. Site com 28 testes unitários.
- Limitações: a base não traz todos os decretos numerados, e tem registro com erro (ADR-0093). Não validado: a resposta do portal ao runner.

Conferência no CI e no site em 2026-11-28:

- Santa Catarina: o portal responde ao runner. A execução de 2026-11-24 (45340580541) baixou as 42 páginas em 18 s. As quatro seguintes levaram de 8 s a 9 s, sem falha.
- Pernambuco: os decretos chegam pela semente desde a execução de 2026-11-24.
- No site, na publicação de 2026-11-28: oito governos com algum bloco do Executivo (BA, ES, GO, MG, PE, RS, SC e SP) e dezenove sem nenhum.
- Decretos no site: Carlos Moisés 531 e Jorginho Mello 1.481 (SC); Paulo Câmara 2.249 e Raquel Lyra 7.353 (PE); Jerônimo Rodrigues 2.429 (BA).

Verificação em 2026-11-28 (ADR-0095, Mato Grosso do Sul):

- Visões da base lidas em XML, uma consulta por ano e por série. Coleta real pelo ETL: 12 consultas em 4 s.
- 1.512 decretos de 2022 a 2026: 967 numerados, de 15.849 a 16.814, sem lacuna, e 545 decretos "E", de 1 ao total de cada ano.
- Um decreto "E" de 2026 aparece nas duas visões. Fica uma vez.
- Ensaio de `publish`: 3.004 perfis, sem rejeição de Mato Grosso do Sul. Eduardo Riedel sai com 1.105 decretos, de 2023 em diante; Reinaldo Azambuja, com os 407 de 2022.
- ETL com 520 testes, quatro novos do adaptador. Site com 28 testes unitários e a checagem de tipos.
- Não validado: a resposta da base ao runner. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
- Conferido em 2026-12-01: a base responde ao runner. De 2026-11-29 a 2026-12-01, `fetch executivoms` baixou 4 arquivos por dia, sem falha.

Verificação em 2026-11-28 (ADR-0099, Distrito Federal):

- Pesquisa de normas do SINJ-DF lida em JSON, 500 por página. Coleta real pelo ETL: 16 consultas em 13 s.
- 6.906 decretos do Gabinete do Governador de 2022 a 2026, sem número repetido e todos com ementa. Ficam de fora seis decretos do Gabinete de Intervenção Federal, de janeiro de 2023.
- Ensaio de `publish`: 3.021 perfis, sem rejeição do Distrito Federal. Ibaneis Rocha sai com 5.532 decretos, até 2026-03-27; Celina Leão, com 1.374, de 2026-03-30 em diante.
- Assinaturas conferidas nas páginas do SINJ-DF: os 206 decretos de 2023-01-09 a 2023-03-15, um a um, e os dos dias da troca de 2026.
- ETL com dois testes novos do adaptador.
- Não validado: a resposta do SINJ-DF ao runner. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
- Em 2026-11-29, o SINJ-DF passou a servir o certificado do TCDF (`*.tc.df.gov.br`), no runner e na rede do mantenedor. A coleta falha na verificação do certificado, e os decretos esperam a correção do órgão.
- Em 2026-12-01, depois da execução agendada, o SINJ-DF voltou a servir o próprio certificado. As execuções de 2026-11-29 a 2026-12-01 publicaram sem os decretos do DF, com `_meta/executivodf.json` em status `parcial`. Da rede do mantenedor, `fetch executivodf` baixou 4 arquivos, sem falha. Não validado: a coleta no runner, na execução agendada seguinte.
- Em 2026-12-02, a execução agendada (46826069375) coletou o SINJ-DF no runner: 16 arquivos, sem falha, e 6.912 decretos normalizados. O `publish` gravou 3.041 perfis. O passo de alerta de fonte sem coleta válida falhou, por tempo esgotado na API do GitHub, e o deploy no Pages não rodou. Os decretos do DF chegam ao site na próxima execução com deploy.
- Correção no mesmo dia: o alerta tenta a leitura da API do GitHub três vezes, com pausa de 15 s e 30 s, e o passo roda com `continue-on-error`. Uma falha do alerta não segura mais o site nem o deploy. A criação de issue não se repete, para não abrir duas. Ensaio local com um `gh` que falha: duas falhas e a resposta, saída 0; três falhas, saída 1.
- Na execução disparada em 2026-12-02 (46891215332), já com a correção do alerta, o deploy rodou. No site, `_meta/executivodf.json` sai com status `ok`, e os decretos do DF voltam: Ibaneis Rocha com 5.532 e Celina Leão com 1.382. O passo de alerta conferiu 50 fontes, sem falha.

Verificação em 2026-11-28 (ADR-0101, Acre, Amazonas e Mato Grosso):

- Acre: a página de decretos do LEGIS traz a tabela inteira numa consulta. Coleta real pelo ETL: 1 consulta em 1,5 s, 721 decretos de 2022 a 2026.
- A base é parcial, como o portal avisa: da série principal, 71% dos números de 2022 a 2026.
- Amazonas: a categoria "Decretos Numerados" do Legisla.AM tem 38 decretos de 2022 a 2026, numa numeração que vai de 45.550 a 54.565.
- Mato Grosso: os oito tipos de norma da busca da ALMT não incluem decreto do Executivo.
- Ensaio de `publish`: 3.021 perfis, sem rejeição nova. Gladson Cameli sai com 655 decretos, até 2026-04-01; Mailza Gomes, com 66, de 2026-04-02 em diante.
- ETL com 529 testes. Site com 29 testes unitários e a checagem de tipos.
- ETL com dois testes novos do adaptador do Acre.
- Não validado: a resposta do LEGIS ao runner. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
- Conferido em 2026-12-01: o LEGIS responde ao runner. De 2026-11-29 a 2026-12-01, `fetch executivoac` baixou o arquivo do dia, sem falha.

Verificação em 2026-12-03 (ADR-0108 a ADR-0110, Paraná, Sergipe e Rio Grande do Norte):

- Paraná: listas lidas em HTML, por ano fechado e por mês do ano aberto. São 18.899 linhas de 2022 a 2026, das quais 5.522 são de decreto geral. O corte dos decretos de pessoal é na coleta, e o cache ocupa 0,3 MB.
- Paraná: a primeira versão do adaptador pedia um mês por vez, sem pausa, e o portal bloqueou a rede na 20ª consulta. O adaptador passou a pedir uma lista a cada 15 s. No ritmo novo, a coleta completa fez as 16 consultas em 4 min, sem bloqueio.
- Sergipe: coleta real pelo ETL, 35 consultas. São 1.616 decretos numerados no portal e 1.401 sem os de pessoal.
- Rio Grande do Norte: coleta real pelo ETL, 101 consultas. São 4.850 documentos no acervo e 4.744 decretos.
- Assinaturas conferidas nos arquivos: cinco decretos de Sergipe e oito do Rio Grande do Norte, de 2022 a 2026, com o governador do período. O Decreto nº 29.030 de Sergipe, cadastrado em 2023, é de 2013.
- Ensaio de `publish`: 3.021 perfis, sem rejeição dos três governos. Ratinho Junior sai com 5.522 decretos; Belivaldo Chagas, com os 216 de 2022, e Fábio Mitidieri, com 1.185; Fátima Bezerra, com 4.744.
- ETL com seis testes novos dos adaptadores.
- As fontes de Sergipe e do Rio Grande do Norte não conectam de fora do país e vêm da semente (ADR-0034).

Conferência no site em 2026-12-03, na publicação das 08:16 UTC (execução 47051558046, 3.041 perfis):

- O portal do Paraná respondeu ao runner: 16 consultas em 4 min, sem falha.
- Sergipe e Rio Grande do Norte vieram da semente enviada às 06:24 UTC, e os passos deles no CI foram pulados.
- Ratinho Junior sai com 5.522 decretos; Belivaldo Chagas, com 216, e Fábio Mitidieri, com 1.185; Fátima Bezerra, com 4.744. Nenhum bloco sai como desatualizado.
- "Estado das coletas" mostra as três fontes como "Coleta concluída". São 53 fontes, quatro delas incompletas: ALERJ, ALRN, Caraguatatuba e a ALESP, no meio da primeira carga da presença.

Verificação em 2026-12-10 (ADR-0125, Rondônia):

- A sondagem de 2026-11-28 pediu o endereço da pasta do Consulegis, que responde "Request Rejected" a qualquer cliente. As páginas do sistema respondem 200, a três identificações de cliente.
- Listas de 2022 a 2026 baixadas fora do ETL, com as consultas do adaptador: cinco páginas, 5.516 registros. O total que cada página anuncia confere com a lista.
- Ensaio da coleta: o ETL leu as cinco páginas de um servidor local, com a resposta compactada, e o cache ficou com 0,4 MB. Na segunda coleta, pediu só a lista de 2026. Com a data de 2027-01-05, pediu as de 2026 e 2027 e aceitou a lista vazia de 2027.
- São 3.302 decretos sem os de pessoal: 593, 543, 689, 781 e 696 por ano. Ficam de fora 2.200 de pessoal, 11 repetidos e 3 registros de teste.
- Ensaio da recusa: com o servidor local respondendo "Request Rejected" a tudo, a coleta para no terceiro pedido, a fonte fica `parcial`, o processo sai com 0 e o cache anterior fica. Com o servidor sem responder, o mesmo, depois de 10 min.
- Ensaio de `publish` sobre os dados locais de 2026-11-28: 3.021 perfis, sem rejeição do governo de Rondônia. Marcos Rocha sai com os 3.302 decretos, e o bloco não sai como desatualizado.
- ETL com 607 testes, quatro novos do adaptador. As 13 mutações feitas nas regras do adaptador falham nos testes. Site com 29 testes unitários e a checagem de tipos.
- Não validado: a coleta pelo ETL contra o portal, a coleta local agendada e a publicação no site. `fetch fontes` não foi rodado. Na execução do CI disparada à mão em 2026-12-10, ainda sem a fonte na semente, o ETL baixou 5 arquivos, e o site publicou os 3.302 decretos.
- Conferido em 2026-12-11: a coleta agendada do CI restaurou a fonte da semente e pulou a coleta própria. A fonte saiu `ok`, com os 3.302 decretos.

Verificação em 2026-12-10 (ADR-0126, Tocantins):

- A página de legislação da Casa Civil leva ao Acervo Digital de Decretos. O ADR-0110 só tinha olhado a busca da Assembleia.
- Listas de 2022 a 2026 baixadas fora do ETL, com as pesquisas do adaptador, numa sessão só: 821 registros. O total que cada página anuncia confere com a lista.
- A série começa em 2023. Dos 149 decretos de 2022, 48 sairiam no perfil do governador eleito em 2018: os 35 primeiros trazem a assinatura do vice-governador, no exercício do cargo, e os três lidos depois deles, a dele como governador. Os outros 101 não sairiam em perfil nenhum.
- Ensaio da coleta: o ETL abriu a página de um servidor local e fez as quatro pesquisas na mesma sessão, cada uma com o estado da resposta anterior. O cache ficou com 34 kB. Na segunda coleta, abriu a página e pesquisou só 2026. Com a data de 2027-01-05, pesquisou 2026 e 2027 e aceitou a lista vazia de 2027.
- São 670 decretos: 146, 159, 183 e 182 por ano. Ficam de fora o registro que repete o Decreto nº 6.829 com o número 6.229 e o decreto sobre um oficial reformado.
- Ensaio da recusa: com a página de erro do acervo no lugar da lista, a coleta faz uma abertura e uma pesquisa, a fonte fica `parcial`, o processo sai com 0 e o cache anterior fica. Com a conexão recusada, o mesmo, sem pesquisa. Com o servidor sem responder, o mesmo, depois de 10 min.
- As 41 páginas dos decretos de 2025-09-11 a 2025-12-03 foram lidas: 34 trazem a assinatura do vice-governador, no exercício do cargo. A nota do bloco diz isso.
- Ensaio de `publish` sobre os dados locais de 2026-11-28: 3.021 perfis, com as mesmas 205 rejeições de antes, nenhuma do governo do Tocantins. Wanderlei Barbosa sai com os 670 decretos, e o bloco não sai como desatualizado. Mauro Carlesse sai sem decreto.
- ETL com 615 testes, oito novos do adaptador. As 18 mutações feitas nas regras do adaptador falham nos testes. Site com 29 testes unitários e a checagem de tipos.
- Não validado: a coleta pelo ETL contra o portal, a coleta local agendada e a publicação no site. `fetch fontes` não foi rodado. Na execução do CI disparada à mão em 2026-12-10, ainda sem a fonte na semente, a página do formulário respondeu 404, e a fonte saiu `parcial`, sem decreto.
- Conferido em 2026-12-11: a coleta local agendada baixou 4 arquivos e enviou a semente às 05:02 UTC. A coleta agendada do CI restaurou a fonte da semente e pulou a coleta própria. A fonte saiu `ok`, e o site publicou os 670 decretos, sem o bloco desatualizado.

Verificação em 2026-12-10 (ADR-0127, Piauí):

- A Procuradoria-Geral do Estado publica o LEGIBUS, com a pasta dos decretos do Diário Oficial. A sondagem de 2026-11-28 só tinha olhado o SAPL da Assembleia.
- Listas de 2022 a 2026 baixadas fora do ETL, com as pesquisas do adaptador: 16 páginas, 3.830 registros. O total que cada pesquisa anuncia confere com a lista.
- A pesquisa leva o token da página. Sem ele, a consulta responde 200, com um aviso. Oito sondas do Globalping, nos EUA, na Alemanha e no Brasil, receberam a página e a resposta da consulta, com o token lido no Brasil.
- A série começa em 2023. Dos 1.267 registros de 2022, 482 entrariam pela ementa: 94 sairiam no perfil do governador eleito em 2018, até a data do prazo, e 388 não sairiam em perfil nenhum.
- Ensaio da coleta: o ETL abriu a página de um servidor local, leu o token e fez as 11 pesquisas. O cache ficou com 0,3 MB, sem o token e sem as linhas dos decretos de pessoal. No dia seguinte, abriu a página e pesquisou só 2026. Com a data de 2027-01-05, pesquisou 2026 e 2027 e aceitou a lista vazia de 2027. Com a de 2027-04-02, só 2027.
- São 1.940 decretos: 570, 556, 459 e 355 por ano. Uma leitura independente das mesmas páginas deu os mesmos 1.940, com os mesmos campos.
- Ficam de fora 613 registros pela ementa, 3 com o nome fora do formato, 4 repetidos e 3 fora da ordem da série.
- Uma triagem das sequências de palavras com maiúscula nas ementas que entram só achou nome de lugar, de órgão, de empresa com benefício fiscal e de homenageado em luto oficial. Nenhum é de servidor.
- Ensaio da recusa: com o aviso no lugar da lista, a coleta faz uma abertura e uma pesquisa, a fonte fica `parcial`, o processo sai com 0 e o cache anterior fica. Com a página sem o formulário ou com a conexão recusada, o mesmo, sem pesquisa. Com HTTP 500, cada página de 2026 é tentada cinco vezes, e o resto igual. Com o servidor sem responder, a abertura da página desiste depois de 10 min, sem pesquisa, e o resto igual.
- Ensaio de `publish` sobre os dados locais de 2026-11-28: 3.021 perfis, com 205 rejeições, como antes, nenhuma do governo do Piauí. Rafael Fonteles sai com os 1.940 decretos, e o bloco não sai como desatualizado.
- ETL com 625 testes, dez novos do adaptador. As 41 mutações feitas nas regras do adaptador e na consulta com token do coletor falham nos testes. Site com 29 testes unitários e a checagem de tipos.
- Não validado, na data: a coleta pelo ETL contra o portal e a publicação no site. `fetch fontes` não foi rodado. Conferido depois, na execução do CI disparada à mão em 2026-12-10: 11 arquivos baixados, 1.940 decretos normalizados e publicados, e a fonte `ok`.

Verificação em 2026-12-31 (ADR-0194, Piauí, decretos de 2022):

- Lista de 2022 baixada fora do ETL, com a pesquisa do adaptador: 5 páginas, 1.267 registros, do nº 20.492 ao nº 21.760. O total que a pesquisa anuncia confere com a lista.
- Pela ementa, entram 482: 93 até 2022-03-29, nenhum de 2022-03-31 e 389 de 2022-04-01 em diante.
- Doze arquivos de decreto lidos. Os cinco de 2022-01-07 a 2022-03-29 trazem a assinatura de Wellington Dias. Os sete de 2022-03-31 a 2022-12-30, a de Regina Sousa.
- Coleta do adaptador contra a base real, com um cliente genérico e numa pasta fora dos dados: a página e 16 pesquisas em 47 s, sem falha. O cache ficou com 0,4 MB. Na coleta seguinte, a página e as duas pesquisas de 2026.
- São 2.422 decretos: 482 de 2022 e os mesmos 1.940 de 2023 a 2026. Os 1.940 saíram iguais aos publicados no site, campo a campo.
- Em 2022, ficam de fora 785 registros pela ementa: 688 são de progressão, promoção, enquadramento e reenquadramento de servidor.
- Triagem das sequências de palavras com maiúscula nas 482 ementas de 2022 que entram: nome de lugar, de órgão, de empresa com benefício fiscal e de homenageado em luto oficial. Nenhum é de servidor.
- Ensaio de `publish` sobre os dados locais de 2026-12-14, antes e depois da mudança: 3.062 perfis nos dois, sem rejeição nova.
  - Wellington Dias sai com 93 decretos, de 2022-01-07 a 2022-03-29. Regina Sousa, com 389, de 2022-04-01 a 2022-12-30. Rafael Fonteles segue com os 1.940.
  - Sem os registros da sucessão, o mesmo ensaio dá 94 decretos a Wellington Dias, e os outros 388 não saem em perfil nenhum.
- Um primeiro ensaio parou na trava do ADR-0006, com 139 perfis a menos. Os clones não tinham as pastas do cache bruto que o vínculo lê: as candidaturas do TSE, a legislatura da Câmara e os detalhes das casas. Com elas, o ensaio publicou os 3.062.
- ETL com 933 testes: os do adaptador falham com o ano inicial anterior. Site com 151 testes unitários, o build e três testes de ponta a ponta.
- Não validado: a coleta de 2022 pelo CI e a publicação no site.
- Não conferido: se algum dos 482 decretos traz a assinatura de quem estava no exercício do cargo. Onze arquivos foram lidos.

Levantamento de 2026-12-10, para os dez governos sem bloco do Executivo (cliente genérico, numa rede no Brasil):

- Piauí: o LEGIBUS, da Procuradoria-Geral do Estado, serviu (ADR-0127).
- Pará: o Banco de Leis da Alepa (`bancodeleis.alepa.pa.gov.br`, sem `robots.txt`) lista 666 decretos estaduais de 2026, até o nº 5.838, com número, ano, ementa e arquivo. A API (`api/leis.php`) devolve no máximo 50 por chamada, sem paginação, e a lista em HTML tem 10 por página. Nenhuma das duas traz a data do decreto. O Pará trocou de governador em 2026: sem a data, o decreto não vai para o perfil certo.
- Roraima: a API do portal da transparência (`api.transparencia.rr.gov.br/api/v1/portal/legislacao`, com `robots.txt` sem restrição) lista trechos do Diário Oficial por ano. Em 2026, são 171 itens: 20 são decretos numerados "-E", e os demais são edições com títulos como "DECRETOS" e "NOMEAÇÃO/EXONERAÇÃO". As descrições trazem nome de servidor e menção a CPF.
- Alagoas: o `robots.txt` do portal do Gabinete Civil tem `Disallow: /`. A página de legislação do portal abre o sistema da Sefaz (`gcs2.sefaz.al.gov.br`), que responde 403 com a página "Web Application Firewall". O projeto não contorna a recusa e não pede o sistema com outra identificação (ADR-0113).
- Amazonas e Mato Grosso: seguem como no ADR-0101. Não conferido de novo.
- Amapá, Ceará, Maranhão e Paraíba: uma busca na web por estado só achou edições do Diário Oficial em PDF e decretos avulsos em sites de secretarias. No Ceará, a Controladoria tem uma página de decretos estaduais, não aberta. Na Paraíba, a Secretaria da Fazenda lista só decretos tributários. As Casas Civis do Maranhão e da Paraíba não responderam. A do Amapá só tem legislação institucional.
- Rio de Janeiro: a base de decretos da Alerj termina em 2009 (sondagem de 2026-11-28). A página da Casa Civil não leva a uma base de decretos, e uma busca na web só achou decretos avulsos, em PDF, em sites de secretarias e no portal da transparência.
- Não validado: se há, nesses estados, outra base de decretos fora das páginas olhadas.

Sondagem de 2026-11-28, para os próximos estados (uma requisição por portal, da rede do mantenedor; estrutura não validada):

- Respondem: DF (SINJ-DF, `www.sinj.df.gov.br/sinj`), AM (Legisla.AM, `legisla.imprensaoficial.am.gov.br`), AC (LEGIS, `legis.ac.gov.br`), MT (busca de legislação da ALMT, `www.al.mt.gov.br/norma-juridica`), TO (`www.al.to.leg.br/legislacaoEstadual`), RN (`adcon.rn.gov.br/ACERVO/gac`), PR (`www.legislacao.pr.gov.br/legislacao`), SE (`legislacao.se.gov.br`, aplicação em JavaScript) e PA (`www.sistemas.pa.gov.br/sisleis`, redireciona).
- RJ: a base de decretos da ALERJ (`alerjln1.alerj.rj.gov.br/decest.nsf`, visão `decretoestadual`) responde, mas termina em 2009: o decreto mais recente da lista é o nº 42.206, de 2009.
- Bloqueados: RO (`ditel.casacivil.ro.gov.br`, "Request Rejected"), AL (`www.gabinetecivil.al.gov.br`, página bloqueada) e o portal de legislação de MT (`legislacao.mt.gov.br`, desafio do Cloudflare).
- SAPL de AL, PI e PB: o tipo de norma "decreto" existe, sem registro desde 2022 (1 norma em AL, 144 até 2017 no PI e 5 de 2020 na PB).

Resultado do levantamento, por fonte testada:

- agenda estruturada: MG (JSON) e ES (ICS, hospedado no Google Agenda); RS bloqueada por WAF; CE sem compromissos publicados; demais sem agenda estruturada;
- decretos: MG e GO em JSON; RS, BA, PE e SC em HTML; ES, RJ, PR e CE sem fonte utilizável;
- despesa mensal sem favorecido: GO (CKAN, já agregada) e BA (ZIP de 2,4 GB); RS, ES, SC e MG por lançamento, com credor; PE e RJ sem mês; PR e CE bloqueados.

## Proposições da ALERJ (ADR-0078)

Feito em 2026-11-21. Primeira das assembleias com poucos blocos.

| Frente | Entrega | Estado |
|---|---|---|
| Adaptador | PEC, PLC, PL, PDL e PR da 13ª legislatura, pela pesquisa do sistema de processo legislativo | concluída |
| Vínculo | Autoria pelo nome, sem acento e sem pontuação, com segunda tentativa sem o tratamento | concluída |
| CI | Passo `fetch alerj` com 30 min de orçamento | concluída |
| Votos e presença | Voto por deputado não existe na fonte; presença só por mês | não coletados |
| ALEMA | Proposições pela API pública do sistema legislativo (ADR-0079): 2.899 proposições, 2.374 autorias em 41 deputados | concluída |
| ALRN | Proposições pela API do e-Legis (ADR-0080): 2.525 proposições, 2.259 autorias nos 24 deputados | concluída |
| ALRN | Votos pelo detalhamento de cada votação (ADR-0081): 4.442 votos; participação só nas votações nominais em plenário | concluída |
| ALRN | Presença nas sessões deliberativas do plenário (ADR-0084): 242 sessões | concluída |
| ALMT | Proposições pela pesquisa do portal (ADR-0085): 12.616 proposições, 11.181 autorias nos 24 deputados | concluída |
| ALEPA | Proposições pelo painel DevExpress, com sessão por cookie no cliente HTTP (ADR-0087): 3.680 proposições, 3.178 autorias nos 41 deputados | concluída |
| Situação das proposições | ALRN pela tramitação de cada processo; ALMT pelo último andamento (ADR-0088) | concluída na ALRN; na ALMT, a carga inicial terminou em 2026-12-04, e a renovação está parada desde 2026-12-05 pelo desafio do portal (ADR-0124) |
| Situação na ALERJ | Pela visão de tramitação, cem proposições por consulta (ADR-0092): 11.405 das 11.510 proposições com situação | concluída |
| Decisão do Governo na ALEPA | Sanção, veto total ou veto parcial, pelos códigos do link de cada cartão (ADR-0092): 1.563 das 3.178 autorias | concluída; a situação da página de detalhe segue sem coleta |
| Endereço que responde | O cliente HTTP prefere, nos hosts da ALERJ, o endereço que aceita conexão (ADR-0092): a coleta caiu de 10 min 53 s para 1 min 10 s | concluída |
| ALEMS | Proposições, votos e presença | não feito: toda chamada do sistema público exige captcha de prova de trabalho. O projeto não contorna captcha |

Verificação em 2026-11-21:

- Coleta real, da rede do mantenedor: 102 consultas em 2 min, 11.510 proposições (PL 8.533, PR 2.863, PLC 66, PEC 34, PDL 14). Uma lacuna na numeração, o PL 844. Uma hora antes, os dois endereços do servidor recusaram a conexão.
- 13.162 autorias ligadas a 70 deputados; 66 nomes de autor sem perfil (quem saiu antes do início da coleta, comissões, outros Poderes, nomes parciais).
- Na amostra de 1.000 PLs de 2023, 1.223 de 1.409 autorias se ligam.
- Ensaio de `publish`: 67 perfis da ALERJ com o bloco de proposições, sem rejeição nova. ETL com 470 testes, quatro novos.

Verificação em 2026-11-23 (ADR-0092):

- ALERJ: os dois endereços de `alerjln1.alerj.rj.gov.br` e de `docigp.alerj.rj.gov.br` testados um a um. Em cada nome, um não aceita conexão em 8 s a 12 s, e o outro responde em 0,2 s.
- ALERJ: coleta real da tramitação, 133 consultas. Nenhuma chegou ao limite de 1.000 linhas. 50.431 linhas de andamento, 40.312 com data válida; as datadas em MM/DD/AAAA estão em ordem de data na visão em todas as 7.374 proposições que as têm.
- ALERJ: 3.492 proposições com resultado final, 4.298 com o último andamento datado e 3.615 só com a distribuição que aguarda parecer; 94 não têm andamento. A contagem feita fora do ETL, sobre o mesmo cache, dá as mesmas 11.405.
- ALERJ: situação conferida no documento de seis proposições (três com "Tramitação de Autógrafo", que não traz o código, e três sorteadas): as seis batem.
- ALEPA: códigos conferidos em 44 páginas de detalhe, sem exceção (ADR-0092).
- Ensaio de `publish` com o cache local: 2.913 perfis, sem rejeição da ALERJ, da ALEPA ou por causa da situação. 67 perfis da ALERJ e 41 da ALEPA com o bloco de proposições; nas proposições recentes dos perfis, 1.309 de 1.332 da ALERJ e 306 de 788 da ALEPA trazem situação.
- Testes: `AlerjProposicoesTest` (sete novos) e `AlepaProposicoesTest` (um novo). ETL com 502 testes.

Limitações:

- Não validado em 2026-11-23: o comportamento do resolvedor no runner e a publicação no CI. Conferidos em 2026-11-28, abaixo.
- ALERJ: a proposição que aguarda a comissão seguinte sai com o último parecer dado; a data digitada em dia e mês com o dia até 12 é lida como mês e dia (ADR-0092).

Conferência no CI e no site em 2026-11-28 (ADR-0092):

- O resolvedor funciona no runner: nas cinco execuções de 2026-11-24 a 2026-11-28, o `fetch alerj` terminou sem falha, em 2 a 7 min. A primeira carga da tramitação, em 2026-11-24, baixou 160 arquivos em 7 min.
- No site, na publicação de 2026-11-28: 70 perfis da ALERJ com proposições, e 1.382 das 1.392 recentes com situação; 41 perfis da ALEPA, e 306 das 788 recentes com a decisão do Governo.

## Ensaio da virada de 2027 (ADR-0104 a ADR-0106)

Feito em 2026-12-03, um mês antes das posses.

| Frente | Entrega | Estado |
|---|---|---|
| Listagem suspeita | Lista com menos da metade das pessoas não tira ninguém do cargo: 17 assembleias, CMSP, Paulínia, Câmara e Senado (ADR-0104) | concluída |
| CLDF | Portal novo, fim da 9ª legislatura em 2026-12-31 e redes da pessoa (ADR-0104) | concluída |
| ALEPE e ALMT | Redes da própria casa fora do perfil (ADR-0104) | concluída |
| Período corrente | O arquivo do ano ou da legislatura nova pode faltar; a ALESC e a ALMG cobrem até o ano corrente (ADR-0105) | concluída |
| Mesa Diretora | Datas da fonte nas oito casas em SAPL (ADR-0106) | concluída |
| Casas em SAPL | Espera da posse dos sucessores também na escolha dos mandatos (ADR-0071, atualização) | concluída |

Verificação em 2026-12-03:

- ETL: 540 testes. Site: 29 testes unitários.
- Ensaio de `normalize` e `publish` com `ETL_AGORA` em sete datas, sobre os dados coletados até 2026-12-03 e com o índice de produção como publicação anterior. São 3.021 perfis em cada data. Nenhuma fonte falha na normalização.

| Data simulada | Governadores | Vices | Distritais | Estaduais | Câmara | Senado | Posses previstas |
|---|---|---|---|---|---|---|---|
| 2027-01-01 | 26 | 15 | 24 | 1.049 em 26 UFs | 513 | 81 | 602 |
| 2027-01-05 | 26 | 15 | 24 | 1.025 em 25 UFs (sem RR) | 513 | 81 | 596 |
| 2027-01-06 e 2027-01-07 | 27 | 27 | 0 | 1.019 em 25 UFs | 511 | 77 | 569 |
| 2027-01-31 | 27 | 27 | 0 | 965 em 24 UFs (sem RR e RS) | 511 | 77 | 549 |
| 2027-02-01 e 2027-02-02 | 27 | 27 | 0 | 0 | 0 | 24 | 0 |

- O Presidente e o vice trocam de mandato em 2027-01-05. Nenhum governo tem dois titulares em exercício.
- Em todas as datas, nenhum perfil em exercício tem situação de fora do cargo, e nenhuma posse passada segue "prevista".
- Em 2027-01-06, a Câmara, o Senado e as assembleias perdem quem assume um governo: o cargo principal do perfil passa a ser o novo.
- Em 2027-02-01, com os dados de dezembro, as casas saem de exercício: 1.031 eleitos para as assembleias e a CLDF, 179 para a Câmara e 40 para o Senado ficam "sem registro de exercício". No dia, a Câmara e o Senado voltam quando as APIs trouxerem a legislatura nova.
- O ensaio achou e o código corrige: três fontes que falhavam em 2027-01-01, o Senado que falhava em 2027-02-01, 54 deputados do PI e de RR fora de exercício já em 2027-01-01, e datas erradas em 250 registros de Mesa.

Conferência no site em 2026-12-03, na publicação das 04:32 UTC (execução 47026671272, 3.041 perfis):

- CLDF: 24 distritais em exercício, e Jorge Vianna no Democrata. Na publicação anterior, nenhum distrital saía em exercício.
- Redes: nenhum perfil da CLDF, da ALEPE ou da ALMT aponta para a rede da própria casa. Na publicação anterior, as redes da casa apareciam em todos os perfis dela.
- Mesa Diretora: 9 cargos em cada Mesa da ALEAC, a de 2026 de 2026-02-03 a 2026-12-31; 17 em cada Mesa da ALPB, de 2023 a 2025.
- `agenda`, `alep` e `cgu` saem com status `ok`. Saíam `parcial`, por arquivo que a fonte ainda não publicou.
- A lista da legislatura nova do Senado (ADR-0105) entrou na execução seguinte (47030475994): o Senado sai com status `ok`.

Limitações:

- `ETL_AGORA` não vale para o `fetch`. A resposta das fontes para 2027 foi conferida uma a uma (ADR-0105).
- Em fevereiro, o ensaio supõe janeiro sem votação no Senado, como em janeiro de 2026.
- As sete datas usam os dados de dezembro. O que as casas publicarem em janeiro não foi ensaiado.
- As listagens de AL (33), CE (53), MA (43) e TO (25) tinham mais deputados em exercício que as cadeiras (27, 46, 42 e 24). A causa e a correção estão no ADR-0118.
- A fonte não tem a Mesa de 2026 da ALPB, nem as da ALEAL depois de 2024.

## Dado de quem sai do cargo (ADR-0114)

Auditoria e correção de 2026-12-03, a partir da linha da ALERJ no checklist abaixo.

| Frente | Entrega | Estado |
|---|---|---|
| Auditoria | Pedidos por quem já saiu, nas casas em que a coleta pede por pessoa | concluída |
| ALRS | A página sem dado não troca a cópia dos gastos e dos votos; listagem diária | concluída no código |
| ALES | Lista dos ocupantes dos gabinetes, perfil protegido, listagem e seletor diários | concluída no código |
| ALERJ e ALESE | Verba de gabinete e produção de quem saiu renovam por um ano | concluída no código |
| CMSP | Listas de autoria de quem saiu renovam toda semana | concluída no código |
| Semente | A restauração junta a lista de ocupantes do CI e a da semente | concluída no código |

Verificação em 2026-12-03:

- ETL com 563 testes verdes, sete deles novos. Cada um dos 20 defeitos plantados nas regras novas derruba algum teste.
- Simulação da virada no ES: 15 dos 30 gabinetes fora do seletor, páginas de 2026 deles sem o nome civil e perfis trocados. Com o código anterior, 1.317 lançamentos em 15 deputados. Com o novo, 3.108 nos 30, como antes da virada.
- Coleta real do RS e do ES, pelo código novo, sobre uma cópia do cache da semente: 135 páginas em 2 min e 726 em 5 min, com status `ok`. No RS, 28.016 lançamentos, como antes, e 35.196 votos, seis a mais. No ES, 3.123 lançamentos, como antes, e 30 gabinetes na lista de ocupantes.
- Sobre o cache de antes da lista de ocupantes, o `normalize` do ES sai igual ao do código anterior.

Não validado:

- A primeira semente com a lista de ocupantes e a restauração dela no CI. O script não foi ensaiado inteiro; a junção foi testada à parte.
- O que cada portal fará em fevereiro de 2027.

Conferido em 2026-12-04:

- A semente local leva a lista de ocupantes, com 30 gabinetes. A primeira com a lista é a de 2026-12-04, às 04:33 UTC, restaurada pela execução agendada do mesmo dia (47281456637). Dali em diante, o cache do CI guarda a lista.
- As execuções 47338242914 e 47345340062 restauraram sementes novas sobre esse cache. A restauração passou pela junção, sem erro.
- No site, a ALES segue com 3.123 lançamentos de cota, como no ensaio.
- O efeito da junção só aparece quando um gabinete sair do seletor, na virada.

Limitação: no RS, o que o portal publicar depois da saída não entra.

## Correções no ar de 2026-12-03 (ADR-0115 e ADR-0116)

Auditoria do site publicado em 2026-12-03, bloco a bloco: datas impossíveis, blocos parados e autores que deixaram de casar.

| Frente | Entrega | Estado |
|---|---|---|
| Governo de São Paulo | A agenda, que era de outras autoridades, e as despesas, que nunca foram coletadas, saem do ar (ADR-0115) | concluída no código |
| ALECE, proposições | Uma proposição por bloco, coautores, formatos de data e anos digitados errado (ADR-0116) | concluída no código |
| ALECE, nomes | Quem trocou de nome parlamentar casa pelo nome completo da página oficial, nas proposições, na verba, nos votos e no TSE (ADR-0116) | concluída no código |

Verificação em 2026-12-03:

- ETL com 565 testes verdes. Cada um dos 25 defeitos plantados na leitura da ALECE derruba algum teste.
- Coleta real da ALECE, com 328 páginas de proposições. No `normalize`, antes e depois: proposições de 5.573 para 6.422, lançamentos da verba de 16.017 para 16.346 e votos de 2.427 para 2.473.
- Ensaio de publicação com o código anterior e com o novo: 3.021 perfis antes e 3.020 depois. Só um perfil muda de vínculo. O `tse-60002536977` vira alias de `alece-carmelo-bolsonaro`.

No site, em 2026-12-03 (execução 47188634649, com a coleta da ALECE):

- 3.040 perfis, 6.412 proposições, 16.341 lançamentos da verba e 2.473 votos na ALECE, sem data posterior à captura nas mais recentes.
- `alece-carmelo-bolsonaro` com 156 proposições, 332 lançamentos, 57 votos e as candidaturas de 2022 e 2026. O `tse-60002536977` leva a ele.
- O governador de São Paulo sem agenda e sem despesas, com 4.507 atos normativos.

Limitação: os nomes com erro de digitação na lista da ALECE seguem sem deputado (ADR-0116).

## Exercício, condição e datas de órgão nas assembleias (ADR-0118 e ADR-0119)

Investigação das quatro casas com mais deputados em exercício que cadeiras, deixadas em aberto pelo ensaio da virada, e dos defeitos vizinhos no mesmo bloco.

| Frente | Entrega | Estado |
|---|---|---|
| ALECE e ALEMA | O licenciado sai como "Fora de exercício (licença)" (ADR-0118) | concluída no código |
| ALEAL e ALETO | Em exercício é quem também está na lista do portal. A lista só vale inteira, e o cache guarda só o id ou o nome (ADR-0118) | concluída no código |
| ALESP | Cada mandato com o período da fonte. O encerrado sai como "Fim de mandato" (ADR-0118) | concluída no código |
| Condição do mandato | Vazia quando a fonte não a diz. A ALECE lê a seção dos suplentes (ADR-0118) | concluída no código |
| Mesa e comissões | Data só da fonte em todas as casas. Mesa da ALEMA pela API, da ALESE pelo biênio da coluna e da ALEMS pelo período da página. Comissão encerrada da ALRS com papel próprio (ADR-0119) | concluída no código |

Verificação em 2026-12-04:

- ETL com 591 testes verdes.
- Ensaio de publicação com o código anterior e com o novo, sobre a mesma cópia de dados: 3.020 perfis antes e depois, sem nenhum a menos.
- Em exercício: AL de 33 para 27, CE de 53 para 46, MA de 43 para 41 e TO de 25 para 24. O site do mesmo dia, com o código anterior, tinha os números de antes.
- Quatro licenciados da ALECE e uma pessoa da ALEAL que deixou o exercício aparecem como eleitos em 2026. A licença ou a saída fica no mandato atual.
- A condição "Titular" sem dado na fonte sai dos mandatos de 14 casas. A ALECE fica com 45 titulares e 8 suplentes.
- Na ALESP, 116 mandatos passam a "Fim de mandato": 104 da legislatura anterior e 12 da atual.
- Comissões sem data: 2.286 registros publicados nas nove casas do ADR-0119, e 833 na ALRS, 602 deles como "Membro (comissão encerrada)".
- Mesa: 33 cargos da ALEMA, em quatro sessões, no lugar de 8 de uma lista fixa. A ALESE vai de 2023-02-01 a 2025-01-31, e não mais até 2027-01-31. ALAP e ALRN ficam sem data. A ALEMS e a ALMT não mudam: as páginas trazem o período.
- As páginas dos portais de AL e TO responderam de fora do Brasil em 2026-12-04, com 27 e 24 deputados.

No site, em 2026-12-04 (execução 47338242914, que coletou a ALEAL, com a semente local do mesmo dia):

- Em exercício: AL 27, CE 46 e MA 41. A lista do portal de AL entrou na primeira coleta do CI, sem falha.
- A Mesa da ALEMA tem 33 cargos, de quatro sessões.
- A ALRS tem 620 participações como "Membro (comissão encerrada)" e 839 órgãos sem início. A semente do dia trouxe dados mais novos que os do ensaio.
- `_meta/frescor.json` saiu pela primeira vez no CI (ADR-0117). O site segue com 3.040 perfis.
- Na execução 47345340062, do mesmo dia, a lista do portal de TO entrou na coleta do CI, e TO ficou com 24 em exercício.

Limitações: as dos ADR-0118 e ADR-0119.

## Autor e páginas das matérias no SAPL (ADR-0120)

Conferência das matérias das oito assembleias em SAPL e do piloto municipal, que leem a mesma API.

| Frente | Entrega | Estado |
|---|---|---|
| Páginas | A coleta das assembleias segue `pagination.links.next` até a última página. Antes, parava na primeira | concluída no código |
| Autor | O autor é o do tipo "Parlamentar" em `base/tipoautor/`, nas assembleias e no piloto municipal. Antes, era o primeiro do `object_id`, às vezes uma comissão | concluída no código |
| Renovação | As páginas de cada ano renovam juntas. A lista com páginas de coletas diferentes renova inteira, como no piloto municipal | concluída no código |
| 404 do SAPL | O 404 conta como falha, sem página vazia no cache. A página que ficou vazia é refeita | concluída no código |
| Fontes do bloco | As proposições das assembleias citam as páginas da API, e não uma fonte por matéria | concluída no código |

Verificação em 2026-12-04:

- ETL com 596 testes verdes. Cada regra nova derruba algum teste quando é quebrada de propósito.
- Ensaio sobre uma cópia local dos dados: publicação com o código anterior, e coleta das nove casas e publicação com o código novo.
- Proposições nas oito assembleias: de 45.444 para 126.715. ALEAC de 2.817 para 5.614, ALEAL de 3.889 para 6.134, ALEAM de 7.762 para 25.533, ALEPI de 3.472 para 3.722, ALERO de 7.394 para 25.397, ALERR de 1.134 para 4.258, ALETO de 4.965 para 7.451 e ALPB de 14.011 para 48.606. No piloto municipal, de 86.671 para 90.343.
- Deputados sem proposição: de 29 para 1. A ALERR tinha 14.
- Em 308 dos 310 perfis, o total publicado é igual ao que a API informa na primeira página, menos as matérias que saem por dado pessoal na ementa. As duas exceções eram listas que mudaram na fonte entre a primeira página, de antes, e as novas. Com a regra da lista inteira, a coleta seguinte da ALEAL e da ALERR refez as 16 listas de várias páginas dessas casas, e os 310 perfis passaram a bater.
- Nenhuma matéria repetida. O total do bloco é igual ao número de registros em todos os perfis.
- A publicação tira 113 matérias com e-mail, telefone ou CPF na ementa nas nove casas. Antes, eram 81.
- O maior perfil das assembleias vai de 88.811 para 70.169 bytes: o bloco cita até 98 páginas da API, e não até 400 matérias. Os arquivos de proposições das assembleias vão de 4,9 MB para 11,3 MB, compactados.
- A coleta das assembleias levou de 32 s (ALEAL) a 13 min (ALPB). Na ALEAM, a API respondeu 503 a 14 pedidos e 404 a uma página que existe. Com a primeira versão do código, a página ficou vazia no cache. A coleta seguinte, com o código final, refez a página e trouxe a seguinte.

No site, em 2026-12-04 (execução 47345340062, que coletou todas as fontes, com a semente local do mesmo dia):

- A coleta das assembleias no CI levou de 40 s (ALEPI) a 9 min 46 s (ALPB), dentro do orçamento. A execução inteira levou 72 min, do disparo ao deploy.
- Proposições nas oito assembleias: 126.602, a 0,1% do ensaio. A ALERR, da coleta local, é igual ao ensaio. Um só deputado segue sem proposição, na ALEAL, como no ensaio.
- O bloco cita as páginas da API que a normalização leu, até 98 por perfil, cada uma com a data de captura.
- No cache do CI, 246 listas das sete casas juntam a primeira página, de coletas antigas, às páginas de hoje. Os 41 perfis que diferem do ensaio, por até 22 matérias, têm lista assim ou a lista de 2026 coletada antes do dia, que espera o rodízio semanal. A ALERR tem 5 listas assim, que a próxima semente local renova.
- No piloto municipal, os dois vereadores com autor trocado passam de 1 e 0 matérias para 844 e 1.172, como no ensaio.

Conferido no CI em 2026-12-06, no site publicado às 07:30 UTC (execução 47617824984):

- A execução de 2026-12-05 (47488839508) renovou inteiras as listas com páginas de coletas diferentes. As páginas capturadas no dia somam 1.093 nas sete casas, 487 delas na ALPB, como previsto. A ALPB levou 13 min, dentro do orçamento. Nenhuma casa teve tentativa com falha.
- Nenhuma lista das sete casas junta páginas de coletas a mais de 12 h uma da outra. Sobram as 5 listas da ALERR, que esperam a semente local. Seis listas de 2026, na ALEAM, na ALERO e na ALPB, juntam as duas coletas de 2026-12-04, a 7 h uma da outra, dentro da folga de 12 h. Elas renovam no rodízio.
- Proposições nas oito assembleias: 126.699, a 0,01% do ensaio. ALEAC 5.609, ALEAL 6.135, ALEAM 25.555, ALEPI 3.717, ALERO 25.388, ALERR 4.258, ALETO 7.443 e ALPB 48.594. Um só deputado segue sem proposição, na ALEAL.
- Nas 1.284 listas que os perfis das nove casas citam, 1.168 têm o total que a API informa hoje. Das 116 que diferem, 58 são de 2026, capturadas de 2026-11-29 a 2026-12-06. Elas renovam no rodízio da pasta, às quintas-feiras.
- Nas 58 de ano fechado, a conferência item a item explica cada diferença. São 89 matérias fora por dado pessoal na ementa e matérias publicadas no ano da data de apresentação, e não no ano do número. Duas saíram da lista do autor na fonte depois da captura de 2026-11-12, e o ano fechado não renova. Na lista de 2022 de um vereador do piloto municipal, o perfil junta proposições da Câmara dos Deputados. Nenhuma matéria falta sem motivo.

Limitações: as do ADR-0120. A matéria que sai da lista na fonte depois da captura de um ano fechado segue publicada.

## Ordem, ritmo e orçamento da tramitação da ALMT (ADR-0121)

A carga inicial da tramitação da ALMT terminou em 2026-12-04, com 12.675 páginas. A renovação semanal pede cerca de 1.811 páginas por dia. Com a ordem fixa, o orçamento acabava antes das mesmas proposições. E, em 2026-12-03 e 2026-12-04, o portal respondia HTTP 429 acima de cerca de 2 pedidos por segundo.

| Frente | Entrega | Estado |
|---|---|---|
| Ordem | Primeiro a tramitação sem cópia; depois a de cópia mais antiga | concluída no código |
| Ritmo | Pedidos ao portal a pelo menos 600 ms um do outro, até 1,7 por segundo | concluída no código |
| Orçamento | Passo da ALMT com 25 min de orçamento e 30 min de limite, no lugar de 15 e 20 | concluída no CI |

Verificação em 2026-12-06:

- ETL com 597 testes verdes. O teste novo cobre a ordem: vem primeiro a tramitação sem cópia, ou só com os metadados; depois, a de cópia mais antiga. Cada regra derruba o teste quando é quebrada de propósito.
- Simulação da renovação, de 2026-12-05 a 2026-12-20, com as datas de captura do cursor publicado em 2026-12-04. Com a ordem fixa e 15 min, o alerta abriria issue em 2026-12-08. Com a ordem nova, não abre nem com 1.484 páginas por dia. Com 2.270 páginas por dia, a fila zera em 2026-12-09.
- Corrigido em 2026-12-10: nas execuções agendadas de 2026-12-05 e 2026-12-06, o portal não respondeu com a tramitação, e sim com a página de um desafio (ADR-0124). As 2.669 e as 2.410 páginas baixadas nesses dias não medem o portal, e a fila não zerou. A leitura de antes, de portal rápido e sem 429, estava errada.

Não validado:

- A primeira execução no CI com a ordem, o ritmo e o orçamento novos. A de 2026-12-07 baixou 2.265 arquivos em 23 min, sem falha, mas as tramitações eram a página do desafio. A validação espera o portal voltar a responder.
- O limite exato do portal. Os 600 ms vêm das medidas de 2026-12-03 e 2026-12-04.

Limitações: as do ADR-0121.

## Relatório de votação da ALESP em outra pasta (ADR-0122)

A votação nominal do plenário da ALESP de 2026-12-01 aponta o relatório numa pasta nova, `/legis/docs/`. A coleta só pedia o relatório da pasta antiga e pulou este sem aviso. No site, o voto mais novo seguia de 2026-07-21, e o alerta de dado parado abriria issue em 2026-12-08.

| Frente | Entrega | Estado |
|---|---|---|
| Pasta | A coleta e a normalização aceitam o relatório de qualquer pasta do host da ALESP | concluída no código |

Verificação em 2026-12-06:

- ETL com 598 testes verdes. O teste novo cobre o host e as duas pastas, e o teste da normalização usa a pasta nova. Cada regra derruba algum teste quando é quebrada de propósito.
- O leitor lê o relatório real de 2026-12-01: 94 linhas, com a contagem igual aos totais impressos. O pé do relatório não traz resultado.
- Nas listas de 2022 a 2026, só a votação de 2026-12-01 está fora da pasta antiga.

Conferido no CI em 2026-12-07, na execução agendada 47765060035:

- A normalização leu 162 votações nominais, uma a mais que em 2026-12-06. Os relatórios fora do formato seguem 2.
- No site, a votação de 2026-12-01 (`plenario-310000026569`) está nos perfis de 90 deputados: 54 Obstrução, 31 Sim, 4 "Não votou" e o presidente. Os 4 licenciados do relatório ficam de fora (ADR-0102).
- Em `_meta/frescor.json`, o bloco `alesp-plenario-votacoes` passou de 14.480 para 14.570 registros. O mais novo é de 2026-12-01, e o bloco não tem aviso.

Limitações: as do ADR-0122.

## Lista de votações da ALESP de ano fechado (ADR-0123)

As listas de votações de 2022 a 2025 estão no cache desde 2026-11-30 e não renovavam mais. Depois disso, a fonte incluiu na lista de 2024 a votação de 2024-04-16. Ela ficaria fora do site para sempre.

| Frente | Entrega | Estado |
|---|---|---|
| Ano fechado | A lista de ano fechado renova uma vez por semana. A do ano corrente segue renovando todo dia | concluída no código |

Verificação em 2026-12-06:

- ETL com 599 testes verdes. O teste novo cobre o ano corrente, o ano fechado e o ano anterior até março. Ele cai quando a regra volta à de antes.
- Contra a API, ano a ano, os votos publicados citam todos os relatórios de 2022. Em 2023 e 2025, falta só o da eleição da Mesa, de outro gerador (ADR-0102). Em 2024, citam 41 dos 42, e falta o de 2024-04-16. Em 2026, citam 12 dos 13, e falta o de 2026-12-01 (ADR-0122).

Conferido em 2026-12-10, sobre a execução agendada de 2026-12-08 (48002325749):

- A normalização leu 163 votações nominais, uma a mais que em 2026-12-07.
- No site, a votação de 2024-04-16 (`plenario-77d8622a-fc78-4364-a45f-33d0b60eca68`, "REQ. MÉTODO DE VOTAÇÃO PL 1589/23") está nos perfis de 89 deputados: 53 Obstrução, 34 Sim, 1 "Não votou" e o presidente. A captura é de 2026-12-08T06:51:27Z.
- Em `_meta/frescor.json`, na publicação de 2026-12-10, o bloco `alesp-plenario-votacoes` tem 14.660 registros e não tem aviso.

Limitações: as do ADR-0123.

## Desafio do Cloudflare nas proposições da ALMT (ADR-0124)

Desde 2026-12-05, a pesquisa de proposições e a tramitação do portal da ALMT respondem com a página de um desafio do Cloudflare Turnstile, com HTTP 200. A coleta guardou essa página como se fosse a pedida, sem falha. No site, a situação saiu de quase todas as proposições, e as proposições de 2026 saíram em 2026-12-09. A issue #32, de "menos registros", abriu nesse dia.

| Frente | Entrega | Estado |
|---|---|---|
| Conferência | A coleta só guarda a lista com o formulário da pesquisa e a tramitação com o quadro da proposição. Outra resposta é falha, e vale a cópia anterior | concluída no código |
| Reparo | No começo da coleta, a página do desafio sai do cache, e a cópia válida que ficou ao lado volta a valer | concluído: aplicado no CI em 2026-12-10 e retirado do código |
| Desafio | Sem contorno (ADR-0113). A coleta pede até seis páginas por execução, e a fonte fica parcial | concluída no código |
| Pedido de acesso | Rascunho em `docs/PEDIDOS_DE_ACESSO.md` | com o mantenedor |

Verificação em 2026-12-10:

- No cursor publicado, 9.944 das 10.162 tramitações e a primeira página das cinco listas de 2026 são a página do desafio. As proposições foram de 12.675 para 10.162, e as autorias, de 11.229 para 8.954. Das 8.954 autorias, 189 têm situação.
- ETL com 603 testes verdes, quatro deles novos. Um deles roda a coleta da ALMT contra um servidor local que só responde com a página do desafio: seis pedidos, nenhuma página guardada e as duas pastas parciais. Cada uma das 12 regras novas derruba algum teste quando é quebrada de propósito.
- As marcas da conferência estão nas 1.270 listas e nas 12.616 tramitações da cópia de 2026-11-21 da máquina do mantenedor. Nenhuma delas traz o Turnstile.
- Ensaio do reparo numa cópia desse cache, com a página do desafio no lugar de 12.368 cópias. Antes, o `normalize` dá 10.162 proposições e 8.954 autorias, os números do CI em 2026-12-09 e 2026-12-10, e 204 proposições têm último andamento. Depois, dá 12.616 proposições e 11.181 autorias, como no cache sem a página do desafio, e todas têm último andamento. A saída normalizada só muda na data de captura, em 56 campos. Os metadados devolvidos repetem os originais no endereço, no caminho, no sha256 e no tamanho.
- Varredura dos cursores das 53 fontes, com 79.116 arquivos: só as duas pastas da ALMT têm quase todas as cópias novas com o mesmo tamanho.

Conferido em 2026-12-10, na execução do `dados` disparada à mão às 18:30 UTC:

- O reparo tirou 11.378 páginas do desafio e devolveu 11.378 cópias. O cache com as cópias foi guardado.
- O portal seguiu com o desafio. A coleta parou nas três primeiras páginas de cada pasta, e a fonte saiu `parcial`: 253 listas e 12.098 tramitações sem atualização.
- O `normalize` deu 12.675 proposições e 11.229 autorias, os números de antes do desafio.
- Nos 24 perfis da ALMT publicados, as autorias somam 11.229, 2.275 delas de 2026, e as 480 proposições recentes têm situação.
- O alerta abriu a issue #33, de coleta parcial da ALMT.
- O reparo saiu do código no mesmo dia, com 624 testes verdes.

- A issue #32, de "menos registros", foi fechada à mão no mesmo dia, depois desta conferência.

Limitações: as do ADR-0124.

## Proteções depois do desafio da ALMT (ADR-0128 e ADR-0129)

O desafio da ALMT passou cinco dias sem falha de coleta e sem aviso do dado publicado (ADR-0124). As duas proteções valem para todas as fontes.

| Frente | Entrega | Estado |
|---|---|---|
| Página de desafio | A resposta com a marca própria de um desafio, ou com um componente de verificação que a cópia anterior não tinha, é falha. A cópia anterior só sai depois das conferências (ADR-0128) | concluída no código |
| Campo que esvaziou | O publish conta os registros com cada campo preenchido e avisa quando a parcela cai abaixo de quatro quintos da publicação anterior. O alerta abre issue (ADR-0129) | concluída no código |

Verificação em 2026-12-10:

- Caches locais, de 2026-11-21 a 2026-12-10, com 96.893 arquivos de texto. Nenhum traz uma marca própria de desafio. O Turnstile está em 836 páginas válidas da ALESE, o reCAPTCHA em 238 da ALES, da ALECE, da ALEPA e da ALRN, e o script de detecção do Cloudflare em 1.126 da ALBA.
- O detector, rodado sobre esses caches, não barrou nenhum arquivo: nem os 97.886 lidos sem cópia, nem os 28.759 comparados com a cópia anterior do mesmo arquivo.
- Ensaio de `publish` sobre os dados locais de 2026-11-28, duas vezes. Na segunda, com a situação apagada em 10.980 proposições da ALMT, o único aviso novo foi o de `campo_esvaziou` da ALMT.
- O alerta, em simulação, monta a issue "campo esvaziou", com o campo e as contagens.
- ETL com 632 testes verdes. As 17 mutações do detector e as 11 mutações não equivalentes da regra do campo derrubam algum teste.

Não validado:

- O detector contra um desafio real de outro serviço. Os casos dos testes são sintéticos.

Conferido em 2026-12-12: a publicação de 2026-12-11 gravou a base, com 97 blocos, e a de 2026-12-12 comparou com ela. Nenhum campo esvaziou.

## Lista vazia da ALEP (ADR-0131)

Em 2026-12-11, a API da ALEP respondeu com sucesso e a lista de 2026 vazia. A coleta trocou a cópia boa por ela, e o site perdeu 4.665 autorias de 2026. A issue #34, de dado parado, acusou.

| Frente | Entrega | Estado |
|---|---|---|
| ALEP e CLDF | A lista vazia não troca a cópia com dado, e a cópia vazia é pedida de novo a cada execução | concluída; a ALEP, no CI |
| ALEPA, ALESE, ALAP e ALBA | A página de formulário sem nenhum item não troca a cópia com dado | concluída no código |
| ALEPA | A cadeia de páginas para na cópia de outra coleta | concluída no código |

Verificação em 2026-12-12:

- ETL com 634 testes verdes, dois deles novos.
- Ensaio com a API real, a partir do estado do CI, com a cópia vazia de 2026-12-11: a coleta pediu a lista de novo e guardou 4.009 proposições de 2026. A normalização deu 25.390 autorias em 54 deputados.

Publicação de 2026-12-12, execução 49027162390, disparada à mão com a fonte `alep`:

- A coleta pediu de novo a lista de 2026, fora do dia de rodízio. A normalização deu 25.316 autorias em 54 deputados. A diferença para o ensaio vem dos anos fechados, que no CI são a cópia de 2026-11-07.
- No site, o bloco passou de 20.164 para 25.316 registros, com o mais novo de 2026-12-11. O aviso de dado parado saiu, e a issue #34 fechou sozinha.

Reconferido em 2026-12-31:

- A lista vazia segue intermitente. De 2026-12-20 a 2026-12-31, a coleta diária a pediu seis vezes e a recebeu uma. A cópia de 2026-12-21 ficou no ar, a fonte ficou parcial, e a issue #63 abriu no décimo dia.
- Na coleta pedida à mão às 18:10 UTC (execução 53014173801), a lista veio: 25.548 autorias em 54 deputados. A fonte voltou a `ok`, e a issue fechou sozinha.
- A segunda tentativa do dia passa a pedir a ALEP quando a lista vem vazia (atualização do ADR-0175). Não validado: se ela traz a lista no mesmo dia.
- O cursor passa a dizer o tamanho da resposta recusada.

Não validado: a regra contra uma resposta vazia real da CLDF, da ALEPA, da ALESE, da ALAP e da ALBA.

Limitações: as do ADR-0131.

## Checklist da virada de legislatura de 2027

Preparado em 2026-11-21 e ensaiado em 2026-12-03 (seção anterior). O código de transição já está pronto: o mandato da casa sai de exercício quando acaba ou quando os sucessores tomam posse (ADR-0071 e ADR-0073), e os eleitos em 2026 aparecem com posse prevista (ADR-0070 e ADR-0072).
As 27 casas passam sozinhas para a legislatura nova quando a fonte a publica (ADR-0134 e ADR-0166). Até lá, o deputado reeleito e o estreante saem como "Eleito em 2026; sem registro de exercício".

Datas de posse: Presidente e vice em 2027-01-05; governadores e vices em 2027-01-06; CLDF em 2027-01-06; RR em 2027-01-05; RS em 2027-01-31; as demais assembleias em 2027-02-01; Câmara e Senado em 2027-02-01.

| Casa | O que muda no adaptador | Onde a legislatura nova deve aparecer (não validado) |
|---|---|---|
| ALEAC, ALEAL, ALEAM, ALEPI, ALERO, ALERR, ALETO, ALPB (SAPL) | Constantes `INICIO_LEG`/`FIM_LEG` e o id da legislatura no SAPL (`LEGISLATURA_*`, que não é o número ordinal em ALEAC, ALEAL e ALETO). A composição da Mesa filtra pelo texto da legislatura ("10ª", "20ª" ou os anos de 2023 a 2026) e muda junto. O `FIM_LEG` também marca a legislatura nova no aviso do ADR-0132 | `/api/parlamentares/legislatura/` de cada SAPL (validado em 2026-12-13, ADR-0132) |
| ALESP, ALMG | Nenhuma: a 21ª entra na posse (ADR-0166) | o número da legislatura na API de cada uma |
| ALERJ, proposições | Base `scpro2327.nsf` é da legislatura 2023-2027: a nova terá outro nome e outras visões | índice do processo legislativo em `alerjln1.alerj.rj.gov.br` |
| ALERJ, verba de gabinete | `AlerjDespesas.LEGISLATURA = 2`. Quem sai segue acompanhado por um ano (ADR-0114) | `legislature_id` de cada mês, na lista do DOCIGP. `/legislatures` responde 404 (2026-12-03) |
| ALMT, Mesa Diretora | `legislatura/21` na URL da Mesa Diretora | página da Mesa Diretora |
| ALEAL, lista do portal (ADR-0118) | A URL traz a legislatura: `processo-legislativo/20-a-legislatura` | página da legislatura nova no portal da ALEAL |
| ALETO, lista do portal (ADR-0118) | A página não traz a legislatura. Depois de `FIM_LEG_10`, a coleta não confere a lista. Ao apontar a legislatura nova, conferir se a página já é a dela | `https://www.al.to.leg.br/perfil` |
| ALEMA, Mesa Diretora (ADR-0119) | Nenhuma: da posse em diante, a coleta pede também a 21ª (ADR-0166) | `legislative-session/filter/legislature/21` na API pública |
| ALESE, Mesa Diretora (ADR-0119) | Nenhuma no código: o período vem do título de cada coluna | página da Mesa Diretora |
| ALAP, ALBA, ALECE, ALEGO, ALEMA, ALEMS, ALEP, ALEPA, ALEPE, ALERJ, ALES, ALESC, ALESE, ALMT, ALRN, ALRS, CLDF | Nenhuma: a lista com vários estreantes, da posse em diante, é a da legislatura nova (ADR-0166) | listagem de deputados de cada portal |
| ALEMA, ALRN, ALMT (proposições) | Nenhuma: a pesquisa é por data ou ano; o autor se liga pelo nome do perfil | as mesmas APIs |
| CLDF, página da lista | Nenhuma: da posse em diante, vale também a lista da 10ª (ADR-0166). A de outra conta como vazia, e a fonte fica parcial (ADR-0104) | `https://www.cl.df.gov.br/deputados` |
| Câmara e Senado | Nenhuma: a legislatura corrente vem da API. `PRIMEIRA_LEGISLATURA = 56` é a primeira coberta, e não muda | APIs de dados abertos |
| TSE | Em janeiro de 2028, `consulta_cand_2028.zip` pode não existir, e a coleta falharia até ele aparecer (ADR-0105) | dados abertos do TSE |
| Histórico do ADR-0059 | `COBERTAS` em `HistoricoDeputados`, só para a legislatura de 2031 | código |

Conferido em 2026-12-04: nenhum dos oito SAPL tem ainda a legislatura de 2027 em `/api/parlamentares/legislatura/`. A última termina em 2026-12-31 na ALEPI e na ALERR, e em 2027-01-31 nas outras seis.

Reconferido em 2026-12-10:

- Os oito SAPL seguem sem a legislatura de 2027, com as mesmas datas de fim.
- O `consulta_cand_2026_AP.csv` do TSE, gerado em 2026-12-10 às 11:31 UTC, segue com `#NULO` no resultado das 285 candidaturas a cargo proporcional do Amapá: 194 a deputado estadual e 91 a deputado federal.
- `scripts/virada-conferir.sh` conta, no índice publicado, as colunas da tabela do ensaio. Mostra também a posse que segue prevista e o mandato que segue vigente com data até o dia da publicação: no dia da posse, ela já não é prevista, e no dia do fim, o mandato já não é vigente.
- Na publicação de 2026-12-10, o script dá 26 governadores em exercício, sem o do RJ, 15 vices, 24 distritais, 1.034 estaduais em 26 UFs, 512 federais e 81 senadores. As posses previstas são 603: 7 em 2027-01-05, 32 em 2027-01-06, 25 em 2027-01-31 e 539 em 2027-02-01. Não há sobra de posse nem de mandato.
- A tabela do ensaio usa os dados de 2026-12-03, de antes do ADR-0118. Nela, os estaduais em exercício eram 1.049 em 2027-01-01.

Reconferido em 2026-12-12:

- A ALEAL publicou a 21ª legislatura no SAPL: id 36, de 2027-02-01 a 2031-01-31. Ela ainda não tem nenhum mandato, e a página `processo-legislativo/21-a-legislatura` do portal responde 404. O adaptador muda quando os mandatos aparecerem.
- Os outros sete SAPL seguem sem a legislatura de 2027, com as mesmas datas de fim.

Aviso automático nos SAPL (ADR-0132), em 2026-12-13:

- A consulta `/api/parlamentares/legislatura/` respondeu nas oito casas em SAPL. O lugar da tabela está validado para elas.
- A coleta das oito grava no cursor a legislatura publicada depois da coberta e os mandatos dela. O `alerta-coleta.sh` abre a issue "legislatura nova com mandatos: {fonte}" quando eles aparecem, e a fecha quando o adaptador cobre a legislatura nova.
- Conferido ao vivo: a ALEAL sai com a 21ª, id 36, de 2027-02-01 a 2031-01-31 e 0 mandatos. A ALPB sai sem legislatura nova.
- Nas casas fora do SAPL, a conferência segue manual, pela tabela acima.

Virada automática nos SAPL (ADR-0134), em 2026-12-13:

- As oito casas em SAPL passam a cobrir sozinhas, no dia do início, a legislatura seguinte publicada pela fonte, com o id, o número e as datas dela.
- Antes do início, a saída não muda: a normalização das oito casas com o cache local deu os mesmos 277 arquivos no código anterior e no novo.
- Ensaio da ALEAL em 2027-02-02, com a 21ª e dois mandatos sintéticos: reeleito e estreante em exercício, com o mandato da 21ª e eleição de 2026; o mandato da 20ª do reeleito sai "Encerrado"; os outros 33 saem de exercício.
- No dia da posse de cada uma, falta conferir no site os deputados em exercício. A issue do ADR-0132 avisa quando os mandatos aparecem.

Reconferido e ensaiado em 2026-12-22, com a trava do ADR-0160:

- Só a ALEAL publicou a legislatura nova. Os outros sete SAPL e a API da Câmara ainda não. A do Senado já responde a lista da 58ª.
- O `normalize` e o `publish` rodaram com a data de cada dia da virada e os dados de hoje. Nenhum dia foi bloqueado pela trava, e nenhuma posse nem mandato sobrou.

| Data | Governadores | Vices | Distritais | Estaduais | Federais | Senadores | Posses previstas |
|---|---|---|---|---|---|---|---|
| 2027-01-05 | 26 | 15 | 24 | 1.016 | 513 | 80 | 599 |
| 2027-01-06 | 27 | 27 | 0 | 1.010 | 511 | 76 | 572 |
| 2027-01-31 | 27 | 27 | 0 | 956 | 511 | 76 | 552 |
| 2027-02-01 | 27 | 27 | 0 | 0 | 0 | 24 | 0 |

- Até 2027-01-05 falta o governador do RJ, que segue com governo interino.
- A trava barrou uma tentativa feita com um arquivo antigo da cota da Câmara, de 2026-12-14: a soma de 2026 caía de R$ 226,2 milhões para R$ 178,0 milhões. Com o arquivo atual, o ensaio passou.
- Sem o índice da publicação anterior, 161 perfis mudam de identificador e 12 fichas de `contrib/` não acham o perfil. O CI para antes disso quando o cache não volta (ADR-0069).
- O zero depois da posse é o esperado com os dados de hoje: quem assume só sai em exercício quando a casa publica a lista nova.
- Em 2027-02-01, a primeira tentativa parou no Senado, por falta do arquivo de votações de janeiro. É efeito do salto de data: na operação, a coleta de janeiro o traz. Com um janeiro vazio, sem votação, o ensaio passou. Se o Senado não responder em nenhum dia de janeiro, nem no CI nem na coleta local, a normalização para nesse dia.

Virada automática fora do SAPL (ADR-0166), em 2026-12-22:

- As outras 19 casas passam a reconhecer sozinhas a lista da legislatura nova, da posse em diante.
- Ensaio de 2027-01-06 com a página da CLDF na 10ª: 24 distritais em exercício, com os sete estreantes no perfil de eleito. Ensaio de 2027-02-02 com um terço de estreantes em cada lista: as 17 casas do histórico viram.
- Da posse até a lista nova, a listagem renova a cada execução, e o cursor da fonte mostra a legislatura que falta.
- Seguem à mão: verba e proposições da ALERJ e Mesa da ALMT.

O que falta:

- Em 2027-01-01: conferir no cursor da `camara` se o grupo `custo` ficou parcial com HTTP 500 no ano de 2027, e no site se o custo dos senadores segue sem a linha de 2027 (atualização do ADR-0192).
- Em 2027-01-05, 2027-01-06 e 2027-02-01: conferir no site Presidente, governadores, vices, CLDF, ALERR, Câmara e Senado. O `scripts/virada-conferir.sh` dá as contagens da publicação do dia.
- Primeira semana de fevereiro de 2027: conferir no site, casa por casa, se a legislatura nova entrou. A casa que seguir sem deputado em exercício está com a lista antiga no portal ou mudou de formato.
- Nos mesmos dias: conferir no site se os gastos e os votos do RS e as cotas do ES seguem nos perfis de quem saiu, e se a ALRS ficou parcial (ADR-0114).
- Amapá: resolvido. O arquivo do TSE capturado em 2026-12-20 já traz o resultado das 285 candidaturas proporcionais de 2026, e os 8 eleitos à Câmara e os 24 à Assembleia estão no site com posse prevista.

## Tempo do job de dados (2026-11-21)

- A execução de 2026-11-21 sem carga inicial nova (44902621814) levou cerca de 85 min, de 12:11 a 13:36 UTC: 65 min de coleta, 4 min de normalização e 7 min de publicação. O limite do job é 180 min.
- A soma dos orçamentos de todos os passos de coleta é de cerca de 900 min. Isso já era assim: em dia normal, quase tudo vem do cache.
- O risco são as cargas iniciais novas no mesmo dia: ALRN (proposições, votos, presença e tramitação), ALMT (proposições e tramitação) e RS (arquivos mensais). Os três passos passaram a 15 min de orçamento e 20 min de limite. Esgotado o orçamento, o resto segue na execução seguinte, com o cache.
- Execução que estoura o limite do job não grava o cache, e o trabalho do dia se perde. Por isso o orçamento menor vale mais que a carga mais rápida.
- Medido em 2026-11-21 na execução 44906890364, com as cargas iniciais de RS, BA, ALMT, ALRN e ALERJ e os orçamentos antigos: 117 min (13:36 a 15:33 UTC). ALMT usou os 25 min do orçamento e publicou 5.493 das 12.616 proposições; a ALRN usou 16 min, com votos e presença completos.
- A previsão de 2026-11-21, de que as execuções seguintes ficariam abaixo de 117 min, não se confirmou: a de 2026-11-22 (44993667178) levou 117 min, e a de 2026-11-23 (45125165002), 178 min.

### Prazo da coleta (ADR-0091, 2026-11-23)

A execução de 2026-11-23 terminou a 2 min do limite do job. A Câmara gastou os 75 min do orçamento, com a API respondendo HTTP 504.

| Frente | Entrega | Estado |
|---|---|---|
| Job | Prazo único da coleta, 150 min depois do início (`ETL_PRAZO_JOB`); passado o prazo, a coleta não começa e o cursor não muda | concluída |
| Câmara | Orçamento de 75 para 40 min; limite do passo de 90 para 50 min | concluída |
| `contrib` | Só HTTP 404 e 410 contam como link quebrado; URL sem resposta vira aviso; conexão sem resposta não se repete | concluída |
| Pernambuco | `executivope` na semente da coleta local; o passo no CI só roda sem a semente | concluída |

Verificação em 2026-11-23:

- Tempo por passo das 30 últimas execuções do `dados`, lido da API do GitHub. Câmara: de 10 a 16 min em dia normal, 75 min em 2026-11-16 e em 2026-11-23. Depois da última coleta: de 6 a 12 min.
- Ensaio local do prazo: com `ETL_PRAZO_JOB` no passado, a coleta não começa, a saída é 0 e o cursor fica igual; com o prazo a 5 s, a conferência de `contrib` para com 41 URLs por conferir e sai como falha.
- Conferência de `contrib` da rede local: 50 de 50 URLs, em 24 s. No runner de 2026-11-23, tinham respondido 16 de 50, em 7 min.
- Conferência de status contra um endereço que não aceita conexão: uma tentativa, 30 s. Antes, cinco tentativas. Contra um endereço que recusa a conexão: uma tentativa, na hora.
- `fetch executivope` da rede local: status "ok", em 2 min. Simulação da semente: 26 itens.
- Testes: `ColetaTest` (o prazo encurta o orçamento do passo) e `ContribTest` (só o recurso inexistente conta como link quebrado).

Limitações:

- Não validado no runner: o prazo, a conferência de `contrib` com portais que recusam a conexão e a chegada dos decretos de Pernambuco ao site. A primeira execução agendada depois do push mostra os três.
- A ALEGO gasta 15 min por dia sem trazer arquivo, enquanto o portal não voltar.
- A carga inicial da ALMT ainda usa os 15 min do orçamento: em 2026-11-23, 1.982 arquivos novos.

Conferência no runner em 2026-11-28:

- Cinco execuções agendadas, de 2026-11-24 a 2026-11-28, todas com sucesso: 93, 108, 83, 89 e 82 min.
- O prazo chega a cada passo de coleta (`ETL_PRAZO_JOB`, 150 min depois do início). Nenhuma execução chegou a ele: o corte no prazo segue sem ocorrer no runner.
- Câmara: de 13 a 16 min. Conferência de `contrib`: de 2 min 25 s a 3 min 22 s, contra 7 min antes.
- Os decretos de Pernambuco chegam ao site pela semente desde 2026-11-24.
- A ALEGO segue gastando 15 min por dia sem baixar arquivo. A ALMT ainda usa os 15 min: 10.299 arquivos no cache em 2026-11-27.

### Portal que não completa a conexão e ALEGO na coleta local (ADR-0096, 2026-11-28)

| Frente | Entrega | Estado |
|---|---|---|
| Cliente HTTP | Na terceira conexão seguida sem completar, o host sai do processo, e as requisições seguintes falham na hora | concluída; não validada no runner |
| ALEGO | Fonte na semente da coleta local; o passo no CI só roda sem a semente | concluída; no site desde 2026-12-01 |

Verificação em 2026-11-28:

- No runner, cada arquivo da ALEGO esperava 2 min 46 s (cinco conexões de 30 s e as pausas), e cinco arquivos esgotavam os 15 min. Com o corte, pelas contas, o primeiro arquivo gasta cerca de 1 min 35 s, e os demais falham na hora.
- Da rede do mantenedor, com o coletor do projeto: 1.953 arquivos da ALEGO em 23 min, sem falha.
- `normalize alego` sobre essa coleta: 51.292 lançamentos de verba indenizatória em 43 deputados e 82.400 votos nominais em 42. No site, os blocos da ALEGO saem desatualizados desde 2026-11-08, e o de votos nunca entrou.
- Testes: `ColetaTest` (o host sai na terceira conexão seguida; uma resposta zera a contagem).

Verificação em 2026-11-29:

- A execução agendada do `dados` restaurou a ALEGO pela semente e não publicou. O histórico de deputados da semente veio com 41, e o `publish` barrou a saída de `alego-138` e `alego-831` (ADR-0006).
- A restauração da semente passa a juntar o histórico de deputados do CI e o da semente (`scripts/historico-mesclar.sh`). O histórico do clone agendado recebeu os dois registros.
- Não validado: a publicação dos dois perfis como "Fora de exercício", na execução seguinte.

Verificação em 2026-12-01:

- A execução de 2026-11-30 foi barrada pelo mesmo motivo: a semente ainda era a de 2026-11-29, e o cache do CI já tinha o histórico de 41.
- A execução de 2026-12-01 restaurou a semente de 2026-11-30 e publicou 3.041 perfis. `alego-138` e `alego-831` saem no site como "Fora de exercício".
- Os perfis da ALEGO trazem o bloco de votos: 82.400 votos nominais em 42 deputados. O número contava duas vezes o voto repetido na fonte; o ADR-0142 corrige para 53.609.

## Alerta de coleta parcial (ADR-0107)

Na publicação de 2026-12-03, sete fontes estavam parciais, e nenhuma tinha issue. O alerta só via a fonte sem coleta válida.

| Frente | Entrega | Estado |
|---|---|---|
| Cursor | Campo `parciais`: cada grupo sem atualização, com o número de arquivos, o primeiro erro e a data do dado em uso | concluída |
| Alerta | Issue "coleta parcial: {fonte}" depois de 10 dias sem atualização. A listagem suspeita avisa na primeira execução | concluída |
| Alerta | Lista versionada do que a fonte não entrega, com máximo de arquivos (`scripts/coleta-parcial-conhecida.txt`) | concluída |
| Publicação | Queda de perfis em exercício por cargo e ente, em `_meta/execucao.json`, com issue | concluída |
| Site | "Estado das coletas" mostra desde quando parte dos dados está sem atualização | concluída |

Verificação em 2026-12-03:

- ETL: 542 testes, dois novos (a data do dado em uso no grupo parcial e a queda no relatório da publicação). Site: 29 testes unitários.
- `scripts/alerta-coleta.sh` ensaiado com um `gh` de teste e oito cursores fabricados. Abre issue para o grupo com 14 dias e para a listagem suspeita. Não abre para o grupo com 8 dias, para os grupos da lista versionada, para a fonte com falha nem para o cursor antigo, sem o campo. Fecha a issue da fonte que voltou e mantém a da que segue incompleta.
- Com o máximo da lista menor que o número de arquivos, o alerta volta a valer. A queda já registrada não abre segunda issue.

Conferência no site em 2026-12-03, na publicação das 05:48 UTC (execução 47030475994, 3.041 perfis):

- `execucao.json` traz `parcial_desde` nas fontes parciais e `quedas`, vazio: nenhuma queda de perfis em exercício.
- Três fontes parciais: ALERJ, com 20 arquivos sem atualização desde 2026-11-25; ALRN, com os dois grupos da lista versionada; e Caraguatatuba, com 44 arquivos.
- O alerta conferiu as 50 fontes e não abriu issue: a ALERJ está abaixo dos 10 dias, a ALRN está na lista versionada, e o cursor de Caraguatatuba veio da semente de 2026-12-02, sem o campo.
- A semente de 2026-12-03 já traz o campo: Caraguatatuba está sem atualização desde 2026-11-13. Na execução que a restaurou (47047061179), o alerta abriu a issue #31, "coleta parcial: caraguatatuba".
- "Estado das coletas" mostra "parte dos dados está sem atualização desde 25/11/2026" na ALERJ. É a data da cópia mais antiga em uso. Os erros começaram em 2026-12-02.

Limitações:

- As do ADR-0107. A fonte com erro na normalização segue fora do alerta.

## Alerta de dado parado (ADR-0117)

Os dois defeitos de 2026-12-03 (ADR-0115 e ADR-0116) ficaram meses no ar com a coleta `ok`. O alerta olha o dado publicado, e não a resposta da fonte.

| Frente | Entrega | Estado |
|---|---|---|
| Publicação | `_meta/frescor.json`: por fonte e bloco, a data mais nova, o limite pela história da própria fonte, as datas impossíveis e os avisos | concluída no código |
| Publicação | A despesa e a proposição de data impossível saem sem a data | concluída no código |
| Adaptadores | 18 adaptadores que ligam pelo nome contam, por mês, os nomes sem perfil | concluída no código |
| Alerta | Quatro issues novas: dado parado, datas impossíveis, nomes sem perfil e menos registros | concluída no código |
| Alerta | Lista versionada do que a própria fonte parou de publicar (`scripts/dado-parado-conhecido.txt`) | concluída no código |

Verificação em 2026-12-03:

- ETL com 580 testes verdes, 15 deles novos. Cada um dos 52 defeitos plantados nas regras do alerta derruba algum teste.
- Publicação com o código anterior e com o novo, sobre a mesma cópia de dados: 78 pares de fonte e bloco e 3.998.667 registros. Só mudam o arquivo novo e 56 despesas, que perdem a data impossível: 27 do Senado, 25 da ALEGO, 3 da ALEPE e 1 da Câmara.
- `scripts/alerta-coleta.sh` ensaiado com um `gh` de teste. Abre a issue, não repete, fecha quando o aviso sai e respeita a lista de conhecidos, que volta a valer com outra data. Sem o arquivo, não faz nada. Com a API fora do ar, sai com erro e não abre issue.
- Teste para trás, dia a dia, de 2025-01-01 a 2026-12-03, com os dados do site: o dado parado abriria issue em 13 dos 95 pares. A ALECE seria avisada em 2026-10-01.

Não validado:

- A primeira publicação no CI com o arquivo. O aviso "menos registros" só vale a partir da segunda.
- O aviso "nomes sem perfil" não tem caso real. No teste para trás, desde 2024, ele não abriria nenhuma issue.

Conferido no CI em 2026-12-04:

- O arquivo saiu pela primeira vez na execução 47338242914. Na seguinte, 47345340062, os 94 pares de fonte e bloco trazem a contagem da publicação anterior. Nenhum caiu. As proposições das casas em SAPL sobem com o ADR-0120: a ALPB, de 14.091 para 48.586.
- Os únicos avisos são os dois de dado parado da ALEAC, que estão na lista de conhecidos. Nas duas execuções, o alerta conferiu as 53 fontes e não abriu issue.
- O aviso "nomes sem perfil" segue sem caso real.

Caso conhecido registrado em 2026-12-31: as votações da ALEP.

- A ALEP lista 34 sessões de 2026-10-19 a 2026-12-15 e não publica o arquivo de dados abertos de nenhuma. A API respondeu 404 nas 34, pedidas uma a uma em 2026-12-31. A última sessão com arquivo é a de 2026-10-06.
- O caso entra em `scripts/dado-parado-conhecido.txt`. Ensaio do alerta com um `gh` de teste e o `frescor.json` do site: sem a linha, a issue segue aberta; com a linha, fecha; com outra data na linha, segue aberta.
- Não validado: se houve votação nominal nessas sessões. A pesquisa da página exige reCAPTCHA. A linha diz que falta o arquivo, e não que faltou votação.
- Depois de 2027-03-31, o ano de 2026 fecha na coleta, e essas sessões deixam de ser pedidas. Se a ALEP publicar os arquivos depois disso, a coleta não vê.

Limitações: as do ADR-0117.

## Conferência por amostra com a fonte (ADR-0136)

As conferências anteriores olham o próprio dado. Esta pede de novo à fonte oficial registros já publicados e compara.

| Frente | Entrega | Estado |
|---|---|---|
| ETL | Comando `conferir`: proposições e votos da Câmara, proposições do Senado e matérias das casas em SAPL, oito amostras por tipo | concluída no código |
| Publicação | `_meta/conferencia.json`, validado pelo schema `conferencia`, e a tabela no resumo da execução | concluída no código |
| Alerta | Issue "divergência com a fonte: {tipo}", que não fecha sozinha | concluída no código |

Verificação em 2026-12-14 e 2026-12-20:

- Ensaio local de 2026-12-14 sobre o site publicado na máquina: 24 de 24 amostras iguais à fonte, 6 por tipo.
- O primeiro ensaio deu 15 divergências falsas: a resposta compactada ia para outro arquivo, e a leitura achava os campos vazios. Corrigido antes do commit.
- `scripts/alerta-coleta.sh` ensaiado com um `gh` de teste e um relatório com uma divergência: abre a issue com o registro, o campo e os dois valores.
- Primeira execução no CI em 2026-12-14 (execução 49229119601): `camara-proposicao` 8 de 8 iguais, `camara-voto` 8 de 8 iguais, `sapl-materia` 4 de 8 iguais e 4 indisponíveis (timeout em ALEAC e ALERO; HTTP 403 esperado na ALERR, que vem pela semente), `senado-proposicao` 0 de 8 por timeout geral de `legis.senado.leg.br` naquela execução. Nenhuma divergência.
- Ensaio local de 2026-12-20 sobre a publicação isolada com os dados da máquina: 32 de 32 amostras iguais à fonte oficial (8 de cada um dos quatro tipos, incluindo `senado-proposicao`).

Não validado no CI: `senado-proposicao` numa execução em que `legis.senado.leg.br` responda ao runner.

Limitações: as do ADR-0136.

## Retotalização de Sergipe, alertas e correções de 2026-12-20 (ADR-0138, ADR-0139 e ADR-0140)

- **TSE, Sergipe, eleição de 2026**: o arquivo `consulta_cand_2026_SE.csv` (gerado em 2026-12-20 às 19:30 UTC) traz retotalização em deputado estadual, mantendo 24 eleitos: `260002550765` (Fernandinho Franco, PL) passou de `ELEITO POR MÉDIA` para `SUPLENTE`, e `260002547426` (Linda Brasil, PSOL, já publicada como `alese-568`) passou de `NÃO ELEITO` para `ELEITO POR QP`. Como `tse-260002550765` só tinha o mandato futuro da eleição de 2026, a trava do ADR-0006 bloqueou seis execuções diárias do `dados` de 2026-12-15 a 2026-12-20. Em 2026-12-15, outros 13 perfis `tse-23...` (RR) também sumiram na fonte e voltaram em 2026-12-16. O perfil de Sergipe some com razão e exige liberação única em `ETL_PERMITIR_REMOCAO`, apagando a variável logo depois.
- **Alerta de publicação bloqueada ou parada (ADR-0138)**: `Publicador` passa a gravar `data/publish-bloqueado.json` fora de `data/publicado` quando a trava do ADR-0006 dispara, e `scripts/alerta-coleta.sh` abre `publicação bloqueada` na primeira execução barrada e `publicação parada` após 3 dias sem nova publicação em `_meta/execucao.json`. Verificado em `PublicadorTest` e em seis cenários simulados do script.
- **Orientação do governo (ADR-0139, issues #35 e #36)**: `Orientacao.doGoverno` passa a ler `GOV.` além de `Governo`, e `Senado.java` liga votações com `sequencialVotacao` nulo pela chave única `(data, Sim, Não)`. Ensaio local em pasta isolada sobre os dados reais da máquina: na Câmara, `orientacao_governo` subiu de 579.213 (44,9%) para 1.066.374 (82,7%) em 1.289.485 votos (+487.161); no Senado, `orientacao_governo` subiu de 24.503 (26,0%) para 26.932 (28,6%, +2.429) e `orientacao_partido` subiu de 27.321 para 30.171 (+2.850) em 94.255 votos. No Senado, março a setembro de 2020 seguem sem orientação na API oficial.
- **Vínculo de emendas (ADR-0140)**: o código de autor da CGU só liga a um perfil federal que tenha mandato federal em ao menos um ano das emendas do código. Ensaio local: 47.753 emendas de 941 autores ligadas (264 autores e 3.887 emendas fora); corrigidas as três atribuições erradas de 2019 (`tse-240002539371` de 20 para 0, `cam-220612` de 40 para 22 só em 2024–2026, e `sen-6366` de 7 para 0), preservando códigos que cruzam 2019 e mandato coberto (como `cam-73579`, 44 emendas em 2019 e 2024–2026).
- **Issues #37 (`executivoba`), #33 (`almt`) e `tcesp`**: `dados.ba.gov.br` falhou no runner de 2026-12-04 a 2026-12-20 mas responde HTTP 200 de rede no Brasil (`executivoba` passou à semente local, ADR-0034); na ALMT, a pesquisa de proposições segue redirecionando para `/challenge` (Cloudflare Turnstile, ADR-0124) inclusive de rede no Brasil, e a issue #33 permanece aberta aguardando o pedido de acesso; o `tcesp` oscilou com timeout em 2026-12-18 e 2026-12-20, mas respondeu ok em 15, 16 e 19/12.
- **Publicação de 2026-12-21**: as correções entraram na `main`, e a execução 50826743628, disparada à mão, terminou às 15:12 UTC com 3.095 perfis e 341 rejeições, sem queda. O perfil `tse-260002550765` saiu, e a variável `ETL_PERMITIR_REMOCAO` foi apagada em seguida. As issues #35 e #36 foram fechadas depois da conferência no ar. A semente com `executivoba` foi enviada às 15:32 UTC.
- **Conferência por amostra na mesma execução**: `sapl-materia` com 7 de 8 iguais e 1 indisponível. `camara-proposicao`, `camara-voto` e `senado-proposicao` saíram com 8 de 8 indisponíveis, porque o runner não conectou. Nenhuma divergência.
- **Fontes que não atenderam o runner**: o TSE (HTTP 403) e o Senado (sem conexão) em 17, 18 e 21/12, e a Câmara em 18/12. Os blocos seguem com a cópia anterior. O `tcesp` está parcial desde 13/12, e o `executivoms`, desde 19/12.

## Votações nominais e correções de 2026-12-21 (ADR-0141 a ADR-0144)

O site só mostrava o voto pelo lado da pessoa. Agora cada votação nominal tem a sua página, e juntar os votos expôs três defeitos antigos.

| Frente | Entrega | Estado |
|---|---|---|
| Decretos da Bahia | A última página de cada mês vem do paginador da fonte: de 3.057 para 4.012 decretos (ADR-0141) | concluída |
| ALEGO | O voto que a fonte lista duas vezes conta uma: de 82.400 para 53.609 votos (ADR-0142) | concluída |
| ALRS | O identificador não junta mais duas votações do mesmo projeto no mesmo dia: 36.068 votos em 941 votações (ADR-0142) | concluída |
| Câmara | A votação leva o nome da matéria, e não o do primeiro objeto possível: 3.601 das 3.916 mudam (ADR-0144) | concluída |
| ETL | Um arquivo por votação, uma lista por casa e ano e o índice das casas, cada um com schema (ADR-0143) | concluída |
| Site | Páginas `/votacoes` e `/votacao/{casa}/{id}`, com o caminho a partir do voto no perfil | concluída |

Verificação em 2026-12-21:

- ETL com 681 testes e site com 36 unitários. Navegador: 138 testes no Chromium, no desktop e no celular emulado, e 207 no Firefox, no Safari e no iPhone emulados. Um pulado em cada grupo, nenhuma falha.
- `publish` em pasta isolada, com os dados da coleta local: 17.903 votações de dez casas, 17.955 arquivos e 85 MB. O tempo foi de 4min03s para 4min12s, com a mesma memória.
- Os 1.599.057 votos das votações são os mesmos dos perfis, um a um. Os arquivos de perfil não mudam, fora a data de geração.
- Contra o arquivo oficial da Câmara, 3.915 das 3.916 votações têm todas as contagens iguais. A que falta é de janeiro de 2019, da legislatura anterior.
- Numa prova independente, 491 votações da Câmara citam por extenso uma única matéria na descrição. O site citava a mesma em 134, e passa a citar em 447. As outras 44 têm explicação no ADR.

Publicação (execução 50923533576, no ar em 2026-12-21 às 23:44 UTC):

- 26.729 votações de 16 casas: às do ensaio se somam ALEP, ALEAM, ALERO, ALPB, ALEPI e ALEAC. São 3.095 perfis, sem queda.
- O `publish` levou 11min34s, contra 8min12s antes. O pacote foi de 390 para 437 MB, e o deploy levou 29 s.
- As votações da Câmara, da ALEGO e da ALRS que estavam no ensaio saíram iguais. Na conferência por amostra (ADR-0136), 32 de 32 registros iguais.
- A lista e uma votação de cada casa abriram no navegador sem erro e sem rolagem lateral.
- O alerta abriu a issue #39, "menos registros" na ALEGO. Era a correção do ADR-0142, e a issue foi fechada com a explicação.
- Os 4.012 decretos da Bahia vieram pela semente e saíram na publicação seguinte: 851 no perfil de quem governava em 2022 e 3.161 no do governador atual. A issue #37 fechou sozinha.

Limitações: as dos quatro ADRs.

## Eleitos de 2026 e grafia dos nomes (ADR-0145)

O site já dava a cada eleito o mandato com posse prevista, mas não respondia quem foi eleito em 2026. Agora há uma página com a lista inteira.

| Frente | Entrega | Estado |
|---|---|---|
| ETL | `eleitos/2026.json` e `eleitos/2026.csv`, a partir das candidaturas já ligadas aos perfis, com schema | concluída |
| Site | Página `/eleitos/2026`, com filtros no endereço e contagem por partido e cargo | concluída |
| Site | Bloco "Pelo assunto" na página inicial: eleitos, votações e lado a lado | concluída |
| Nomes | Nome que a fonte escreve todo em maiúsculas sai com iniciais maiúsculas, e a sigla fica em maiúsculas | concluída |
| Contribuições | Os campos saem sempre na mesma ordem no JSON. Antes, a ordem mudava a cada execução | concluída |

Verificação em 2026-12-21:

- ETL com 689 testes e site com 40 unitários. Navegador: 155 testes no Chromium e 233 no Firefox, no Safari e no iPhone emulados, um pulado em cada grupo, nenhuma falha.
- `publish` em pasta isolada, com os dados da coleta local: 1.650 eleitos, iguais aos do arquivo do TSE em cargo, estado, partido e resultado. Fora os nomes, nenhum arquivo que já existia mudou de conteúdo.

Publicação (execução 50929088186, no ar em 2026-12-22 às 00:16 UTC):

- 1.682 eleitos, todas as cadeiras em disputa, sem estado incompleto. A cópia do TSE é a de 2026-12-20: nesta execução, o servidor recusou o runner (HTTP 403).
- 3.095 perfis, sem queda. 269 nomes mudaram de grafia, e só `JHC` segue todo em maiúsculas.
- Na conferência por amostra, a Câmara e o Senado não responderam ao runner: 24 registros sem resposta. Do SAPL, 4 iguais e 4 sem resposta. Nenhuma divergência.

Limitações: as do ADR.

## Orientação dos blocos e composição das casas (ADR-0146 e ADR-0147)

De 2023 a 2026, a maioria dos votos da Câmara saía sem a orientação do partido: quem orientou foi o bloco, e a fonte não diz quais partidos estão nele. E o site não respondia quantas cadeiras cada partido tem em cada casa.

| Frente | Entrega | Estado |
|---|---|---|
| Câmara | A composição de cada bloco, com as datas, vem do serviço antigo da Câmara, e o voto leva a orientação do bloco | concluída |
| ETL | A votação publica a orientação de todas as bancadas que a fonte lista | concluída |
| Site | Seção "Orientação das bancadas" na página da votação | concluída |
| Site | Página `/casas`: cada casa por partido, hoje e nos eleitos de 2026 | concluída |
| Site | No celular, as tabelas fora do perfil deixam de rolar dentro da página | concluída |

Verificação em 2026-12-21 e 2026-12-22:

- ETL com 698 testes e site com 43 unitários. Navegador: 165 testes no Chromium e 248 no Firefox, no Safari e no iPhone emulados, um pulado em cada grupo, nenhuma falha.
- No ensaio, 228.939 votos da Câmara ganharam a orientação do partido, e 103.239 só ganharam o nome do bloco. A cobertura passou de 68,6% para 86,4%. Nenhuma orientação que já existia mudou.

Publicação (execução 50934500330, no ar em 2026-12-22 às 00:53 UTC):

- 3.095 perfis, sem queda. A única mudança no índice foi um deputado que trocou de partido na fonte.
- O serviço dos blocos respondeu ao runner, e a Câmara saiu sem parcial.
- Numa amostra de 45 deputados, os 63.577 votos que também estavam no ensaio saíram iguais.
- As 33 casas foram lidas da página e comparadas com uma contagem feita em outra linguagem: nenhuma diferença.
- Na conferência por amostra, 32 de 32 registros iguais.
- O `publish` levou 9min13s, contra 7min34s na publicação anterior. O pacote passou de 437 para 439 MB.

Limitações: as dos dois ADRs.

## Busca nas votações, votos em comum e ementa (ADR-0148 a ADR-0150)

As listas obrigavam a procurar ano por ano, o lado a lado não dizia como as duas pessoas votaram, e a sigla da proposição não dizia do que se tratava.

| Frente | Entrega | Estado |
|---|---|---|
| Site | "Todos" os anos numa lista só, nas votações e nos registros do perfil, com a soma das despesas filtradas (ADR-0148) | concluída |
| Site | O voto de cada pessoa nas mesmas votações, no lado a lado (ADR-0149) | concluída |
| Câmara | Nome e ementa das matérias votadas pela consulta de proposições, também das anteriores a 2019 (ADR-0150) | concluída |
| ETL | Ementa e página da matéria em cada votação da Câmara, do Senado e da ALESP (ADR-0150) | concluída |
| Site | Ementa na página da votação, nas listas, no perfil e no lado a lado, e na busca (ADR-0150) | concluída |

Verificação em 2026-12-22:

- ETL com 701 testes e site com 44 unitários. Navegador: 195 testes no Chromium e 293 no Firefox, no Safari e no iPhone emulados, um pulado em cada grupo, nenhuma falha.
- Treze buscas e doze pares de pessoas em sete casas deram as mesmas contagens que uma conta feita em outra linguagem.
- No ensaio, têm ementa 3.915 das 3.916 votações da Câmara, as 1.165 do Senado e 7.141 das 7.147 da ALESP. Cada uma foi comparada com o arquivo bruto da fonte.
- Na Câmara, a busca por "saneamento básico" passou de nenhuma para 23 votações, e a por "energia elétrica", de nenhuma para 33.

Publicação (execução 50943778080, no ar em 2026-12-22 às 01:52 UTC):

- 3.095 perfis, os mesmos de antes, e 341 rejeições, sem queda.
- Têm ementa 3.928 das 3.929 votações da Câmara e as 1.171 do Senado. Nenhuma difere do ensaio, e 36 páginas de votação abertas por amostra trazem a mesma ementa da lista.
- Na ALESP, 5.802 de 7.313. As outras esperam o arquivo de proposituras ser baixado de novo, em até uma semana.
- Nenhuma votação da Câmara está sem proposição. Eram 33.
- As telas abrem no site em duas larguras, sem erro no console e sem pedido a terceiros.

Limitações: as dos três ADRs.

## Ementa nas casas do SAPL e na ALEPA (ADR-0151)

Em sete casas a votação só dizia "Veto nº 442 de 2026. Resultado: Rejeitado". No piloto municipal, a de emenda só dizia a folha.

| Frente | Entrega | Estado |
|---|---|---|
| SAPL | Matéria de cada votação da ALPB, da ALERO, da ALEAC, da ALEAM e da ALEPI, pedindo à API só os trechos com matéria votada | concluída |
| Piloto municipal | O mesmo, e a emenda leva o projeto a que está anexada na fonte | concluída |
| ALEPA | Matéria pelo id da proposição, com PEC e PLC desde 2019 | concluída |
| Site | A busca responde pela sigla da matéria escrita por extenso, também na ementa do veto, e o número casa do começo | concluída |

A verificação está no ADR-0151.

Publicação (execução 50950565916, no ar em 2026-12-22 às 03:19 UTC):

- 3.095 perfis, os mesmos de antes.
- Têm ementa todas as votações da ALPB (301), da ALERO (371), da ALEAC (42), da ALEAM (3.397) e da ALEPI (160), 1.134 das 1.135 do piloto municipal e 201 das 203 da ALEPA.
- Doze páginas de votação de cada uma das sete casas trazem a mesma ementa da lista. As 21 buscas do ADR, em dez casas, deram as mesmas contagens que a conta à parte.
- Na ALEPA, o servidor falhou durante a coleta. Uma votação de 2026-12-01 saiu do site e duas ficaram sem ementa. A coleta passou a guardar a página que tem os votos e a pedir de novo a que veio sem eles (atualização do ADR-0131).

Limitações: uma emenda do piloto municipal está anexada a dois projetos e fica sem ementa.

## Todas as casas e lista em CSV (ADR-0152 e ADR-0153)

A busca nas votações era de uma casa por vez, e o resultado de um filtro não saía da tela.

| Frente | Entrega | Estado |
|---|---|---|
| Todas as casas | `/votacoes?casa=todas`, com a casa de cada votação, e a mesma busca a partir de uma casa ou da página inicial | concluída |
| CSV | `Baixar em CSV` nas votações, nos votos de uma votação, nos registros do perfil e nos votos em comum | concluída |

A verificação está nos dois ADRs. Limitações: não há filtro por estado nas votações, e o CSV não foi aberto no Excel.

Publicado na execução diária de 2026-12-22 (50990100059), com 16 casas.

## Tema oficial da matéria (ADR-0154)

Quem queria ver as votações de saúde precisava adivinhar as palavras da ementa. A Câmara e o Senado já classificam a matéria por assunto.

| Frente | Entrega | Estado |
|---|---|---|
| Câmara | Temas de cada matéria votada, também das anteriores a 2019 | concluída |
| Senado | Classe de cada matéria votada e das proposições dos senadores, com as classes de cima | concluída |
| Site | Filtro `Tema` nas votações, nos votos e nas proposições de uma pessoa e no lado a lado, com o que ficou de fora | concluída |
| CSV | Coluna de temas | concluída |

A verificação está no ADR-0154. Limitações: só essas duas casas classificam a matéria votada. A indicação de autoridade e o requerimento ficam sem tema.

Publicado na execução diária de 2026-12-22 (50990100059), com tema em 3.376 das 3.929 votações da Câmara. Falta carregar o Senado: o servidor não respondeu ao runner nessa execução.

## Autoria e votações de cada matéria (ADR-0155)

A página da votação dizia do que trata a matéria, e não de quem ela é nem que houve outras votações dela.

| Frente | Entrega | Estado |
|---|---|---|
| Autoria | Autores da matéria votada na Câmara, no Senado, na ALESP, na ALEPA, na ALPB, na ALERO, na ALEAC, na ALEAM, na ALEPI e no piloto municipal, com o link do perfil | concluída |
| Mesma matéria | Filtro por matéria nas votações, com o link na página da votação e nas proposições dos perfis | concluída |
| Listas | Autores nas votações, nos votos de uma pessoa e no lado a lado, na busca e no CSV | concluída |
| Apensadas | Aviso quando a descrição só cita outra matéria, e o número da matéria ao lado da ementa, da autoria e dos temas | concluída |

A verificação está no ADR-0155. ALEGO, ALEP, ALESC, ALRN, ALRS e ALECE ficaram sem autoria nesta fase e entraram depois (ADR-0163 e ADR-0167). Limitação: a emenda e a proposição apensada levam os autores da matéria principal.

Publicado na execução diária de 2026-12-22 (50990100059). No ar, têm autoria todas as votações da Câmara (3.929) e da ALEPA (203), 7.480 das 7.484 da ALESP, 299 das 301 da ALPB e 1.134 das 1.135 do piloto municipal.

Falta carregar: o Senado tem autoria em 284 das 1.171, e a ALERO, a ALEAC, a ALEAM e a ALEPI, em nenhuma. Os servidores do Senado, da ALERO, da ALEAC, da ALEAM e da ALEPI não responderam ao runner nessa execução. A coleta tenta de novo a cada dia.

Na ALEPA, a página das votações 8888 e 8900, de 2026-12-01, ficou sem os votos na própria fonte durante a coleta de 2026-12-22. Eles voltaram no mesmo dia, e as duas estão no site.


## Sinal do valor e renovação da cota da Câmara (ADR-0157)

A Câmara refez os arquivos da cota e trocou o sinal do valor líquido. A soma de 2026 dos deputados federais saiu negativa na publicação de 2026-12-22, no ar desde as 03:19 UTC.

| Frente | Entrega | Estado |
|---|---|---|
| Sinal | O gasto entra pelo valor absoluto. Só a passagem devolvida fica negativa. O auxílio-moradia, que era subtraído, passa a somar | concluída |
| Repetidos | Todo registro do arquivo conta, como no portal da Câmara. A regra de duplicata tirava 95 | concluída |
| Ano fechado | Renovação uma vez por semana. O arquivo de 2025 estava com parte das passagens | concluída |
| Arquivo incompleto | O que encolhe é recusado, e vale a cópia anterior | concluída |
| Conferência | Oito meses sorteados por execução, comparados com o portal da Câmara (ADR-0158) | concluída |

A verificação está nos ADR-0157 e ADR-0158.

A correção está no ar desde 2026-12-22, 06:08 UTC (50982360239). O número de deputados, de registros e de passagens e as somas são iguais aos dos arquivos da Câmara, de 2019 a 2026. A conferência com o portal roda no CI: na primeira execução, os oito meses sorteados conferem.

Alguns totais do ano seguem menores que os do portal. A causa foi achada em 2026-12-22: o portal não mostra o mês em que o deputado estava fora do exercício, e a passagem devolvida nele fica fora do total. O dado do site está certo (atualização do ADR-0158).


## Página do fornecedor (ADR-0156)

O perfil mostrava a empresa de cada despesa, e não quem mais registrou despesa com ela.

| Frente | Entrega | Estado |
|---|---|---|
| Fornecedor | Página por empresa, com quem registrou despesa, por casa e por ano, os CNPJs, as outras grafias do nome e o cadastro oficial | concluída |
| Busca | `/fornecedores`, por nome ou CNPJ, também a partir da página inicial | concluída |
| Perfil | O CNPJ de cada despesa leva à página da empresa, e ela, aos registros da pessoa | concluída |
| CSV | Uma linha por pessoa, casa e ano | concluída |

A verificação está no ADR-0156. Limitações: só há CNPJ em nove casas, e a despesa de campanha fica fora.

Publicado na execução diária de 2026-12-22 (50990100059), com 78.266 empresas.


## Emendas por lugar (ADR-0159)

O perfil mostrava os valores de cada emenda, e não quem recebeu o dinheiro.

| Frente | Entrega | Estado |
|---|---|---|
| Lugar | Página por município e por governo de estado, com quem propôs, quem recebeu, a soma e o aviso de soma parcial até 2024 | concluída |
| Busca | `/emendas`, por município e por estado, também a partir da página inicial | concluída |
| Emenda | Página por emenda, com os valores, a finalidade no orçamento e todos os recebedores | concluída |
| Perfil | Lista dos lugares que receberam as emendas da pessoa, com o que fica fora | concluída |
| CSV | As três listas | concluída |

A verificação está no ADR-0159. Limitações: até o orçamento de 2024, a maior parte do dinheiro da saúde não tem lugar na fonte, e as emendas de bancada, de comissão e de relator ficam fora.

Publicado em 2026-12-22, 13:13 UTC (51061341389), com 5.597 lugares e 51.950 linhas de emendas de 1.205 autores.

A mesma publicação tirou o CPF que a fonte põe no número do documento de despesa. Eram mais de 90 lançamentos na ALERJ e na ALMG, quase todos de aluguel na primeira, e havia casos em outras casas. No ar, a conferência achou zero na ALERJ, na ALMG, na ALBA, na ALEGO e no Senado.

## Trava da soma de despesas (ADR-0160)

O sinal trocado da cota e o CPF no número do documento foram ao ar sem que nada barrasse.

| Frente | Entrega | Estado |
|---|---|---|
| Somas | Publicação bloqueada quando a soma de uma fonte e ano fica negativa ou perde mais de 20% | concluída |
| Aviso | Issue com as duas somas, no bloqueio e no ano fechado que cresce mais de 50% | concluída |
| CPF | A guarda da publicação confere o número do documento e o nome do fornecedor | concluída |

A verificação está no ADR-0160. Limitações: o erro menor que 20% passa, e uma fonte com defeito segura as outras.

## Reserva da coleta local (ADR-0161)

O Senado e quatro assembleias não responderam ao runner em 5 das 16 coletas completas de 2026-12-10 a 2026-12-22.

| Frente | Entrega | Estado |
|---|---|---|
| Coleta local | As cinco fontes vão no pacote da semente, na pasta `reserva/` | concluída no código |
| CI | A reserva entra no cache antes da coleta, só com o que é mais novo | concluída no código |

A verificação está no ADR-0161. A publicação 51109249752 já restaurou a reserva no CI, com a fonte respondendo.

Em 2026-12-23, a coleta diária (51265732310) rodou com as cinco fontes fora do ar para o runner, e a reserva não ajudou: não havia cópia mais nova. A máquina do mantenedor estava desligada no horário, e o envio do dia só chegou às 14:16 UTC. O site ficou com a coleta de 2026-12-22.
No mesmo dia, a execução 51358712743, disparada só para a Câmara, levou a reserva já enviada: 588 arquivos do Senado, 438 da ALEAM, 220 da ALERO, 48 da ALEAC e 21 da ALEPI. As cinco fontes ficaram em dia no site sem nenhuma coleta delas no CI.
Falta ver uma coleta diária com a fonte fora do ar e a reserva do dia já enviada.

Desde 2026-12-23, o envio que chega depois da execução diária pede ao CI uma publicação sem coleta (ADR-0173). Falta ver o pedido feito pelo agendador num dia de atraso.

De 2026-12-14 a 2026-12-23, sete das 14 coletas completas não completaram a conexão com o Senado e as assembleias do SAPL. Nas 18 coletas completas conferidas de 2026-11-28 a 2026-12-13, isso não aconteceu.
A falha não segue a nuvem nem a região do runner: foram duas nuvens e cinco regiões, e três dessas regiões funcionaram em outros dias do mesmo período.
O horário não explica: caíram seis das dez execuções diárias, por volta das 06:30 UTC, e uma das quatro em outro horário, às 16:49 UTC de 2026-12-23. A região da máquina também não separa os casos (atualização do ADR-0175).
A causa é a máquina que o GitHub sorteia, medida em 16 delas no mesmo minuto. Desde 2026-12-23, a coleta testa a conexão e troca de máquina, até três vezes (ADR-0178).

As issues #50 a #53 (ALEAC, ALEAM, ALEPI e ALERO) vêm da primeira reserva, de 2026-12-22. Ela trouxe só parte das páginas das listas de matérias de 2023 a 2025. As outras páginas ficaram com a cópia do CI, do começo de dezembro. Lista com páginas de datas diferentes renova inteira (ADR-0120), e a renovação caiu num dia sem conexão.
A coleta local de 2026-12-23 refez essas listas inteiras. A contagem confere: 31, 218 e 4 arquivos em três casas. Na ALERO, são 202 no CI e 204 na coleta local. As quatro issues fecharam sozinhas na execução 51358712743.

## Lista de acompanhados (ADR-0162)

| Frente | Entrega | Estado |
|---|---|---|
| Perfil | Botão "Acompanhar", com a lista guardada no navegador | concluída |
| Página | `/acompanhados`: pessoas, registros novos por bloco e os mais recentes de todas | concluída |
| Link | A lista passa de um aparelho a outro por um link | concluída |

Adiado: um arquivo RSS por pessoa. O motivo está no ADR-0162.

## Publicação de 2026-12-22, com o Senado de volta

- A coleta completa 51079018517 trouxe a autoria que faltava desde o ADR-0155. Conferido no ar: Senado, 1.157 de 1.171 votações, com temas em 604; ALEAM, 3.361 de 3.397; ALERO, 367 de 371; ALEAC, 42 de 42; ALEPI, 160 de 160.
- A trava do ADR-0160 gravou as 106 somas de despesas e não barrou nada.

## Autoria na ALRN, na ALESC e na ALRS (ADR-0163)

As três casas passam a ter matéria e autoria na votação. No ar desde a publicação 51109249752, de 2026-12-22: ALRS, 941 de 941 votações com autoria; ALRN, 904 de 905; ALESC, 331 de 331.
ALEGO, ALEP e ALECE entraram depois, pelo ADR-0167.

## Filtro de iniciativa na ALESC (ADR-0177)

O e-Legis devolve a lista da casa inteira quando não conhece a iniciativa do filtro. Quatro perfis de ex-deputados mostravam as mesmas 3.273 proposições. A lista agora só vale quando a página traz marcada a iniciativa pedida.

Verificação em 2026-12-23, com coleta real numa cópia isolada:

- Proposições: de 15.498 para 2.423. Saem 13.092 autorias erradas e entram 17 certas. Os outros 57 deputados ficam iguais.
- `profa-vanessa-da-rosa` tem 5, `daniel-netto-candido`, 2, e `pedraeo-silvestre`, 10. `delegado-egidio` não está no filtro e fica sem o bloco.
- Nenhum nome de votação nem de presença fica sem perfil. Antes, ficavam dois.
- Páginas de proposições: de 1.616 para 310, em cinco minutos. A renovação semanal passava do limite de 22 minutos em 2026-12-16 e em 2026-12-23.
- Listas repetidas nas outras casas: nenhuma, na comparação dos 3.095 perfis no ar.
- No ar desde a publicação 51470612069, de 2026-12-24. A ALECE passou de 61 para 63 votações, com a lista renovada todo dia.

Limitação: as proposições de `delegado-egidio` só aparecem com a autoria nas votações.

## Autoria na ALEP, na ALEGO e na ALECE (ADR-0167)

Eram as três casas que faltavam. A autoria está escrita no texto da própria votação, que a coleta já baixava.

| Casa | Votações | Com autoria |
|---|---|---|
| ALEP | 4.135 | 4.128 |
| ALEGO | 2.334 | 2.053 |
| ALECE | 61 | 60 |

- Na ALEP, 3.318 votações ganham também a matéria, com ementa e link, e a proposição do perfil leva às votações dela.
- A proposição da ALEP passa a citar o endereço dela. O anterior dava erro no navegador.
- No ar desde a publicação 51191959970, de 2026-12-22, com os mesmos números do ensaio. A verificação está no ADR-0167.

Com isso, as 16 casas com votação nominal no site têm autoria.
As sessões da ALEP depois de 2026-10-06 seguem sem dados abertos na fonte.

## Segunda página das votações da ALEPA (atualização do ADR-0087)

A lista mensal de votações mostra 12 por vez e só carrega as outras quando a pessoa rola a tela. A coleta lia as 12 primeiras. Faltavam cinco votações, de 2022 a 2024, e duas de dezembro de 2026 sairiam do site na semana seguinte.

Em 2026-12-22, a coleta passou a ler todas as páginas e a conferir a conta. Se ela não bate, a fonte sai parcial. No ensaio com a fonte, são 217 votações, contra 204 no site.
No ar desde a publicação 51191959970, de 2026-12-22: as cinco votações que faltavam entraram, e são 209. As outras oito são da sessão de 2026-12-16, posterior à última renovação da lista de dezembro. A lista do ano aberto renova uma vez por semana, e a de dezembro renova em 2026-12-23.
As oito entraram na coleta diária de 2026-12-23 (51265732310): são 217 no ar, todas com matéria, ementa e autoria.
Mês com mais de 24 votações ainda não existiu.

Em 2026-12-23, a lista do mês corrente passou a renovar todo dia, e a do mês anterior também, na primeira semana do mês. Antes, a votação levava até uma semana para entrar.

## Mandato anterior na CLDF (ADR-0164)

Doze deputados distritais ganham o mandato de 2019 a 2022, com o período em que o suplente exerceu. No ar desde a publicação 51109249752, de 2026-12-22.
Falta: ALEPE, ALES e ALRS, que não publicam o período de exercício da legislatura anterior.

## Páginas estáticas para a busca e para agentes (ADR-0165)

Até aqui, a busca via um endereço só: toda rota ficava depois de `#`, e o servidor entregava "Carregando o site...".

| Frente | Entrega | Estado |
|---|---|---|
| Endereços | Rotas no caminho (`/politico/{id}`). O link antigo, com `#/`, leva ao endereço novo | concluída |
| Páginas | Um HTML por página, gerado depois do build (`web/paginas`): inicial, perfis, casas, votações, emendas, fornecedores, eleitos de 2026, dados abertos, estado das coletas e documentos | concluída |
| Cabeçalho | Título, descrição, endereço canônico, Open Graph e dados estruturados de cada página. O site os mantém ao trocar de página | concluída |
| Arquivos | `sitemap.xml`, `robots.txt`, `llms.txt`, manifesto, ícones e imagem de prévia | concluída |
| Testes | Unitários do gerador e E2E do HTML servido, do link antigo e da acessibilidade sem JavaScript | concluída |
| Buscadores | Propriedade no Search Console e no Bing, e envio do mapa do site | pendente: passo do mantenedor (`docs/MAINTAINER_CHECKLIST.md`) |

Limitações:

- Votação, emenda, fornecedor, município e detalhe por ano não têm HTML próprio. No GitHub Pages, esses endereços respondem com status 404 e a casca do site: abrem para a pessoa, mas não entram na busca.
- O `robots.txt` só vale na raiz do servidor. No endereço do GitHub Pages do repositório, que fica numa pasta, ele não é lido.
- Entrar na busca leva de dias a semanas, e depende dos passos do mantenedor.

Verificação em 2026-12-22, com o site no ar:

- CI do commit `a6c4e7c` (execução 51119859232): os três jobs passaram.
- Publicação (execução 51122016223): o gerador gravou 3.147 arquivos, com 32,4 MB, em 2,2 s. O mapa do site lista 3.139 endereços.
- A página de um perfil responde 200 no endereço sem extensão. O HTML servido traz o nome no título, a descrição, o endereço canônico, os dados estruturados e o resumo dos registros, sem JavaScript.
- Uma amostra de 79 endereços do mapa respondeu 200, cada um com o canônico igual ao próprio endereço.
- `/casas` e `/eleitos` redirecionam para a pasta e abrem a cópia, com o canônico da página original.
- O link antigo, com `#/`, leva ao endereço novo, com o filtro mantido.
- Rota sem arquivo responde 404 com a casca, e o site abre a página pedida.
- No navegador: um título principal, um bloco de dados estruturados, nenhum erro no console e nenhuma resposta 4xx ou 5xx.

Falta, em ordem de efeito (`docs/planos/SEO_E_AGENTES.md`):

1. Domínio próprio.
2. HTML próprio por votação e por município das emendas.
3. Imagem de prévia por perfil.

## História dos partidos (ADR-0181)

| Frente | Entrega | Estado |
|---|---|---|
| Lista | `/partidos`: 30 partidos registrados, 17 extintos com o destino de cada um e cinco termos da Lei 9.096/1995 | protótipo publicado em 2026-12-24 |
| Partido | `/partidos/{sigla}`: linha do tempo, federação, número e quem exerce cargo hoje | protótipo publicado em 2026-12-24 |
| Ligações | O partido no perfil e na composição das casas leva à página dele | protótipo publicado em 2026-12-24 |

Limitações: a relação do TSE começa em 1995, e a atualização é manual. A sigla de partido extinto no perfil ainda não leva à página.

Fora do escopo: explicação escrita por IA. O motivo está no ADR-0181.

## Apoio a emendas de comissão e de relator (ADR-0186)

| Frente | Entrega | Estado |
|---|---|---|
| Coleta | Os arquivos de apoiamento da CGU, um por orçamento, de 2020 em diante | publicada em 2026-12-24 |
| Pessoa | `/politico/{id}/emendas-apoiadas`, com o que foi apoiado até 2023 à parte | publicada em 2026-12-24 |
| Lugar | `/emendas/{lugar}/comissao-e-relator`, com quem apoiou cada empenho | publicada em 2026-12-24 |

Ensaio com dado real: 58.554 empenhos, 637 de 645 apoiadores com perfil, 48.215 empenhos com lugar.

Limitações: o apoio informado cobre parte das emendas. Emenda de bancada não está na fonte do apoio.

## Fontes parciais em 2026-12-31

Na publicação das 18:19 UTC, 53 fontes saíram `ok` e três, parciais. No mesmo dia, quatro issues de alerta fecharam sozinhas: o tamanho do site (#59), o dado parado das votações da ALEP (#60) e as coletas parciais da ALEP (#63) e da ALESC (#64).

| Fonte | Causa | Encaminhamento |
|---|---|---|
| Câmara, cota | O arquivo de 2026 veio com 141.563 registros, e a cópia anterior tem 185.225. A trava manteve a cópia (ADR-0157) | à espera da fonte: às 18:00 UTC, o arquivo oferecido ainda era o das 06:23 UTC |
| ALMT, perfis, proposições e tramitação | O portal não completa a conexão com o runner | issue #33 aberta; a segunda tentativa é pedida todo dia só por ela, sem resolver |
| ALRN, reuniões e votações | HTTP 500 em sessões antigas: defeito da fonte | segue em `scripts/coleta-parcial-conhecida.txt` |

## Dependências de 2026-12-31 (atualização do ADR-0168)

| Frente | Entrega | Estado |
|---|---|---|
| ETL | Maven Wrapper 3.4.0, com os scripts iguais aos do pacote publicado no Maven Central | concluída |
| Site | Angular 22.3.4, ferramentas do Angular 22.3.2, marked 18.4.4, Playwright 1.66.1 e axe para Playwright 4.14.1 | concluída |
| Dependabot | A versão maior e a menor do TypeScript ficam fora do PR do grupo do site | concluída |

Os dois PRs do Dependabot de 2026-12-29 foram substituídos por commits próprios. O do site trazia também o TypeScript 7.1.2, que o Angular 22.3 não aceita.

Verificação:

- ETL com 932 testes verdes pelo wrapper novo.
- O `package-lock.json` é o do PR, com o TypeScript de volta à versão 6.0.3. São 18 pacotes trocados.
- Site com 151 testes unitários verdes. Os cinco documentos do site saem com o mesmo HTML no marked 18.1.1 e no 18.4.4.
- Playwright, no desktop e no celular: duas rodadas seguidas com 517 testes verdes.

Limitação: a primeira rodada depois de baixar o navegador novo teve 5 falhas de contraste, nas cinco primeiras rotas do tema claro. Elas não se repetiram, e a medição isolada das mesmas páginas não acha violação. A causa não foi provada. A suspeita é a medição com o conteúdo ainda surgindo, no arranque lento do navegador. O CI repete uma vez o teste que falha.

## Conexão recusada na ALESC (atualização do ADR-0092)

| Frente | Entrega | Estado |
|---|---|---|
| Coleta da ALESC | Os portais da ALESC passam pelo teste de conexão antes de cada resolução de endereço, como os da ALERJ | publicada em 2026-12-31 |

A fonte estava parcial desde 2026-12-27, em dez execuções seguidas. Um dos três servidores do portal recusa conexão, e o cliente HTTP só tenta o primeiro endereço. O mesmo valia para os decretos do Executivo de Santa Catarina, que saem de `leis.alesc.sc.gov.br`.

Ensaio com o endereço parado na frente: sem o registro, nenhum arquivo baixado; com o registro, 217 arquivos em 3 minutos, sem falha.

Na execução 53014173801, às 18:10 UTC, a ALESC baixou 186 arquivos em 2 minutos, sem tentativa com falha. Os decretos do Executivo baixaram 10, também sem falha. As duas fontes saíram `ok`, e a issue #64 fechou sozinha. Às 18:36 UTC, o endereço parado ainda recusava conexão.

Limitação: é uma execução só. O registro não diz em que ordem o DNS entregou os endereços nela.

## Perfil publicado com gzip (ADR-0193)

| Frente | Entrega | Estado |
|---|---|---|
| Tamanho do site | O perfil de cada pessoa sai em `politicos/{id}.json.gz`, e o site lê o arquivo compactado | publicada em 2026-12-31 |

O alerta de tamanho abriu em 2026-12-25, com 902 MB. Em 2026-12-31 o site tinha 902,6 MB em 126.948 arquivos. Os 3.095 perfis, sem compactar, eram 247,9 MB.

Ensaio do `publish` numa cópia dos dados locais, com o código de antes e com o de depois, no mesmo relógio:

- 3.659 perfis nas duas publicações. Descompactado, cada perfil é igual ao de antes, byte a byte.
- Os perfis caem de 189,7 MB para 24,3 MB. O maior tem 114 KB.
- Os outros 59.163 arquivos são os mesmos, e só dois mudam. O relatório da execução troca o caminho nas 1.021 rejeições. O `frescor.json` traz as mesmas chaves e valores em outra ordem, o que já acontecia a cada execução.
- Corrigido no mesmo dia: os campos do `frescor.json` saem na ordem dos nomes. Duas publicações dos mesmos dados dão o mesmo arquivo, byte a byte, e só o relatório da execução muda entre elas.
- O gerador fez as 3.659 páginas de perfil, sem aviso. Sobre a publicação antiga, o gerador novo não acha perfil: 3.659 avisos e nenhuma página.
- A conferência por amostra achou e conferiu um registro de cada um dos cinco tipos. O código anterior, sobre a publicação nova, não achava nenhum.

No site: 151 testes e a suíte de ponta a ponta, com 517 testes. O perfil abre com um pedido só, de `application/gzip`. O perfil que não existe segue em "Perfil não encontrado".

Publicação de 2026-12-31, execução 53014173801:

- O site passou de 902,6 MB para 688,0 MB, nos mesmos 126.948 arquivos. A issue do tamanho (#59) fechou sozinha.
- No ar, o perfil compactado responde 200, como `application/gzip`, e o endereço antigo responde 404. O primeiro perfil do índice passou de 60,8 KB para 9,4 KB.
- Num navegador, no desktop e no celular, o perfil abre com um pedido só, sem erro. A página estática aponta o arquivo novo.
- A conferência do site no ar passou nas 16 verificações. O gerador fez 44.653 arquivos, sem aviso.
- A conferência por amostra leu o perfil compactado no CI: 37 de 40 registros iguais à fonte, 3 sem resposta da fonte e nenhuma divergência.

Limitações:

- A publicação local é de 2026-12-14 e não bate mais com o normalizado local. A trava do ADR-0006 barrou o ensaio também com o código anterior. O ensaio partiu sem publicação anterior, e a trava não foi exercitada. No CI, ela rodou sobre a publicação anterior e passou.
- O gerador de páginas só avisa quando um perfil do índice não tem arquivo. Quem barra o site sem perfis é a conferência depois do deploy.

## Custo do mandato (ADR-0192)

| Frente | Entrega | Estado |
|---|---|---|
| Custo do mandato | Página por deputado federal e senador com subsídio, gabinete, moradia e gastos fora da cota | publicada em 2026-12-25 |

Conferido no ar em 2026-12-31: têm a página os 513 deputados federais e os 81 senadores em exercício, e 925 perfis ao todo. A coleta de 2026-12-25 deixou 219 páginas da Câmara para depois, por tempo. As coletas seguintes completaram.

Conferido com a fonte, por amostra: a verba de gabinete de 2023 de um deputado, mês a mês, e os gastos, os benefícios e o pessoal de 2019 de um senador.

Limitações: não há total. A leitura da Câmara depende do HTML da página. Plano de saúde e aposentadoria ficam de fora.

Virada do ano, conferida em 2026-12-31 (atualização do ADR-0192):

- O Senado responde 2027 com 200, sem pessoal, com "Não utilizou" nos dois benefícios e com os valores em zero. Na publicação de 2027-01-01, essa resposta viraria uma linha de 2027 no custo dos 81 senadores. Em 2026, 74 deles usam o auxílio-moradia ou o imóvel funcional.
- Corrigido: o ano sem pessoal, sem benefício em uso e sem valor não é publicado. Ele entra quando o Senado tiver dado.
- Ensaio com 603 respostas reais: as 81 de 2027 ficam de fora, e os 522 anos publicados seguem lidos, 473 deles iguais ao publicado. Os outros 49 são de 2026, que a fonte mudou depois da captura. ETL com 933 testes, um novo.
- A Câmara responde HTTP 500 para `?ano=2027`. Não validado: o que ela responde ao ano corrente em janeiro. Se o erro seguir, o grupo `custo` fica parcial, com um pedido por deputado em exercício a cada coleta.
- Não validado no CI: a mudança do Senado entra na coleta agendada de 2027-01-01.

## O que o site tem de cada casa (ADR-0191)

| Frente | Entrega | Estado |
|---|---|---|
| Casas | Tabela por casa com os dados que o site tem e os anos de cada um | publicada em 2026-12-25 |

Limitações: os anos são os extremos, e não dizem se cada ano está completo. A tabela não diz o motivo da falta, que está em Fontes.

## Contexto para quem consulta (ADR-0190)

| Frente | Entrega | Estado |
|---|---|---|
| Como funciona | Página com votação nominal, quóruns, tipos de matéria, urgência, destaque e veto, com o artigo de cada regra | publicada em 2026-12-25 |
| Partidos | As regras sobre partidos de 1937 a 1995, com o texto oficial de cada uma | publicada em 2026-12-25 |

Limitações: as regras de votação são as da Constituição e da Câmara. O Senado e as demais casas ficam sem resumo. A lista de partidos anteriores a 1965 fica fora.

## Discursos na votação (ADR-0189)

| Frente | Entrega | Estado |
|---|---|---|
| Votação | Discursos do dia que citam a matéria, separados pelo voto de quem falou, na Câmara e no Senado | publicada em 2026-12-25 |

Limitações: a ligação depende do resumo oficial. Uma fala pode ser de outra votação da mesma matéria no dia. Assembleias e câmaras municipais ficam fora.

## Prévia dos links compartilhados (ADR-0188)

| Frente | Entrega | Estado |
|---|---|---|
| Páginas curtas | Votação, lugar das emendas, município de "Quem me representa", votos e apoio de cada pessoa | publicada em 2026-12-25 |

Com o dado real: 34.217 arquivos, 128 MB de HTML, 34.209 endereços no mapa do site.

Limitações: imagem única para todas as páginas. Domínio próprio depende do mantenedor.

## Emendas de bancada e totais das coletivas (ADR-0187)

| Frente | Entrega | Estado |
|---|---|---|
| Lugar | `/emendas/{lugar}/bancada`, com de qual bancada veio e quem recebeu | publicada em 2026-12-25 |
| Totais | `/emendas/coletivas`: os três tipos, por bancada e por comissão, em cada orçamento | publicada em 2026-12-25 |

Limitações: o arquivo não diz quem, na bancada, indicou o gasto. Falta a lista de quem recebeu de cada emenda de comissão.

## Quem me representa (ADR-0185)

| Frente | Entrega | Estado |
|---|---|---|
| Busca | `/representantes`: o município pelo nome, ou o estado | publicada em 2026-12-24 |
| Lugar | `/representantes/{lugar}`: quem está no cargo no município, no estado, no Congresso e na Presidência | publicada em 2026-12-24 |
| HTML próprio | Os 27 estados, no mapa do site | publicada em 2026-12-24 |

Limitações: prefeito e vereadores só em quatro municípios. O município não tem HTML próprio.

## Balanço do mandato (ADR-0184)

| Frente | Entrega | Estado |
|---|---|---|
| Mandato | `/politico/{id}/mandato/{início}`: participação em votações, votos no texto principal, projetos que viraram norma, despesas e emendas, pelas datas do mandato | publicada em 2026-12-24 |
| Perfil | O link "Balanço do mandato" leva ao mandato mais recente | publicada em 2026-12-24 |

Limitações: só parlamentar. Nas assembleias e nas câmaras municipais, a página leva às listas do ano, sem separar o texto principal nem o que virou lei.

## Até onde foi cada projeto (ADR-0183)

| Frente | Entrega | Estado |
|---|---|---|
| Dado | Campos `destino`, `norma` e `autores_total` nos projetos da Câmara e do Senado | publicada em 2026-12-24 |
| Proposições de uma pessoa | Filtro "Até onde foi", com a escolha no endereço (`?destino=norma`), no CSV e no link do perfil. A linha diz a norma, quantos são os autores e quem só assinou em apoio | publicada em 2026-12-24 |

Limitações: na Câmara, só 93 dos 661 projetos que viraram norma trazem o nome dela. O site não conta projetos aprovados por pessoa (ADR-0155).

## O que foi votado (ADR-0182)

| Frente | Entrega | Estado |
|---|---|---|
| Dado | Campo `objeto` nas votações da Câmara e do Senado: texto principal, destaque ou emenda, requerimento, parecer em comissão, indicação de autoridade ou outra decisão | concluída e publicada em 2026-12-24 |
| Votos de uma pessoa | Filtro "O que foi votado", com a escolha no endereço (`?objeto=texto`), no CSV e no link do perfil | concluída e publicada em 2026-12-24 |
| Votações e lado a lado | O mesmo filtro. A página da votação explica a classe | concluída e publicada em 2026-12-24 |

Na publicação de 2026-12-24 das 21:39 UTC, têm o campo 3.885 das 3.931 votações da Câmara e 1.108 das 1.171 do Senado.

Limitações: 46 votações da Câmara e 63 do Senado ficam sem classificação, porque a descrição não diz o que se votou. As outras casas não têm o campo.

## Filtro de voto (ADR-0180)

| Frente | Entrega | Estado |
|---|---|---|
| Votos de uma pessoa | Filtro "Voto", com a escolha no endereço (`?voto=Sim`) e no nome do CSV | concluída, publicada em 2026-12-24 |
| Perfil | Cada voto do resumo leva à lista filtrada | concluída, publicada em 2026-12-24 |

Corrigido em 2026-12-24: com filtro no endereço, o leitor de tela ouvia "0 registros encontrados" antes de a lista chegar. Valia para os votos, as emendas de um lugar e o destino das emendas.

O filtro só do voto no texto principal, adiado no ADR-0180, entrou pelo ADR-0182.

## Angular 22, segunda coleta, troca de máquina e decretos do RN por HTTPS (ADR-0174 a ADR-0176, ADR-0178 e ADR-0179)

| Frente | Entrega | Estado |
|---|---|---|
| Site | Angular 22.3 e TypeScript 6.0. Os 25 alertas de dependência foram a zero (ADR-0174) | concluída |
| Dependências | Maven 3.10.3, Jackson 3.3.1, validador de JSON Schema 3.0.9 e ações `setup-java` e `setup-node`. Dez PRs do Dependabot fechados: dois incorporados e oito substituídos | concluída |
| Coleta | Workflow `segunda-coleta`: às 14:23 UTC, pede ao `dados` só as fontes que ficaram sem conexão no dia (ADR-0175) | concluída |
| Coleta | Teste de conexão antes da coleta e troca de máquina, até três (ADR-0178) | concluída; a troca foi vista em ensaio, com máquina real, e falta vê-la numa coleta |
| Coleta | TSE no teste de conexão e na segunda coleta: a recusa dele (HTTP 403) também depende da máquina (atualização do ADR-0178) | concluída |
| Coleta | Registros manuais (`contrib`) conferidos em paralelo por portal, sem repetir endereço (ADR-0179) | concluída |
| Rio Grande do Norte | Decretos pelo portal com HTTPS: 4.864, com 120 que o acervo antigo não tinha (ADR-0176) | concluída |
| ALERJ | Lista e perfis com o cookie que o portal passou a exigir (atualização do ADR-0018) | concluída |
| ALEP | Proposições por HTTPS | sem alternativa: o único endereço válido exige reCAPTCHA, que o projeto não contorna |

Verificação em 2026-12-23:

- Testes: 797 do ETL e 110 unitários do site. E2E com acessibilidade: 375 em Chromium, em tela de computador e de celular, e 563 em Firefox, WebKit e iPhone.
- CI do commit `03caf0e` (execução 51376891608): três jobs verdes.
- Primeira execução real do `segunda-coleta` (51376096537), disparada à mão: esperou a publicação em curso terminar e pediu oito fontes ao `dados`.
- Publicação pedida por ela (51377678020), em 23 minutos. Sete das oito fontes voltaram ao status `ok`: Presidência, agenda da Presidência, TCE-SP, ALEAL e os governos de Goiás, de Mato Grosso do Sul e do Acre.
- A oitava, a ALMT, conectou, mas respondeu com a página de verificação de acesso, já conhecida (ADR-0124). Ela segue `parcial`, com a cópia anterior.
- Site no ar com o Angular 22: conferência do deploy com 16 de 16, parte estática com 10 de 10, três navegadores com 25 de 25 e roteiro geral com 61 de 61.
- Coleta completa do commit `19c5ff3` (51385634178), às 16:45 UTC, com a ação `upload-pages-artifact` 5.0.1: publicou e passou nas mesmas conferências. Ficou sem conexão com 13 portais, e as fontes deles seguiram com as cópias do mesmo dia.
- Troca de máquina (ADR-0178): sete ensaios no GitHub, num ramo à parte. No que usou o teste real, a primeira máquina alcançou 5 de 15 portais, e a coleta passou para a segunda, que alcançou os 15.
- Primeira publicação com o teste (51466866623), do commit `923a5b4`, com seis fontes: a primeira máquina alcançou 7 de 7 portais, as outras duas foram puladas, e as seis fontes ficaram `ok`. Conferência do deploy com 16 de 16, parte estática com 10 de 10, três navegadores com 15 de 15 cada e roteiro geral com 61 de 61.
- Alertas abertos de dependência e de análise de código: zero.
- Publicação do commit `82ee830` (51480090529), em 2026-12-24, com a coleta local do dia. TSE: 4 arquivos baixados, sem recusa. `contrib`: 88 de 88 links conferidos em 2 minutos, com 13 sem resposta e nenhum quebrado. As duas fontes voltaram a `ok`. O site passou nas mesmas conferências, com 16, 10, 15 em cada navegador e 61.
- Decretos do Rio Grande do Norte: os 4.864 estão no ar desde essa publicação.
- Fontes fora do normal depois dela: três de 56, todas `parcial`. ALMT (ADR-0124), ALRN (HTTP 500 da fonte) e ALBA (um arquivo de presença veio sem dado, e vale a cópia anterior).
- ALBA: era alarme falso, e o critério está corrigido no código (atualização do ADR-0131). A página de 2026 que não renovava lista só sessões especiais, sem presença. A fonte voltou a `ok` na execução agendada de 2026-12-24.
- Execução agendada de 2026-12-24 (51526392491), às 06:25 UTC, a primeira com o teste de conexão: a primeira máquina alcançou 16 de 16 portais, e as outras duas foram puladas. São 3.095 perfis, nenhum a menos. ALBA, ALESC, TSE e `contrib` estão `ok`.
- Fontes fora do normal nela: quatro de 56, todas `parcial`. ALMT e ALRN seguem pelas causas já conhecidas. As outras duas são novas:
  - ALERJ: o portal passou a exigir cookie, e 11 perfis ficaram com a cópia anterior. Corrigido (atualização do ADR-0018). A coleta real, numa pasta vazia, trouxe a lista e os 70 perfis. Na publicação do commit `a98f6e0` (51597554436), às 13:45 UTC, a fonte voltou a `ok`, com os mesmos 3.095 perfis e a conferência do deploy com 16 de 16.
  - Câmara: o arquivo da cota de 2026 veio com 140.015 registros, contra 184.525 da cópia anterior. A trava recusou o arquivo, e vale a cópia (ADR-0157). Às 13:34 UTC, a fonte seguia com o arquivo incompleto.

Limitações:

- A primeira execução agendada do `segunda-coleta` (51604387821), em 2026-12-24 às 14:26 UTC, não achou fonte sem conexão e não pediu nada. O pedido ao `dados` só foi visto pelo disparo manual.
- As três máquinas da coleta e as três da segunda coleta podem ficar sem conexão no mesmo dia. Nesse caso, o site fica com a última cópia válida.
- Os componentes do site declaram a detecção de mudança `Eager`, o padrão antigo. A troca para `OnPush` pede verificação própria.
- 84 decretos do Rio Grande do Norte seguem com o link do acervo antigo, em HTTP: um não está no portal, e os outros estão lá sem ementa.

## Segurança do deploy, fase 0 (ADR-0168 a ADR-0172)

O plano está em `docs/planos/SEGURANCA_DO_DEPLOY.md`.
A fase 0 endurece o que já existe, sem domínio e sem custo.
As fases 1 (domínio próprio e borda), 2 (origem própria) e 3 (verificação contínua e roteiro de incidente) não começaram.

| Frente | Entrega | Estado |
|---|---|---|
| Repositório | Relato privado de vulnerabilidade, varredura de segredos com bloqueio de push, alertas e correções do Dependabot, análise de código e política de ações só do GitHub, com SHA obrigatório (ADR-0168) | concluída |
| Dependências | `dependabot.yml`, scripts de instalação do npm desligados, idade mínima de sete dias e hash da distribuição do Maven (ADR-0168) | concluída |
| Workflows | actionlint e zizmor no CI, limite de tempo nos jobs e motivo em cada permissão (ADR-0168) | concluída |
| Deploy | O `dados` só coleta e só publica o commit que passou no CI (ADR-0169) | concluída |
| Site sem segredo | O site é montado num job sem segredo e sem os dados brutos (ADR-0169) | concluída |
| Depois do deploy | Conferência do site no ar, medida do tamanho, alertas com o rótulo `site` e workflow `reverter` (ADR-0169) | concluída |
| Coleta | Certificado de toda conexão HTTPS validado pela JDK, com cinco intermediários embarcados e nenhuma exceção (ADR-0170) | concluída |
| Texto | Filtro único de caractere invisível na gravação, na guarda de dado pessoal, no CSV e na conferência (ADR-0171) | concluída |
| Agentes | Regras no `AGENTS.md` e aviso no `llms.txt` (ADR-0171) | concluída |
| Navegador | `object-src 'none'` e Trusted Types na política de conteúdo (ADR-0172) | concluída |
| XML | Teste que impede a volta de DTD e de entidade externa nos quatro leitores | concluída |

Limitações:

- Os segredos do cache, da semente e do túnel são do repositório, e não de um ambiente restrito à `main`.
- O push direto na `main` continua. O que mudou é que o `dados` não publica o commit sem o CI verde.
- Uma fonte é lida por HTTP, sem TLS: a API de proposições da ALEP. Os decretos do Rio Grande do Norte passaram para HTTPS (ADR-0176).
- Os intermediários embarcados vencem, o primeiro em 2027-11-02. O certificado de `dool.egba.ba.gov.br` vence em 2027-01-05: se a renovação trocar de autoridade, a fonte fica parcial até o intermediário novo entrar.
- A validação de certificado ainda não alcançou no runner toda fonte: a que fica sem conexão não chega a mostrar o certificado. O log da coleta diz o host recusado, na linha `tls: certificado recusado`.
- O actionlint roda sem o shellcheck: o script dentro de `run` não é analisado.
- O commit com `[skip ci]` fecha o portão do deploy. A execução do `dados` fora da `main` abre o alerta de site não publicado.
- Não há cabeçalho de segurança por HTTP: o GitHub Pages não deixa configurar. `frame-ancestors` e os demais ficam para a fase 1.
- O estilo segue com `'unsafe-inline'`, e o hash dos pacotes no HTML não entrou (ADR-0172).
- Os testes de Firefox e WebKit rodam fora do CI.
- O cache e a semente usam cifra sem autenticação do conteúdo. A troca fica para a fase 3.
- Não há `security.txt`: o arquivo só vale na raiz do domínio.

Passos do mantenedor (`docs/MAINTAINER_CHECKLIST.md`):

1. Proteger a conta: chave física ou passkey, códigos de recuperação e revisão de tokens, chaves e aplicativos.
2. Decidir se toda mudança passa a entrar por PR.
3. Mover os segredos para um ambiente restrito à `main`.
4. Instalar o gitleaks na máquina de trabalho.
5. Escolher o domínio, que abre a fase 1.

Verificação com o site no ar, em 2026-12-22 e 2026-12-23:

- CI do commit `621e39d` (execução 51195274115): três jobs verdes, com o actionlint e o zizmor no runner. Os dois alertas da análise de código fecharam.
- Primeira publicação pelos cinco jobs (execução 51195420144, `fonte=contrib`): o portão esperou 4 minutos pelo CI do commit, e a conferência deu 16 de 16.
- Primeira coleta completa (execução 51265732310, agendada): 98 minutos, com 16 de 16 na conferência. O site montado tem 83.792 arquivos e 747 MB. O alerta dispara em 900 MB.
- Certificado: nessa coleta, 20 fontes baixaram 3.096 arquivos, e nenhum certificado foi recusado. Entre elas está a ALERJ, que depende de um intermediário embarcado.
- Quinze fontes ficaram sem conexão com aquele runner. Quase o mesmo grupo já caía antes da mudança, como em 2026-12-18.
- Câmara: era uma das quinze. Em outro runner (execução 51358712743, `fonte=camara`), ela baixou 1.951 arquivos sem falha e sem certificado recusado.
- Site no ar: a política com Trusted Types está nas páginas servidas. Dezesseis páginas abrem sem violação e sem erro de console no Chromium, no Firefox e no WebKit. O HTML por texto cru é recusado nos três.
- Texto: os 75 arquivos JSON da amostra saem limpos, entre eles quatro que tinham caractere invisível na véspera.
- `reverter` (execuções 51359114184 e 51359429685): o site voltou para a publicação da véspera e depois para a mais nova. Cada troca levou 1 min 15 s, com 16 de 16 conferências.
- Um 503 passageiro do GitHub Pages apareceu durante a verificação. A conferência passou a tentar cada busca três vezes (ADR-0169).
- Alertas de dependência abertos: 25, todos em ferramenta de build. Nenhum é crítico. Foram a zero em 2026-12-23, com o Angular 22 (ADR-0174).

## Cache cifrado e padrões de privacidade no CI (ADR-0061 e ADR-0069)

O workflow já cifrava o cache quando há o segredo `CACHE_CHAVE`, e o CI já lia o segredo `PRIVACY_PATTERNS`. Nenhum dos dois estava cadastrado.

| Frente | Entrega | Estado |
|---|---|---|
| Cache | Troca da chave com `CACHE_CHAVE_NOVA`, sem precisar da antiga. O pacote só vale se o resultado é um gzip íntegro | concluída |
| Parada | A conferência da restauração roda sempre que o pacote cifrado não abre. Com a chave cadastrada, o cache em claro não serve de reserva | concluída |
| Caminhos | A conferência dos caminhos do cache e da semente lê a lista inteira: com `grep -q` e `pipefail`, um caminho inesperado no começo de uma lista longa podia passar | concluída |
| Segredo | `CACHE_CHAVE`, gerado por `openssl` e enviado ao GitHub sem passar por arquivo nem tela | cadastrado em 2026-12-03 |
| Segredo | `PRIVACY_PATTERNS`, com os padrões do arquivo local | cadastrado em 2026-12-03 |
| Documentação | Cadastro e troca dos segredos no `MAINTAINER_CHECKLIST.md` | concluída |

Verificação em 2026-12-03:

- Scripts ensaiados com um `gh` de teste, em doze casos: gravação e leitura com a chave, as três etapas da troca, troca concluída cedo demais, sem chave, sem pacote e pacote com caminho inesperado; e, na conferência, primeira execução com a chave, restauração que falhou, repositório sem cache e cache em claro restaurado.
- O OpenSSL com a chave errada termina sem erro em parte dos casos. Por isso, o gzip é conferido.
- O CI leu o segredo dos padrões e não encontrou nenhum no repositório.
- Primeira execução com a chave (47047061179): partiu do cache em claro, passou pela conferência e gravou só o pacote cifrado, de 1.247 MB. O cache em claro tinha 1.110 MB. Empacotar e cifrar leva 47 s.
- Segunda execução (47049239032): restaurou o pacote cifrado em 55 s, sem a reserva em claro.

Limitações:

- A chave existe só no segredo do repositório. Se o segredo for apagado, o cache cifrado não abre mais, e a coleta para até alguém apagar os caches e recomeçar do zero.
- Os caches em claro anteriores a 2026-12-03 seguem no repositório até o GitHub os remover, por desuso ou por espaço.

### Poda do cache (ADR-0133, 2026-12-13)

- Em 2026-12-13, os caches somavam 11,46 GB, acima do limite de 10 GB do GitHub: nove pacotes cifrados de cerca de 1,2 GB, sem nenhum apagado.
- O job `poda-cache` roda depois da coleta com sucesso e mantém os 4 pacotes mais novos. Só ele escreve nos caches.
- Simulado com a lista do dia: apagaria os cinco pacotes de 2026-12-08 a 2026-12-11 07:27 UTC e manteria os quatro seguintes.
- Tempo do job: as execuções agendadas de 2026-12-12 e 2026-12-13 levaram 70 e 61 min, para um limite de 180.

## Fontes parciais em 2026-12-10

Na publicação de 2026-12-10, quatro fontes saíram parciais. A ALMT saiu `ok`, com dado errado. Diagnóstico de cada uma:

| Fonte | Causa | Encaminhamento |
|---|---|---|
| ALMT, proposições e tramitação | O portal responde com a página de um desafio, e a coleta a guardava sem falha | corrigido no código (ADR-0124); a fonte fica parcial enquanto o desafio durar |
| ALBA, verbas, e ALRS, proposições | Um arquivo de cada, na coleta local de 2026-12-09: a máquina entrou em repouso no meio da coleta, e o download em curso terminou com `closed` | as duas saíram `ok` na coleta local de 2026-12-10 |
| ALRN, presença | HTTP 500 em sessões antigas: defeito da fonte | segue em `scripts/coleta-parcial-conhecida.txt` |
| Caraguatatuba, sistema legislativo | O servidor da Câmara não aceita conexão | issue #31 aberta, à espera da fonte |

- ALBA e ALRS: a coleta local de 2026-12-09 começou às 04:40 UTC e terminou às 13:23 UTC, e os passos somam cerca de 80 min. O resto é repouso da máquina, a limitação que o ADR-0034 registra. Falharam `verbas/2026-78.html`, da ALBA, e `proposicoes/2149.html`, da ALRS. As cópias em uso eram de 2026-12-02, a data que o site mostrava.
- ALBA e ALRS: na coleta local de 2026-12-10, das 12:13 às 12:40 UTC, os dois arquivos foram baixados. As duas fontes saíram `ok`, sem grupo parcial, e a semente foi enviada.
- Caraguatatuba: reconferido em 2026-12-10. O sistema segue sem aceitar conexão da rede do mantenedor, em HTTPS e em HTTP. O grupo `sagl` segue com 44 arquivos sem atualização desde 2026-11-13.

- ALBA e ALRS: `ok` no site, na publicação de 2026-12-10 da execução disparada à mão, com a semente de 12:30 UTC.

Reconferido em 2026-12-12:

- Caraguatatuba: o sistema legislativo voltou a responder. A coleta local das 16:03 UTC baixou 46 arquivos, sem falha. No site, a fonte está `ok`, e as proposições foram de 3.859 para 3.917 registros, com o mais novo de 2026-12-09. A issue #31 fechou sozinha.
- ALMT: o desafio segue. Com o User-Agent do projeto, a página da tramitação redireciona para `/challenge`, e a lista de deputados responde. No CI, na execução agendada, o portal nem completou a conexão. A issue #33 segue aberta, e o caminho é o pedido de acesso (ADR-0124). O canal foi achado: o formulário do SIC da Assembleia, que exige conta no portal. O envio fica com o mantenedor (`docs/PEDIDOS_DE_ACESSO.md`).

## Fontes parciais em 2026-12-03

Depois do alerta de coleta parcial (ADR-0107), três fontes seguiam parciais. Diagnóstico de cada uma:

| Fonte | Causa | Encaminhamento |
|---|---|---|
| ALERJ, verba de gabinete | O DOCIGP mudou a API: recusa `Accept: application/json` e tirou os lançamentos da lista de meses | corrigido no código (ADR-0112) |
| ALRN, presença e votações | HTTP 500 em sessões antigas, com qualquer `Accept`: defeito da fonte | segue em `scripts/coleta-parcial-conhecida.txt` |
| Caraguatatuba, sistema legislativo | O servidor da Câmara não aceita conexão | issue #31 aberta, à espera da fonte |

- Caraguatatuba: `sistema.camaracaragua.sp.gov.br` não aceitou conexão de oito sondas do Globalping (seis no Brasil e duas nos EUA) nem da rede do mantenedor. O portal da Câmara embute o sistema por um proxy, que recebe HTTP 500 depois de 30 s. A última resposta foi em 2026-11-14, às 00:32 UTC.
- Caraguatatuba: não foi achado aviso oficial sobre a queda nem outra fonte com as matérias. A fonte não entra na lista de conhecidas: ela pode voltar, e a issue fecha sozinha.
- Caraguatatuba: o portal anuncia para 2026-12-03 a eleição da Mesa de 2027 e 2028. Ela viria pelo sistema parado. O portal tem a página `/vereadores/mesa-diretora`, não avaliada como fonte.
- Caraguatatuba: reconferido em 2026-12-06. O sistema segue sem aceitar conexão da rede do mantenedor, em HTTPS e em HTTP. No site, o grupo `sagl` segue com 44 arquivos sem atualização desde 2026-11-13, e a issue #31 segue aberta.

### Formato novo do DOCIGP (ADR-0112)

| Frente | Entrega | Estado |
|---|---|---|
| Código | Verba de gabinete em classe própria, `AlerjDespesas`, com o mesmo resultado nos 70 perfis | concluída |
| Coleta | Lista de meses e lançamentos só do mês que mudou, a partir da cópia antiga | concluída no código |
| Proteção | Página fora do formato, vazia ou sem um campo não troca a cópia. Lista incompleta não tira mês | concluída |

Verificação em 2026-12-03:

- Ensaio pelo ETL sobre a cópia de 2026-11-23: 390 páginas do DOCIGP em 7 min, sem falha, e status `ok`. As 70 listas de meses vieram completas. Foram pedidos 51 meses, com 485 lançamentos.
- De 31.377 para 31.800 despesas, nos mesmos 70 deputados. Saem dois meses que a fonte tirou da lista, de dois deputados.
- Os cinco meses que mudaram foram comparados com a cópia antiga: três lançamentos novos, um valor corrigido e nenhum outro campo diferente.
- O servidor parou de aceitar conexão minutos depois, para todas as redes testadas, e voltou em cinco minutos. A segunda execução saiu parcial, e o bloco de despesas saiu igual. A terceira, com o servidor de volta, pediu 67 páginas em 2 min e saiu `ok`.
- ETL com 556 testes verdes, cinco deles novos. Cada um dos 14 defeitos plantados nas regras novas derruba algum teste.
- Primeira execução no runner (47119460274): `fetch alerj` em 14 min, 424 arquivos baixados e nenhuma tentativa com falha. Na fonte, 302 páginas de meses e 73 de lançamentos.
- No site, na publicação de 2026-12-03, às 14:11 UTC: `alerj` com status `ok`, sem parciais, e 31.800 lançamentos em 70 perfis, R$ 67.551.195,06. O `publish` saiu com 3.041 perfis e sem queda.

### `robots.txt` (ADR-0113)

- Auditoria de 81 servidores e 73.427 URLs dos cursores publicados: oito servidores restringem algo que o projeto coleta. O ADR traz a tabela.
- Decisão do mantenedor, de 2026-12-03: o `robots.txt` não impede a leitura de dado público oficial nas fontes já coletadas. Login, CAPTCHA, desafio e bloqueio do servidor seguem sem contorno.
- O SISCAM de Paulínia segue fora, à espera de decisão própria.

## Portal de dados abertos da ALESP (ADR-0094)

Feito em 2026-11-28. Os dados de São Paulo estavam parados no site desde a captura de 2026-11-12.

| Frente | Entrega | Estado |
|---|---|---|
| Causa | O repositório anterior responde 503 desde 2026-11-17. A ALESP publica os arquivos num portal novo, com outros nomes de campo | conferida |
| Leitor | `etl.Xml`: leitura em fluxo e recorte para o cache, compactado. O recorte sem registro falha e deixa a cópia anterior | concluída |
| ALESP | Despesas, votos em comissão e proposições pelos arquivos novos, com a matrícula do deputado em cada um | concluída; coletada no runner em 2026-11-28 |
| Governo de São Paulo | Decretos, leis e leis complementares pelo arquivo novo de normas, cada norma uma vez | concluída; coletada no runner em 2026-11-28 |
| Catálogo | `sp-legislacao`, citada nos atos publicados, entra em `contrib/fontes.yaml` | concluída |
| Transição | Sem o arquivo novo no cache, a normalização lia a cópia do repositório anterior | encerrada em 2026-11-28: a leitura do formato antigo saiu do código |

Verificação em 2026-11-28:

- Coleta real, da rede do mantenedor: `fetch alesp` com 164 arquivos em 2 min 39 s; `fetch executivosp` com 7 arquivos em 35 s. Dos 588 MB baixados, o cache guarda 12 MB.
- Despesas: 103.763 lançamentos, R$ 157.607.229,52, em 141 deputados. Em 138, contagem e valor iguais aos do site. Os outros 3 ganham 6 lançamentos que a chave anterior fundia.
- Votos em comissão: 57.097 em 129 deputados. 55.383 são os mesmos do site, com a mesma data, 1.714 são novos e 2.402 saem, porque o arquivo novo só traz voto sobre propositura.
- A data do voto vem da reunião na API do processo legislativo, que traz a data local. Pelo arquivo de reuniões do portal novo, em UTC, 93 votos sairiam com o dia seguinte.
- Voto padronizado: 4.802 votos favoráveis à propositura saíam como "Em separado". Agora saem como "Favorável".
- O voto cita a propositura ("PL 780/2025") no lugar do número interno: os 57.097 votos saem identificados.
- A natureza 7 sai como "Requerimento", o nome da tabela da fonte. Antes, "Requerimento de Congratulações".
- Proposições: 112.004 autorias em 147 deputados. 5.563 novas; 169 saem (113 Requerimentos a Comissão, que o arquivo novo não traz, e 56 de apoiador).
- Atos do Governador: 5.647 normas, até o Decreto nº 70.999, de 2026-11-24. O site tinha 6.805 registros de 5.605 normas, por repetição no arquivo anterior.
- Ensaio de `publish`: 3.004 perfis, sem rejeição vinda dos dados da ALESP. Nenhum bloco dos 153 perfis da ALESP sai desatualizado.
- ETL com 516 testes: quatro do leitor de XML, seis da ALESP e um dos atos de São Paulo.

Limitações:

- A resposta de `www3.al.sp.gov.br` ao runner foi conferida na execução 46176766065, de 2026-11-28: `fetch alesp` com 29 arquivos baixados e 135 do cache, em 6 min, e `fetch executivosp` com 2 baixados e 5 do cache, em 1 min, sem falha. No site, `_meta/alesp.json` e `_meta/executivosp.json` saem com status `ok`.
- A documentação da fonte não explica `tipoAutoria`. O "S" é lido como apoiador.

Pendências:

- A leitura do formato antigo saiu do código em 2026-11-28, depois da primeira coleta no CI. O ETL ficou com 523 testes: saíram os 7 do formato antigo, e a proposição repetida passou a ser testada no formato novo.
- Os arquivos do repositório anterior seguem no cache do CI, sem uso. Apagá-los fica para o mantenedor.
- A tramitação e a presença nas comissões entraram em 2026-11-28 (ADR-0100). As votações nominais de plenário entraram no mesmo dia, pelo relatório do painel (ADR-0102).

### Presença em comissão e situação das proposições da ALESP (ADR-0100, 2026-11-28)

| Frente | Entrega | Estado |
|---|---|---|
| Presença | Presença em reunião de comissão no bloco de eventos, com a data local da reunião na API | concluída; coletada no runner desde 2026-11-29 |
| Situação | Último andamento da tramitação, sem os avisos do sistema, numa linha e com até 300 caracteres | concluída; coletada no runner desde 2026-11-29 |
| Votos de plenário | Votações nominais de plenário | concluída em 2026-11-28 pelo relatório do painel, em PDF (ADR-0102) |
| Presença em plenário | Lista por deputado e mês na API (`/lista-presenca-parlamentar/{matrícula}/{mês}/{ano}`) | concluída em 2026-12-03 (ADR-0111) |

Verificação em 2026-11-28:

- Coleta real, da rede do mantenedor: `fetch alesp` com 22 arquivos baixados e 144 do cache, em 1 min 38 s, com os 603 MB da tramitação.
- Presença: 4.886 em reunião de comissão, de 134 deputados, de 2022 a 2026. O arquivo repetia o deputado na reunião conjunta: 123 registros.
- Cobertura: das 688 reuniões realizadas desde 2022, 557 têm presença no arquivo. Faltam 105 de CPI ou comissão especial e 26 de comissão permanente.
- Situação: das 92.704 proposições publicadas, 91.600 ganham o último andamento, e 1.104 seguem "Apresentada". 198 saem cortadas em 300 caracteres.
- O último andamento pelo número de ordem é o último do arquivo em todas as proposituras.
- Ensaio de `publish`: 3.021 perfis, sem rejeição nova. Os 153 perfis da ALESP saem sem bloco desatualizado.
- ETL com 527 testes, três novos da ALESP: presença uma vez por reunião, último andamento sem os avisos e texto da situação.
- Não validado: o tempo do download da tramitação no runner.
- Conferido em 2026-12-01: No runner, o passo `fetch alesp` levou 3 min 40 s em 2026-11-29, 54 s em 2026-11-30 e 9 min 50 s em 2026-12-01, sem falha, dentro dos 22 min do orçamento.

### Votações nominais do plenário da ALESP (ADR-0102, 2026-11-28)

| Frente | Entrega | Estado |
|---|---|---|
| Leitor | Relatório do painel (FortesReport, PDF 1.2) lido com a JDK, pelas colunas, com a contagem conferida nos totais impressos | concluída |
| Votos | Votos de plenário no bloco de votos, com a propositura, o resultado, o partido na data e o endereço do relatório | concluída; coletada no runner em 2026-11-30 e no site desde 2026-12-01 |
| Participação | Só as votações nominais do plenário, como na ALRN. O voto em comissão sai da conta | concluída |
| Vínculo | Nome do perfil e tabela fixa de 17 grafias, conferidas uma a uma | concluída; "Patrícia Bezerra" sem perfil |

Verificação em 2026-11-28:

- Coleta real, da rede do mantenedor: 188 arquivos baixados, em menos de 1 min, sem falha. O cache das votações de plenário ocupa 1,9 MB.
- 161 de 163 relatórios lidos, com a contagem igual aos totais impressos. Os 2 restantes, das eleições da Mesa de 2023 e 2025, são de outro gerador.
- 14.480 votos em 144 deputados. Saem 630 votos "Licenciado" e os 24 de "Patrícia Bezerra".
- Ensaio de `publish`: 3.021 perfis, sem rejeição vinda dos dados da ALESP.
- ETL com 528 testes, cinco novos do leitor de relatórios.

Conferência no runner em 2026-12-01:

- Primeira coleta no runner na execução de 2026-11-30: 193 arquivos baixados e 141 do cache, em 54 s, sem falha.
- A normalização no CI leu 161 relatórios, como na rede do mantenedor. "Patrícia Bezerra" segue sem perfil, com 24 votos.
- No site, os perfis da ALESP trazem os votos de plenário desde a publicação de 2026-12-01.

### Presença em plenário da ALESP (ADR-0111, 2026-12-03)

| Frente | Entrega | Estado |
|---|---|---|
| Leitor | Lista de cada deputado e mês, com presença, ausência justificada, falta e ausência em sessão extraordinária. Licença e missão saem na coleta | concluída |
| Schema | Valor `ausencia` no campo `presenca`, para a ausência sem indicação de justificativa | concluída |
| Site | "Ausência" na tabela, contagem à parte por tipo e nota do bloco | concluída |

Verificação em 2026-12-03:

- Coleta real pelo ETL: 6.331 listas em 26 min, sem falha. São 57.335 registros de 649 sessões, com "Presente" em 46.087, "Justificada" em 7.402, "Ausência em Sessão Extraordinária" em 3.239 e "Não Justificada" em 607.
- Nenhuma sessão aparece com duas datas ou dois títulos, e nenhum deputado tem a mesma sessão duas vezes.
- A sessão não deliberativa vale para todos: em 26 sessões e 40 deputados, nenhuma mistura presença e "não deliberativa".
- Ensaio de `publish`: 3.021 perfis, sem rejeição da ALESP. 147 perfis têm presença em plenário, e o site cresce 1,9 MB.
- ETL com 551 testes verdes; site com 29 testes unitários.

Conferência no site em 2026-12-03, na publicação das 08:34 UTC (execução 47055153662, 3.041 perfis):

- A primeira carga levou duas execuções. A 47051558046 leu 5.132 listas em 22 min e parou no orçamento, com a ALESP parcial: faltavam 1.199. A 47055153662 leu as 1.199 em 5 min.
- A ALESP sai com status `ok`, e 147 perfis têm presença em plenário, com os mesmos 57.335 registros do ensaio.
- Na primeira execução, "Estado das coletas" mostrou a ALESP como "Coleta incompleta", com os 1.199 arquivos. Na segunda, restam três fontes incompletas: ALERJ, ALRN e Caraguatatuba.

## Fase 2 (depois da POC)

### Esfera federal

1. Emendas parlamentares individuais (ADR-0030): concluído em 2026-11-06.
   - Fonte `cgu-portal-arquivos`: ZIP único `emendas-parlamentares/UNICO`, sem chave, com política semanal (ADR-0005).
   - Bloco `emendas` de deputados federais e senadores: contagem por tipo e soma de cada valor por ano do orçamento no perfil; cada emenda no detalhe do ano.
   - Ensaio local: 29.558 de 29.680 emendas individuais desde 2022 (99,6%), de 879 códigos de autor, ligadas a perfis federais. Em 815 de 839 perfis com localidade identificável, ao menos 80% das emendas vão para a UF do perfil.
   - O perfil cresce no máximo 2,6 KB. Os arquivos de detalhe somam cerca de 13 MB ao site.
   - Testes: parse do CSV latin-1 e agrupamento pelo código do autor (`CguTest`), exemplos de schema, fluxo e WCAG da página de detalhe no E2E.
   - Fora do vínculo e fora do arquivo: ver "Limitações conhecidas".

### Eleições (TSE)

1. Financiamento de campanha (ADR-0032): concluído em 2026-11-06.
   - Fonte `tse-dados-abertos`: prestação de contas de 2018 a 2026, só receitas e despesas contratadas, lidas por Range (ADR-0005, item 10). A primeira carga baixa cerca de 530 MB, contra cerca de 3,8 GB dos ZIPs.
   - O cache guarda o recorte das candidaturas cobertas, só com as colunas usadas e sem documento nem nome de pessoa física: 64 MB.
   - Bloco `financiamento_campanha` em todos os cargos: receitas por fonte e por origem, despesas contratadas por tipo e os maiores fornecedores com CNPJ, por eleição.
   - Ensaio local: 1.800 dos 1.867 perfis com o bloco preenchido. Na eleição de 2026, 1.428 perfis com receitas, num total de R$ 3,09 bilhões.
   - Testes: leitura de ZIP por Range com CRC-32 (`ZipRemotoTest`), recorte e somas sem pessoa física (`TseTest`), exemplos de schema, fluxo e WCAG no E2E.

### Esfera estadual e municipal

1. Piloto municipal: prefeitura e câmara de vereadores, com um adaptador por fonte.
   - Levantamento e validação das fontes: concluído em 2026-10-31 (`docs/FONTES.md`, seção "Piloto municipal").
   - A câmara tem dados abertos (SAPL): mandatos, votos nominais, presença, autoria e normas.
   - A prefeitura não tem dados abertos nem agenda oficial publicada. O portal da transparência exige chave.
   - Modelo municipal e adaptador do SAPL: concluído em 2026-10-31 (ADR-0007, schemas com cargos `prefeito`, `vice_prefeito` e `vereador`, identificador `sapl-{ibge}-{id}`, adaptador `Sapl.java` e testes).
   - Coleta, publicação e cruzamento com o TSE de 2024: concluído em 2026-10-31 (38 vereadores com mandatos, votos e candidaturas do TSE vinculadas; prefeito de Campinas publicado via TSE e contribuição de mandato; total de 1.053 perfis publicados).
   - Adaptação da interface web para navegação municipal: concluído em 2026-10-31 (filtro de esfera, busca integrada por município, rótulos de localização, exibição de entes municipais nas tabelas de mandatos e candidaturas, e grid responsivo de filtros).
   - Blocos completos do vereador: concluído em 2026-11-01. Votos datados pelo item votado (a coleta anterior trazia só a primeira página, com a data da migração), participação por ano, presença em sessão, falas como orador, matérias de autoria e despesas do portal da transparência da câmara. Em 2026-11-01: 13.098 votos, 4.526 presenças, 1.350 falas, 37.018 matérias e 8.359 lançamentos de despesa nos 38 perfis.
   - Despesas do Executivo municipal no perfil do prefeito, pelo TCE-SP (ADR-0008): concluído em 2026-11-01. Valor pago pela administração direta, somado por mês, de 2025-01 a 2026-08 (defasagem da fonte).
   - Pipeline agendado: passos `fetch sapl` e `fetch tcesp` no workflow `dados`, com cursor próprio em `_meta/`. Metodologia, fontes e README cobrem o nível municipal.
   - Publicado no site. A agenda do prefeito segue por contribuição com fonte T0, porque a prefeitura não publica agenda.
2. Assembleias legislativas e governos estaduais: um adaptador por estado.
   - ALESP (São Paulo): primeira carga e integração concluídas em 2026-11-03 (ADR-0013).
   - Levantamento e validação das fontes concluídos em `docs/FONTES.md`: API REST de processo legislativo (`https://legis-api-portal-prd.al.sp.gov.br`) e repositório de dados abertos em XML (`https://www.al.sp.gov.br/repositorioDados/`).
   - Modelo: adição do cargo `deputado_estadual`, identificador `alesp-{matricula}` e chave `alesp` em `ids_externos`.
   - Entregas concluídas:
     a. Schemas e modelo de dados (`deputado_estadual` e `alesp`).
     b. Adaptador `Alesp.java`: coleta com cache e normalização em streaming (StAX) de deputados, mandatos, despesas e comissões. 153 deputados estaduais da 19ª e 20ª legislaturas normalizados.
     c. Proteção de dados: descarte estrito de CPFs de fornecedores nas despesas de gabinete e normalização de URLs de fotos com espaços.
     d. Vínculo com candidaturas estaduais do TSE: 10 perfis de outras casas fundidos na mesma pessoa.
     e. Suporte na interface web para filtragem e visualização de deputados estaduais.
     f. Publicação: 1.479 perfis publicados no total com deploy no GitHub Pages (153 deputados da ALESP sem rejeição).
     g. Proposituras e autoria: ingestão em streaming (StAX em ZIP) de `proposituras.zip` e `documento_autor.zip`, com vínculo por `idAutor` e identificação por natureza (PL, PLC, PEC, etc.).
     h. Votações nominais e datação: ingestão de `comissoes_permanentes_reunioes.xml` associada a `comissoes_permanentes_votacoes.xml`, permitindo a datação e o cômputo da participação anual dos deputados estaduais nas comissões permanentes.
3. Gastos, atos normativos e agenda de governadores a partir dos portais estaduais catalogados em `docs/FONTES.md`:
   - Governo do Estado de São Paulo: concluído em 2026-11-03 (ADR-0014). Correção em 2026-12-03 (ADR-0115): a agenda publicada era de outras autoridades e saiu do ar; as despesas nunca foram coletadas. Ficam os atos normativos.
   - Fontes catalogadas e validadas: Plataforma SP-Agendas (`https://spagendas.sp.gov.br`, SGGD), Portal da Transparência de SP (`https://www.transparencia.sp.gov.br`) e repositório oficial de normas do Estado (`sp-legislacao`).
   - Modelo: expansão dos blocos do cargo `governador` em `Publicador.java` para paridade com `presidente` e `prefeito` (`despesas_executivo`, `agenda_oficial`, `atos_normativos`).
   - Adaptador `ExecutivoSp.java` implementado: ingestão de compromissos da SP-Agendas (formato OpenXML/XLSX via StAX em streaming com deduplicação), despesas orçamentárias estaduais e atos normativos (decretos e leis estaduais promulgadas pelo Executivo) integrados ao perfil do Governador de SP.
   - Pipeline: passo `fetch executivosp` adicionado ao workflow `dados.yml`.
   - Publicação: perfil do Governador de São Paulo publicado com sucesso no site (deploy GitHub Pages) exibindo agenda oficial, despesas e atos normativos.
4. ALMG e Governo de Minas Gerais (segundo estado da federação, ADR-0015): concluído em 2026-11-03.
   - Fontes catalogadas e validadas: API REST v2 de dados abertos da ALMG (`https://dadosabertos.almg.gov.br/api/v2/`), portal oficial e fotos dos parlamentares (`almg-deputados`, `almg-deputados-detalhes`, `almg-despesas`, `almg-portal`).
   - Modelo e identificador: identificador canônico `almg-{id}` e chave `almg` em `ids_externos` de `schemas/politico.schema.json`.
   - Adaptador `Almg.java` implementado e coberto por testes unitários (`AlmgTest.java`): pesquisa de deputados da 19ª e 20ª legislaturas, detalhes biográficos, participações em comissões e verbas indenizatórias mensais de 2022 a 2026.
   - Vínculo com o TSE: vinculação determinística por nome civil completo (`nomeServidor`) e data de nascimento em memória, integrando candidaturas de 2018, 2022 e 2026. 10 perfis de outras casas fundidos na mesma pessoa. No ensaio local de 2026-11-06, 109 dos 110 deputados ficaram vinculados.
   - Proteção estrita de privacidade: retenção exclusiva de CNPJs de fornecedores (14 dígitos), descarte de CPFs de prestadores pessoas físicas, remoção de CPF embutido na razão social de MEIs com `Guarda.semCpf` e blindagem de dados de gabinetes.
   - Executivo estadual de MG: Governador Romeu Zema integrado via TSE e catálogo oficial de portais estaduais (`mg-transparencia` e `mg-diario-oficial`), com mandatos de 2019-2023 (eleição 2018) e 2023-2027 (eleição 2022) no arquivo histórico.
   - Pipeline e workflow: registro de `almg` no ponto de entrada CLI (`Main.java`), publicador, vínculo e passo `fetch almg` em `.github/workflows/dados.yml`.
   - Normalização local: 110 deputados estaduais, sem rejeição de schema.
   - No site: nenhum perfil da ALMG, porque a coleta falha no CI (ver "Limitações conhecidas").
5. Gastos do Executivo federal (cartão de pagamento e viagens) pelo Portal da Transparência (concluído no ADR-0010 e ADR-0009).
6. ALEP e Governo do Paraná (terceiro estado da federação, ADR-0016): concluído em 2026-11-03.
   - Fontes catalogadas e validadas em `docs/FONTES.md`: portal oficial e CDN da ALEP (`https://www.assembleia.pr.leg.br` e `https://storage2.assembleia.pr.leg.br`), endpoints de deputados em exercício (`/deputados/conheca`), perfis individuais (`/deputados/perfil/{slug}`), comissões permanentes e temporárias (`/atividade-parlamentar/comissoes-permanentes-e-temporarias`) e portais estaduais de transparência (`pr-transparencia`) e diário oficial (`pr-dioe`).
   - Modelo e identificador: identificador canônico `alep-{slug}` e chave `alep` em `ids_externos` de `schemas/politico.schema.json`. Atualização de `politico_id` em `schemas/comum.schema.json` para suporte a slugs nominais compostos de até seis partes hifenizadas.
   - Leitura transparente de compressão: utilitário `Texto.lerArquivo` com suporte a arquivos compactados em `.gz` pelo mecanismo de cache HTTP.
   - Adaptador `Alep.java` implementado e coberto por testes unitários (`AlepTest.java`): ingestão e parsing dos cards oficiais de deputados, fotos em alta resolução, perfis individuais e accordions de comissões.
   - Comissões parlamentares: 457 vínculos de comissões permanentes e temporárias extraídos com papéis parlamentares (Presidente, Vice-Presidente, Membro, Suplente, Secretários).
   - Vínculo com o TSE: atualização de `Tse.java` para indexar candidaturas de deputados estaduais das UFs cobertas (SP, MG, PR); 51 dos 54 deputados da ALEP vinculados deterministicamente às suas candidaturas das eleições de 2018, 2022 e 2026.
   - Fusão entre casas legislativas: 13 perfis fundidos no catálogo nacional, unificando parlamentares com passagens pela Câmara Federal e ALEP (ex.: Ney Leprevost `cam-204384`, com alias automático `alep-ney-leprevost`).
   - Executivo estadual do Paraná: Governador Ratinho Junior coberto pelo arquivo histórico via candidaturas do TSE (2018 e 2022) e portais estaduais catalogados.
   - Pipeline e workflow: registro de `alep` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alep` no workflow `.github/workflows/dados.yml`.
   - Publicação: 54 deputados estaduais da ALEP normalizados e publicados sem nenhuma rejeição de schema; total de 122 registros do Paraná (54 estaduais, 42 federais, 4 senadores e o Governador) integrados ao catálogo nacional de 1.486 perfis.
7. ALBA e Governo da Bahia (quarto estado da federação, ADR-0017): concluído em 2026-11-04.
   - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALBA (`https://www.al.ba.gov.br`), endpoint de deputados em exercício (`/deputados/deputados-estaduais`), perfis biográficos individuais (`/deputados/deputado-estadual/{id}`), comissões permanentes e temporárias (`/comissoes/composicao` e `/comissoes/composicao/{id}`), fotos oficiais no repositório (`/fserver/:imagensAlbanet:...`) e portais estaduais de transparência (`ba-transparencia`) e diário oficial (`ba-diario-oficial`).
   - Modelo e identificador: identificador canônico `alba-{id}` (numérico oficial) e chave `alba` em `ids_externos` de `schemas/politico.schema.json`.
   - Adaptador `Alba.java` implementado e coberto por testes unitários (`AlbaTest.java`): ingestão e parsing dos cards oficiais de deputados, fotos oficiais, perfis biográficos com extração de nome civil e data de nascimento, e composições de comissões com presidente, vice-presidente, titulares e suplentes.
   - Vínculo com o TSE: inclusão de `BA` em `UFS_ESTADUAIS` de `Tse.java` (2.199 candidaturas a deputado estadual em 2018, 2022 e 2026); 63 dos 63 deputados da ALBA vinculados às suas candidaturas.
   - Executivo estadual da Bahia: Governador Jerônimo Rodrigues coberto pelo arquivo histórico via candidaturas do TSE (2022) e portais estaduais catalogados.
   - Pipeline e workflow: registro de `alba` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alba` no workflow `.github/workflows/dados.yml`.
   - Publicação: 63 deputados estaduais da ALBA normalizados e publicados sem nenhuma rejeição de schema; total de 132 registros da Bahia (63 estaduais, 65 federais, 3 senadores e o Governador) integrados ao catálogo nacional de 1.547 perfis.
8. ALERJ e Governo do Rio de Janeiro (quinto estado da federação, ADR-0018): concluído em 2026-11-05.
   - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALERJ (`https://www.alerj.rj.gov.br`), endpoint de deputados em exercício (`/Deputados/QuemSao`), perfis individuais e atuação (`/Deputados/PerfilDeputado/{id}?Legislatura=20`), fotos oficiais no repositório (`/Uploads/PerfilDeputado/Imagem/...`) e portais estaduais de transparência (`rj-transparencia`) e diário oficial (`rj-diario-oficial`).
   - Modelo e identificador: identificador canônico `alerj-{id}` (numérico oficial) e chave `alerj` em `ids_externos` de `schemas/politico.schema.json`.
   - Adaptador `Alerj.java` implementado e coberto por testes unitários (`AlerjTest.java`): ingestão e parsing dos cards oficiais de deputados, fotos oficiais, extração de posse formal e biografias oficiais.
   - Vínculo com o TSE: inclusão de `RJ` em `UFS_ESTADUAIS` de `Tse.java` (5.292 candidaturas a deputado estadual em 2018, 2022 e 2026); 70 dos 70 deputados da ALERJ vinculados às suas candidaturas.
   - Executivo estadual do Rio de Janeiro: Governador Cláudio Castro coberto pelo arquivo histórico via candidaturas do TSE (2018 e 2022) e portais estaduais catalogados.
   - Pipeline e workflow: registro de `alerj` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alerj` no workflow `.github/workflows/dados.yml`.
   - Publicação: 70 deputados estaduais da ALERJ normalizados e publicados sem nenhuma rejeição de schema.
9. ALRS e Governo do Rio Grande do Sul (sexto estado da federação, ADR-0019): concluído em 2026-11-05.
   - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALRS (`https://www.al.rs.gov.br` e `https://ww4.al.rs.gov.br`), API em JSON de deputados em exercício (`https://ww4.al.rs.gov.br:5000/listarDestaqueDeputados`), páginas parlamentares individuais e comissões (`/deputados/{id}` e `/deputados/{id}/comissoes`), fotos oficiais no repositório (`https://ww2.al.rs.gov.br/filerepository/fotografias/...`) e portais estaduais de transparência (`rs-transparencia`) e diário oficial (`rs-diario-oficial`).
   - Modelo e identificador: identificador canônico `alrs-{id}` (numérico oficial) e chave `alrs` em `ids_externos` de `schemas/politico.schema.json`.
   - Adaptador `Alrs.java` implementado e coberto por testes unitários (`AlrsTest.java`): ingestão e parsing dos 55 deputados estaduais em exercício na 56ª Legislatura (2023–2027), fotos oficiais em alta resolução, higienização de títulos e minimização de dados de contato.
   - Vínculo com o TSE: inclusão de `RS` em `UFS_ESTADUAIS` de `Tse.java` (2.225 candidaturas a deputado estadual em 2018, 2022 e 2026). No ensaio local de 2026-11-06, 54 dos 55 deputados ficaram vinculados.
   - Executivo estadual do Rio Grande do Sul: Governador Eduardo Leite coberto pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
   - No site: nenhum perfil da ALRS, porque a coleta falha no CI (ver "Limitações conhecidas").
10. ALECE e Governo do Estado do Ceará (sétimo estado da federação, ADR-0020): concluído em 2026-11-05.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALECE (`https://www.al.ce.gov.br`), endpoint de deputados em exercício (`/deputados`), perfis biográficos individuais (`/deputados/{slug}`), comissões permanentes (`/comissoes-permanentes/{slug}/composicao`), fotos oficiais no repositório (`/image/...`) e portais estaduais de transparência (`ce-transparencia`) e diário oficial (`ce-diario-oficial`).
    - Modelo e identificador: identificador canônico `alece-{slug}` (slug textual oficial) e chave `alece` em `ids_externos` de `schemas/politico.schema.json`.
    - Adaptador `Alece.java` implementado e coberto por testes unitários (`AleceTest.java`): ingestão e parsing dos 54 deputados estaduais em exercício na 31ª Legislatura (2023–2027), fotos oficiais, extração de biografias, 20 comissões permanentes populando `orgaos_e_frentes` e minimização de dados de contato.
    - Vínculo com o TSE: inclusão de `CE` em `UFS_ESTADUAIS` de `Tse.java` (1.547 candidaturas a deputado estadual em 2018, 2022 e 2026); 51 dos 54 deputados vinculados no site em 2026-11-06. 52 perfis têm o identificador `alece-{slug}`, e 2 foram fundidos com perfis de outra casa.
    - Executivo estadual do Ceará: Governador Elmano de Freitas coberto pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
    - Pipeline e workflow: registro de `alece` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alece` no workflow `.github/workflows/dados.yml`.
11. ALESC e Governo do Estado de Santa Catarina (oitavo estado da federação, ADR-0021): concluído em 2026-11-05.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALESC (`https://www.alesc.sc.gov.br`), endpoint de deputados em exercício (`/deputados/`), perfis biográficos individuais (`/deputado/{slug}/`), comissões permanentes e temporárias (`https://portalelegis.alesc.sc.gov.br/comissoes-permanentes`), fotos oficiais em alta resolução e portais estaduais de transparência (`sc-transparencia`) e diário oficial (`sc-diario-oficial`).
    - Modelo e identificador: identificador canônico `alesc-{slug}` (slug textual oficial) e chave `alesc` em `ids_externos` de `schemas/politico.schema.json`.
    - Adaptador `Alesc.java` implementado e coberto por testes unitários (`AlescTest.java`): ingestão e parsing dos 40 deputados estaduais em exercício na 20ª Legislatura (2023–2027), fotos oficiais em resolução original, extração de biografias, comissões permanentes e minimização estrita de dados de contato.
    - Vínculo com o TSE: inclusão de `SC` em `UFS_ESTADUAIS` de `Tse.java` (1.500 candidaturas a deputado estadual em 2018, 2022 e 2026); 40 dos 40 deputados vinculados no site em 2026-11-06. O vínculo ignora títulos como "Padre" antes do nome.
    - Executivo estadual de Santa Catarina: Governador Jorginho Mello coberto pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
    - Pipeline e workflow: registro de `alesc` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alesc` no workflow `.github/workflows/dados.yml`.
12. ALEGO e Governo do Estado de Goiás (nono estado da federação, ADR-0022): concluído em 2026-11-06.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALEGO (`https://portal.al.go.leg.br`), endpoint de deputados em exercício (`/deputados/em-exercicio`), perfis individuais (`/deputados/perfil/{id}`), perfis biográficos (`/deputados/perfil-biografico/{id}`), comissões permanentes e frentes parlamentares (`/comissoes/{id}`), fotos oficiais em alta resolução (`https://saba.al.go.leg.br/`) e portais estaduais de transparência (`go-transparencia`) e diário oficial (`go-diario-oficial`).
    - Modelo e identificador: identificador canônico `alego-{id}` (numérico oficial) e chave `alego` em `ids_externos` de `schemas/politico.schema.json`.
    - Adaptador `Alego.java` implementado e coberto por testes unitários (`AlegoTest.java`): ingestão e parsing dos deputados estaduais em exercício na 20ª Legislatura (2023–2027), fotos oficiais em resolução original, extração de nome civil e datas de nascimento, órgãos e frentes parlamentares populando `orgaos_e_frentes` e minimização estrita de dados de contato e informações familiares.
    - Vínculo com o TSE: inclusão de `GO` em `UFS_ESTADUAIS` de `Tse.java` (2.302 candidaturas a deputado estadual em 2018, 2022 e 2026); 43 dos 43 deputados vinculados no site em 2026-11-06.
    - Executivo estadual de Goiás: Governador Ronaldo Caiado coberto pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
    - Pipeline e workflow: registro de `alego` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alego` no workflow `.github/workflows/dados.yml`.
13. ALES e Governo do Estado do Espírito Santo (décimo estado da federação, ADR-0023): concluído em 2026-11-06.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALES (`https://www.al.es.gov.br`), endpoint de deputados em exercício (`/Deputado/Lista`), perfis individuais (`/Deputado/{slug}`), comissões permanentes (`/Comissao/{slug}`), fotos oficiais em alta resolução (`/appdata/anexos_internet/portal/deputados/`) e portais estaduais de transparência (`es-transparencia`) e diário oficial (`es-dioe`).
    - Modelo e identificador: identificador canônico `ales-{id}` (numérico oficial) e chave `ales` em `ids_externos` de `schemas/politico.schema.json`.
    - Adaptador `Ales.java` implementado e coberto por testes unitários (`AlesTest.java`): ingestão e parsing dos 30 deputados estaduais em exercício na 20ª Legislatura (2023–2027), fotos oficiais, extração de nome civil e datas de nascimento, 18 comissões permanentes populando `orgaos_e_frentes` e minimização estrita de dados de contato.
    - Vínculo com o TSE: inclusão de `ES` em `UFS_ESTADUAIS` de `Tse.java` (1.558 candidaturas a deputado estadual em 2018, 2022 e 2026). No ensaio local de 2026-11-06, 29 dos 30 deputados ficaram vinculados.
    - Executivo estadual do Espírito Santo: Governador Renato Casagrande coberto pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
    - Pipeline e workflow: registro de `ales` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch ales` no workflow `.github/workflows/dados.yml`.
    - No site: nenhum perfil da ALES, porque a coleta falha no CI (ver "Limitações conhecidas").
14. ALEPA e Governo do Estado do Pará (décimo primeiro estado da federação, ADR-0024): concluído em 2026-11-06.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALEPA (`https://www.alepa.pa.gov.br`), endpoint de deputados da legislatura (`https://www.alepa.pa.gov.br/Home/Page/Deputados`), perfis individuais (`https://www.alepa.pa.gov.br/Institucional/Deputado/{id}`), comissões permanentes e representações (`https://www.alepa.pa.gov.br/Home/Page/ComissoeseRepresentacoes`), fotos oficiais em alta resolução (`https://alepa.quartertec.com.br/`) e portais estaduais de transparência (`pa-transparencia`) e diário oficial (`pa-ioepa`).
    - Modelo e identificador: identificador canônico `alepa-{id}` (numérico oficial) e chave `alepa` em `ids_externos` de `schemas/politico.schema.json`.
    - Adaptador `Alepa.java` implementado e coberto por testes unitários (`AlepaTest.java`): ingestão e parsing dos 41 deputados estaduais em exercício na 60ª Legislatura (2023–2027), fotos oficiais, extração de nome civil e datas de nascimento, comissões permanentes populando `orgaos_e_frentes` com papéis oficiais e minimização de dados de contato.
    - Vínculo com o TSE: inclusão de `PA` em `UFS_ESTADUAIS` de `Tse.java` (1.761 candidaturas a deputado estadual em 2018, 2022 e 2026). No ensaio local de 2026-11-06, 40 dos 41 deputados ficaram vinculados.
    - No site: 41 perfis desde a publicação de 2026-11-06, a primeira com a coleta da ALEPA no CI.
    - Executivo estadual do Pará: Governador Helder Barbalho coberto pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
    - Pipeline e workflow: registro de `alepa` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alepa` no workflow `.github/workflows/dados.yml`.
15. ALEPE e Governo do Estado de Pernambuco (décimo segundo estado da federação, Região Nordeste, ADR-0025): concluído em 2026-11-06.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional aberto da ALEPE (`https://www.alepe.pe.gov.br`), endpoint de parlamentares da legislatura (`https://www.alepe.pe.gov.br/parlamentares/`), perfis individuais (`https://www.alepe.pe.gov.br/parlamentar/{slug}/`), comissões temáticas (`https://www.alepe.pe.gov.br/comissao/{slug}/`), fotos oficiais em WebP e JPEG de alta resolução e portais estaduais de transparência (`pe-transparencia`) e diário oficial (`pe-diario-oficial`).
    - Modelo e identificador: identificador canônico `alepe-{slug}` e chave `alepe` em `ids_externos` de `schemas/politico.schema.json` (regex `^[a-z0-9-]+$`).
    - Adaptador `Alepe.java` implementado e coberto por testes unitários (`AlepeTest.java`): ingestão e parsing dos 49 deputados estaduais em exercício na 20ª Legislatura (2023–2027), fotos oficiais, extração de nome civil, naturalidade e biografia, comissões temáticas permanentes e especiais populando `orgaos_e_frentes` com papéis oficiais e minimização de dados de contato.
    - Vínculo com o TSE: inclusão de `PE` em `UFS_ESTADUAIS` de `Tse.java` (1.811 candidaturas a deputado estadual em 2018, 2022 e 2026). No ensaio local de 2026-11-06, 49 dos 49 deputados ficaram vinculados.
    - No site: nenhum perfil da ALEPE, porque a coleta falha no CI (ver "Limitações conhecidas").
    - Executivo estadual de Pernambuco: Governadora Raquel Lyra coberta pelo arquivo histórico via candidaturas do TSE e portais estaduais catalogados.
    - Pipeline e workflow: registro de `alepe` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch alepe` no workflow `.github/workflows/dados.yml`.
16. CLDF e Governo do Distrito Federal (décimo terceiro ente da federação, Poder Legislativo Distrital, ADR-0026): concluído em 2026-11-06.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: portal institucional da CLDF (`https://www.cl.df.gov.br`), endpoint de deputados da legislatura (`https://www.cl.df.gov.br/deputados-2023-2026`; desde 2026-12-03, `https://www.cl.df.gov.br/deputados`, ADR-0104), perfis individuais (`https://www.cl.df.gov.br/web/guest/{slug}`), comissões permanentes estruturadas (`https://www.cl.df.gov.br/comissoes-permanentes`), fotos oficiais em alta resolução e portais do GDF (`df-transparencia` e `df-dodf`).
    - Modelo e identificador: identificador canônico `cldf-{slug}` e chave `cldf` em `ids_externos` de `schemas/politico.schema.json` (regex `^[a-z0-9-]+$`). Suporte ao cargo `deputado_distrital` nos schemas e na interface web. Na tabela de blocos do `Publicador`, só a partir de 2026-11-06 (ver "Limitações conhecidas").
    - Adaptador `Cldf.java` implementado e coberto por testes unitários (`CldfTest.java`): ingestão e parsing dos 24 deputados distritais em exercício na 9ª Legislatura (2023–2027), fotos oficiais, biografias oficiais da CLDF, 16 comissões permanentes populando `orgaos_e_frentes` com titulares e suplentes, e minimização de dados de contato.
    - Vínculo com o TSE: inclusão de `DF` em `UFS_ESTADUAIS` e `"DEPUTADO DISTRITAL"` em `CARGOS` de `Tse.java` (2.024 candidaturas a deputado distrital em 2018, 2022 e 2026). No ensaio local de 2026-11-06, 24 dos 24 deputados ficaram vinculados.
    - No site: nenhum perfil da CLDF, porque a coleta falha no CI (ver "Limitações conhecidas").
    - Executivo distrital do DF: Governador Ibaneis Rocha coberto pelo arquivo histórico via candidaturas do TSE e portais do GDF catalogados.
    - Pipeline e workflow: registro de `cldf` em `Main.java`, `Publicador.java`, `Vinculo.java` e passo `fetch cldf` no workflow `.github/workflows/dados.yml`.
17. Enriquecimento Temático: visualização expandida de Comissões Permanentes e Frentes Parlamentares na interface web com filtro por órgão e papel institucional.
18. Comparador de Atuação Parlamentar: concluído em 2026-11-06.
    - Rota `/comparar` no site: dois parlamentares da mesma casa lado a lado, só com dado factual (votações nominais, proposições, órgãos e frentes, despesas).
    - Seleção por busca, com sugestões da mesma UF e da mesma bancada, botão para inverter a ordem e atalho em cada perfil.
    - Revisto em 2026-11-07 pelo ADR-0036: virou "Lado a lado", aceita só parlamentares da mesma casa, mostra o período de cada número e saiu do menu principal.
19. Dumps de dados abertos: concluído em 2026-11-06.
    - O `publish` gera `politicos.csv` (todos), `politicos-federal.csv` e `politicos-{uf}.csv`, com um manifest JSON de metadados e contagens. O comando `dumps` refaz os arquivos a partir do `index.json` existente.
    - Rota `/dados-abertos` no site, com downloads diretos, dicionário de dados, citação e a licença CC BY 4.0.
20. Despesas das assembleias estaduais: concluído em 2026-11-06 para a ALESC e a ALEGO, e em 2026-11-07 para a ALECE e a ALERJ. A ALEP está bloqueada por CAPTCHA.
    - Fonte `alesc-despesas`: demonstrativos anuais em CSV (2023 a 2026), catalogada em `contrib/fontes.yaml` e `docs/FONTES.md`.
    - Adaptador `Alesc.java` (`AlescTest.java`): 50.169 lançamentos de 2023 a 2026 vinculados aos 40 deputados em exercício, todos com despesas. Cada lançamento traz categoria, favorecido, data de referência e valor. Estorno (valor negativo) entra como veio.
    - Privacidade: a sequência de 11 dígitos do favorecido MEI é removida.
    - Fonte `alego-despesas`: verba indenizatória mensal em JSON, com um detalhe por deputado e mês, de 2023 a 2026. O id do deputado na transparência é o mesmo do perfil.
    - Adaptador `Alego.java` (`AlegoTest.java`): no ensaio local de 2026-11-06, 51.156 lançamentos nos 43 deputados em exercício, 96,6% com o CNPJ do fornecedor. Entra o valor indenizado, com a data do documento. CPF de prestador pessoa física é descartado.
    - A primeira carga tem cerca de 1.800 requisições e leva mais de uma execução do CI. O cache incremental continua de onde parou.
    - Fonte `alece-despesas`: verba de desempenho parlamentar em CSV mensal, de 2023 a 2026. O deputado vem pelo nome, e o vínculo ignora acento e pontuação.
    - Adaptador `Alece.java` (`AleceTest.java`): no ensaio local de 2026-11-07, 15.444 lançamentos nos 54 deputados em exercício, 80% com CNPJ. A descrição do empenho é texto livre e não entra; a categoria é o nome da verba. 1.657 linhas de quem não está em exercício ficaram fora.
    - Fonte `alerj-docigp`: orçamento mensal da verba de gabinete no DOCIGP, com os lançamentos embutidos. O `remote_id` é o id do perfil.
    - Adaptador `Alerj.java` (`AlerjTest.java`): no ensaio local de 2026-11-07, 30.330 lançamentos em 67 dos 70 deputados, 95% com CNPJ. A categoria é o centro de custo oficial. Crédito, transporte e devolução de saldo ficam fora.
    - ALEP e ALERJ: ver "Limitações conhecidas".
21. Segundo município piloto: São Paulo (capital), Câmara Municipal e Prefeitura (ADR-0027): concluído em 2026-11-06.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: serviço SPLegisWS da CMSP (`cmsp-splegisws`), portal institucional (`cmsp-portal`) e Portal da Transparência da Prefeitura (`sp-capital-transparencia`).
    - Modelo e identificador: identificador canônico `cmsp-{chave}` e chave `cmsp` em `ids_externos` de `schemas/politico.schema.json`. Cargo `vereador`, esfera `municipal`, ente `3550308`.
    - Adaptador `Cmsp.java` implementado e coberto por testes unitários (`CmspTest.java`): 55 vereadores em exercício na 19ª Legislatura (2025 a 2028), com mandato, partido, 154 cargos em comissões e 7 na Mesa. Em exercício é quem ocupa um gabinete vigente: a lista de mandatos traz 64 nomes, com 9 suplentes sem exercício.
    - Vínculo com o TSE: a unidade eleitoral `71072` entra a partir da eleição de 2024, e 51 dos 55 vereadores foram vinculados pelo nome de urna. Prefeito e vice de 2024 entram com regras de mandato do ente `3550308` em `contrib/mandatos.yaml`.
    - Generalização municipal: cada unidade eleitoral tem o seu código IBGE e a sua primeira eleição (`Tse.UES_MUNICIPAIS`). As regras de mandato municipais valem só para o ente delas, e os mapas de vínculo de vereador são por município. Na comparação do `publish` antes e depois, os 52 perfis do piloto anterior ficaram idênticos.
    - Pipeline e workflow: registro de `cmsp` em `Main.java`, `Publicador.java` e `Vinculo.java` e passo `fetch cmsp` no workflow `.github/workflows/dados.yml`.
    - Proposições, em 2026-11-06: leis aprovadas, vetos e projetos em tramitação de cada vereador desde 2022, pelas consultas por promovente do SPLegisWS, com ementa e data da lista anual de projetos. No ensaio local, 6.495 proposições nos 55 vereadores, todas com ementa, data e fonte.
22. Testes de ponta a ponta e acessibilidade no CI (ADR-0028): concluído em 2026-11-06.
    - Playwright (Chromium) e axe-core, na versão exata, contra o build do site com dados sintéticos (`web/e2e/`).
    - 60 testes: 24 de fluxo (lista, perfil, comparação, dados abertos, documento e teclado) e 36 de WCAG 2.1 AA (nove rotas, temas claro e escuro, desktop e celular emulado).
    - O job `web` do CI passa a rodar testes unitários, build e a suíte. Em falha, o relatório sobe como artefato.
    - A primeira varredura achou dois defeitos reais, já corrigidos: o nome acessível do botão de tema não continha o texto visível (WCAG 2.5.3) e a tabela rolável de `/dados-abertos` não tinha foco por teclado (WCAG 2.1.1).
23. Fontes de atuação das assembleias: levantamento de 2026-11-06, ainda sem adaptador.
    - Cada endereço respondeu a requisição real no levantamento. O acesso a partir do exterior só foi testado onde a tabela diz.
    - Proposições da ALMG: implementadas em 2026-11-07 (`almg-proposicoes`), pelo CSV anual dos dados abertos, em que o id do autor é o id do perfil. A ALMG recusa conexão de fora do Brasil, e o CSV entra pela coleta local cifrada (ADR-0034). No ensaio local, 58.861 autorias de 2022 a 2026 em 108 dos 110 deputados, com tema da indexação oficial em 84%. Requerimentos vêm sem ementa.
    - Proposições da ALEPE: implementadas em 2026-11-07 (`alepe-proposicoes`), pelas listas XML anuais de projetos, indicações e requerimentos da API de dados abertos. O autor vem pelo nome parlamentar, que casou com os 49 deputados em exercício. Entra pela coleta local cifrada. No ensaio local, 26.920 autorias de 2022 a 2026; 9 ementas com e-mail ficam para a guarda do `publish`.
    - Proposições da CLDF: implementadas em 2026-11-07 (`cldf-proposicoes`), pela API pública do PLe, em páginas de 2.000 por POST. A autoria vem por nome, que casou com os 24 deputados em exercício. Entra pela coleta local cifrada. No ensaio local, 26.090 autorias de 2022 a 2026; 23 ementas com número de telefone ficam para a guarda do `publish`.
    - Despesas da ALEPE: implementadas em 2026-11-07 (`alepe-despesas`), pela verba indenizatória do portal de transparência: lista de deputados, legenda de rubricas por ano, meses, documentos e notas. O id do deputado no portal difere do id do perfil, e o vínculo é pelo nome. No ensaio local, 10.450 lançamentos de 2022 a 2026 em 44 deputados, R$ 104.790.852,37, igual à soma dos totais dos 3.335 documentos. Três perfis ficam sem despesa por falta de id no portal, e dois por não terem documento. A fonte responde lista vazia, sem erro, em parte das consultas, e a primeira publicação (2026-11-07, 6.696 lançamentos e R$ 68,19 milhões) saiu incompleta por isso: ver "Limitações conhecidas".
    - Despesas da CLDF: os cinco arquivos de 2022 a 2026 do conjunto `verbas-indenizatorias` do CKAN foram baixados e lidos em 2026-11-07, e não entram. Os formatos mudam de um ano para outro e dentro do mesmo arquivo: cabeçalho com outro nome em 2025, data como número serial do Excel, como "01 de agosto de 2023", como m/d/aaaa e como dd/mm/aaaa hh:mm, valor com vírgula, com ponto e com "R$". Em 2026, 112 das 276 datas têm os dois primeiros campos até 12, e não há como saber se é dia ou mês. Há linhas com o valor na coluna da data e datas vazias (58 em 2026, 87 em 2025). O nome do parlamentar ora é o civil, ora o de urna, e o arquivo traz o CPF do deputado e do prestador. Importar exigiria adivinhar data e autoria, e o projeto não inventa dado.
    - Votos em plenário da ALRS: implementados em 2026-11-07 (`alrs-votos-plenario`), por deputado e ano no portal da transparência, com o mesmo id do perfil. A fonte só lista o voto dado, sem ausência: não há bloco de participação. Entra pela coleta local cifrada. No ensaio local, 33.204 votos de 2022 a 2026 nos 55 deputados.
    - Proposições da ALES: implementadas em 2026-11-07 (`ales-proposicoes`), pela API NoPaper, nos tipos de autoria parlamentar (PL, PLC, PEC, PR, PDL, indicações e requerimentos). A API derruba a página inteira quando um item tem campo nulo: o ETL refaz a página item a item, e 52 itens de 2022 e 2023 ficam fora. Entra pela coleta local cifrada. No ensaio local, 12.311 autorias de 2022 a 2026 nos 30 deputados.
    - Votações da ALECE: implementadas em 2026-11-07 (`alece-votacoes`), com a lista pública e uma planilha XLSX por matéria. No ensaio local, 2.427 votos de 61 votações nos 54 deputados, com participação por ano.
    - Proposições da ALEP: implementadas em 2026-11-07, pela API pública (`alep-proposicoes`), que só aceita o filtro no corpo de um POST. O `Coleta` ganhou `obterPostOpcional` para isso. No ensaio local, 24.238 autorias nos 54 deputados.
    - Votações da ALEP: implementadas em 2026-11-07 (`alep-votacoes`). Os XLSX por sessão trazem o parlamentar pelo nome civil, e a ponte com o perfil é o nome civil da candidatura do TSE ligada a ele. No ensaio local, 197.559 votos de 4.135 itens em 51 dos 54 deputados; os 3 sem vínculo com o TSE ficam sem votos.
    - Cotas parlamentares da ALES: implementadas em 2026-11-08 (`ales-cotas`), pela API do portal de transparência (`CotasParlamentaresNovoTable`), por gabinete e mês. Os valores vêm agregados por produto e mês, sem identificação de fornecedor nem documento. O vínculo com o perfil é feito pelo nome do titular do gabinete. Entra pela coleta local cifrada (ADR-0034). No site e no ensaio local, 3.108 cotas por produto e mês de 2022 a 2026 nos 30 deputados, totalizando R$ 7.724.090,96, sem divergências de soma.
    - Proposições da ALRS: implementadas em 2026-11-08 (`alrs-proposicoes`), pela página de proposições por deputado no portal da Assembleia (`/deputados/{id}/proposicoes`). Entra pela coleta local cifrada. No ensaio local, 4.507 proposições de 2022 a 2026 nos 55 deputados (todos com ao menos uma proposição). No site, 4.504: a guarda do `publish` removeu 3 por número de telefone na ementa.
    - Despesas da ALRS: implementadas em 2026-11-08 (`alrs-gastos`), pelo portal da transparência por deputado, ano e mês (`/parlamentares/gastos/pesquisa`). A fonte traz o total mensal por categoria (23 categorias), sem fornecedor nem documento. Entra pela coleta local cifrada. No site e no ensaio local, 27.684 lançamentos mensais por categoria de 2022 a 2026 nos 55 deputados, somando R$ 35.820.754,75 (4 meses com divergência de centavos entre o total e as parcelas na própria fonte).
    - Proposições da ALECE: implementadas em 2026-11-08 (`alece-proposicoes`), pelas listagens HTML paginadas da 31ª legislatura (2023–2026), cobrindo PL, PI, PDL, PLC, PEC e PR. O autor vem pelo nome. Sequência de 11 dígitos na ementa (CPF) é removida. A listagem é UTF-8 com BOM e, em algumas páginas, um byte Windows-1252 (0x96) no meio do texto; o ETL lê com substituição. No site em 2026-11-09, 5.573 proposições em 53 deputados.
    - Votações nominais da ALEGO: implementadas em 2026-11-08 (`alego-votacoes`), pelo JSON anual de detalhes (`/api/transparencia/votacoes.json?todos=true&ano={ano}&tipo=detalhes`). O parlamentar vem pelo nome, sem título e sem patente. Entram os blocos `votos` e `participacao_votacoes`. Em 2026-11-09 o DNS resolvia e a conexão TCP na porta 443 expirava sem completar. Os JSON anuais ficaram inalcançáveis, e o bloco de votos não entrou no site.
    - Proposições da ALESC: implementadas em 2026-11-08 (`alesc-proposicoes`), pelo e-Legis paginado por iniciativa (`/proposicoes/processo-legislativo?iniciativa={slug}`), da 20ª legislatura a partir de 2023-02-01. Autoria e proponente vêm da listagem. O que é anterior fica fora. No site em 2026-11-09, 2.103 proposições em 40 deputados.
    - Despesas da ALERJ: em 2026-11-08, o adaptador passou a cobrir os 70 deputados em exercício quando o `remote_id` do DOCIGP é nulo, com mapa fixo 344→131, 514→135 e 515→136 e leitura do envelope `data` ou `rows`. No site em 2026-11-09, 31.062 lançamentos em 70 deputados.
    - Votações nominais da ALEPA: implementadas em 2026-11-10 (`alepa-votacoes`), pela lista mensal (`/Legislativo/VotacoesNominais?ano={ano}&mes={mes}`) e pelo detalhe de cada votação, em HTML por GET. Cada detalhe lista os 41 deputados em exercício na data, e quem não votou fica na seção NÃO VOTARAM. O deputado vem pelo nome; quatro grafias diferentes da do perfil ficam numa tabela fixa. Entram os blocos `votos` e `participacao_votacoes`. A coleta é no CI, sem semente, e o passo ganhou orçamento de 22 minutos para a primeira carga. No ensaio local de 2026-11-10, 7.044 votos de 198 votações, de 2022-03-22 a 2026-11-03, nos 41 deputados. No site desde a publicação de 2026-11-10 às 01:56 UTC, com os mesmos 7.044 votos e participação nos 41 perfis. A primeira carga levou 12 minutos no CI.
    - Votações nominais da ALESC: implementadas em 2026-11-10 (`alesc-votacoes`), pela lista de sessões plenárias do e-Legis, pela ordem do dia de cada sessão realizada e pelo extrato de cada votação nominal. O extrato só responde com o cabeçalho `X-Requested-With` e lista só quem votou: entra o bloco `votos`, sem participação. A coleta é no CI, sem semente, e o passo ganhou orçamento de 22 minutos para a primeira carga, que levou 15,6 minutos no ensaio local. No ensaio local de 2026-11-10, 5.674 votos de 226 votações, de 2023-03-21 a 2026-06-16, em 39 dos 40 deputados. No site desde a publicação de 2026-11-10 às 02:38 UTC, com os mesmos 5.674 votos em 39 perfis. A primeira carga levou 16 minutos no CI.
    - Presença da ALESC em sessão plenária: implementada em 2026-11-10 (`alesc-presenca`), pela página de presença de cada sessão ordinária no e-Legis, que lista os deputados como "Presente" ou "Ausência justificada". As duas situações entram no bloco `eventos`, e o site ganhou a coluna Presença; na contagem por tipo, a ausência justificada conta à parte. O schema de evento passou a aceitar `ausencia_justificada`. No ensaio local de 2026-11-10, 16.707 registros de 459 sessões (2023-02-02 a 2026-11-05) nos 40 deputados: 12.307 presenças e 4.400 ausências justificadas. No site desde a publicação de 2026-11-10 às 16:12 UTC, com os mesmos números.
    - Despesas e proposições da ALBA: implementadas em 2026-11-10. A verba indenizatória (`alba-despesas`) vem da lista anual do portal, 20 lançamentos por página, com nota, categoria e valor; o fornecedor fica no detalhe de cada lançamento, que não é coletado, e cada despesa aponta para ele. As proposições (`alba-proposicoes`) vêm da API pública do NoPaper, a mesma da ALES, com o autor pelo nome civil. Nas execuções do CI de 2026-11-10, a API do NoPaper respondeu 403 ao runner e a lista da verba ficou lenta (cerca de 9 s por página): a ALBA passou a entrar pela coleta local cifrada (ADR-0034, atualização de 2026-11-10). A primeira carga levou 55 minutos no ensaio local. No ensaio local de 2026-11-10, 17.426 lançamentos de 2022 a 2026 nos 63 deputados (R$ 130.228.729,08) e 9.750 autorias. As votações nominais não foram encontradas: as sessões publicam ata, ordem do dia, notas taquigráficas, áudio, vídeo e a presença em plenário, sem votação nominal com voto individual. No site desde a publicação de 2026-11-10 às 18:17 UTC, pela semente: 17.430 lançamentos (R$ 130,27 milhões) e 9.753 autorias nos 63 deputados.
    - Presença da ALBA em sessão plenária: implementada em 2026-11-10 (`alba-presenca`), pela lista de sessões filtrada pelo documento Presença em Plenário no NoPaper e pela página de presença de cada sessão. As situações "Presente", "Falta Justificada" e "Falta" entram no bloco `eventos` (`registrada`, `ausencia_justificada` e `falta`), e o site ganhou o rótulo Falta; na contagem por tipo, falta e ausência justificada contam à parte da presença registrada. O schema de evento passou a aceitar `falta`. A situação "Licenciado" (39 registros no total da legislatura) fica fora por indicar afastamento temporário do mandato e não comparecimento à sessão. No ensaio local de 2026-11-10, 27.972 registros de 481 sessões (2023-02-01 a 2026-11-09) nos 63 deputados: 21.917 presenças, 259 faltas justificadas e 5.796 faltas. Os registros de 9 nomes sem perfil em exercício ficam fora. No site desde a publicação de 2026-11-10 às 23:06 UTC, com os mesmos números.
    - ALMT (Mato Grosso): décimo quarto ente federativo integrado em 2026-11-11 (ADR-0037). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico (`almt-deputados`, `almt-deputados-detalhes` e `almt-mesa-diretora`). 24 deputados estaduais em exercício na 20ª Legislatura (2023–2027), com fotografias oficiais em alta resolução, links institucionais e composição da Mesa Diretora nas 4 sessões legislativas da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALEMS (Mato Grosso do Sul): décimo quinto ente federativo integrado em 2026-11-11 (ADR-0038), consolidando 100% de cobertura da Região Centro-Oeste (DF, GO, MT e MS), ao lado de Sul (100%) e Sudeste (100%). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico (`alems-deputados`, `alems-deputados-detalhes` e `alems-mesa-diretora`). 24 deputados estaduais em exercício na 12ª Legislatura (2023–2027), com fotografias oficiais em alta resolução, links institucionais e composição da Mesa Diretora da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALPB (Paraíba): décimo sexto ente federativo integrado em 2026-11-11 (ADR-0039), elevando a cobertura do Nordeste para 4 estados (BA, PE, CE e PB) e totalizando 16 unidades federativas no projeto. Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL 3 (`https://sapl3.al.pb.leg.br/api/`: `alpb-deputados`, `alpb-parlamentares`, `alpb-mesa-diretora`, `alpb-filiacao` e `alpb-portal`). 36 deputados estaduais em exercício na 20ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 36/36 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALEAM (Amazonas): décimo sétimo ente federativo integrado em 2026-11-11 (ADR-0040), ampliando a cobertura da Região Norte para os dois maiores estados (PA e AM) e alcançando 17 unidades federativas no projeto. Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL (`https://sapl.al.am.leg.br/api/`: `aleam-deputados`, `aleam-parlamentares`, `aleam-mesa-diretora`, `aleam-filiacao` e `aleam-portal`). 24 deputados estaduais em exercício na 20ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALEAL (Alagoas): décimo oitavo ente federativo integrado em 2026-11-11 (ADR-0041), assegurando maioria absoluta na Região Nordeste (5 de 9 estados, 55,5% de cobertura regional: BA, PE, CE, PB e AL) e totalizando 18 unidades federativas no projeto (mais de 66% do país coberto). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL (`https://sapl.al.al.leg.br/api/`: `aleal-deputados`, `aleal-parlamentares`, `aleal-mesa-diretora`, `aleal-filiacao` e `aleal-portal`). 27 deputados estaduais em exercício na 20ª Legislatura (2023–2027, id 35), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 27/27 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALERO (Rondônia): décimo nono ente federativo integrado em 2026-11-11 (ADR-0042), ampliando a cobertura da Região Norte para 3 estados (PA, AM e RO) e totalizando 19 unidades federativas no projeto (mais de 70% do país coberto). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL (`https://sapl.al.ro.leg.br/api/`: `alero-deputados`, `alero-parlamentares`, `alero-mesa-diretora`, `alero-filiacao` e `alero-portal`). 24 deputados estaduais em exercício na 11ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALEPI (Piauí): vigésimo ente federativo integrado em 2026-11-11 (ADR-0043), alcançando 6 de 9 estados na Região Nordeste (66,7% de cobertura regional: BA, PE, CE, PB, AL e PI) e totalizando o marco de 20 unidades federativas no projeto (quase 75% do território nacional coberto). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL (`https://sapl.al.pi.leg.br/api/`: `alepi-deputados`, `alepi-parlamentares`, `alepi-mesa-diretora`, `alepi-filiacao` e `alepi-portal`). 30 deputados estaduais em exercício na 20ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 30/30 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALRN (Rio Grande do Norte): vigésimo primeiro ente federativo integrado em 2026-11-11 (ADR-0044), alcançando 7 de 9 estados na Região Nordeste (77,8% de cobertura regional: BA, PE, CE, PB, AL, PI e RN) e totalizando 21 unidades federativas no projeto (mais de 77% do território nacional coberto). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via portal oficial da ALRN (`https://www.al.rn.leg.br/`: `alrn-deputados`, `alrn-parlamentares`, `alrn-mesa-diretora` e `alrn-portal`). 24 deputados estaduais em exercício na 63ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALETO (Tocantins): vigésimo segundo ente federativo integrado em 2026-11-11 (ADR-0046), ampliando a cobertura da Região Norte para 4 estados (PA, AM, RO e TO) e alcançando o total de 22 unidades federativas no projeto (mais de 81% do território nacional coberto). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL 3.1 (`https://sapl.al.to.leg.br/api/`: `aleto-deputados`, `aleto-parlamentares`, `aleto-mesa-diretora`, `aleto-filiacao`, `aleto-proposicoes` e `aleto-portal`). 24 deputados estaduais titulares da 10ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias, proposições legislativas e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALESE (Sergipe): vigésimo terceiro ente federativo integrado em 2026-11-11 (ADR-0047), alcançando 8 de 9 estados na Região Nordeste (88,9% de cobertura regional: BA, PE, CE, PB, AL, PI, RN e SE) e totalizando 23 unidades federativas no projeto (mais de 85% do território nacional coberto). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via portal oficial da ALESE (`https://al.se.leg.br/`: `alese-deputados`, `alese-parlamentares`, `alese-mesa-diretora` e `alese-portal`). 24 deputados estaduais em exercício na 20ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias e composição da Mesa Diretora da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna. Proposições e comissões implementadas em 2026-11-13 (`alese-proposicoes`), pela consulta de produção legislativa do sistema da casa (`consulta-producao.aspx`, por autor e tipo) e pela ficha do parlamentar. No ensaio local de 2026-11-13, 419 arquivos coletados em 16 minutos, sem falha: 27.800 proposições de 2022 a 2026 nos 24 deputados (todos com ao menos uma) e 329 cargos em órgãos e comissões. Nos 16 deputados sem produção anterior a 2022, o total publicado é igual à contagem que a ficha da fonte mostra. No mesmo dia a casa passou à coleta local cifrada (ADR-0034) e entrou no túnel (ADR-0029): ver "Limitações conhecidas". No site desde a publicação de 2026-11-13 das 13:04 UTC: 24 perfis, 27.801 proposições (todos os deputados com ao menos uma) e 329 cargos em órgãos e comissões.
    - ALEMA (Maranhão): vigésimo quarto ente federativo integrado em 2026-11-11 (ADR-0048), completando o marco histórico de 100% de cobertura federativa na Região Nordeste (todos os 9 estados integrados: BA, PE, CE, PB, AL, PI, RN, SE e MA) e totalizando 24 unidades federativas no projeto (quase 90% do território nacional coberto: 23 estados mais o Distrito Federal). Portal oficial da ALEMA (`https://www.al.ma.leg.br/`: `alema-deputados`, `alema-parlamentares`, `alema-mesa-diretora` e `alema-portal`). Em 2026-11-12 passou à coleta local cifrada (ADR-0034) e entrou no túnel (ADR-0029) após timeout TCP no runner dos EUA; coleta local validou 43 perfis normalizados. Cruzamento determinístico de deputados com candidaturas do TSE via nomes civis e de urna.
    - ALEAC (Acre): vigésimo quinto ente federativo integrado em 2026-11-11 (ADR-0049), ampliando a cobertura da Região Norte para 5 de 7 estados (71,4%: PA, AM, RO, TO e AC) e alcançando o marco de 25 unidades federativas no projeto (mais de 92% do território nacional coberto: 24 estados mais o Distrito Federal). Coleta aberta diretamente no CI do GitHub Actions sem bloqueio geográfico via API REST nativa do SAPL 3 (`https://sapl.al.ac.leg.br/api/`: `aleac-deputados`, `aleac-parlamentares`, `aleac-mesa-diretora`, `aleac-filiacao`, `aleac-proposicoes` e `aleac-portal`). 24 deputados estaduais titulares da 16ª Legislatura (2023–2027), com fotografias oficiais, mandatos, filiações partidárias, proposições legislativas e composição da Mesa Diretora nas sessões legislativas da legislatura. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna.
    - ALERR (Roraima): vigésimo sexto ente federativo integrado em 2026-11-11 (ADR-0050), ampliando a cobertura da Região Norte para 6 de 7 estados (85,7%: PA, AM, RO, TO, AC e RR) e totalizando 26 unidades federativas no projeto (mais de 96% do território nacional coberto: 25 estados mais o Distrito Federal). API REST nativa do SAPL 3 (`https://sapl.al.rr.leg.br/api/`: `alerr-deputados`, `alerr-parlamentares`, `alerr-mesa-diretora`, `alerr-filiacao`, `alerr-proposicoes` e `alerr-portal`). Em 2026-11-12 passou à coleta local cifrada (ADR-0034) após HTTP 403 no runner dos EUA; coleta local validou 25 perfis normalizados. Cruzamento determinístico de deputados com candidaturas do TSE via nomes civis e de urna.
    - ALAP (Amapá): vigésimo sétimo ente federativo integrado em 2026-11-11 (ADR-0051), completando o marco histórico definitivo de 100% DE COBERTURA FEDERATIVA NACIONAL (todos os 26 estados mais o Distrito Federal plenamente integrados no projeto Atuação Pública: 100% do território nacional coberto). Portal oficial da ALAP (`https://www.al.ap.leg.br/`: `alap-deputados`, `alap-parlamentares`, `alap-mesa-diretora`, `alap-ceap` e `alap-portal`). Em 2026-11-12 passou à coleta local cifrada (ADR-0034) e entrou no túnel (ADR-0029) após timeout TCP no runner dos EUA; coleta local validou 24 deputados estaduais em exercício normalizados. Cruzamento determinístico de 24/24 deputados com candidaturas do TSE via nomes civis e de urna. Despesas da CEAP implementadas em 2026-11-12 (`alap-ceap`), pelos endpoints PHP do portal de transparência (`mes_ceap_json.php`, `gabinete_ceap_json.php`, `pagina.php?pg=ceap&acao=buscar` e `ceap_exibir_detalhado.php`), de 2023-02 a 2026-09. No ensaio local de 2026-11-12, duas normalizações iguais: 6.013 lançamentos nos 24 deputados em exercício, R$ 39.368.932,56, com 5.662 CNPJ e 5.392 números de documento. Quatro gabinetes sem perfil em exercício ficaram de fora (CARLOS LOBATO - MDB, DELEGADO INÁCIO - PDT, KAKA BARBOSA - PL e PAULO NOGUEIRA - PT).
    - Túnel pelo Brasil (ADR-0029): `scripts/tunel-brasil.sh` e o checklist de manutenção passaram a encaminhar também `transparencia.al.rs.gov.br:443`, `www3.al.es.gov.br:443`, `ple.cl.df.gov.br:443`, `sapl.al.ac.leg.br:443`, `sapl.al.rr.leg.br:443`, `www.al.ma.leg.br:443` e `www.al.ap.leg.br:443`.
    - Correções de normalização e trava do TSE AP (2026-11-12): `Alrn`, `Alese`, `Alema` e `Alap` passaram a ler HTMLs compactados `.gz` via `Texto.lerArquivo`, com ensaio local ao vivo validando 24 perfis em ALRN, 24 em ALESE, 43 em ALEMA, 25 em ALERR e 24 em ALAP e testes unitários gravando `.html.gz`. Pendência aberta no `publish`: `consulta_cand_2026_AP.csv` do TSE foi publicado em 2026-11-12 com cargos proporcionais em `#NULO`, acionando a trava do ADR-0006 para `tse-30002530514`, `tse-30002536305` e `tse-30002536306`; o workflow `dados.yml` passou a repassar `vars.ETL_PERMITIR_REMOCAO` para liberação explícita quando confirmada ou até o TSE restabelecer os dados. Na execução de 2026-11-12 das 23:08 UTC, o `publish` passou com a variável vazia. Na publicação resultante (2026-11-13 das 00:19 UTC), os três identificadores não estão no índice nem nos aliases. Conferido em 2026-11-13: a execução de 2026-11-12 das 21:17 UTC rodou com os três identificadores em `ETL_PERMITIR_REMOCAO`, e a variável foi apagada depois. Ver "Limitações conhecidas".

    | Casa | Despesas | Proposições com autor | Votações nominais |
    |---|---|---|---|
    | ALERJ | implementado em 2026-11-07; fallback dos 70 em exercício em 2026-11-08 | o sistema Domino recusa parâmetros de listagem | não encontrado |
    | ALECE | implementado em 2026-11-07 | implementado em 2026-11-08 | implementado em 2026-11-07 |
    | ALEGO | implementado em 2026-11-06 | API NoPaper, autor por nome | implementado em 2026-11-08 |
    | ALEP | bloqueado por reCAPTCHA | implementado em 2026-11-07 | implementado em 2026-11-07, pelo nome civil do TSE |
    | ALMG | implementado, pela coleta local cifrada | implementado em 2026-11-07, pela coleta local cifrada | só em texto livre na tramitação |
    | ALBA | implementado em 2026-11-10, pela lista anual do portal; fornecedor só no detalhe | implementado em 2026-11-10, pela API NoPaper, autor pelo nome civil | não encontrado em 2026-11-10: sessões só com documentos e presença (presença em alba-presenca) |
    | CLDF | testado em 2026-11-07 e não implementado: data ambígua nos arquivos do CKAN | implementado em 2026-11-07, pela coleta local cifrada | exige login |
    | ALEPE | implementado em 2026-11-07, pela coleta local cifrada | implementado em 2026-11-07, pela coleta local cifrada | só resultado agregado |
    | ALES | implementado em 2026-11-08, pela coleta local cifrada | implementado em 2026-11-07, pela coleta local cifrada | boletins em PDF |
    | ALRS | implementado em 2026-11-08, pela coleta local cifrada | implementado em 2026-11-08, pela coleta local cifrada | implementado em 2026-11-07, pela coleta local cifrada |
    | ALESC | implementado em 2026-11-06 | implementado em 2026-11-08 | implementado em 2026-11-10, pelo extrato de votação do e-Legis; lista só quem votou; no site desde 2026-11-10 |
    | ALEPA | painel interno de BI, sem fornecedor | callback de componente, paginação não validada | implementado em 2026-11-10, por HTML por GET: lista mensal (`/Legislativo/VotacoesNominais?ano={ano}&mes={mês}`, 12 por página) e detalhe por votação com as seções SIM, NÃO, ABSTENÇÃO e NÃO VOTARAM, nome e partido; 198 votações de 2022 a 2026, no site desde 2026-11-10 |
    | ALMT | não implementado | não implementado | não implementado (Mesa Diretora integrada em orgaos_e_frentes) |
    | ALEMS | não implementado | não implementado | não implementado (Mesa Diretora integrada em orgaos_e_frentes) |
    | ALPB | não implementado | implementado via SAPL (ADR-0045) | implementado em 2026-11-14 via SAPL (ADR-0063), com presença em sessão plenária; só quem tem voto registrado; publicado em 2026-11-15 |
    | ALEAM | não implementado | implementado via SAPL (ADR-0045) | implementado em 2026-11-14 via SAPL (ADR-0063), com presença em sessão plenária; só quem tem voto registrado; publicado em 2026-11-15 |
    | ALEAL | não implementado | implementado via SAPL (ADR-0045) | não coletado: os registros de sessão do SAPL terminam em 2019 (ADR-0063) |
    | ALERO | não implementado | implementado via SAPL (ADR-0045) | implementado em 2026-11-14 via SAPL (ADR-0063), com presença em sessão plenária; só quem tem voto registrado; publicado em 2026-11-15 |
    | ALEPI | não implementado | implementado via SAPL (ADR-0045) | implementado em 2026-11-14 via SAPL (ADR-0063), com presença em sessão plenária; só quem tem voto registrado; publicado em 2026-11-15 |
    | ALRN | não implementado | não implementado | não encontrado (Mesa Diretora integrada em orgaos_e_frentes) |
    | ALETO | não implementado | implementado via SAPL (ADR-0046) | não coletado: a sondagem de 2026-11-14 parou na verificação do certificado do servidor (ADR-0063) |
    | ALESE | não implementado | implementado em 2026-11-13 (`alese-proposicoes` e comissões no portal legislativo); 27.800 proposições e 329 cargos em comissões, pela coleta local cifrada e túnel | não encontrado (Mesa Diretora e comissões integradas em `orgaos_e_frentes`) |
    | ALEMA | não implementado | não implementado | não implementado (cargos em órgãos em `orgaos_e_frentes`) |
    | ALEAC | não implementado | implementado via SAPL (ADR-0049) | implementado em 2026-11-14 via SAPL (ADR-0063), com presença em sessão plenária; no ensaio local, 709 votos e 3.027 presenças em 25 perfis; publicado em 2026-11-15 |
    | ALERR | não implementado | implementado via SAPL (ADR-0050) | não coletado: o SAPL não tem votação registrada (ADR-0063) |
    | ALAP | implementado em 2026-11-12, pela coleta local cifrada; CEAP por gabinete e subelemento desde 2023-02 | não implementado | não encontrado |

24. Terceiro município: Caraguatatuba, Câmara Municipal e Prefeitura (ADR-0057): concluído e publicado em 2026-11-13.
    - Fontes catalogadas e validadas em `docs/FONTES.md`: sistema legislativo da Câmara (`caraguatatuba-camara-sagl`), portal da Câmara (`caraguatatuba-camara-portal`), Portal da Transparência do município (`caraguatatuba-transparencia`) e Diário Oficial (`caraguatatuba-pmc-diario-oficial`).
    - Modelo e identificador: `sagl-3510500-{cod_parlamentar}` e chave `caraguatatuba` em `ids_externos`. Cargo `vereador`, esfera `municipal`, ente `3510500`.
    - Adaptador `Caraguatatuba.java` (`CaraguatatubaTest.java`, 31 testes com dado sintético): fichas, matérias por autor e ano, composição das comissões, listas de presença e diárias.
    - Primeira coleta, com o cliente do projeto: 199 arquivos em 5 minutos e meio, a 1 segundo por servidor, sem falha. O cache bruto ocupa 3,4 MB.
    - Ensaio local: 24 vereadores com mandato a partir de 2022 (15 em exercício), 3.859 proposições, 80 sessões com presença (1.178 presenças, 11 faltas justificadas e 1 falta; 10 licenças ficam fora) e 46 diárias em 9 vereadores.
    - As contagens do ensaio batem com as do levantamento, feito à parte sobre as mesmas páginas. Nenhuma matéria anunciada pela pesquisa ficou sem leitura.
    - Vínculo com o TSE: a unidade eleitoral `63118` entra desde 2020. Os 24 vereadores foram vinculados pelo nome civil que a Câmara publica.
    - Executivo: prefeito e vice de 2020 e de 2024, com regras de mandato do ente `3510500`. Despesas da prefeitura pelo TCE-SP: 75.146 pagamentos de 2022 a 2024 e 46.173 de 2025 a 2026.
    - No ensaio, 28 perfis do município: 24 vereadores, 2 prefeitos e 2 vices. Todos passaram no schema, sem rejeição.
    - Privacidade: telefone, e-mail e biografia saem da ficha antes do cache; das diárias, só as de vereador são gravadas, sem nome e sem matrícula. As 25 fichas do cache foram conferidas.
    - Site: município nos rótulos, nome da coleta em "Estado das coletas", título e nota próprios para as despesas na esfera municipal, nota das proposições e dos atos, e selo de liderança que quebra a linha.
    - Pipeline e workflow: registro em `Main.java`, `Publicador.java`, `Vinculo.java`, `Tse.java` e `TceSp.java`, e passo `fetch caraguatatuba` em `.github/workflows/dados.yml`.
    - Recorte da prestação de contas refeito quando a cobertura muda. No ensaio, o `fetch tse` refez as cinco eleições em 2 minutos, e o `normalize tse` achou prestação de contas em 77.877 candidaturas.
    - Verificação: 375 testes do ETL, 22 unitários do site e 93 de ponta a ponta, com axe nos dois temas, no desktop e no celular. No site local com os dados do ensaio, as páginas do município abriram sem erro de console e sem requisição a terceiros.
    - Publicação em quatro execuções do `dados`, todas com sucesso. Às 21:32 UTC, o TSE: recorte refeito e prefeitos e vices no site. Às 21:47, o TCE-SP: despesas da prefeitura. Às 22:04, a Câmara: o sistema legislativo não aceitou conexão do runner, e o alerta de coleta abriu a issue 15. Às 22:54, a Câmara pela coleta local cifrada (ADR-0034): os 24 vereadores entraram, e a issue fechou sozinha.
    - No site, na publicação das 22:58 UTC: 2.551 perfis, 28 do município (24 vereadores, 2 prefeitos e 2 vices), com as mesmas contagens do ensaio local. Os 24 vereadores têm candidaturas e financiamento. Nenhum bloco sem fonte nem marcado como desatualizado.
    - Conferência no site publicado: as nove páginas do município abriram no Chromium, no WebKit e no Firefox, em 390 e 1366 px e nos dois temas, sem erro de console, sem rolagem lateral e sem requisição a terceiros. 108 varreduras do axe nessas páginas e 56 nas rotas gerais, sem violação.
    - Não validado: leitor de tela real e aparelho real. O portal da Câmara e o portal da transparência a partir do runner.

25. Sigla de partido unificada pela grafia do TSE (ADR-0058): concluído e publicado em 2026-11-14.
    - `Partidos.java` (`PartidosTest.java`): a sigla do perfil vira a do arquivo de candidaturas do TSE da eleição mais recente em que o partido aparece. A tabela de nomes por extenso e abreviações tem 11 entradas.
    - No índice de 2026-11-13 das 22:58 UTC havia 57 grafias. União Brasil tinha 7 e Republicanos, 6. Quem filtrava por `UNIÃO` via 182 dos 224 perfis do partido.
    - Ensaio local com 2.369 perfis: a sigla mudou em 173, e o índice ficou com 32 partidos mais "Sem partido". Nenhuma grafia ficou sem correspondência.
    - Endereço de foto: entidade HTML trocada e caractere não ASCII em percent-encoding, na publicação. Os 4 endereços com defeito saíram corretos no ensaio.
    - No site, na publicação de 2026-11-14 das 00:38 UTC: a sigla mudou em 186 dos 2.551 perfis, e o índice ficou com 32 partidos mais "Sem partido". Nenhuma grafia ficou sem correspondência. Nenhum outro campo do índice mudou, e nenhum perfil entrou ou saiu.
    - No site, nenhum endereço de foto com entidade HTML, espaço ou caractere não ASCII.
26. Pendências fechadas e publicadas em 2026-11-14.
    - Destino e motivo das diárias de Caraguatatuba: campo `descricao`, opcional, no schema de despesa. No ensaio, as diárias saíram com a descrição e as despesas das outras casas, sem o campo.
    - Cartão "Total no período" com valor de R$ 100 milhões para cima em letra menor, numa linha só.
    - README com o escopo de hoje.
    - No site: as 46 diárias têm descrição, 42 com destino e motivo e 4 só com motivo, porque a fonte traz só um traço no destino. Nenhuma descrição com padrão de CPF, e-mail ou telefone. As despesas das outras casas saem sem o campo.
    - No site: o total das despesas da prefeitura, de R$ 1,9 bilhão, fica numa linha só em 1366 e em 390 px, no Chromium, no WebKit e no Firefox.
    - Verificação: 386 testes do ETL, 23 unitários do site e 95 de ponta a ponta. No site publicado, 56 varreduras do axe nas rotas gerais, no Chromium, e 108 nas páginas de Caraguatatuba, no Chromium, no WebKit e no Firefox: sem violação, sem erro de console e sem requisição a terceiros. As páginas de Caraguatatuba abriram sem rolagem lateral.
    - Não validado: leitor de tela real e aparelho real.
27. Coleta local agendada (ADR-0034): scripts prontos, instalada e validada em 2026-11-14.
    - `scripts/semente-enviar.sh`: o asset leva a impressão da chave no nome, e o pacote anterior fica até o envio seguinte. A troca deixa de ter a janela em que uma execução do `dados` ficava sem semente.
    - `scripts/semente-agendada.sh` e `scripts/semente-agendar.sh`: coleta diária pelo launchd, num clone separado do de trabalho.
    - `scripts/alerta-coleta.sh`: issue também quando a última coleta válida passa de três dias com status "ok", que é a semente antiga.
    - Ensaios locais: restauração com pacote e chave descartáveis em seis situações, alerta com nove cursores fabricados e envio em simulação (22 itens, 173 MB).
    - Instalação na máquina do mantenedor: agente do launchd com execução diária, num clone separado do de trabalho. Duas execuções disparadas à mão pelo launchd, uma em simulação e uma real, as duas com saída 0.
    - A execução real coletou as onze casas, enviou o pacote (22 itens, 177 MB) com a impressão da chave no nome e trocou o segredo às 00:33 UTC. O release guarda o pacote novo e o anterior.
    - O `dados` das 00:34 UTC restaurou esse pacote e publicou. No site, as onze casas saíram com status "ok" e coleta entre 00:11 e 00:32 UTC do mesmo dia.
    - Em 2026-11-18, a execução disparada pelo calendário do launchd começou no horário e foi encerrada antes do envio. Nos outros dias até 2026-11-19, a máquina estava desligada no horário (seção "Coleta local na entrada da sessão"). Em 2026-11-20, a execução pelo calendário foi do começo ao envio. Não validado: a coleta com a máquina dormindo no horário.
28. Tarefas pequenas de `docs/TAREFAS.md`: feitas e publicadas em 2026-11-14. Os planos de 2018 chegaram com a coleta de 2026-11-15.
    - Glossário das siglas de voto do Senado em `docs/METODOLOGIA.md`. O nome por extenso de cada sigla foi conferido com o campo `descricaoVotoParlamentar` do cache bruto de 2022 a 2026 (48.188 votos). A frase que explica cada sigla é leitura do projeto, sem definição oficial conferida.
    - Apelidos de bancada na orientação de voto (`Orientacao.java`): de 1 para 5 rótulos (`PROGRES`, `PODEMOS`, `REPUBLICA` e `UNIAOBRASIL`, além de `PROGRESSISTAS`).
    - Palavras de juízo no lint de `normalize contrib` (`Contrib.java`): a lista foi ampliada e segue gerando só aviso.
    - Planos de governo de 2018 (`Tse.java`): a listagem dos ZIPs de propostas passa a cobrir as eleições gerais desde 2018. A eleição municipal de 2020 fica fora. A coleta de 2018 rodou no CI em 2026-11-15, e o dado publicado traz plano de governo em candidatura de 2018. Não validado: o link na página do perfil.
29. Paginação de órgãos, comissões e frentes (ADR-0062): implementado e publicado em 2026-11-14.
    - Medido antes, nos dados publicados localmente: 71 perfis acima de 200 KB. O maior, `cam-98057.json`, tinha 280.138 bytes, 189.455 deles em 648 registros de órgãos e frentes.
    - Perfil com até 40 registros segue com a lista inteira. Acima disso, o perfil traz `por_tipo`, `recentes` e o endereço de `politicos/{id}/orgaos_e_frentes.json.gz`, com a lista completa.
    - `recentes` mantém todos os órgãos e comissões, as frentes com cargo de liderança e até 20 das demais frentes.
    - Schemas `detalhe` e `politico` com as duas formas do bloco, com exemplos válidos e inválidos.
    - No site, a tabela mostra `recentes` e um botão que baixa a lista completa na própria seção.
    - Ensaio local com 2.368 perfis: nenhum perfil acima de 200 KB. O maior ficou com 170.979 bytes, e `cam-98057.json`, com 129.771.
30. Votações nominais e presença nas assembleias em SAPL (ADR-0063): implementado em 2026-11-14 para ALPB, ALEAM, ALERO, ALEPI e ALEAC, publicado em 2026-11-15.
    - Auxiliar `SaplSessao.java` (`SaplSessaoTest.java`), usado pelos cinco adaptadores. Duas fontes novas por casa em `contrib/fontes.yaml` e em `docs/FONTES.md`: `{casa}-votacoes` e `{casa}-presenca`.
    - Os campos `ip` e `user` de `votoparlamentar` saem antes de a página ir para o cache bruto.
    - Perfil com os blocos `votos`, `participacao_votacoes` e `eventos`. A presença sai como "registrada".
    - Ensaio local da ALEAC, com coleta, normalização e publicação: 238 arquivos em 1 minuto, sem falha. Os 25 perfis saíram com votos e com presença: 709 votos, 39 linhas de participação por ano e 3.027 presenças. Nenhuma chave `ip` ou `user` no cache bruto.
    - Workflow `dados`: o passo da ALEAM passa a 25 minutos de orçamento e 30 de limite, para a primeira carga de mais de 63 mil votos.
    - Primeira carga no CI em 2026-11-15, na execução agendada do `dados`. No site, entre os perfis com identificador da casa, têm votos 24 de 24 na ALEAC, 48 de 55 na ALPB, 25 de 25 na ALEAM, 26 de 26 na ALERO e 40 de 41 na ALEPI. Têm presença 24, 54, 25, 26 e 41.
    - Um perfil de cada casa abre no Chromium com os blocos de votos e de presença, sem erro de console e sem requisição a terceiros.
    - Conferência dos votos contra a fonte nas quatro casas sem ensaio local: feita em 2026-11-17 (ADR-0068).
31. Metadados de candidatos, partidos, navegação de fontes e WCAG 2.2 AA (ADR-0064): implementado e publicado em 2026-11-14.
    - `Texto.capitalizarNome`: nome do TSE todo em maiúsculas ou todo em minúsculas vira nome próprio no perfil. O `nome_urna` das candidaturas segue como na fonte.
    - Nome completo do partido por tabela de código (`Partidos.nomeCompleto` e `rotulos.ts`), sem mudar o schema do índice. Aparece no filtro, no selo do perfil e no Lado a lado, e a busca indexa o nome por extenso.
    - Legenda dos tipos de proposição nos resumos, e nota de eventos com as cinco assembleias do ADR-0063.
    - "Estado das coletas" liga cada fonte à seção dela em `#/fontes`. Um teste confere todas as âncoras contra os títulos de `docs/FONTES.md`.
    - WCAG 2.2 AA: alvo mínimo nos links isolados, foco não encoberto pelo cabeçalho fixo da tabela e `Escape` no sumário móvel.
    - Não validado: leitor de tela real, aparelho real e teste com pessoas.
32. Verificação dos itens 28 a 31, em 2026-11-14, na cópia de trabalho: 413 testes do ETL, 27 unitários do site e 103 de ponta a ponta (1 pulado), com axe nas regras da WCAG 2.2 AA, nos dois temas, no desktop e no celular emulado. Sem falha.
    - Publicado em 2026-11-14 pelo workflow `dados`, com a fonte `contrib`, no commit `80ac36f`, com o CI verde. No site, 14 rotas abrem no Chromium em 1366 e 390 px, sem erro de console e sem requisição a terceiros.
    - Depois da publicação, conferir no site: o tamanho dos perfis, os blocos de votos e de presença das cinco assembleias, os nomes dos perfis vindos só do TSE e os planos de governo de 2018.

### Redes sociais

- Perfil verificado do político como fonte T1, só com snapshot arquivado.
- Rótulo obrigatório: "declaração do próprio político".
- Endereços de redes e sites declarados ao TSE (ADR-0031): concluído em 2026-11-06.
  - Fonte `tse-dados-abertos`: `rede_social_candidato_{ano}.zip` de 2018 a 2026. Só o endereço entra, sem conteúdo da página.
  - Cada candidatura publica `redes_declaradas`; o topo do perfil mostra os endereços da candidatura mais recente que declarou algum, como declaração do próprio candidato.
  - Ensaio local: 99.386 endereços nas candidaturas cobertas; 1.758 dos 1.833 perfis com candidatura mostram endereços. Ficaram fora 2.583 por telefone, e-mail ou CPF, 6.381 por não serem endereço e 463 além do limite de 20 por candidatura.
  - Testes: telefone e e-mail, esquema, texto que não é endereço e nome da rede (`TseTest`), exemplos de schema, fluxo e WCAG no E2E.

### Processos judiciais, sanções e condenações

Só entram depois de um ADR que defina:

- critérios de fonte oficial;
- status processual explícito em cada registro;
- regra de presunção de inocência na exibição.

### Fora do escopo até novo ADR

Contas de usuário, comentários, denúncias e análises automáticas.
