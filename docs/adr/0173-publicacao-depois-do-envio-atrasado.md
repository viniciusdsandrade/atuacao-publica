# ADR-0173: Publicação sem coleta depois do envio atrasado da coleta local

- **Status**: Aceita
- **Data**: 2026-12-23
- **Amplia**: ADR-0034 e ADR-0161

## Contexto

A coleta local traz as casas que recusam conexão de fora do país (ADR-0034) e a reserva do Senado e de quatro assembleias (ADR-0161).
O envio só entra no site quando o workflow `dados` roda depois dele.

Em 2026-12-23, a máquina do mantenedor estava desligada no horário. A execução diária começou às 06:26 UTC, com o Senado e as quatro assembleias sem conexão, e a reserva não tinha cópia mais nova.
O envio terminou às 14:16 UTC. Sem outra execução no dia, ele só entraria no site na manhã seguinte.
O dia da posse dos senadores, 2027-02-01, pode cair num dia desses.

## Decisão

1. **O workflow `dados` ganha a opção `nenhuma`.** Ela restaura o cache e a semente, normaliza, publica e monta o site, sem passo de coleta. O portão do CI, a trava e a conferência do site valem do mesmo jeito.
2. **Depois de cada envio, a máquina decide se pede essa publicação**, com `scripts/semente-publicar.sh`. Ele lê o horário da execução diária no próprio workflow.
3. **Não há pedido em três casos:**
   - a execução diária começa em até seis horas, e ela leva o envio;
   - o agendamento do CI está desligado (`ETL_AGENDADO`);
   - já há execução do `dados` na fila. Ela ainda vai restaurar a semente, e um pedido novo tiraria da fila a que espera.
4. **A falha do pedido não desfaz o envio.** Ele já está registrado e entra na execução diária seguinte.

## Consequências

- A coleta local atrasada chega ao site no mesmo dia, cerca de meia hora depois do envio.
- Há no máximo um envio por dia, e por isso no máximo um pedido.
- Nada muda no dia em que a máquina está ligada no horário.
- Com a máquina desligada o dia inteiro, nada muda: a reserva fica como estava.
- A opção `nenhuma` também serve para publicar à mão uma mudança de código. Antes, usava-se `contrib`, que gasta até 7 minutos conferindo endereços.

## Verificação

- `scripts/semente-publicar.sh`, com um `gh` simulado: 12 cenários, entre eles o limite de seis horas, o minuto da execução diária, execução na fila, em curso, agendamento desligado, simulação, lista fora do ar e pedido recusado.
- `scripts/semente-agendada.sh` inteiro, em pasta à parte e com compilação e envio simulados: nos quatro casos, a trava foi solta e a saída foi 0. Com o pedido recusado, o registro do envio ficou.
- Consulta real ao repositório, em simulação.
- Não validado: pedido feito pelo agendador num dia de atraso.

## Alternativas consideradas

- Mudar o horário da execução diária: descartado aqui. Não resolve o dia em que a máquina liga mais tarde.
- Segunda execução diária fixa, à tarde: descartado aqui. Rodaria também nos dias sem atraso.
- Coletar tudo de novo no pedido: descartado. Repetiria mais de uma hora de chamadas às fontes no mesmo dia.
