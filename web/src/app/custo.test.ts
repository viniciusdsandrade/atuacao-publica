import assert from 'node:assert/strict';
import { test } from 'node:test';

import { SUBSIDIOS, anosDaCasa, totalDosOutrosGastos, verbaDoAno } from './custo.ts';
import type { AnoDoCusto } from './modelo';

const ano = (casa: AnoDoCusto['casa'], n: number, resto: Partial<AnoDoCusto> = {}): AnoDoCusto => ({
  casa,
  ano: n,
  fonte_id: 'x',
  url_origem: 'https://exemplo.invalid',
  capturado_em: '2026-12-01T00:00:00Z',
  ...resto,
});

test('os anos saem por casa, do mais novo ao mais antigo', () => {
  const anos = [ano('camara', 2023), ano('senado', 2024), ano('camara', 2025)];
  assert.deepEqual(anosDaCasa(anos, 'camara').map((a) => a.ano), [2025, 2023]);
  assert.deepEqual(anosDaCasa(anos, 'senado').map((a) => a.ano), [2024]);
});

test('a verba soma os meses publicados e diz quais são', () => {
  const meses = [2, 1, 3].map((mes) => ({ mes, valor: 0.1 }));
  assert.deepEqual(verbaDoAno(ano('camara', 2025, { verba_de_gabinete: meses })), { total: 0.3, meses: 'janeiro a março' });
  assert.equal(verbaDoAno(ano('camara', 2025, { verba_de_gabinete: [{ mes: 7, valor: 5 }] }))!.meses, 'julho');
  const salteados = [{ mes: 1, valor: 1 }, { mes: 4, valor: 1 }];
  assert.equal(verbaDoAno(ano('camara', 2025, { verba_de_gabinete: salteados }))!.meses, '2 meses, entre janeiro e abril');
  assert.equal(verbaDoAno(ano('camara', 2025, { verba_de_gabinete: [] })), null);
});

test('os outros gastos do Senado somam em centavos', () => {
  const outros_gastos = [{ item: 'a', valor: 0.1 }, { item: 'b', valor: 0.2 }];
  assert.equal(totalDosOutrosGastos(ano('senado', 2025, { outros_gastos })), 0.3);
});

test('o subsídio de cada período tem norma e fonte', () => {
  assert.ok(SUBSIDIOS.every((s) => s.valor > 0 && s.norma && s.fonte.startsWith('https://normas.leg.br/')));
});
