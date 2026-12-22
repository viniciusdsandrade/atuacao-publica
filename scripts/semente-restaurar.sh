#!/usr/bin/env bash
# Restaura, no CI, o cache das casas coletadas na rede do mantenedor (ADR-0034). Sem o segredo, não faz nada.
# Grava em SEMENTE (GITHUB_ENV) as fontes restauradas, para o workflow pular a coleta delas.
#
# O asset é o da chave que o CI tem: o nome traz a impressão dela (16 primeiros dígitos do SHA-256).
# O nome fixo, de antes da impressão, ainda vale enquanto a release tiver um asset com ele.
#
# Variáveis: SEMENTE_CHAVE (segredo), GH_TOKEN e GITHUB_ENV (do Actions).
set -euo pipefail

RELEASE=semente-coleta-local
ASSET_ANTIGO=semente-coleta-local.tar.gz.enc

if [[ -z "${SEMENTE_CHAVE:-}" ]]; then
  echo "semente: segredo ausente; nenhuma casa restaurada"
  exit 0
fi

pasta=$(mktemp -d)
trap 'rm -rf "$pasta"' EXIT
impressao=$(printf '%s' "$SEMENTE_CHAVE" | openssl dgst -sha256 -r | cut -c1-16)
asset="semente-$impressao.tar.gz.enc"
if ! gh release download "$RELEASE" --pattern "$asset" --dir "$pasta" > /dev/null 2>&1; then
  asset="$ASSET_ANTIGO"
  if ! gh release download "$RELEASE" --pattern "$asset" --dir "$pasta" > /dev/null 2>&1; then
    echo "semente: release $RELEASE sem o asset desta chave; nenhuma casa restaurada"
    exit 0
  fi
fi
if ! openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -md sha256 -pass env:SEMENTE_CHAVE \
    -in "$pasta/$asset" -out "$pasta/semente.tar.gz" 2> /dev/null; then
  echo "semente: a chave não abre o asset; nenhuma casa restaurada"
  exit 0
fi

# Só entram caminhos esperados: cache bruto e cursores das casas da semente.
# A lista é lida até o fim: com grep -q, o tar morreria no cano fechado, e o pipefail esconderia o caminho inesperado.
inesperados=$(tar -tzf "$pasta/semente.tar.gz" | grep -vcE '^(raw/(almg|alrs|ales|alepe|cldf|alba|alema|alerr|alap|alese|alego|caraguatatuba|executivomg|executivoba|executivope|executivose|executivorn|executivoro|executivoto)(/.*)?|publicado/_meta/(almg|alrs|ales|alepe|cldf|alba|alema|alerr|alap|alese|alego|caraguatatuba|executivomg|executivoba|executivope|executivose|executivorn|executivoro|executivoto)\.json|reserva/|reserva/raw/((senado|alero|aleac|aleam|alepi)(/.*)?)?|reserva/publicado/(_meta/((senado|alero|aleac|aleam|alepi)\.json)?)?)$' || true)
if [[ "$inesperados" != 0 ]]; then
  echo "semente: o pacote traz caminho inesperado; nada restaurado"
  exit 1
fi
mkdir -p data
# O histórico de deputados do CI pode ter quem a semente nunca viu: a casa que entra na semente chega com o histórico
# de um clone novo. A semente sobrescreveria o arquivo, e o perfil sumiria do site. Os dois se juntam.
mkdir -p "$pasta/historicos"
for arquivo in data/raw/*/historico-deputados.json; do
  [[ -f "$arquivo" ]] || continue
  fonte=$(basename "$(dirname "$arquivo")")
  cp "$arquivo" "$pasta/historicos/$fonte.json"
done
# O mesmo vale para a lista de ocupantes dos gabinetes da ALES (ADR-0114). No gabinete que está nas duas, fica o da semente.
ocupantes=data/raw/ales/cotas/ocupantes.json
if [[ -s "$ocupantes" ]]; then
  cp "$ocupantes" "$pasta/ocupantes.json"
fi
mkdir -p "$pasta/pacote"
tar -xzf "$pasta/semente.tar.gz" -C "$pasta/pacote"
for parte in raw publicado; do
  if [[ -d "$pasta/pacote/$parte" ]]; then
    mkdir -p "data/$parte"
    cp -R "$pasta/pacote/$parte/." "data/$parte/"
  fi
done
for anterior in "$pasta"/historicos/*.json; do
  [[ -f "$anterior" ]] || continue
  fonte=$(basename "$anterior" .json)
  scripts/historico-mesclar.sh "$anterior" "data/raw/$fonte/historico-deputados.json"
done
if [[ -s "$pasta/ocupantes.json" ]]; then
  jq -s '{gabinetes: (.[0].gabinetes + .[1].gabinetes)}' "$pasta/ocupantes.json" "$ocupantes" > "$pasta/ocupantes.mesclado.json"
  mv "$pasta/ocupantes.mesclado.json" "$ocupantes"
fi

fontes=$(tar -tzf "$pasta/semente.tar.gz" | sed -nE 's#^publicado/_meta/([a-z]+)\.json$#\1#p' | sort -u | tr '\n' ' ')
echo "SEMENTE= ${fontes}" >> "$GITHUB_ENV"
for fonte in $fontes; do
  echo "semente: $fonte restaurada, coleta de $(jq -r '.ultima_coleta_ok // .terminado_em // "data desconhecida"' "data/publicado/_meta/$fonte.json")"
done
# A reserva (ADR-0161) não entra em SEMENTE: a coleta dessas fontes segue no CI.
if [[ -d "$pasta/pacote/reserva" ]]; then
  scripts/reserva-mesclar.sh "$pasta/pacote/reserva" data
fi
