# ADR-0111: Presença em plenário da ALESP

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

A presença em plenário dos deputados da ALESP estava fora do site (ADR-0100).
A API do processo legislativo traz a lista de cada deputado e mês.

Conferido em 2026-12-03, da rede do mantenedor:

- `/lista-presenca-parlamentar/{matrícula}/{mês}/{ano}` devolve todas as sessões plenárias do mês, com a data, o título e a situação do deputado. A resposta leva de 0,1 a 0,5 s.
- Não há consulta por sessão nem arquivo com todos os deputados. As 142 rotas da documentação da API (`/v3/api-docs`) foram lidas.
- As legislaturas 19 e 20 têm 153 deputados. São 6.331 pares de deputado e mês de 2022-01 a 2026-12.
- O mês sem mandato vem como lista vazia.
- O mês é publicado com atraso: em 2026-12-03, outubro de 2026 tinha lista, e novembro não.
- Em 523 listas, de cinco meses de 2022 a 2026, há 13.355 registros e 14 situações. "Presente" tem 5.722, "Sessão não Deliberativa - com quórum regimental para abertura da sessão", 5.413, "Justificada", 816, "Ausência em Sessão Extraordinária", 300, e "Não Justificada", 35.
- As outras nove situações somam 1.069 registros: licença (saúde, maternidade, interesse particular e missão cultural), afastamento para outro cargo e trabalho da Casa fora do plenário (comissão de representação, CPI, audiência pública e "A Serviço do Poder Legislativo").
- A sessão não deliberativa não registra a presença nem a ausência de ninguém. Nas 26 sessões de maio de 2024, em 40 deputados, nenhuma tem "Presente" e "Sessão não Deliberativa" ao mesmo tempo.
- A página "Presença em Plenário" do site da ALESP mostra a mesma lista, com o texto da API, sem legenda.
- "Reunião" é a sessão que não abriu. A ementa da 7ª e a da 9ª de 2026 dizem "número insuficiente para a abertura dos trabalhos", com 11 e 20 presentes. São 39 reuniões na cobertura.

## Decisão

1. Uma fonte nova, `alesp-plenario-presenca`, no adaptador da ALESP. A presença vira um evento por sessão no bloco de eventos, com o tipo e o título da sessão e o local "Plenário".
2. "Presente" vira `registrada`; "Justificada", `ausencia_justificada`; "Não Justificada", `falta`.
3. "Ausência em Sessão Extraordinária" vira um valor novo do schema, `ausencia`: a fonte não diz se houve justificativa. O site mostra "Ausência", e a contagem por tipo a separa da presença.
4. Licença, afastamento, trabalho da Casa fora do plenário e sessão não deliberativa não viram evento. Elas não dizem se o deputado compareceu, e o motivo da licença pode ser de saúde.
5. O que fica de fora sai na coleta: o cache guarda só presença e ausência.
6. A lista é pedida por deputado e mês, dentro das legislaturas dele e da cobertura. Os três meses mais recentes renovam uma vez por semana. Os demais vêm do cache.
7. A coleta vai do mês mais novo ao mais antigo e é a última da ALESP. A lista que o orçamento do passo não alcança fica para a execução seguinte, e a fonte sai parcial até lá.

## Consequências

- A coleta completa, em 2026-12-03, leu as 6.331 listas em 26 min, sem falha. São 57.335 registros de 649 sessões: 46.087 "Presente", 7.402 "Justificada", 3.239 "Ausência em Sessão Extraordinária" e 607 "Não Justificada". Das listas, 1.759 ficam vazias.
- 147 perfis ganham a presença em plenário, seis deles de quem está hoje na Câmara dos Deputados.
- O cache cresce 10,3 MB, e 1,9 MB no pacote compactado. O site cresce 1,9 MB.
- O passo `fetch alesp` do CI tem 22 min de orçamento. A primeira carga levou duas execuções, em 2026-12-03. Depois dela são cerca de 45 consultas por dia.

## Limitações

- A lista do mês corrente só aparece semanas depois.
- Fevereiro de 2022 vem vazio em todos os deputados.
- Uma correção que a fonte faça num mês com mais de três meses não é vista.
- A sessão em que o deputado estava de licença ou em missão não aparece no perfil. A ausência de registro não quer dizer ausência na sessão.
- A presença é a do painel da fonte. O site não calcula taxa de presença.
- O link de origem de cada registro é a consulta da API, que devolve JSON.

## Alternativas consideradas

- **Ler `falta` em "Ausência em Sessão Extraordinária"**: descartada. O site afirmaria falta sem justificativa, e a fonte não diz isso.
- **Publicar a licença como situação**: descartada. Parte das licenças é de saúde, e as outras casas também não a publicam (ADR-0057).
- **Pedir a lista de todos os meses todo dia**: descartada. São milhares de consultas, e o mês antigo quase não muda.
- **Pular os meses em que o deputado não exerceu o mandato**: descartada. A API do exercício é outra consulta por deputado, e a lista vazia já diz isso.
