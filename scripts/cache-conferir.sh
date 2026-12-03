#!/usr/bin/env bash
# Para a execução quando existe cache de dados brutos e o mais recente não foi restaurado (ADR-0069).
# Sem o cache, a coleta recomeça do zero, estoura o limite do job e guarda um cache parcial por cima do bom.
# Na primeira execução não há cache, e a coleta segue.
# Roda quando o pacote cifrado não abriu. CACHE_ABERTO traz a chave do cache sem cifra restaurado, vazia se nenhum.
set -euo pipefail

existe() {
  [[ $(gh cache list --repo "$GITHUB_REPOSITORY" --key "$1" --limit 1 --json key --jq length) -gt 0 ]]
}

# Com a chave cadastrada, o pacote cifrado é o mais recente. O cache sem cifra é de antes dela e não serve de reserva.
if [[ -n "${CACHE_CHAVE:-}" ]] && existe dados-cifrado-; then
  echo "::error::o repositório tem cache cifrado, mas ele não foi restaurado; a coleta não começa e nenhum cache é guardado"
  exit 1
fi

if [[ -z "${CACHE_ABERTO:-}" ]] && existe dados-; then
  echo "::error::o repositório tem cache de dados brutos, mas a restauração falhou; a coleta não começa e nenhum cache é guardado"
  exit 1
fi

if [[ -z "${CACHE_ABERTO:-}" ]]; then
  echo "cache: nenhum cache de dados brutos no repositório; a coleta começa do zero"
fi
