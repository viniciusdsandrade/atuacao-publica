# ADR-0122: Relatório de votação da ALESP em outra pasta

- **Status**: Aceita
- **Data**: 2026-12-06

## Contexto

A fonte `alesp-plenario-votacoes` lê o relatório do painel de cada votação nominal do plenário, em PDF (ADR-0102). O endereço do relatório vem da lista do ano na API, no campo `urlArquivoPrincipal`. A coleta só pedia o relatório da pasta `https://www.al.sp.gov.br/repositorio/ementario/votacoes/`. Os outros endereços ficavam de fora, sem aviso.

Conferido em 2026-12-06:

- Os 164 relatórios de 2022 a 2026-07-21 estão nessa pasta.
- A votação de 2026-12-01, a 13ª do ano, aponta para `https://www.al.sp.gov.br/legis/docs/2026/12/2/310000026569.pdf`.
- O arquivo é do mesmo gerador, o FortesReport, em PDF 1.2. O leitor lê as 94 linhas, e a contagem bate com os totais impressos. O pé do relatório não traz resultado.
- A coleta pulou o relatório. No site, o voto mais novo segue de 2026-07-21. O alerta de dado parado (ADR-0117) abriria issue na publicação de 2026-12-08: 140 dias sem registro, para um limite de 139.

## Decisão

1. A coleta e a normalização aceitam o relatório de qualquer pasta do host `https://www.al.sp.gov.br/`.
2. O arquivo no cache segue com o nome do último trecho do endereço, como antes.

## Consequências

- A execução seguinte baixa o relatório de 2026-12-01 e publica os votos.
- Uma nova mudança de pasta no mesmo host não tira mais votação do site.
- O endereço de outro host segue de fora. O relatório de outro gerador fica como não lido, como antes (ADR-0102).

## Limitações

- Não validado: se a pasta nova vale para as próximas votações. Só uma votação está nela.
- Dois relatórios com o mesmo nome, em pastas diferentes, dividiriam o arquivo no cache. Nas duas pastas de hoje, o nome é um identificador: um UUID na antiga e um número de documento na nova.

## Alternativas consideradas

- **Aceitar só as duas pastas conhecidas**: descartada. A próxima mudança de pasta tiraria a votação do site sem aviso. Nesta fonte, o alerta de dado parado só avisa depois de cerca de quatro meses.
- **Aceitar qualquer endereço da lista**: descartada. O host fixo evita pedir arquivo fora da ALESP.
