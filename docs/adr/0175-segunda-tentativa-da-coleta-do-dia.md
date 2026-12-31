# ADR-0175: Segunda tentativa da coleta do dia

- **Status**: Aceita
- **Data**: 2026-12-23
- **Amplia**: ADR-0161 e ADR-0173

## Contexto

Em parte dos dias, o runner do GitHub não alcança um grupo de portais oficiais. A conexão nem se completa.
Das dez execuções diárias de 2026-12-14 a 2026-12-23, isso aconteceu em seis. Ficaram sem conexão de sete a dez fontes por vez, entre elas o Senado, a Câmara, o Executivo federal e assembleias que usam o SAPL.

- As seis falhas foram na execução diária, por volta das 06:30 UTC.
- No mesmo período, as três coletas completas em outro horário alcançaram o Senado e as assembleias. Em duas delas, a Câmara falhou.
- Em 2026-12-23, a Câmara falhou às 06:31 UTC e respondeu às 14:43 UTC, em outro runner, com 1.951 arquivos.

São poucos casos. Eles não provam que o horário é a causa, mas mostram que outra execução, horas depois, costuma conectar.

A reserva da coleta local cobre cinco fontes (ADR-0161) e depende da máquina do mantenedor. A Câmara e o Executivo federal não estão nela.

## Decisão

1. **Um workflow à parte, `segunda-coleta`, roda às 14:23 UTC.** Ele lê no site no ar o cursor de cada fonte com falha ou coleta parcial.
2. **A marca é a mensagem que o ETL grava ao desistir de um host**: "sem resposta: 3 conexões seguidas não completaram". Portal que responde com erro (403, 500) não conta, nem certificado recusado.
3. **Havendo fonte com a marca, ele pede ao `dados` uma coleta só dela e das outras.** Entra também a fonte com algum arquivo que esgotou o tempo de conexão. Sozinha, essa não dispara nada: a ALMT tem três páginas assim todo dia.
4. **A fonte que só vem da coleta local fica fora** (ADR-0034). A lista é lida de `scripts/semente-enviar.sh`.
5. **Ele espera a fila do `dados` esvaziar**, até 60 minutos, e só então lê o site. O grupo guarda uma execução pendente só, e um pedido novo tiraria da fila a que espera. A publicação pedida pela coleta local atrasada (ADR-0173) também muda o que falta.
6. **O `dados` ganha a entrada `fontes`**, uma lista separada por espaço. Cada passo de coleta confere se a fonte dele está na lista. O limite de tempo e as opções de cada fonte seguem num lugar só.
7. **É uma tentativa por dia.** Se ela também falhar, o site fica com a última coleta válida, como antes.

## Consequências

- Nos dias bons, o workflow termina em segundos, sem coletar nem publicar.
- Nos dias ruins, o site é publicado duas vezes. A segunda coleta passa pelo mesmo portão do CI, pela mesma trava e pela mesma conferência.
- O workflow tem permissão para disparar outros (`actions: write`). Ele não recebe segredo do repositório.
- `ETL_AGENDADO = false` desliga também a segunda tentativa.
- A entrada `fontes` serve para o mantenedor coletar à mão mais de uma fonte.

## Verificação

- Registro das execuções de 2026-12-13 a 2026-12-23: a marca não aparece em nenhuma fonte nos quatro dias bons (13, 15, 16 e 19).
- `scripts/segunda-coleta.sh` com um `gh` simulado: dia ruim, dia bom, fonte só da coleta local, certificado recusado, fila que esvazia, fila presa, API fora do ar, cursor ausente e nome de fonte malformado.
- actionlint e zizmor sem achado.
- A execução real no GitHub está no `docs/ROADMAP.md`.

## Limitações

- A segunda tentativa também pode ficar sem conexão (veja a atualização abaixo).
- O agendamento do GitHub pode atrasar.

## Atualização em 2026-12-23: o horário não explica a falha

