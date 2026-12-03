# ADR-0116: Leitura das listas da ALECE

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

A lista de proposições da ALECE é digitada à mão na fonte.
Uma auditoria do site, em 2026-12-03, achou proposições de 2026 sem autor, datas de 2086 e 2095 e números desencontrados.
A medição é sobre as 328 páginas da lista nesse dia, com 6.461 blocos e 6.456 proposições distintas.

**Proposições e autores que se perdiam.**

- Desde agosto de 2026, a fonte escreve `AUTORIA: DEPUTADO FULANO.` e a data com quatro dígitos no ano. O adaptador lia `FULANO` e `dd.mm.aa`.
- A coautoria vem com rótulo (`FULANO, COAUTORIA: BELTRANO`), com ou sem vírgula e com erro de digitação (`COATORIA`, `CUAUTORIA`). O coautor ficava fora.
- O `E` maiúsculo entre dois nomes não separava.
- A leitura pedia todos os campos preenchidos. As 36 proposições sem data de entrada ficavam fora.

**Dado errado publicado.**

- Na proposição sem link na ementa, a leitura seguia até a próxima: 18 autorias tinham a ementa e o link da proposição seguinte.
- O ano da data sai trocado em parte das linhas: `18.03.86` numa proposição de 2026, `22.06.22` numa de 2023. São 81 autorias.
- O ano do número também: `75/75` virava 2075, e `572/256`, o ano 256.

**Nome parlamentar que mudou.**

- As listas guardam o nome que o deputado usava na época. Na página oficial, "Carmelo Bolsonaro" tem o nome completo Carmelo Silveira Carneiro Leão Neto, e as listas antigas dizem "Carmelo Neto". "Luana Régia" aparece como "Luana Ribeiro".
- Com isso, os dois perfis estavam sem 329 lançamentos da verba (R$ 1.512.319,25), 46 votos e 219 autorias.
- O vínculo com o TSE também falhava: "Carmelo Bolsonaro" estava sem candidatura, e "Carmelo Neto", eleito deputado federal em 2026, era outro perfil.

## Decisão

1. Cada proposição é lida no próprio bloco. Campo vazio fica vazio e não busca o da proposição seguinte.
2. Os autores saem da vírgula, do ponto e vírgula, da barra, dos dois-pontos, do "e" e do rótulo de coautoria, sem o título de deputado e sem o ponto final.
3. A data entra quando existe no calendário, é do mesmo ano do número e não passa do dia da captura. Sem ano válido no número, ela precisa estar dentro da legislatura. Fora disso, a proposição sai sem data.
4. O ano do número vale de 2023 até o ano da captura. Fora disso, a proposição sai com a identificação como a fonte escreve e sem ano.
5. O autor, o deputado da verba e o do voto casam pelo nome parlamentar ou, sem ele, pelo nome completo da página oficial do deputado. No segundo caso, o nome da lista precisa ter a primeira e a última palavra do nome completo, com as palavras na mesma ordem, e servir a uma só pessoa.
6. O nome completo liga o perfil ao TSE pelo nome civil, como nas outras casas que o publicam. Ele não é publicado.

## Consequências

- As autorias passam de 5.573 a 6.422, e as com data, de 4.479 a 6.283. Sem data, ficam 139.
- A verba passa de 16.017 a 16.346 lançamentos, e os votos, de 2.427 a 2.473.
- Os dois perfis da mesma pessoa viram um só. O identificador que sai entra como alias.

## Limitações

- Erro de digitação no nome não casa: `CARMELO BOSONARO` e `ROMEU AUDIGUERI` seguem sem deputado.
- Júlio César Filho segue sem candidatura: na página da ALECE o nome completo termina em "Filho", e no TSE, em "Júnior".
- Nome da lista com só um pedaço do nome completo não casa. "FELIPE AGUIAR" é o começo do nome completo de Felipe Mota, e o projeto não tem como saber se é a mesma pessoa.
- Quem deixou a casa antes de novembro de 2026 não está na listagem, e as autorias dessa pessoa seguem fora.
- A proposição numerada em um ano e protocolada em dezembro do ano anterior perde a data. Há uma, a PL 90/2025.
- Duas proposições, `341/21` e `712/22`, têm o ano errado no número e na data. Elas contam no total e não entram em nenhum ano.

## Alternativas consideradas

- **Corrigir o ano da data pelo do número**: descartada. O projeto não corrige dado da fonte por suposição.
- **Usar a data do expediente no lugar da de entrada**: descartada. É outra data, e também tem erro de digitação.
- **Tabela de apelidos escrita à mão**: descartada. O nome completo é da própria ALECE e resolve os casos conhecidos.
- **Aceitar qualquer pedaço do nome completo**: descartada. Casaria "FELIPE AGUIAR" por suposição.
