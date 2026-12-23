# ADR-0169: Só vai ao ar o que passou no CI, com o site montado sem segredo

- **Status**: Aceita
- **Data**: 2026-12-22

## Contexto

O workflow `dados` coleta, publica os dados, monta o site e faz o deploy.
O diagnóstico de 2026-12-22 achou quatro falhas nesse caminho.

- O workflow montava e publicava o commit mais novo da `main` sem conferir o CI desse commit. A regra da `main` não vale para administrador: o push direto entra sem esperar os três checks.
- O `npm ci` e o build do Angular rodavam no job que abre o cache de dados brutos e recebe os segredos. Uma dependência de npm comprometida alcançaria os dois.
- Ninguém media o tamanho do site. O GitHub Pages aceita até 1 GB.
- Não havia conferência do site depois do deploy. O artefato do Pages durava um dia, e voltar atrás levava cerca de 30 minutos: um commit de reversão e outra execução inteira.

## Decisão

1. O `dados` passa a ter cinco jobs em fila: `ci`, `coleta`, `site`, `deploy` e `conferencia`. A poda do cache (ADR-0133) segue em job próprio, depois da coleta.
2. O job `ci` é o portão. `scripts/ci-conferido.sh` procura as execuções do workflow `ci` no commit, na `main`, vindas de push ou de disparo manual.
   - Uma com sucesso: segue.
   - Alguma em curso: espera até 40 minutos.
   - Nenhuma com sucesso e nenhuma em curso: falha.
   - Nenhuma execução em 10 minutos: falha. É o caso do commit com `[skip ci]`.
3. Com o portão fechado, nada roda: nem a coleta, nem o cache, nem o deploy. O site anterior continua no ar.
4. Só o job `coleta` recebe os segredos do cache, da semente e do túnel. Ele entrega os dados publicados num artefato, guardado por três dias.
5. O job `site` monta o que vai ao ar sem segredo e sem cache de dependência. Entram o código do commit, o artefato dos dados e os pacotes do registro, presos ao `package-lock.json`.
6. O job `site` mede o número de arquivos e o tamanho, e calcula o SHA-256 da página inicial e do `dados/_meta/execucao.json`.
7. O artefato do Pages passa a ser guardado por sete dias.
8. O job `conferencia` roda `scripts/conferir-site.mjs` contra o endereço público. Ele espera até cinco minutos a publicação nova chegar à borda e compara os dois hashes com o que foi montado. Depois confere a página inicial, um perfil, o índice, o mapa do site, o `robots.txt`, o `llms.txt`, a falta de cookie, o HSTS e a resposta 404. Cada busca tenta até três vezes diante de resposta 5xx ou de conexão que cai: só a falha que persiste reprova.
9. `scripts/alerta-site.sh` abre uma issue com o rótulo `site` em quatro casos: deploy bloqueado pelo CI, site não publicado, site no ar que não confere e site acima de 900 MB. Cada issue fecha sozinha quando a execução seguinte passa naquele ponto.
10. O workflow `reverter`, de disparo manual, repõe a publicação de uma execução anterior do `dados`. Ele só aceita execução do próprio `dados`, na `main` deste repositório, com sucesso. Baixa o artefato, publica e roda a mesma conferência.
11. O deploy do `dados` e o do `reverter` usam o mesmo grupo de concorrência: um por vez.
12. Nenhum workflow tem permissão por padrão. Cada job declara as suas.

O push direto na `main` continua. Levar toda mudança por PR, com a regra valendo também para administrador, é decisão do mantenedor.

## Verificação

- `scripts/ci-conferido.sh`, com um `gh` simulado: 11 cenários, entre eles CI que passou, que falhou, cancelado, falha seguida de sucesso, em fila, em curso, execução que só aparece depois, nenhuma execução e execução só de pull request.
- `scripts/alerta-site.sh`, em simulação: 11 combinações de resultado dos jobs, com a abertura e o fechamento de cada alerta.
- `scripts/conferir-site.mjs` contra o site no ar em 2026-12-22: as 14 conferências passam. Contra um servidor de ensaio, com os dois hashes: as 15 passam, e o hash trocado falha.
- A repetição da busca entrou em 2026-12-23, depois de um 503 passageiro visto no site no ar. No servidor de ensaio, o 503 que some na terceira tentativa e a conexão que cai uma vez passam. O 503 e a queda que persistem reprovam.
- actionlint e zizmor nos três workflows: nenhum achado (ADR-0168).
- `reverter` no site no ar em 2026-12-23: voltou para a publicação da véspera e devolveu a mais nova. Cada troca levou 1 min 15 s, com 16 de 16 conferências.
- As execuções reais do `dados`, com o site no ar, ficam registradas em `docs/ROADMAP.md`.

## Limitações

- O commit com `[skip ci]` fecha o portão: sem execução do CI, nada é publicado.
- O portão confere o commit em que a execução do `dados` começou. Commit que chega depois entra na execução seguinte.
- A execução do `dados` a partir de outro ramo não faz deploy e abre o alerta de site não publicado.
- A reversão alcança sete dias. Passado esse prazo, o caminho é corrigir e publicar de novo.
- A execução seguinte do `dados` publica por cima do site revertido. Para segurar a reversão, o mantenedor põe `PUBLICAR_PAGES = false`.
- A conferência lê o site pela borda do GitHub Pages. Ela prova o que a borda entrega àquele runner, naquele momento.
- Os segredos seguem no repositório, e não num ambiente restrito à `main` (ADR-0168).

## Alternativas consideradas

- **Toda mudança por PR, com fusão automática depois dos checks**: é o caminho mais forte. Muda a rotina do mantenedor, e a decisão é dele.
- **Montar o site no job da coleta, com as variáveis de ambiente limpas**: descartada. Os dados brutos e a chave do cache ficam no mesmo disco.
- **Reverter com um commit e outra execução**: era o que existia. Leva o tempo de uma coleta, e segue como saída depois dos sete dias.
