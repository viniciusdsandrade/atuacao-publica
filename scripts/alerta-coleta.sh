#!/usr/bin/env bash
# Abre uma issue, com o rótulo "coleta", em três casos:
# - Fonte sem coleta válida há mais de ALERTA_DIAS dias (padrão: 3). Vale para a fonte que falha e para a casa da coleta
#   local (ADR-0034) cuja semente envelheceu: nela o cursor diz "ok", mas com a data da última coleta feita na máquina
#   do mantenedor.
# - Coleta parcial (ADR-0107): a fonte responde, mas um grupo de arquivos está sem atualização há mais de
#   ALERTA_PARCIAL_DIAS dias (padrão: 10, a semana do rodízio e mais três). A listagem suspeita avisa na hora. Os grupos
#   de scripts/coleta-parcial-conhecida.txt ficam fora.
# - Queda de perfis em exercício entre duas publicações (ADR-0107).
# Uma issue aberta por fonte e caso. As duas primeiras fecham sozinhas quando a coleta volta.
# Lê os cursores em data/publicado/_meta/{fonte}.json, ou na pasta indicada por ALERTA_META.
# Precisa de gh autenticado (no CI, GH_TOKEN) e de jq.
# Uso:
#   scripts/alerta-coleta.sh                    abre e fecha issues
#   ALERTA_SIMULAR=1 scripts/alerta-coleta.sh   só mostra o que faria
set -euo pipefail
shopt -s nullglob

raiz=$(git rev-parse --show-toplevel)
pasta="${ALERTA_META:-$raiz/data/publicado/_meta}"
dias="${ALERTA_DIAS:-3}"
dias_parcial="${ALERTA_PARCIAL_DIAS:-10}"
conhecidas="${ALERTA_CONHECIDAS:-$raiz/scripts/coleta-parcial-conhecida.txt}"
rotulo=coleta

# A API do GitHub pode não responder ao runner por um momento (tempo esgotado em 2026-12-02). Três tentativas.
# Só para leitura e para o que pode repetir sem efeito: a criação de issue repetida abriria duas.
repetir() {
  local tentativa
  for tentativa in 1 2 3; do
    "$@" && return 0
    (( tentativa < 3 )) || break
    echo "alerta-coleta: tentativa $tentativa falhou; nova em $((tentativa * 15)) s" >&2
    sleep $((tentativa * 15))
  done
  return 1
}

executar() {
  if [[ "${ALERTA_SIMULAR:-}" == 1 ]]; then
    echo "alerta-coleta: simulação: $*"
  else
    "$@"
  fi
}

abrir() {
  executar repetir gh label create "$rotulo" --color B60205 --description "Fonte sem coleta válida" --force
  executar gh issue create --title "$1" --label "$rotulo" --body "$2"
}

# Grupos da lista versionada: fonte, grupo e máximo de arquivos.
aceitos=$(awk '!/^#/ && NF >= 3 { print $1 "\t" $2 "\t" $3 }' "$conhecidas" \
  | jq -Rn '[inputs | split("\t") | {fonte: .[0], grupo: .[1], maximo: (.[2] | tonumber)}]')

# Endpoint REST de issues, não a busca: a busca demora a enxergar issue recém-criada.
abertas=$(repetir gh api --method GET "repos/{owner}/{repo}/issues" -f state=open -f labels="$rotulo" -f per_page=100 \
  --jq '[.[] | select(.pull_request == null) | {number, title}]')
execucao=""
if [[ -n "${GITHUB_RUN_ID:-}" ]]; then
  execucao="Execução: ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}"
fi

