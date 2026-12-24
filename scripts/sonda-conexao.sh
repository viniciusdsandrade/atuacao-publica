#!/usr/bin/env bash
# Testa, antes da coleta, se esta máquina alcança os portais oficiais (ADR-0178). Parte das máquinas do GitHub não
# completa conexão com um grupo deles, e a falha dura a execução inteira. Nesse caso, a coleta passa para outra máquina.
#
# Abre a conexão TLS com cada portal de scripts/portais-da-sonda.txt que serve às fontes pedidas, sem pedir página.
# Do portal com caminho na lista, pede também o cabeçalho: o TSE aceita a conexão e responde 403 a parte das máquinas.
# Troca de máquina quando dois ou mais portais ficam sem acesso, ou quando o único testado fica.
# Um portal só, entre vários, está fora do ar: outra máquina também não o alcançaria.
# A última máquina coleta de qualquer jeito: as fontes sem acesso ficam com a cópia anterior.
#
# Grava FONTES em GITHUB_ENV só na máquina que vai coletar. Sem FONTES, os outros passos do job não rodam.
# Grava trocar=true ou trocar=false em GITHUB_OUTPUT.
#
# SONDA_FONTES: fontes pedidas, separadas por espaço, ou "todas".
# SONDA_MAQUINA e SONDA_MAQUINAS: o número desta máquina e o limite delas.
# Precisa do timeout (coreutils), do openssl e do curl.
set -euo pipefail

lista="${SONDA_LISTA:-$(git rev-parse --show-toplevel)/scripts/portais-da-sonda.txt}"
maquina="${SONDA_MAQUINA:?falta SONDA_MAQUINA}"
maquinas="${SONDA_MAQUINAS:?falta SONDA_MAQUINAS}"

read -ra pedidas <<< "${SONDA_FONTES:?falta SONDA_FONTES}"
fontes=" ${pedidas[*]} "
[[ "$fontes" =~ ^[a-z0-9\ ]+$ ]] || { echo "::error::nome de fonte inválido na entrada"; exit 1; }

anotar() {
  echo "sonda-conexao: $1"
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    printf '%s\n\n' "$1" >> "$GITHUB_STEP_SUMMARY"
  fi
}

# Duas voltas de 10 s. Nas medidas, a conexão mais lenta que se completou levou 4 s, e a que falhou numa volta falhou nas
# duas. Certificado recusado conta como alcançado: quem o valida é o ETL (ADR-0170).
testar() {
  local volta saida codigo status
  for volta in 1 2; do
    codigo=0
    saida=$(timeout 10 openssl s_client -connect "$1:443" -servername "$1" < /dev/null 2>&1) || codigo=$?
    if [[ "$saida" == *"CONNECTED("* && "$codigo" != 124 ]]; then
      if [[ -n "$2" ]]; then
        status=$(curl -s -o /dev/null -I -A "$AGENTE" --max-time 20 -w '%{http_code}' "https://$1$2") || true
        [[ "$status" != 403 ]] || { echo "$1 recusa"; return; }
      fi
      echo "$1 conecta"
      return
    fi
  done
  echo "$1 sem-conexao"
}
export -f testar
export AGENTE="atuacao-publica${GITHUB_REPOSITORY:+ (+${GITHUB_SERVER_URL:-https://github.com}/$GITHUB_REPOSITORY)}"

hosts=$(while read -r fonte host caminho; do
  if [[ "$fonte" != "#"* && -n "$host" && ("$fontes" == *" todas "* || "$fontes" == *" $fonte "*) ]]; then
    echo "$host${caminho:+ $caminho}"
  fi
done < "$lista" | sort -u)

testados=0
sem_acesso=()
if [[ -n "$hosts" ]]; then
  resultado=$(xargs -P 20 -L 1 bash -c 'testar "$1" "${2:-}"' _ <<< "$hosts" | sort)
  while read -r host estado; do
    testados=$((testados + 1))
    case "$estado" in
      conecta) ;;
      recusa) sem_acesso+=("$host (HTTP 403)") ;;
      *) sem_acesso+=("$host") ;;
    esac
  done <<< "$resultado"
fi

falhas=${#sem_acesso[@]}
trocar=false
if (( falhas >= 2 || (falhas > 0 && falhas == testados) )); then
  trocar=true
fi

if (( testados == 0 )); then
  anotar "Máquina $maquina de $maquinas: nenhuma das fontes pedidas tem portal a testar."
else
  anotar "Máquina $maquina de $maquinas: alcançou $((testados - falhas)) de $testados portais testados.${sem_acesso[*]:+ Sem acesso: ${sem_acesso[*]}.}"
fi
if [[ "$trocar" == true && "$maquina" -lt "$maquinas" ]]; then
  anotar "A coleta passa para outra máquina."
else
  if [[ "$trocar" == true ]]; then
    trocar=false
    anotar "É a última máquina: a coleta segue nela, e as fontes sem acesso ficam com a cópia anterior."
  fi
  echo "FONTES=$fontes" >> "$GITHUB_ENV"
fi
echo "trocar=$trocar" >> "$GITHUB_OUTPUT"
