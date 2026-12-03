# ADR-0107: Alerta de coleta parcial

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O alerta de coleta abre issue quando uma fonte passa de 3 dias sem coleta válida.
A coleta parcial conta como válida: a data de `ultima_coleta_ok` avança, e o alerta não vê nada.

Na publicação de 2026-12-03, sete fontes estavam parciais, e nenhuma tinha issue:

| Fonte | Grupo sem atualização | Motivo |
|---|---|---|
| caraguatatuba | `sagl`, 44 arquivos, com cópia de 2026-11-13 e 14 | tempo de conexão esgotado |
| alrn | `reunioes`, 242, e `votacoes`, 961 | HTTP 500 permanente em reuniões antigas (ADR-0084) |
| alesc | `proposicoes`, 248, e `sessoes`, 48 | orçamento de 22 min esgotado |
| alerj | `docigp`, 7 | HTTP 500 |
| alep, agenda e cgu | `votacoes`, `dias` e `cpgf` | 404 e 403 repetidos, que deixam de contar com o ADR-0105 |

O erro da CLDF (ADR-0104) tinha outra forma: a coleta saiu `ok`, e 24 pessoas saíram do cargo no site sem aviso.

## Decisão

1. O cursor ganha `parciais`: cada grupo sem atualização, com o número de arquivos, o primeiro erro e a data `desde`.
2. A data é a da cópia mais antiga em uso. O arquivo sem cópia não tem essa data: vale a primeira das execuções seguidas em que o grupo faltou. A data mede o atraso do dado, e não o tempo de falha da fonte: na ALESC, o grupo fica incompleto todo dia, e nenhum arquivo atrasa mais que o rodízio.
3. O alerta abre a issue "coleta parcial: {fonte}" quando algum grupo está sem atualização há mais de 10 dias. São os 7 do rodízio semanal e mais 3, o mesmo prazo da fonte com falha.
4. A listagem suspeita (ADR-0104) avisa na primeira execução. Ela fica sempre no grupo `listagem`, também na Câmara e no Senado.
5. O grupo que a fonte não entrega fica em `scripts/coleta-parcial-conhecida.txt`, com o motivo e o máximo de arquivos. Acima do máximo, o alerta volta a valer.
6. A issue fecha sozinha quando não resta grupo incompleto fora dessa lista. Enquanto a fonte falha, ela segue aberta.
7. O `publish` compara os perfis em exercício com os da publicação anterior, por cargo e ente. Com 10 ou mais antes e menos da metade depois, o caso entra em `_meta/execucao.json`, no campo `quedas`, e o alerta abre uma issue. Essa issue não fecha sozinha.
8. A queda não bloqueia a publicação: no dia da posse, ela é o esperado (ADR-0071).
9. A página "Estado das coletas" mostra desde quando parte dos dados está sem atualização.

## Consequências

- A fonte que responde por cópia velha aparece para o mantenedor e para quem lê o site.
- Em 2027-01-06 e 2027-02-01, o alerta abre uma issue de queda com as casas que esperam o adaptador da legislatura nova.
- Caraguatatuba ganha issue já na primeira coleta com o código novo.

## Limitações

- O prazo é um só. O arquivo que deveria renovar todo dia também espera 10 dias, menos a listagem suspeita.
- A queda de menos da metade não aparece, nem a de casa com menos de 10 perfis em exercício.
- A fonte com erro na normalização não aparece no alerta. A coleta dela é válida, e o erro fica no log do passo `normalize`. Na assembleia, a trava do ADR-0006 bloqueia a publicação. Na fonte complementar, o bloco sai vazio.
- Nas casas da coleta local, o campo `parciais` chega com a semente seguinte.

## Alternativas consideradas

- **Não avançar `ultima_coleta_ok` na coleta parcial**: descartada. Um arquivo com falha marcaria a fonte inteira como velha.
- **Abrir issue em toda coleta parcial**: descartada. A oscilação de um dia abriria e fecharia issue sem ação possível.
- **Bloquear a publicação na queda**: descartada. No dia da posse, o site inteiro pararia.

## Atualização em 2026-12-03: a data na ALERJ

- O cursor da ALERJ dizia "desde 2026-11-25". É a data da cópia mais antiga entre as que falharam (decisão 2), e não o começo da falha.
- Os erros começaram em 2026-12-02, com a mudança da API (ADR-0112).
