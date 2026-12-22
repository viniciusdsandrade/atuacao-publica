#!/usr/bin/env bash
# Abre uma issue, com o rótulo "site", em quatro casos (ADR-0169):
# - Deploy bloqueado: o CI não passou no commit, e a execução não coletou nem publicou.
# - Site não publicado: a coleta passou, mas a montagem do site ou o deploy falhou.
# - Site no ar não confere: o deploy passou, e a conferência do site no ar (scripts/conferir-site.mjs) falhou.
# - Site perto do limite: o site montado passa de SITE_LIMITE_BYTES (padrão: 900 MB). O GitHub Pages aceita até 1 GB.
# Uma issue aberta por caso. Cada uma fecha sozinha quando uma execução seguinte passa naquele ponto.
# A coleta que falha tem os alertas dela (scripts/alerta-coleta.sh) e não entra aqui.
# Lê o resultado dos jobs em RESULTADO_CI, RESULTADO_COLETA, RESULTADO_SITE, RESULTADO_DEPLOY e RESULTADO_NO_AR
# (success, failure, cancelled ou skipped), o tamanho em SITE_BYTES e SITE_ARQUIVOS, e PUBLICAR (true com o deploy ligado).
# Precisa de gh autenticado (no CI, GH_TOKEN e GH_REPO) e de jq.
# Uso:
#   scripts/alerta-site.sh                    abre e fecha issues
#   ALERTA_SIMULAR=1 scripts/alerta-site.sh   só mostra o que faria
set -euo pipefail

rotulo=site
limite="${SITE_LIMITE_BYTES:-900000000}"
ci="${RESULTADO_CI:-}"
coleta="${RESULTADO_COLETA:-}"
site="${RESULTADO_SITE:-}"
deploy="${RESULTADO_DEPLOY:-}"
no_ar="${RESULTADO_NO_AR:-}"
bytes="${SITE_BYTES:-}"
arquivos="${SITE_ARQUIVOS:-}"
publicar="${PUBLICAR:-}"
commit="${GITHUB_SHA:-}"

# A API do GitHub pode não responder ao runner por um momento. Três tentativas, só para leitura e para o que pode
# repetir sem efeito: a criação de issue repetida abriria duas.
repetir() {
  local tentativa
  for tentativa in 1 2 3; do
    "$@" && return 0
    (( tentativa < 3 )) || break
    echo "alerta-site: tentativa $tentativa falhou; nova em $((tentativa * 15)) s" >&2
    sleep $((tentativa * 15))
  done
  return 1
}

executar() {
  if [[ "${ALERTA_SIMULAR:-}" == 1 ]]; then
    echo "alerta-site: simulação: $*"
  else
    "$@"
  fi
}

abrir() {
  executar repetir gh label create "$rotulo" --color 5319E7 --description "Deploy e site no ar" --force
  executar gh issue create --title "$1" --label "$rotulo" --body "$2"
}

# Endpoint REST de issues, não a busca: a busca demora a enxergar issue recém-criada.
abertas=$(repetir gh api --method GET "repos/{owner}/{repo}/issues" -f state=open -f labels="$rotulo" -f per_page=100 \
  --jq '[.[] | select(.pull_request == null) | {number, title}]')
execucao=""
if [[ -n "${GITHUB_RUN_ID:-}" ]]; then
  execucao=$'\n\n'"Execução: ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}"
fi

# Um caso: título, estado (falha, saudavel ou outro valor, que não abre nem fecha), corpo da issue e comentário do fechamento.
caso() {
  local titulo="$1" estado="$2" corpo="$3" comentario="$4" numeros numero
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  if [[ "$estado" == falha && -z "$numeros" ]]; then
    abrir "$titulo" "$corpo$execucao"
    echo "alerta-site: $titulo; issue aberta"
  elif [[ "$estado" == falha ]]; then
    echo "alerta-site: $titulo; a issue já está aberta"
  elif [[ "$estado" == saudavel ]]; then
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "$comentario"
      echo "alerta-site: $titulo; issue #$numero fechada"
    done
  fi
}

estado=indefinido
[[ "$ci" == failure ]] && estado=falha
[[ "$ci" == success ]] && estado=saudavel
caso "deploy bloqueado: o CI não passou no commit" "$estado" \
  "O workflow \`dados\` não coletou nem publicou: o workflow \`ci\` não passou no commit \`$commit\` (ADR-0169).

O site segue com a publicação anterior, e o cache da coleta não foi tocado.

Veja a execução do \`ci\` nesse commit. Se a falha foi passageira, rode de novo só os jobs que falharam e dispare o \`dados\`. Se a falha é do código, corrija na \`main\`.

Esta issue fecha sozinha quando o \`dados\` rodar num commit que passou no CI." \
  "O CI passou no commit \`$commit\`, e o workflow \`dados\` seguiu."

estado=indefinido
if [[ "$publicar" == true && "$ci" == success && "$coleta" == success ]]; then
  [[ "$site" == failure || "$deploy" == failure ]] && estado=falha
fi
[[ "$deploy" == success ]] && estado=saudavel
caso "site não foi publicado" "$estado" \
  "A coleta e a publicação dos dados passaram, mas o site não foi ao ar (ADR-0169).

- Montagem do site: \`$site\`
- Deploy no GitHub Pages: \`$deploy\`

O site segue com a publicação anterior. Veja o log do job que falhou.

Esta issue fecha sozinha quando um deploy passar." \
  "O deploy voltou a passar."

estado=indefinido
[[ "$deploy" == success && "$no_ar" == failure ]] && estado=falha
[[ "$no_ar" == success ]] && estado=saudavel
caso "site no ar não confere" "$estado" \
  "O deploy passou, mas a conferência do site no ar falhou (ADR-0169).

O log do passo \"confere o site no ar\" diz qual conferência falhou.

Para voltar à publicação anterior, rode o workflow \`reverter\` com o número de uma execução do \`dados\` que passou (docs/MAINTAINER_CHECKLIST.md).

Esta issue fecha sozinha quando a conferência passar." \
  "A conferência do site no ar passou."

estado=indefinido
megas=""
if [[ "$bytes" =~ ^[0-9]+$ ]]; then
  megas=$(( bytes / 1000000 ))
  estado=saudavel
  (( bytes > limite )) && estado=falha
fi
caso "site perto do limite de tamanho" "$estado" \
  "O site montado tem $megas MB em ${arquivos:-?} arquivos (ADR-0169).

O GitHub Pages aceita até 1 GB por site, e este alerta dispara acima de $(( limite / 1000000 )) MB. Acima do limite, o deploy pode ser recusado.

Veja no resumo da execução as pastas que mais pesam. A saída é publicar menos arquivos por perfil ou mudar a hospedagem.

Esta issue fecha sozinha quando o site voltar a ficar abaixo do alerta." \
  "O site montado tem $megas MB, abaixo do alerta."

echo "alerta-site: ci=$ci coleta=$coleta site=$site deploy=$deploy no_ar=$no_ar bytes=${bytes:-?}"
