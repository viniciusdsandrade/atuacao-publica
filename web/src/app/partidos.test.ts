import test from 'node:test';
import assert from 'node:assert/strict';

import {
  FEDERACOES,
  PARTIDOS,
  federacaoDoPartido,
  fraseDoPasso,
  historiaDoPartido,
  nomeComSigla,
  nomesAnteriores,
  partidoDaSigla,
  partidoPorId,
  partidosExtintos,
} from './partidos.ts';
import { NOMES_DOS_PARTIDOS, paginaDoPartido } from './rotulos.ts';

const partido = (id: string) => {
  const p = partidoPorId(id);
  assert.ok(p, id);
  return p;
};

test('são os 30 partidos da relação do TSE, sem número nem endereço repetido', () => {
  assert.equal(PARTIDOS.length, 30);
  assert.equal(new Set(PARTIDOS.map((p) => p.numero)).size, 30);
  assert.equal(new Set(PARTIDOS.map((p) => p.id)).size, 30);
  for (const p of PARTIDOS) {
    assert.match(p.id, /^[a-z]+$/);
    assert.equal(partidoDaSigla(p.sigla), p);
  }
});

test('a sigla vale com ou sem acento, e o extinto não vira o partido de hoje', () => {
  assert.equal(partidoDaSigla('UNIÃO')?.id, 'uniao');
  assert.equal(partidoDaSigla('PC do B')?.id, 'pcdob');
  for (const sigla of ['DEM', 'PTB', 'PSL', 'Sem partido', '', null, undefined]) {
    assert.equal(partidoDaSigla(sigla), null, String(sigla));
  }
});

test('o link do perfil e da casa leva só a partido que tem página', () => {
  for (const sigla of [...Object.keys(NOMES_DOS_PARTIDOS), ...PARTIDOS.map((p) => p.sigla), 'Sem partido', '', null]) {
    assert.equal(paginaDoPartido(sigla), partidoDaSigla(sigla)?.id ?? null, String(sigla));
  }
});

test('o PL de hoje traz a fusão de 2006 e o que entrou no PL antigo, em ordem de data', () => {
  assert.deepEqual(
    historiaDoPartido(partido('pl')).map((x) => [x.data, x.tipo, x.deAntecessor]),
    [
      ['2003-04-01', 'incorporacao', true],
      ['2006-12-19', 'fusao', false],
      ['2019-02-09', 'nome', false],
    ],
  );
});

test('a incorporação do PSD antigo pelo PTB não entra na história do PSD de hoje', () => {
  assert.deepEqual(historiaDoPartido(partido('psd')).map((x) => x.tipo), ['registro']);
  assert.ok(historiaDoPartido(partido('prd')).some((x) => x.data === '2003-02-20' && x.deAntecessor));
});

test('o registro aparece com o nome da época', () => {
  const [registro] = historiaDoPartido(partido('mdb'));
  assert.equal(fraseDoPasso(registro), 'O TSE registrou o partido, com o nome Partido do Movimento Democrático Brasileiro (PMDB).');
  assert.deepEqual(nomesAnteriores(partido('pp')), ['Partido Progressista Brasileiro (PPB)', 'Partido Progressista (PP)']);
  assert.equal(nomeComSigla(partido('avante')), 'Avante');
});

test('são 17 extintos, e cada um leva a um partido registrado hoje', () => {
  const extintos = partidosExtintos();
  assert.equal(extintos.length, 17);
  const hoje = (nome: string) => extintos.find((x) => x.nome.endsWith(`(${nome})`))?.hoje.id;
  assert.equal(hoje('PAN'), 'prd');
  assert.equal(hoje('PGT'), 'pl');
  assert.equal(hoje('PSL'), 'uniao');
  assert.equal(hoje('PSC'), 'pode');
});

test('cada partido está em no máximo uma federação, e todos os ids existem', () => {
  const ids = FEDERACOES.flatMap((f) => f.partidos);
  assert.equal(new Set(ids).size, ids.length);
  ids.forEach(partido);
  assert.equal(federacaoDoPartido(partido('pt'))?.nome, 'Federação Brasil da Esperança (FE Brasil)');
  assert.equal(federacaoDoPartido(partido('novo')), null);
});
