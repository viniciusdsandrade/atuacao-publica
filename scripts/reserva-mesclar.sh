#!/usr/bin/env bash
# Junta ao cache do CI a reserva da coleta local (ADR-0161): as fontes que respondem ao runner em alguns dias e em outros não.
# Roda antes da coleta. Cada arquivo entra só se foi capturado depois do que o CI já tem, ou se o CI não o tem. A coleta
# segue normal: com a fonte no ar, ela renova o que precisa; com a fonte fora, o cache já traz a cópia da rede do mantenedor.
#
# Uso: scripts/reserva-mesclar.sh RESERVA DADOS
#   As duas pastas têm raw/{fonte} e publicado/_meta/{fonte}.json. Precisa de jq.
set -euo pipefail

[[ $# -eq 2 ]] || { echo "uso: scripts/reserva-mesclar.sh RESERVA DADOS"; exit 2; }
reserva=$1
dados=$2
aqui=$(cd "$(dirname "$0")" && pwd)

# Uma linha por arquivo baixado: metadado, captura e caminho do conteúdo, relativos à pasta de dados.
listar() {
  [[ -d "$1/raw/$2" ]] || return 0
  (cd "$1" && find "raw/$2" -name '*.meta.json' -print0 \
    | xargs -0 jq -r '[input_filename, .capturado_em, .caminho] | @tsv')
}

for pasta in "$reserva"/raw/*/; do
  [[ -d "$pasta" ]] || continue
  fonte=$(basename "$pasta")
  entraram=0
  while IFS=$'\t' read -r meta caminho; do
    [[ "$caminho" == "raw/$fonte/"* && "$caminho" != *..* && -f "$reserva/$caminho" ]] || continue
    mkdir -p "$(dirname "$dados/$caminho")"
    cp "$reserva/$caminho" "$dados/$caminho"
    # O metadado por último: se a cópia parar no meio, o arquivo é copiado ou baixado de novo.
    cp "$reserva/$meta" "$dados/$meta"
    entraram=$((entraram + 1))
  done < <(awk -F'\t' 'NR == FNR { tem[$1] = $2; next } !($1 in tem) || $2 > tem[$1] { print $1 "\t" $3 }' \
    <(listar "$dados" "$fonte"; echo) <(listar "$reserva" "$fonte"))

  if [[ -f "$reserva/raw/$fonte/historico-deputados.json" ]]; then
    mkdir -p "$dados/raw/$fonte"
    "$aqui/historico-mesclar.sh" "$reserva/raw/$fonte/historico-deputados.json" "$dados/raw/$fonte/historico-deputados.json"
  fi

  # O cursor diz a data da última coleta válida. Vale o da coleta mais nova.
  cursor="publicado/_meta/$fonte.json"
  if [[ -f "$reserva/$cursor" ]]; then
    nova=$(jq -r '.ultima_coleta_ok // ""' "$reserva/$cursor")
    atual=""
    [[ -f "$dados/$cursor" ]] && atual=$(jq -r '.ultima_coleta_ok // ""' "$dados/$cursor")
    if [[ "$nova" > "$atual" ]]; then
      mkdir -p "$dados/publicado/_meta"
      cp "$reserva/$cursor" "$dados/$cursor"
    fi
  fi
  echo "reserva: $fonte: $entraram arquivo(s) mais novos que os do cache"
done
