# ADR-0093: Decretos do Governo de Santa Catarina

- **Status**: Aceita
- **Data**: 2026-11-23

## Contexto

O levantamento do ADR-0075 deixou os decretos de Santa Catarina pendentes: os filtros do portal de legislação não tinham sido validados (ADR-0089).
A Procuradoria-Geral do Estado aponta, para os decretos do Chefe do Poder Executivo, a pesquisa da legislação estadual da ALESC (`https://leis.alesc.sc.gov.br/executivo`).

Validado em 2026-11-23, da rede do mantenedor:

- A pesquisa aceita os filtros na URL: `tipo_ato_normativo` (a descrição do tipo, "Decreto Executivo", e não o código), `ano`, `sort` (`data_asc`, `data_desc` ou `relevancia`), `pageSize` (5, 10, 20, 30, 40 ou 50) e `page`.
- A página não tem API pública separada. O site (Next.js) entrega o resultado dentro da página, nos dados que manda ao navegador: o objeto `resultadoPesquisa`, com a paginação (`totalItems`, `hasMoreItems`) e cada ato.
- Cada ato traz o identificador da fonte, o número, o ano, a data do ato, o título, a ementa, o tema e o tipo.
- Cada página responde em menos de 1 s.

## Decisão

1. Um adaptador `executivosc`, com a fonte T0 `alesc-legislacao`: os decretos do Executivo de cada ano, desde 2022, 50 por página, em ordem de data.
2. O ETL lê o objeto `resultadoPesquisa` da página. A coleta de cada ano para na página que informa não haver mais itens.
3. O ano aberto renova todo dia: são menos de dez páginas. O ano fechado vem do cache.
4. A data publicada é a do ato (`data-ato-normativo`), não a da publicação no Diário Oficial.
5. O número do decreto recomeça a cada governo: o de 2022 vai até 2.400, e o de 2023 volta ao 1. O identificador do registro leva o ano (`sc-dec-2026-1634`).
6. Só entra o tipo "Decreto Executivo". Ato sem número, sem ano ou sem data fica de fora.
7. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).

## Consequências

- 1.999 decretos de 2022 a 2026: 531 em 2022, 304 em 2023, 282 em 2024, 485 em 2025 e 397 em 2026, até o Decreto nº 1.821, de 2026-11-18.
- A coleta completa são 42 páginas, em 18 s. Em cada ano, o número de decretos lidos é igual ao total que a fonte informa.
- O passo `fetch executivosc` do CI tem 7 min de orçamento.

## Limitações

- A base não traz todos os decretos numerados. De 2023 a 2026, a numeração vai de 1 a 1.821, e a base tem 1.466 números; em 2022, tem 531 dos 739 da faixa. A fonte não diz o critério.
- A base tem registro com erro: o Decreto nº 635 aparece em 2023-06-26 e em 2024-06-26, com a mesma ementa, e um "Decreto nº 31" aparece em 2026-10-28, fora da sequência do ano. O ETL publica o que a fonte traz.
- A ementa de 2022 e de 2023 vem em maiúsculas.
- A fonte não informa quem assinou cada ato.
- O formato dos dados dentro da página é interno do site e pode mudar sem aviso. Se mudar, a página deixa de trazer o resultado, e a coleta para na primeira página do ano, com o cache anterior.
- Decreto de ano fechado que entrar na base depois não é coletado.
- Não validado: se `leis.alesc.sc.gov.br` responde ao runner do GitHub, fora do Brasil.

## Alternativas consideradas

- **Diário Oficial do Estado**: descartada. O portal não tem pesquisa estruturada por tipo de ato.
- **Ler o texto de cada decreto**: descartada. A lista já traz número, data e ementa.

## Atualização em 2026-11-28

- O portal responde ao runner do GitHub. Na execução do `dados` de 2026-11-24 (45340580541), a primeira depois do push, o passo `fetch executivosc` baixou as 42 páginas em 18 s, sem falha.
- Nas quatro execuções seguintes, de 2026-11-25 a 2026-11-28, o passo levou de 8 s a 9 s: 8 ou 9 páginas do ano aberto e 34 do cache.
- No site, na publicação de 2026-11-28: Carlos Moisés com 531 decretos, e Jorginho Mello com 1.481, até 2026-11-24.
