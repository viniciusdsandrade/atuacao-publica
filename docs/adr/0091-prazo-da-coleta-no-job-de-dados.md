# ADR-0091: Prazo da coleta no job de dados

- **Status**: Aceita
- **Data**: 2026-11-23

## Contexto

A execução agendada do `dados` de 2026-11-23 (45125165002) levou 178 min. O limite do job é 180 min.
Job que estoura o limite não grava o cache, e a coleta do dia se perde.

O que gastou o tempo:

- Câmara: 75 min, o orçamento inteiro. A API respondeu HTTP 504 em 555 tentativas. Em dia normal, o passo leva de 10 a 16 min.
- ALEGO: 15 min, sem nenhum arquivo novo. O portal não completa a conexão desde 2026-11-13.
- Decretos de Pernambuco (`executivope`): 8 min, com 15 conexões sem resposta, nenhum arquivo baixado e nenhum no cache. A Alepe recusa conexão de fora do país, como já se sabia da casa (ADR-0034). Os decretos do ADR-0089 nunca chegaram ao site.
- Conferência dos registros manuais (`contrib`): 7 min, o orçamento inteiro, com status "falha" desde 2026-11-21. Só 16 de 50 URLs responderam.

A causa em `contrib`: os registros de sucessão nos governos (ADR-0074) citam portais estaduais que recusam a rede do runner. Cada URL sem conexão esperava cinco tentativas de 30 s. O orçamento acabava nas primeiras, e todas as seguintes saíam como "respondeu 0", inclusive os snapshots do Internet Archive.

A soma dos orçamentos dos passos de coleta é de cerca de 900 min. Baixar o orçamento de um passo não impede que outra fonte lenta leve o job ao limite.

Nas 17 execuções com o passo da Câmara, de 2026-11-14 a 2026-11-23, ele gastou os 75 min em duas (2026-11-16 e 2026-11-23). Numa terceira, de 2026-11-17, levou 50 min, e o job foi cancelado ao bater os 180 min.
O que vem depois da última coleta (normalização, publicação, site e cache) levou de 6 a 12 min.

## Decisão

1. O job grava, no primeiro passo, o instante em que a coleta para: 150 min depois do início (`ETL_PRAZO_JOB`, UTC, ISO 8601).
2. O orçamento de cada coleta é o menor entre o do passo (`ETL_ORCAMENTO_MINUTOS`) e o tempo que falta para o prazo.
3. Passado o prazo, a coleta nem começa. O cursor da fonte não muda: a data da última coleta válida não anda sem dado novo. O dado publicado vem do cache.
4. O orçamento da Câmara cai de 75 para 40 min, e o limite do passo, de 90 para 50 min.
5. Na conferência de `contrib`, link quebrado é o que o servidor diz que não existe: HTTP 404 ou 410. Só ele derruba a conferência.
6. URL sem conexão, com HTTP 403 ou com erro do servidor vira aviso e conta em `urls_sem_resposta`. Isso não prova link quebrado: o portal pode só recusar a rede do CI.
7. Na conferência de status, conexão recusada ou que não completa não ganha nova tentativa. O host que deixa duas URLs sem resposta não é mais consultado na execução.
8. A conferência falha quando o orçamento acaba com URL por conferir, ou quando nenhuma URL responde.
9. `executivope` entra na semente da coleta local (ADR-0034). No CI, o passo só roda sem a semente.

## Consequências

- Uma fonte lenta deixa as últimas da fila sem coleta naquele dia, em vez de derrubar o job. O cache é gravado, e a execução seguinte continua dele.
- A fonte que fica três dias sem coleta por causa do prazo aparece no alerta de coleta, porque o cursor dela não anda.
- A conferência de `contrib` da rede do mantenedor, em 2026-11-23: 50 de 50 URLs responderam, em 24 s.
- O pacote da semente passa de 24 para 26 itens.

## Limitações

- Domínio que deixou de existir sai como "sem resposta", igual ao portal que recusa o runner. Do runner, não há como distinguir. O snapshot do registro guarda a evidência.
- A ALEGO segue gastando 15 min por dia enquanto o portal não voltar.
- Com a API da Câmara em falha, 40 min renovam menos arquivos por dia que 75. O que falta segue na execução seguinte, com o cache.
- Não validado: o comportamento no runner. O prazo e o orçamento foram ensaiados na máquina local; a conferência de `contrib`, só numa rede em que todos os portais respondem.
- Não validado: a chegada dos decretos de Pernambuco ao site, que depende da primeira semente enviada depois desta mudança.

## Atualização em 2026-11-28

- Cinco execuções agendadas depois do push, de 2026-11-24 a 2026-11-28, todas com sucesso: 93, 108, 83, 89 e 82 min. O limite do job é 180 min.
- O prazo chega ao runner: cada passo de coleta recebe `ETL_PRAZO_JOB`, 150 min depois do início do job. Nenhuma execução chegou ao prazo. O corte da coleta no prazo segue sem ocorrer no runner.
- Câmara: de 13 a 16 min por execução, sem esgotar o orçamento de 40 min.
- Conferência de `contrib`: de 2 min 25 s a 3 min 22 s por execução, sem falha. Antes, 7 min.
- Pernambuco: os decretos chegam ao site pela semente desde a execução de 2026-11-24 (ADR-0089).
- A ALEGO segue gastando os 15 min do orçamento, sem baixar arquivo. A ALMT ainda usa os 15 min por dia na carga inicial da tramitação: 10.299 arquivos no cache em 2026-11-27.
