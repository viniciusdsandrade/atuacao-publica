# ADR-0130: Identidade visual: papel, tinta e serifa

- **Status**: Aceita
- **Data**: 2026-12-11

## Contexto

O site funciona (ADR-0035, ADR-0055, ADR-0056 e ADR-0060), mas não tem cara própria.
Revisão de 2026-12-11, no Chromium, com o build do commit `a0a90cb` e os dados de 2026-11-28.

Problemas de identidade:

- Tudo está na fonte sans do sistema, sobre cinza frio, em caixas brancas com moldura e pílulas azuis.
- É a aparência de um modelo de painel administrativo. A direção "papel e tinta" do ADR-0035 não aparece na tela.
- O logotipo do ADR-0060 só aparece em 48 px, no canto do cabeçalho.

Problemas de hierarquia:

- Caixa dentro de caixa: apresentação em caixa com degradê, números em caixas, 27 estados cada um na sua caixa dentro de outra, totais de despesa em caixas cinzas e cada ano de despesa na sua caixa.
- O cabeçalho do perfil é mais uma caixa, com o mesmo peso dos blocos de dados. Em 390 px, o primeiro bloco começa em 913 px.

Defeitos de acabamento:

- No sumário lateral do perfil, a contagem fica colada ao rótulo, e não alinhada à direita. O link era `inline-flex`.
- "Mais recentes (20 de 1558)": contagem sem separador de milhar.
- Estado das coletas: 50 cartões na largura toda, com 7.241 px de altura em 1366 px. Os 4 avisos ficam no meio das 46 coletas concluídas.
- Página inicial em 1366 px: o índice "Pelo estado", ao lado do "Pelo cargo", mais alto, deixa um vazio.

Restrições mantidas:

- Neutralidade dos ADR-0012, ADR-0035, ADR-0036, ADR-0056 e ADR-0060.
- CSP `default-src 'self'` e nenhuma requisição a terceiros.
- WCAG 2.2 AA nos dois temas, `forced-colors`, `prefers-reduced-motion` e `prefers-contrast: more`.
- Alvo de toque de 32 px e texto de pelo menos 13 px.
- Rotas, parâmetros de URL, textos e papéis que o E2E usa.

## Fontes consultadas

Páginas lidas em 2026-12-11:

