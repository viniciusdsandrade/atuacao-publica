import test from 'node:test';
import assert from 'node:assert/strict';

import {
  anosDasCasas,
  arquivoDaVotacao,
  bancadasPorOrientacao,
  casaDaFonte,
  chaveDaMateria,
  contagemDosVotos,
  daMaisNova,
  marcaDaMateria,
  materiasCitadas,
  nomeCurtoDaCasa,
  nomeDaVotacao,
  outrasMateriasCitadas,
  objetosDaLista,
  planilhaDeVotacoes,
  planilhaDosVotos,
  resumoDosVotos,
  rotuloDaBancada,
  rotuloDoObjeto,
  rotuloDoOrgao,
  siglasDaVotacao,
  temasDaLista,
  textoDaAutoria,
  textoDoObjeto,
  textoDosTemas,
  votacoesEmComum,
  votoPorExtenso,
  votosDaLista,
  votosPorPartido,
} from './votacoes.ts';

test('o nome do arquivo da votação é o mesmo que o ETL grava', () => {
  // Os mesmos casos de etl/src/test/java/etl/VotacoesTest.java.
  assert.equal(arquivoDaVotacao('2543010-17'), '2543010-17');
  assert.equal(arquivoDaVotacao('5qgL2'), '5qg~l2');
  assert.equal(arquivoDaVotacao('5QgL2'), '5~qg~l2');
  assert.equal(arquivoDaVotacao('plenario-A_b='), 'plenario-~a~~005fb~~003d');
  assert.equal(casaDaFonte('campinas-camara-sapl'), 'campinas');
});

test('sem proposição, a votação leva o começo da descrição', () => {
  assert.equal(nomeDaVotacao('PL 1/2026', 'Aprovado.'), 'PL 1/2026');
  assert.equal(nomeDaVotacao(null, 'AUTOR - GOVERNADORIA\nASSUNTO - EXEMPLO.'), 'AUTOR - GOVERNADORIA ASSUNTO - EXEMPLO.');
  const longo = nomeDaVotacao(null, 'palavra '.repeat(40));
  assert.ok(longo?.endsWith('palavra…') && longo.length <= 161, longo ?? '');
  assert.equal(nomeDaVotacao(null, null), null);
});

test('as bancadas ficam juntas pela orientação, e a sem orientação vai no fim', () => {
  const b = (bancada: string, orientacao: string | null) => ({ bancada, orientacao });
  const grupos = bancadasPorOrientacao([b('Governo', 'NÃO'), b('Minoria', null), b('Avante', 'Obstrução'), b('PL', 'Liberado'), b('PT', 'Sim'), b('PV', 'NÃO')]);
  assert.deepEqual(
    grupos.map((g) => [g.orientacao, g.bancadas.map((x) => x.bancada)]),
    [
      ['Sim', ['PT']],
      ['NÃO', ['Governo', 'PV']],
      ['Liberado', ['PL']],
      ['Obstrução', ['Avante']],
      [null, ['Minoria']],
    ],
  );
  assert.equal(rotuloDaBancada('Bl UniPpPsd...'), 'Bloco UniPpPsd...');
  assert.equal(rotuloDaBancada('Fdr PSOL-REDE'), 'Federação PSOL-REDE');
  assert.equal(rotuloDaBancada('PSB'), 'PSB');
});

test('a matéria escrita por extenso ganha a sigla, para a busca', () => {
  assert.deepEqual(materiasCitadas('camara', 'Aprovado o Projeto de Lei nº 4.162, de 2019, ressalvados os destaques.'), ['PL 4162/2019']);
  assert.deepEqual(materiasCitadas('camara', 'Mantido o texto do Projeto de Lei Complementar nº 146-A, de 2019.'), ['PLP 146/2019']);
  assert.deepEqual(
    materiasCitadas('camara', 'Aprovada a Proposta de Emenda à Constituição\u00a0n° 26, de 2022 , e o Projeto de Lei nº 1.280/2022.'),
    ['PEC 26/2022', 'PL 1280/2022'],
  );
  assert.deepEqual(materiasCitadas('camara', 'Rejeitada a Emenda nº 176. Sim: 265; não: 184.'), []);
  assert.deepEqual(materiasCitadas('camara', null), []);
});

