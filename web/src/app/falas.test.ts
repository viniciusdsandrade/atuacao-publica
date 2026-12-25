import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { gruposDeFalas, horaDaFala } from './falas.ts';
import type { Votacao } from './modelo';

const votacao = JSON.parse(readFileSync(new URL('../../../schemas/exemplos/validos/votacao/votacao.json', import.meta.url), 'utf-8')) as Votacao;

test('as falas saem separadas pelo voto, Sim antes de Não (ADR-0189)', () => {
  assert.deepEqual(
    gruposDeFalas(votacao.falas!).map((g) => [g.id, g.falas.map((f) => f.nome)]),
    [
      ['sim', ['Bruno Exemplo']],
      ['nao', ['Ana Exemplo']],
      ['outros', ['Carla Exemplo']],
    ],
  );
  assert.deepEqual(gruposDeFalas([]), []);
});

test('a hora só aparece quando a fonte a informa', () => {
  assert.equal(horaDaFala('2026-10-27T20:36'), '20:36');
  assert.equal(horaDaFala('2026-10-27'), null);
});
