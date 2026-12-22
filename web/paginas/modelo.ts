// O index.html do build, que serve de modelo a todas as páginas estáticas (ADR-0165).
// Usa a biblioteca do Node: fica fora da conferência de tipos de tsconfig.paginas.json.

import { access, readFile, writeFile } from 'node:fs/promises';
import { join, resolve } from 'node:path';

/** O gerador escreve o endereço canônico em toda página que entra na busca. O index.html do build não o tem. */
const MARCA_DE_PAGINA_GERADA = '<link rel="canonical"';

async function existe(caminho: string): Promise<boolean> {
  try {
    await access(caminho);
    return true;
  } catch {
    return false;
  }
}

/**
 * Lê o modelo. O gerador grava a página inicial por cima do index.html do build: para poder rodar de novo sobre o mesmo
 * build, a primeira leitura deixa uma cópia do original ao lado da pasta publicada (dist/web/modelo.html).
 * "npm run build" apaga dist/web inteira, e a cópia vai junto. Cópia de outro build (aponta para um main-*.js que
 * não existe mais) é ignorada.
 */
export async function lerModelo(pastaDoSite: string): Promise<string> {
  const copia = resolve(pastaDoSite, '..', 'modelo.html');
  if (await existe(copia)) {
    const guardado = await readFile(copia, 'utf8');
    const principal = /<script src="(main[^"]*\.js)"/.exec(guardado)?.[1];
    if (principal && (await existe(join(pastaDoSite, principal)))) {
      return guardado;
    }
  }
  const modelo = await readFile(join(pastaDoSite, 'index.html'), 'utf8');
  if (modelo.includes(MARCA_DE_PAGINA_GERADA)) {
    throw new Error('O index.html do build já é uma página gerada, e não há cópia do original. Rode "npm run build" de novo.');
  }
  await writeFile(copia, modelo);
  return modelo;
}
