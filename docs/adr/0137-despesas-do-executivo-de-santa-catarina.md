# ADR-0137: Despesas do Executivo de Santa Catarina

- **Status**: Aceita
- **Data**: 2026-12-14

## Contexto

Dos governadores no site, só os do RS (ADR-0082), da BA (ADR-0083) e de GO têm o bloco de despesas do Executivo.
Um levantamento de 2026-12-13 achou em Santa Catarina a despesa do Estado em arquivos abertos, um ZIP por mês, sem chave nem desafio, com URL previsível desde 2011.
Cada linha é uma combinação de classificações do mês (órgão, unidade, ação, fonte, elemento e credor), com o valor pago.

## Decisão

1. O adaptador `executivosc` ganha a fonte T0 `sc-despesa-dados-abertos`: os arquivos mensais de despesa, de 2022 em diante.
2. A coleta soma cada arquivo assim que baixa (`obterDerivado`) e guarda só a soma: o valor pago orçamentário do Executivo por mês e código de órgão, com a contagem de linhas com pagamento. O credor nunca é lido.
3. O CSV é lido com aspas: quase toda linha tem texto entre aspas com ponto e vírgula dentro.
4. O mês corrente fica de fora: o arquivo sai no começo do mês seguinte. Os três meses anteriores renovam toda semana. Os outros vêm do cache.
5. O nome do órgão: vale o nome inteiro do próprio mês. Os arquivos de 2023 em diante cortam o histórico do nome em 150 caracteres. Quando o trecho do ano some no corte, vale o nome inteiro do mês mais próximo. Sem nenhum, o órgão sai como "Órgão" e o código.
6. A contagem é de linhas da fonte com valor pago, não de pagamentos, como na BA (ADR-0083).

## Consequências

- Carlos Moisés e Jorginho Mello ganham a despesa do Executivo: 59 meses, de 2022-01 a 2026-11, entre R$ 34,7 bilhões (2023) e R$ 45,1 bilhões (2025) por ano.
- Primeira carga de cerca de 420 MB, 7 MB por mês. Depois, quatro arquivos por semana.

## Verificação

- Em outubro de 2026, a soma do ETL (R$ 3,947 bilhões em 20 órgãos) é igual à de um leitor de CSV independente, com aspas.
- Testes com fixture sintética: só o Executivo; linha só com empenho fica de fora; valor ilegível conta como descartado; texto com ponto e vírgula entre aspas não desloca as colunas; nome do órgão pelo mês mais próximo com nome inteiro.

## Limitações

- A despesa é a do Executivo inteiro, por órgão, como no RS e na BA.
- O nome atual dos órgãos 16000, 26000 e 54000 não aparece inteiro de 2023 em diante. O nome que sai é o de 2022, o mais recente inteiro.
- Não validado: se o servidor de arquivos responde ao runner do GitHub, fora do país.

## Alternativas consideradas

- **Diárias do gabinete do governador**: RS, BA, MG, PE, SC e ES publicam diárias por unidade gestora. Ficam para um ADR próprio: falta decidir como separar o gasto do gabinete do gasto do governador.
- **Ler o arquivo por `split`**: descartada. As aspas deslocam as colunas de valor, e a soma sai errada sem erro aparente. Foi o primeiro ensaio.
