# ADR-0095: Decretos do Governo de Mato Grosso do Sul

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O levantamento do ADR-0075 testou dez estados. Mato Grosso do Sul não estava entre eles.
Depois de Santa Catarina (ADR-0093), dezenove governos seguiam sem nenhum bloco do Executivo no site.

O Governo de Mato Grosso do Sul mantém a base "Consultar Legislação", da Governadoria, em Lotus Domino: `https://aacpdappls.net.ms.gov.br/appls/legislacao/secoge/govato.nsf`.

Validado em 2026-11-28, da rede do mantenedor:

- A base tem uma visão por tipo de norma: Decreto, Decreto "E", Lei Estadual, Lei Complementar, Emenda Constitucional e outras.
- Cada visão agrupa as normas por ano. Com `?ReadViewEntries`, a visão vem em XML.
- A linha de cada ano traz a posição dela na visão e o total de normas.
- A linha de cada decreto traz o identificador do documento, o título e a ementa.
- O título traz o número e a data do ato: "DECRETO Nº 16.814, DE 17 DE NOVEMBRO DE 2026."
- Uma consulta devolve um ano inteiro: `?ReadViewEntries&Start={posição}&Expand={posição}&Count={total+1}`.
- Cada consulta responde em menos de 1 s.
- Os decretos saem em duas séries. Os numerados seguem uma sequência só, que não recomeça. Os decretos "E", de efeito concreto (desapropriação, situação de emergência, ponto facultativo), são numerados a cada ano.

## Decisão

1. Um adaptador `executivoms`, com a fonte T0 `ms-legislacao`: os decretos das duas séries, desde 2022.
2. Em cada série, uma consulta lista os anos, e uma consulta traz cada ano. O ano aberto renova todo dia. O ano fechado vem do cache.
3. O total do ano faz parte da consulta. O ano fechado que ganhar um decreto depois é coletado de novo.
4. A data publicada é a do ato, lida do título.
5. O identificador do decreto numerado leva o número (`ms-dec-16814`). O do decreto "E" leva o ano e o número (`ms-dece-2026-93`).
6. O número com letra é outro decreto: "Decreto nº 16.077-A" sai como `ms-dec-16077-a`.
7. O decreto "E" lançado também na visão dos numerados, com o mesmo número, a mesma data e a mesma ementa, fica uma vez só, como decreto "E".
8. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).

## Consequências

- 1.512 decretos de 2022 a 2026, até 2026-11-26.
- 967 numerados: 230 em 2022, 280 em 2023, 187 em 2024, 179 em 2025 e 91 em 2026. A numeração vai de 15.849 a 16.814, sem lacuna.
- 545 decretos "E": 177 em 2022, 130 em 2023, 98 em 2024, 47 em 2025 e 93 em 2026. Em cada ano, a numeração vai de 1 ao total, sem lacuna.
- Todos os títulos seguem o padrão, e todos os decretos têm ementa.
- A coleta completa são 12 consultas, em 4 s. O cache ocupa 0,2 MB.
- O passo `fetch executivoms` do CI tem 7 min de orçamento.
- Ensaio de `publish` com o cache local: 3.004 perfis, sem rejeição de Mato Grosso do Sul. Eduardo Riedel sai com 1.105 decretos, de 2023 em diante. Reinaldo Azambuja, governador até 2023-01-01, sai com os 407 de 2022.

## Limitações

- A lista não informa quem assinou cada ato.
- A base avisa que o texto é informativo e que vale o publicado no Diário Oficial.
- Um decreto "E" de 2026, o nº 68, aparece também na visão dos numerados, como "Decreto nº 68". O ETL fica com o decreto "E".
- O título fora do padrão fica de fora. Em 2026-11-28, nenhum.
- A consulta de cada ano depende da posição do ano na visão. Quando um ano novo entra, os anos fechados são coletados de novo, uma vez.
- Outras visões da base não são coletadas: Lei Estadual, Lei Complementar, Emenda Constitucional, Decreto "E" Conjunto, Decreto-Lei, Resolução e Mensagem Vetada.
- A base responde ao runner do GitHub: nas execuções agendadas do `dados` de 2026-11-29 a 2026-12-01, `fetch executivoms` baixou 4 arquivos e leu 8 do cache, sem falha. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.

## Alternativas consideradas

- **Pedir a visão inteira expandida, numa consulta só**: descartada. A consulta traz anos fora da cobertura e cresce a cada ano.
- **Ler o documento de cada decreto**: descartada. A lista já traz número, data e ementa.
- **Coletar só os decretos numerados**: descartada. Os decretos "E" também são atos do Governador, e a mesma leitura serve às duas séries.
