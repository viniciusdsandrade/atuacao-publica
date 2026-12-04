# ADR-0119: Datas e composição de órgão só da fonte

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ADR-0106 tirou a data estimada da Mesa Diretora nas oito casas em SAPL.
A conferência do ADR-0118 achou o mesmo defeito fora delas.

- **ALEMA**: a Mesa era uma lista fixa no código, com a página de deputados como origem. A página não traz a Mesa. O terceiro vice-presidente estava errado, e a Mesa de 2023 e 2024 não existia no site.
- **ALESE**: a página da Mesa traz os dois biênios lado a lado, e o segundo está sem nomes. A Mesa de 2023 a 2025 saía como de 2023 a 2027.
- **ALAP e ALRN**: a página lista a Mesa atual, sem data. Ela saía com o período da legislatura inteira.
- **ALEMS**: a página diz "Fevereiro de 2023 a Janeiro de 2025". As datas estavam fixas no código.
- **ALMT**: a página traz o período de cada sessão legislativa. Sem ele, o cargo sairia com a legislatura inteira. Nos dados de 2026-12-04, todas as sessões traziam o período.
- **Comissões de ALBA, ALECE, ALEGO, ALEP, ALEPA, ALEPE, ALES, ALESC e CLDF**: a página lista a composição atual, sem data. O início saía como o da legislatura em 2.304 registros normalizados.
- **ALRS**: o campo `situacaoComissao` é "SIM" na comissão encerrada. O adaptador lia como em andamento, até 2027-01-31. A fonte tinha 1.149 participações encerradas, que viravam 602 registros publicados, e o nome de muitas delas traz o ano, de 1999 a 2026.

## Decisão

1. A data de órgão sai da fonte. Sem ela, o registro sai sem data, em todas as casas. É a regra do ADR-0106.
2. A Mesa da ALEMA vem da API pública do sistema legislativo, que já é a fonte das proposições (ADR-0079): as sessões legislativas da legislatura, a Mesa de cada sessão e a composição de cada Mesa. O período é o da sessão, como no ADR-0106. A composição traz só nome e cargo. Os endpoints de parlamentar continuam fora.
3. A Mesa da ALESE tem o período do biênio da coluna. A da ALEMS tem o período escrito na página.
4. A comissão encerrada da ALRS sai com o papel "Membro (comissão encerrada)".

## Consequências

- O perfil não mostra mais início de comissão que a fonte não registra.
- A liderança na Mesa da ALESE some do alto do perfil: a fonte não preenche o segundo biênio.
- Na ALEMA, entram a Mesa de 2023 e a de 2024, e quem ficou no mesmo cargo por dois anos sai em duas linhas.

## Limitações

- Sem data, o site trata a participação como atual. Isso vale enquanto a página da casa listar a pessoa.
- A fonte da ALRS não diz o papel nem as datas.
- A API da ALEMA não tem o terceiro vice-presidente de 2025.
- O 2º secretário da ALEMA em 2023 e 2024 não está na listagem nem no histórico da casa, e não tem perfil. Esses dois cargos ficam fora: são 33 dos 35 da API.
- O período da sessão da ALEMA começa em 2023-01-01, antes da posse de 2023-02-01. O projeto não corrige.

## Alternativas consideradas

- **Manter o início da legislatura como aproximação**: descartada. Quem chegou no meio aparecia na comissão antes de ter mandato.
- **Tirar as comissões encerradas da ALRS**: descartada. A participação é dado da fonte.
- **Contar a data a partir da primeira captura**: descartada. Ela é a data da coleta, e não a da posse na comissão.
