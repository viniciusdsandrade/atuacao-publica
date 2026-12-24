import test from 'node:test';
import assert from 'node:assert/strict';

import { anosDoMandato, mandatoDoAno, mandatoDoDia, mandatoDoMes, mandatoDoOrcamento, mandatoQueDivideOAno, mandatosDe, registrosDoMandato } from './mandatos.ts';
import type { Perfil, Registro } from './modelo.ts';

const HOJE = '2026-12-24';
const linha = (campos: Record<string, unknown>) => ({ cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'SP', fonte_id: 'camara-api', url_origem: '', capturado_em: '', ...campos }) as Registro;
const perfil = (...registros: Registro[]) => ({ blocos: { mandatos: { registros } } }) as unknown as Perfil;
const inicios = (p: Perfil) => mandatosDe(p, HOJE).map((m) => [m.cargo, m.inicio, m.fim]);

const REELEITO = mandatosDe(
  perfil(linha({ inicio: '2019-02-01', fim: '2023-01-31', legislatura: 56 }), linha({ inicio: '2023-02-01', fim: '2027-01-31', legislatura: 57 }), linha({ inicio: '2027-02-01', fim: '2031-01-31', legislatura: 58 })),
  HOJE,
);
const [ATUAL, ANTERIOR] = REELEITO;

test('a posse prevista e o cargo do Executivo ficam fora, e o mandato mais novo vem primeiro (ADR-0184)', () => {
  assert.deepEqual(REELEITO.map(anosDoMandato), ['2023 a 2027', '2019 a 2023']);
  assert.deepEqual(inicios(perfil(linha({ cargo: 'governador', inicio: '2023-01-01', fim: '2027-01-06' }))), []);
  assert.deepEqual(mandatosDe({ blocos: {} } as unknown as Perfil, HOJE), []);
});

test('a saída e a volta na mesma legislatura são um mandato só (ADR-0184)', () => {
  const senador = { cargo: 'senador', fonte_id: 'senado-api', legislatura: 56 };
  assert.deepEqual(inicios(perfil(linha({ ...senador, inicio: '2019-02-01', fim: '2022-03-31' }), linha({ ...senador, inicio: '2022-08-01', fim: '2027-01-31' }))), [['senador', '2019-02-01', '2027-01-31']]);
  const [volta] = mandatosDe(perfil(linha({ ...senador, inicio: '2022-08-01', fim: '2027-01-31', situacao: 'Exercício' }), linha({ ...senador, inicio: '2019-02-01', fim: '2022-03-31', situacao: 'Licença' })), HOJE);
  assert.deepEqual([volta.inicio, volta.situacao], ['2019-02-01', 'Exercício'], 'a situação é a da linha mais nova');
  assert.deepEqual(inicios(perfil(linha({ inicio: '2023-02-01', fim: null, legislatura: 57 }), linha({ inicio: '2023-02-01', fim: '2027-01-31', legislatura: 57 }))), [['deputado_federal', '2023-02-01', null]]);
});

test('cada data, mês e ano vai para o mandato que cobre a maior parte dele (ADR-0184)', () => {
  assert.equal(mandatoDoDia(REELEITO, 'camara', '2023-01-31'), ANTERIOR);
  assert.equal(mandatoDoDia(REELEITO, 'camara', '2023-02-01'), ATUAL);
  assert.equal(mandatoDoDia(REELEITO, 'camara', '2018-12-31'), null);
  assert.equal(mandatoDoDia(REELEITO, 'senado', '2024-05-01'), null, 'a casa é outra');
  assert.equal(mandatoDoMes(REELEITO, 'camara', 2023, 1), ANTERIOR);
  assert.equal(mandatoDoMes(REELEITO, 'camara', 2024, 2), ATUAL);
  assert.equal(mandatoDoAno(REELEITO, 'camara', 2023), ATUAL);
  assert.equal(mandatoDoAno(REELEITO, 'camara', 2022), ANTERIOR);
  assert.equal(mandatoQueDivideOAno(REELEITO, ATUAL, 2023), ANTERIOR);
  assert.equal(mandatoQueDivideOAno(REELEITO, ATUAL, 2024), null);
});

test('no dia que está em dois mandatos, vale o que começou depois (ADR-0184)', () => {
  const dois = mandatosDe(perfil(linha({ inicio: '2019-02-01', fim: '2023-01-31', legislatura: 56 }), linha({ inicio: '2023-01-30', fim: '2027-01-31', legislatura: 57 })), HOJE);
  assert.equal(mandatoDoDia(dois, 'camara', '2023-01-30')?.inicio, '2023-01-30');
});

test('a emenda é de quem estava no cargo quando o orçamento foi votado, no ano anterior (ADR-0184)', () => {
  assert.equal(mandatoDoOrcamento(REELEITO, 2023), ANTERIOR);
  assert.equal(mandatoDoOrcamento(REELEITO, 2024), ATUAL);
  assert.equal(mandatoDoOrcamento(REELEITO, 2027), ATUAL);
  const [suplente] = mandatosDe(perfil(linha({ inicio: '2025-01-01', fim: '2027-01-31', legislatura: 57 })), HOJE);
  assert.equal(mandatoDoOrcamento([suplente], 2025), suplente, 'sem mandato na época, vale o do próprio ano');
  const [estadual] = mandatosDe(perfil(linha({ cargo: 'deputado_estadual', fonte_id: 'alesp-deputados', inicio: '2023-03-15', fim: '2027-01-31' })), HOJE);
  assert.equal(mandatoDoOrcamento([estadual], 2024), null, 'a emenda é do orçamento da União');
});

test('a lista do mandato tira o que veio de outra casa, de outra data ou sem data (ADR-0184)', () => {
  const registros = [linha({ data: '2022-05-01' }), linha({ data: '2023-05-01T10:00:00' }), linha({ data: null }), linha({ data: '2026-05-01' }), linha({ data: '2024-05-01', fonte_id: 'senado-api' })];
  assert.deepEqual(registrosDoMandato(registros, 'data', REELEITO, ATUAL).map((r) => r['data']), ['2026-05-01', '2023-05-01T10:00:00']);
  assert.deepEqual(registrosDoMandato(registros, 'data_apresentacao', REELEITO, ATUAL), []);
});
