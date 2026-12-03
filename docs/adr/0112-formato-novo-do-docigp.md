# ADR-0112: Formato novo do DOCIGP

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

A verba de gabinete da ALERJ vem da API do DOCIGP desde 2026-11-07.
A coleta passou a receber HTTP 500: em 7 arquivos na execução 46891215332, de 2026-12-02, e em 20 nas execuções 47026671272, 47030475994 e 47051558046, de 2026-12-03.

Conferido em 2026-12-03:

- O servidor responde 500 a quem envia `Accept: application/json`, em todos os endereços. A quem envia `Accept: */*`, responde 200, em JSON.
- O JSON mudou. A lista de meses do deputado não traz mais os lançamentos, e cada página tem 10 itens, e não 20.
- Os lançamentos ficam em `/budgets/{mês}/entries`, 10 por página. O mês informa quantos são (`entries_count`) e o dia da última mudança (`updated_at`).
- Cada lista tem o seu parâmetro de página: `congressmanBudgetsPage` na de meses e `entriesPage` na de lançamentos. Na de meses, `page`, `per_page` e `pageSize` são ignorados, e a resposta é a página 1.
- Em dois deputados, os lançamentos do formato novo têm os mesmos ids, datas, valores, centros de custo, documentos e fornecedores da cópia antiga.
- `sum_debit` e `sum_credit` não batem com a soma dos lançamentos. Incluem transportes que a lista não mostra.
- O dia da última mudança do mês é anterior ao do lançamento mais novo em 12 de 2.530 meses da cópia antiga.
- Baixar tudo de novo são 4.321 páginas de lançamentos e cerca de 300 de meses.

O adaptador tinha um risco: se o servidor voltasse a aceitar `application/json` no formato novo, as cópias boas dariam lugar a meses sem lançamento.

## Decisão

1. A verba de gabinete sai de `Alerj` para uma classe própria, `AlerjDespesas`.
2. A coleta pede `Accept: */*`, com 2 segundos entre pedidos.
3. As páginas antigas, com os lançamentos, seguem no cache e servem de base. Nenhuma é pedida de novo.
4. A lista de meses de cada deputado renova uma vez por semana, com todas as páginas no mesmo dia. A que ficou incompleta renova na execução seguinte.
5. Os lançamentos de um mês só são pedidos quando a cópia não está em dia:
   - na cópia antiga, está em dia o mês com o mesmo número de lançamentos e o mesmo dia de mudança da lista;
   - na cópia nova, está em dia o mês completo e capturado dois dias depois da mudança, ou mais. A fonte informa só o dia, no horário dela;
   - se o número não é o da lista, a cópia só vale quando é de depois da lista.
6. A página fora do formato não troca a cópia: a que não é JSON, a de outro número, a que perdeu um campo e a vazia que não podia ser. Vale a anterior, e a fonte fica parcial.
7. Lista de meses vazia só vale para o deputado sem mês no cache. Mês sem lançamento só vale quando a lista também diz zero.
8. O cache guarda só os campos usados. Usuários do sistema, CPF e endereço do fornecedor não entram.
9. Na normalização, o mês completo no formato novo substitui o da cópia antiga. O mês incompleto não substitui.
10. O mês que saiu da lista da fonte sai do site. A lista incompleta ou vazia não tira nenhum.

## Consequências

Ensaio de 2026-12-03, sobre a cópia de 2026-11-23:

- 390 páginas do DOCIGP em 7 min, com 1 segundo entre pedidos, sem falha: 1 de centros de custo, 14 de parlamentares, 302 de meses e 73 de lançamentos.
- 70 listas completas, com 2.596 meses. A soma de `entries_count` é de 32.224 lançamentos.
- 51 meses pedidos: 46 novos e 5 que mudaram. São 485 lançamentos, com o número da lista em todos.
- As despesas passam de 31.377 para 31.800, nos mesmos 70 deputados. Entram 453 lançamentos e saem 30: 29 de dois meses que a fonte tirou da lista, e um cujo valor ela corrigiu.
- O cache novo não tem CPF nem endereço.
- Numa segunda execução, às 13:02 UTC, o servidor não aceitou conexão, nem de oito sondas do Globalping. A coleta saiu parcial, e o bloco de despesas saiu igual ao da primeira. O servidor voltou às 13:07 UTC.
- Depois da primeira carga, são de 43 a 69 páginas por dia, pela simulação da semana seguinte. Na terceira execução, às 13:08 UTC, a simulação previa 67, e a coleta pediu 67, com 2 segundos entre pedidos e sem falha.

## Limitações

- O lançamento que a fonte corrige sem mudar o número nem o dia do mês não é visto.
- O mês da cópia antiga guarda a data e o endereço da captura. Aberto hoje, esse endereço mostra a lista de meses sem os lançamentos.
- A lista de quem saiu do exercício não renova, como antes. A fonte publica o mês até cinco meses depois: o de junho de 2026 do primeiro deputado conferido saiu em 2026-11-12. Resolvida no ADR-0114: a lista renova por mais um ano.
- A API não tem documentação. Nada garante o formato novo.

## Alternativas consideradas

- **Trocar só o `Accept`**: descartada. A resposta não traz os lançamentos, e 11 dos 70 deputados ficaram sem despesa no ensaio.
- **Baixar todos os lançamentos no formato novo**: descartada. São 4.321 páginas de um servidor instável para ter o mesmo dado.
- **Conferir o mês pela soma**: descartada. A soma da fonte inclui transportes que a lista não mostra.
- **Esperar a fonte voltar**: descartada. O formato novo já traz meses que o antigo não tinha.
