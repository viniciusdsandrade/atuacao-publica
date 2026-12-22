import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  autorDaEmenda,
  destinoDasEmendas,
  linhasDoLugar,
  mes,
  nomeDaEmenda,
  planilhaDoLugar,
  procurarLugares,
  recebedoresEmOrdem,
  textoDoLugar,
  tipoDaEmenda,
} from './emendas.ts';
import type { EmendaIndividual, Lugar, LugarNaBusca, PagamentoDeEmenda, RecebedorDeEmenda } from './modelo.ts';
import { nomeDoLugar } from './rotulos.ts';

const FONTE = { fonte_id: 'cgu-portal-arquivos', url_origem: 'https://exemplo.invalid/emendas', capturado_em: '2026-11-06T03:00:00Z' };

test('o código da emenda diz o autor, o orçamento e o número', () => {
  assert.equal(autorDaEmenda('202640010007'), '4001');
  assert.equal(autorDaEmenda('Sem informação'), null);
  assert.equal(autorDaEmenda(null), null);
  assert.equal(nomeDaEmenda('202640010007'), 'Nº 0007 de 2026');
  assert.equal(tipoDaEmenda('Emenda Individual - Transferências Especiais'), 'Transferências Especiais');
  assert.equal(mes('2026-05'), '05/2026');
});

function lugar(id: string, uf: string, municipio: string | null, nome_na_fonte?: string): LugarNaBusca {
  return { id, uf, municipio, ...(nome_na_fonte ? { nome_na_fonte } : {}), emendas: 1, autores: 1 };
}

const LUGARES = [
  lugar('sp', 'SP', null),
  lugar('rn-campo-grande', 'RN', 'Campo Grande', 'Augusto Severo'),
  lugar('ms-campo-grande', 'MS', 'Campo Grande'),
  lugar('sp-sao-paulo', 'SP', 'São Paulo'),
  lugar('am-sao-paulo-de-olivenca', 'AM', 'São Paulo de Olivença'),
  lugar('mg-unai', 'MG', 'Unaí'),
  lugar('ba-una', 'BA', 'Una'),
];

function achados(busca: string, uf = ''): string[] {
  return procurarLugares(LUGARES, LUGARES.map((l) => textoDoLugar(l, nomeDoLugar(l))), busca, uf).map((l) => l.id);
}

test('a busca acha o lugar pelo nome, pela UF e pelo nome antigo que a fonte usa', () => {
  assert.deepEqual(achados('una'), ['ba-una', 'mg-unai'], 'a palavra inteira vem antes');
  assert.deepEqual(achados('campo grande'), ['rn-campo-grande', 'ms-campo-grande']);
  assert.deepEqual(achados('campo grande rn'), ['rn-campo-grande']);
  assert.deepEqual(achados('augusto severo'), ['rn-campo-grande']);
  assert.deepEqual(achados('SAO PAULO'), ['sp', 'sp-sao-paulo', 'am-sao-paulo-de-olivenca']);
  assert.deepEqual(achados('governo'), ['sp']);
  assert.deepEqual(achados('', 'SP'), ['sp', 'sp-sao-paulo'], 'só com o estado, a lista é a dele');
  assert.deepEqual(achados('curitiba'), []);
});

function pagamento(codigo: string, politico_id: string | null, autor: string | null, valor: number): PagamentoDeEmenda {
  return {
    ...{ codigo, ano: Number(codigo.slice(0, 4)), politico_id, autor, tipo: 'Emenda Individual - Transferências Especiais', funcao: 'Encargos especiais' },
    ...{ recebedor_cnpj: '00360305000104', recebedor_nome: 'MUNICIPIO DE EXEMPLO', entidade: false, valor, ultimo_pagamento: '2026-05' },
  };
}

test('no lugar, a ordem é a alfabética de quem propôs, e não a do valor', () => {
  const pagamentos = [pagamento('202640020001', null, 'Zuleica Exemplo', 9), pagamento('202540010001', 'cam-1', null, 1), pagamento('202640010001', 'cam-1', null, 2)];
  const linhas = linhasDoLugar(pagamentos, new Map([['cam-1', 'Ágata Exemplo']]));
  assert.deepEqual(linhas.map((l) => [l.nome, l.codigo]), [
    ['Ágata Exemplo', '202640010001'],
    ['Ágata Exemplo', '202540010001'],
    ['Zuleica Exemplo', '202640020001'],
  ]);
  const { colunas, linhas: planilha } = planilhaDoLugar('a.csv', 'Exemplo (SP)', FONTE, linhas, (c) => c, (l) => `/emenda/${l.codigo}`);
  assert.equal(planilha[0].length, colunas.length);
  assert.equal(planilha[0][colunas.indexOf('Emenda')], 'Emenda 202640010001', 'só com os algarismos, a planilha leria um número');
});

function recebedor(nome: string, municipio: string | null, uf: string | null, lugar: string | null, valor: number, cnpj: string | null = '00360305000104'): RecebedorDeEmenda {
  return { cnpj, nome, natureza: null, municipio, uf, lugar, valor, ultimo_pagamento: '2026-05' };
}

test('o destino das emendas junta os lugares e separa o que a fonte não liga a nenhum', () => {
  const emenda = (codigo: string, recebedores: RecebedorDeEmenda[]): EmendaIndividual => ({
    ...{ codigo, ano: Number(codigo.slice(0, 4)), numero: codigo.slice(8), autor_na_fonte: null, partes: [], recebedores },
  });
  const emendas: EmendaIndividual[] = [
    emenda('202640010001', [recebedor('PREFEITURA', 'Una', 'BA', 'ba-una', 0.1), recebedor('ASSOCIACAO', 'Una', 'BA', 'ba-una', 0.2)]),
    emenda('202540010001', [recebedor('PREFEITURA', 'Una', 'BA', 'ba-una', -0.05), recebedor('SECRETARIA', 'Salvador', 'BA', 'ba', 7)]),
    { ...emenda('202440010001', [recebedor('BANCO DO BRASIL SA', 'Brasília', 'DF', null, 50, '00000000000191')]), sem_cnpj: 1 },
    { ...emenda('202440010002', [recebedor('EMPRESA LTDA', 'Una', 'BA', null, 5), recebedor('ORGAO FEDERAL', null, null, null, 4, null)]), pessoas: { quantidade: 2, valor: 3 } },
    emenda('202440010003', []),
  ];
  assert.deepEqual(destinoDasEmendas(emendas, (l: Lugar) => nomeDoLugar(l)), {
    lugares: [
      { id: 'ba', uf: 'BA', municipio: null, emendas: 1, anos: [2025], valor: 7 },
      { id: 'ba-una', uf: 'BA', municipio: 'Una', emendas: 2, anos: [2026, 2025], valor: 0.25 },
    ],
    emendas: 4,
    peloBanco: 50,
    outros: 9,
    pessoas: 3,
    semCnpj: 1,
  });
});

test('na emenda, quem recebeu vem pela ordem do município, e quem não tem município fica no fim', () => {
  const ordem = recebedoresEmOrdem([
    recebedor('ORGAO FEDERAL', null, null, null, 9),
    recebedor('PREFEITURA', 'Una', 'BA', 'ba-una', 1),
    recebedor('FUNDO', 'Águas Belas', 'PE', 'pe-aguas-belas', 1),
    recebedor('ASSOCIACAO', 'Una', 'BA', 'ba-una', 1),
  ]);
  assert.deepEqual(ordem.map((r) => r.nome), ['FUNDO', 'ASSOCIACAO', 'PREFEITURA', 'ORGAO FEDERAL']);
});
