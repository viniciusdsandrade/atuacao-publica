// Páginas de documento: o Markdown do repositório (docs/*.md e CONTRIBUTING.md) em HTML (ADR-0165).
// No site, quem limpa o HTML gerado é o Angular. Aqui não há quem limpe depois: o HTML cru do Markdown sai como texto,
// e link só é escrito para rota do site ou endereço http(s).

import { Marked } from 'marked';

import { DESCRICOES, TITULOS } from '../src/app/metadados.ts';
import type { Pagina, Site } from './casca.ts';
import { cru, enderecoExterno, escapar, html } from './html.ts';

/** Documentos do site: caminho da rota, arquivo em docs/ e nome na trilha. Os mesmos de src/app/app.routes.ts. */
export const DOCUMENTOS = [
  { caminho: 'como-funciona', arquivo: 'COMO_FUNCIONA.md', nome: 'Como funciona uma votação' },
  { caminho: 'metodologia', arquivo: 'METODOLOGIA.md', nome: 'Metodologia' },
  { caminho: 'fontes', arquivo: 'FONTES.md', nome: 'Fontes' },
  { caminho: 'politica-editorial', arquivo: 'POLITICA_EDITORIAL.md', nome: 'Política editorial' },
  { caminho: 'contribuir', arquivo: 'CONTRIBUTING.md', nome: 'Contribuir' },
] as const;

export type Documento = (typeof DOCUMENTOS)[number];

/** O mesmo identificador de título de src/app/doc/doc.ts: sem acento, minúsculo, separado por hífen. */
function identificador(texto: string): string {
  const base = texto
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
  return 'doc-' + (base || 'secao');
}

/**
 * O texto que o navegador leria no título: sem as marcas e com as entidades desfeitas.
 * As marcas saem num laço, caractere a caractere, e não por substituição: do "<" até o ">" seguinte nada passa,
 * e uma marca sem fecho leva o resto junto.
 */
function textoDe(marcacao: string): string {
  let texto = '';
  let dentroDeMarca = false;
  for (const caractere of marcacao) {
    if (caractere === '<') {
      dentroDeMarca = true;
    } else if (dentroDeMarca) {
      dentroDeMarca = caractere !== '>';
    } else {
      texto += caractere;
    }
  }
  return texto
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, '&')
    .trim();
}

/** Markdown para HTML, com identificador nos títulos de nível 2 e 3 e os links entre documentos apontados para as rotas. */
export function renderizar(markdown: string): string {
  const usados = new Map<string, number>();
  const conversor = new Marked({
    async: false,
    renderer: {
      html({ text }) {
        return escapar(text);
      },
      heading({ tokens, depth }) {
        const interno = this.parser.parseInline(tokens);
        if (depth !== 2 && depth !== 3) {
          return `<h${depth}>${interno}</h${depth}>\n`;
        }
        const base = identificador(textoDe(interno));
        const vez = (usados.get(base) ?? 0) + 1;
        usados.set(base, vez);
        return `<h${depth} id="${vez === 1 ? base : `${base}-${vez}`}">${interno}</h${depth}>\n`;
      },
      link({ href, tokens }) {
        const interno = this.parser.parseInline(tokens);
        const documento = DOCUMENTOS.find((d) => d.arquivo === href.replace(/^docs\//, ''));
        if (documento) {
          return `<a href="${documento.caminho}">${interno}</a>`;
        }
        const externo = enderecoExterno(href);
        return externo ? `<a href="${escapar(externo)}" rel="noopener noreferrer">${interno}</a>` : interno;
      },
      image({ text }) {
        return escapar(text);
      },
    },
  });
  return conversor.parse(markdown) as string;
}

export function paginaDeDocumento(site: Site, documento: Documento, markdown: string): Pagina {
  const { caminho, nome } = documento;
  const url = site.url + caminho;
  return {
    caminho,
    titulo: TITULOS[caminho],
    descricao: DESCRICOES[caminho],
    indexar: true,
    conteudo: html`<article class="doc-artigo prosa">${cru(renderizar(markdown))}</article>`,
    estruturados: [
      {
        '@context': 'https://schema.org',
        '@type': 'WebPage',
        '@id': url,
        url,
        name: nome,
        description: DESCRICOES[caminho],
        inLanguage: 'pt-BR',
        isPartOf: { '@type': 'WebSite', '@id': `${site.url}#site`, url: site.url },
      },
    ],
  };
}