A coleta completa das 16:45 UTC ficou sem conexão com 13 portais, entre eles o Senado e a Câmara. Meia hora antes, outra execução alcançou o Executivo federal, o TCE-SP e a ALEAL, que falharam nesta.

O registro de cada execução diz a nuvem e a região da máquina. Entre 2026-12-15 e 2026-12-23, doze execuções consultaram o Senado:

| Nuvem | Execuções | Alcançaram o Senado |
|---|---|---|
| Azure | 8 | 5 |
| AWS | 4 | 1 |

- A mesma região aparece com e sem a falha: `westus` e `westcentralus`, no Azure, e `us-west-2`, na AWS.
- Das três execuções fora do horário diário, duas alcançaram o Senado.
- São poucos casos para dizer que uma nuvem falha mais que a outra.

A hipótese que resta é a máquina de cada execução, ou o IP dela. Ela não foi provada: o registro não traz o IP.

O que segue valendo: outra execução sai de outra máquina e pode conectar. O que muda: o horário das 14:23 UTC não garante nada, e uma tentativa só pode não bastar.

## Atualização em 2026-12-23: a causa é a máquina (ADR-0178)

Medidas 16 máquinas no mesmo minuto: 11 alcançaram os portais, e 5 não. Na mesma região houve máquina boa e máquina ruim. Falta provar que o motivo é o IP.
A coleta passou a testar a conexão antes de começar e a trocar de máquina, até três vezes. A segunda tentativa usa o mesmo `dados` e ganha a mesma troca.
O TSE passa a ser exceção ao item 2 da decisão: o HTTP 403 dele também depende da máquina, e a segunda tentativa o pede de novo.

## Alternativas consideradas

- Repetir na mesma execução: descartado no ADR-0161. A falha dura a execução inteira.
- Coletar tudo de novo à tarde: descartado. Repetiria mais de uma hora de chamadas às fontes que já responderam.
- Um segundo horário dentro do próprio `dados`: descartado. Nos dias bons, a execução vazia passaria pelos cinco jobs e precisaria de exceção no alerta do site.
- Túnel por uma máquina no Brasil (ADR-0029): segue possível. Tem custo e depende do mantenedor.

## Atualização em 2026-12-31: a lista vazia da ALEP

A ALEP passa a ser exceção ao item 2 da decisão, como o TSE.

- De 2026-12-20 a 2026-12-31, a coleta diária pediu seis vezes a lista de proposições de 2026, por volta das 07:00 UTC. Em cinco, a API respondeu 200 com a lista sem dado, e a cópia anterior ficou (ADR-0131). Nenhuma tentativa falhou.
- Em 2026-12-31, a mesma consulta trouxe 4.136 proposições às 17:58 UTC, de outra rede. A coleta pedida à mão recebeu a lista às 18:10 UTC, num runner do GitHub.
- A segunda tentativa passa a pedir a ALEP quando o cursor traz "a resposta veio sem dado, e a cópia anterior tem".
- Só a ALEP. Em outra casa, a mesma mensagem pode ser de quem saiu do cargo, e repetir não muda nada (ADR-0114).

Verificação: `scripts/segunda-coleta.sh` com um `gh` de teste e um site servido na própria máquina.

- Com os arquivos do site de 2026-12-31, antes da coleta da tarde: pedia `alesc almt` e passa a pedir `alep alesc almt`.
- Com a mesma mensagem em outra casa: não pede nada.
- Com erro 500 na ALEP: não pede nada.

Não validado: se a segunda tentativa traz a lista no dia em que a primeira veio vazia. Não foi provado se o que decide é a hora ou a máquina.

Observado na mesma data: de 2026-12-26 a 2026-12-31, a segunda tentativa pediu coleta nos seis dias. Depois da correção da ALESC (atualização do ADR-0092), a ALMT segue com a marca, e a coleta é pedida só por ela. Os grupos dela estão sem atualização desde 2026-11-27 e 2026-12-02 (issue #33): para a ALMT, repetir não tem resolvido.
