import test from 'node:test';
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { cp, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import { gzipSync } from 'node:zlib';

const executar = promisify(execFile);
const GERAR = fileURLToPath(new URL('./gerar.ts', import.meta.url));

/** Um build mínimo: o index.html de verdade, com o script que o build acrescenta, e dois arquivos de dados. */
async function montarBuild(): Promise<{ raiz: string; site: string }> {
  const raiz = await mkdtemp(join(tmpdir(), 'paginas-'));
  const site = join(raiz, 'browser');
  await mkdir(join(site, 'dados', 'politicos'), { recursive: true });
  await mkdir(join(site, 'dados', 'emendas'), { recursive: true });
  const modelo = await readFile(new URL('../src/index.html', import.meta.url), 'utf8');
  await writeFile(join(site, 'index.html'), modelo.replace('</body>', '<script src="main-TESTE.js" type="module"></script></body>'));
  await writeFile(join(site, 'main-TESTE.js'), '');
  const entrada = { id: 'cam-1', nome: 'Ana Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'SP', partido: 'PL', situacao: 'Exercício', em_exercicio: true, foto_url: null };
  await writeFile(join(site, 'dados', 'index.json'), JSON.stringify({ gerado_em: '2026-12-22T15:00:00Z', total: 1, politicos: [entrada], aliases: {} }));
  const perfil = { ...entrada, cargo_atual: entrada.cargo, partido_atual: entrada.partido, ids_externos: {}, links_oficiais: [], atualizado_em: '2026-12-22T15:00:00Z', blocos: {} };
  await writeFile(join(site, 'dados', 'politicos', 'cam-1.json.gz'), gzipSync(JSON.stringify(perfil)));
  const emendas = { total: 1, gerado_em: '2026-12-22T15:00:00Z', fonte_id: 'cgu', url_origem: 'https://portaldatransparencia.gov.br/', capturado_em: '2026-12-22T14:00:00Z', anos: [{ ano: 2026, pago: 10, recebido: 10, com_lugar: 10, pelo_banco: 0 }], lugares: [{ id: 'sp-lins', uf: 'SP', municipio: 'Lins', emendas: 1, autores: 1 }] };
  await writeFile(join(site, 'dados', 'emendas', 'index.json.gz'), gzipSync(JSON.stringify(emendas)));
  return { raiz, site };
}

test('o comando grava as páginas no build e pode rodar de novo sobre o mesmo build', async () => {
  const { raiz, site } = await montarBuild();
  try {
    const ambiente = { ...process.env, URL_DO_SITE: 'https://exemplo.org/' };
    const primeira = await executar(process.execPath, [GERAR, '--site', site], { env: ambiente });
    assert.match(primeira.stdout, /arquivos gerados/);
    const perfil = await readFile(join(site, 'politico', 'cam-1.html'), 'utf8');
    assert.ok(perfil.includes('<link rel="canonical" href="https://exemplo.org/politico/cam-1">'));
    assert.ok(perfil.includes('<script src="main-TESTE.js" type="module"></script>'));
    // O arquivo compactado é lido: a página de emendas traz o número do índice.
    assert.ok((await readFile(join(site, 'emendas.html'), 'utf8')).includes('1 município'));
    const inicial = await readFile(join(site, 'index.html'), 'utf8');

    // A página inicial já foi escrita por cima do index.html do build. A segunda rodada parte da cópia do original.
    await executar(process.execPath, [GERAR, '--site', site], { env: ambiente });
    assert.equal(await readFile(join(site, 'index.html'), 'utf8'), inicial);
    assert.equal(inicial.match(/rel="canonical"/g)?.length, 1);

    // Sem a cópia, o gerador não toma a página gerada por modelo.
    await rm(join(raiz, 'modelo.html'));
    await assert.rejects(executar(process.execPath, [GERAR, '--site', site], { env: ambiente }), /npm run build/);
  } finally {
    await rm(raiz, { recursive: true, force: true });
  }
});

test('o comando para sem URL_DO_SITE ou com endereço fora do caminho do build', async () => {
  const { raiz, site } = await montarBuild();
  try {
    const semEndereco = { ...process.env };
    delete semEndereco['URL_DO_SITE'];
    await assert.rejects(executar(process.execPath, [GERAR, '--site', site], { env: semEndereco }), /URL_DO_SITE/);
    await assert.rejects(executar(process.execPath, [GERAR, '--site', site], { env: { ...process.env, URL_DO_SITE: 'https://exemplo.org/outra/' } }), /--base-href/);
    // Nada foi gravado por cima do build.
    await cp(join(site, 'index.html'), join(raiz, 'conferido.html'));
    assert.ok(!(await readFile(join(raiz, 'conferido.html'), 'utf8')).includes('rel="canonical"'));
  } finally {
    await rm(raiz, { recursive: true, force: true });
  }
});
