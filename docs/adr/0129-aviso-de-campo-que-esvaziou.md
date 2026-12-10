# ADR-0129: Aviso de campo que esvaziou

- **Status**: Aceita
- **Data**: 2026-12-10

## Contexto

De 2026-12-05 a 2026-12-08, a situação sumiu de quase todas as proposições da ALMT no site, e nenhum aviso saiu (ADR-0124).
A contagem de proposições não mudou até 2026-12-09. Só então o aviso de bloco que encolheu (ADR-0117) abriu a issue #32.

O frescor do dado (ADR-0117) mede, por fonte e bloco, a data mais nova, as datas impossíveis, os nomes sem perfil e a contagem de registros. Ele não mede se os campos de cada registro vêm preenchidos.

## Decisão

1. O publish conta, por fonte e bloco, os registros com cada campo preenchido. Vazio é o campo ausente, nulo, o texto só com espaço e a lista ou o objeto sem item.
2. A contagem vai para `_meta/frescor.json`, em `preenchidos`, ao lado das contagens que já estavam lá.
3. O aviso `campo_esvaziou` sai quando a parcela dos registros com o campo fica abaixo de quatro quintos da parcela da publicação anterior. A conta é pela parcela, e não pela contagem: o bloco que ganha registros sem o campo também avisa, e o que encolhe com a mesma parcela não avisa.
4. O campo só conta com pelo menos 100 registros preenchidos na publicação anterior, como no aviso de bloco que encolheu.
5. Os campos que esvaziaram vão para `campos_esvaziados`, com as contagens de antes e de agora.
6. O alerta abre uma issue por fonte e bloco, com a data da publicação no título, como no bloco que encolheu. A issue não fecha sozinha: na publicação seguinte, a base já é a do campo vazio.
7. O aviso não bloqueia a publicação.

## Consequências

- O caso da ALMT teria aberto issue na publicação de 2026-12-05.
- Ensaio de `publish` em 2026-12-10, sobre os dados locais de 2026-11-28. O primeiro grava a base: 81 blocos, todos com os campos preenchidos, e nenhum aviso novo. No segundo, com a situação apagada em 10.980 das 11.205 proposições da ALMT que a tinham, o único aviso novo é o da ALMT: `situacao`, de 11.181 para 225 registros preenchidos.
- `frescor.json` cresce com a contagem por campo.

## Limitações

- A primeira publicação com este ADR não avisa: o arquivo anterior não tem os campos preenchidos.
- O campo que esvazia aos poucos, menos de um quinto por publicação, não avisa.
- O aviso compara só com a publicação anterior. Se uma publicação falhar, a comparação é com a última que saiu.
- Só os blocos com data, os do frescor, são contados.
- O campo novo, que a publicação anterior não tinha, não entra na comparação até a publicação seguinte.
- Não validado: o ruído entre duas publicações reais seguidas. O ensaio comparou os mesmos dados duas vezes. A variação normal de um campo entre dois dias pode abrir issue, e a issue aponta qual campo.
