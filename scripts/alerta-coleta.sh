#!/usr/bin/env bash
# Abre uma issue, com o rótulo "coleta", em nove casos:
# - Fonte sem coleta válida há mais de ALERTA_DIAS dias (padrão: 3). Vale para a fonte que falha e para a casa da coleta
#   local (ADR-0034) cuja semente envelheceu: nela o cursor diz "ok", mas com a data da última coleta feita na máquina
#   do mantenedor.
# - Coleta parcial (ADR-0107): a fonte responde, mas um grupo de arquivos está sem atualização há mais de
#   ALERTA_PARCIAL_DIAS dias (padrão: 10, a semana do rodízio e mais três). A listagem suspeita avisa na hora. Os grupos
#   de scripts/coleta-parcial-conhecida.txt ficam fora.
# - Queda de perfis em exercício entre duas publicações (ADR-0107).
# - Legislatura nova com mandatos numa fonte cujo adaptador fixa a legislatura no código (ADR-0132).
# - Posse há mais de ALERTA_POSSE_DIAS dias (padrão 7) sem a lista da legislatura nova na casa (ADR-0166).
# - Aviso do frescor do dado (ADR-0117): bloco parado, com datas impossíveis, com nomes que deixaram de casar, que
#   encolheu ou com campo que esvaziou (ADR-0129). O bloco parado da lista scripts/dado-parado-conhecido.txt fica fora
#   enquanto a última data for a da lista.
# - Divergência na conferência por amostra (ADR-0136): registro publicado diferente do registro oficial pedido de novo.
# - Publicação bloqueada (ADR-0138): perfil da publicação anterior sumiria na nova (ADR-0006), ou a soma das despesas de
#   uma fonte ficaria negativa ou perderia mais de 20% (ADR-0160).
# - Soma das despesas de um ano fechado mais de 50% maior que na publicação anterior, ou negativa e pequena (ADR-0160).
# - Publicação parada (ADR-0138): última publicação em _meta/execucao.json há mais de ALERTA_PUBLICACAO_DIAS dias
#   (padrão: 3), sem bloqueio aberto.
# Uma issue aberta por fonte e caso. As duas primeiras, a legislatura nova, a publicação bloqueada, a publicação parada
# e o aviso do frescor fecham sozinhos quando o dado volta, a publicação passa ou o adaptador cobre. A queda de perfis,
# o bloco que encolheu, o campo que esvaziou, a soma que aumentou e a divergência só se veem na publicação em que aconteceram: a issue fica
# até alguém conferir.
# Lê os cursores em data/publicado/_meta/{fonte}.json, ou na pasta indicada por ALERTA_META.
# Precisa de gh autenticado (no CI, GH_TOKEN) e de jq.
# Uso:
#   scripts/alerta-coleta.sh                    abre e fecha issues
#   ALERTA_SIMULAR=1 scripts/alerta-coleta.sh   só mostra o que faria
set -euo pipefail
shopt -s nullglob

raiz=$(git rev-parse --show-toplevel)
pasta="${ALERTA_META:-$raiz/data/publicado/_meta}"
bloqueio="${ALERTA_BLOQUEIO:-$raiz/data/publish-bloqueado.json}"
dias="${ALERTA_DIAS:-3}"
dias_parcial="${ALERTA_PARCIAL_DIAS:-10}"
dias_posse="${ALERTA_POSSE_DIAS:-7}"
dias_publicacao="${ALERTA_PUBLICACAO_DIAS:-3}"
publish_outcome="${PUBLISH_OUTCOME:-}"
conhecidas="${ALERTA_CONHECIDAS:-$raiz/scripts/coleta-parcial-conhecida.txt}"
paradas="${ALERTA_PARADAS:-$raiz/scripts/dado-parado-conhecido.txt}"
rotulo=coleta

