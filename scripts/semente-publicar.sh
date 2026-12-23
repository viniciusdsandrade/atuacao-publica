#!/usr/bin/env bash
# Pede ao CI uma publicação sem coleta quando o envio da coleta local chega depois da execução diária (ADR-0173).
# Roda na raiz do repositório, com o gh autenticado, depois de scripts/semente-enviar.sh.
#
# O envio feito a tempo entra no site pela execução diária do workflow dados. O que atrasa esperaria a do dia seguinte.
# Não há pedido quando a execução diária vem em até seis horas, quando o agendamento do CI está desligado, nem quando já
# há execução na fila: ela ainda vai restaurar a semente, e um pedido novo tiraria a que espera da fila.
#
# SEMENTE_SIMULAR=1: consulta e mostra o que faria, sem pedir.
# SEMENTE_AGORA: segundos desde 1970, para ensaio (padrão: agora).
set -euo pipefail

FOLGA_HORAS=6
workflow=.github/workflows/dados.yml

# O horário da execução diária vem do próprio workflow, em UTC: não há outra cópia dele para ficar errada.
horario=$(sed -nE "s/^ *- cron: '([0-9]+) ([0-9]+) \* \* \*'.*/\2 \1/p" "$workflow" | head -n 1)
[[ -n "$horario" ]] || { echo "semente: horário da execução diária não encontrado em $workflow; publicação não pedida"; exit 1; }
read -r hora minuto <<< "$horario"
agora="${SEMENTE_AGORA:-$(date -u +%s)}"
falta=$(( (10#$hora * 3600 + 10#$minuto * 60 - agora % 86400 + 86400) % 86400 ))
if (( falta <= FOLGA_HORAS * 3600 )); then
  echo "semente: a execução diária começa em $((falta / 60)) min e leva este envio; nada a pedir"
  exit 0
fi

agendado=$(gh variable list --json name,value --jq '.[] | select(.name == "ETL_AGENDADO") | .value')
if [[ "$agendado" != true ]]; then
  echo "semente: o agendamento do CI está desligado (ETL_AGENDADO); publicação não pedida"
  exit 0
fi

na_fila=$(gh run list --workflow dados.yml --limit 20 --json status \
  --jq '[.[] | select(.status == "queued" or .status == "pending" or .status == "waiting" or .status == "requested")] | length')
if (( na_fila > 0 )); then
  echo "semente: já há execução do workflow dados na fila, e ela leva este envio; nada a pedir"
  exit 0
fi

if [[ "${SEMENTE_SIMULAR:-}" == 1 ]]; then
  echo "semente: simulação: pediria a publicação deste envio, sem coleta"
  exit 0
fi
gh workflow run dados.yml --ref main -f fonte=nenhuma > /dev/null
echo "semente: envio depois da execução diária; publicação sem coleta pedida ao CI"
