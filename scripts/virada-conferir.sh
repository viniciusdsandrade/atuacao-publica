#!/usr/bin/env bash
# Conferência da virada de legislatura (checklist em docs/ROADMAP.md): conta, no índice publicado, quem está em exercício
# por cargo e as posses previstas. As colunas são as da tabela do ensaio de 2026-12-03, para comparar com a linha da data.
# Mostra também o que não pode sobrar depois de uma posse: a posse que segue "prevista" e o mandato que segue vigente,
# com data até o dia da publicação. No dia da posse, ela já não é prevista; no dia do fim, o mandato já não é vigente.
# Uso:
#   scripts/virada-conferir.sh                   lê data/publicado/index.json
#   scripts/virada-conferir.sh ARQUIVO_OU_URL    lê o índice de um arquivo ou do endereço do site (.../dados/index.json)
# Precisa de jq e, para o endereço, de curl.
set -euo pipefail

raiz=$(git rev-parse --show-toplevel)
origem="${1:-$raiz/data/publicado/index.json}"

if [[ "$origem" =~ ^https?:// ]]; then
  indice=$(curl -fsS --max-time 120 "$origem")
else
  indice=$(cat "$origem")
fi

jq -r '
  def data: capture("(?<d>[0-9]{4}-[0-9]{2}-[0-9]{2})").d;
  (.gerado_em | data) as $hoje
  | .politicos as $p
  | def em(c): [$p[] | select(.em_exercicio and .cargo == c)];
    def ufs(c): [$p[] | select(.cargo == c) | .uf] | unique;
    def sem(c): (ufs(c) - (em(c) | map(.uf) | unique)) | if length == 0 then "nenhuma" else join(", ") end;
    def nomes(c): em(c) | map(.nome) | if length == 0 then "ninguém" else join(", ") end;
    [$p[] | select(.situacao // "" | test("posse prevista em "))] as $previstas
  | [$p[] | select(.em_exercicio and (.situacao // "" | test("^Mandato vigente .*até ")))] as $vigentes
  | "publicação de \(.gerado_em), \(.total) perfis",
    "em exercício:",
    "  presidente: \(nomes("presidente")); vice-presidente: \(nomes("vice_presidente"))",
    "  governadores: \(em("governador") | length); UFs sem governador em exercício: \(sem("governador"))",
    "  vice-governadores: \(em("vice_governador") | length)",
    "  deputados distritais: \(em("deputado_distrital") | length)",
    "  deputados estaduais: \(em("deputado_estadual") | length) em \(em("deputado_estadual") | map(.uf) | unique | length) UFs; UFs sem deputado estadual em exercício: \(sem("deputado_estadual"))",
    "  deputados federais: \(em("deputado_federal") | length)",
    "  senadores: \(em("senador") | length)",
    "posses previstas: \($previstas | length)",
    ($previstas | group_by(.situacao | data) | .[] | "  \(.[0].situacao | data): \(length)"),
    "posses com data até \($hoje) que seguem previstas: \([$previstas[] | select((.situacao | data) <= $hoje)] | length)",
    "mandatos vigentes com fim até \($hoje): \([$vigentes[] | select((.situacao | [scan("[0-9]{4}-[0-9]{2}-[0-9]{2}")] | last) <= $hoje)] | length)"
' <<< "$indice"