conferidos=0
for cursor in "$pasta"/*.json; do
  [[ "$(basename "$cursor")" == execucao.json ]] && continue
  conferidos=$((conferidos + 1))
  fonte=$(jq -r '.fonte' "$cursor")
  status=$(jq -r '.status' "$cursor")
  titulo="coleta sem dado válido: $fonte"
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  # Última coleta válida mais antiga que o limite, com qualquer status. Sem nenhuma coleta válida, só conta a falha:
  # fonte nova, que ainda não rodou, não é alerta.
  falhando=$(jq -r --argjson dias "$dias" '
    if .ultima_coleta_ok == null then .status == "falha"
    else (now - (.ultima_coleta_ok | sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601)) > $dias * 86400 end' "$cursor")

  if [[ "$falhando" == true && -z "$numeros" ]]; then
    corpo=$(jq -r --argjson dias "$dias" --arg execucao "$execucao" '
      (if .ultima_coleta_ok == null then "A fonte `\(.fonte)` não tem nenhuma coleta válida.\n\n"
       else "A fonte `\(.fonte)` está sem coleta válida há mais de \($dias) dias.\n\n" end)
      + "- Status da última execução: \(.status)\n"
      + "- Última execução: \(.ultima_execucao // "nenhuma")\n"
      + "- Última coleta válida: \(.ultima_coleta_ok // "nenhuma")\n"
      + "- Erros:\n"
      + (if (.erros | length) == 0 then "  - nenhum registrado" else [.erros[:5][] | "  - " + .] | join("\n") end) + "\n\n"
      + (if .status == "falha" then "O site mantém o último dado válido e marca os blocos da fonte como desatualizados.\n"
         else "O status não é de falha e a data não anda: é o caso de casa da coleta local (ADR-0034) com a semente antiga. Confira o agendamento ou rode `scripts/semente-enviar.sh`.\n\nO site mostra o dado da última coleta local, com a data dela, sem o aviso de fonte desatualizada.\n" end)
      + "Esta issue fecha sozinha quando a coleta voltar.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$cursor")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $fonte sem coleta válida; issue aberta"
  elif [[ -n "$numeros" && "$falhando" != true && ( "$status" == ok || "$status" == parcial ) ]]; then
    ok=$(jq -r '.ultima_coleta_ok' "$cursor")
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "A coleta voltou: status $status, coleta válida em $ok."
      echo "alerta-coleta: $fonte voltou; issue #$numero fechada"
    done
  fi

  # Coleta parcial: a fonte com falha fica com o caso acima.
  [[ "$status" == ok || "$status" == parcial ]] || continue
  titulo="coleta parcial: $fonte"
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  grupos=$(jq -c --argjson dias "$dias_parcial" --argjson aceitos "$aceitos" '
    .fonte as $fonte
    | [ (if .status == "parcial" then .parciais // [] else [] end)[] | . as $p
        | select(any($aceitos[]; .fonte == $fonte and .grupo == $p.grupo and $p.arquivos <= .maximo) | not)
        | .vencido = (.grupo == "listagem"
            or (now - (.desde | sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601)) > $dias * 86400) ]' "$cursor")

  if [[ -z "$numeros" && $(jq 'any(.[]; .vencido)' <<< "$grupos") == true ]]; then
    corpo=$(jq -r --arg fonte "$fonte" --argjson dias "$dias_parcial" --arg execucao "$execucao" '
      "A fonte `\($fonte)` responde, mas a coleta ficou incompleta. Sem atualização há mais de \($dias) dias, ou com listagem suspeita:\n\n"
      + ([.[] | select(.vencido) | "- `\(.grupo)`: \(.arquivos) arquivo(s), desde \(.desde)\n  - \(.erro)"] | join("\n")) + "\n\n"
      + (if any(.[]; .vencido | not) then "Outros grupos incompletos nesta execução:\n\n"
           + ([.[] | select(.vencido | not) | "- `\(.grupo)`: \(.arquivos) arquivo(s), desde \(.desde)"] | join("\n")) + "\n\n" else "" end)
      + "O site mantém o último dado válido de cada arquivo e marca os blocos da fonte como desatualizados.\n\n"
      + "Se a fonte não vai mais entregar o grupo, registre em `scripts/coleta-parcial-conhecida.txt`, com o motivo (ADR-0107).\n"
      + "Esta issue fecha sozinha quando não restar grupo incompleto fora dessa lista.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' <<< "$grupos")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $fonte com coleta parcial; issue aberta"
  elif [[ -n "$numeros" && $(jq 'length' <<< "$grupos") == 0 ]]; then
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "A coleta voltou: status $status, sem grupo incompleto fora da lista conhecida."
      echo "alerta-coleta: $fonte sem grupo incompleto; issue #$numero fechada"
    done
  fi
done

# Queda de perfis em exercício. A publicação é a mesma até o próximo publish: o título com a data dela evita repetir a issue,
# mesmo depois de fechada.
relatorio="$pasta/execucao.json"
if [[ -f "$relatorio" && $(jq '(.quedas // []) | length' "$relatorio") -gt 0 ]]; then
  titulo="queda de perfis em exercício na publicação de $(jq -r '.terminado_em' "$relatorio")"
  todas=$(repetir gh api --method GET "repos/{owner}/{repo}/issues" -f state=all -f labels="$rotulo" -f per_page=100 \
    --jq '[.[] | select(.pull_request == null) | .title]')
  if [[ $(jq --arg t "$titulo" 'any(.[]; . == $t)' <<< "$todas") != true ]]; then
    corpo=$(jq -r --arg execucao "$execucao" '
      "Menos da metade dos perfis em exercício da publicação anterior:\n\n"
      + ([.quedas[] | "- `\(.cargo)` em \(.ente): de \(.antes) para \(.depois)"] | join("\n")) + "\n\n"
      + "No dia da posse, é o esperado até o adaptador ter a legislatura nova (ADR-0071). Em qualquer outro dia, confira a listagem da casa.\n"
      + "Esta issue não fecha sozinha.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$relatorio")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: queda de perfis em exercício; issue aberta"
  fi
fi
echo "alerta-coleta: $conferidos fonte(s) conferida(s)"
