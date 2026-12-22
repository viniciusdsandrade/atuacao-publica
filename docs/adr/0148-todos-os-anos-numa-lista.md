# ADR-0148: Todos os anos numa lista só

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0143

## Contexto

A lista de votações de uma casa e a lista de registros de um perfil funcionam ano a ano.
Quem procura uma matéria sem saber o ano precisa abrir um por um. Na Câmara são oito anos.
Quem procura um fornecedor nas despesas de um deputado tem o mesmo trabalho, e ainda soma os valores à mão.

Os arquivos são pequenos. As listas dos oito anos da Câmara somam 162 KB. As da ALEP, a maior casa nessa conta, 166 KB.
Nos perfis, a mediana dos anos somados é de 47 KB nos votos, 21 KB nas despesas e 32 KB nas proposições. O maior caso tem 1 MB, nos eventos de um deputado.

## Decisão

1. **"Todos" abre a fila de anos**, quando há mais de um: em `/votacoes?casa={casa}&ano=todos`, em `/politico/{id}/{bloco}/todos` e nos blocos do perfil.
2. **Nenhum arquivo novo.** O navegador baixa os arquivos anuais e junta as listas, do ano mais novo para o mais antigo. Se um deles não vier, a página mostra o erro, e não uma lista incompleta.
3. **A página abre no ano mais novo**, como antes. Os outros anos só são baixados quando alguém pede.
4. **A busca fica no endereço e acompanha a troca de ano**, nas duas páginas. No detalhe do perfil, ela era apagada a cada troca.
5. **Busca sem resultado em um ano oferece a mesma busca em todos.**
6. **Nas despesas, a lista mostra a soma da coluna Valor** dos registros que estão na tela depois do filtro. O estorno entra com o sinal da fonte.

## Consequências

- Link para uma busca passa a valer também no detalhe do perfil: `/politico/{id}/despesas/todos?q=...`.
- A soma só junta o que a fonte lista. Ela não diz se o gasto foi regular nem se é muito ou pouco.

## Verificação

Em 2026-12-22, com os dados do ensaio de 2026-12-21:

- Sete buscas em listas de votações, de seis casas, e seis buscas em registros de cinco perfis deram as mesmas contagens que uma conta feita em outra linguagem. Nas duas buscas em despesas, a soma também é a mesma.
- Nos 1.782 perfis com despesas, a soma das linhas de todos os anos é o total que o perfil publica. Nos oito blocos com arquivo anual, o total do bloco é a soma dos anos.
- Em todos os blocos, os registros saem do mais novo para o mais antigo dentro do ano. Por isso, juntar os anos mantém a ordem.
- Testes de navegador: busca sem resultado no ano que segue em todos, e despesas de dois anos com estorno na soma.

## Limitações

- A busca era de uma casa por vez. O ADR-0152 passa a buscar em todas.
- Num celular com rede lenta, "Todos" espera o arquivo de cada ano.
