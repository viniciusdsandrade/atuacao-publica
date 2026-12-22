import test from 'node:test';
import assert from 'node:assert/strict';

import { renderizar } from './documento.ts';

test('HTML cru do Markdown sai como texto', () => {
  const saida = renderizar('Antes <script>alert(1)</script> depois.\n\n<div onclick="x()">bloco</div>\n');
  assert.ok(!saida.includes('<script>'));
  assert.ok(!saida.includes('<div'));
  assert.ok(saida.includes('&lt;script&gt;alert(1)&lt;/script&gt;'));
});

test('link só é escrito para documento do site ou endereço http(s)', () => {
  const saida = renderizar(
    '[método](METODOLOGIA.md), [fontes](docs/FONTES.md), [fora](https://www.camara.leg.br/a?b=1&c=2), [perigo](javascript:alert(1)) e ![figura](x.png).',
  );
  assert.ok(saida.includes('<a href="metodologia">método</a>'));
  assert.ok(saida.includes('<a href="fontes">fontes</a>'));
  assert.ok(saida.includes('<a href="https://www.camara.leg.br/a?b=1&amp;c=2" rel="noopener noreferrer">fora</a>'));
  assert.ok(!saida.includes('javascript:'));
  assert.ok(saida.includes('perigo'));
  assert.ok(!saida.includes('<img'));
});

test('títulos de nível 2 e 3 ganham o identificador que o site usa, sem repetir', () => {
  const saida = renderizar('# Título\n\n## Emendas por lugar\n\n### `CSV` & outros\n\n## Emendas por lugar\n');
  assert.ok(saida.includes('<h1>Título</h1>'));
  assert.ok(saida.includes('<h2 id="doc-emendas-por-lugar">Emendas por lugar</h2>'));
  assert.ok(saida.includes('<h3 id="doc-csv-outros"><code>CSV</code> &amp; outros</h3>'));
  assert.ok(saida.includes('<h2 id="doc-emendas-por-lugar-2">Emendas por lugar</h2>'));
});
