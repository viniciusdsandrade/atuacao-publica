# ADR-0087: Proposições da ALEPA e sessão por cookie no cliente HTTP

- **Status**: Aceita
- **Data**: 2026-11-21

## Contexto

Na ALEPA, os 41 deputados tinham mandatos, comissões e votos (ADR-0040 e ADR-0064), sem proposições.
A página de proposições é um painel DevExpress. A primeira página sai do callback do painel (`/Legislativo/CallbackPanelProposicoes`), com o filtro de tipo e ano.
As seguintes saem do callback da lista de cartões (`/Legislativo/CardViewProposicoes`), com o estado cifrado que a página anterior devolve e o cookie de sessão (`ASP.NET_SessionId`) que o primeiro callback cria. Sem o cookie, a página seguinte vem vazia.
O cliente HTTP do ETL não guardava cookie.

## Decisão

1. O cliente HTTP passa a aceitar e reenviar cookies só dos hosts que pedem sessão (`Http.manterSessao`). Os outros hosts não recebem cookie, e o comportamento das outras fontes não muda.
2. A coleta da ALEPA traz PEC, PLC, PL, PDL e PR da 60ª legislatura (`alepa-proposicoes`). Cada tipo e ano é uma cadeia: a primeira página e as seguintes, cada uma com o estado da anterior, na mesma sessão.
3. O argumento do callback é prefixado pelos tamanhos, como o protocolo do DevExpress pede: "GB|20;12|PAGERONCLICK3|PN1;" pede a página 2, e da página 11 em diante os tamanhos mudam.
4. A cadeia é inteira ou nada. O ano fechado com a cadeia completa fica no cache; o ano aberto renova uma vez por semana. Na leitura, página de uma coleta mais velha que a primeira fica de fora.
5. Cada cartão traz autor, tipo, número, data e ementa. A autoria se liga pelo nome, com a grafia dos votos para os quatro deputados cujo nome na lista difere do perfil (Aveilton, Bordalo, Ronie e Torrinho).
6. A situação fica nula: só sai no detalhe de cada proposição.

## Consequências

- 3.680 proposições da legislatura (PL 3.211), com 3.178 autorias nos 41 deputados.
- Em cada tipo e ano, o número de cartões únicos é igual ao total que a fonte informa.

## Limitações

- A situação de cada proposição não é coletada.
- O estado da cadeia vale só na sessão: falha no meio refaz a cadeia inteira na execução seguinte.
- Não validado: se a ALEPA responde ao runner do GitHub, fora do Brasil, nesta página.

## Atualização em 2026-11-23

- A situação passa a trazer a decisão do Governo sobre o projeto (sanção, veto total ou veto parcial), pelos códigos que o link de cada cartão traz, sem chamada nova (ADR-0092).
- A situação da página de detalhe segue sem coleta: a página leva cerca de 7 s no servidor.

## Atualização em 2026-12-22: as votações também têm páginas

A lista mensal de votações nominais usa o mesmo componente das proposições. O HTML traz até 12 votações, e o portal só carrega as outras quando a pessoa rola a tela. A coleta lia as 12 primeiras e dava a lista como completa.

Quatro dos 60 meses, de janeiro de 2022 a dezembro de 2026, passam de 12. Cinco votações nunca entraram no site: a 7011, de junho de 2022, a 8038, de dezembro de 2023, e as 8281, 8286 e 8287, de outubro de 2024. Em dezembro de 2026, a 8889 e a 8901 passaram para a segunda página e sairiam do site na renovação semanal da lista.

1. A primeira página declara quantas páginas a lista tem. As seguintes vêm por POST de `/Legislativo/CardViewVotacoesNominais`, com o estado da página anterior, na mesma sessão.
2. Quando falta uma página, ou quando ela é mais velha que a primeira, a cadeia recomeça da primeira. Vale também para o ano fechado, que não seria pedido de novo.
3. O número de votações lidas é conferido com o de páginas declaradas. Se não bate, a fonte sai parcial, com o mês no motivo.

Coleta real em 2026-12-22: as quatro segundas páginas responderam. São 217 votações com voto: as 204 que estavam no site, as 5 que faltavam e as 8 de 2026-12-16. As 217 têm matéria e autoria.

Limitação: nenhum mês passou de 24 votações. A terceira página usa o mesmo pedido, mas não foi validada com a fonte.

## Atualização em 2026-12-23: a lista do mês corrente renova todo dia

Pelo rodízio semanal, a votação levava até uma semana para entrar no site. As oito de 2026-12-16 entraram em 2026-12-23.

1. A lista do mês corrente renova todo dia, com todas as páginas.
2. A do mês que acabou há até uma semana também. A sessão do último dia pode entrar na lista depois da virada do mês.
3. As demais listas e o detalhe de cada votação seguem no rodízio semanal. O detalhe que ainda não está no cache é pedido na hora.

O custo é de um pedido por página da lista: dois por dia em dezembro de 2026. O mês sem votação custa até três, porque a lista vazia é confirmada.

Coleta real em 2026-12-23, em pasta à parte, duas vezes seguidas. Na segunda, a lista de dezembro renovou de novo, com as duas páginas. Das outras 11 listas do ano, só veio a que estava no dia de rodízio.
