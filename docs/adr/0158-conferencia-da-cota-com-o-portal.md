# ADR-0158: Conferência da cota com o portal da Câmara

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0136 e ADR-0157

## Contexto

A conferência por amostra (ADR-0136) deixava as despesas de fora. Elas vêm de um arquivo por ano, sem endereço por registro.
Em 2026-12-21, a Câmara trocou o sinal do valor nesse arquivo, e nada no ETL acusou (ADR-0157). O schema, a guarda e o frescor aceitam valor negativo.

O portal da Câmara mostra, na página de cada deputado, o gasto da cota mês a mês. É outro caminho para o mesmo dado.

## Decisão

1. **A conferência ganha o tipo `camara-cota`.** Sorteia oito deputados e, em cada um, um ano e um mês. Compara a soma publicada do mês com a da página do deputado.
2. **Só entra mês fechado há quatro meses ou mais.** O deputado tem três meses para apresentar o recibo, e até lá a soma muda.
3. **Só entra mês que o portal mostra.** Em 2019, ele vai de fevereiro a novembro. Em 2023, começa em fevereiro, com a nova legislatura.
4. **Vale qualquer valor entre a soma do mês com e sem as passagens devolvidas**, com folga de cinco centavos. O portal às vezes não desconta a devolução.
5. O resto segue o ADR-0136: a divergência abre uma issue, a página que não responde deixa a amostra indisponível, e nada segura o deploy.

## Consequências

- São oito pedidos a mais por execução, à página pública do deputado, que o `robots.txt` do portal permite.
- A troca de sinal e o arquivo sem passagens passam a ser acusados na mesma execução.

## Verificação

- **Com a correção do ADR-0157**: 14 de 14 meses iguais ao portal.
- **Sem ela**, com os arquivos de outubro e dezembro: 6 de 14 divergem. Em cinco faltavam passagens, e em um o auxílio-moradia era subtraído.
- `ConferenciaTest`: a leitura só da tabela da cota, a página sem a tabela, a soma com e sem devolução e o sinal trocado.

## Limitações

- Só a Câmara tem essa página. As outras casas seguem sem conferência de despesa.
- Com oito meses por execução, o erro em poucos registros dificilmente aparece.

## Atualização em 2026-12-22: o mês fora do exercício

Em um deputado, no ano de 2024, o total do portal é R$ 7.328,00 maior que o do site. São passagens devolvidas em julho e em agosto, quando ele estava de licença. O portal não mostra esses dois meses.

- No site há 122 pares de deputado e ano com algum mês negativo, em 155 meses.
- Foram conferidos 11 deles. Em todo mês que o portal mostra, o valor é igual ao do site, até o centavo.
- Em 7 dos 11, o portal não mostra o mês negativo. A diferença no total do ano é a soma desses meses, também até o centavo.
- O site fica como está. A devolução é dado da fonte e reduz o gasto do ano.
- A conferência não muda. Ela só sorteia mês que o portal mostra.
