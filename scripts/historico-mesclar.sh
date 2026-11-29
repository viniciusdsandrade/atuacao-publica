#!/usr/bin/env bash
# Junta dois históricos de deputados de uma casa (data/raw/{fonte}/historico-deputados.json, ADR-0006).
# O histórico só cresce: quem foi visto numa coleta segue nele, mesmo que a outra coleta nunca o tenha visto.
#
# Uso: scripts/historico-mesclar.sh ANTERIOR ATUAL
#   Grava em ATUAL a união dos dois. No id que está nos dois, fica o registro de ATUAL, com a primeira data em que
#   alguma coleta o viu e a última. O id que só está em ANTERIOR entra como estava.
set -euo pipefail

[[ $# -eq 2 ]] || { echo "uso: scripts/historico-mesclar.sh ANTERIOR ATUAL"; exit 2; }
anterior=$1
atual=$2
[[ -s "$anterior" ]] || exit 0
if [[ ! -s "$atual" ]]; then
  cp "$anterior" "$atual"
  exit 0
fi

saida="$atual.mesclado"
jq -s '
  def menor(a; b): [a, b] | map(select(. != null)) | min;
  def maior(a; b): [a, b] | map(select(. != null)) | max;
  (.[0].registros // []) as $ant
  | (.[1].registros // []) as $atu
  | ($ant | map({key: .id, value: .}) | from_entries) as $porId
  | ($atu | map(.id)) as $ids
  | {registros: (
      ($atu | map(. as $r | $porId[$r.id] as $p
        | if $p == null then $r
          else $r + {primeiro_visto_em: menor($r.primeiro_visto_em; $p.primeiro_visto_em),
                     ultimo_visto_em: maior($r.ultimo_visto_em; $p.ultimo_visto_em)}
          end))
      + ($ant | map(select(.id as $i | $ids | index($i) | not)))
    )}
' "$anterior" "$atual" > "$saida"
antes=$(jq '.registros | length' "$atual")
depois=$(jq '.registros | length' "$saida")
mv "$saida" "$atual"
if (( depois > antes )); then
  echo "historico: $atual ganhou $((depois - antes)) registro(s) da coleta anterior"
fi
