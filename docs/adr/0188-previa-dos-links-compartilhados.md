# ADR-0188: página própria para o link compartilhado mostrar prévia

- Estado: aceito
- Data: 2026-12-24

## Contexto

O link de uma votação, de um município ou dos votos de uma pessoa não tinha arquivo (ADR-0165). O servidor respondia 404, e o aplicativo de mensagem não mostrava título nem descrição. São os links que mais se mandam numa conversa.

O GitHub Pages aceita até 1 GB por site. Só os dados já passam de 600 MB.

## Decisão

1. **O gerador grava uma página curta** para cada votação, cada lugar das emendas, cada município de "Quem me representa", a lista de todos os votos de cada pessoa, o apoio a emendas de cada pessoa e a página dos três tipos de emenda.
2. **A página curta não tem cabeçalho nem rodapé.** Leva título, descrição e endereço canônico. O site, ao iniciar, troca o conteúdo como nas outras.
3. **O título é o que o site escreve depois.** A descrição é um modelo fixo, com a descrição da fonte, cortada em 220 caracteres, ou com contagens. Nenhuma frase é redigida caso a caso.
4. **A imagem é a mesma do site.** Imagem própria por página não cabe no limite.
5. **O município sem prefeito e vereadores no site não os promete** na descrição.
6. **As páginas entram no mapa do site.** O gerador avisa quando ele passar de 45 mil endereços.

## Consequências

- Com o dado de 2026-12-24: 34.217 arquivos e 128 MB de HTML, ante 32 MB antes. O site fica perto de 750 MB, abaixo do alerta de 900 MB.
- O mapa do site tem 34.209 endereços. O limite de um arquivo é 50 mil.
- A emenda, o fornecedor, o ano de um bloco e o balanço do mandato continuam sem arquivo.

## Verificação

- Teste do gerador: título, descrição, texto da fonte escapado e identificador inesperado recusado.
- Teste E2E: o link de uma votação responde 200 com o título dela, e o site abre a página.
- Geração com o dado real, medida acima.

## Alternativas consideradas

- **Imagem por votação e por cidade.** Dezenas de milhares de imagens passam do limite do GitHub Pages.
- **Domínio e servidor próprios.** Gerariam a prévia na hora, com custo mensal. Fica para o mantenedor decidir.

## Limitações

- A prévia não foi conferida dentro de cada aplicativo de mensagem. Cada um decide o que mostra e guarda em cache.
- As votações crescem a cada ano. Quando o mapa do site ou o limite apertarem, é preciso dividir ou cortar.