test('cada casa escreve o tipo da matéria de um jeito', () => {
  const siglas = (casa: string, textos: string[]) => textos.flatMap((t) => materiasCitadas(casa, t));
  assert.deepEqual(
    siglas('alepi', ['Projeto de Lei Complementar do Governo nº 6 de 2026', 'Proposta de Emenda a Constituição nº 3 de 2026', 'Projeto de Lei Ordinária nº 5 de 2023']),
    ['PLC 6/2026', 'PEC 3/2026', 'PL 5/2023'],
  );
  assert.deepEqual(siglas('alepa', ['PROJETO DE LEI COMPLEMENTAR N º 16/2023', 'PROJETO DE EMENDA CONSTITUCIONAL N º 6/2023']), ['PLC 16/2023', 'PEC 6/2023']);
  assert.deepEqual(siglas('alep', ['PROJETO DE LEI 773/2024', 'PROJETO DECRETO LEGISLATIVO 12/2024', 'PROJETO DE RESOLUÇÃO 31/2024']), [
    'PL 773/2024',
    'PDL 12/2024',
    'PR 31/2024',
  ]);
  // O ano de dois algarismos só vale depois da barra: "de 24 de maio" é o dia.
  assert.deepEqual(siglas('alero', ['Veto Parcial ao Projeto de Lei nº 517/24 de autoria coletiva', 'Projeto de Lei nº 3, de 24 de maio']), ['PL 517/2024']);
});

test('o veto responde pelo projeto que a ementa cita, e não pelo número dele', () => {
  const veto = { proposicao: 'Veto a Projeto de Lei nº 5 de 2024', descricao: 'Resultado: Aprovado', ementa: 'VETO TOTAL ao Projeto de Lei n. 282/23.' };
  assert.deepEqual(siglasDaVotacao('aleam', veto), ['PL 282/2023']);
  assert.deepEqual(siglasDaVotacao('camara', { proposicao: 'PEC 6/2019', descricao: null, ementa: null }), []);
});

test('a contagem segue uma ordem fixa, e não a do mais votado', () => {
  assert.deepEqual(
    contagemDosVotos({ 'Artigo 17': 1, Abstenção: 3, 'Não votou': 90, Não: 312, Sim: 120 }).map((c) => c.voto),
    ['Sim', 'Não', 'Abstenção', 'Artigo 17', 'Não votou'],
  );
  assert.deepEqual(resumoDosVotos({ 'Artigo 17': 1, 'Não votou': 90, Não: 312, Sim: 120 }), [
    { voto: 'Sim', total: 120 },
    { voto: 'Não', total: 312 },
    { voto: 'Outros registros', total: 91 },
  ]);
});

test('votos por partido em ordem alfabética, com quem está sem partido no fim', () => {
  const tabela = votosPorPartido([
    { partido: 'PT', voto: 'Sim' },
    { partido: null, voto: 'Sim' },
    { partido: 'AVANTE', voto: 'Não' },
    { partido: 'PT', voto: null },
    { partido: 'PT', voto: 'Artigo 17' },
  ]);
  assert.deepEqual(tabela.colunas, ['Sim', 'Não']);
  assert.equal(tabela.temOutros, true);
  assert.deepEqual(tabela.linhas, [
    { partido: 'AVANTE', votos: [0, 1], outros: 0, total: 1 },
    { partido: 'PT', votos: [1, 0], outros: 2, total: 3 },
    { partido: '', votos: [1, 0], outros: 0, total: 1 },
  ]);
});

test('sem partido na fonte não há tabela por partido', () => {
  assert.deepEqual(votosPorPartido([{ partido: null, voto: 'Sim' }]).linhas, []);
});

test('sigla de voto por extenso só no Senado', () => {
  assert.equal(votoPorExtenso('senado', 'P-NRV'), 'Presente, não registrou voto');
  assert.equal(votoPorExtenso('senado', 'Sim'), null);
  assert.equal(votoPorExtenso('camara', 'NA'), null);
  assert.equal(rotuloDoOrgao('PLEN'), 'Plenário');
  assert.equal(rotuloDoOrgao('CCJC'), 'CCJC');
});

