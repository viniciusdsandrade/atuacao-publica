# ADR-0177: Filtro de iniciativa na lista de proposições da ALESC

- **Status**: Aceita
- **Data**: 2026-12-23
- **Altera**: ADR-0021 (proposições da ALESC)

## Contexto

As proposições de cada deputado da ALESC vêm da lista do e-Legis, filtrada pela iniciativa: `?iniciativa={nome}`.

Conferido em 2026-12-23:

- O portal não recusa o nome que não conhece. Ele responde 200 com a lista da casa inteira, 35.271 proposições.
- Quatro perfis usavam um nome fora do filtro: `daniel-netto-candido`, `delegado-egidio`, `pedraeo-silvestre` e `profa-vanessa-da-rosa`. Os quatro são de quem já saiu, e entraram pelo ADR-0059.
- O site mostrava as mesmas 3.273 proposições em cada um dos quatro, como se fossem deles.
- As quatro listas somavam 1.312 das 1.616 páginas de proposições. Elas renovam no mesmo dia, e a coleta passava do limite de 22 minutos.

A página diz qual filtro aplicou: a opção vem marcada (`selected`) na lista de iniciativas. Sem filtro aplicado, nenhuma opção vem marcada.

## Decisão

1. **A lista só vale para o deputado se a página traz marcada a iniciativa dele.** A regra vale na coleta, que para na primeira página, e na normalização, que ignora a cópia antiga.
2. **Três nomes passam a usar a grafia do e-Legis**: `daniel-candido`, `pedrao-silvestre` e `vanessa-da-rosa`.
3. **O nome sem opção no filtro fica sem o bloco de proposições.** Hoje é só `delegado-egidio`. A normalização escreve no log quem ficou assim.
4. **O portal que conhece a iniciativa e não a aplica é falha.** Vale a cópia anterior, e a fonte fica parcial. O mesmo vale para a página sem o filtro.
5. **Duas grafias entram no mapa de nomes**: "Prof. Vanessa da Rosa" e "Daniel Cândido". Os votos e a presença deles ficavam sem perfil. As datas de despesa, presença e proposição de cada um coincidem.

## Consequências

- As 13.092 autorias erradas saem do site.
- A coleta das proposições cai de 1.616 para cerca de 310 páginas.
- `delegado-egidio` assina proposições que o site não lista no perfil dele. Elas aparecem com a autoria nas votações.
- Na legislatura nova, o deputado cujo nome o e-Legis grafar de outro modo aparece no log, e não com a lista da casa.

## Alternativas consideradas

- Aumentar o limite de tempo: descartado. A demora vinha das páginas erradas.
- Dividir as listas pelos dias da semana: descartado. Sem as quatro listas, o dia de renovação cabe no limite.
- Filtrar a lista inteira pela autoria, para `delegado-egidio`: descartado aqui. São 328 páginas por semana para um perfil.
