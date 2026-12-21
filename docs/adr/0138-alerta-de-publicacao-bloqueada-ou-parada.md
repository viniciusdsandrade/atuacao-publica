# ADR-0138: Alerta de publicação bloqueada ou parada

- **Status**: Aceita
- **Data**: 2026-12-20

## Contexto

De 2026-12-15 a 2026-12-20, seis execuções diárias do workflow `dados` falharam no passo `publish`, barradas pela trava do ADR-0006 porque o perfil `tse-260002550765` sumiria da publicação.
O site ficou parado na publicação de 2026-12-14 às 08:18 UTC, sem nenhuma issue aberta.

O alerta existente (`scripts/alerta-coleta.sh`) roda mesmo em falha do job (`if: always()`), mas olha só:

- os cursores das fontes (`_meta/{fonte}.json`), que continuam avançando porque os passos de `fetch` rodam antes do `publish`;
- os relatórios da última publicação (`_meta/execucao.json`, `_meta/frescor.json` e `_meta/conferencia.json`), que ficam congelados na publicação anterior quando o `publish` falha.

Quando a trava do ADR-0006 dispara, o `publish` não grava nada em `data/publicado` e encerra com código de erro. O alerta não recebe o motivo nem verifica há quantos dias o site não recebe nova publicação.

## Decisão

1. Quando a trava do ADR-0006 bloqueia a publicação, `Publicador` grava `data/publish-bloqueado.json`, fora de `data/publicado`, com o instante do bloqueio, a data da última publicação em `_meta/execucao.json`, a contagem e os até 50 primeiros identificadores que sumiriam. Nada em `data/publicado` é alterado, e o arquivo não entra no site nem no cache do Actions.
2. Quando o `publish` começa, apaga `data/publish-bloqueado.json` de eventual execução anterior. Se a publicação concluir, o arquivo não existe ao fim do passo.
3. `scripts/alerta-coleta.sh` lê `data/publish-bloqueado.json` (ou o caminho em `ALERTA_BLOQUEIO`). Quando o arquivo existe, abre na primeira execução a issue `publicação bloqueada` (rótulo `coleta`), listando até 20 perfis que sumiriam, a data da última publicação e a regra de conferência antes de usar `ETL_PERMITIR_REMOCAO`.
4. A issue `publicação bloqueada` fecha sozinha quando não há arquivo de bloqueio e o passo `publish` terminou com sucesso (`PUBLISH_OUTCOME=success`, ou vazio fora do CI). Se o job falhar antes do `publish` (`skipped` ou erro anterior), a issue segue aberta.
5. O mesmo script mede a idade da última publicação em `_meta/execucao.json` (`terminado_em`). Quando passa de `ALERTA_PUBLICACAO_DIAS` dias (padrão: 3) e não há bloqueio nem issue `publicação bloqueada` aberta, abre a issue `publicação parada` (rótulo `coleta`). Ela fecha sozinha quando uma nova publicação sai dentro do prazo.
6. O workflow `dados.yml` dá `id: publish` ao passo `publish` e passa `PUBLISH_OUTCOME` e `ALERTA_PUBLICACAO_DIAS` para `scripts/alerta-coleta.sh`.

## Consequências

- Bloqueio pela trava do ADR-0006 gera issue já na primeira execução barrada, com os identificadores em questão.
- Qualquer outra falha recorrente que impeça a publicação por mais de três dias (erro no build, no `normalize`, no `publish` ou no schema) gera a issue `publicação parada`.
- O alerta continua sem derrubar o job e sem impedir o deploy quando o `publish` passa.

## Limitações

- Se o próprio agendamento do GitHub Actions parar de disparar o workflow `dados`, o passo de alerta não roda.
- Se a lista de perfis que sumiriam mudar entre duas execuções bloqueadas seguidas com a issue já aberta, o script não edita nem comenta a issue: a conferência segue pelo log da execução mais recente.
- Enquanto o `publish` falha, o job `poda-cache` não roda (ADR-0133), e pacotes novos do cache se acumulam até a publicação voltar a passar. O aviso imediato encurta esse intervalo.

## Verificação

- `PublicadorTest`: gravação de `publish-bloqueado.json` com data da última publicação e limite de 50 perfis, e comportamento sem `execucao.json`.
- `scripts/alerta-coleta.sh` ensaiado com `gh` de teste em seis cenários: abertura de `publicação bloqueada`, não duplicação, preservação da issue quando o passo `publish` é `skipped`, fechamento quando `PUBLISH_OUTCOME=success`, abertura de `publicação parada` após 3 dias sem bloqueio, e fechamento após nova publicação.
- Não validado: execução real no workflow `dados` do CI.

## Alternativas consideradas

- **Gravar o bloqueio em `data/publicado/_meta/`**: descartada. Essa pasta vai para o cache do Actions e para o site publicado; manter o arquivo fora preserva literalmente a regra de não tocar em `data/publicado` quando bloqueado.
- **Abrir issue de publicação parada no primeiro dia sem publicar**: descartada para falhas sem bloqueio, para evitar ruído numa falha transitória de runner; no bloqueio do ADR-0006, o aviso é imediato porque exige conferência.