test('votações em comum: mesma casa e mesmo id, e só voto aberto se compara', () => {
  const voto = (casa: string, id: string, valor: string | null) => ({
    fonte_id: `${casa}-arquivos`,
    url_origem: '',
    capturado_em: '',
    votacao_id: id,
    data: '2026-06-10',
    proposicao: null,
    descricao: null,
    voto: valor,
  });
  const primeira = [voto('camara', '1', 'Sim'), voto('camara', '2', 'Obstrução'), voto('camara', '3', 'Sim'), voto('senado', '4', 'Votou'), voto('alesp', '5', 'Em separado'), voto('camara', '6', 'Sim')];
  const segunda = [voto('camara', '1', 'Sim'), voto('camara', '2', 'Não'), voto('camara', '3', null), voto('senado', '4', 'Votou'), voto('alesp', '5', 'Em separado'), voto('senado', '6', 'Sim')];
  assert.deepEqual(
    votacoesEmComum(primeira, segunda).map((v) => [v.casa, v.id, v.comparacao]),
    [
      ['camara', '1', 'igual'],
      ['camara', '2', 'diferente'],
      ['camara', '3', null],
      ['senado', '4', null],
      ['alesp', '5', null],
    ],
  );
});

test('o seletor lista os temas presentes, em ordem alfabética, e o escolhido mesmo sem votação (ADR-0154)', () => {
  const listas = [['Saúde', 'Educação'], undefined, ['Água', 'Saúde'], null];
  assert.deepEqual(temasDaLista(listas, ''), ['Água', 'Educação', 'Saúde']);
  assert.deepEqual(temasDaLista(listas, 'Saúde'), ['Água', 'Educação', 'Saúde']);
  assert.deepEqual(temasDaLista(listas, 'Turismo'), ['Água', 'Educação', 'Saúde', 'Turismo']);
  assert.deepEqual(temasDaLista([undefined], ''), []);
  assert.equal(textoDosTemas(['Saúde']), 'Tema: Saúde');
  // Há tema com vírgula no nome.
  assert.equal(textoDosTemas(['Arte, Cultura e Religião', 'Educação']), 'Temas: Arte, Cultura e Religião; Educação');
  assert.equal(textoDosTemas(undefined), null);
});

test('o que foi votado tem rótulo, ordem fixa e conta por tipo (ADR-0182)', () => {
  assert.equal(rotuloDoObjeto('texto'), 'Texto principal');
  assert.equal(textoDoObjeto('parte'), 'O que foi votado: Destaque ou emenda');
  // Valor do endereço escrito à mão, campo ausente e nome que todo objeto do JavaScript tem.
  for (const invalido of ['Texto', '', undefined, null, 'toString', 3]) {
    assert.equal(rotuloDoObjeto(invalido), null);
    assert.equal(textoDoObjeto(invalido), null);
  }
  const lista = ['requerimento', undefined, 'texto', 'requerimento'];
  const contagem = [
    { objeto: 'texto', rotulo: 'Texto principal', total: 1 },
    { objeto: 'requerimento', rotulo: 'Requerimento', total: 2 },
  ];
  assert.deepEqual(objetosDaLista(lista, ''), contagem);
  assert.deepEqual(objetosDaLista(lista, 'texto'), contagem);
  assert.deepEqual(objetosDaLista(lista, 'parte'), [contagem[0], { objeto: 'parte', rotulo: 'Destaque ou emenda', total: 0 }, contagem[1]]);
  assert.deepEqual(objetosDaLista([undefined], ''), []);
});

test('a autoria leva até três nomes e quantos faltam (ADR-0155)', () => {
  assert.equal(textoDaAutoria(undefined), null);
  assert.equal(textoDaAutoria([]), null);
  assert.equal(textoDaAutoria(['Poder Executivo']), 'Autoria: Poder Executivo');
  assert.equal(textoDaAutoria(['Ana', 'Bruno']), 'Autoria: Ana e Bruno');
  assert.equal(textoDaAutoria(['Ana', 'Bruno', 'Carla']), 'Autoria: Ana, Bruno e Carla');
  assert.equal(textoDaAutoria(['Ana', 'Bruno', 'Carla', 'Davi', 'Elis']), 'Autoria: Ana, Bruno, Carla e mais 2');
  // O perfil só traz os primeiros nomes, com o total.
  assert.equal(textoDaAutoria(['Ana', 'Bruno', 'Carla'], '', 12), 'Autoria: Ana, Bruno, Carla e mais 9');
});

