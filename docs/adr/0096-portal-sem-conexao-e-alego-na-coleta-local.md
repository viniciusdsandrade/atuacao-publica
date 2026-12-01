# ADR-0096: Portal que não completa a conexão e ALEGO na coleta local

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O passo `fetch alego` gastava os 15 min do orçamento em todas as execuções do `dados` desde 2026-11-09, sem baixar arquivo.
Em 2026-11-13, o portal não respondia a nenhuma rede testada, nem à do mantenedor. No mesmo dia, o portal voltou, e a API de transparência passou a responder 403 ao coletor.
Desde então, o roadmap dava a fonte como fora de alcance: nem a semente nem o túnel resolviam.

Conferido em 2026-11-28:

- No runner, cada arquivo espera cinco vezes os 30 s da conexão, com as pausas entre as tentativas: 2 min 46 s por arquivo. Cinco arquivos esgotam o orçamento.
- Da rede do mantenedor, o portal (`portal.al.go.leg.br`) responde em 0,4 s, e a API de transparência (`transparencia.al.go.leg.br`) entrega os 18 MB das votações de 2026 em 17 s.
- Com o coletor do projeto, da mesma rede, a coleta completa passou sem falha e sem 403.
- O portal não está fora do ar. Ele não completa a conexão com o runner do GitHub, como as casas do ADR-0034.
- No site, os blocos da ALEGO saem marcados como desatualizados, com capturas de 2026-11-06 a 2026-11-08, e o bloco de votos nunca entrou.

## Decisão

1. O cliente HTTP conta, por host, as conexões seguidas que não completam (tempo de conexão esgotado ou conexão recusada).
2. Na terceira seguida, o host sai do processo: essa requisição não tenta de novo, e as seguintes para o mesmo host falham na hora, sem esperar a vez do host.
3. Uma resposta do host, com qualquer status, zera a contagem. Só conexões seguidas contam.
4. A contagem vale para o processo. Cada fonte roda num processo próprio, e a seguinte começa do zero.
5. A ALEGO entra na semente da coleta local (ADR-0034). No CI, o passo `fetch alego` só roda sem a semente.

## Consequências

- Com o portal sem conexão, o primeiro arquivo gasta cerca de 1 min 35 s, pelas contas: três conexões de 30 s e duas pausas. Os demais falham na hora. Antes, o passo gastava os 15 min.
- A regra vale para qualquer fonte. O portal que recusar o runner deixa de gastar o orçamento do passo.
- A conferência de `contrib` também ganha: depois de três URLs do mesmo host sem conexão, as demais desse host saem na hora como "sem resposta".
- Coleta local da ALEGO, em 2026-11-28, com o cache quase vazio: 1.953 arquivos em 23 min, sem falha. O cache ocupa 18 MB.
- `normalize alego` sobre essa coleta: 51.292 lançamentos de verba indenizatória em 43 deputados e 82.400 votos nominais em 42.
- Os votos da ALEGO chegam ao site pela primeira vez quando a semente levar o cache.
- A semente passa de 13 para 14 fontes: doze casas e os decretos de MG e de PE.

## Limitações

- O host instável, que falha três conexões seguidas e depois voltaria, fica sem coleta até a execução seguinte. A cópia anterior segue publicada.
- O tempo esgotado depois da conexão (o servidor aceita e não responde) não conta: segue com as cinco tentativas.
- A primeira coleta local da ALEGO leva cerca de 23 min na máquina do mantenedor. As seguintes renovam só o que venceu.
- Não validado: a chegada da ALEGO ao site pela semente. Depende da primeira coleta local depois do push.
- Não validado no runner: o corte na terceira conexão.
- A API de transparência já respondeu 403 ao coletor, em 2026-11-13. Se voltar a recusar, a coleta local fica parcial, com a cópia anterior. O projeto não contorna a recusa.

## Alternativas consideradas

- **Baixar o orçamento do passo da ALEGO**: descartada. Trata uma casa só, e o passo seguiria gastando o orçamento inteiro.
- **Não repetir nenhuma conexão que falha**, como na conferência de status (ADR-0091): descartada para a coleta. Uma falha isolada de conexão em portal que responde custaria o arquivo do dia.
- **Pôr a ALEGO no túnel** (ADR-0029): não feito. O túnel depende de máquina e segredos do mantenedor, e a semente já roda todo dia.

## Atualização em 2026-11-29: histórico de deputados na semente

- A primeira semente com a ALEGO saiu da coleta agendada, às 04:56 UTC. O clone da coleta agendada nunca tinha coletado a ALEGO, e o histórico de deputados dele começou com os 41 da lista daquele dia.
- O histórico do CI tinha 43. Amilton Filho (`alego-138`) e Eliel Junior (`alego-831`) estavam na lista de 2026-11-13 e saíram da de 2026-11-28.
- A restauração da semente sobrescreveu o histórico do CI. O `publish` da execução agendada barrou a saída dos dois perfis (ADR-0006), e o site ficou com a publicação anterior.
- O cache que o CI salvou ao fim dessa execução já tinha o histórico de 41. A execução seguinte seria barrada de novo.
- Correção: `scripts/semente-restaurar.sh` guarda o histórico de deputados de cada casa antes de abrir a semente e junta os dois depois, por `scripts/historico-mesclar.sh`. O histórico só cresce. No id que está nos dois, fica o registro da semente, com a primeira e a última data em que alguma coleta o viu.
- O histórico do clone agendado recebeu, na máquina do mantenedor, os dois registros do clone de trabalho. A semente seguinte já os leva.
- Não validado: a publicação dos dois perfis como "Fora de exercício". Depende da semente seguinte e da execução do `dados` depois dela.

Conferido em 2026-12-01:

- A execução agendada de 2026-11-30 (46367641232) restaurou a mesma semente de 2026-11-29, com o histórico de 41. O cache do CI também tinha 41, e o `publish` barrou de novo a saída dos dois perfis.
- A semente seguinte saiu da coleta de 2026-11-30, às 12:34 UTC, com os 43.
- A execução agendada de 2026-12-01 (46591911720) publicou 3.041 perfis. A ALEGO saiu com 43 deputados, 51.292 lançamentos de verba indenizatória e 82.400 votos nominais em 42 deputados.
- No site, `alego-138` e `alego-831` saem como "Fora de exercício". Os perfis da ALEGO trazem o bloco de votos, e `_meta/alego.json` sai com status `ok`.
