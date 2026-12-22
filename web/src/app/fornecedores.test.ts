import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  cnpjComPontuacao,
  gastosPorPessoa,
  nomeDoFornecedor,
  planilhaDoFornecedor,
  procurarFornecedores,
  raizDoCnpj,
  textoDoFornecedor,
} from './fornecedores.ts';
import type { FornecedorNaBusca, GastoComFornecedor } from './modelo.ts';

test('só o CNPJ que identifica uma empresa leva a um fornecedor', () => {
  // Os mesmos casos de etl/src/test/java/etl/FornecedoresTest.java.
  assert.equal(raizDoCnpj('00360305000104'), '00360305');
  assert.equal(raizDoCnpj('02012862000160'), '02012862');
  for (const codigo of ['00000000000000', '00000000000006', '00000000000191', '02012862000161', '2012862000160', '12345678909', null]) {
    assert.equal(raizDoCnpj(codigo), null, String(codigo));
  }
});

test('o CNPJ e a raiz levam pontuação, e o fornecedor sem nome é chamado pela raiz', () => {
  assert.equal(cnpjComPontuacao('02012862000160'), '02.012.862/0001-60');
  assert.equal(cnpjComPontuacao('02012862'), '02.012.862');
  assert.equal(nomeDoFornecedor({ nome: null, raiz: '00360305' }), 'CNPJ 00.360.305');
});

const INDICE: FornecedorNaBusca[] = [
  { raiz: '18033552', nome: '99 TECNOLOGIA LTDA', pessoas: 3 },
  { raiz: '11111111', nome: 'GOLDEN HOTEL', pessoas: 1 },
  { raiz: '07575651', nome: 'Cia Aérea - GOL', outros_nomes: ['GOL LINHAS AEREAS S/A'], pessoas: 9 },
  { raiz: '22222222', nome: 'MONGOLIA RESTAURANTE', pessoas: 1 },
  { raiz: '02012862', nome: 'TAM', outros_nomes: ['LATAM LINHAS AÉREAS'], pessoas: 9 },
  { raiz: '99000000', nome: null, pessoas: 1 },
];

function achados(busca: string): string[] {
  return procurarFornecedores(INDICE, INDICE.map(textoDoFornecedor), busca).map((i) => INDICE[i].raiz);
}

test('a busca traz primeiro a palavra inteira, depois a que começa assim, e nunca o meio da palavra', () => {
  assert.deepEqual(achados('gol'), ['07575651', '11111111']);
  assert.deepEqual(achados('Latam'), ['02012862']);
  assert.deepEqual(achados('linhas aereas s/a'), ['07575651']);
  assert.deepEqual(achados('hotel golden'), ['11111111']);
  assert.deepEqual(achados('inexistente'), []);
});

test('a busca acha pelo CNPJ inteiro, pela raiz ou pelo começo, com ou sem pontuação', () => {
  for (const busca of ['02.012.862/0001-60', '02012862000160', '02012862', ' 02.012.862 ', '02.012']) {
    assert.deepEqual(achados(busca), ['02012862'], busca);
  }
  // A filial tem outro fim, e a empresa é a mesma.
  assert.deepEqual(achados('02.012.862/0999-99'), ['02012862']);
  assert.deepEqual(achados('99'), ['18033552', '99000000']);
});

test('a busca curta demais não responde', () => {
  for (const busca of ['', ' ', 'g', '-', '. /']) {
    assert.deepEqual(achados(busca), [], `"${busca}"`);
  }
});

function gasto(politico_id: string, ano: number, registros: number, valor: number, fonte_id = 'camara-cotas'): GastoComFornecedor {
  return { politico_id, ano, registros, valor, fonte_id, url_origem: `https://exemplo.leg.br/${ano}`, capturado_em: '2026-12-13T05:11:22Z' };
}

const NOMES = new Map([['cam-1', 'Érica'], ['cam-2', 'Zilda'], ['sen-3', 'Fábio']]);
const CASAS = new Map([['camara-cotas', 'Câmara dos Deputados'], ['senado-ceaps', 'Senado Federal']]);

test('uma linha por pessoa e casa, em ordem alfabética, com a soma exata dos anos', () => {
  const linhas = gastosPorPessoa(
    [gasto('cam-2', 2026, 1, 9999), gasto('sen-3', 2026, 2, 0.1), gasto('cam-1', 2026, 2, 0.1), gasto('cam-1', 2024, 1, 0.2), gasto('cam-1', 2023, 1, -0.3, 'senado-ceaps')],
    NOMES,
    CASAS,
  );
  assert.deepEqual(
    linhas.map((l) => [l.nome, l.casa, l.anos, l.registros, l.valor]),
    [
      ['Érica', 'Câmara dos Deputados', [2026, 2024], 3, 0.3],
      ['Érica', 'Senado Federal', [2023], 1, -0.3],
      ['Fábio', 'Câmara dos Deputados', [2026], 2, 0.1],
      ['Zilda', 'Câmara dos Deputados', [2026], 1, 9999],
    ],
  );
});

test('a planilha tem uma linha por pessoa, casa e ano, com a fonte de cada soma (ADR-0153)', () => {
  const { colunas, linhas } = planilhaDoFornecedor(
    'a.csv',
    { raiz: '02012862', nome: 'TAM', cnpjs: ['02012862000160'], gastos: [] },
    [gasto('cam-0', 2026, 1, 5), gasto('cam-1', 2026, 2, 80.05), gasto('cam-1', 2025, 1, 7)],
    new Map([...NOMES, ['cam-0', 'Zuleica']]),
    CASAS,
    (g) => `https://site.exemplo/#/politico/${g.politico_id}/despesas/${g.ano}?q=02012862`,
  );
  assert.equal(colunas.length, linhas[0].length);
  assert.deepEqual(linhas.map((l) => [l[2], l[5]]), [['Érica', 2026], ['Érica', 2025], ['Zuleica', 2026]], 'a ordem é a da tela');
  assert.deepEqual(linhas[0], [
    ...['TAM', 'CNPJ 02.012.862', 'Érica', 'cam-1', 'Câmara dos Deputados', 2026, 2, 80.05],
    ...['camara-cotas', 'https://exemplo.leg.br/2026', '2026-12-13T05:11:22Z', 'https://site.exemplo/#/politico/cam-1/despesas/2026?q=02012862'],
  ]);
});