- [Modern Font Stacks](https://modernfontstacks.com/), domínio público (CC0): pilhas de fontes já instaladas nos sistemas.
  A pilha de transição é `Charter, 'Bitstream Charter', 'Sitka Text', Cambria, serif`.
- [web.dev, boas práticas de fontes](https://web.dev/articles/font-best-practices): fonte web pode esconder o texto por até 3 s e deslocar o layout na troca.
  A fonte mais rápida é a que não é baixada.
- [NN/g, serifa e sans em telas de alta resolução](https://www.nngroup.com/articles/serif-vs-sans-serif-fonts-hd-screens/) (2012): a diferença de leitura é pequena.
  A escolha pode seguir o tom da marca, com uma ou duas famílias.
- [NN/g, hierarquia visual](https://www.nngroup.com/articles/visual-hierarchy-ux-definition/) (2021): hierarquia por tamanho, contraste e agrupamento, com poucos tamanhos.
  Moldura e fundo só quando o espaço em branco não basta.
- [NN/g, região comum](https://www.nngroup.com/articles/common-region/): caixas demais viram ruído; moldura decorativa também.
- [NN/g, proximidade](https://www.nngroup.com/articles/gestalt-proximity/): o espaço em branco agrupa sem moldura.
- [NN/g, cartões](https://www.nngroup.com/articles/cards-component/) (2016): cartão é moldura, fundo e sombra leve, clicável por inteiro.
  Itens do mesmo tipo, para varrer, costumam funcionar melhor em lista.
- [NN/g, elementos planos](https://www.nngroup.com/articles/flat-ui-less-attention-cause-uncertainty/) (2017): sinal fraco de clique custou 22 % mais tempo e 25 % mais fixações.
- [NN/g, efeito estética e usabilidade](https://www.nngroup.com/articles/aesthetic-usability-effect/) (2024): o que é bonito parece mais fácil de usar e tolera pequenos problemas.
  Também pode esconder problemas num teste.
- [NN/g, tema escuro e claro](https://www.nngroup.com/articles/dark-mode/) (2020): o claro rende mais para a maioria.
  O escuro deve valer para o site inteiro.
- [GOV.UK Design System, escala de tipos](https://design-system.service.gov.uk/styles/type-scale/): escala curta para o uso diário (48, 36, 24, 19 e 16 px).

## Decisão

1. **A paleta clara vira papel de verdade.**
   - Fundo de papel quente (`#f5f3ee`), folhas brancas, filetes quentes (`#dcd6ca`).
   - Caixas e trilhas em tons de papel (`#f2efe8` e `#e6e1d7`).
   - Texto, destaque, aviso, foco e barra ficam no azul-tinta do ADR-0035.
   - O tema escuro fica como está.
   - Novos tokens para a faixa de tinta: `--tinta`, `--sobre-tinta`, `--sobre-tinta-2` e `--sobre-tinta-destaque`.
   - Sombras em tom quente. O cartão sobe ao passar o mouse, como sinal de clique.
2. **Títulos em serifa do sistema; interface na fonte do sistema.**
   - `--fonte-titulo: Charter, "Bitstream Charter", "Sitka Heading", "Sitka Text", Cambria, serif`.
   - Vale para `h1` a `h3`, para o nome do site e para nomes de pessoa: perfil, cartão e monograma das iniciais.
   - Vale também para os números em destaque: os do índice na página inicial, os de despesa e os de emendas.
   - Corpo, controles, tabelas, rótulos e contagens seguem na fonte do sistema.
   - Nenhum arquivo de fonte é baixado. Onde não há Charter, Sitka nem Cambria, entra a serifa padrão do sistema.
   - O rótulo de seção fica na fonte do sistema mesmo quando é título, com espaçamento de 0,06 em.
3. **Cabeçalho e rodapé de jornal.**
   - Filete de tinta de 4 px no alto, cabeçalho sobre o papel e nome do site em serifa.
   - A barra do navegador acompanha o papel: `theme-color` `#f5f3ee` no claro e `#0e1317` no escuro.
   - Rodapé em faixa de tinta nos dois temas, com marca, links e anel de foco claros.
4. **Menos caixas.**
   - Apresentação da página inicial sem caixa e sem degradê.
   - No computador, a marca do ADR-0060 em tamanho grande, à direita, num tom mais baixo que o do cabeçalho.
   - Os três números do índice viram a legenda da marca, entre filetes. No celular, ficam numa linha.
   - Cabeçalho do perfil sem caixa, fechado por um filete. Os blocos de dados seguem em folhas brancas.
   - Números de despesa e de emendas em linha, entre filetes, sem caixa cinza.
   - Anos de despesa numa lista só, com filetes entre os anos.
   - Sumários do perfil e dos documentos na margem, sem caixa.
5. **Índice de livro no ponto de partida.**
   - Cada porta de entrada é uma linha: nome, pontilhado e contagem. Nenhuma porta tem moldura.
   - Estados em colunas de jornal: 2 no celular, 3 a partir de 40 rem e 4 a partir de 64 rem.
   - A leitura desce cada coluna, na ordem do HTML. Teclado e leitor de tela seguem a mesma ordem alfabética.
   - "Pelo cargo" ocupa a largura toda, com uma coluna por esfera a partir de 48 rem.
   - A linha tem 44 px no toque e 36 px com mouse.
   - O sumário do perfil ganha o mesmo pontilhado, com a contagem alinhada à direita.
6. **Estado das coletas em dois grupos.**
   - Primeiro "Coletas com aviso", em cartões com selo, frase e mensagem do ETL.
   - Depois "Coletas concluídas", em lista compacta de colunas, com nome, código e data.
   - Título de grupo em `h2` e de fonte em `h3`.
   - Dentro de cada grupo, a ordem é a da execução do ETL, como antes.
7. **Acabamento.**
   - Contagem de "Mais recentes" com separador de milhar.
   - Liderança em linha corrida dentro da pílula. O rótulo em negrito não quebra mais sozinho.
   - No celular, selos e lideranças do perfil usam a largura toda, embaixo do avatar.
   - O "R$" dos números em destaque vai menor, na fonte do sistema.
     A Charter desenha o espaço inquebrável com o dobro da largura do espaço comum.
   - Em 320 px, o nome do site fica em 17 px, para caber na linha do botão "Menu".

### Neutralidade

- A paleta continua única. Nenhuma cor nova identifica partido, cargo, situação ou voto.
- A faixa de tinta é azul-escuro, o mesmo matiz do destaque. Nenhum vermelho; nenhum verde com amarelo.
- A marca grande é o desenho do ADR-0060: 27 pontos iguais, de uma cor, sem ponto destacado e sem arco parcial.
- Os índices seguem em ordem alfabética (estados) e institucional (cargos). Todas as portas têm o mesmo tamanho.
- O estado das coletas agrupa por situação da coleta. Nenhum político entra nessa ordem.

### O que este ADR revê

- ADR-0012 e ADR-0035, tipografia: a fonte do sistema passa a valer para corpo e interface.
  Títulos, nomes e números em destaque usam uma serifa, também do sistema. Segue sem fonte web.
- ADR-0035, paleta: fundo, superfícies e bordas do tema claro passam de cinza frio a papel.
  O passo entre folha e papel cai de 1,13:1 para 1,11:1. A moldura e a sombra marcam a folha.
- ADR-0035, rótulo de seção: espaçamento de 0,04 em para 0,06 em.
- ADR-0035, página inicial: a apresentação perde a caixa e o degradê.
- ADR-0056: as portas deixam de ser caixas em grade e viram linhas de índice. "Pelo estado" e "Pelo cargo" deixam de ficar lado a lado.
- ADR-0060: o nome do site passa à serifa. No rodapé, a marca vai a 42 × 28 px, na cor clara da faixa.
  A partir de 64 rem, a marca grande entra na página inicial.

## Alternativas consideradas

- **Fonte web de código aberto, empacotada no site**: descartada. São arquivos a mais e texto escondido ou trocado na carga (web.dev). O ADR-0012 pede o mínimo.
- **Serifa também no corpo**: descartada. Tabelas e números densos leem melhor na fonte do sistema. No Windows, a serifa de corpo varia entre Sitka e Cambria.
- **Outra cor de marca**: descartada. O azul-tinta é neutro no cenário político brasileiro (ADR-0035) e tem contraste conferido.
- **Tema escuro em sépia**: descartada. Muda a leitura noturna sem ganho de identidade.
- **Portas em caixas, só com cor nova**: descartada. As 27 caixas eram o maior ruído da página (NN/g, região comum).
- **Estado das coletas em grade de cartões iguais**: descartada. Continua misturando aviso e coleta concluída.
- **Marca grande também no celular**: descartada. Empurraria a busca para baixo da primeira tela.

## Consequências

Medidas no Chromium, tema claro, com os dados de 2026-11-28 nas duas versões.
Antes: build do commit `a0a90cb`. Depois: build com este ADR.

| Medida | Antes | Depois |
|---|---|---|
| Altura do estado das coletas em 1366 px | 7.241 px | 2.770 px |
| Altura do estado das coletas em 390 px | 9.636 px | 6.390 px |
| Altura da página inicial em 1366 px | 1.779 px | 1.713 px |
| Altura da página inicial em 390 px | 3.164 px | 3.024 px |
| Topo do campo de busca em 1366 px | 331 px | 330 px |
| Topo do campo de busca em 390 px | 382 px | 333 px |
| Topo do campo de busca em 320 px | 403 px | 382 px |
| Primeiro bloco do perfil de referência em 390 px | 913 px | 849 px |
| Primeiro bloco do perfil de referência em 320 px | 1.071 px | 914 px |
| Topo da contagem na lista de SP em 1366 px | 956 px | 975 px |
| Topo da contagem na lista de SP em 390 px | 1.615 px | 1.579 px |
| Altura do cabeçalho | 61 px | 65 px, com o filete de 4 px |
| CSS (bruto / transferido) | 51,88 kB / 8,74 kB | 56,93 kB / 9,53 kB |

Razões de contraste dos tokens finais (claro / escuro). Texto exige 4,5:1; controle e gráfico exigem 3:1.

| Par | Uso | Claro | Escuro |
|---|---|---|---|
| `--texto` sobre `--fundo` | corpo sobre o papel | 16,09 | 15,89 |
| `--texto` sobre `--superficie` | corpo na folha | 17,84 | 14,59 |
| `--texto-2` sobre `--fundo` | texto secundário no papel | 8,55 | 10,57 |
| `--texto-2` sobre `--superficie-2` | cabeçalho de tabela | 8,26 | 8,65 |
| `--texto-3` sobre `--fundo` | rótulo pequeno no papel | 5,77 | 7,54 |
| `--texto-3` sobre `--superficie-2` | rótulo em caixa | 5,57 | 6,17 |
| `--texto-3` sobre `--superficie-3` | rótulo sobre trilha | 4,91 | 5,25 |
| `--destaque` sobre `--fundo` | link e porta no papel | 7,86 | 9,17 |
| `--destaque` sobre `--superficie` | link na folha | 8,72 | 8,42 |
| `--destaque` sobre `--destaque-suave` | item ativo, selo, monograma | 7,11 | 6,75 |
| `--sobre-destaque` sobre `--destaque` | botão primário, chip marcado | 8,72 | 9,17 |
| `--borda-controle` sobre `--fundo` | borda de campo e chip no papel | 4,43 | 5,23 |
| `--borda-controle` sobre `--superficie` | borda de campo na folha | 4,91 | 4,80 |
| `--borda-controle` sobre `--superficie-2` | borda de campo em caixa | 4,27 | 4,28 |
| `--foco` sobre `--fundo` | anel de foco no papel | 5,81 | 8,86 |
| `--foco` sobre `--superficie` | anel de foco na folha | 6,44 | 8,14 |
| `--barra` sobre `--superficie-3` | barra sobre a trilha | 3,53 | 4,09 |
| `--sobre-tinta` sobre `--tinta` | texto e link do rodapé | 12,52 | 16,78 |
| `--sobre-tinta-2` sobre `--tinta` | texto secundário do rodapé | 8,32 | 9,46 |
| `--sobre-tinta-destaque` sobre `--tinta` | marca, hover e anel de foco do rodapé | 9,79 | 9,69 |
| `--borda` sobre `--fundo` | filete, decorativo | 1,30 | 1,62 |
| `--superficie` sobre `--fundo` | folha sobre o papel | 1,11 | 1,09 |

- Nenhum dado, rota ou parâmetro de URL muda.
- Textos novos: os títulos "Coletas com aviso" e "Coletas concluídas". A contagem de "Mais recentes" ganha separador de milhar.
- O E2E não muda.
- A paleta de impressão não muda. A marca grande não sai no papel.

## Limitações

- A serifa depende do sistema: Charter no macOS e no iOS, Sitka ou Cambria no Windows e a serifa padrão no Android e no Linux.
- Só a Charter foi vista na tela. Não validado: Sitka, Cambria, a serifa padrão de outros sistemas, Firefox, Safari, leitor de tela real e teste com pessoas.
- Na lista de SP em 1366 px, a contagem desceu 19 px. A coluna da marca é mais alta que a do título.
- Quem entra por uma porta de entrada não sente a diferença: a tela vai direto aos filtros (ADR-0056).
- O pontilhado do índice é decorativo. Com cores forçadas, ele usa a cor de texto do sistema.
