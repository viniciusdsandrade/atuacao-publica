# ADR-0157: Sinal do valor e renovação dos arquivos da cota da Câmara

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0068

## Contexto

A Câmara refez os arquivos anuais da cota parlamentar, de 2019 a 2026. O valor líquido trocou de sinal entre o arquivo capturado em 2026-12-14 e o de 2026-12-21:

| Despesa | Em 2026-12-14 | Em 2026-12-21 |
|---|---|---|
| Gasto comum: combustível, escritório, divulgação e outros | positivo | negativo |
| Auxílio-moradia e passagem de missão oficial | negativo | positivo |
| Passagem emitida pela Câmara (subcotas 998 e 999) | positivo, e negativo na devolução | igual |

A API de dados abertos traz a mesma inversão. O ADR-0068 já a tinha visto na API, para a 56ª legislatura.

O ETL somava o valor com o sinal da fonte. Daí vieram dois erros no site:

- a publicação de 2026-12-22, no ar desde as 03:19 UTC, mostrou negativa a soma de 2026 dos deputados federais;
- o auxílio-moradia entrava subtraindo desde a primeira versão.

A conferência com o portal da Câmara mostrou um terceiro. O ETL descartava, como duplicata, o registro igual a outro em onze campos. Eram 95 registros em oito anos. O portal conta todos: em 67 pares de deputado e ano com registro repetido, a soma do arquivo inteiro é igual ao total do portal, até o centavo.

O quarto é de renovação. O arquivo de ano fechado era baixado uma vez só. O de 2025, baixado em 2026-10-30, veio com parte das passagens. Em 14 deputados sorteados, o site tinha 1.217 passagens emitidas pela Câmara naquele ano, e a fonte tem 2.039.

## Decisão

1. **O gasto entra pelo valor absoluto do valor líquido.** A exceção são as passagens que a Câmara emite, nas subcotas 998 e 999. Nelas, o valor negativo é o bilhete devolvido, e entra com o sinal da fonte.
2. **A regra não olha a data nem o formato do arquivo.** Vale para os dois sinais, também se a Câmara voltar atrás.
3. **A referência é o portal da Câmara.** A página do deputado mostra o total da cota no ano, com o auxílio-moradia somado.
4. **Todo registro do arquivo conta.** A regra de duplicata da cota sai.
5. **O arquivo de ano fechado renova uma vez por semana.** O do ano corrente segue diário.
6. **O arquivo que encolheu é recusado.** Com menos de 99% dos registros da cópia anterior, ele veio incompleto: vale a cópia, e a fonte fica parcial.

### Alternativas descartadas

- Inverter o sinal do arquivo inteiro quando a maioria dos gastos vem negativa. O auxílio-moradia continuaria errado.
- Usar o valor do documento menos a glosa. Não é o valor líquido quando há restituição ou limite da subcota.

## Consequências

- 4.454 registros de auxílio-moradia, de 2019 a 2026, passam a somar.
- 17 registros comuns têm o sinal contrário ao dos outros. O portal soma como gasto os dez conferidos, de 2020 a 2026.
- 95 registros voltam ao perfil. A maior parte é de passagens devolvidas, e a soma deles é de menos R$ 51,8 mil.
- O endereço de cada registro e a data de captura não mudam de regra.

## Verificação

- `CamaraTest`: os dois sinais em quatro subcotas, o bilhete devolvido e o arquivo que encolheu.
- **Contra o portal da Câmara**, com os oito arquivos de 2026-12-21 normalizados pelo ETL: em 148 de 150 pares de deputado e ano, sorteados entre 2020 e 2026, a soma é igual ao total do portal, até o centavo. Em 13 deles, de 2023, sem o mês de janeiro, que é da legislatura anterior. Nos outros dois, o portal tem R$ 885,75 e R$ 465,90 a mais: são passagens devolvidas que ele não descontou.
- **Em 2019, mês a mês.** O portal só mostra de fevereiro a novembro. Em sete deputados, os 62 meses que ele mostra são iguais.
- A conferência passa a ser diária, por amostra (ADR-0158).