# A API do GitHub pode não responder ao runner por um momento (tempo esgotado em 2026-12-02). Três tentativas.
# Só para leitura e para o que pode repetir sem efeito: a criação de issue repetida abriria duas.
repetir() {
  local tentativa
  for tentativa in 1 2 3; do
    "$@" && return 0
    (( tentativa < 3 )) || break
    echo "alerta-coleta: tentativa $tentativa falhou; nova em $((tentativa * 15)) s" >&2
    sleep $((tentativa * 15))
  done
  return 1
}

executar() {
  if [[ "${ALERTA_SIMULAR:-}" == 1 ]]; then
    echo "alerta-coleta: simulação: $*"
  else
    "$@"
  fi
}

abrir() {
  executar repetir gh label create "$rotulo" --color B60205 --description "Fonte sem coleta válida" --force
  executar gh issue create --title "$1" --label "$rotulo" --body "$2"
}

# Grupos da lista versionada: fonte, grupo e máximo de arquivos.
aceitos=$(awk '!/^#/ && NF >= 3 { print $1 "\t" $2 "\t" $3 }' "$conhecidas" \
  | jq -Rn '[inputs | split("\t") | {fonte: .[0], grupo: .[1], maximo: (.[2] | tonumber)}]')

# Endpoint REST de issues, não a busca: a busca demora a enxergar issue recém-criada.
abertas=$(repetir gh api --method GET "repos/{owner}/{repo}/issues" -f state=open -f labels="$rotulo" -f per_page=100 \
  --jq '[.[] | select(.pull_request == null) | {number, title}]')
execucao=""
if [[ -n "${GITHUB_RUN_ID:-}" ]]; then
  execucao="Execução: ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}"
fi

