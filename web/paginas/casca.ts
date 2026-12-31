// Monta cada página estática sobre o index.html que o build do site gera (ADR-0165).
// O <head> ganha título, descrição, endereço canônico e dados estruturados da página. O <app-root> ganha o conteúdo,
// com as classes da folha de estilo do site. Quando o site inicia, ele troca esse conteúdo pela página completa.

import { CENTRO, COLCHETES, montarAssentos } from '../src/app/marca-desenho.ts';
import { NOME_DO_SITE } from '../src/app/metadados.ts';
import { Html, cru, escapar, html, jsonLd } from './html.ts';

export interface Site {
  /** Endereço público do site, com a barra no fim. */
  url: string;
  /** Data dos dados, para o rodapé: "22/12/2026". */
  atualizadoEm?: string | null;
  /** Códigos de verificação de propriedade nos buscadores, quando o mantenedor os configura. */
  verificacaoGoogle?: string | null;
  verificacaoBing?: string | null;
}

export interface Pagina {
  /** Caminho da rota: "" na página inicial, "politico/abc" no perfil. O arquivo é o caminho com ".html". */
  caminho: string;
  titulo: string;
  descricao: string;
  /** false tira a página da busca e do mapa do site. */
  indexar: boolean;
  tipo?: 'website' | 'profile';
  conteudo: Html;
  /** Dados estruturados da página (schema.org). */
  estruturados?: object[];
  /** Arquivo de dados abertos da própria página, relativo à raiz do site. Com final .gz, é JSON compactado com gzip. */
  json?: string;
  /** Dia da última mudança do conteúdo (AAAA-MM-DD), para o mapa do site. */
  modificado?: string | null;
  /** true grava só o conteúdo, sem cabeçalho e rodapé: são as páginas feitas para a prévia do link (ADR-0188). */
  curta?: boolean;
  /** Caminho da página de que esta é cópia. A cópia aponta o endereço canônico para ela e fica fora do mapa do site. */
  copiaDe?: string;
}

/** Imagem do cartão de compartilhamento (public/cartao.png). */
const CARTAO = { arquivo: 'cartao.png', largura: 1200, altura: 630, texto: 'Atuação Pública: votos, despesas e emendas de políticos, com fonte oficial em cada registro.' };

const PAGINAS_DO_SITE: ReadonlyArray<readonly [caminho: string, rotulo: string]> = [
  ['', 'Políticos'],
  ['representantes', 'Quem me representa'],
  ['votacoes', 'Votações'],
  ['emendas', 'Emendas por município'],
  ['fornecedores', 'Fornecedores'],
  ['eleitos/2026', 'Eleitos em 2026'],
  ['casas/camara-dos-deputados', 'Casas legislativas'],
  ['partidos', 'História dos partidos'],
  ['como-funciona', 'Como funciona uma votação'],
  ['comparar', 'Lado a lado'],
  ['acompanhados', 'Acompanhados'],
  ['estado', 'Estado das coletas'],
  ['contribuir', 'Contribuir'],
];

const TRANSPARENCIA: ReadonlyArray<readonly [caminho: string, rotulo: string]> = [
  ['dados-abertos', 'Dados abertos'],
  ['metodologia', 'Metodologia'],
  ['fontes', 'Fontes'],
  ['politica-editorial', 'Política editorial'],
];

/** Endereço de uma página dentro do site, relativo ao <base>. A página inicial é "./": href vazio seria a própria página. */
export function link(caminho: string): string {
  return caminho || './';
}

/** O mesmo desenho de src/app/marca.ts (ADR-0060). */
const LOGOTIPO = cru(
  `<svg class="marca-logo" viewBox="0 0 48 32" aria-hidden="true" focusable="false"><path d="${COLCHETES}"/>` +
    montarAssentos()
      .map((a) => `<circle cx="${a.x}" cy="${a.y}" r="1.7"/>`)
      .join('') +
    `<circle cx="${CENTRO.x}" cy="${CENTRO.y}" r="2.6"/></svg>`,
);

function listaDeLinks(itens: ReadonlyArray<readonly [string, string]>): Html {
  return html`<ul>${itens.map(([caminho, rotulo]) => html`<li><a href="${link(caminho)}">${rotulo}</a></li>`)}</ul>`;
}

/** Cabeçalho, conteúdo e rodapé, com o texto e os links do rodapé do site (src/app/app.html). */
export function casca(site: Site, conteudo: Html): Html {
  return html`<header class="topo"><div class="topo-interno"><a class="marca" href="./">${LOGOTIPO}<span>${NOME_DO_SITE}</span></a></div></header>
<main id="conteudo">${conteudo}</main>
<footer class="rodape"><div class="rodape-interno"><div><p class="rodape-marca">${NOME_DO_SITE}</p><p>Dados de fontes oficiais, com fonte e data de captura em cada bloco. Dado ausente na fonte aparece como "sem registro na fonte". O site não usa cookies nem rastreadores.</p>${
    site.atualizadoEm ? html`<p>Dados atualizados em ${site.atualizadoEm}.</p>` : null
  }</div><nav aria-label="Páginas do site"><h2 class="rodape-titulo rotulo-secao">Site</h2>${listaDeLinks(PAGINAS_DO_SITE)}</nav><nav aria-label="Transparência"><h2 class="rodape-titulo rotulo-secao">Transparência</h2>${listaDeLinks(TRANSPARENCIA)}</nav></div><p class="rodape-licencas">Código sob licença MIT · Dados sob licença CC BY 4.0</p></footer>`;
}