test('a ementa e a autoria dizem de qual matéria são quando a descrição só cita outra (ADR-0155)', () => {
  const outras = (proposicao: string, descricao: string | null) => outrasMateriasCitadas('camara', { proposicao, descricao });
  const apensada = { proposicao: 'PEC 293/2004', descricao: 'Aprovada, em segundo turno, a Proposta de Emenda à Constituição nº 45, de 2019.' };
  assert.deepEqual(outrasMateriasCitadas('camara', apensada), ['PEC 45/2019']);
  assert.equal(marcaDaMateria('camara', apensada), ' (PEC 293/2004)');
  assert.equal(textoDaAutoria(['Poder Executivo'], marcaDaMateria('camara', apensada)), 'Autoria (PEC 293/2004): Poder Executivo');
  assert.equal(textoDosTemas(['Economia'], ' (PEC 293/2004)'), 'Tema (PEC 293/2004): Economia');
  assert.deepEqual(outras('PL 11/2026', 'Aprovado o Projeto de Lei nº 1, de 2026.'), ['PL 1/2026']);

  // Cita também a própria matéria, cita só o número antigo dela ou escreve o tipo de outro jeito.
  assert.deepEqual(outras('MPV 890/2019', 'Aprovada a Medida Provisória nº 890 de 2019, na forma do Projeto de Lei de Conversão nº 25, de 2019.'), []);
  assert.deepEqual(outras('PL 5029/2019 (Nº Anterior: PL 11021/2018)', 'Aprovado o Projeto de Lei nº 11.021, de 2018.'), []);
  assert.deepEqual(outras('PDC 861/2017', 'Aprovado o Projeto de Decreto Legislativo nº 861, de 2017.'), []);
  assert.deepEqual(outras('MPV 982/2020', 'Votação do Projeto de Lei de Conversão nº 39, de 2020 e Pressupostos de Relevância da MPV 982/2020.'), []);
  assert.deepEqual(outras('REQ 1649/2021', 'Aprovado o Requerimento nº 1.649/2021, para a Proposta de Emenda à Constituição nº 125, de 2011.'), []);
  assert.deepEqual(outrasMateriasCitadas('campinas', { proposicao: 'PL 12/2025', descricao: 'Projeto de Lei nº 12/25' }), []);
  assert.equal(marcaDaMateria('camara', { proposicao: 'PEC 6/2019', descricao: 'Mantido o texto.' }), '');
  assert.equal(marcaDaMateria('camara', { proposicao: null, descricao: 'Aprovado o Projeto de Lei nº 1, de 2026.' }), '');
});

test('votos de uma pessoa: ordem fixa, vazio na fonte à parte e o escolhido com zero (ADR-0180)', () => {
  const registros = ['Não', null, 'Sim', 'Não', '', 'Obstrução'].map((voto) => ({ fonte_id: 'camara-arquivos', url_origem: '', capturado_em: '', voto }));
  const sem = [
    { voto: 'Sim', total: 1 },
    { voto: 'Não', total: 2 },
    { voto: 'Obstrução', total: 1 },
    { voto: '(vazio na fonte)', total: 2 },
  ];
  assert.deepEqual(votosDaLista(registros, ''), sem);
  assert.deepEqual(votosDaLista(registros, 'Sim'), sem);
  assert.deepEqual(votosDaLista(registros, 'Abstenção'), [...sem.slice(0, 2), { voto: 'Abstenção', total: 0 }, ...sem.slice(2)]);
  assert.deepEqual(votosDaLista([], ''), []);
});

test('a matéria é o id da fonte ou, sem ele, o nome (ADR-0155)', () => {
  assert.equal(chaveDaMateria({ materia_id: '2192459', proposicao: 'PEC 6/2019' }), '2192459');
  assert.equal(chaveDaMateria({ proposicao: 'PL 12/2025' }), 'PL 12/2025');
  assert.equal(chaveDaMateria({ proposicao: null }), null);
});

const CAMARA = { casa: 'camara', nome: 'Câmara dos Deputados', esfera: 'federal', ente: 'BR', total: 5, ementas: 0, temas: 0, objetos: 0, anos: [{ ano: 2026, caminho: '', total: 2 }, { ano: 2025, caminho: '', total: 3 }] };
const ALEPB = { ...CAMARA, casa: 'alpb', nome: 'Assembleia Legislativa do Estado da Paraíba', anos: [{ ano: 2026, caminho: '', total: 4 }, { ano: 2023, caminho: '', total: 1 }] };

function naLista(id: string, dia: string, porVoto: Record<string, number>) {
  return { id, data: dia, orgao: 'PLEN', proposicao: `PL ${id}/2026`, descricao: null, ementa: null, por_voto: porVoto, total: 3, caminho: '' };
}

