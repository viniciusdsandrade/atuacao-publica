# ADR-0141: Seguir o paginador da fonte nos decretos da Bahia

- **Status**: Aceita
- **Data**: 2026-12-21
- **Altera**: ADR-0090

## Contexto

O Legisla Bahia lista os decretos de cada mês em páginas de 20 itens (`ba-legisla`).
O adaptador lia a página seguinte só quando reconhecia 20 títulos na atual.
O título é digitado à mão na fonte: há "DE" em falta, "DE0", espaço inquebrável, caractere invisível, ponto ou letras depois do ano e "FEVREIRO". A lista traz também decreto financeiro, coletânea de decretos simples, portaria e lei.
Um só título não reconhecido numa página cheia encerrava o mês, e as páginas seguintes nunca eram pedidas.

Em 2026-12-21, o site tinha 3.057 decretos. Em 24 dos 60 meses faltavam páginas, cerca de 60 no total.
Prova direta: as páginas de 2024-07, 2025-07 e 2026-02 que faltavam existem na fonte, e nenhum dos 37 decretos delas estava no ar.

Havia um segundo defeito. O decreto 24.578, de 11/06/2026, não aparecia: o índice de janeiro de 2025 traz um 24.578 com a data de 02/01/1975, que ocupava o identificador antes de ser descartado pela data.

## Decisão

1. A última página de cada mês vem do paginador da própria fonte (`page=` no maior endereço), e não da contagem de títulos reconhecidos.
2. Página que falha não encerra o mês: a coleta segue até a última, e o `normalize` lê as que existem.
3. O título aceita as grafias observadas na fonte. Decreto financeiro, coletânea, portaria e lei seguem fora, por terem outra numeração.
4. A data é a do título. Só quando o mês do título é ilegível vale o da consulta, que é o índice da fonte, e apenas se o ano for o mesmo.
5. O decreto com data fora da cobertura sai antes de ocupar o identificador.

## Consequências

- Os decretos da Bahia passam de 3.057 para 4.012.
- A primeira coleta baixa cerca de 60 páginas a mais, uma vez. As dos meses fechados ficam no cache.

## Verificação

- Testes em `ExecutivoBaTest`: grafias aceitas e recusadas, paginador, página ausente no meio do mês e a colisão do 24.578.
- Ensaio local em pasta isolada, em 2026-12-21, sobre o cache da coleta local: 61 páginas novas em 8 minutos e coleta completa na segunda rodada. Nenhum dos 60 meses tem página faltando.
- 4.012 decretos, sem número repetido. Entre o 21.010 e o 25.030, só 10 números não aparecem.
- Nenhum decreto do site sai e nenhuma data muda. O 23.620, cadastrado duas vezes na fonte com a mesma data e a mesma ementa, passa a apontar para o outro cadastro.

## Limitações

- Seis decretos estão cadastrados duas vezes na fonte, com número, data e ementa iguais. Entra um.
- Em 14 decretos, a data do título cai num mês diferente do índice da fonte. O erro está ora no título, ora no índice, e o site publica a data do título, sem corrigir.
- A fonte responde 404 e 500 de forma intermitente. A página que falha fica para a execução seguinte (ADR-0090).
