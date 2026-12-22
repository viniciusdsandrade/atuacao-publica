# ADR-0155: Autoria e votações de cada matéria

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0143, ADR-0150 e ADR-0151

## Contexto

A página da votação diz do que trata a matéria. Não diz de quem ela é, nem que houve outras votações dela.
Na Câmara, 2.999 das 3.916 votações são de matéria votada mais de uma vez. A PEC 6/2019 teve 46.
No perfil, a proposição não diz que foi a voto.

As fontes já dão os autores. Quase tudo está nos arquivos que a coleta baixa.

| Casa | Onde estão os autores | O que falta coletar |
|---|---|---|
| Câmara | arquivo anual `proposicoesAutores`, de 2019 em diante | a consulta de autores das matérias anteriores a 2019 |
| Senado | campo `autoria` da lista de processos | a lista das mensagens, dos ofícios e dos projetos de decreto legislativo, que a consulta por classe não traz |
| ALESP | arquivo `autores.xml`, já baixado e recortado | o nome, na matéria votada |
| ALPB, ALERO, ALEAC, ALEAM, ALEPI e piloto municipal | id do autor na própria matéria | o cadastro de autores da casa |
| ALEPA | cartão da proposição | nada |

## Decisão

1. **Cada votação dessas dez casas mostra a autoria da matéria**, com os nomes e na ordem da fonte, a página e a data de captura.
2. **O autor que tem perfil no site leva a ele.** A ligação é pelo identificador da pessoa na casa. Na ALEPA, que só dá o nome, vale a mesma ligação das proposições dela. No Senado, o nome escolhe entre os senadores que a própria fonte lista como autores daquele processo.
3. **Na Câmara, autor é o proponente.** Quem só assinou em apoio entra numa contagem. O arquivo da fonte separa os dois.
4. **No SAPL, a pessoa sem cargo público não aparece pelo nome.** Os tipos "Externo" e "Outros" juntam instituições, como o Poder Executivo na ALEAM, e pessoas, como quem se candidatou a uma vaga no tribunal de contas. A instituição aparece. A pessoa vira "Autor externo", e a página da matéria na fonte continua no link.
5. **Sem o partido do autor.** A fonte não diz se é o de hoje ou o da época.
6. **Cada votação leva o identificador da matéria na fonte**, o mesmo das proposições dos perfis, e diz quantas votações nominais a matéria teve na casa.
7. **A lista de votações ganha o filtro por matéria**, no endereço: `/votacoes?casa=camara&ano=todos&materia=2192459`. A página da votação leva a ele.
8. **Nas casas sem identificador, vale o nome da matéria.** A emenda fica de fora: "Emenda de Plenário 1/2025" é o nome de emendas a projetos diferentes.
9. **A proposição do perfil diz quantas votações nominais teve** e leva a elas.
10. **As listas mostram os autores**: até três nomes e quantos faltam. A busca por palavra lê todos. "Poder Executivo" acha as votações dos projetos do governo, também nos votos de uma pessoa.
11. **A autoria é da matéria em que a votação foi registrada.** A Câmara vota a proposição apensada na matéria principal: a PEC 45/2019 foi votada na PEC 293/2004, que é do Poder Executivo. Quando a descrição só cita outra matéria, a página avisa, e as listas escrevem de qual matéria são a ementa, a autoria e os temas: "Autoria (PEC 293/2004): Poder Executivo".
12. **Nada é contado por autor.** O site não soma matérias aprovadas nem rejeitadas de ninguém.

## Consequências

- No ensaio, com 18.105 votações de 12 casas, têm autoria todas as da Câmara (3.916), da ALEPA (198), da ALEPI (160) e da ALEAC (42), 7.141 das 7.147 da ALESP, 1.151 das 1.165 do Senado e 1.052 das 1.053 do piloto municipal.
- Na ALEAM, na ALERO e na ALPB, a conta foi feita com os dados reais, sem publicar: 3.361 de 3.397, 367 de 371 e 299 de 301.
- Pelo menos um autor tem perfil no site em 6.797 votações da ALESP, 1.974 da Câmara, 326 do piloto municipal e 242 do Senado.
- 20.179 registros de proposições dos perfis, de 5.291 matérias, ganham o link das votações.
- São de matéria votada mais de uma vez 3.746 votações na ALESP, 2.999 na Câmara, 775 no piloto municipal, 313 no Senado, 254 na ALRS, 195 na ALEPA, 141 na ALEPI e 126 na ALESC.
- A descrição só cita outra matéria em 34 votações da Câmara e em 18 do Senado.
- As listas de votações crescem 12,6%, e a maior passa a ter 163 KB. Os perfis crescem 0,4%.
- A Câmara ganha 285 consultas, uma vez só. O Senado ganha 3 por dia, e cada casa do SAPL, de 2 a 5.

