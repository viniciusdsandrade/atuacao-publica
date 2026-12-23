#!/usr/bin/env bash
# Testa, antes da coleta, se esta máquina alcança os portais oficiais (ADR-0178). Parte das máquinas do GitHub não
# completa conexão com um grupo deles, e a falha dura a execução inteira. Nesse caso, a coleta passa para outra máquina.
#
# Abre a conexão TLS com cada portal de scripts/portais-da-sonda.txt que serve às fontes pedidas, sem pedir página.
# Troca de máquina quando dois ou mais portais não completam a conexão, ou quando o único testado não completa.
# Um portal só, entre vários, está fora do ar: outra máquina também não o alcançaria.
# A última máquina coleta de qualquer jeito: as fontes sem conexão ficam com a cópia anterior.
#
# Grava FONTES em GITHUB_ENV só na máquina que vai coletar. Sem FONTES, os outros passos do job não rodam.
# Grava trocar=true ou trocar=false em GITHUB_OUTPUT.
#
# SONDA_FONTES: fontes pedidas, separadas por espaço, ou "todas".
# SONDA_MAQUINA e SONDA_MAQUINAS: o número desta máquina e o limite delas.
# Precisa do timeout (coreutils) e do openssl.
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
  local volta saida codigo
  for volta in 1 2; do
    codigo=0
    saida=$(timeout 10 openssl s_client -connect "$1:443" -servername "$1" < /dev/null 2>&1) || codigo=$?
    if [[ "$saida" == *"CONNECTED("* && "$codigo" != 124 ]]; then
      echo "$1 conecta"
      return
    fi
  done
  echo "$1 sem-conexao"
}
export -f testar

hosts=$(while read -r fonte host; do
  if [[ "$fonte" != "#"* && -n "$host" && ("$fontes" == *" todas "* || "$fontes" == *" $fonte "*) ]]; then
    echo "$host"
  fi
done < "$lista" | sort -u)

testados=0
sem_conexao=()
if [[ -n "$hosts" ]]; then
  resultado=$(xargs -P 20 -I{} bash -c 'testar "$1"' _ {} <<< "$hosts" | sort)
  while read -r host estado; do
    testados=$((testados + 1))
    [[ "$estado" == conecta ]] || sem_conexao+=("$host")
  done <<< "$resultado"
fi

falhas=${#sem_conexao[@]}
trocar=false
if (( falhas >= 2 || (falhas > 0 && falhas == testados) )); then
  trocar=true
fi

if (( testados == 0 )); then
  anotar "Máquina $maquina de $maquinas: nenhuma das fontes pedidas tem portal a testar."
else
  anotar "Máquina $maquina de $maquinas: alcançou $((testados - falhas)) de $testados portais testados.${sem_conexao[*]:+ Sem conexão: ${sem_conexao[*]}.}"
fi
if [[ "$trocar" == true && "$maquina" -lt "$maquinas" ]]; then
  anotar "A coleta passa para outra máquina."
else
  if [[ "$trocar" == true ]]; then
    trocar=false
    anotar "É a última máquina: a coleta segue nela, e as fontes sem conexão ficam com a cópia anterior."
  fi
  echo "FONTES=$fontes" >> "$GITHUB_ENV"
fi
echo "trocar=$trocar" >> "$GITHUB_OUTPUT"
