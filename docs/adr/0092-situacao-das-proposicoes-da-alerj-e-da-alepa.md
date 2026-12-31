# ADR-0092: Situação das proposições da ALERJ e decisão do Governo nas da ALEPA

- **Status**: Aceita
- **Data**: 2026-11-23

## Contexto

As proposições da ALERJ (ADR-0078) e da ALEPA (ADR-0087) saíam com a situação nula.
O ADR-0088 deixou as duas de fora: na ALERJ, cada documento levava de 20 s a 45 s; na ALEPA, a situação só sai na página de detalhe.

Medido em 2026-11-23, da rede do mantenedor:

- ALERJ: o nome `alerjln1.alerj.rj.gov.br` resolve para dois endereços. Um não aceita conexão; o outro responde em 0,2 s. O mesmo vale para `docigp.alerj.rj.gov.br`. A demora medida antes era a espera pelo endereço parado, não a resposta do servidor.
- O cliente HTTP da JDK só tenta o primeiro endereço do nome. Com 20 conexões sem resposta, a coleta da ALERJ levou 10 min 53 s.
- ALERJ: o sistema não tem campo de situação. A visão de tramitação (`e00a7c3c8652b69a83256cca00646ee5`) lista, abaixo do cadastro de cada proposição, um documento por andamento: distribuição, parecer, votação, despacho, arquivo, resultado final. A pesquisa dessa visão pelo prefixo do código devolve os andamentos de cem proposições por consulta.
- ALEPA: a página de detalhe leva cerca de 7 s no servidor, para 3.680 proposições. O link de cada cartão da lista já traz três códigos: `situacao`, `decisao` e `veto`.

## Decisão

1. O ETL registra um resolvedor de endereços (`EnderecoQueResponde`, pela interface `InetAddressResolverProvider` da JDK). Só para os hosts que a fonte registra, ele testa a conexão na porta 443, com limite de 3 s, e põe na frente o primeiro endereço que aceita. Os outros hosts seguem com a resolução padrão, sem teste.
2. A coleta da ALERJ registra os dois hosts.
3. ALERJ: a coleta lê a tramitação pelo prefixo de nove dígitos do código (`AAAATTNNN`), das proposições mais novas para as mais velhas. No limite de 1.000 linhas, a consulta se divide pelo dígito seguinte. Cada consulta renova uma vez por semana.
4. ALERJ: a situação de cada proposição sai dos andamentos, nesta ordem:
   - o resultado final que a Assembleia registra ("Resultado Final: Lei 10387/2024");
   - sem ele, o último andamento com data;
   - sem nenhum andamento com data, a distribuição que aguarda parecer ("Distribuição: Comissão de Constituição e Justiça; Relator: ...").
5. O texto é o da linha da fonte, sem o código da proposição e sem rótulo vazio ("Parecer:").
6. A linha sem código ("Tramitação de Autógrafo; Envio ao Poder Executivo") é da proposição da linha anterior. A linha de outra proposição, que a pesquisa por texto traz, fica de fora.
7. A data da visão é MM/DD/AAAA. Em parte das distribuições, a data do parecer é texto digitado em dia e mês ("16/9/2026", "13/11/2026"): sem os dois dígitos, ou com o primeiro campo acima de 12, vale dia e mês. Data fora da legislatura ou depois de hoje fica sem efeito.
8. ALEPA: a situação publicada é a decisão do Governo sobre o projeto, pelos códigos do link: `decisao=0`, "Decisão do Governo: sanção"; `decisao=1` com `veto=0`, "Decisão do Governo: veto total"; com `veto=1`, "Decisão do Governo: veto parcial". Sem decisão (`decisao=-1`), a situação segue nula.

## Consequências

- ALERJ: 11.405 das 11.510 proposições têm situação: 3.492 pelo resultado final, 4.298 pelo último andamento com data e 3.615 pela distribuição que aguarda parecer. Das 105 sem situação, 94 não têm nenhum andamento.
- Nas 9.773 com autoria ligada a deputado: 4.375 em distribuição, 3.158 com resultado final (2.287 resoluções e 859 leis), 921 com despacho e 752 arquivadas.
- A coleta da ALERJ, com o cache do dia, levou 1 min 10 s, sem tentativa com falha. A carga inicial da tramitação são 133 consultas, em cerca de 3 min.
- ALEPA: 1.563 das 3.178 autorias têm a decisão do Governo: 1.451 sanções, 70 vetos totais e 42 vetos parciais. Não há chamada nova.

## Limitações

