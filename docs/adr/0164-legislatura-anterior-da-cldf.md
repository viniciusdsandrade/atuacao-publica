# ADR-0164: Mandato na legislatura anterior da CLDF

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0026

## Contexto

Doze deputados distritais têm proposições de 2022 no perfil, e o bloco de mandatos só trazia a legislatura de 2023.
Em 2026-11-13 a limitação ficou: a página da legislatura anterior era uma lista de nomes, sem o período de exercício de ninguém.
O portal refeito mudou isso. A busca por legislatura lista quem passou pela 8ª, e a ficha de cada pessoa tem o histórico de substituição por suplente, com as datas.

## Decisão

1. **Quem tem perfil e foi titular na 8ª legislatura ganha esse mandato**, de 2019-01-01 a 2022-12-31, como "Encerrado". A fonte é a ficha da pessoa naquela legislatura.
2. **O período em que o suplente exerceu aparece na condição**, como a ficha escreve: "Titular; suplente em exercício de 15/12/2021 a 31/05/2022".
3. **O suplente fica sem o mandato.** A lista traz três deles como se tivessem o mandato inteiro, sem período. O TSE os dá como suplentes em 2018. Só um tem perfil hoje.
4. **Sem a ficha, o mandato não sai**: não dá para saber se houve substituição.
5. **Não entram pessoas novas.** Quem só esteve na 8ª legislatura segue fora do site.

## Verificação

- Ensaio com o portal real, em 2026-12-22: 12 dos 24 perfis ganham o mandato. São os mesmos 12 que têm proposições de 2022.
- Os 12 constam como eleitos para deputado distrital no arquivo do TSE de 2018.
- Testes do período do suplente, da ficha de suplente e da página sem os dados.

## Limitações

- O portal dá a legislatura em anos, "2019 - 2022". As datas são as do começo e do fim desse período, como já é na 9ª.
- As quatro substituições que o portal informa terminam em 31/05/2022. A coincidência sugere uma data de carga do sistema. O site repete a fonte, e isso não foi conferido no Diário da Câmara Legislativa.
