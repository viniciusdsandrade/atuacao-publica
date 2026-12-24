# ADR-0185: Quem me representa

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0056

## Contexto

O site abre pelo nome da pessoa, pelo cargo ou pelo estado. Quem não sabe o nome de quem o representa precisa montar a lista: filtrar o estado e depois cada cargo.
O município só serve de busca nas emendas.
Os dados já estão no índice: quem está em exercício, por cargo, estado e município.

## Decisão

1. **A página `/representantes` recebe o município ou o estado**, e `/representantes/{lugar}` mostra quem está no cargo hoje. O endereço do lugar é o mesmo das emendas: `sp-campinas`, `sp`.
2. **A ordem vai do mais perto ao mais longe**: município, estado, Congresso Nacional e Presidência da República. Dentro de cada cargo, a ordem é alfabética.
3. **Só entra quem está em exercício.** A página não diz quem vai tomar posse. Ela leva à lista dos eleitos.
4. **A página explica o voto pelo estado.** Senador e deputado são eleitos pelo estado inteiro, e o site não diz que um deles é "da cidade".
5. **O Distrito Federal não tem a parte municipal.** Ele não se divide em municípios (Constituição, art. 32).
6. **O município sem dado no site aparece com essa frase.** Hoje o site tem prefeitura e câmara de quatro municípios.
7. **Cargo sem ninguém também aparece.** Na chefia do governo, a página diz quem saiu por último e a situação dele, como está no perfil. É o caso do Rio de Janeiro.
8. **O município leva às emendas dele**, com a quantidade e sem comparação com outro lugar.
9. **Os 27 estados têm HTML próprio**, e entram no mapa do site. O município não tem: são 5.570, e o espaço da publicação é limitado.

## Consequências

- Não há coleta nem arquivo novo. A lista de lugares vem do índice das emendas.
- A regra fica em `web/src/app/representantes.ts`, usada pelo site e pelo gerador do HTML.

## Alternativas consideradas

- Pedir a localização do aparelho: descartado. O site não precisa saber onde a pessoa está.
- Mostrar os deputados mais votados em cada município: descartado por ora. Exige a votação por seção do TSE e um desenho que não vire ranking.
- Sugerir a pessoa certa para cada problema: descartado. Seria juízo do site.
- Página só com a lista já filtrada por estado: descartado. Ela não junta município, estado e país.

## Limitações

- Prefeito e vereador só existem em quatro municípios.
- O município que nunca recebeu emenda individual desde 2019 não aparece na busca. O estado dele aparece.
- Fernando de Noronha, distrito de Pernambuco, não está na lista de lugares. Vale a página do estado.
