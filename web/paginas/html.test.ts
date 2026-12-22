import test from 'node:test';
import assert from 'node:assert/strict';

import { cru, enderecoExterno, escapar, html, jsonLd } from './html.ts';

test('escapar troca os cinco caracteres que têm significado em HTML', () => {
  assert.equal(escapar(`<a href="x" title='y'>R&D</a>`), '&lt;a href=&quot;x&quot; title=&#39;y&#39;&gt;R&amp;D&lt;/a&gt;');
  assert.equal(escapar(null), '');
  assert.equal(escapar(42), '42');
});

test('html escapa cada valor interpolado, em conteúdo e em atributo', () => {
  const nome = '<img src=x onerror=alert(1)>';
  const rotulo = '" onclick="alert(1)';
  assert.equal(
    html`<p title="${rotulo}">${nome}</p>`.texto,
    '<p title="&quot; onclick=&quot;alert(1)">&lt;img src=x onerror=alert(1)&gt;</p>',
  );
});

test('html não escapa de novo o que já é Html, e junta listas', () => {
  const itens = ['a&b', 'c'].map((t) => html`<li>${t}</li>`);
  assert.equal(html`<ul>${itens}</ul>${null}${false}${undefined}`.texto, '<ul><li>a&amp;b</li><li>c</li></ul>');
  assert.equal(html`${cru('<b>fixo</b>')}`.texto, '<b>fixo</b>');
});

test('lista de texto comum dentro de html também é escapada', () => {
  assert.equal(html`${['<b>', '&']}`.texto, '&lt;b&gt;&amp;');
});

test('jsonLd não deixa o texto fechar o bloco nem abrir comentário', () => {
  const dado = { name: '</script><script>alert(1)</script>', nota: '<!-- & -->' };
  const bloco = jsonLd(dado).texto;
  const miolo = bloco.replace('<script type="application/ld+json">', '').replace(/<\/script>$/, '');
  assert.ok(!miolo.includes('<'));
  assert.ok(!miolo.includes('>'));
  assert.ok(!miolo.includes('&'));
  assert.deepEqual(JSON.parse(miolo), dado);
});

test('enderecoExterno só aceita http e https', () => {
  assert.equal(enderecoExterno('https://www.camara.leg.br/deputados/1'), 'https://www.camara.leg.br/deputados/1');
  assert.equal(enderecoExterno('http://exemplo.gov.br'), 'http://exemplo.gov.br/');
  assert.equal(enderecoExterno('javascript:alert(1)'), null);
  assert.equal(enderecoExterno('data:text/html,<script>alert(1)</script>'), null);
  assert.equal(enderecoExterno('//sem-esquema.example'), null);
  assert.equal(enderecoExterno(null), null);
});
