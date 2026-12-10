# ADR-0121: Ordem, ritmo e orçamento da tramitação da ALMT

- **Status**: Aceita
- **Data**: 2026-12-06

## Contexto

O último andamento das proposições da ALMT vem da tramitação de cada uma, numa página por proposição (ADR-0088). Cada página renova uma vez por semana, no seu dia de rodízio. A coleta lia as páginas da proposição mais nova para a mais velha, até o fim do orçamento do passo, de 15 min.

- A carga inicial terminou: em 2026-12-04, o cache tinha 12.675 tramitações, de proposições de 2023 a 2026.
- A renovação semanal pede, em média, 1.811 páginas por dia.
- Com a ordem fixa, o orçamento acaba sempre antes das mesmas proposições, as mais velhas. A cópia delas envelhece sem limite. Em 2026-12-04, 1.826 tramitações estavam sem atualização, a mais antiga de 2026-11-27.
- O alerta de coleta parcial abre issue quando a cópia mais antiga sem atualização passa de 10 dias (ADR-0107).

O que a coleta baixou nas quatro execuções de 2026-12-03 e 2026-12-04 que passaram pela ALMT:

- Em 2026-12-03, 1.871 páginas numa execução, a 2,1 por segundo, e 1.484 na outra, a 2,0 por segundo depois dos 5 min iniciais. O portal respondeu HTTP 429 a 12 tentativas na primeira, e a nenhuma na segunda.
- Em 2026-12-04, na execução agendada, 250 páginas nos primeiros 12 min, com quatro tempos esgotados. Nos 155 s seguintes, 333 páginas, a 2,1 por segundo, e 429 a 17 tentativas.
- Na execução da tarde de 2026-12-04, o portal respondeu 429 a 34 tentativas. Três páginas falharam nas cinco tentativas, e a coleta parou o grupo em 3 min, com 139 páginas.
- O portal não informa o limite. Pelas medidas, ele fica perto de 2 pedidos por segundo. O cliente espaçava os pedidos ao mesmo host em 250 ms, até 4 por segundo.

Nas execuções agendadas de 2026-12-05 e 2026-12-06, ainda com o código anterior, o portal respondeu sem 429 e sem falha:

- Em 2026-12-05, 2.669 páginas em 13 min, a 3,4 por segundo. Em 2026-12-06, 2.410 em 14 min, a 2,9 por segundo.
- As duas coletas terminaram antes do orçamento, e a fila zerou. No cursor publicado em 2026-12-06, a cópia mais antiga da tramitação é de 2026-11-29.
- O limite do portal muda com o dia. O de 2026-12-03 e 2026-12-04 é o mais baixo medido.

## Decisão

1. A coleta lê primeiro as tramitações sem cópia, da proposição mais nova para a mais velha. Depois, as que estão em cache, da cópia mais antiga para a mais nova.
2. A regra da semana não muda: a página só renova no seu dia de rodízio ou com mais de uma semana.
3. Os pedidos ao portal da ALMT saem a pelo menos 600 ms um do outro: até 1,7 por segundo, abaixo do ritmo dos 429.
4. O passo da ALMT no CI passa de 15 para 25 min de orçamento, e de 20 para 30 min de limite. No novo ritmo, ele baixa até 2.500 páginas.

## Consequências

Simulação com as datas de captura do cursor publicado em 2026-12-04 e a regra de `Coleta.vencida`, com uma execução por dia, de 2026-12-05 a 2026-12-20. Com 25 min, as páginas por dia somam as do início, como medido em cada data, e as do resto do passo a 1,7 por segundo.

| Cenário | Páginas por dia | Cópia mais antiga | Alerta |
|---|---|---|---|
| Ordem fixa, 15 min | 1.484 | cresce sem limite: 23 dias em 2026-12-20 | 2026-12-08 |
| Ordem fixa, 25 min, início como em 2026-12-04 | 1.550 | cresce sem limite: 22 dias em 2026-12-20 | 2026-12-08 |
| Ordem nova, 15 min | 1.484 | fica em 8 dias | nenhum |
| Ordem nova, 25 min, início como em 2026-12-04 | 1.550 | fica em 8 dias | nenhum |
| Ordem nova, 25 min, início como em 2026-12-03 | 2.270 | 7 dias; a fila zera em 2026-12-09 | nenhum |
| Ordem nova, só 1.000 páginas por dia | 1.000 | fica em 12 dias | 2026-12-11 |

- Quando o orçamento não basta, é a ordem que segura a idade da cópia. Com a ordem nova, a cópia envelhece por igual. O alerta só abre issue quando a coleta baixa menos de cerca de 1.270 páginas por dia, ou 12.675 em 10 dias.
- Com o portal rápido, a tramitação volta a renovar uma vez por semana.
- Com o portal rápido, o passo leva mais tempo que com 250 ms. As 2.410 páginas de 2026-12-06 levariam cerca de 24 min, e não 14.
- O ritmo de 600 ms vale para todos os pedidos da ALMT, também os da lista e dos perfis. Eles são poucos perto da tramitação.
- A tramitação de proposição nova continua à frente, como antes.

## Limitações

- A capacidade depende do portal. Com resposta lenta ou com 429, a fila não zera. Abaixo de cerca de 1.270 páginas por dia, o alerta abre issue.
- Não validado: o limite exato do portal, que muda com o dia. Os 600 ms vêm das medidas de 2026-12-03 e 2026-12-04, as mais baixas.
- Não validado: se a resposta 429 traz `Retry-After`. O cliente já respeita esse cabeçalho, até 60 s.
- Ler a data de captura das 12.675 cópias custa alguns segundos a cada execução.

## Alternativas consideradas

- **Renovar menos vezes a tramitação dos anos fechados**: descartada. A proposição de ano fechado segue tramitando. E o alerta mede a idade da cópia (ADR-0107): com renovação mensal, uma falha numa cópia de um mês abriria issue na hora.
- **Parar de renovar a tramitação encerrada, como lei, resolução e arquivo**: descartada. O texto do andamento é livre, e a proposição arquivada pode voltar.
- **Só aumentar o orçamento, com a ordem fixa**: descartada. Com o início lento de 2026-12-04, o alerta abre do mesmo jeito, em 2026-12-08.
- **Manter os 250 ms**: descartada. Acima de 2 pedidos por segundo, o portal responde 429. Cada nova tentativa espera de 1 a 8 s, e três páginas com cinco 429 param o grupo.
- **Espaçar os pedidos em 1 s**: descartada. Em 25 min, o passo baixaria no máximo 1.500 páginas, abaixo da média de 1.811 por dia.

## Atualização em 2026-12-10

- A leitura das execuções de 2026-12-05 e 2026-12-06 estava errada. O portal não ficou rápido: respondeu com a página de um desafio do Cloudflare no lugar da tramitação, e a coleta guardou essa página (ADR-0124).
- No cursor publicado em 2026-12-10, restam 2.120 cópias de tramitação de 2026-12-05 e 1.718 de 2026-12-06. Todas são a página do desafio. O limite do portal não foi medido nesses dias, e nada mostra que ele muda com o dia.
- A fila não zerou. As cópias de antes de 2026-12-05 deram lugar à página do desafio.
- A primeira execução com a ordem, o ritmo e o orçamento novos, em 2026-12-07, baixou 2.265 arquivos em 23 min, sem falha. As 1.710 cópias de tramitação que restam dela são a página do desafio: ela não valida a decisão.
- A ordem, o ritmo e o orçamento seguem no código. As medidas de 2026-12-03 e 2026-12-04 valem.
