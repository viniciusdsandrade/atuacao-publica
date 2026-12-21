# ADR-0139: Orientação do governo na Câmara e votação sem sequencial no Senado

- **Status**: Aceita
- **Data**: 2026-12-20

## Contexto

Na publicação de 2026-12-14 (execução 49229119601), a primeira com a cobertura federal desde 2019 (ADR-0135), o aviso de campo que esvaziou (ADR-0129) abriu duas issues:

- #35 (`camara-arquivos`, bloco `votos`): `orientacao_governo` passou de 396.873 de 686.534 registros (57,8%) para 579.213 de 1.289.485 (44,9%);
- #36 (`senado-api`, bloco `votos`): `orientacao_governo` passou de 16.841 de 49.808 registros (33,8%) para 24.503 de 94.255 (26,0%).

Conferência nos arquivos brutos oficiais de 2019 a 2026:

- **Câmara (`votacoesOrientacoes-{ano}.json`)**: de 2019 a 2022, a bancada do governo aparece grafada como `GOV.` em 1.415 votações (254 em 2019, 15 em 2020, 639 em 2021 e 507 em 2022) e nunca junto com `Governo` na mesma votação. De 2023 em diante aparece sempre como `Governo`. Como `Camara.java` lia só a chave exata `Governo`, 487.157 votos de 2019 a 2022 saíam sem `orientacao_governo` (em 2019, 0,3% contra 80,7% na fonte; em 2021, 12,4% contra 81,8%; em 2022, 0,8% contra 82,4%).
- **Senado (`votacao/{AAAA-MM}.json` e `orientacao/{AAAA-MM}.json`)**:
  - Parte da queda é da fonte oficial: de março a setembro de 2020 (sistema de deliberação remota), o endpoint `/plenario/votacao/orientacaoBancada` devolve lista vazia em todos os sete meses (142 votações nominais sem registro de orientação; em 2020 inteiro, apenas 6 votações trazem orientação do governo, 2,1% dos votos). Em 2019, 85 das 132 votações devolvidas vêm sem `orientacoesLideranca`, e só 24 trazem `Governo` (18,0% dos votos).
  - Outra parte era perda de ligação: em 2019 (7 votações), 2021 (49) e 2023 (6), `/votacao` devolve `sequencialVotacao` nulo, embora `orientacaoBancada` traga a mesma votação com as orientações de bancada. Em 39 dessas votações (1 em 2019, 36 em 2021 e 2 em 2023), a combinação de data e placar (`qtdVotosSim`, `qtdVotosNao`) é única nos dois lados, com concordância de votos individuais e de matéria.

## Decisão

1. `Orientacao.doGoverno` reconhece tanto `Governo` quanto `GOV.` (chave normalizada `GOVERNO` ou `GOV`), usada na Câmara e no Senado.
2. Em `Senado.java`, a ligação de `/votacao` com `/plenario/votacao/orientacaoBancada` continua pelo `sequencialVotacao` quando presente. Quando `sequencialVotacao` vem nulo na votação, vale a chave de reserva `(data, votos Sim, votos Não)` entre as votações sem sequencial e as orientações do mês ainda não usadas por sequencial, somente quando a chave é única nos dois lados (um para um). Havendo empate no mesmo dia e placar, nenhuma recebe orientação por reserva.
3. Os meses sem registro na API do Senado (março a setembro de 2020 e votações sem `orientacoesLideranca` em 2019) permanecem sem orientação (`null`).

## Consequências

- Na Câmara, 487.157 votos de 2019 a 2022 recuperam a orientação do governo, elevando a parcela preenchida no período de 2019 a 2026 de cerca de 44,9% para cerca de 82,7%.
- No Senado, 39 votações com `sequencialVotacao` nulo (cerca de 3.100 votos, sendo 31 votações com orientação do governo) recuperam a orientação de partido e de governo.
- As issues #35 e #36 ficam esclarecidas: a da Câmara era defeito de leitura (`GOV.`); a do Senado combina perda de ligação por `sequencialVotacao` nulo com ausência real na fonte em 2019 e 2020.

## Verificação

- Testes unitários em `OrientacaoTest` (`Governo`, `GOV.`, valor vazio e outra bancada) e `SenadoTest` (ligação por sequencial, ligação 1:1 por data e placar Sim/Não quando nulo, e recusa em caso de empate no mesmo dia).
- Ensaio local isolado (`ETL_DADOS`) com `normalize camara`, `normalize senado` e `publish` sobre os dados reais da máquina em 2026-12-20:
  - Câmara (`camara-arquivos`, `votos`, 1.289.485 registros): `orientacao_governo` subiu de 579.213 (44,9%) para 1.066.374 (82,7%), um ganho de 487.161 votos;
  - Senado (`senado-api`, `votos`, 94.255 registros): `orientacao_governo` subiu de 24.503 (26,0%) para 26.932 (28,6%, +2.429) e `orientacao_partido` subiu de 27.321 (29,0%) para 30.171 (32,0%, +2.850);
  - `conferir` sobre a publicação do ensaio: 32 de 32 amostras iguais à fonte oficial.
- Não validado: nova publicação no CI.

## Limitações

- No Senado, duas votações sem `sequencialVotacao` no mesmo dia com o mesmo placar Sim/Não (2 casos em 2021) ficam sem orientação para não correr risco de trocar a votação.
- Votações do Senado sem registro no endpoint `orientacaoBancada` (como março a setembro de 2020) seguem sem orientação.
