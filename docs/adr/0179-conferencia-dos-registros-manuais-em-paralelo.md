# ADR-0179: Conferência dos registros manuais em paralelo

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0091

## Contexto

A coleta `contrib` confere se os links dos registros manuais ainda respondem. São 88 links em 17 portais, um depois do outro, com 7 minutos de orçamento.

Em 9 das 16 conferências de 2026-12-17 a 2026-12-23, o tempo acabou com 1 a 25 links por conferir. A fonte saía com status `falha`.

- O portal que não completa a conexão gasta 30 segundos por link, até sair da conferência no segundo (ADR-0091). Em 2026-12-23, foram de 9 a 12 esperas dessas: de 4 a 6 minutos.
- Metade dos links são cópias no Internet Archive, que leva de 2 a 6 segundos por consulta.
- Só 38 dos 88 endereços são distintos: titular e vice citam a mesma página. Cada repetido era pedido de novo. O Internet Archive recebia 44 pedidos para 19 páginas.

## Decisão

1. **Os portais são conferidos ao mesmo tempo, com uma consulta por vez em cada um.** O passo usa oito vagas (`ETL_CONCORRENCIA`). O portal parado não segura os outros.
2. **Cada endereço é pedido uma vez.** O resultado vale para todos os registros que o citam. A contagem continua por link.
3. **O HTTP 405 em pedido `HEAD` não ganha nova tentativa.** É a resposta de quem não aceita o método, e o pedido segue com `GET`. No `GET`, o 405 intermitente do Portal da Transparência continua com nova tentativa.
4. As outras regras do ADR-0091 não mudam: link quebrado é 404 ou 410, e a conferência falha quando sobra link por conferir.

## Consequências

- A conferência faz menos da metade dos pedidos e dura o que durar o portal mais lento.
- Um portal que recusa a rede do runner continua como aviso, sem derrubar a fonte.

## Verificação

- Teste com dois portais em que o primeiro só responde depois do segundo: passa agora e reprova o código anterior. O mesmo teste conta os pedidos por endereço.
- Conferência real da rede do mantenedor: 87 de 88 links responderam, em 67 segundos. O que não respondeu é do STF, que devolve HTTP 403.
- Suíte do ETL: 800 testes, sem falha.
- A execução no runner está no `docs/ROADMAP.md`.

## Limitações

- Com o Internet Archive lento, os 19 pedidos dele em fila ainda podem passar dos 7 minutos. Seriam mais de 22 segundos por página.
