# ADR-0109: Decretos do Governo de Sergipe

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

Dezesseis governos seguiam sem nenhum bloco do Executivo no site.
A sondagem de 2026-11-28 achou o LegisOn, o portal da legislação do Estado de Sergipe (`https://legislacao.se.gov.br/`), respondendo.

Conferido em 2026-12-03, de uma rede no Brasil:

- O portal é uma aplicação em JavaScript e usa uma API aberta, sem documentação pública: `https://api.legislacao.se.gov.br/api/v1/public/acts`.
- A consulta aceita o tipo do ato, o ano, a ordem e a página. O tipo 4 é "Decreto Numerado". A página tem no máximo 50 atos, e o total vai no cabeçalho `x-pagination`.
- Cada ato traz o identificador, o número, o tipo, a data do ato, a da publicação e a ementa.
- A página de cada decreto no portal é `decreto-numerado/{número}`.
- A numeração recomeçou em 2022. São 1.616 decretos numerados de 2022 a 2026: 232, 317, 372, 413 e 282 por ano.
- Um número tem letra ("400-A"), e um decreto está cadastrado duas vezes (nº 1.572).
- O Decreto nº 29.030 aparece em 2023, com a data de 2023-02-05. Os vizinhos da série anterior (nº 29.029 e nº 29.031) são de 2013-02-05, e o 29.030 não está na lista de 2013. O arquivo do ato termina em "05 de janeiro de 2013". O ano do cadastro está errado.
- A lista não diz quem assinou. Nos arquivos de cinco decretos, dois de 2022 e três de 2023 a 2026, quem assina é o governador de cada período.
- A série mistura decretos gerais com decretos de pessoal. Nos de convocação de militar da reserva, a ementa traz o nome da pessoa.

## Decisão

1. Um adaptador `executivose`, com a fonte T0 `se-legison`: os decretos numerados, desde 2022.
2. Uma consulta por página de 50, por ano. O ano aberto renova todo dia, com todas as páginas. O ano fechado vem do cache.
3. Os decretos de pessoal ficam de fora, pela ementa: a que começa por nomear, exonerar, designar, reconduzir ou redistribuir, e a que convoca militar da reserva remunerada.
4. O número de cinco dígitos é da série anterior e fica de fora. O Decreto nº 29.030 sairia no perfil de um governador que não o editou.
5. O decreto cadastrado duas vezes, com o mesmo número e a mesma data, entra uma vez.
6. O identificador é o do ato no portal (`se-legison-34482`). A data publicada é a do ato.
7. A ementa passa pela remoção de CPF, telefone e e-mail.
8. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).
9. A fonte vem da semente da coleta local (ADR-0034). No CI, o passo só roda sem a semente.

## Consequências

- 1.401 decretos de 2022 a 2026: 216, 282, 335, 322 e 246 por ano. Todos têm ementa.
- A coleta completa são 35 consultas.

## Limitações

- A regra dos decretos de pessoal é por texto. Pode deixar entrar um decreto de pessoal com outra redação e pode tirar um decreto geral.
- A lista não informa quem assinou cada ato. O decreto assinado por governador em exercício vai para o titular do período.
- A API é a do portal, sem documentação pública, e pode mudar sem aviso.
- O ano fechado não é coletado de novo. O decreto cadastrado depois do fim de março do ano seguinte fica fora até uma coleta sem cache.
- Em 2026-12-03, a API respondeu 200 a uma sonda do Globalping na AWS, nos EUA, e não aceitou conexão das sondas na Microsoft, nos EUA, e na Hetzner, na Alemanha. O runner do GitHub fica na rede da Microsoft.
- O link leva à página do portal pelo número do decreto. Conferido no código do portal, não em cada decreto.

## Alternativas consideradas

- **Publicar todos os decretos numerados**: descartada. A convocação de militar da reserva traz nome de pessoa que não é agente político.
- **Corrigir a data do Decreto nº 29.030 para 2013**: descartada. O ETL não corrige a fonte, e 2013 está fora da cobertura.
- **Coletar no CI**: descartada nesta etapa, pelas sondas que não conectaram.
