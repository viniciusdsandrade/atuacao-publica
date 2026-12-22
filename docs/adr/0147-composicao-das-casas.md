# ADR-0147: Composição de cada casa por partido

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0145

## Contexto

O site tem o perfil de cada pessoa, a lista com filtros e os eleitos de 2026.
Faltava responder: quantas pessoas de cada partido exercem o cargo em cada casa, e quantas o partido elegeu em 2026?
Os dois números já estão em arquivos que o site baixa.
O `index.json` traz o cargo, o lugar, o partido e se a pessoa está em exercício.
O `eleitos/2026.json` traz o cargo, a UF e o partido da eleição, e o cargo que a pessoa exerce hoje.

O índice de 2026-12-21 cobre as 33 casas quase inteiras: 513 na Câmara, 81 no Senado, 1.058 das 1.059 cadeiras nas assembleias e na Câmara Legislativa, e 120 nas quatro câmaras municipais. Falta uma cadeira do Maranhão.

## Decisão

1. **Uma página por casa**, em `/casas/{casa}`, com um seletor das 33. `/casas` abre a Câmara dos Deputados.
2. **Uma linha por partido, em ordem alfabética**, com três contagens: quem exerce o cargo hoje, quem foi eleito em 2026 e, entre os eleitos, quem já está na casa. "Sem partido" fica no fim. Não há percentual nem ordenação por tamanho.
3. **Uma barra fina ao lado de cada contagem**, com o mesmo tom para todos os partidos e a mesma escala nas duas colunas. Nenhuma cor identifica partido. O número está sempre escrito.
4. **Cada número leva aos nomes**: à lista da página inicial ou à dos eleitos, com os filtros prontos. Nas câmaras municipais, não: a lista não filtra por município.
5. **Nenhum arquivo novo.** O navegador faz a conta. Quem usa os dados abertos chega ao mesmo resultado com `index.json` e `eleitos/2026.json`.
6. **A página não projeta a composição de 2027.** Ela mostra quem está em exercício e quem foi eleito. No Senado, um terço das cadeiras não estava em disputa, e a página avisa.

## Consequências

- O bloco "Pelo assunto" da página inicial ganha um quarto caminho. A página dos eleitos aponta para a composição.
- Os dois números não se comparam sem cuidado. O de hoje usa o partido atual e conta o suplente em exercício. O dos eleitos usa o partido da eleição. A página diz isso.
- No celular, a tabela que é o conteúdo da página deixa de rolar dentro de uma caixa: aqui, nos eleitos, nas votações e no detalhe de um ano. A folha de estilo já pretendia isso, mas a regra não valia, porque o elemento não responde à consulta do próprio contêiner. No perfil, a caixa fica: num perfil com 29 tabelas, a página iria de 18 para 77 telas.

## Verificação

Em 2026-12-22, com o índice e a lista de eleitos que estavam no ar (3.095 perfis e 1.682 eleitos):

- As 33 casas foram lidas da página, uma a uma, e comparadas com uma contagem feita em outra linguagem. Nenhuma diferença, partido por partido.
- São 1.772 pessoas em exercício e 1.626 eleitos: os 1.682 menos os 56 do Executivo. Entre eles, 945 já estão na casa.
- As 16 casas com votações nominais têm o caminho para elas.
- Site com 43 testes unitários. Navegador: 165 testes no Chromium, no computador e no celular emulado, e 248 no Firefox, no Safari e no iPhone emulados. Um pulado em cada grupo, nenhuma falha.

## Atualização de 2026-12-22: depois da posse

"Já na casa" só faz sentido antes da posse. Depois dela, quase todo eleito exerce o cargo, e o nome da coluna diria que todos já estavam lá.
A partir da data da posse, que vem na lista de eleitos, a coluna passa a se chamar "Destes, em exercício". A conta é a mesma: os eleitos que exercem o cargo na casa no dia da publicação.

## Limitações

- Titular licenciado não conta: conta quem exerce o cargo.
- Troca de partido entre a eleição e hoje não aparece. Só o saldo.
- Casa com cadeira vaga, ou com pessoa que a fonte ainda não lista, soma menos que o número de cadeiras.
