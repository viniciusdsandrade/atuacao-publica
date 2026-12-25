import test from 'node:test';
import assert from 'node:assert/strict';

import { composicaoPorPartido, periodoDoBloco } from './casas.ts';

test('a composição junta quem está na casa e quem foi eleito, em ordem alfabética', () => {
  const linhas = composicaoPorPartido(
    ['PT', 'Sem partido', 'AVANTE', 'PT', 'UNIÃO'],
    [
      { partido: 'PT', jaNaCasa: true },
      { partido: 'PT', jaNaCasa: false },
      { partido: 'NOVO', jaNaCasa: false },
    ],
  );
  assert.deepEqual(linhas, [
    { partido: 'AVANTE', hoje: 1, eleitos: 0, jaNaCasa: 0 },
    { partido: 'NOVO', hoje: 0, eleitos: 1, jaNaCasa: 0 },
    { partido: 'PT', hoje: 2, eleitos: 2, jaNaCasa: 1 },
    { partido: 'UNIÃO', hoje: 1, eleitos: 0, jaNaCasa: 0 },
    { partido: 'Sem partido', hoje: 1, eleitos: 0, jaNaCasa: 0 },
  ]);
});

test('o período de cada bloco da casa diz os anos, um só ano ou a falta de registro (ADR-0191)', () => {
  assert.equal(periodoDoBloco({ de: 2023, ate: 2026 }), '2023 a 2026');
  assert.equal(periodoDoBloco({ de: 2026, ate: 2026 }), '2026');
  assert.equal(periodoDoBloco({}), 'com registro');
  assert.equal(periodoDoBloco(undefined), 'sem registro');
});