/** Troca um trecho do modelo. O trecho tem de aparecer uma vez só: se o index.html mudar de forma, o gerador para. */
function trocar(texto: string, padrao: RegExp, novo: string, nome: string): string {
  const global = new RegExp(padrao.source, padrao.flags.includes('g') ? padrao.flags : padrao.flags + 'g');
  const achados = texto.match(global)?.length ?? 0;
  if (achados !== 1) {
    throw new Error(`index.html: esperava um trecho "${nome}" e achei ${achados}`);
  }
  // Função no lugar do texto: um "$" no dado não vira referência ao trecho casado.
  return texto.replace(padrao, () => novo);
}

/** O href do <base> do modelo: o caminho em que o site foi construído. */
export function baseDoModelo(modelo: string): string {
  const base = /<base href="([^"]*)">/.exec(modelo);
  if (!base) {
    throw new Error('index.html: sem <base href>');
  }
  return base[1];
}

function metaDoCartao(site: Site): Html {
  return html`<meta property="og:image" content="${site.url + CARTAO.arquivo}"><meta property="og:image:width" content="${CARTAO.largura}"><meta property="og:image:height" content="${CARTAO.altura}"><meta property="og:image:alt" content="${CARTAO.texto}">`;
}

/** O index.html do build com o <head> e o conteúdo de uma página. */
export function montar(modelo: string, site: Site, pagina: Pagina): string {
  const endereco = site.url + (pagina.copiaDe ?? pagina.caminho);
  const naInicial = pagina.caminho === '';
  const cabeca = html`${
    pagina.indexar ? html`<link rel="canonical" href="${endereco}">` : html`<meta name="robots" content="noindex">`
  }<meta property="og:url" content="${endereco}">${metaDoCartao(site)}${
    pagina.json ? html`<link rel="alternate" type="${pagina.json.endsWith('.gz') ? 'application/gzip' : 'application/json'}" href="${pagina.json}">` : null
  }${naInicial && site.verificacaoGoogle ? html`<meta name="google-site-verification" content="${site.verificacaoGoogle}">` : null}${
    naInicial && site.verificacaoBing ? html`<meta name="msvalidate.01" content="${site.verificacaoBing}">` : null
  }${(pagina.estruturados ?? []).map(jsonLd)}`;

  let saida = modelo;
  saida = trocar(saida, /<title>[^<]*<\/title>/, `<title>${escapar(pagina.titulo)}</title>`, 'title');
  saida = trocar(saida, /<meta name="description" content="[^"]*">/, `<meta name="description" content="${escapar(pagina.descricao)}">`, 'description');
  saida = trocar(saida, /<meta property="og:type" content="[^"]*">/, `<meta property="og:type" content="${pagina.tipo ?? 'website'}">`, 'og:type');
  saida = trocar(saida, /<meta property="og:title" content="[^"]*">/, `<meta property="og:title" content="${escapar(pagina.titulo)}">`, 'og:title');
  saida = trocar(
    saida,
    /<meta property="og:description" content="[^"]*">/,
    `<meta property="og:description" content="${escapar(pagina.descricao)}">`,
    'og:description',
  );
  saida = trocar(saida, /<\/head>/, `${cabeca.texto}</head>`, '</head>');
  saida = trocar(saida, /<app-root>[\s\S]*?<\/app-root>/, `<app-root>${(pagina.curta ? html`<main id="conteudo">${pagina.conteudo}</main>` : casca(site, pagina.conteudo)).texto}</app-root>`, 'app-root');
  saida = trocar(
    saida,
    /<noscript>[\s\S]*?<\/noscript>/,
    '<noscript><p class="carga-inicial">Esta página mostra um resumo. Com JavaScript, o site mostra os registros completos, com busca e filtros. Ele não usa cookies nem rastreadores.</p></noscript>',
    'noscript',
  );
  return saida;
}

/**
 * 404.html: a casca do site, sem conteúdo. O servidor a entrega em todo endereço sem arquivo próprio, e o site abre a
 * página pedida (uma emenda, um ano de despesas). Fica fora da busca: o endereço responde com status 404.
 */
export function montarCasca(modelo: string, site: Site): string {
  return trocar(modelo, /<\/head>/, `<meta name="robots" content="noindex">${metaDoCartao(site).texto}</head>`, '</head>');
}
