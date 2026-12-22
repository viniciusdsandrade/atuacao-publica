// Servidor dos testes E2E. Serve o build do site (dist/web/browser), o conjunto sintético em /dados e as páginas
// estáticas geradas sobre ele (web/paginas, ADR-0165). Só Node, sem dependências. Escuta apenas em 127.0.0.1.
// Resolve os endereços como o GitHub Pages: "/x" entrega x.html, e o que não existe entrega 404.html com status 404.
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname, join, normalize, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { gunzipSync } from 'node:zlib';

import { lerModelo } from '../paginas/modelo.ts';
import { arquivosDoSite } from '../paginas/site.ts';
import { montarDados } from './dados-sinteticos.mjs';

const RAIZ_WEB = resolve(fileURLToPath(new URL('..', import.meta.url)));
const SITE = join(RAIZ_WEB, 'dist', 'web', 'browser');
const PORTA = Number(process.env.E2E_PORTA ?? 4173);

const TIPOS = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.md': 'text/markdown; charset=utf-8',
  '.csv': 'text/csv; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.png': 'image/png',
  '.txt': 'text/plain; charset=utf-8',
  '.xml': 'application/xml; charset=utf-8',
  '.webmanifest': 'application/manifest+json',
  '.gz': 'application/gzip',
  '.woff2': 'font/woff2',
};

const dados = await montarDados(RAIZ_WEB);

/** As páginas estáticas, geradas na subida com os mesmos dados que o site lê. */
async function gerarPaginas() {
  const paginas = new Map();
  const modelo = await lerModelo(SITE);
  const leitura = {
    async dado(caminho) {
      const item = dados.get(caminho);
      if (item === undefined) {
        return null;
      }
      return Buffer.isBuffer(item) ? JSON.parse(gunzipSync(item).toString('utf8')) : item;
    },
    async documento(arquivo) {
      try {
        return await readFile(join(SITE, 'docs', arquivo), 'utf8');
      } catch {
        return null;
      }
    },
  };
  for await (const [caminho, conteudo] of arquivosDoSite(modelo, { url: `http://127.0.0.1:${PORTA}/` }, leitura)) {
    paginas.set(caminho, conteudo);
  }
  return paginas;
}

const paginas = await gerarPaginas();

function responder(res, status, corpo, tipo) {
  res.writeHead(status, { 'Content-Type': tipo, 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
  res.end(corpo);
}

const servidor = createServer(async (req, res) => {
  let caminho;
  try {
    caminho = decodeURIComponent(new URL(req.url ?? '/', 'http://127.0.0.1').pathname);
  } catch {
    return responder(res, 400, 'requisição inválida', TIPOS['.txt']);
  }

  if (caminho.startsWith('/dados/')) {
    const item = dados.get(caminho.slice('/dados/'.length));
    if (item === undefined) {
      return responder(res, 404, 'não encontrado', TIPOS['.txt']);
    }
    if (Buffer.isBuffer(item)) {
      return responder(res, 200, item, TIPOS['.gz']);
    }
    if (typeof item === 'string') {
      return responder(res, 200, item, TIPOS[extname(caminho)] ?? TIPOS['.txt']);
    }
    return responder(res, 200, JSON.stringify(item), TIPOS['.json']);
  }

  // Página gerada: o arquivo pedido, o mesmo nome com ".html" ou o index.html da pasta.
  const relativo = normalize(caminho).replace(/^[/\\]+/, '').replace(/[/\\]+$/, '');
  for (const candidato of relativo === '' ? ['index.html'] : [relativo, `${relativo}.html`, `${relativo}/index.html`]) {
    const gerado = paginas.get(candidato);
    if (gerado !== undefined) {
      return responder(res, 200, gerado, TIPOS[extname(candidato)] ?? TIPOS['.txt']);
    }
  }

  const arquivo = resolve(SITE, relativo);
  if (arquivo !== SITE && !arquivo.startsWith(SITE + sep)) {
    return responder(res, 403, 'proibido', TIPOS['.txt']);
  }
  try {
    return responder(res, 200, await readFile(arquivo), TIPOS[extname(arquivo)] ?? 'application/octet-stream');
  } catch {
    // Endereço sem arquivo: a casca do site, com status 404. O site abre a página pedida.
    return responder(res, 404, paginas.get('404.html'), TIPOS['.html']);
  }
});

servidor.listen(PORTA, '127.0.0.1');