conferidos=0
for cursor in "$pasta"/*.json; do
  [[ "$(basename "$cursor")" =~ ^(execucao|frescor|conferencia|somas)\.json$ ]] && continue
  conferidos=$((conferidos + 1))
  fonte=$(jq -r '.fonte' "$cursor")
  status=$(jq -r '.status' "$cursor")
  titulo="coleta sem dado válido: $fonte"
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  # Última coleta válida mais antiga que o limite, com qualquer status. Sem nenhuma coleta válida, só conta a falha:
  # fonte nova, que ainda não rodou, não é alerta.
  falhando=$(jq -r --argjson dias "$dias" '
    if .ultima_coleta_ok == null then .status == "falha"
    else (now - (.ultima_coleta_ok | sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601)) > $dias * 86400 end' "$cursor")

  if [[ "$falhando" == true && -z "$numeros" ]]; then
    corpo=$(jq -r --argjson dias "$dias" --arg execucao "$execucao" '
      (if .ultima_coleta_ok == null then "A fonte `\(.fonte)` não tem nenhuma coleta válida.\n\n"
       else "A fonte `\(.fonte)` está sem coleta válida há mais de \($dias) dias.\n\n" end)
      + "- Status da última execução: \(.status)\n"
      + "- Última execução: \(.ultima_execucao // "nenhuma")\n"
      + "- Última coleta válida: \(.ultima_coleta_ok // "nenhuma")\n"
      + "- Erros:\n"
      + (if (.erros | length) == 0 then "  - nenhum registrado" else [.erros[:5][] | "  - " + .] | join("\n") end) + "\n\n"
      + (if .status == "falha" then "O site mantém o último dado válido e marca os blocos da fonte como desatualizados.\n"
         else "O status não é de falha e a data não anda: é o caso de casa da coleta local (ADR-0034) com a semente antiga. Confira o agendamento ou rode `scripts/semente-enviar.sh`.\n\nO site mostra o dado da última coleta local, com a data dela, sem o aviso de fonte desatualizada.\n" end)
      + "Esta issue fecha sozinha quando a coleta voltar.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$cursor")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $fonte sem coleta válida; issue aberta"
  elif [[ -n "$numeros" && "$falhando" != true && ( "$status" == ok || "$status" == parcial ) ]]; then
    ok=$(jq -r '.ultima_coleta_ok' "$cursor")
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "A coleta voltou: status $status, coleta válida em $ok."
      echo "alerta-coleta: $fonte voltou; issue #$numero fechada"
    done
  fi

  # Legislatura nova com mandatos na fonte (ADR-0132). Sem mandatos, ela só fica registrada no cursor.
  titulo="legislatura nova com mandatos: $fonte"
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  mandatos=$(jq -r '.legislatura_nova.mandatos // 0' "$cursor")
  if [[ "$mandatos" -gt 0 && -z "$numeros" ]]; then
    corpo=$(jq -r --arg execucao "$execucao" '
      .legislatura_nova as $l
      | "A fonte `\(.fonte)` publicou a \($l.numero)ª legislatura (id \($l.id), de \($l.inicio) a \($l.fim // "data não informada")), "
      + "com \($l.mandatos) mandato(s).\n\n"
      + "Nas casas em SAPL, a coleta passa a cobri-la sozinha no dia do início dela (ADR-0134). Nesse dia, confira no site "
      + "os deputados em exercício da casa e os mandatos novos.\n"
      + "Esta issue fecha sozinha quando o adaptador cobrir a legislatura nova.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$cursor")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $fonte com legislatura nova; issue aberta"
  elif [[ -n "$numeros" && $(jq '.legislatura_nova == null' "$cursor") == true ]]; then
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "O adaptador cobre a legislatura nova: a fonte não publica outra depois dela."
      echo "alerta-coleta: $fonte cobre a legislatura nova; issue #$numero fechada"
    done
  fi

  # Posse já ocorrida, e a casa ainda não mostra a lista da legislatura nova (ADR-0166).
  titulo="posse sem lista nova: $fonte"
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  atrasada=$(jq --argjson dias "$dias_posse" '.legislatura_nova.inicio as $i
    | $i != null and (($i + "T00:00:00Z" | fromdateiso8601) + $dias * 86400 < now)' "$cursor")
  if [[ "$atrasada" == true && -z "$numeros" ]]; then
    corpo=$(jq -r --arg execucao "$execucao" '
      .legislatura_nova as $l
      | "A posse da \($l.numero)ª legislatura foi em \($l.inicio), e a lista de deputados da fonte `\(.fonte)` ainda não é a dela. "
      + "Os eleitos seguem sem registro de exercício no site.\n\n"
      + "Confira a listagem no portal da casa: se ela já traz os deputados novos, a página mudou de endereço ou de formato.\n"
      + "Esta issue fecha sozinha quando a lista nova aparecer (ADR-0166).\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$cursor")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $fonte sem a lista da legislatura nova; issue aberta"
  elif [[ "$atrasada" == false && -n "$numeros" ]]; then
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "A lista da legislatura nova apareceu."
      echo "alerta-coleta: $fonte com a lista nova; issue #$numero fechada"
    done
  fi

  # Coleta parcial: a fonte com falha fica com o caso acima.
  [[ "$status" == ok || "$status" == parcial ]] || continue
  titulo="coleta parcial: $fonte"
  numeros=$(jq -r --arg t "$titulo" '.[] | select(.title == $t) | .number' <<< "$abertas")
  grupos=$(jq -c --argjson dias "$dias_parcial" --argjson aceitos "$aceitos" '
    .fonte as $fonte
    | [ (if .status == "parcial" then .parciais // [] else [] end)[] | . as $p
        | select(any($aceitos[]; .fonte == $fonte and .grupo == $p.grupo and $p.arquivos <= .maximo) | not)
        | .vencido = (.grupo == "listagem"
            or (now - (.desde | sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601)) > $dias * 86400) ]' "$cursor")

  if [[ -z "$numeros" && $(jq 'any(.[]; .vencido)' <<< "$grupos") == true ]]; then
    corpo=$(jq -r --arg fonte "$fonte" --argjson dias "$dias_parcial" --arg execucao "$execucao" '
      "A fonte `\($fonte)` responde, mas a coleta ficou incompleta. Sem atualização há mais de \($dias) dias, ou com listagem suspeita:\n\n"
      + ([.[] | select(.vencido) | "- `\(.grupo)`: \(.arquivos) arquivo(s), desde \(.desde)\n  - \(.erro)"] | join("\n")) + "\n\n"
      + (if any(.[]; .vencido | not) then "Outros grupos incompletos nesta execução:\n\n"
           + ([.[] | select(.vencido | not) | "- `\(.grupo)`: \(.arquivos) arquivo(s), desde \(.desde)"] | join("\n")) + "\n\n" else "" end)
      + "O site mantém o último dado válido de cada arquivo e marca os blocos da fonte como desatualizados.\n\n"
      + "Se a fonte não vai mais entregar o grupo, registre em `scripts/coleta-parcial-conhecida.txt`, com o motivo (ADR-0107).\n"
      + "Esta issue fecha sozinha quando não restar grupo incompleto fora dessa lista.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' <<< "$grupos")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $fonte com coleta parcial; issue aberta"
  elif [[ -n "$numeros" && $(jq 'length' <<< "$grupos") == 0 ]]; then
    for numero in $numeros; do
      executar repetir gh issue close "$numero" --comment "A coleta voltou: status $status, sem grupo incompleto fora da lista conhecida."
      echo "alerta-coleta: $fonte sem grupo incompleto; issue #$numero fechada"
    done
  fi
done

# Queda de perfis e bloco que encolheu. A publicação é a mesma até o próximo publish: o título com a data dela evita repetir
# a issue, mesmo depois de fechada.
inedito() {
  [[ -n "${todas:-}" ]] || todas=$(repetir gh api --method GET "repos/{owner}/{repo}/issues" -f state=all -f labels="$rotulo" \
    -f per_page=100 --jq '[.[] | select(.pull_request == null) | .title]') || exit 1
  [[ $(jq --arg t "$1" 'any(.[]; . == $t)' <<< "$todas") != true ]]
}

relatorio="$pasta/execucao.json"
# Publicação bloqueada pela trava do ADR-0006 (ADR-0138): abre na primeira execução barrada e fecha quando o publish volta a passar.
titulo_bloqueio="publicação bloqueada"
numeros_bloqueio=$(jq -r --arg t "$titulo_bloqueio" '.[] | select(.title == $t) | .number' <<< "$abertas")
if [[ -f "$bloqueio" ]]; then
  if [[ -z "$numeros_bloqueio" ]]; then
    corpo=$(jq -r --arg execucao "$execucao" '
      "O passo `publish` foi bloqueado. Nada foi gravado: o site segue com a publicação anterior, de \(.ultima_publicacao // "data desconhecida").\n\n"
      + (if .total == 0 then "" else
        "\(.total) perfil(is) da publicação anterior sumiriam (ADR-0006):\n\n"
        + ([.perfis[:20][] | "- `" + . + "`"] | join("\n"))
        + (if .total > 20 then "\n- ... e mais \(.total - 20) perfil(is)" else "" end) + "\n\n"
        + "Confira a fonte oficial antes de liberar qualquer remoção. Se o perfil some com razão (por exemplo, retotalização do TSE), "
        + "liste o identificador em `ETL_PERMITIR_REMOCAO` por uma execução e apague a variável depois. Se a fonte veio com defeito, "
        + "corrija a leitura sem liberar.\n\n" end)
      + (if ((.somas // []) | length) == 0 then "" else
        "Somas de despesas fora do esperado (ADR-0160):\n\n"
        + ([.somas[:20][] | "- `\(.fonte_id)`, \(.ano): \(.motivo), de \(.antes // "sem soma anterior") para \(.agora)"] | join("\n")) + "\n\n"
        + "Confira no arquivo da fonte o sinal, a quantidade de registros e o formato do valor. Se a mudança for correção da própria fonte ou da leitura, "
        + "liste a fonte em `ETL_ACEITAR_SOMAS` por uma execução e apague a variável depois.\n\n" end)
      + "Esta issue fecha sozinha quando a publicação voltar a passar.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$bloqueio")
    abrir "$titulo_bloqueio" "$corpo"
    echo "alerta-coleta: publicação bloqueada; issue aberta"
  fi
elif [[ -n "$numeros_bloqueio" && ( -z "$publish_outcome" || "$publish_outcome" == "success" ) ]]; then
  pub=""
  [[ -f "$relatorio" ]] && pub=$(jq -r '.terminado_em // ""' "$relatorio")
  comentario="A publicação voltou a passar."
  [[ -n "$pub" ]] && comentario="A publicação voltou a passar em $pub."
  for numero in $numeros_bloqueio; do
    executar repetir gh issue close "$numero" --comment "$comentario"
    echo "alerta-coleta: publicação voltou; issue #$numero fechada"
  done
  numeros_bloqueio=""
fi

# Publicação parada (ADR-0138): última publicação mais antiga que o limite, sem bloqueio do ADR-0006.
titulo_parada="publicação parada"
numeros_parada=$(jq -r --arg t "$titulo_parada" '.[] | select(.title == $t) | .number' <<< "$abertas")
if [[ -f "$relatorio" ]]; then
  pub_parada=$(jq -r --argjson dias "$dias_publicacao" '
    if .terminado_em == null then false
    else (now - (.terminado_em | sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601)) > $dias * 86400 end' "$relatorio")
  if [[ "$pub_parada" == true && -z "$numeros_parada" && ! -f "$bloqueio" && -z "$numeros_bloqueio" ]]; then
    corpo=$(jq -r --argjson dias "$dias_publicacao" --arg outcome "$publish_outcome" --arg execucao "$execucao" '
      "O site está sem nova publicação há mais de \($dias) dias.\n\n"
      + "- Última publicação gravada: \(.terminado_em)\n"
      + (if $outcome == "" then "" else "- Resultado do passo `publish` nesta execução: `\($outcome)`\n" end) + "\n"
      + "Confira o log do workflow `dados` para ver o que impediu o `publish` ou o deploy.\n"
      + "Esta issue fecha sozinha quando uma nova publicação sair.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$relatorio")
    abrir "$titulo_parada" "$corpo"
    echo "alerta-coleta: publicação parada; issue aberta"
  elif [[ -n "$numeros_parada" && "$pub_parada" != true ]]; then
    pub=$(jq -r '.terminado_em' "$relatorio")
    for numero in $numeros_parada; do
      executar repetir gh issue close "$numero" --comment "Nova publicação gravada em $pub."
      echo "alerta-coleta: publicação voltou; issue #$numero fechada"
    done
  fi
fi

if [[ -f "$relatorio" && $(jq '(.quedas // []) | length' "$relatorio") -gt 0 ]]; then
  titulo="queda de perfis em exercício na publicação de $(jq -r '.terminado_em' "$relatorio")"
  if inedito "$titulo"; then
    corpo=$(jq -r --arg execucao "$execucao" '
      "Menos da metade dos perfis em exercício da publicação anterior:\n\n"
      + ([.quedas[] | "- `\(.cargo)` em \(.ente): de \(.antes) para \(.depois)"] | join("\n")) + "\n\n"
      + "No dia da posse, é o esperado até a casa publicar a lista da legislatura nova (ADR-0166). Em qualquer outro dia, confira a listagem da casa.\n"
      + "Esta issue não fecha sozinha.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$relatorio")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: queda de perfis em exercício; issue aberta"
  fi
fi

# Ano fechado com soma de despesas mais de 50% maior, ou soma negativa pequena (ADR-0160). A queda e a soma negativa a partir
# de R$ 100 mil bloqueiam a publicação.
somas="$pasta/somas.json"
if [[ -f "$somas" && $(jq '[.somas[] | select(.aviso != null)] | length' "$somas") -gt 0 ]]; then
  titulo="somas de despesas a conferir na publicação de $(jq -r '.gerado_em' "$somas")"
  if inedito "$titulo"; then
    corpo=$(jq -r --arg execucao "$execucao" '
      "Soma de ano fechado mais de 50% maior que na publicação anterior, ou soma negativa:\n\n"
      + ([.somas[] | select(.aviso != null) | "- `\(.fonte_id)`, \(.ano): \(.aviso), de \(.soma_antes // "sem soma anterior") para \(.soma), em \(.registros) registros"] | join("\n")) + "\n\n"
      + "O aumento é o esperado quando a coleta carrega um ano que faltava. Se não for o caso, confira se há registro repetido. "
      + "A soma negativa pequena é o esperado quando o ano abre com um estorno. Se não for o caso, confira o sinal na fonte.\n"
      + "Esta issue não fecha sozinha.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$somas")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: somas de despesas a conferir; issue aberta"
  fi
fi

# Frescor do dado (ADR-0117): um aviso por fonte e bloco, com o título e o texto da issue.
frescor="$pasta/frescor.json"
if [[ -f "$frescor" ]]; then
  parados=$(awk '!/^#/ && NF >= 3 { print $1 "\t" $2 "\t" $3 }' "$paradas" \
    | jq -Rn '[inputs | split("\t") | {fonte: .[0], bloco: .[1], data: .[2]}]')
  avisos=$(jq -c --argjson parados "$parados" --arg execucao "$execucao" '
    def dia: split("-") | "\(.[2])/\(.[1])/\(.[0])";
    .gerado_em as $gerado
    | [ .blocos[] as $b | $b.avisos[] as $aviso
        | select($aviso != "parado"
            or (any($parados[]; .fonte == $b.fonte_id and .bloco == $b.bloco and .data == $b.ultima_data) | not))
        | {fecha: ($aviso != "encolheu" and $aviso != "campo_esvaziou"),
           titulo: (if $aviso == "parado" then "dado parado: \($b.fonte_id) (\($b.bloco))"
             elif $aviso == "datas_impossiveis" then "datas impossíveis: \($b.fonte_id) (\($b.bloco))"
             elif $aviso == "nomes_sem_perfil" then "nomes sem perfil: \($b.fonte_id) (\($b.bloco))"
             elif $aviso == "campo_esvaziou" then "campo esvaziou: \($b.fonte_id) (\($b.bloco)) na publicação de \($gerado)"
             else "menos registros: \($b.fonte_id) (\($b.bloco)) na publicação de \($gerado)" end),
           corpo: ((if $aviso == "parado" then
               "O último registro de `\($b.fonte_id)` no bloco `\($b.bloco)` é de \($b.ultima_data | dia), há \($b.dias_sem_registro) dias. "
               + "Pela história da própria fonte, o limite é de \($b.limite_dias) dias.\n\n"
               + "Confira na fonte oficial se há registro mais novo. Se houver, o adaptador deixou de ler. "
               + "Se não houver, registre em `scripts/dado-parado-conhecido.txt`, com a data do último registro e o motivo.\n"
             elif $aviso == "datas_impossiveis" then
               "\($b.datas_impossiveis) de \($b.registros) registros de `\($b.fonte_id)` no bloco `\($b.bloco)` têm data depois da captura ou longe do mês de referência.\n\n"
               + "Confira se a fonte mudou o formato da data.\n"
             elif $aviso == "nomes_sem_perfil" then
               "De cada 100 nomes de `\($b.fonte_id)` no bloco `\($b.bloco)`, \($b.sem_perfil_recente) não têm perfil neste mês e nos dois anteriores. Nos doze meses antes desses, eram \($b.sem_perfil_antes).\n\n"
               + "Confira se a fonte mudou a forma de escrever o nome.\n"
             elif $aviso == "campo_esvaziou" then
               "Campos de `\($b.fonte_id)` no bloco `\($b.bloco)` que passaram a vir vazios em parte dos registros, entre duas publicações (ADR-0129):\n\n"
               + ([$b.campos_esvaziados[] | "- `\(.campo)`: preenchido em \(.preenchidos_antes) de \(.registros_antes) registros; agora, em \(.preenchidos) de \(.registros)"] | join("\n"))
               + "\n\nConfira se a fonte deixou de mandar o campo ou se a coleta guardou outra página no lugar da pedida.\n"
             else
               "O bloco `\($b.bloco)` de `\($b.fonte_id)` foi de \($b.registros_antes) para \($b.registros) registros entre duas publicações.\n\n"
               + "Confira a coleta e a leitura da fonte.\n" end)
             + (if $aviso == "encolheu" or $aviso == "campo_esvaziou" then "Esta issue não fecha sozinha.\n" else "Esta issue fecha sozinha quando o aviso sair (ADR-0117).\n" end)
             + (if $execucao == "" then "" else "\n" + $execucao + "\n" end))} ]' "$frescor")

  while IFS= read -r aviso; do
    titulo=$(jq -r '.titulo' <<< "$aviso")
    if [[ $(jq -r '.fecha' <<< "$aviso") == true ]]; then
      [[ $(jq --arg t "$titulo" 'any(.[]; .title == $t)' <<< "$abertas") != true ]] || continue
    else
      inedito "$titulo" || continue
    fi
    abrir "$titulo" "$(jq -r '.corpo' <<< "$aviso")"
    echo "alerta-coleta: $titulo; issue aberta"
  done < <(jq -c '.[]' <<< "$avisos")

  while IFS=$'\t' read -r numero titulo; do
    executar repetir gh issue close "$numero" --comment "Sem aviso na publicação de $(jq -r '.gerado_em' "$frescor"), fora da lista de conhecidos."
    echo "alerta-coleta: $titulo; issue #$numero fechada"
  done < <(jq -r --argjson avisos "$avisos" '.[]
    | select(.title | test("^(dado parado|datas impossíveis|nomes sem perfil): "))
    | .title as $t | select(any($avisos[]; .titulo == $t) | not) | "\(.number)\t\(.title)"' <<< "$abertas")
fi

# Conferência por amostra (ADR-0136): uma issue por tipo de registro com divergência. Não fecha sozinha: a amostra muda
# a cada execução, e a ausência de divergência na amostra seguinte não prova que o defeito sumiu.
conferencia="$pasta/conferencia.json"
if [[ -f "$conferencia" ]]; then
  while IFS= read -r tipo; do
    titulo="divergência com a fonte: $tipo"
    [[ $(jq --arg t "$titulo" 'any(.[]; .title == $t)' <<< "$abertas") != true ]] || continue
    corpo=$(jq -r --arg tipo "$tipo" --arg execucao "$execucao" '
      "Na conferência por amostra de \(.gerado_em), registros publicados de `\($tipo)` diferem do registro oficial pedido de novo pela URL de origem (ADR-0136).\n\n"
      + ([.amostras[] | select(.tipo == $tipo and .resultado == "diverge")
          | "- `\(.politico_id)`, registro `\(.id_registro)`, \(.url_origem):\n"
            + ([.divergencias[] | "  - `\(.campo)`: publicado \(.publicado // "vazio" | tojson); na fonte, \(.fonte // "vazio" | tojson)"] | join("\n"))]
         | join("\n"))
      + "\n\nConfira se a fonte mudou o registro depois da captura ou se a leitura do adaptador erra. Esta issue não fecha sozinha.\n"
      + (if $execucao == "" then "" else "\n" + $execucao + "\n" end)' "$conferencia")
    abrir "$titulo" "$corpo"
    echo "alerta-coleta: $titulo; issue aberta"
  done < <(jq -r '.resumo[] | select(.divergem > 0) | .tipo' "$conferencia")
fi
echo "alerta-coleta: $conferidos fonte(s) conferida(s)"
