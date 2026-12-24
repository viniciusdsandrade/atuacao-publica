# ADR-0180: Filtro de voto nos votos de uma pessoa

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0143 e ADR-0154

## Contexto

Um visitante perguntou em que um deputado votou "Sim". O site tinha os votos e não tinha um endereço que respondesse.
A lista de votos de uma pessoa filtra por palavra e por tema. Escrever "Sim" na busca não resolve: a palavra está no placar da maioria das descrições da Câmara ("Sim: 286; Não: 116").
A página de cada votação já tem um seletor de voto.

## Decisão

1. **A lista de votos de uma pessoa ganha o filtro "Voto"**, o mesmo da página da votação. O seletor passa a ser um componente só, usado nas duas.
2. **As opções são os registros da própria lista, como a casa os escreve.** O site não junta "Sim" com "Favorável". O voto sem valor aparece como `(vazio na fonte)`.
3. **A escolha fica no endereço**: `/politico/{id}/votos/todos?voto=Sim`. Ela acompanha a troca de ano e vale junto com o tema e com a busca. Entra também no nome do CSV.
4. **No perfil, cada voto do resumo leva à lista filtrada.**
5. **O rótulo é "Voto: Sim", e nunca "a favor".** Com um voto escolhido, a página diz que ele responde ao que foi posto em votação, e que a descrição de cada linha diz o quê.
6. **O número ao lado de cada voto é o da lista inteira.** Não muda com o tema nem com a busca. O ADR-0154 descartou contar os votos de uma pessoa por assunto.
7. **O voto do endereço que a lista não tem aparece com zero**, para a pessoa poder tirá-lo.

## Consequências

- Nenhum dado novo, nenhum arquivo novo e nenhum pedido a mais.
- O filtro vale para todas as casas que publicam o voto de cada pessoa.

## Verificação

- Testes unitários da contagem: ordem fixa, voto vazio e voto escolhido que a lista não tem.
- Testes de ponta a ponta: link do perfil, endereço, troca de ano, tema, CSV, voto vazio e bloco sem o filtro. Varredura de acessibilidade com o filtro ligado.
- Com os dados publicados em 2026-12-24, num perfil de 2.628 votos: as contagens do filtro são as do resumo do perfil. Telas em 1280, 412 e 320 pixels, sem rolagem lateral e sem erro de console.

## Alternativas consideradas

- Filtro "a favor" e "contra": descartado. "Sim" muda de sentido de uma votação para outra, e a resposta seria uma interpretação do site.
- Filtro só do voto no texto principal, sem requerimentos, destaques e emendas: adiado. A Câmara não publica esse tipo num campo. Ele teria de sair da descrição, que muda de redação.
- Tirar o placar do texto que a busca lê: descartado. A busca deixaria de achar o que a tela mostra.

## Limitações

- Com um tema e um voto escolhidos, a página mostra quantos registros sobraram, como em qualquer filtro. Esse número não é uma posição sobre o tema.