- ALERJ: na visão, as linhas sem data vêm depois das datadas, fora da ordem do tempo. A proposição que já teve parecer numa comissão e aguarda a seguinte sai com o último parecer dado, não com a comissão em que está.
- ALERJ: o último andamento pode ser um passo administrativo ("Despacho: Proposição; Encaminhado a Secretaria Geral da Mesa Diretora"), e não uma situação no sentido estrito.
- ALERJ: data digitada em dia e mês com os dois dígitos e o dia até 12 ("05/11/2026") é lida como mês e dia. Das 664 datas reconhecidas como dia e mês, 140 têm os dois dígitos; a estimativa é de cerca de 90 linhas lidas errado, entre 40 mil com data. A data não é publicada: o erro só pode trocar qual andamento é o último.
- ALERJ: o projeto de lei arquivado depois de virar lei sai com o resultado final, não com o arquivamento.
- ALEPA: o que a Assembleia decide depois sobre o veto não entra. A situação da página de detalhe ("EM ANDAMENTO", "ARQUIVADO", "RETIRADO") não é coletada. PEC, PDL e PR, que não vão à sanção, seguem sem situação.
- ALEPA: o significado dos códigos não está documentado pela fonte. Foi conferido em 44 páginas de detalhe: 12 de 12 com `decisao=0` trazem "SANÇÃO GOVERNAMENTAL"; 6 de 6 com `veto=0`, "VETADO TOTALMENTE"; 7 de 7 com `veto=1`, "VETADO PARCIALMENTE"; nas 19 sem decisão, não há decisão do Governo na tramitação.
- Não validado: o resolvedor no runner do GitHub, de onde o endereço parado pode ser outro ou nenhum.

## Alternativas consideradas

- **Ler o documento de cada proposição da ALERJ**: descartada. São 11.510 chamadas, contra 133 pela visão de tramitação.
- **Usar a distribuição pendente como estado atual, mesmo com andamento datado**: descartada. Em 442 proposições arquivadas, a distribuição sem parecer aparece depois do arquivamento.
- **Ler o detalhe de cada proposição da ALEPA**: descartada. Com 7 s por página, a carga inicial leva mais de 7 horas, e a renovação semanal das proposições em andamento, mais de 20 min por dia.

## Atualização em 2026-11-28

- O resolvedor funciona no runner do GitHub. Nas cinco execuções do `dados` de 2026-11-24 a 2026-11-28, o passo `fetch alerj` terminou sem falha, em 2 a 7 min.
- A execução de 2026-11-24 (45340580541) fez a primeira carga da tramitação: 160 arquivos em 7 min.
- No site, na publicação de 2026-11-28: os 70 perfis da ALERJ têm o bloco de proposições, e 1.382 das 1.392 proposições recentes trazem situação.
- Na mesma publicação, os 41 perfis da ALEPA têm o bloco, e 306 das 788 proposições recentes trazem a decisão do Governo, como no ensaio.

## Atualização em 2026-12-31: ALESC

- A coleta da ALESC saiu parcial nas dez execuções de 2026-12-27 a 2026-12-31, sempre com conexão recusada. Até 2026-12-26 não havia falha de conexão. A segunda tentativa do dia (ADR-0175) pediu a fonte nos cinco dias e não resolveu.
- Medido em 2026-12-31: `www`, `portalelegis`, `transparencia` e `leis.alesc.sc.gov.br` resolvem para os mesmos três endereços. Um deles recusa conexão na porta 443, e os outros dois respondem.
- A recusa é imediata. As três tentativas saem em poucos segundos, dentro do tempo em que a JDK guarda a mesma ordem de endereços, e o host sai do processo (ADR-0096).
- A coleta da ALESC registra os três hosts dela no resolvedor. A do Executivo de Santa Catarina registra `leis.alesc.sc.gov.br`, de onde vêm os decretos.
- Ensaio numa cópia dos dados, com o endereço parado na frente da resolução. Sem o registro, a ALESC não baixou nenhum arquivo, com nove conexões recusadas. Com o registro, baixou 217 arquivos em 3 minutos, sem tentativa com falha. Nos decretos, a coleta passou de 10 arquivos sem renovar para 13 baixados, e a fonte voltou a `ok`.
- No runner do GitHub, na primeira coleta com a mudança (2026-12-31, 18:10 UTC): 186 arquivos em 2 minutos, sem tentativa com falha. A fonte voltou a `ok`. Às 18:36 UTC, o endereço parado ainda recusava conexão.
- Limitação: é uma execução só, e o registro não diz em que ordem o DNS entregou os endereços nela.
