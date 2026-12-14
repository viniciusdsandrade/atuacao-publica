# ADR-0133: Poda do cache de dados

- **Status**: Aceita
- **Data**: 2026-12-13

## Contexto

Cada execução do `dados` guarda um pacote novo do cache de dados brutos, com a chave da execução (ADR-0061).
Nenhum passo apagava os antigos.

Em 2026-12-13, o repositório tinha 12 caches, com 11,46 GB:

- nove pacotes `dados-cifrado-*`, de cerca de 1,2 GB cada, de 2026-12-08 a 2026-12-13;
- três caches pequenos do Maven e do npm, com 86 MB.

O limite do GitHub é de 10 GB por repositório.
Acima dele, o GitHub apaga caches pela ordem do último acesso, fora do controle do projeto.
A restauração usa só o pacote mais novo. Os anteriores são a reserva quando ele vem com defeito (ADR-0069 e ADR-0124).
A ampliação do histórico (ADR-0009) aumenta o pacote, e a folga some.

## Decisão

1. Um job `poda-cache` roda depois da coleta que terminou com sucesso.
2. Ele mantém os 4 pacotes cifrados mais novos e apaga os demais. O mesmo vale para o pacote aberto, o da falta da chave.
3. Só esse job tem permissão de escrita nos caches (`actions: write`). A coleta segue sem ela.
4. Coleta com falha não poda. Os pacotes ficam como estão para a conferência.

## Consequências

- O cache fica em cerca de 4,8 GB, com espaço para o pacote crescer.
- A reserva cobre os três dias anteriores, com uma execução por dia.
- Com execuções disparadas à mão no mesmo dia, a reserva cobre menos dias.

## Limitações

- O pacote ruim que passa na conferência do ADR-0069 conta como um dos quatro.
- Os caches do Maven e do npm ficam com a regra do GitHub.

## Alternativas consideradas

- **Deixar a regra do GitHub**: descartada. A ordem do último acesso não sabe qual pacote é a reserva.
- **Manter só o mais novo**: descartada. O ADR-0124 já precisou de pacote anterior para reparar o cache.
