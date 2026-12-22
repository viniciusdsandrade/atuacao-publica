# ADR-0151: A ementa nas casas do SAPL, na ALEPA e no piloto municipal

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0150

## Contexto

O ADR-0150 levou a ementa às votações da Câmara, do Senado e da ALESP. Em outras sete casas, a votação só traz a sigla e o resultado: "Veto nº 442 de 2026. Resultado: Rejeitado."

| Casa | Votações no site em 2026-12-22 |
|---|---|
| ALEAM | 3.397 |
| Piloto municipal | 1.135 |
| ALERO | 371 |
| ALPB | 301 |
| ALEPA | 204 |
| ALEPI | 160 |
| ALEAC | 42 |

Seis usam o SAPL. O voto traz a identificação da matéria, e a ementa está na lista de matérias da mesma API.
O cache já tem as matérias de autoria de deputado. Faltam os vetos e os projetos do Executivo, que são boa parte do que se vota.

No piloto municipal, 256 votações são de emenda ou de substitutivo, e o site mostrava só "Emenda fls. 23", sem dizer de qual projeto.

A ALEPA não usa o SAPL. Lá, a coleta de proposições já traz todos os projetos de 2023 em diante, de qualquer autor, com a ementa.

A busca também falhava pela sigla. O SAPL, a ALEP e a ALEPA escrevem "Projeto de Lei Complementar nº 12 de 2025", e quem digitava `PLC 12/2025` não achava nada.

## Decisão

1. **A coleta pede só o que foi votado.** Para cada tipo e ano de matéria com voto nominal, ela pede cem matérias a partir do primeiro número votado que ainda falta, em ordem de número. A consulta seguinte começa no próximo número que a anterior não alcançou.
2. **A ligação é pela identificação igual**, como a API a escreve nas duas listas: "Veto nº 442 de 2026". Identificação que serve a duas matérias não liga nenhuma: a votação fica sem ementa, em vez de levar a errada.
3. **A matéria de ano fechado fica no cache.** A do ano corrente renova uma vez por semana. O número novo gera consulta nova no mesmo dia.
4. **No piloto municipal, a emenda e o substitutivo levam a matéria principal**, como na Câmara (ADR-0144). O nome da emenda não a identifica: "Emenda nº 19" e "Emenda fls. 23" são o nome de matérias diferentes. A ligação é pelo id, e a API diz a que matéria cada emenda está anexada. O texto "Emenda fls. 23" vai para a descrição. A emenda anexada a duas matérias fica como está.
5. **Na ALEPA, a ligação é pelo id da proposição**, que a lista de votações traz. A emenda cita o projeto no próprio texto ("EMENDA N° 8 AO PLC N° 16/2023") e leva a ementa dele. A coleta de PEC e de PLC passa a começar em 2019 (era 2021 até a votação do PLC 1/2019, em dezembro de 2026), porque as votações nominais começam em 2022 e são desses dois tipos. As proposições de cada deputado seguem de 2023 em diante.
6. **A busca responde pela sigla** quando a proposição, a descrição ou a ementa escreve a matéria por extenso. Vale na lista de votações, nos votos de uma pessoa e no lado a lado. O veto aparece na busca pelo projeto que a ementa cita. O número no nome do veto é o do próprio veto e não conta: "Veto a Projeto de Lei nº 5 de 2024" não é o PL 5/2024.
7. **O número da busca só casa do começo.** `PL 2/2025` não traz mais o PL 12/2025 nem o PL 632/2025. Quem digita `PL 12` segue achando o PL 1234/2024.
8. O resto segue o ADR-0150: a ementa fica na votação e na lista da casa, com a página da matéria na fonte.

## Consequências

- Das dezesseis casas com votação nominal no site, dez passam a ter a ementa. Nas outras seis, a descrição já é a ementa ou o assunto.
- No piloto municipal, a votação de emenda passa a dizer o projeto: "Projeto de Lei Complementar nº 4 de 2022", com "Emenda nº 19" na descrição.
- A coleta pede 150 consultas às cinco assembleias na primeira vez, e 111 ao piloto municipal. Depois, renova só o ano corrente, uma vez por semana, e o número novo.
- As listas das sete casas passam de 73 para cerca de 340 KB, somando todos os anos. A maior de um ano tem 56 KB.
- A sigla do projeto de lei complementar é `PLP` na Câmara e no Senado e `PLC` nas outras casas.
- A busca pelo número fica precisa. Na ALESP, `PL 2/2025` trazia 122 votações, e só uma era a certa.

## Verificação

Em 2026-12-22, com a API real e pastas isoladas:

- As 150 consultas acharam a matéria das 4.271 votações das cinco assembleias. Cada ementa e cada endereço foram comparados com uma leitura feita em outra linguagem, sem diferença. A segunda execução não pediu nada.
- A ALEAC e a ALEPI foram coletadas do começo ao fim: 202 de 202 votações com a matéria.
- No piloto municipal, têm matéria 1.052 das 1.053 votações do cache local, 230 delas de emenda ou substitutivo. Na primeira versão, a conferência com os arquivos brutos achou duas votações com a ementa de outra "Emenda nº 19". Daí saiu a regra do item 4.
- Na ALEPA, 198 de 198, com tipo, número, ano e ementa iguais aos da página da fonte.
- Sobre os mesmos dados brutos, o código de antes e o novo só diferem na proposição e na descrição de 7.513 votos em emendas do piloto municipal.
- 21 buscas em dez casas deram a mesma contagem que uma conta feita em outra linguagem. Na Câmara e no Senado, nenhuma sigla que a regra anterior reconhecia se perdeu.
- Testes do ETL: 705. Site com 47 testes unitários. Navegador: 197 testes no Chromium e 296 no Firefox, no Safari e no iPhone emulados, um pulado em cada grupo, nenhuma falha.

## Alternativas consideradas

- Pedir a lista inteira de matérias de cada casa: descartado. Seriam 436 páginas nas cinco assembleias, contra 150 consultas.
- Pedir a matéria junto com o voto (`expand=materia`): descartado. A API só atende em quatro das seis casas.
- Mostrar a ementa da própria emenda: descartado. Ela não diz o assunto: "Altere-se o art. 6º e os parágrafos 1º e 2º".

## Limitações

- Uma emenda votada no piloto municipal está anexada a dois projetos e fica sem ementa.
- A ementa do veto é a que a casa escreve. Na ALPB, na ALERO e na ALEAM, ela quase sempre cita o projeto vetado e o assunto. Na ALEAC, é a mensagem do governador à Assembleia.
- Na ALEPI, o projeto do governo tem numeração própria. A busca por `PLC 6/2026` traz o do governo e o de deputado, e o nome de cada um diz qual é.
- A mensagem de veto da ALESC, da ALRN e da ALRS já citava o projeto na descrição. Ela também passa a responder pela sigla.
