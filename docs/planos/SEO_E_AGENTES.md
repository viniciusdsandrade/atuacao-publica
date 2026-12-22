# Plano: ser encontrado pela busca e por agentes

Plano da etapa de front-end, escrito em 2026-12-22.
O nome do recurso é SEO: otimização para mecanismos de busca.
Para respostas de IA e agentes, o nome corrente é GEO ou AEO.
A decisão de arquitetura está no ADR-0165.
A Fase 1 foi executada em 2026-12-22. O estado está em `docs/ROADMAP.md`.

## Objetivo

1. Quem busca o nome de um político no Google ou no Bing encontra a página dele no site.
2. Um agente de IA que abre uma página do site lê o conteúdo sem executar JavaScript.
3. Um link colado no WhatsApp, no direct ou numa rede mostra o nome da página, e não uma prévia genérica.

## Diagnóstico em 2026-12-22

Medido no site no ar e no código do commit `b977734`.

| # | Achado | Efeito |
|---|---|---|
| 1 | Todas as rotas ficam depois de `#` (`/#/politico/{id}`) | O que vem depois de `#` não chega ao servidor. Para a busca, o site inteiro é um endereço só. Os 3.095 perfis não são indexáveis. |
| 2 | O servidor entrega só "Carregando o site..." | Os robôs de IA baixam o HTML e não executam JavaScript. Eles não leem nada. |
| 3 | Título e descrição iguais em todo o HTML servido | Sem JavaScript, toda página se chama "Atuação Pública". |
| 4 | `sitemap.xml`, `robots.txt` e `llms.txt` respondem 404 | A busca não recebe a lista de páginas. |
| 5 | Sem `canonical`, sem imagem de prévia e sem dados estruturados | Link compartilhado sai sem imagem. A busca não sabe qual endereço é o principal. |
| 6 | O site fica em subpasta de um domínio compartilhado | O `robots.txt` só vale na raiz do domínio. Sem domínio próprio, ele não é lido. |

O que já está bom e fica como está:

- HTTPS com HSTS.
- Acessibilidade WCAG 2.1 AA, testada no CI.
- HTML semântico, com títulos, rótulos e navegação por teclado.
- Carga inicial de 128 kB transferidos.
- Nenhum cookie, rastreador ou chamada a terceiros.
- Dados abertos em JSON e CSV, com licença CC BY 4.0.

## Restrições mantidas

- Site estático, sem servidor de aplicação e sem banco de dados.
- Sem a renderização de servidor do Angular. As páginas são geradas por um script de Node, sem dependência nova.
- Nenhum texto gerado por IA sobre político. Título e descrição são modelos fixos, preenchidos com dados da fonte.
- Nenhum dado pessoal do mantenedor no repositório. O endereço público do site vem de variável de ambiente.
- A CSP continua `default-src 'self'`.

## Fase 1: executada nesta etapa

### 1.1 Endereços sem `#`

- O roteador passa a usar o caminho: `/politico/{id}` no lugar de `/#/politico/{id}`.
- O link antigo continua valendo. O `arranque.js` troca `#/caminho` por `/caminho` antes de o site iniciar. O destino só vale dentro do próprio site.
- O `404.html` é a casca do site. Rota sem arquivo próprio abre por ele, como hoje, e o site assume.
- Limite conhecido: no GitHub Pages, a rota sem arquivo responde com status 404. Ela funciona para a pessoa, mas não entra na busca.

### 1.2 Páginas estáticas, geradas na publicação

Um script roda depois do build, lê os JSON publicados e grava um HTML por página.
Cada HTML é a casca do site com cabeçalho próprio e o conteúdo dentro de `<app-root>`.
Sem JavaScript, a pessoa e o robô leem o resumo. Com JavaScript, o site assume a mesma página.

| Página | Arquivo | Conteúdo sem JavaScript |
|---|---|---|
| Início | `index.html` | o que o site tem e os links das seções |
| Perfil (um por político) | `politico/{id}.html` | nome, cargo, partido, situação, mandatos, contagem de cada bloco, links oficiais e o JSON |
| Casas legislativas (uma por casa) | `casas/{casa}.html` | quem exerce o cargo hoje, com link para cada perfil |
| Votações | `votacoes.html` | casas, anos e totais |
| Emendas por município | `emendas.html` | valores por ano do orçamento |
| Fornecedores | `fornecedores.html` | casas que publicam o CNPJ e totais |
| Eleitos em 2026 | `eleitos/2026.html` | quem foi eleito, por cargo, com link para cada perfil |
| Dados abertos | `dados-abertos.html` | arquivos, licença e citação |
| Estado das coletas | `estado.html` | data da última execução e situação das coletas |
| Documentos | `metodologia.html`, `fontes.html`, `politica-editorial.html`, `contribuir.html` | o texto do documento |

### 1.3 Cabeçalho de cada página

- `<title>` próprio, com o nome da pessoa e o que a página tem.
- `<meta name="description">` próprio.
- `<link rel="canonical">` com o endereço principal.
- Open Graph e cartão do Twitter, com imagem.
- JSON-LD: `WebSite` no início, `WebPage` com `Person` no perfil, `BreadcrumbList` nas páginas internas e `Dataset` nos dados abertos.
- `noindex` em "Lado a lado" e "Acompanhados": dependem da escolha de cada visitante.

### 1.4 Metadados acompanham a navegação

