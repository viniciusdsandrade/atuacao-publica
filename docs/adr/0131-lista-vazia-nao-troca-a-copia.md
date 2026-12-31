# ADR-0131: Lista vazia não troca a cópia nas consultas por POST

- **Status**: Aceita
- **Data**: 2026-12-12

## Contexto

Em 2026-12-11, às 06:55 UTC, a API de proposições da ALEP respondeu 200, com `"sucesso": true` e a lista de 2026 vazia.
A coleta guardou a resposta no lugar da cópia com o ano inteiro. O site perdeu as proposições de 2026 da ALEP: de 24.829 autorias para 20.164.

- O arquivo em cache tem 132 bytes. O hash é igual ao da resposta da API para um ano sem proposição nenhuma.
- Em 2026-12-12, a mesma consulta devolveu 4.009 proposições de 2026.
- A fonte saiu `ok`. A queda foi de 18,8%, e o aviso de "encolheu" começa em 20% (ADR-0117). Quem acusou foi o aviso de dado parado, pela data do último registro.
- A lista do ano aberto renova uma vez por semana. A cópia vazia ficaria no ar até o dia de rodízio seguinte. Se o ano fechasse com ela, ficaria para sempre.

O ADR-0114 já tinha a regra de não trocar a cópia com dado pela resposta sem dado. Ela só valia onde o adaptador a pedia. As consultas por POST, da ALEP, da CLDF, da ALEPA, da ALESE, da ALAP e da ALBA, guardavam o que viesse.

## Decisão

1. Toda consulta por POST passa a dizer o que é uma resposta sem dado. Com cópia que tem dado, vale a cópia, com a data dela, e a fonte fica parcial (ADR-0114).
2. Na API em JSON (ALEP e CLDF), o corpo que não é JSON também conta como sem dado.
3. Na API em JSON, a cópia sem dado não vale pela política: ela é pedida de novo a cada execução, até a lista aparecer. Vale também para o ano fechado.
4. Sem cópia anterior, a resposta vazia é aceita. É o caso do ano novo, em janeiro.
5. Nos formulários (ALEPA, ALESE, ALAP e ALBA), quem decide é o próprio leitor da página: sem nenhum item lido, a página está sem dado. A primeira página das mesmas listas, quando vem por GET, segue a mesma regra.
6. Na ALEPA, a cadeia de páginas para quando a página em uso é uma cópia de outra coleta. O estado dela é de uma sessão que já acabou.
7. O formulário do Tocantins fica como está. A página errada já falha na leitura (ADR-0126).

## Consequências

- A lista vazia intermitente deixa de apagar dado, e a ALEP se recupera na primeira coleta depois da correção.
- A ALEP e a CLDF pedem todo dia a lista do ano novo, até a primeira proposição.

## Atualização em 2026-12-22: as votações da ALEPA

Na coleta das 02:42 UTC, o servidor da ALEPA respondeu 200 com páginas sem dado, e a fonte saiu `ok`.

- A página da votação 8888, de 2026-12-01, veio sem nenhum voto, e a votação saiu do site. Na fonte ela continua.
- A lista de PEC de 2021, pedida pela primeira vez, veio vazia. A votação 7739, da PEC 5/2021, ficou sem ementa. O ano fechado não seria pedido de novo.

As duas consultas passam a seguir a regra:

1. A lista de votações do mês e a página de cada votação, que vêm por GET, não trocam a cópia que tem dado.
2. Toda votação nominal tem voto. A cópia sem nenhum é pedida de novo a cada coleta. A lista do mês fica como está: mês sem votação é comum.
3. A lista de proposições de um ano sem nenhum cartão também é pedida de novo a cada coleta, mesmo de ano fechado.

No ensaio contra a fonte, às 03:25 UTC, o servidor ainda falhava: 15 páginas de votação vieram sem dado, e as 15 cópias ficaram.

## Atualização em 2026-12-24: página da ALBA só com sessões especiais

A lista de sessões da ALBA é filtrada pelo documento de presença, mas traz também sessão especial sem o link dele.
Em dezembro, a página 4 de 2026 ficou só com dez dessas sessões. A coleta a tomou por página sem dado, manteve a cópia de 2026-12-14 e deixou a fonte `parcial`.

- Na ALBA, sem dado passa a ser a página que não lista nenhuma sessão. É como o portal responde ao ano que não tem sessão.
- A regra do item 5 da decisão continua: conta o item da lista, e não o link que ele pode não ter.
- Nenhuma presença faltou no site: as três sessões da cópia antiga também estavam na página seguinte.
- Ensaio contra a fonte, com os mesmos dados: o código anterior repete a falha, e o novo aceita a página. São 493 sessões com presença antes e depois.

## Atualização em 2026-12-31: a lista vazia segue intermitente na ALEP

- De 2026-12-20 a 2026-12-31, a coleta diária pediu seis vezes a lista de 2026, e ela veio sem dado em cinco. A regra manteve a cópia de 2026-12-21 nas cinco.
- A fonte ficou parcial, e o alerta de coleta parcial abriu a issue #63 no décimo dia. Ela fechou na coleta da tarde de 2026-12-31, que recebeu a lista.
- A segunda tentativa do dia passa a pedir a ALEP nesse caso (atualização do ADR-0175).
- O motivo gravado no cursor passa a trazer o tamanho da resposta recusada. O arquivo recusado é apagado, e sem o tamanho não dá para saber depois se veio a lista vazia, de 132 bytes, ou outro corpo.

## Limitações

- Na ALBA, a página que listar as sessões sem os links, por falha do portal, passa.
- A lista cortada, com parte dos itens, passa. O aviso de "encolheu" só a vê a partir de 20% dos registros da fonte.
- As consultas por GET que o adaptador não protege seguem como antes.
- A lista que a fonte esvazia de propósito fica na cópia anterior, com a fonte parcial, até alguém conferir.

## Alternativas consideradas

- **Aplicar a toda resposta em JSON**: descartada por ora. Há listas que ficam vazias por direito, como a sessão sem votação, e cada uma pede a própria regra.
- **Baixar o limite do aviso de "encolheu"**: descartada. O aviso vem depois da publicação, e não evita a perda.
