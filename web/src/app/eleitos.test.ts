import test from 'node:test';
import assert from 'node:assert/strict';

import { cargoHoje, disputasPorEstado, partidosPorCargo, porCargoEstadoENome } from './eleitos.ts';
import type { Eleito } from './modelo.ts';

const ORDEM = ['governador', 'senador', 'deputado_federal'];

function eleito(nome: string, cargo: string, uf: string, partido: string, hoje: string | null = null): Eleito {
  return {
    politico_id: `cam-${nome}`,
    nome,
    cargo,
    uf,
    partido,
    resultado: 'ELEITO',
    posse: '2027-02-01',
    hoje: hoje ? { cargo: hoje, ente: 'BR', uf } : null,
  };
}

const LISTA = [
  eleito('Ana', 'deputado_federal', 'SP', 'UNIÃO', 'deputado_federal'),
  eleito('Bruno', 'senador', 'SP', 'PT', 'deputado_federal'),
  eleito('Carla', 'deputado_federal', 'AC', 'PL'),
  eleito('Diego', 'senador', 'AC', 'PT'),
  eleito('Elisa', 'deputado_federal', 'AC', 'PT'),
];

test('o cargo de hoje é o mesmo, outro ou nenhum', () => {
  assert.deepEqual(LISTA.slice(0, 3).map(cargoHoje), ['mesmo', 'outro', 'nenhum']);
});

test('a lista segue o cargo, o estado e o nome', () => {
  assert.deepEqual(
    porCargoEstadoENome(LISTA, ORDEM).map((e) => e.nome),
    ['Diego', 'Bruno', 'Carla', 'Elisa', 'Ana'],
  );
});

test('a conta por partido sai em ordem alfabética, só com os cargos da lista', () => {
  assert.deepEqual(partidosPorCargo(LISTA, ORDEM), {
    cargos: ['senador', 'deputado_federal'],
    linhas: [
      { partido: 'PL', porCargo: [0, 1], total: 1 },
      { partido: 'PT', porCargo: [2, 1], total: 3 },
      { partido: 'UNIÃO', porCargo: [0, 1], total: 1 },
    ],
    porCargo: [2, 3],
    total: 5,
  });
});

test('as disputas sem resultado saem juntas por estado', () => {
  const disputas = [
    { cargo: 'federal', uf: 'AP', candidaturas: 90 },
    { cargo: 'estadual', uf: 'AP', candidaturas: 195 },
    { cargo: 'estadual', uf: 'RR', candidaturas: 200 },
  ];
  assert.equal(
    disputasPorEstado(disputas, (uf) => ({ AP: 'Amapá', RR: 'Roraima' })[uf] ?? uf, (cargo) => `deputado(a) ${cargo}`),
    'Amapá: deputado(a) federal e deputado(a) estadual; Roraima: deputado(a) estadual',
  );
  assert.equal(disputasPorEstado([], String, String), '');
});
