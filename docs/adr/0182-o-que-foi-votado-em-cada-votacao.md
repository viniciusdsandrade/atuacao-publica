# ADR-0182: O que foi votado em cada votação

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0143, ADR-0144 e ADR-0180

## Contexto

Um deputado federal tem milhares de votos nominais. A maior parte não decide projeto: é pedido de urgência, retirada de pauta, destaque ou emenda. Quem quer saber como a pessoa votou nos projetos precisava ler a descrição linha por linha.
O ADR-0180 adiou esse filtro, porque a Câmara não publica o tipo num campo e a descrição muda de redação.
A medição das 3.916 votações nominais da Câmara, de 2019 a 2026, e das 1.166 do Senado mostrou que a redação muda pouco. Quase todas começam pelo resultado e dizem em seguida o que se votou.

## Decisão

1. **Cada votação da Câmara e do Senado ganha o campo `objeto`**, com um de seis valores: `texto`, `parte`, `requerimento`, `parecer`, `indicacao` e `outro`. Na tela: texto principal, destaque ou emenda, requerimento, parecer em comissão, indicação de autoridade e outra decisão.
2. **A classificação é do site, e a tela diz isso.** A regra lê a descrição e o nome da proposição, que a página mostra junto. Quem lê pode conferir. Ela não vê quem votou, nem como, nem o partido.
3. **Sem palpite.** Quando os textos não dizem, o campo fica vazio, e a página conta quantas votações ficaram de fora do filtro.
4. **O nome da classe descreve a forma, e não o efeito.** O site não diz que um destaque mudou muito ou pouco o projeto. "Mantido o texto" é `parte`, porque é o resultado de um trecho votado em separado.
5. **O filtro "O que foi votado" entra em quatro lugares**: votos de uma pessoa, votações, votos em comum e CSV. A escolha fica no endereço: `?objeto=texto`. O perfil de quem votou na Câmara ou no Senado tem o link para os votos no texto principal.
6. **Nos votos de uma pessoa, a conta de cada voto acompanha o que foi votado.** Continua sem mudar com o tema e com a busca. Isso ajusta o item 6 do ADR-0180: separar por forma não sugere posição sobre um assunto.
7. **A regra fica no ETL**, em `ObjetoDaVotacao`, na publicação. Não há coleta nova, e o dado publicado leva o campo.

## Consequências

- O arquivo de cada votação ganha `objeto`. A lista da casa e o voto recente do perfil ganham o campo só quando há valor. O índice ganha `objetos`, com a contagem por casa.
- Redação nova da fonte cai em "sem classificação", e não numa classe errada. A contagem do índice mostra se isso crescer.

## Verificação

- Testes com 39 descrições das próprias casas e com casos que ficam sem classificação.
- Câmara: 3.870 de 3.916 votações classificadas. Senado: 1.103 de 1.166.
- **Prova por outro campo.** A Câmara publica a "última abertura de votação", que a regra não usa. Em 1.440 votações de plenário, as duas dizem o que se votou, e concordam em 1.411. As 29 diferenças foram lidas uma a uma. Em 25, a abertura registrada é a de outra votação. Em quatro, o texto principal foi votado na forma de uma emenda aglutinativa, e a descrição diz que o projeto foi aprovado.
- **Prova pela conta.** Entre as 1.055 matérias com votação nominal no plenário da Câmara, nenhuma tem mais de duas de texto principal. É o esperado: uma por projeto e duas na proposta de emenda à Constituição, em dois turnos, ou no projeto que volta do Senado.

## Alternativas consideradas

- Usar a "última abertura de votação" da Câmara: descartado. Ela fica com o texto da votação anterior em parte dos casos, decidiria só nove votações a mais, e a página não a mostra.
- Filtro "votos importantes": descartado. Importância é opinião.
- Classificar no navegador: descartado. O campo não chegaria a quem usa os dados abertos.
- Supor que "Votação nominal, em 2º turno" é do texto principal: descartado. É provável, e a fonte não diz.

## Limitações

- As assembleias e as câmaras municipais ficam sem o campo.
- Projeto aprovado em votação simbólica não tem o voto de cada pessoa e não aparece.
- Destaques da reforma da Previdência no Senado, descritos só pelo assunto, ficam sem classificação.
- Na comissão, a votação do projeto é a do parecer do relator, que pode ser pela rejeição. "Sim" ali é ao parecer.
