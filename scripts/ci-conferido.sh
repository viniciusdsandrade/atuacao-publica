#!/usr/bin/env bash
# Só coleta e só publica o commit que passou no CI (ADR-0169).
# Procura as execuções do workflow `ci` neste commit, na main, vindas de push ou de disparo manual:
# - uma com sucesso: segue;
# - alguma em curso: espera até CI_ESPERA_MINUTOS (padrão: 30);
# - nenhuma com sucesso e nenhuma em curso: falha;
# - nenhuma execução depois de CI_SEM_EXECUCAO_MINUTOS (padrão: 10): falha. É o caso do commit com "[skip ci]".
# Fora da main não há deploy: o script não confere nada.
# Precisa de gh autenticado (no CI, GH_TOKEN e GH_REPO) e de jq.
set -euo pipefail

commit="${GITHUB_SHA:?falta GITHUB_SHA}"
ramo="${GITHUB_REF:-}"
workflow="${CI_WORKFLOW:-ci.yml}"
espera="${CI_ESPERA_MINUTOS:-30}"
sem_execucao="${CI_SEM_EXECUCAO_MINUTOS:-10}"
intervalo="${CI_INTERVALO_SEGUNDOS:-30}"

if [[ "$ramo" != "refs/heads/main" ]]; then
  echo "ci-conferido: execução fora da main ($ramo): não há deploy, nada a conferir"
  exit 0
fi

inicio=$(date +%s)
while :; do
  agora=$(date +%s)
  # A API pode não responder por um momento: a consulta que falha conta como "ainda sem resposta".
  if execucoes=$(gh api --method GET "repos/{owner}/{repo}/actions/workflows/$workflow/runs" \
      -f head_sha="$commit" -f per_page=50 \
      --jq '[.workflow_runs[] | select(.head_branch == "main" and (.event == "push" or .event == "workflow_dispatch"))
             | {id, status, conclusion, event}]' 2> /dev/null); then
    total=$(jq 'length' <<< "$execucoes")
    if [[ $(jq 'any(.[]; .status == "completed" and .conclusion == "success")' <<< "$execucoes") == true ]]; then
      echo "ci-conferido: o CI passou no commit $commit"
      exit 0
    fi
    em_curso=$(jq '[.[] | select(.status != "completed")] | length' <<< "$execucoes")
    if (( total > 0 && em_curso == 0 )); then
      echo "::error::o CI não passou no commit $commit; nada é coletado nem publicado"
      jq -r '.[] | "ci-conferido: execução \(.id) (\(.event)): \(.conclusion)"' <<< "$execucoes"
      exit 1
    fi
    if (( total == 0 && agora - inicio >= sem_execucao * 60 )); then
      echo "::error::nenhuma execução do CI para o commit $commit depois de $sem_execucao min; nada é coletado nem publicado"
      exit 1
    fi
    echo "ci-conferido: $total execução(ões) do CI no commit, $em_curso em curso; nova consulta em $intervalo s"
  else
    echo "ci-conferido: a API do GitHub não respondeu; nova consulta em $intervalo s"
  fi
  if (( agora - inicio >= espera * 60 )); then
    echo "::error::o CI do commit $commit não terminou em $espera min; nada é coletado nem publicado"
    exit 1
  fi
  sleep "$intervalo"
done
