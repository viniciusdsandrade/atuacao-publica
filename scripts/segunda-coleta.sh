#!/usr/bin/env bash
# Segunda tentativa da coleta do dia (ADR-0175). Em parte dos dias, o runner da execução diária não alcança um grupo de
# portais oficiais. Este script lê no site no ar quais fontes ficaram sem conexão e pede ao workflow `dados` uma coleta
# só delas, que sai de outra máquina. Sem fonte nesse estado, não faz nada.
#
# A marca é a mensagem que o ETL grava no cursor da fonte quando desiste do host: "sem resposta: 3 conexões seguidas não
# completaram". Portal que responde com erro (HTTP 403, 500) não conta: repetir no mesmo dia não resolve. A exceção é o
# TSE, que responde 403 a parte das máquinas do GitHub e aceita as outras (ADR-0178).
# Outra exceção é a ALEP: em parte das coletas diárias, a API responde 200 com a lista de proposições do ano vazia, e a
# mesma consulta traz a lista completa horas depois (ADR-0131). Só a ALEP: em outra casa, a mesma mensagem pode ser de
# quem saiu do cargo, e repetir não muda nada (ADR-0114).
# Achada uma, entra na lista também a fonte com algum arquivo que esgotou o tempo de conexão ("connect timed out").
# Fonte que só vem da coleta local (ADR-0034) fica fora: o runner não a alcança em dia nenhum.
#
# O grupo `dados` guarda uma execução pendente só: a nova tira da fila a que esperava. Por isso o script espera a fila
# esvaziar, até SEGUNDA_ESPERA_MINUTOS (padrão: 60), e só então lê o site, que pode ter mudado nesse meio tempo.
#
# Precisa de gh autenticado (no CI, GH_TOKEN e GH_REPO), curl e jq.
# SITE: endereço do site, com a barra no fim. Sem ele, vale o GitHub Pages do repositório.
# SEGUNDA_SIMULAR=1: mostra o que pediria, sem disparar nada.
set -euo pipefail

raiz=$(git rev-parse --show-toplevel)
espera="${SEGUNDA_ESPERA_MINUTOS:-60}"
intervalo="${SEGUNDA_INTERVALO_SEGUNDOS:-60}"
site="${SITE:-}"
if [[ -z "$site" ]]; then
  site="https://$(tr '[:upper:]' '[:lower:]' <<< "${GITHUB_REPOSITORY_OWNER:?falta SITE}").github.io/${REPOSITORIO:?falta SITE}/"
fi

anotar() {
  echo "segunda-coleta: $1"
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    echo "$1" >> "$GITHUB_STEP_SUMMARY"
  fi
}

# O parâmetro muda a cada execução: a borda do GitHub Pages guarda a resposta por dez minutos.
baixar() {
  curl -fsS --retry 3 --retry-all-errors --retry-delay 5 --max-time 60 "${site}dados/_meta/$1.json?segunda=${GITHUB_RUN_ID:-$$}"
}

inicio=$(date +%s)
while :; do
  # A API pode não responder por um momento: a consulta que falha conta como fila ocupada.
  if em_curso=$(gh api --method GET "repos/{owner}/{repo}/actions/workflows/dados.yml/runs" -f per_page=20 \
      --jq '[.workflow_runs[] | select(.status != "completed")] | length' 2> /dev/null); then
    [[ "$em_curso" == 0 ]] && break
    echo "segunda-coleta: $em_curso execução(ões) do dados em curso; nova consulta em $intervalo s"
  else
    echo "segunda-coleta: a API do GitHub não respondeu; nova consulta em $intervalo s"
  fi
  if (( $(date +%s) - inicio >= espera * 60 )); then
    anotar "A fila do \`dados\` não esvaziou, ou a API não respondeu, em $espera min. Nada foi pedido."
    exit 0
  fi
  sleep "$intervalo"
done

locais=" $(sed -n 's/^FONTES=(\(.*\))$/\1/p' "$raiz/scripts/semente-enviar.sh") "
[[ "$locais" =~ [a-z] ]] || { echo "::error::a lista de fontes da coleta local não foi achada em scripts/semente-enviar.sh"; exit 1; }

execucao=$(baixar execucao)
candidatas=$(jq -r '.fontes[] | select(.status == "falha" or .status == "parcial") | .fonte' <<< "$execucao")
sem_conexao=()
com_falta=()
for fonte in $candidatas; do
  [[ "$fonte" =~ ^[a-z0-9]+$ && "$locais" != *" $fonte "* ]] || continue
  erros=$(baixar "$fonte" | jq -r '.erros[]?')
  if [[ "$erros" == *"sem resposta: "* || "$erros" == *"HTTP 403 em https://cdn.tse.jus.br/"* \
      || ( "$fonte" == alep && "$erros" == *"a resposta veio sem dado, e a cópia anterior tem"* ) ]]; then
    sem_conexao+=("$fonte")
  elif [[ "$erros" == *"connect timed out"* ]]; then
    com_falta+=("$fonte")
  fi
done

if (( ${#sem_conexao[@]} == 0 )); then
  anotar "Nenhuma fonte ficou sem conexão na última coleta. Nada foi pedido."
  exit 0
fi

pedidas="${sem_conexao[*]}${com_falta[*]:+ ${com_falta[*]}}"
if [[ "${SEGUNDA_SIMULAR:-}" == 1 ]]; then
  anotar "Simulação: pediria a coleta de: $pedidas."
  exit 0
fi
gh workflow run dados.yml --ref main -f fontes="$pedidas" > /dev/null
anotar "Coleta pedida ao \`dados\` para: $pedidas."
