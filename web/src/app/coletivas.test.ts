import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { planilhaDasColetivas, porAutor, totaisPorTipo } from './coletivas.ts';
import type { EmendasColetivas } from './modelo';

const doc = JSON.parse(readFileSync(new URL('../../../schemas/exemplos/validos/emendas_coletivas/coletivas.json', import.meta.url), 'utf-8')) as EmendasColetivas;

test('o total por tipo soma cada campo separado (ADR-0187)', () => {
  assert.deepEqual(totaisPorTipo(doc.linhas), [
    { nome: 'Bancada estadual', emendas: 4, empenhado: 1200000, pago: 800000, restos_pagos: 50000 },
    { nome: 'Comissão', emendas: 3, empenhado: 905000, pago: 600000, restos_pagos: 100000 },
    { nome: 'Relator-geral', emendas: 4, empenhado: 7000000, pago: 3000000, restos_pagos: 2000000 },
  ]);
  assert.deepEqual(totaisPorTipo([]), []);
});

const nomeDaComissao = (codigo: string | null) => (codigo === '5041' ? 'Comissão de Saúde' : 'Comissão não informada na fonte');

test('bancadas e comissões saem em ordem alfabética, somados os anos', () => {
  assert.deepEqual(porAutor(doc.linhas, 'bancada', nomeDaComissao).map((l) => [l.nome, l.emendas, l.empenhado]), [
    ['Bancada do Acre', 3, 900000],
    ['Bancada de São Paulo', 1, 300000],
  ]);
  assert.deepEqual(porAutor(doc.linhas, 'comissao', nomeDaComissao).map((l) => l.nome), ['Comissão de Saúde', 'Comissão não informada na fonte']);
});

test('um código com duas grafias é uma linha só, com o nome do orçamento mais novo', () => {
  const linha = (ano: number, nome: string) => ({ tipo: 'comissao' as const, codigo: '5999', nome, ano, emendas: 1, empenhado: 10, pago: 0, restos_pagos: 0 });
  const nomes = porAutor([linha(2023, 'COM. ANTIGA'), linha(2025, 'COMISSAO NOVA')], 'comissao', (_codigo, naFonte) => naFonte ?? '');
  assert.deepEqual(
    nomes.map((l) => [l.nome, l.emendas]),
    [['COMISSAO NOVA', 2]],
  );
});

test('a planilha traz a origem em cada linha', () => {
  const p = planilhaDasColetivas('a.csv', doc, doc.linhas);
  assert.equal(p.linhas.length, doc.linhas.length);
  assert.ok(p.linhas.every((l) => l.length === p.colunas.length && l.at(-3) === 'cgu-portal-arquivos'));
});
