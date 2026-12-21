# ADR-0144: A proposição da votação na Câmara é a matéria em tramitação

- **Status**: Aceita
- **Data**: 2026-12-21

## Contexto

A Câmara não diz qual proposição foi votada. O arquivo `votacoesObjetos` lista os **objetos possíveis** de cada votação: os requerimentos, pareceres, emendas e substitutivos ligados à matéria.
O adaptador ficava com o primeiro da lista, que costuma ser um requerimento antigo.

Das 3.916 votações nominais de 2019 a 2026, 3.306 têm dois ou mais objetos possíveis, e uma delas tem 885.
No site, a votação cuja descrição é "Aprovado o Projeto de Lei 8.240, de 2017, ressalvados os destaques" aparecia como `REQ 7427/2017 => PL 2452/2011`.
O defeito apareceu ao montar a página de cada votação (ADR-0143), que põe a proposição no título.

O id da votação tem a forma `{id da proposição}-{número}`. O começo é o id da matéria em cuja tramitação a votação foi registrada.
A conferência foi feita com os títulos dos objetos, que trazem a matéria depois de uma seta (`EMP 1/2019 => PL 5029/2019`).
Nas 3.007 votações em que há seta e a matéria está nos arquivos anuais, os dois caminhos concordam:

- em 2.771 o texto é o mesmo;
- em 161 o título traz um complemento, como "(Fase 2 - CD)" ou a sigla da comissão;
- em 61 a matéria mudou de número depois do Senado. A data de apresentação é a do número antigo: o PL 1459/2022 foi apresentado em 2002, como PL 6299/2002;
- em 14 a matéria é o próprio requerimento, e a seta mostra a que ele se refere.

## Decisão

A proposição da votação sai, nesta ordem:

1. do objeto cujo id é o do começo da votação. É o caso do requerimento de urgência votado por si: `REQ 482/2019 => PDL 3/2019`;
2. do alvo da seta, quando mais da metade dos objetos aponta para ele. Um objeto isolado pode apontar para uma matéria apensada;
3. do arquivo `proposicoes-{ano}`, pelo id da matéria;
4. sem nenhum dos três, a votação fica sem proposição. A descrição continua publicada.

O texto é o da fonte. O que foi votado em cada caso (o texto, uma emenda, um destaque, um requerimento) está na descrição.

## Consequências

- O campo `proposicao` muda em 3.601 votações da Câmara e em todos os votos delas. Nenhum outro campo muda.
- 183 votações que estavam sem proposição passam a ter. As 6 da MPV 879/2019 são um exemplo. Sete perdem a que tinham: em seis os objetos são só requerimentos, sem a matéria no título, e uma deu empate.
- O arquivo de proposições já era lido inteiro. A leitura passa a vir antes da dos votos, e o tempo do `normalize` não muda.

## Verificação

- Testes em `MateriaDaVotacaoTest`: alvo da maioria, requerimento votado por si, votação sem objeto e empate.
- Ensaio local em pasta isolada, com o código anterior e o novo sobre os mesmos arquivos: 930 perfis iguais em tudo, fora `proposicao`.
- Prova independente pela descrição: 491 votações citam por extenso uma única matéria. O site citava a mesma em 134. Passa a citar em 447.
- As outras 44 têm explicação: matéria renumerada depois da votação, `PDC` que passou a `PDL`, votação do próprio requerimento ou proposição apensada.

## Limitações

- Quando a Câmara vota uma proposição apensada, a votação fica registrada na matéria principal. A PEC 45/2019, por exemplo, foi votada na tramitação da PEC 293/2004. A descrição diz qual foi.
- 33 votações ficam sem proposição. Quase todas são de matéria apresentada antes de 2019, fora dos arquivos coletados, e sem objeto na fonte.
