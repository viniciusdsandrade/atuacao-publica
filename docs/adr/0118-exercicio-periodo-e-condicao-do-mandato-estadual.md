# ADR-0118: Exercício, período e condição do mandato estadual

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ensaio da virada (ADR-0104 a ADR-0106) deixou sem investigar quatro casas com mais deputados em exercício que cadeiras: AL (33 de 27), CE (53 de 46), MA (43 de 42) e TO (25 de 24).
A conferência nas fontes, em 2026-12-03, achou três causas, e dois defeitos vizinhos no mesmo bloco.

- **ALECE e ALEMA**: a listagem da casa traz também os licenciados, com marca própria. Na ALECE, o cartão tem a classe `licenciado`. Na ALEMA, há a seção "Deputados licenciados". Os adaptadores liam todos como em exercício.
- **ALEAL**: o SAPL mantém aberto o mandato de seis pessoas que a página da legislatura do portal não lista entre os que exercem o mandato: três titulares e três suplentes. Um dos titulares está no fim da página, entre os "eleitos mas que não estão exercendo o mandato", com a nota da renúncia. Os outros cinco não aparecem na página. O portal lista 27, com o id do SAPL de cada um.
- **ALETO**: o SAPL mantém aberto o mandato de um suplente. A página de deputados do portal lista 24, e os 24 casam pelo nome parlamentar do SAPL.
- **ALESP**: a API dá o início e o término de cada mandato. O adaptador publicava a legislatura inteira, com a situação "Exercício", para todo mundo. Quem saiu em 2024 aparecia com mandato até 2027, e o suplente que assumiu duas vezes tinha o mesmo mandato repetido.
- **Condição**: catorze adaptadores escreviam "Titular" em todo deputado em exercício, sem dado na fonte. O da ALECE fazia o mesmo, embora a página separe os suplentes. Pelo resultado do TSE de 2022, 48 desses deputados foram eleitos suplentes: 37 nas catorze casas e 11 na ALECE.

## Decisão

1. Quem a listagem marca como licenciado não está em exercício. A situação é "Fora de exercício (licença)". A marca vem da listagem a cada leitura, e some quando a fonte a tira.
2. Na ALEAL e na ALETO, o mandato aberto no SAPL não basta: em exercício é quem também está na lista do portal. A lista só vale inteira: se um nome ou id dela não tem mandato aberto no SAPL, ou se ela tem menos da metade dos que têm, vale o SAPL, e a coleta fica parcial no grupo `listagem`, que abre issue na primeira execução.
3. Da página do portal, o cache guarda só o id ou o nome de cada deputado. A página da ALETO tem telefone e e-mail.
4. Na ALESP, o mandato tem o período que a fonte dá. Terminado, sai como "Fim de mandato". Sem a data na fonte, vale o período da legislatura.
5. A condição do mandato fica vazia quando a fonte não a diz, como no piloto municipal (ADR-0065, decisão 7). Ela continua nas casas em que a fonte diz: SAPL, ALESC, ALMG e ALECE. Na ALECE, quem está na seção "Suplentes em Exercício" é suplente, e os demais são titulares.

## Consequências

- Em exercício, no ensaio com a cópia local de 2026-12-04: AL de 33 para 27, CE de 53 para 46, MA de 43 para 41 e TO de 25 para 24. As quatro casas ficam com até uma pessoa por cadeira. O site publicado no mesmo dia tinha os números de antes.
- A ALEMA fica com 41 de 42: a cadeira de um licenciado não aparece com suplente na listagem.
- Quem saiu de exercício e foi eleito em 2026 aparece como eleito, com a licença ou a saída no mandato atual: quatro na ALECE e um na ALEAL.
- Na ALESP, 116 mandatos passam a "Fim de mandato": 104 da legislatura anterior, que saíam como em exercício, e 12 de 11 pessoas que saíram na atual.
- O licenciado segue na coleta como quem saiu há menos de um ano (ADR-0114).

## Limitações

- A data da licença, da saída e da posse do suplente não está nas listagens. Os mandatos dessas casas seguem com o período da legislatura.
- Se o portal tirar da página da ALEAL o título dos que não exercem o mandato, eles voltam a valer como em exercício.
- A condição sai da seção em que a pessoa está hoje. O suplente efetivado, se a ALECE o mudar de seção, passa a titular no mandato inteiro.

## Alternativas consideradas

- **Encerrar o mandato pela última proposição do autor**: descartada. Ela confirma a saída, mas não dá a data, e quem está no cargo pode passar meses sem apresentar proposição.
- **Trocar o SAPL pelo portal em AL e TO**: descartada. O SAPL tem a filiação, a Mesa e as proposições.
- **Marcar suplente pelo resultado do TSE**: descartada. O suplente pode ter sido efetivado, e o TSE não registra isso. O resultado da eleição já aparece na candidatura.
- **Limitar pelo número de cadeiras**: descartada. A conta não diz quem está a mais.