## Verificação

- 716 testes do ETL, com a coleta, a junção e a publicação da autoria.
- Conta à parte, em Python, a partir dos arquivos brutos: 12.310 votações da Câmara, da ALESP, da ALEAC, da ALEPI e do piloto municipal, com os mesmos nomes, a mesma ordem e os mesmos perfis.
- No Senado, em 1.135 votações todos os nomes estão no texto da fonte. Em 16, o perfil usa outra grafia da mesma pessoa, conferida uma a uma. Em 14, a fonte não diz a autoria: são as da PEC 186/2019, da PEC 17/2019 e da PEC 61/2015.
- Na ALEPA, os 198 autores estão ao lado da ementa na página da fonte.
- A contagem de votações da matéria foi refeita pelo identificador e pelo nome, sem diferença. As 18.105 votações têm a mesma autoria na lista e na página.
- Dos 62.131 arquivos publicados no ensaio, só mudou o que esta decisão acrescenta, além de 1.260 proposituras novas da ALESP e das datas de captura.
- 24 planilhas baixadas pelo navegador e comparadas com os arquivos publicados: 853.817 células, sem diferença.
- 60 testes unitários do site. De ponta a ponta, 239 passam no Chromium, no computador e no celular, e 359 no Firefox, no Safari e no iPhone, com um pulado em cada grupo.
- Telas em 1280, 800, 390 e 320 px, nos dois temas de cor: sem rolagem lateral, sem erro de console e sem pedido a outro site.
- Com o processador 4 vezes mais lento, a lista de todas as casas e todos os anos abre em 0,5 s, a primeira busca responde em 0,6 s e as seguintes em 50 ms.

## Alternativas consideradas

- Mostrar só os autores com perfil no site: descartado. Metade das votações da Câmara é de matéria do Executivo, do Senado ou de quem não tem perfil, e a página pareceria incompleta sem dizer por quê.
- Baixar os arquivos de autores da Câmara de 1995 a 2018: descartado. São centenas de megabytes para 285 matérias. A consulta de cada uma é pedida uma vez.
- Listar as outras votações dentro da página de cada votação: descartado. A lista de 46 votações se repetiria em 46 arquivos, e a lista de votações já mostra a data, a descrição e o placar.
- Ligar o autor ao perfil pelo nome em todas as casas: descartado. O identificador não erra com homônimo nem com mudança de grafia.
- Trocar a matéria principal pela apensada que a descrição cita: descartado. O texto da descrição não é um identificador, e o ADR-0144 já escolheu a matéria em que a casa registrou a votação.
- Ligar a matéria da Câmara à do Senado: descartado por ora. O número nem sempre é o mesmo, e a ligação precisa vir da fonte.

## Limitações

- ALEGO, ALEP, ALESC, ALRN, ALRS e ALECE não têm autoria na votação. Nelas a coleta não traz a matéria votada. (ALESC, ALRN e ALRS passaram a ter com o ADR-0163.)
- A ALECE publica quase sempre só o número da matéria, sem o tipo, e a ALEGO não publica o número. Nelas as votações da mesma matéria não se ligam.
- A emenda, o substitutivo e a proposição apensada podem ter outros autores. O site mostra só os da matéria principal.
- No Senado, o texto da fonte diz quando a pessoa assina como líder ou como presidente da casa. Para quem tem perfil, o site mostra só o nome.
- Na ALESP, o arquivo de autores é renovado uma vez por semana. A matéria votada nesse intervalo espera a renovação.
- A contagem de votações é por casa. A mesma matéria votada na Câmara e no Senado aparece em cada uma.
- A votação simbólica não entra na contagem: o site só tem as nominais.
