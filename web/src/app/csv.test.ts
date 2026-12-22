import assert from 'node:assert/strict';
import { test } from 'node:test';

import { csv, nomeDoArquivo, planilhaDeRegistros } from './csv.ts';

function linhas(texto: string): string[] {
  return texto.replace('\uFEFF', '').split('\r\n').slice(0, -1);
}

const PROVENIENCIA = { fonte_id: 'camara-ceap', url_origem: 'https://exemplo.leg.br/1', capturado_em: '2026-12-13T05:11:22Z' };

test('csv abre em planilha em português: marca de UTF-8, ponto e vírgula e vírgula decimal', () => {
  const texto = csv({ arquivo: 'a.csv', colunas: ['Data', 'Valor', 'Paga'], linhas: [['2025-08-12', -1050.25, true], ['2025-08-13', 1000, null]] });
  assert.ok(texto.startsWith('\uFEFFData;Valor;Paga\r\n'));
  assert.deepEqual(linhas(texto).slice(1), ['2025-08-12;-1050,25;sim', '2025-08-13;1000;']);
});

test('csv protege aspas, separador e quebra de linha do texto da fonte', () => {
  const texto = csv({ arquivo: 'a.csv', colunas: ['Texto'], linhas: [['Diz "sim"; e segue'], ['AUTOR\nASSUNTO'], [['Saúde', 'Educação']]] });
  assert.equal(texto, '\uFEFFTexto\r\n"Diz ""sim""; e segue"\r\n"AUTOR\nASSUNTO"\r\n"Saúde; Educação"\r\n');
});

test('texto que parece fórmula ganha apóstrofo, e número negativo não', () => {
  const texto = csv({ arquivo: 'a.csv', colunas: ['Texto'], linhas: [['+BRASIL CONSULTORIA'], ['==---000--'], ['-Inaugurações'], ['-'], [-50.25]] });
  assert.deepEqual(linhas(texto).slice(1), ["'+BRASIL CONSULTORIA", "'==---000--", "'-Inaugurações", '-', '-50,25']);
});

test('data com hora perde o T, e a captura em UTC fica como publicada', () => {
  const texto = csv({ arquivo: 'a.csv', colunas: ['Data'], linhas: [['2025-03-12T14:30:00'], ['2025-03-12T14:30'], ['2026-12-13T05:11:22Z']] });
  assert.deepEqual(linhas(texto).slice(1), ['2025-03-12 14:30:00', '2025-03-12 14:30', '2026-12-13T05:11:22Z']);
});

test('nome do arquivo diz o recorte, sem acento nem parte vazia', () => {
  assert.equal(nomeDoArquivo('despesas', 'cam-204379', 'todos', 'Passagem aérea'), 'despesas-cam-204379-todos-passagem-aerea.csv');
  assert.equal(nomeDoArquivo('votacoes', 'camara', '2025', ' '), 'votacoes-camara-2025.csv');
});

test('registros do perfil levam a pessoa, todos os campos e a proveniência no fim', () => {
  const { colunas, linhas: valores } = planilhaDeRegistros('a.csv', { nome: 'Ana Exemplo', id: 'cam-900001' }, [
    { valor: 10.5, fornecedor_cnpj: '00360305000104', ...PROVENIENCIA, campo_novo: 'x' },
    { valor: 3, fornecedor_cnpj: null, ementa: 'Só neste registro', ...PROVENIENCIA },
  ]);
  assert.deepEqual(colunas, ['Pessoa', 'Id da pessoa', 'Valor', 'CNPJ do fornecedor', 'campo_novo', 'Ementa', 'Fonte', 'Endereço na fonte', 'Capturado em (UTC)']);
  assert.deepEqual(valores[0].slice(0, 6), ['Ana Exemplo', 'cam-900001', 10.5, '00.360.305/0001-04', 'x', undefined]);
  assert.deepEqual(valores[1].slice(2), [3, null, undefined, 'Só neste registro', 'camara-ceap', 'https://exemplo.leg.br/1', '2026-12-13T05:11:22Z']);
});
