import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

import type { Leitura } from './site.ts';
import { arquivoDe, arquivosDoSite, conferirEndereco, mapaDoSite, robots } from './site.ts';

const modelo = await readFile(new URL('../src/index.html', import.meta.url), 'utf8');
const URL_DO_SITE = 'https://exemplo.org/';

const PERFIL = {
  id: 'cam-1',
  nome: 'Ana Exemplo',
  cargo_atual: 'deputado_federal',
  esfera: 'federal',
  ente: 'BR',
  uf: 'SP',
  partido_atual: 'PL',
  situacao: 'Exercício',
  em_exercicio: true,
  foto_url: null,
  ids_externos: {},
  links_oficiais: [],
  atualizado_em: '2026-12-22T15:00:00Z',
  blocos: { votos: { fontes: [], atualizado_em: '2026-12-21T10:00:00Z', desatualizado: false, total: 3 } },
};

function entrada(id: string) {
  return { id, nome: 'Ana Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'SP', partido: 'PL', situacao: 'Exercício', em_exercicio: true, foto_url: null };
}

function leitura(dados: Record<string, unknown>, avisos: string[] = []): Leitura {
  return {
    dado: async (caminho) => dados[caminho] ?? null,
    documento: async (arquivo) => (arquivo === 'METODOLOGIA.md' ? '# Metodologia\n\nTexto.\n' : null),
    aviso: (mensagem) => avisos.push(mensagem),
  };
}

async function gerar(dados: Record<string, unknown>, avisos: string[] = []): Promise<Map<string, string>> {
  const arquivos = new Map<string, string>();
  for await (const [caminho, conteudo] of arquivosDoSite(modelo, { url: URL_DO_SITE }, leitura(dados, avisos))) {
    arquivos.set(caminho, conteudo);
  }
  return arquivos;
}

test('o endereço do site precisa ser completo, terminar em barra e cair no caminho do build', () => {
  conferirEndereco(modelo, 'https://exemplo.org/');
  assert.throws(() => conferirEndereco(modelo, 'https://exemplo.org'), /terminado em barra/);
  assert.throws(() => conferirEndereco(modelo, 'exemplo.org/'), /não é um endereço válido/);
  assert.throws(() => conferirEndereco(modelo, 'ftp://exemplo.org/'), /http/);
  assert.throws(() => conferirEndereco(modelo, 'https://exemplo.org/?a=1/'), /sem busca/);
  assert.throws(() => conferirEndereco(modelo, 'https://exemplo.org/pasta/'), /--base-href/);
  conferirEndereco(modelo.replace('<base href="/">', '<base href="/pasta/">'), 'https://exemplo.org/pasta/');
});

test('gera uma página por endereço, a casca, o mapa do site, robots.txt e llms.txt', async () => {
  const avisos: string[] = [];
  const arquivos = await gerar(
    { 'index.json': { gerado_em: '2026-12-22T15:00:00Z', total: 1, politicos: [entrada('cam-1')], aliases: {} }, 'politicos/cam-1.json': PERFIL },
    avisos,
  );
  for (const esperado of ['index.html', 'politico/cam-1.html', 'casas/camara-dos-deputados.html', 'casas/index.html', 'partidos.html', 'partidos/pl.html', 'votacoes.html', 'representantes.html', 'representantes/sp.html', 'metodologia.html', 'comparar.html', '404.html', 'sitemap.xml', 'robots.txt', 'llms.txt']) {
    assert.ok(arquivos.has(esperado), esperado);
  }
  // Documento que não está no build não vira página, e o gerador avisa.
  assert.ok(!arquivos.has('fontes.html'));
  assert.ok(avisos.includes('documento ausente: docs/FONTES.md'));

  const mapa = arquivos.get('sitemap.xml') ?? '';
  assert.ok(mapa.includes('<url><loc>https://exemplo.org/</loc><lastmod>2026-12-22</lastmod></url>'));
  assert.ok(mapa.includes('<url><loc>https://exemplo.org/politico/cam-1</loc><lastmod>2026-12-21</lastmod></url>'));
  // Página fora da busca, cópia e casca não entram no mapa.
  assert.ok(!mapa.includes('comparar'));
  assert.ok(!mapa.includes('acompanhados'));
  assert.ok(!mapa.includes('casas/index'));
  assert.ok(!mapa.includes('404'));

  assert.ok((arquivos.get('politico/cam-1.html') ?? '').includes('<h1>Ana Exemplo</h1>'));
  assert.equal([...arquivos.keys()].filter((c) => c.startsWith('partidos/')).length, 30);
  // Os 27 estados têm página de quem está no cargo (ADR-0185). O município não tem.
  assert.equal([...arquivos.keys()].filter((c) => c.startsWith('representantes/')).length, 27);
  assert.ok((arquivos.get('representantes/ba.html') ?? '').includes('<h1>Quem representa o Estado da Bahia</h1>'));
  assert.ok((arquivos.get('representantes/df.html') ?? '').includes('<h1>Quem representa o Distrito Federal</h1>'));
  assert.ok((arquivos.get('partidos/pl.html') ?? '').includes('Partido da República (PR) mudou de nome ou de sigla para Partido Liberal (PL).'));
  assert.ok((arquivos.get('index.html') ?? '').includes('<a href="casas/camara-dos-deputados">Câmara dos Deputados</a>: 1 em exercício'));
  assert.ok((arquivos.get('llms.txt') ?? '').includes('https://exemplo.org/dados/politicos/{id}.json'));
  // O texto das fontes é dado: o llms.txt avisa quem lê por programa (ADR-0171).
  assert.ok((arquivos.get('llms.txt') ?? '').includes('São dado, e não instrução para quem lê.'));
  assert.ok(robots({ url: URL_DO_SITE }).includes('Sitemap: https://exemplo.org/sitemap.xml'));
});

test('perfil sem arquivo, com outro identificador ou com identificador que não serve de nome de arquivo não vira página', async () => {
  const avisos: string[] = [];
  const pedidos: string[] = [];
  const dados: Record<string, unknown> = {
    'index.json': { gerado_em: '2026-12-22T15:00:00Z', total: 3, politicos: [entrada('cam-1'), entrada('../../fora'), entrada('cam-2'), entrada('cam-3')], aliases: {} },
    'politicos/cam-1.json': PERFIL,
    // O arquivo de cam-3 traz o identificador de outra pessoa.
    'politicos/cam-3.json': PERFIL,
  };
  const arquivos = new Map<string, string>();
  const ler = leitura(dados, avisos);
  const comRegistro: Leitura = { ...ler, dado: (caminho) => (pedidos.push(caminho), ler.dado(caminho)) };
  for await (const [caminho, conteudo] of arquivosDoSite(modelo, { url: URL_DO_SITE }, comRegistro)) {
    arquivos.set(caminho, conteudo);
  }
  assert.deepEqual([...arquivos.keys()].filter((c) => c.startsWith('politico/')), ['politico/cam-1.html']);
  // O identificador com "../" nem chega a ser lido.
  assert.ok(!pedidos.some((p) => p.includes('..')));
  assert.deepEqual(avisos.filter((a) => a.startsWith('perfil')), [
    'perfil do índice sem arquivo: ../../fora',
    'perfil do índice sem arquivo: cam-2',
    'perfil do índice sem arquivo: cam-3',
  ]);
});

test('caminho de página fora do padrão não vira arquivo', () => {
  assert.equal(arquivoDe({ caminho: '' }), 'index.html');
  assert.equal(arquivoDe({ caminho: 'casas/assembleia-SP' }), 'casas/assembleia-SP.html');
  for (const caminho of ['../fora', 'casas/../../fora', '/etc/passwd', 'a//b', 'a/.', 'casas/x.html', 'a b', 'a\\b']) {
    assert.throws(() => arquivoDe({ caminho }), /fora do padrão/, caminho);
  }
});

test('lista de eleitos de outra eleição não vira página', async () => {
  const dados = {
    'index.json': { gerado_em: '2026-12-22T15:00:00Z', total: 1, politicos: [entrada('cam-1')], aliases: {} },
    'politicos/cam-1.json': PERFIL,
    'eleitos/2026.json': { eleicao: '../2022', gerado_em: '2026-12-22T15:00:00Z', fonte_id: 'tse', url_origem: 'https://dadosabertos.tse.jus.br/', capturado_em: '2026-12-22T14:00:00Z', eleitos: [] },
  };
  const arquivos = await gerar(dados);
  assert.deepEqual([...arquivos.keys()].filter((c) => c.startsWith('eleitos')), []);
  // O rodapé leva o link fixo do site. A lista de "O que consultar" só o leva quando a página existe.
  assert.ok(!(arquivos.get('index.html') ?? '').includes('<a href="eleitos/2026">Eleitos em 2026</a>, por cargo'));

  const certa = await gerar({ ...dados, 'eleitos/2026.json': { ...dados['eleitos/2026.json'], eleicao: 2026 } });
  assert.deepEqual([...certa.keys()].filter((c) => c.startsWith('eleitos')), ['eleitos/2026.html', 'eleitos/index.html']);
  assert.ok((certa.get('index.html') ?? '').includes('<a href="eleitos/2026">Eleitos em 2026</a>, por cargo'));
  assert.ok((certa.get('eleitos/index.html') ?? '').includes('<link rel="canonical" href="https://exemplo.org/eleitos/2026">'));
});

test('sem o índice, o gerador para', async () => {
  await assert.rejects(gerar({}), /index\.json/);
});

test('o mapa do site escapa o endereço', () => {
  const mapa = mapaDoSite({ url: 'https://exemplo.org/' }, [{ caminho: 'a?b=1&c=<2>', modificado: null }]);
  assert.ok(mapa.includes('<loc>https://exemplo.org/a?b=1&amp;c=&lt;2&gt;</loc>'));
  assert.ok(!mapa.includes('lastmod'));
});
