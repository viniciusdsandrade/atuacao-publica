import test from 'node:test';
import assert from 'node:assert/strict';

import type { EntradaIndice } from './modelo.ts';
import { nomeDoRepresentado, quemRepresenta } from './representantes.ts';
import { nomeDoEnte, nomeDoLugar } from './rotulos.ts';

const pessoa = (nome: string, cargo: string, uf: string | null, extra: Partial<EntradaIndice> = {}): EntradaIndice => ({
  id: nome, nome, cargo, uf, esfera: ['prefeito', 'vice_prefeito', 'vereador'].includes(cargo) ? 'municipal' : 'x', ente: 'x', partido: null, situacao: null, em_exercicio: true, foto_url: null, ...extra,
});
const POLITICOS = [
  pessoa('Zilda', 'deputado_federal', 'SP'),
  pessoa('Átila', 'deputado_federal', 'SP'),
  pessoa('Beto', 'deputado_federal', 'SP', { em_exercicio: false }),
  pessoa('Caio', 'senador', 'RJ'),
  pessoa('Dora', 'senador', 'SP'),
  pessoa('Enzo', 'vereador', 'SP', { ente: '3509502' }),
  pessoa('Fabi', 'vereador', 'SP', { ente: '3550308' }),
  pessoa('Gil', 'presidente', null),
  pessoa('Hugo', 'deputado_distrital', 'DF'),
];
const nomes = (grupos: { cargo: string; pessoas: EntradaIndice[] }[] | null) => grupos?.map((g) => [g.cargo, ...g.pessoas.map((p) => p.nome)]);

test('o município traz quem é dele, do estado e do país, só em exercício e em ordem alfabética (ADR-0185)', () => {
  const r = quemRepresenta({ uf: 'SP', municipio: 'Campinas' }, POLITICOS, nomeDoEnte);
  assert.deepEqual(nomes(r.municipio), [['prefeito'], ['vice_prefeito'], ['vereador', 'Enzo']]);
  assert.deepEqual(nomes(r.estado), [['governador'], ['vice_governador'], ['deputado_estadual']]);
  assert.deepEqual(nomes(r.congresso), [['senador', 'Dora'], ['deputado_federal', 'Átila', 'Zilda']]);
  assert.deepEqual(nomes(r.presidencia), [['presidente', 'Gil'], ['vice_presidente']]);
});

test('governo sem ninguém em exercício diz quem saiu por último, e não quem ainda vai tomar posse (ADR-0185)', () => {
  const fora = (nome: string, cargo: string, situacao: string) => pessoa(nome, cargo, 'RJ', { em_exercicio: false, situacao });
  const rio = [fora('Antigo', 'governador', 'Destituído em 2021-04-30'), fora('Último', 'governador', 'Renunciou em 2026-03-23'), fora('Eleita', 'governador', 'Eleito em 2026; posse prevista em 2027-01-06'), fora('Vice', 'vice_governador', 'Renunciou em 2025-05-21')];
  const { estado } = quemRepresenta({ uf: 'RJ', municipio: null }, rio, nomeDoEnte);
  assert.deepEqual(estado.map((g) => [g.cargo, g.pessoas.length, g.ultimo?.nome ?? null]), [['governador', 0, 'Último'], ['vice_governador', 0, null], ['deputado_estadual', 0, null]]);
  const comGoverno = quemRepresenta({ uf: 'RJ', municipio: null }, [...rio, pessoa('Atual', 'governador', 'RJ')], nomeDoEnte).estado[0];
  assert.deepEqual([comGoverno.pessoas.length, comGoverno.ultimo], [1, null]);
});

test('município sem dado no site é diferente de estado, que não tem parte municipal (ADR-0185)', () => {
  assert.equal(quemRepresenta({ uf: 'SP', municipio: 'Lins' }, POLITICOS, nomeDoEnte).municipio, null);
  assert.equal(quemRepresenta({ uf: 'RJ', municipio: 'Campinas' }, POLITICOS, nomeDoEnte).municipio, null, 'o nome igual em outro estado não conta');
  assert.deepEqual(quemRepresenta({ uf: 'SP', municipio: null }, POLITICOS, nomeDoEnte).municipio, []);
  assert.deepEqual(nomes(quemRepresenta({ uf: 'DF', municipio: 'Brasília' }, POLITICOS, nomeDoEnte).estado)?.at(-1), ['deputado_distrital', 'Hugo']);
});

test('o nome do estado não é o do governo dele (ADR-0185)', () => {
  const nome = (uf: string, municipio: string | null) => nomeDoRepresentado({ uf, municipio }, nomeDoLugar({ uf, municipio }));
  assert.deepEqual([nome('SP', null), nome('BA', null), nome('AC', null), nome('DF', null), nome('SP', 'São Paulo')], ['Estado de São Paulo', 'Estado da Bahia', 'Estado do Acre', 'Distrito Federal', 'São Paulo (SP)']);
});
