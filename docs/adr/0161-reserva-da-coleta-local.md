# ADR-0161: Reserva da coleta local para fontes que respondem ao runner em alguns dias

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0034

## Contexto

O Senado, a ALERO, a ALEAC, a ALEAM e a ALEPI respondem ao runner do GitHub em alguns dias e em outros não.
Das 16 coletas completas de 2026-12-10 a 2026-12-22, as cinco não completaram a conexão em cinco. Falharam sempre juntas, e sempre na execução inteira.
O que muda de uma execução para outra é a rede do runner. Da rede do mantenedor, elas respondem.

Na falha, o site mostra a coleta anterior. Em dois dias seguidos de dezembro foi assim.
O dia da posse dos senadores, 2027-02-01, pode cair num dia desses.

Pôr as cinco na semente do ADR-0034 resolveria, mas o CI deixaria de coletar. Com a máquina do mantenedor desligada, elas parariam.

## Decisão

1. **A coleta local traz também as cinco fontes**, depois das que dependem dela. A falha de uma não segura o envio.
2. **Elas vão no mesmo pacote cifrado, na pasta `reserva/`.**
3. **O CI junta a reserva ao cache antes da coleta**, com `scripts/reserva-mesclar.sh`. Cada arquivo entra só se foi capturado depois do que o CI tem, ou se o CI não o tem.
4. **O CI segue coletando as cinco.** Com a fonte no ar, ele renova o que precisa. Com a fonte fora, o cache já tem a cópia da rede do mantenedor.
5. **O cursor também é o da coleta mais nova.** O relatório mostra a data certa, e o alerta de fonte parada conta a partir dela.

## Consequências

- Uma falha do runner deixa de atrasar essas fontes, se a coleta local do dia rodou.
- Com a máquina desligada, nada piora: fica como antes. O envio que chega depois da execução diária pede uma publicação própria (ADR-0173).
- O pacote cresce cerca de 10%, e a coleta local leva alguns minutos a mais.

## Verificação

- Ensaio do envio e da restauração em pasta à parte, com `gh` falso e dado de teste: o arquivo mais novo do CI ficou, o mais velho foi trocado, o que faltava entrou, o histórico de deputados se juntou e a variável `SEMENTE` não ganhou nenhuma das cinco.
- Com o cache real do Senado, 2.097 arquivos entram em 21 s na primeira vez. Na segunda, nenhum, em menos de 1 s.
- Em 2026-12-23, a execução 51358712743 levou ao site a cópia das cinco fontes, que tinham ficado sem conexão na execução diária.
- Não validado: coleta diária com a fonte fora do ar e a reserva do dia já enviada.

## Alternativas consideradas

- Trocar de runner quando a fonte não responde: descartado. A coleta e o cache teriam de passar de um job para outro, e o runner novo pode cair na mesma rede.
- Coletar só quando o CI falhar: descartado. A máquina do mantenedor teria de acompanhar o CI.
- Tentar de novo mais tarde na mesma execução: descartado. A falha dura a execução inteira.
