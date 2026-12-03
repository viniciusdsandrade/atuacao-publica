# ADR-0106: Data da Mesa Diretora nas casas em SAPL

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ensaio da virada de 2027 mostrou que o site publica datas erradas para cargos da Mesa Diretora em oito assembleias: ALEAC, ALEAL, ALEAM, ALEPI, ALERO, ALERR, ALETO e ALPB.

- No SAPL, a Mesa pode vir sem `data_inicio` e sem `data_fim`. Nas Mesas desde 2023, é o caso de todas, menos duas da ALPB e duas da ALETO.
- Em sete casas, o adaptador estimava a data procurando um ano no texto da Mesa. O texto traz também o período da legislatura: "Mesa da 4º (2026 - 2026) (Atual) sessao da 16ª (2023 - 2027) (Atual) Legislatura". O primeiro ano procurado era 2023, e ele está em todos os textos.
- Por isso, as quatro Mesas da legislatura saíam com o mesmo período, o da primeira. Na ALERO e na ALEAC, as Mesas de 2020 a 2022 também saíam com ele.
- Sem achar ano nenhum, ou sem a Mesa na lista coletada, o registro ficava com o período da legislatura inteira.
- Em 2027, a Mesa nova da legislatura nova cairia em um período de 2023 a 2027.

Conferido em 2026-12-03, nas oito casas:

- Toda Mesa tem `sessao_legislativa`, e `/api/parlamentares/sessaolegislativa/` dá o início e o fim de cada sessão. Exemplo: a Mesa 56 da ALEAC está na sessão 67, de 2026-02-03 a 2026-12-31.
- A ALEAM e a ALPB pediam a lista de Mesas sem o tamanho da página: a resposta traz 10 de 16 e 10 de 18.
- A ALPB pedia só a primeira página da composição, com 100 de 186 linhas. Cada Mesa dela tem 17 membros, e o site mostrava 10.

## Decisão

1. A Mesa sem data própria fica com as datas da sessão legislativa a que a fonte a liga.
2. Sem a data da Mesa e sem a da sessão, o registro sai sem data. O projeto não estima a data nem usa o período da legislatura.
3. A regra fica em `SaplMesa` e vale para as oito casas. A coleta pede as sessões legislativas uma vez por semana.
4. A lista de Mesas e a composição de cada Mesa são pedidas com a página inteira. A ALPB passa a pedir a composição por Mesa, como as outras.

## Consequências

- No ensaio com os dados locais, as datas mudam em 250 dos 405 registros de Mesa das oito casas. Na ALPB, entram os 7 membros que faltavam em cada Mesa, e os registros passam de 30 a 51.
- Os cargos na Mesa de 2026 aparecem como de 2026. Antes, apareciam como de 2023 a 2025.
- Na virada de 2027, a Mesa nova não cai no período da legislatura encerrada. A composição dela entra com a legislatura nova de cada adaptador (ADR-0071).

## Limitações

- A sessão legislativa é o período de trabalho da casa naquele ano. O mandato regimental da Mesa, de dois anos na maioria das casas, não está na fonte. A pessoa que ficou no mesmo cargo por dois anos sai em duas linhas.
- A fonte não tem a composição da Mesa de 2026 da ALPB, nem as Mesas da ALEAL depois de 2024.
- A substituição no meio da sessão não tem data na fonte. As duas pessoas saem com o período inteiro da sessão.

## Alternativas consideradas

- **Corrigir a leitura do texto, usando só o primeiro parêntese**: descartada. Ela daria o ano, e a fonte tem a data.
- **Usar o biênio do regimento**: descartada. A fonte registra a Mesa por sessão legislativa.
- **Tirar a Mesa sem data própria**: descartada. A fonte dá a composição e a sessão.
