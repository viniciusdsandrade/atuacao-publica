#!/usr/bin/env bash
# Restaura, no CI, o cache cifrado de dados brutos e cursores (ADR-0061).
# Sem CACHE_CHAVE ou sem pacote cifrado, apenas sinaliza fallback para o cache aberto legado.
set -euo pipefail

SAIDA="${GITHUB_OUTPUT:-/dev/null}"
PACOTE=".cache-cifrado/dados.tar.gz.enc"

emitir() {
  echo "cifrado_restaurado=$1" >> "$SAIDA"
}

if [[ -z "${CACHE_CHAVE:-}" ]]; then
  emitir "false"
  exit 0
fi

if [[ ! -f "$PACOTE" ]]; then
  echo "cache cifrado: pacote ausente; tentando fallback aberto"
  emitir "false"
  exit 0
fi

pasta=$(mktemp -d)
trap 'rm -rf "$pasta"' EXIT

# Na troca da chave, o último pacote está com a atual ou já com a nova. Decifrar com a chave errada pode não dar erro no
# openssl: vale a chave cujo resultado é um gzip íntegro.
aberto=""
for variavel in CACHE_CHAVE CACHE_CHAVE_NOVA; do
  [[ -n "${!variavel:-}" ]] || continue
  if openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -md sha256 -pass "env:$variavel" \
      -in "$PACOTE" -out "$pasta/dados.tar.gz" 2> /dev/null && gzip -t "$pasta/dados.tar.gz" 2> /dev/null; then
    aberto="$variavel"
    break
  fi
done
if [[ -z "$aberto" ]]; then
  echo "cache cifrado: nenhuma chave abre o pacote; tentando fallback aberto"
  rm -f "$PACOTE"
  emitir "false"
  exit 0
fi

# Só entram os três caminhos previstos pelo workflow dados.yml. A lista é lida até o fim: com grep -q, o tar morreria no
# cano fechado, e o pipefail esconderia o caminho inesperado.
inesperados=$(tar -tzf "$pasta/dados.tar.gz" | grep -vcE '^(raw(/.*)?|publicado/_meta(/.*)?|publicado/index\.json)$' || true)
if [[ "$inesperados" != 0 ]]; then
  echo "cache cifrado: o pacote traz caminho inesperado; nada restaurado"
  exit 1
fi

mkdir -p data
tar -xzf "$pasta/dados.tar.gz" -C data
rm -rf .cache-cifrado
echo "cache cifrado: dados brutos e cursores restaurados"
emitir "true"
