# ADR-0165: Uma página HTML por endereço, para a busca e para agentes

- **Status**: Aceita
- **Data**: 2026-12-22
- **Reavalia**: a alternativa de pré-renderização descartada no ADR-0001.

## Contexto

O site tinha um endereço só para quem não executa JavaScript.

- Toda rota ficava depois de `#` (`/#/politico/{id}`). O que vem depois de `#` não chega ao servidor.
- O servidor entregava a mesma casca em todo pedido, com o texto "Carregando o site...".
- Título e descrição eram os mesmos em todas as páginas.
- Não havia mapa do site, endereço canônico, imagem de prévia nem dados estruturados.

O efeito: a busca via uma página só, e os mais de 3 mil perfis não entravam nela.
Os robôs de IA baixam o HTML e, em geral, não executam JavaScript. Eles não liam nada.
Um link colado numa conversa mostrava só o nome do site.

O ADR-0001 descartou a pré-renderização porque a prova de conceito vetava SSR.
O site saiu da prova de conceito. O veto ao SSR do Angular continua: ele pede servidor ou um build bem mais pesado.

## Decisão

1. **As rotas saem do `#` e vão para o caminho.** O perfil passa a ser `/politico/{id}`.
2. **O link antigo continua valendo.** O `arranque.js` troca `#/caminho` por `/caminho` antes de o site iniciar. O destino é montado sobre a raiz do site e só vale no mesmo servidor.
3. **Um gerador grava um HTML por página, depois do build.** Fica em `web/paginas`, roda no Node sem compilar e sem dependência nova. Ele lê o `index.html` do build e os JSON publicados.
4. **Cada HTML é a casca do site com cabeçalho e conteúdo próprios.** O `<head>` leva título, descrição, endereço canônico, Open Graph e dados estruturados. O `<app-root>` leva um resumo da página, com as classes da folha de estilo do site.
5. **O site assume a página quando inicia.** O Angular troca o resumo pela página completa. Não há hidratação.
6. **Têm página própria:** a inicial, cada perfil, cada casa legislativa, votações, emendas, fornecedores, eleitos de 2026, dados abertos, estado das coletas e os quatro documentos.
7. **`404.html` é a casca do site.** O GitHub Pages a entrega em todo endereço sem arquivo próprio, e o site abre a página pedida.
8. **O gerador também grava `sitemap.xml`, `robots.txt` e `llms.txt`.**
9. **Título e descrição saem de uma função só** (`web/src/app/metadados.ts`), usada pelo site e pelo gerador. O título servido é o mesmo que o site escreve depois.
10. **O site mantém o `<head>` em dia ao trocar de página.** Endereço canônico, `og:url`, descrição e `noindex` acompanham a rota. Os dados estruturados da página de chegada saem.
11. **O endereço público vem da variável `URL_DO_SITE`.** O código não fixa domínio. Sem a variável, o workflow monta o endereço do GitHub Pages do repositório.
12. **O arranque adianta o arquivo do perfil**, como já fazia com o índice. O site usa esse pedido e não baixa o arquivo duas vezes.

### O que entra em cada página

- São resumos de fato: os rótulos e os números do site, tirados dos arquivos publicados.
- Nenhuma frase sobre uma pessoa é redigida. Título e descrição são modelos fixos, preenchidos com nome, cargo, partido, situação e contagens.
- Blocos do período do mandato sem autoria na fonte ficam fora do título e da descrição. No resumo, levam a nota de método do site.
- Só há link para página que existe como arquivo, para arquivo de dados e para página oficial.

### Dados estruturados

- Página inicial: `WebSite`, com a busca do site (`?q=`).
- Perfil: `WebPage` com `mainEntity` do tipo `Person`. Cargo e casa só entram para quem está em exercício.
- Páginas internas: `BreadcrumbList`.
- Dados abertos: `Dataset`, com a licença e os arquivos.
- O perfil não usa `ProfilePage`. A diretriz do Google reserva esse tipo para a página de quem tem vínculo com o próprio site, como autor ou usuário.

### Endereço canônico

- Página sem filtro: o canônico é o próprio endereço.
- Página com filtro no endereço (`?uf=SP`): sem canônico. O compartilhar do navegador usa o canônico, e com ele o filtro se perderia.
- "Lado a lado" e "Acompanhados": `noindex`. O conteúdo depende da escolha de cada visitante.

### Segurança do gerador

- Todo dado entra escapado. O modelo `html` escapa cada valor interpolado.
- O JSON-LD escapa `<`, `>` e `&`: nenhum texto de fonte fecha o bloco.
- Link externo só com `http` ou `https`.
- HTML cru dos documentos Markdown sai como texto.
- Identificador de perfil e de casa é conferido antes de virar nome de arquivo. Nenhum arquivo é gravado fora da pasta do site.
- A CSP não muda. Dados estruturados não são script que roda.

## Consequências

- Cada perfil tem endereço, título e descrição próprios, e a busca pode indexá-lo.
- Quem lê sem JavaScript recebe o resumo e os links para os dados.
- O link compartilhado mostra o nome da página e a imagem do site.
- O artefato publicado cresce cerca de 33 MB, em pouco mais de 3 mil arquivos.
- A publicação ganha um passo de poucos segundos.
- Os testes E2E passam a rodar sobre um servidor que resolve endereços como o GitHub Pages.

## Verificação

- Testes unitários do gerador: escape de HTML e de JSON-LD, links, título e descrição, mapa do site, identificadores fora do padrão e o comando completo.
- Testes de ponta a ponta: o HTML servido antes do JavaScript, o link antigo, o endereço sem página, o canônico ao navegar e a varredura de acessibilidade das páginas estáticas sem o site, nos dois temas.
- Conferência de tipos do gerador (`tsconfig.paginas.json`) dentro de `npm test`.

## Alternativas consideradas

- SSR ou pré-renderização do Angular: descartado. Pede dependências novas e renderiza 3 mil páginas com um navegador de servidor. O gerador faz o mesmo em segundos, com o Node.
- Manter o `#` e publicar só o mapa do site: descartado. A busca ignora o que vem depois de `#`.
- Serviço de pré-renderização para robôs: descartado. É conteúdo diferente por visitante e depende de terceiro.
- Texto corrido sobre cada pessoa: descartado pela política editorial.

## Limitações

- No GitHub Pages, o endereço sem arquivo próprio responde com status 404. Ele abre para a pessoa, mas não entra na busca. É o caso de votação, emenda, fornecedor, município e detalhe por ano.
- O `robots.txt` só vale na raiz do servidor. No endereço do GitHub Pages do repositório, que fica numa pasta, ele não é lido. O mapa do site tem de ser enviado pelo Search Console.
- A data do mapa do site (`lastmod`) é o dia da captura mais recente entre os blocos da página, e não o dia em que o conteúdo mudou.
- O resumo estático dá lugar ao site quando ele inicia. A troca é visível em conexão lenta.
- `{id}.html` servido em `/{id}` é comportamento do GitHub Pages. Outra hospedagem pede conferência.
- Entrar na busca leva de dias a semanas. Posição não se garante.
