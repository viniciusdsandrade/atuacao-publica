# ADR-0108: Decretos do Governo do Paraná

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

Dezesseis governos seguiam sem nenhum bloco do Executivo no site.
A sondagem de 2026-11-28 achou o Sistema Estadual de Legislação do Paraná (`https://www.legislacao.pr.gov.br/legislacao/`), da Casa Civil, respondendo.

Conferido em 2026-12-03, de uma rede no Brasil:

- A lista de atos do portal responde a GET, em HTML e sem sessão: `listarAtosAno.do`, com o tipo 11 (decreto), o órgão 1100 (Poder Executivo), o ano e o mês. O mês 13 traz o ano inteiro.
- Um mês leva de 2 s a 3 s. O ano inteiro leva de 25 s a 54 s, com 2,4 MB a 3,8 MB.
- Cada linha traz o código do ato, a epígrafe ("Decreto 15959 - 1 de Dezembro de 2026"), a súmula e a data de publicação. A página diz quantos registros listou.
- A página de cada ato é `pesquisarAto.do?action=exibir&codAto={código}`.
- São 18.899 linhas de 2022 a 2026, de 18.874 atos: 2.909, 4.518, 3.987, 3.858 e 3.627 por ano da lista.
- A série é uma só. Cerca de 70% dela são decretos de pessoal: nomeação, exoneração, promoção, aposentadoria, cumprimento de decisão judicial. A súmula traz o nome do servidor e, em parte, o RG.
- A epígrafe é digitada à mão. A numeração recomeça a cada governo.
- O portal limita a taxa. A primeira versão do adaptador pedia um mês por vez, sem pausa. Na 20ª consulta em um minuto, o portal passou a responder 403, com "Acesso temporariamente bloqueado".

## Decisão

1. Um adaptador `executivopr`, com a fonte T0 `pr-legislacao`: os decretos gerais do Poder Executivo, desde 2022.
2. Os decretos de pessoal ficam de fora. Entra a súmula que começa por um verbo de uma lista fechada ("Altera", "Abre", "Regulamenta", "Homologa") e não tem marca de pessoal ("nomeia", "exonera", "perda do cargo", "RG").
3. A lista é fechada de propósito: a súmula que começa de outro jeito fica de fora, porque não dá para saber.
4. O corte é feito na coleta. O cache guarda só as linhas que entram, depois do total anunciado pela página. Página sem a marca da lista, ou com menos linhas que o total, falha e deixa a cópia anterior.
5. O ano fechado é uma consulta só. No ano aberto, uma consulta por mês: os dois meses mais recentes todo dia, e os outros em rodízio semanal.
6. Uma consulta a cada 15 s. São 16 na primeira coleta e cerca de quatro por dia depois dela.
7. O identificador é o do ato no portal (`pr-legislacao-400123`), porque o número se repete entre governos.
8. A data publicada é a do ato, da epígrafe. Epígrafe sem número ou sem data completa fica de fora.
9. A súmula passa pela remoção de CPF, telefone e e-mail.
10. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).

## Consequências

- 5.522 decretos de 2022 a 2026: 876, 1.265, 1.230, 1.027 e 1.124 por ano. Todos têm súmula.
- O cache ocupa 0,3 MB.
- A primeira coleta neste ritmo, em 2026-12-03, fez as 16 consultas em 4 min, sem bloqueio e sem falha.
- O passo `fetch executivopr` do CI tem 15 min de orçamento.

## Limitações

- A regra é por texto. Um decreto geral com outra redação fica de fora, e um decreto de pessoal que comece como um geral pode entrar.
- Nomes próprios ainda aparecem em decretos de homenagem, de luto oficial e de denominação de prédio. São atos gerais.
- Dois registros ficam de fora pela epígrafe: "Decreto 10655 - 1 de Abril de 202" e "Decreto CC 939".
- A lista não informa quem assinou cada ato.
- O ano fechado não é coletado de novo. O decreto cadastrado depois do fim de março do ano seguinte fica fora até uma coleta sem cache.
- Em 2026-12-03, o portal respondeu ao runner do GitHub e a sondas do Globalping na Microsoft e na AWS, nos EUA. Não respondeu à da Hetzner, na Alemanha.

## Alternativas consideradas

- **Publicar a série inteira**: descartada. A súmula de pessoal traz nome e RG de servidor que não é agente político.
- **Tirar os decretos de pessoal por uma lista de exclusão**: descartada. Cada redação nova deixaria passar um nome.
- **Uma consulta por mês em todos os anos**: descartada. São 60 consultas na primeira coleta, e o portal bloqueou na 20ª.
- **Uma consulta só para o ano aberto, todo dia**: descartada. São 3,8 MB e quase um minuto de servidor por dia, e quase tudo já está no cache.
