import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  CHAVE_STORAGE_ACOMPANHADOS,
  LIMITE_DE_ACOMPANHADOS,
  blocosAcompanhados,
  idsDoLink,
  lerAcompanhados,
  registrosRecentes,
  salvarAcompanhados,
} from './acompanhados.ts';
import type { Perfil } from './modelo.ts';

function armazenamento(inicial?: string): Storage {
  const itens = new Map<string, string>(inicial === undefined ? [] : [[CHAVE_STORAGE_ACOMPANHADOS, inicial]]);
  return {
    getItem: (c: string) => itens.get(c) ?? null,
    setItem: (c: string, v: string) => void itens.set(c, v),
    removeItem: (c: string) => void itens.delete(c),
  } as unknown as Storage;
}

function perfil(id: string, nome: string, blocos: Record<string, unknown>): Perfil {
  return { id, nome, blocos } as unknown as Perfil;
}

test('o que não é uma lista nossa vira lista vazia, e o item estragado sai', () => {
  for (const texto of ['', '{', '{"id":"a"}', 'null']) {
    assert.deepEqual(lerAcompanhados(armazenamento(texto)), []);
  }
  assert.deepEqual(lerAcompanhados(null), []);
  const salvo = JSON.stringify([{ id: 'cam-1', vistos: { votos: 3, x: 'y' }, em: '2026-12-22' }, { id: '../x' }, null, { id: 'cam-2' }]);
  assert.deepEqual(lerAcompanhados(armazenamento(salvo)), [
    { id: 'cam-1', vistos: { votos: 3 }, em: '2026-12-22' },
    { id: 'cam-2', vistos: null, em: null },
  ]);
});

test('a lista vazia sai do navegador, e a recusa em guardar é avisada', () => {
  const guarda = armazenamento('[{"id":"cam-1"}]');
  assert.equal(salvarAcompanhados([], guarda), true);
  assert.equal(guarda.getItem(CHAVE_STORAGE_ACOMPANHADOS), null);
  assert.equal(salvarAcompanhados([], null), false);
});

test('o link só traz identificador válido, sem repetir e sem passar do limite', () => {
  const lista = [{ id: 'cam-1', vistos: null, em: null }];
  assert.deepEqual(idsDoLink('cam-1,cam-2,cam-2,<script>,sen-3', lista), ['cam-2', 'sen-3']);
  assert.equal(idsDoLink(Array.from({ length: 50 }, (_, i) => `cam-${i + 100}`).join(','), lista).length, LIMITE_DE_ACOMPANHADOS - 1);
  assert.deepEqual(idsDoLink(null, lista), []);
});

test('novo é o que passou do total visto; o total que diminuiu não conta', () => {
  const p = perfil('cam-1', 'Ana', { votos: { total: 12 }, despesas: { total: 5 }, discursos: { total: 2 }, eventos: { total: 0 } });
  const novos = (vistos: Record<string, number> | null) =>
    Object.fromEntries(blocosAcompanhados(p, { id: 'cam-1', vistos, em: null }).map((b) => [b.bloco, b.novos]));
  assert.deepEqual(novos({ votos: 10, despesas: 8 }), { votos: 2, despesas: 0, discursos: 2 });
  assert.deepEqual(novos(null), { votos: 0, despesas: 0, discursos: 0 });
});

test('os registros vão do mais novo para o mais antigo, com o voto no título', () => {
  const fonte = { fonte_id: 'camara-votacoes', url_origem: 'https://exemplo.leg.br/1', capturado_em: '2026-12-22T00:00:00Z' };
  const ana = perfil('cam-1', 'Ana', {
    votos: { total: 2, recentes: [{ ...fonte, data: '2026-12-10', votacao_id: '9-1', proposicao: 'PL 1/2026', descricao: 'Texto-base', voto: 'Sim' }, { ...fonte, data: null, proposicao: 'PL 2/2026' }] },
    despesas: { total: 1, recentes: [{ ...fonte, data: '2026-12-20', categoria: 'Combustível' }] },
  });
  const bia = perfil('cam-2', 'Bia', { proposicoes: { total: 1, recentes: [{ ...fonte, data_apresentacao: '2026-12-11T10:00', identificacao: 'PL 3/2026', ementa: null }] } });
  assert.deepEqual(
    registrosRecentes([ana, bia]).map((r) => [r.data, r.politico.nome, r.titulo, r.detalhe, r.votacao]),
    [
      ['2026-12-11', 'Bia', 'PL 3/2026', null, null],
      ['2026-12-10', 'Ana', 'Sim em PL 1/2026', 'Texto-base', '9-1'],
    ],
  );
});
