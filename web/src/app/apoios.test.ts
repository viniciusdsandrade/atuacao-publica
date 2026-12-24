import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { autorDoEmpenho, linhasDeApoio, partesDosApoios, planilhaDosApoios, resumoDosApoios } from './apoios.ts';
import type { EmendasApoiadas } from './modelo';

const doc = JSON.parse(readFileSync(new URL('../../../schemas/exemplos/validos/emendas_apoios/cam-900001.json', import.meta.url), 'utf-8')) as EmendasApoiadas;
const nomes = new Map([['cam-900001', 'Ana Exemplo'], ['cam-900002', 'Bruno Exemplo']]);

test('a página da pessoa lista os outros apoiadores e separa o que só ela apoiou (ADR-0186)', () => {
  const linhas = linhasDeApoio(doc.empenhos, nomes, 'cam-900001');
  assert.deepEqual(linhas.map((l) => [l.ano, l.recebedor_nome, l.outros.map((a) => a.quem), l.retirado]), [
    [2025, 'ASSOCIACAO DE EXEMPLO', [], false],
    [2025, 'FUNDO MUNICIPAL DE EXEMPLO', ['Bruno Exemplo', 'Suplente Exemplo'], false],
    [2020, null, [], false],
    [2020, 'MUNICIPIO DE EXEMPLO', [], true],
  ]);
  // O empenho com o apoio retirado não entra nas somas, e o de vários apoiadores fica à parte, inteiro.
  assert.deepEqual(resumoDosApoios(linhas), { empenhos: 3, retirados: 1, pagoSozinho: 45000, pagoComOutros: 100000, apoiadores: 2 });
});

test('o apoio para continuar a execução, até 2023, não se junta ao de quem solicita', () => {
  const linhas = linhasDeApoio(doc.empenhos, nomes, 'cam-900001');
  assert.deepEqual(partesDosApoios(linhas).map((p) => [p.rotulo, p.empenhos, p.pagoSozinho, p.pagoComOutros]), [
    ['Orçamentos de 2024 em diante', 2, 40000, 100000],
    ['Orçamentos de 2020 a 2023, para continuar a execução', 1, 5000, 0],
  ]);
  assert.equal(partesDosApoios(linhas.filter((l) => l.ano === 2025)).length, 1);
  assert.deepEqual(linhas.map((l) => l.informadoEm), ['2025-10-02', '2025-09-11', '2025-04-03', '2025-03-06']);
});

test('a página do lugar traz todos os apoiadores, e o apoio retirado pelos outros não conta como apoio de pé', () => {
  const linhas = linhasDeApoio(doc.empenhos, nomes, null);
  assert.deepEqual(linhas[1].outros.map((a) => a.quem), ['Ana Exemplo', 'Bruno Exemplo', 'Suplente Exemplo']);
  assert.equal(resumoDosApoios(linhas).apoiadores, 3);
  const retirado = linhasDeApoio([{ ...doc.empenhos[1], apoiadores: doc.empenhos[1].apoiadores.map((a) => ({ ...a, retirado: a.politico_id !== 'cam-900001' })) }], nomes, 'cam-900001');
  assert.equal(resumoDosApoios(retirado).pagoSozinho, 100000);
});

test('o nome da comissão sai por extenso, e o que o site não conhece sai como na fonte', () => {
  assert.equal(autorDoEmpenho({ tipo: 'RP8', codigo: '202550410002', autor: 'COM. DA SAUDE' }), 'Comissão de Saúde');
  assert.equal(autorDoEmpenho({ tipo: 'RP8', codigo: '202599990002', autor: 'COM. NOVA' }), 'COM. NOVA');
  assert.equal(autorDoEmpenho({ tipo: 'RP9', codigo: '202081000386', autor: 'RELATOR GERAL' }), 'Relator-geral do Orçamento');
});

test('a planilha traz a fonte do ano de cada empenho', () => {
  const p = planilhaDosApoios('a.csv', linhasDeApoio(doc.empenhos, nomes, 'cam-900001'), doc.fontes, 'Ana Exemplo', (c) => c);
  assert.ok(p.linhas.every((l) => l.length === p.colunas.length));
  assert.ok(String(p.linhas[0].at(-2)).endsWith('/2025'));
  assert.ok(String(p.linhas[3].at(-2)).endsWith('/2020'));
  assert.equal(p.linhas[3].at(-4), true);
});
