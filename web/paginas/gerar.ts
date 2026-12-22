// Grava as páginas estáticas no build do site (ADR-0165). Roda depois de "npm run build" e da cópia dos dados:
//   URL_DO_SITE=https://exemplo.org/ node paginas/gerar.ts [--site dist/web/browser] [--dados dist/web/browser/dados]
// URL_DO_SITE é o endereço público do site, com a barra no fim. Ele entra no endereço canônico, no mapa do site e nos
// dados estruturados, e tem de cair no mesmo caminho do --base-href do build.
// VERIFICACAO_GOOGLE e VERIFICACAO_BING, opcionais, são os códigos de verificação de propriedade dos buscadores.

import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { dirname, join, resolve, sep } from 'node:path';
import { gunzipSync } from 'node:zlib';

import { lerModelo } from './modelo.ts';
import { arquivosDoSite } from './site.ts';

function opcao(nome: string, padrao: string): string {
  const posicao = process.argv.indexOf(`--${nome}`);
  return posicao > 0 && process.argv[posicao + 1] ? process.argv[posicao + 1] : padrao;
}

/** O arquivo, ou null quando ele não existe. Qualquer outro erro de leitura para o gerador. */
async function lerSeExistir(caminho: string): Promise<Buffer | null> {
  try {
    return await readFile(caminho);
  } catch (erro) {
    if ((erro as NodeJS.ErrnoException).code === 'ENOENT') {
      return null;
    }
    throw erro;
  }
}

const url = process.env['URL_DO_SITE'];
if (!url) {
  console.error('Falta URL_DO_SITE: o endereço público do site, com a barra no fim.');
  process.exit(2);
}

const pastaDoSite = resolve(opcao('site', 'dist/web/browser'));
const pastaDosDados = resolve(opcao('dados', join(pastaDoSite, 'dados')));
const inicio = Date.now();
const modelo = await lerModelo(pastaDoSite);
const avisos: string[] = [];

const arquivos = arquivosDoSite(
  modelo,
  { url, verificacaoGoogle: process.env['VERIFICACAO_GOOGLE'] || null, verificacaoBing: process.env['VERIFICACAO_BING'] || null },
  {
    async dado(caminho) {
      const bytes = await lerSeExistir(join(pastaDosDados, caminho));
      return bytes === null ? null : JSON.parse((caminho.endsWith('.gz') ? gunzipSync(bytes) : bytes).toString('utf8'));
    },
    async documento(arquivo) {
      return (await lerSeExistir(join(pastaDoSite, 'docs', arquivo)))?.toString('utf8') ?? null;
    },
    aviso(mensagem) {
      avisos.push(mensagem);
    },
  },
);

let total = 0;
let bytes = 0;
const pastas = new Set<string>();
for await (const [caminho, conteudo] of arquivos) {
  const destino = resolve(pastaDoSite, caminho);
  if (!destino.startsWith(pastaDoSite + sep)) {
    throw new Error(`arquivo fora da pasta do site: ${caminho}`);
  }
  const pasta = dirname(destino);
  if (!pastas.has(pasta)) {
    await mkdir(pasta, { recursive: true });
    pastas.add(pasta);
  }
  await writeFile(destino, conteudo);
  total++;
  bytes += Buffer.byteLength(conteudo);
}

for (const aviso of avisos.slice(0, 20)) {
  console.warn(`aviso: ${aviso}`);
}
if (avisos.length > 20) {
  console.warn(`aviso: e mais ${avisos.length - 20}`);
}
console.log(`${total} arquivos gerados (${(bytes / 1_000_000).toFixed(1)} MB) em ${((Date.now() - inicio) / 1000).toFixed(1)} s.`);
