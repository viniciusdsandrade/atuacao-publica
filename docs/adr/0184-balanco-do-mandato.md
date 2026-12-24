# ADR-0184: Balanço do mandato

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0012

## Contexto

O perfil junta tudo o que o site tem de uma pessoa, desde 2019. Um deputado reeleito tem dois mandatos na mesma lista, e quem quer olhar só o atual precisa abrir ano por ano.
Em 2027, as posses vão de janeiro a fevereiro. É quando se pergunta o que foi feito no mandato que termina.
O dado já está publicado. Falta o recorte.

## Decisão

1. **Cada mandato de parlamentar tem uma página**, em `/politico/{id}/mandato/{início}`. Valem as datas da fonte: quatro anos na Câmara e nas assembleias, oito no Senado.
2. **A página traz cinco blocos**: participação em votações, votos no texto principal, projetos que viraram lei ou outra norma, despesas e emendas individuais. Os outros blocos continuam só no perfil.
3. **O registro entra pela casa e pela data.** A casa sai do `fonte_id`, como nas votações.
4. **O que só existe por mês ou por ano entra inteiro no mandato que cobre a maior parte do período.** No empate, vale o que começou depois. Quando dois mandatos dividem um ano, a página diz.
5. **A emenda entra no mandato em que o orçamento foi votado.** O projeto do orçamento é votado no fim do ano anterior (ADCT, art. 35, § 2º, III). A emenda ao orçamento de 2023 é do mandato que terminou em janeiro de 2023. Sem mandato na época, vale o do próprio ano.
6. **Duas linhas da fonte com o mesmo cargo e a mesma legislatura são um mandato só.** É como algumas casas registram a saída e a volta.
7. **A posse prevista fica fora**, e o cargo do Executivo também. Ele não tem voto nem projeto, e pede outro desenho.
8. **Nada vira nota.** Não há média, posição, percentual nem comparação com outra pessoa. Os projetos que viraram norma saem em lista, sem total e com o número de autores de cada um, como manda o item 12 do ADR-0155.
9. **Onde o site não tem o dado, a página diz.** Ela nunca mostra zero no lugar do que não foi coletado. Se uma lista não carrega, a página avisa e o resto continua.
10. **O perfil leva ao mandato mais recente**, e a página leva aos outros.

## Consequências

- Não há coleta nova nem arquivo novo. O navegador faz o recorte com os arquivos anuais do perfil: 21 kB na mediana e 449 kB no maior caso, medidos nos votos e nas proposições de 2023 a 2026.
- A regra fica em `web/src/app/mandatos.ts`, com testes.

## Verificação

- Nos 2.420 perfis com mandato de parlamentar, todo bloco de votos, despesas e proposições vem da casa de algum mandato da pessoa.
- A regra das emendas foi conferida nos dados. Dos 248 deputados e senadores que estrearam em fevereiro de 2023, nenhum tem emenda ao orçamento de 2023, e 226 têm ao de 2024. Dos 292 que saíram em janeiro de 2023, 215 têm emenda ao de 2023, e nenhum ao de 2024.

## Alternativas consideradas

- Fixar 2023 a 2026: descartado. O mandato de senador tem oito anos, e o de vereador vai de 2025 a 2028.
- Publicar um arquivo por mandato: descartado. Repetiria dado que já está nos arquivos anuais.
- Contar pelo ano em que o projeto virou lei, e não pelo da apresentação: descartado. A fonte não traz essa data em campo próprio.
- Comparar com a média da casa: descartado. É ranking com outro nome.

## Limitações

- Registro com data fora de todos os mandatos fica só no perfil. É o caso das casas em que o site tem só a legislatura atual e proposições de 2022.
- Nas assembleias e nas câmaras municipais, a página não separa o voto no texto principal nem o projeto que virou lei. Ela leva às listas de cada ano.
- A página não tem HTML próprio. Quem a compartilha vê a prévia geral do site.
