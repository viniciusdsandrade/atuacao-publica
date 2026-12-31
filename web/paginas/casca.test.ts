import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

import { baseDoModelo, montar, montarCasca } from './casca.ts';
import type { Pagina, Site } from './casca.ts';
import { html } from './html.ts';

// O modelo dos testes é o index.html de verdade: se ele perder um trecho que o gerador troca, o teste falha aqui.
const modelo = await readFile(new URL('../src/index.html', import.meta.url), 'utf8');
const site: Site = { url: 'https://exemplo.org/base/', atualizadoEm: '22/12/2026' };

function pagina(extra: Partial<Pagina> = {}): Pagina {
  return { caminho: 'politico/abc', titulo: 'Título', descricao: 'Descrição', indexar: true, conteudo: html`<h1>Conteúdo</h1>`, ...extra };
}

test('montar escreve título, descrição, endereço canônico e conteúdo da página', () => {
  const saida = montar(modelo, site, pagina({ estruturados: [{ '@type': 'WebPage' }], json: 'dados/politicos/abc.json.gz' }));
  assert.ok(saida.includes('<title>Título</title>'));
  assert.ok(saida.includes('<meta name="description" content="Descrição">'));
  assert.ok(saida.includes('<meta property="og:title" content="Título">'));
  assert.ok(saida.includes('<link rel="canonical" href="https://exemplo.org/base/politico/abc">'));
  assert.ok(saida.includes('<meta property="og:url" content="https://exemplo.org/base/politico/abc">'));
  assert.ok(saida.includes('<meta property="og:image" content="https://exemplo.org/base/cartao.png">'));
  // O arquivo compactado é anunciado como gzip, e o JSON simples, como JSON.
  assert.ok(saida.includes('<link rel="alternate" type="application/gzip" href="dados/politicos/abc.json.gz">'));
  assert.ok(montar(modelo, site, pagina({ json: 'dados/eleitos/2026.json' })).includes('<link rel="alternate" type="application/json" href="dados/eleitos/2026.json">'));
  assert.ok(saida.includes('<script type="application/ld+json">{"@type":"WebPage"}</script>'));
  assert.ok(saida.includes('<main id="conteudo"><h1>Conteúdo</h1></main>'));
  assert.ok(saida.includes('Dados atualizados em 22/12/2026.'));
  assert.ok(!saida.includes('Carregando o site'));
  assert.ok(!saida.includes('noindex'));
});

test('texto de fonte no título e na descrição entra escapado, e "$" não vira referência', () => {
  const saida = montar(modelo, site, pagina({ titulo: `"><script>alert(1)</script> $& $1`, descricao: `a "b" <c> $'` }));
  assert.ok(saida.includes('<title>&quot;&gt;&lt;script&gt;alert(1)&lt;/script&gt; $&amp; $1</title>'));
  assert.ok(saida.includes('<meta name="description" content="a &quot;b&quot; &lt;c&gt; $&#39;">'));
  assert.ok(!saida.includes('<script>alert(1)</script>'));
});

test('página fora da busca leva noindex e fica sem endereço canônico', () => {
  const saida = montar(modelo, site, pagina({ caminho: 'comparar', indexar: false }));
  assert.ok(saida.includes('<meta name="robots" content="noindex">'));
  assert.ok(!saida.includes('rel="canonical"'));
});

test('a cópia aponta o endereço canônico para a página original', () => {
  const saida = montar(modelo, site, pagina({ caminho: 'eleitos/index', copiaDe: 'eleitos/2026' }));
  assert.ok(saida.includes('<link rel="canonical" href="https://exemplo.org/base/eleitos/2026">'));
});

test('a verificação de propriedade só entra na página inicial', () => {
  const comCodigo: Site = { ...site, verificacaoGoogle: 'codigo-g', verificacaoBing: 'codigo-b' };
  const inicial = montar(modelo, comCodigo, pagina({ caminho: '' }));
  assert.ok(inicial.includes('<meta name="google-site-verification" content="codigo-g">'));
  assert.ok(inicial.includes('<meta name="msvalidate.01" content="codigo-b">'));
  assert.ok(!montar(modelo, comCodigo, pagina()).includes('site-verification'));
});

test('a casca de 404.html fica fora da busca e mantém o título do site', () => {
  const saida = montarCasca(modelo, site);
  assert.ok(saida.includes('<meta name="robots" content="noindex">'));
  assert.ok(saida.includes('<title>Atuação Pública</title>'));
  assert.ok(saida.includes('Carregando o site'));
});

test('modelo sem um dos trechos para o gerador', () => {
  assert.throws(() => montar(modelo.replace(/<title>[^<]*<\/title>/, ''), site, pagina()), /title/);
  assert.throws(() => montar(modelo.replace('<app-root>', '<app-raiz>'), site, pagina()), /app-root/);
  assert.equal(baseDoModelo(modelo), '/');
});

test('o rodapé estático tem os mesmos links do rodapé do site', async () => {
  const app = await readFile(new URL('../src/app/app.html', import.meta.url), 'utf8');
  const rodapeDoSite = app.slice(app.indexOf('<footer'));
  const doSite = [...rodapeDoSite.matchAll(/routerLink="\/([^"]*)">([^<]+)</g)].map((m) => `${m[1]}|${m[2]}`);
  const saida = montar(modelo, site, pagina());
  const rodapeEstatico = saida.slice(saida.indexOf('<footer'));
  const estaticos = [...rodapeEstatico.matchAll(/<a href="([^"]*)">([^<]+)</g)].map((m) => `${m[1] === './' ? '' : m[1]}|${m[2]}`);
  assert.ok(doSite.length > 10);
  assert.deepEqual(estaticos, doSite);
});
