# ADR-0101: Decretos do Governo do Acre

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

Depois do Distrito Federal (ADR-0099), dezessete governos seguiam sem nenhum bloco do Executivo no site.
A sondagem de 2026-11-28 apontou, para os próximos, os portais de AM, AC e MT.

Conferido em 2026-11-28, da rede do mantenedor:

- Acre: o LEGIS, Portal da Legislação do Estado (`https://legis.ac.gov.br/`), responde. A página de decretos do menu (`principal/3`) tem 12 MB e traz todas as normas do portal, numa tabela por tipo.
- Cada linha da tabela de decretos traz o identificador da norma no portal, o título com o número e a data do ato ("Decreto nº 11.975, de 05/11/2026"), a data de publicação no Diário Oficial e a ementa.
- O portal avisa: "serão disponibilizados apenas os decretos normativos editados ou alterados após o mês de maio de 2020", e "não serão disponibilizados decretos exclusivamente de pessoal".
- De 2022 a 2026, a tabela tem 721 decretos. 716 são da série principal, de 10.967 a 11.975: 71% dos números da faixa. Os outros cinco são decretos conjuntos, numerados de 1 a 4, e o "Decreto nº 751", de 2023-01-12.
- Amazonas: o Legisla.AM (`legisla.imprensaoficial.am.gov.br`) tem a categoria "Decretos Numerados", com 38 decretos de 2022 a 2026. No mesmo período, a numeração vai de 45.550 a 54.565.
- Mato Grosso: a busca de legislação da ALMT (`www.al.mt.gov.br/norma-juridica`) tem oito tipos de norma: Constituição, Emenda Constitucional, Lei Complementar, Lei Ordinária, Lei Delegada, Decreto Legislativo, Resolução e Ato. Nenhum é decreto do Executivo. O portal de legislação do governo (`legislacao.mt.gov.br`) responde com um desafio do Cloudflare.

## Decisão

1. Um adaptador `executivoac`, com a fonte T0 `ac-legis`: os decretos da tabela do LEGIS, desde 2022.
2. A página é coletada todo dia. O cache guarda só a tabela de decretos, compactada. Sem a tabela, a derivação falha e a cópia anterior fica.
3. O identificador é o da norma no portal (`ac-legis-6908`): os decretos conjuntos têm numeração própria.
4. A data publicada é a do ato, lida do título. A ementa passa pela remoção de CPF, telefone e e-mail.
5. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075), depois da sucessão de 2026 (ADR-0074).
6. A nota do bloco diz que a base é parcial.
7. Amazonas e Mato Grosso ficam sem adaptador. No Amazonas, a base teria menos de 1% dos decretos. Em Mato Grosso, a base acessível não tem decretos do Executivo.

## Consequências

- 721 decretos de 2022 a 2026, até 2026-11-05: 188 em 2022, 156 em 2023, 151 em 2024, 124 em 2025 e 102 em 2026.
- Cinco decretos saem sem ementa, como na fonte.
- A coleta é uma consulta, em menos de 2 s. O cache ocupa 0,1 MB.
- O passo `fetch executivoac` do CI tem 7 min de orçamento.
- Ensaio de `publish` com o cache local: 3.021 perfis, sem rejeição nova. Gladson Cameli sai com 655 decretos, até 2026-04-01; Mailza Gomes, com 66, de 2026-04-02 em diante.
- O mapa de governos estaduais do `Vinculo` passa de `Map.of` a `Map.ofEntries`: `Map.of` aceita até dez pares, e o Acre é o 11º governo.

## Limitações

- A base é parcial: só decretos normativos, editados ou alterados depois de maio de 2020. Da série principal de 2022 a 2026, tem 71% dos números: 94% em 2022 e de 61% a 71% nos anos seguintes.
- A lista não informa quem assinou cada ato.
- O portal tem natureza consultiva e não substitui o Diário Oficial do Estado.
- A página traz todas as normas do portal, e cresce com elas. Em 2026-11-28, 12 MB.
- O LEGIS responde ao runner do GitHub: nas execuções agendadas do `dados` de 2026-11-29 a 2026-12-01, `fetch executivoac` baixou o arquivo do dia, sem falha. Em 2026-11-28, respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
- AM e MT seguem sem fonte de decretos. Não avaliados: o Diário Oficial do Amazonas e o IOMAT, de Mato Grosso, que publicam os decretos em edição.

## Alternativas consideradas

- **Ler a página de cada decreto**: descartada. A tabela já traz número, data e ementa.
- **Publicar os 38 decretos do Legisla.AM**: descartada. O bloco daria a impressão de que o governo do Amazonas editou 38 decretos em cinco anos.
- **Ler as leis da ALMT como atos do Governador de Mato Grosso**: não avaliada nesta etapa. A base não diz quem promulgou cada lei.
