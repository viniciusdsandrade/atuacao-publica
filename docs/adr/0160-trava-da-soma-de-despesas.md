# ADR-0160: Trava da soma de despesas e segunda barreira do CPF

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0006, ADR-0138 e ADR-0157

## Contexto

Dois erros foram ao ar sem que nada os barrasse:

- a Câmara trocou o sinal da cota, e a soma de 2026 dos deputados federais ficou negativa por quase três horas (ADR-0157);
- a fonte punha o CPF de quem recebeu no número do documento, e a guarda não olhava esse campo.

A trava do ADR-0006 só conta perfis. O aviso do ADR-0117 conta registros, e no primeiro erro a quantidade não mudou.

## Decisão

1. **A publicação soma as despesas por fonte e ano**, na cota dos parlamentares e na despesa do Executivo, e compara com a publicação anterior. As somas ficam em `_meta/somas.json`.
2. **Duas situações bloqueiam a publicação inteira:** soma negativa a partir de R$ 100 mil, e soma que perde mais de 20%. Nada é gravado, e o site segue com a publicação anterior, como no ADR-0006.
3. **Só compara a partir de R$ 100 mil.** Abaixo disso, um estorno já muda muito. A soma negativa menor que isso avisa, e não bloqueia: em janeiro, o primeiro lançamento do ano pode ser um estorno.
4. **O ano fechado que cresce mais de 50% avisa, e não bloqueia.** Carregar um ano que faltava é o caso comum. O registro repetido é o erro que o aviso procura.
5. **O alerta abre issue** com a fonte, o ano e as duas somas, na mesma `publicação bloqueada` do ADR-0138.
6. **Mudança legítima passa com `ETL_ACEITAR_SOMAS`**, variável do repositório com as fontes separadas por vírgula. Vale enquanto existir: é para uma execução, e depois se apaga.
7. **A guarda da publicação confere o CPF no número do documento e no nome do fornecedor.** O registro com CPF sai, e o motivo vai para o relatório. O registro de despesa já limpa os dois campos: a guarda é a segunda barreira.

## Consequências

- Um erro como o da cota não chega mais ao ar.
- Uma fonte com defeito segura as outras. O cache da execução não guarda os arquivos publicados, só os brutos, e por isso não há como manter só aquela fonte na versão anterior.
- Uma correção de leitura que mude muito a soma precisa da variável.

## Verificação

- `SomasTest` e `GuardaTest`, com os limites exatos.
- Ensaio com os dados reais: 106 somas de fonte e ano, nenhuma negativa. Com a soma anterior da Câmara trocada pelo dobro, o `publish` saiu com erro, não tocou nos arquivos publicados e gravou o motivo.
- No mesmo ensaio, com registros normalizados antes da correção do CPF, a guarda retirou os 423 com CPF no número do documento e os 84 com CPF no nome.
- O texto das duas issues foi conferido em simulação, sem abrir issue.

## Alternativas consideradas

- Comparar por pessoa: descartado. Um estorno grande ou uma prestação de contas atrasada muda muito a soma de uma pessoa.
- Só avisar: descartado. O erro ficaria no ar até alguém ler a issue.
- Retirar da publicação só a fonte com erro: descartado. O perfil sem o bloco de despesas parece dizer que não houve despesa.
- Bloquear também o aumento: descartado. A coleta em rodízio carrega anos inteiros de uma vez, e a publicação pararia sem erro nenhum.

## Limitações

- O erro que muda menos de 20% passa. A conferência com o portal da Câmara (ADR-0158) cobre parte disso.
- A primeira publicação de uma fonte só tem a conferência do sinal.
- Um número de recibo com dígitos de CPF válidos por acaso também sai.
