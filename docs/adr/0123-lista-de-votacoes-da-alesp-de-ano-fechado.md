# ADR-0123: Lista de votações da ALESP de ano fechado

- **Status**: Aceita
- **Data**: 2026-12-06

## Contexto

A coleta das votações nominais do plenário da ALESP pede a lista de cada ano na API (ADR-0102). A lista do ano corrente renova todo dia. A de ano fechado fica no cache e não renova mais (`Politica.porAno`).

Conferido em 2026-12-06:

- As listas de 2022 a 2025 estão no cache desde 2026-11-30. A de 2024 tem 41 votações.
- A API lista hoje 42 votações em 2024. A que falta no cache é a de 2024-04-16, da 12ª Sessão Extraordinária. O relatório dela está na pasta de sempre e responde.
- A votação não está no site, e os votos dos deputados nela também não.

## Decisão

1. A lista de ano fechado renova uma vez por semana: no seu dia de rodízio ou com mais de uma semana. A do ano corrente segue renovando todo dia.
2. O relatório segue pedido uma vez só, porque não muda depois de publicado.

## Consequências

- As quatro listas fechadas passam de uma semana no cache em 2026-12-07, depois do horário da coleta. Elas renovam na execução de 2026-12-08, que publica a votação de 2024-04-16.
- O custo é de quatro pedidos por semana, de cerca de 30 KB cada.
- A votação que a fonte incluir depois num ano fechado entra no site em até uma semana. A que sair da lista sai também do site.

## Limitações

- Não validado: por que a fonte incluiu a votação de 2024 só depois de 2026-11-30.

## Alternativas consideradas

- **Manter o ano fechado no cache**: descartada. A votação de 2024-04-16 ficaria fora do site para sempre.
- **Renovar todo dia as listas fechadas**: descartada. A fonte muda pouco o ano fechado, e uma semana basta.