test('todas as casas: anos somados e votações da mais nova para a mais antiga, na ordem das casas no mesmo dia (ADR-0152)', () => {
  assert.deepEqual(anosDasCasas([CAMARA, ALEPB]), [
    { ano: 2026, total: 6 },
    { ano: 2025, total: 3 },
    { ano: 2023, total: 1 },
  ]);
  const juntas = daMaisNova([
    { casa: CAMARA, v: naLista('1', '2026-03-10', {}) },
    { casa: CAMARA, v: naLista('2', '2026-03-10', {}) },
    { casa: ALEPB, v: naLista('1', '2026-05-02', {}) },
    { casa: ALEPB, v: naLista('3', '2026-03-10', {}) },
  ]);
  assert.deepEqual(juntas.map(({ casa, v }) => `${casa.casa} ${v.id}`), ['alpb 1', 'camara 1', 'camara 2', 'alpb 3']);
  assert.equal(nomeCurtoDaCasa(ALEPB.nome), 'Assembleia da Paraíba');
  assert.equal(nomeCurtoDaCasa(CAMARA.nome), 'Câmara dos Deputados');
});

test('planilha de votações: uma coluna por voto, na ordem fixa, e zero onde ninguém votou assim (ADR-0153)', () => {
  const votacoes = [
    { casa: CAMARA, v: naLista('1', '2026-03-10', { Ausente: 1, Não: 2 }) },
    { casa: ALEPB, v: { ...naLista('2', '2026-03-09', { Sim: 3 }), objeto: 'parte' as const, temas: ['Educação', 'Saúde'], autores: ['Ana Exemplo', 'Comissão Exemplo'] } },
  ];
  const { colunas, linhas } = planilhaDeVotacoes('a.csv', votacoes, (casa, id) => `https://site.exemplo/votacao/${casa}/${id}`);
  assert.deepEqual(colunas, ['Data', 'Casa', 'Órgão', 'Proposição', 'Descrição', 'O que foi votado', 'Ementa', 'Temas', 'Autores', 'Sim', 'Não', 'Outros registros', 'Total', 'Página da votação']);
  assert.deepEqual(linhas[0], ['2026-03-10', 'Câmara dos Deputados', 'Plenário', 'PL 1/2026', null, null, null, undefined, undefined, 0, 2, 1, 3, 'https://site.exemplo/votacao/camara/1']);
  assert.deepEqual(linhas[1].slice(5, 12), ['Destaque ou emenda', null, ['Educação', 'Saúde'], ['Ana Exemplo', 'Comissão Exemplo'], 3, 0, 0]);
});

test('planilha dos votos: cada linha tem a votação e o endereço na fonte, o do voto quando há (ADR-0153)', () => {
  const votacao = {
    ...naLista('9', '2026-03-10', { Sim: 2 }),
    casa: 'alesp',
    objeto: null,
    materia: null,
    temas: null,
    autoria: { autores: [{ nome: 'Ana Exemplo', politico_id: 'alesp-2' }, { nome: 'Comissão Exemplo' }], apoiadores: 0, fonte_id: '', url_origem: '', capturado_em: '' },
    votacoes_da_materia: 1,
    orientacao_governo: null,
    orientacoes: [],
    bancadas: [],
    votos: [],
    fonte_id: 'alesp-comissoes-votacoes',
    url_origem: 'https://fonte.exemplo/votacao',
    capturado_em: '2026-10-30T03:00:00Z',
    gerado_em: '2026-10-30T04:00:00Z',
  };
  const voto = { politico_id: 'alesp-1', nome: 'Gabriela Exemplo', partido: null, voto: 'Sim', valor: 'Sim', detalhe: null };
  const { colunas, linhas } = planilhaDosVotos('a.csv', 'Assembleia Exemplo', votacao, [voto, { ...voto, url_origem: 'https://fonte.exemplo/voto' }]);
  assert.equal(colunas.length, linhas[0].length);
  assert.deepEqual(linhas.map((l) => l[colunas.indexOf('Endereço na fonte')]), ['https://fonte.exemplo/votacao', 'https://fonte.exemplo/voto']);
  assert.deepEqual(linhas[0].slice(0, 3), ['Assembleia Exemplo', '9', '2026-03-10']);
  assert.deepEqual(linhas[0][colunas.indexOf('Autores')], ['Ana Exemplo', 'Comissão Exemplo']);
});
