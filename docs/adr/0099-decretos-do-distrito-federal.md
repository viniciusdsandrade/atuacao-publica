# ADR-0099: Decretos do Governo do Distrito Federal

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

Depois de Mato Grosso do Sul (ADR-0095), dezoito governos seguiam sem nenhum bloco do Executivo no site.
A sondagem de 2026-11-28 achou o Sistema Integrado de Normas Jurídicas do Distrito Federal (SINJ-DF), `https://www.sinj.df.gov.br/sinj/`, respondendo.

Validado em 2026-11-28, da rede do mantenedor:

- A pesquisa de normas do SINJ-DF devolve JSON a um GET: `ashx/Datatable/ResultadoDePesquisaNormaDatatable.ashx`, com o tipo de norma, o ano de assinatura, a posição inicial e o tamanho da página.
- O tipo "Decreto" tem o código `27000000`. A página aceita 500 normas.
- Cada norma traz a chave, o número, a data de assinatura (dd/mm/aaaa), a ementa, a situação e as origens (órgão e sigla).
- O total do ano vem em `iTotalDisplayRecords`. A lista vem pela data, do mais novo ao mais antigo.
- A página de cada norma é `Norma/{chave}/{qualquer nome}.html`. O sistema acha a norma pela chave.
- Totais: 1.202 decretos em 2022, 1.282 em 2023, 1.333 em 2024, 1.409 em 2025 e 1.686 em 2026, até 2026-11-26.
- Em janeiro de 2023, seis decretos têm como origem o Gabinete de Intervenção Federal na Secretaria de Segurança Pública (sigla GIF-SSP), com numeração própria (1 a 4) ou sem número. Todos os outros são do Gabinete do Governador (sigla GAG).

## Decisão

1. Um adaptador `executivodf`, com a fonte T0 `df-sinj`: os decretos do Gabinete do Governador, desde 2022.
2. Uma consulta por página de 500, por ano de assinatura. O ano aberto renova todo dia, com todas as páginas. O ano fechado vem do cache.
3. Os decretos do Gabinete de Intervenção Federal ficam de fora. A intervenção não é ato do Governador.
4. Decreto sem número ou sem data de assinatura fica de fora.
5. O identificador leva o número (`df-dec-49809`). O número com ponto ("46.991") é o mesmo número.
6. A data publicada é a da assinatura.
7. A ementa passa pela remoção de CPF, telefone e e-mail.
8. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075), depois da sucessão de 2026 (ADR-0098).

## Consequências

- 6.906 decretos de 2022 a 2026, até 2026-11-26: 1.202, 1.276, 1.333, 1.409 e 1.686.
- Todos têm ementa. Nenhum número se repete.
- A coleta completa são 16 consultas, em 13 s. O cache ocupa 1 MB.
- O passo `fetch executivodf` do CI tem 7 min de orçamento.
- Ensaio de `publish` com o cache local: 3.021 perfis, sem rejeição do Distrito Federal. Ibaneis Rocha sai com 5.532 decretos, de 2022 a 2026-03-27. Celina Leão, com 1.374, de 2026-03-30 em diante.

## Limitações

- A lista não informa quem assinou cada ato. De 2023-01-09 a 2023-03-15, 205 dos 206 decretos trazem a assinatura da vice-governadora em exercício e saem no perfil do titular. A nota do bloco diz isso.
- O Decreto nº 44.230 sai com a data de 2022-02-13, como no cadastro do SINJ-DF. O texto do decreto diz 13 de fevereiro de 2023. O ETL não corrige a data da fonte.
- A numeração vai de 42.894 a 49.815, com 16 números fora das listas. A pesquisa pelo número não acha 44.096, 45.377 nem 48.126.
- O SINJ-DF avisa, em cada norma, que o texto não substitui o publicado no Diário Oficial do Distrito Federal.
- O ano fechado não é coletado de novo. O decreto cadastrado depois do fim de março do ano seguinte fica fora até uma coleta sem cache.
- Leis, leis complementares e outras normas do SINJ-DF não são coletadas.
- Em 2026-11-28, `www.sinj.df.gov.br` respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
- Em 2026-11-29, os dois endereços do host passaram a servir o certificado do TCDF (`*.tc.df.gov.br`), sem o nome `www.sinj.df.gov.br`. A coleta agendada do CI falhou na verificação do certificado, e a rede do mantenedor recebe o mesmo certificado. O ETL não desliga a verificação. Os decretos do DF entram quando o órgão corrigir o certificado. Até lá, o bloco fica de fora do site.
- Em 2026-12-01, depois da execução agendada do `dados`, o host voltou a servir o certificado próprio (`sinj.df.gov.br` e `www.sinj.df.gov.br`, da Sectigo, válido até 2027-04-14). As execuções de 2026-11-29 a 2026-12-01 falharam na verificação, e os decretos ficaram de fora. Da rede do mantenedor, `fetch executivodf` baixou 4 arquivos, sem falha. Não validado: a coleta no runner, na execução agendada seguinte.
- Em 2026-12-02, a execução agendada (46826069375) coletou o SINJ-DF no runner: 16 arquivos, sem falha, e 6.912 decretos normalizados. O `publish` gravou 3.041 perfis. O passo de alerta de fonte sem coleta válida falhou, por tempo esgotado na API do GitHub, e o deploy no Pages não rodou. Os decretos do DF chegam ao site na próxima execução com deploy.
- Na execução disparada em 2026-12-02 (46891215332), já com a correção do alerta, o deploy rodou. No site, `_meta/executivodf.json` sai com status `ok`, e os decretos do DF voltam: Ibaneis Rocha com 5.532 e Celina Leão com 1.382. O passo de alerta conferiu 50 fontes, sem falha.

## Alternativas consideradas

- **Ler a página de cada decreto, para saber quem assinou**: descartada. São 6.906 páginas, e a assinatura vem no fim do texto, sem campo próprio.
- **Usar a data de publicação no Diário Oficial**: descartada. A data de assinatura é a do ato, e é a que a pesquisa filtra.
- **Manter os decretos do Gabinete de Intervenção Federal**: descartada. São atos do interventor, não do Governador.