- Ao trocar de página dentro do site, o `canonical`, a descrição e o Open Graph mudam junto.
- Motivo: o compartilhar do navegador usa o `canonical`. Parado, ele mandaria o endereço da página anterior.
- O título do site e o do HTML estático saem da mesma função.
- Com filtro no endereço, o `canonical` sai: quem compartilha leva o endereço que está vendo.
- O `arranque.js` pede o arquivo do perfil em paralelo com o código do site, como já fazia com o índice.

### 1.5 Arquivos para a busca e para agentes

- `sitemap.xml`: todas as páginas estáticas, com a data da última publicação.
- `robots.txt`: libera tudo e aponta o sitemap. Só passa a valer com o domínio próprio.
- `llms.txt`: o que é o site, as páginas principais e como ler os JSON. É barato, mas o efeito medido é pequeno.
- Em cada perfil, `<link rel="alternate" type="application/json">` aponta o JSON do perfil.

### 1.6 Imagem de prévia, ícones e manifesto

- Cartão de 1200 × 630 com o logotipo e o nome do site.
- Ícones de 180, 192 e 512 pixels e `manifest.webmanifest`.

### 1.7 Verificação de propriedade

- As variáveis `VERIFICACAO_GOOGLE` e `VERIFICACAO_BING` do repositório viram as meta tags pedidas pelo Search Console e pelo Bing.
- Sem as variáveis, nada é escrito.
- As tags entram só na página inicial.

### 1.8 Testes

- Unitários do gerador: escape de HTML, escape do JSON-LD, endereços, título e descrição, identificador que não serve de nome de arquivo.
- E2E: o HTML servido traz o nome antes do JavaScript, o link antigo com `#` chega à página certa, a rota sem arquivo responde 404 e abre no site.
- E2E: as páginas estáticas passam na auditoria de acessibilidade sem o código do site, nos dois temas.
- O servidor dos testes passa a imitar o GitHub Pages: arquivo, depois `.html`, depois `404.html`.

### 1.9 Publicação

- O workflow `dados` gera as páginas depois do build e antes do envio ao Pages.
- A URL pública vem da variável `URL_DO_SITE`. Sem ela, vale o endereço do GitHub Pages, montado a partir do repositório.

## Fase 2: depois do deploy novo

Dependem de espaço e de domínio. O artefato de hoje tem 476 MB compactado, e o GitHub Pages recomenda até 1 GB.

1. Domínio próprio. É a maior alavanca que falta: `robots.txt` na raiz, propriedade de domínio no Search Console e endereço curto.
2. Página estática por votação: são 26.903.
3. Página estática por município nas emendas: são 5.597 lugares. "Emendas [cidade]" é busca frequente.
4. Página estática por fornecedor: são 78.276. Só com hospedagem que comporte.
5. Páginas por estado e por cargo: "deputados federais de [estado]".
6. Cartão de prévia por perfil, com o nome da pessoa.
7. IndexNow, para avisar o Bing a cada publicação.

## Fase 3: com servidor de borda

1. Cabeçalhos HTTP de verdade: a CSP sai da meta tag.
2. Markdown por negociação de conteúdo, para agentes.
3. Servidor MCP só de leitura sobre os JSON publicados.

Estes itens entram no plano de segurança do deploy (`docs/planos/SEGURANCA_DO_DEPLOY.md`).

## Passos do mantenedor

Só o dono da conta pode fazer. A ordem importa.

1. **Decidir o domínio** antes de divulgar. Link publicado não se troca.
2. **Search Console:** criar a propriedade de prefixo de URL com o endereço do site. Escolher a verificação por tag HTML. Gravar o código na variável `VERIFICACAO_GOOGLE` e rodar o workflow `dados`.
3. **Enviar o sitemap** no Search Console: `sitemap.xml`.
4. **Bing Webmaster Tools:** importar do Search Console ou gravar o código em `VERIFICACAO_BING`.
5. **Inspeção de URL** no Search Console, com a página inicial e um perfil, para ver o HTML que o Google leu.

Passo a passo em `docs/MAINTAINER_CHECKLIST.md`.

## Como conferir depois do deploy

1. `curl` de um perfil: o HTML traz o nome, o `canonical` e o JSON-LD.
2. `sitemap.xml` lista os perfis.
3. Um link antigo com `#` abre a página certa.
4. Um link de perfil colado numa conversa mostra o nome da pessoa.
5. O teste de resultados avançados do Google lê o JSON-LD sem erro.

## Limites e riscos

- Indexar leva de dias a semanas. Posição na busca não se garante.
- O conteúdo estático pisca ao dar lugar ao site. O resumo usa a mesma estrutura, para a troca ser discreta.
- O arquivo `{id}.html` servido em `/{id}` é comportamento do GitHub Pages e do Cloudflare Pages. Outra hospedagem pede conferência.
- Página estática aumenta o artefato em cerca de 30 MB.
- Os robôs de IA mudam de comportamento sem aviso. O que vale hoje foi medido por terceiros, não pelos fornecedores.

## Fontes consultadas

- Google Search Central, "Understand the JavaScript SEO basics": <https://developers.google.com/search/docs/crawling-indexing/javascript/javascript-seo-basics>
- Google Search Central, "AI features and your website": <https://developers.google.com/search/docs/appearance/ai-features>
- Google Search Central, dados estruturados de `Dataset`: <https://developers.google.com/search/docs/appearance/structured-data/dataset>
- GitHub Docs, limites do GitHub Pages: <https://docs.github.com/en/pages/getting-started-with-github-pages/github-pages-limits>
- Vercel, "The rise of the AI crawler" (robôs de IA não executam JavaScript): <https://vercel.com/blog/the-rise-of-the-ai-crawler>
- Ahrefs, estudo sobre `llms.txt`: <https://ahrefs.com/blog/llmstxt-study/>
