// Dados sintéticos dos testes E2E, montados em memória a partir dos exemplos de schema.
// Os exemplos são validados pelo ETL em cada build, então têm a forma real dos JSON publicados.
// Nomes, partidos e números são fictícios. Nenhum dado real entra aqui.
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { gzipSync } from 'node:zlib';

const GERADO_EM = '2026-11-06T03:10:00Z';

/** Proveniência fictícia das três fontes da Câmara Municipal de Caraguatatuba (ADR-0057). */
const SAGL = { fonte_id: 'caraguatatuba-camara-sagl', url_origem: 'https://sistema.camaracaragua.sp.gov.br/consultas/materia/materia_pesquisar_proc?hdn_cod_autor=95&txt_ano=2026', capturado_em: GERADO_EM };
const DIARIAS = { fonte_id: 'caraguatatuba-transparencia', url_origem: 'https://portaldatransparencia.caraguatatuba.sp.gov.br/api/execucao/diarias/diarias?id_entidade=1&cp_ano=2026-01-01', capturado_em: GERADO_EM };

/** Blocos do vereador de Caraguatatuba: diárias como despesa e proposição sem situação, que a fonte não mantém. */
const BLOCOS_DE_CARAGUATATUBA = {
  despesas: {
    fontes: [DIARIAS],
    atualizado_em: GERADO_EM,
    desatualizado: false,
    total: 2,
    valor_total: 1100,
    arquivos: [{ ano: 2026, caminho: 'politicos/sagl-3510500-950016/despesas-2026.json.gz', total: 2 }],
    por_mes: [{ ano: 2026, mes: 3, categoria: null, valor: 1100, quantidade: 2, ...DIARIAS }],
    por_categoria: [{ ano: 2026, mes: null, categoria: 'Diária', valor: 1100, quantidade: 2, ...DIARIAS }],
  },
  proposicoes: {
    fontes: [SAGL],
    atualizado_em: GERADO_EM,
    desatualizado: false,
    total: 1,
    por_tipo: { Indicação: 1 },
    arquivos: [],
    recentes: [
      {
        id_fonte: '9001',
        tipo: 'Indicação',
        numero: 7,
        ano: 2026,
        identificacao: 'Indicação nº 7/2026',
        ementa: 'Solicita a limpeza de um canal fictício.',
        situacao: null,
        temas: null,
        data_apresentacao: '2026-03-02',
        ordem_assinatura: null,
        proponente: null,
        url_texto: null,
        ...SAGL,
        url_origem: 'https://sistema.camaracaragua.sp.gov.br/consultas/materia/materia_mostrar_proc?cod_materia=OTAwMQ==',
      },
    ],
  },
};

/** Bloco sem registro, como o ETL publica. */
const VAZIO_COM_AMOSTRA = { fontes: [], atualizado_em: null, desatualizado: false, total: 0, por_tipo: {}, arquivos: [], recentes: [] };

/**
 * Blocos do vereador de Paulínia (ADR-0066): a câmara publica proposituras, votações e frequência num sistema que o
 * projeto não coleta. Os quatro blocos saem vazios, e a tela diz "não coletado".
 */
const BLOCOS_DE_PAULINIA = {
  participacao_votacoes: { fontes: [], atualizado_em: null, desatualizado: false, total: 0, registros: [] },
  votos: VAZIO_COM_AMOSTRA,
  proposicoes: VAZIO_COM_AMOSTRA,
  eventos: VAZIO_COM_AMOSTRA,
};

/** Dois mandatos seguidos e a posse prevista, com a troca no meio de 2023 (ADR-0184). */
const fonteDaCamara = (fonte_id) => ({ fonte_id, url_origem: 'https://dadosabertos.camara.leg.br/api/v2/deputados/900003', capturado_em: '2026-12-20T03:00:00Z' });
const blocoDaCamara = (fonte_id) => ({ fontes: [fonteDaCamara(fonte_id)], atualizado_em: '2026-12-20T03:00:00Z', desatualizado: false });
const mandatoNaCamara = (legislatura, inicio, fim, situacao) => ({ cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'RJ', inicio, fim, situacao, condicao: 'Titular', legislatura, ...fonteDaCamara('camara-api') });
const participacaoEm = (periodo, votos_registrados) => ({ periodo, votacoes_nominais: 200, votos_registrados, sem_registro: 200 - votos_registrados, por_tipo: { Sim: votos_registrados }, ...fonteDaCamara('camara-arquivos') });
const despesaEm = (ano, mes, valor) => ({ ano, mes, categoria: null, valor, quantidade: 1, ...fonteDaCamara('camara-cotas') });
const emendaDe = (ano, valor) => ({ ano, quantidade: 1, valor_empenhado: valor, valor_liquidado: valor, valor_pago: valor, restos_inscritos: 0, restos_cancelados: 0, restos_pagos: 0, ...fonteDaCamara('cgu-portal-arquivos') });
const BLOCOS_DE_DOIS_MANDATOS = {
  mandatos: {
    ...blocoDaCamara('camara-api'),
    total: 3,
    registros: [
      mandatoNaCamara(56, '2019-02-01', '2023-01-31', 'Mandato encerrado em 2023-01-31'),
      mandatoNaCamara(57, '2023-02-01', '2027-01-31', 'Exercício'),
      mandatoNaCamara(58, '2027-02-01', '2031-01-31', 'Eleito em 2026; posse prevista em 2027-02-01'),
    ],
  },
  participacao_votacoes: { ...blocoDaCamara('camara-arquivos'), total: 2, registros: [participacaoEm('2022', 150), participacaoEm('2023', 180)] },
  despesas: { ...blocoDaCamara('camara-cotas'), total: 3, valor_total: 350, arquivos: [], por_mes: [despesaEm(2022, 12, 100), despesaEm(2023, 1, 50), despesaEm(2023, 2, 200)], por_categoria: [] },
  emendas: { ...blocoDaCamara('cgu-portal-arquivos'), total: 2, por_tipo: {}, codigos_de_autor: [], arquivos: [], por_ano: [emendaDe(2023, 1000), emendaDe(2024, 2000)] },
};

/** O molde é o exemplo de schema que serve de base ao perfil de cada pessoa. */
const PESSOAS = [
  { id: 'cam-900001', nome: 'Ana Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'SP', partido: 'PL', externos: { camara: '900001' }, molde: 'deputado' },
  { id: 'cam-900002', nome: 'Bruno Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'SP', partido: 'PT', externos: { camara: '900002' }, molde: 'deputado' },
  { id: 'cam-900003', nome: 'Carla Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'RJ', partido: 'PL', externos: { camara: '900003' }, molde: 'deputado', blocos: BLOCOS_DE_DOIS_MANDATOS },
  { id: 'cam-900004', nome: 'Diego Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'MG', partido: 'MDB', externos: { camara: '900004' }, molde: 'deputado' },
  { id: 'cam-900005', nome: 'Elisa Exemplo', cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'PR', partido: 'PT', externos: { camara: '900005' }, molde: 'deputado', foraDeExercicio: true },
  { id: 'sen-90006', nome: 'Fabio Exemplo', cargo: 'senador', esfera: 'federal', ente: 'BR', uf: 'SP', partido: 'PSD', externos: { senado: '90006' }, molde: 'deputado' },
  { id: 'alesp-900007', nome: 'Gabriela Exemplo', cargo: 'deputado_estadual', esfera: 'estadual', ente: 'SP', uf: 'SP', partido: 'PL', externos: { alesp: '900007' }, molde: 'estadual' },
  { id: 'alesp-900008', nome: 'Heitor Exemplo', cargo: 'deputado_estadual', esfera: 'estadual', ente: 'SP', uf: 'SP', partido: 'PT', externos: { alesp: '900008' }, molde: 'estadual' },
  { id: 'alesc-irene-exemplo', nome: 'Irene Exemplo', cargo: 'deputado_estadual', esfera: 'estadual', ente: 'SC', uf: 'SC', partido: 'MDB', externos: { alesc: 'irene-exemplo' }, molde: 'estadual' },
  { id: 'tse-990000000010', nome: 'Jorge Exemplo', cargo: 'governador', esfera: 'estadual', ente: 'SP', uf: 'SP', partido: 'PSD', externos: { tse: { 2022: '990000000010' } }, molde: 'governador', situacao: 'Mandato vigente (eleito em 2022), até 2027-01-06' },
  { id: 'tse-990000000011', nome: 'Karina Exemplo', cargo: 'prefeito', esfera: 'municipal', ente: '3550308', uf: 'SP', partido: 'MDB', externos: { tse: { 2024: '990000000011' } }, molde: 'governador', situacao: 'Mandato vigente (eleito em 2024), até 2029-01-01' },
  { id: 'cmsp-940012', nome: 'Leandro Exemplo', cargo: 'vereador', esfera: 'municipal', ente: '3550308', uf: 'SP', partido: 'PT', externos: { cmsp: '940012' }, molde: 'vereador' },
  { id: 'cmsp-940013', nome: 'Marta Exemplo', cargo: 'vereador', esfera: 'municipal', ente: '3550308', uf: 'SP', partido: 'PL', externos: { cmsp: '940013' }, molde: 'vereador' },
  { id: 'sapl-3509502-930014', nome: 'Nelson Exemplo', cargo: 'vereador', esfera: 'municipal', ente: '3509502', uf: 'SP', partido: 'PSD', externos: { sapl: '930014' }, molde: 'vereador' },
  { id: 'sapl-3509502-930015', nome: 'Olga Exemplo', cargo: 'vereador', esfera: 'municipal', ente: '3509502', uf: 'SP', partido: 'PL', externos: { sapl: '930015' }, molde: 'vereador', foraDeExercicio: true },
  { id: 'sagl-3510500-950016', nome: 'Paula Exemplo', cargo: 'vereador', esfera: 'municipal', ente: '3510500', uf: 'SP', partido: 'PV', externos: { caraguatatuba: '950016' }, molde: 'vereador', blocos: BLOCOS_DE_CARAGUATATUBA },
  { id: 'portal-3536505-quirino-exemplo', nome: 'Quirino Exemplo', cargo: 'vereador', esfera: 'municipal', ente: '3536505', uf: 'SP', partido: 'DC', externos: { paulinia: 'quirino-exemplo' }, molde: 'vereador', situacao: 'Em exercício', blocos: BLOCOS_DE_PAULINIA },
];

const MOLDES = {
  deputado: 'politico/deputado.json',
  estadual: 'politico/deputado_estadual.json',
  governador: 'politico/governador.json',
  vereador: 'politico/vereador.json',
};

const FONTES = [
  { id: 'camara-cotas', nome: 'Câmara dos Deputados, cota para o exercício da atividade parlamentar', orgao: 'Câmara dos Deputados', esfera: 'federal', ente: 'BR', categoria: 'dados', nivel_confianca: 'T0', url_base: 'https://www.camara.leg.br/cotas', formato: 'JSON em ZIP', autenticacao: 'nenhuma', licenca: null, limitacoes: 'Fonte fictícia dos testes.', status: 'validado', validado_em: '2026-11-06' },
  { id: 'senado-ceaps', nome: 'Senado Federal, CEAPS', orgao: 'Senado Federal', esfera: 'federal', ente: 'BR', categoria: 'dados', nivel_confianca: 'T0', url_base: 'https://www.senado.leg.br/transparencia/', formato: 'CSV', autenticacao: 'nenhuma', licenca: null, limitacoes: 'Fonte fictícia dos testes.', status: 'validado', validado_em: '2026-11-06' },
  { id: 'camara-api', nome: 'Câmara dos Deputados, dados abertos', orgao: 'Câmara dos Deputados', esfera: 'federal', ente: 'BR', categoria: 'dados', nivel_confianca: 'T0', url_base: 'https://dadosabertos.camara.leg.br/api/v2/', formato: 'JSON', autenticacao: 'nenhuma', licenca: null, limitacoes: 'Fonte fictícia dos testes.', status: 'validado', validado_em: '2026-11-06' },
  { id: 'caraguatatuba-camara-sagl', nome: 'Câmara Municipal de Caraguatatuba, sistema legislativo (SAGL)', orgao: 'Câmara Municipal de Caraguatatuba', esfera: 'municipal', ente: '3510500', categoria: 'dados', nivel_confianca: 'T0', url_base: 'https://sistema.camaracaragua.sp.gov.br/', formato: 'HTML', autenticacao: 'nenhuma', licenca: null, limitacoes: null, status: 'validado com limitação', validado_em: '2026-11-13' },
  { id: 'caraguatatuba-transparencia', nome: 'Município de Caraguatatuba, Portal da Transparência', orgao: 'Prefeitura Municipal de Caraguatatuba', esfera: 'municipal', ente: '3510500', categoria: 'transparencia', nivel_confianca: 'T0', url_base: 'https://portaldatransparencia.caraguatatuba.sp.gov.br/', formato: 'JSON', autenticacao: 'nenhuma', licenca: null, limitacoes: null, status: 'validado com limitação', validado_em: '2026-11-13' },
  { id: 'cmsp-splegisws', nome: 'Câmara Municipal de São Paulo, SPLegisWS', orgao: 'Câmara Municipal de São Paulo', esfera: 'municipal', ente: '3550308', categoria: 'dados', nivel_confianca: 'T0', url_base: 'https://splegisws.saopaulo.sp.leg.br/ws/ws2.asmx', formato: 'JSON', autenticacao: 'nenhuma', licenca: null, limitacoes: 'Fonte fictícia dos testes.', status: 'validado com limitação', validado_em: '2026-11-06' },
];

async function lerJson(raizSchemas, relativo) {
  return JSON.parse(await readFile(join(raizSchemas, 'exemplos', 'validos', relativo), 'utf-8'));
}

function perfilDe(molde, pessoa) {
  const base = structuredClone(molde);
  const idDoMolde = base.id;
  // O id do molde aparece em caminhos de arquivos de detalhe e em links. A troca textual mantém tudo coerente.
  const perfil = JSON.parse(JSON.stringify(base).replaceAll(idDoMolde, pessoa.id));
  perfil.nome = pessoa.nome;
  perfil.cargo_atual = pessoa.cargo;
  perfil.esfera = pessoa.esfera;
  perfil.ente = pessoa.ente;
  perfil.uf = pessoa.uf;
  perfil.partido_atual = pessoa.partido;
  perfil.em_exercicio = !pessoa.foraDeExercicio;
  perfil.situacao = pessoa.situacao ?? (pessoa.foraDeExercicio ? 'Fora de exercício' : 'Exercício');
  perfil.foto_url = null;
  perfil.ids_externos = pessoa.externos;
  perfil.atualizado_em = GERADO_EM;
  // Blocos que o molde não tem: entram como a fonte real os publica.
  Object.assign(perfil.blocos, structuredClone(pessoa.blocos ?? {}));
  return perfil;
}

function entradaDoIndice(perfil) {
  return {
    id: perfil.id,
    nome: perfil.nome,
    cargo: perfil.cargo_atual,
    esfera: perfil.esfera,
    ente: perfil.ente,
    uf: perfil.uf,
    partido: perfil.partido_atual,
    situacao: perfil.situacao,
    em_exercicio: perfil.em_exercicio,
    foto_url: null,
    ids_externos: perfil.ids_externos,
  };
}

/** Os votos de cada perfil são os das votações publicadas, do mais novo para o mais antigo, como no ETL. */
function montarVotosDosPerfis(perfis, votacoes, dados) {
  for (const perfil of perfis) {
    const registros = votacoes.flatMap((v) =>
      v.votos
        .filter((voto) => voto.politico_id === perfil.id)
        .map((voto) => ({
          votacao_id: v.id,
          data: v.data,
          orgao: v.orgao,
          proposicao: v.proposicao,
          descricao: v.descricao,
          voto: voto.voto,
          partido_na_data: voto.partido,
          orientacao_partido: null,
          orientacao_partido_bancada: null,
          orientacao_governo: null,
          fonte_id: v.fonte_id,
          url_origem: v.url_origem,
          capturado_em: v.capturado_em,
        })),
    );
    if (registros.length === 0) {
      continue;
    }
    const anos = [...new Set(registros.map((r) => Number(r.data.slice(0, 4))))];
    perfil.blocos.votos.total = registros.length;
    perfil.blocos.votos.por_tipo = {};
    for (const { voto } of registros) {
      const chave = voto ?? '(vazio na fonte)';
      perfil.blocos.votos.por_tipo[chave] = (perfil.blocos.votos.por_tipo[chave] ?? 0) + 1;
    }
    perfil.blocos.votos.arquivos = anos.map((ano) => {
      const doAno = registros.filter((r) => r.data.startsWith(String(ano)));
      const caminho = `politicos/${perfil.id}/votos-${ano}.json.gz`;
      dados.set(caminho, gzipSync(JSON.stringify({ politico_id: perfil.id, tipo: 'votos', ano, gerado_em: GERADO_EM, registros: doAno })));
      return { ano, caminho, total: doAno.length };
    });
  }
}

/** Índice, listas e votações nominais (ADR-0143). A casa e o ano de cada votação saem dela mesma, como no ETL. */
async function montarVotacoes(raizSchemas, dados, perfis) {
  const plenario = await lerJson(raizSchemas, 'votacao/votacao.json');
  const comissao = await lerJson(raizSchemas, 'votacao/comissao-sem-partido.json');
  const lista = await lerJson(raizSchemas, 'votacoes/lista.json');
  const indice = await lerJson(raizSchemas, 'votacoes_indice/indice.json');

  // Id com maiúscula: o nome do arquivo é outro, e o site precisa chegar a ele só pelo id.
  const semMateria = { objeto: null, materia: null, temas: null, autoria: null, votacoes_da_materia: 1 };
  const semProposicao = { ...plenario, ...lista.votacoes[1], ...semMateria, orientacao_governo: null, orientacoes: [], votos: plenario.votos.slice(0, 2).map((v) => ({ ...v, voto: 'Sim' })) };
  delete semProposicao.caminho;
  delete semProposicao.ementa;
  delete semProposicao.falas;
  // Um ano anterior, para a troca de ano ter para onde ir. A proposta tem mais autores do que a página mostra de uma vez.
  const anterior = {
    ...plenario,
    id: '8000001-3',
    data: '2025-04-02',
    proposicao: 'PEC 3/2025',
    descricao: 'Rejeitada a emenda. Prejudicado o Projeto de Lei nº 1.234, de 2024.',
    objeto: 'parte',
    materia: { ...plenario.materia, id_fonte: '8000001', ementa: 'Acrescenta parágrafo a um artigo fictício.' },
    temas: { ...plenario.temas, nomes: ['Educação'] },
    autoria: {
      ...plenario.autoria,
      autores: [{ nome: 'Ana Exemplo', politico_id: 'cam-900001' }, ...Array.from({ length: 13 }, (_, i) => ({ nome: `Pessoa Autora ${i + 2}` }))],
      apoiadores: 0,
    },
    votacoes_da_materia: 1,
    falas: undefined,
  };

  const casas = structuredClone(indice.casas);
  casas[0].anos.push({ ano: 2025, caminho: 'votacoes/camara-2025.json.gz', total: 1 });
  casas[0].total++;
  casas[0].ementas++;
  casas[0].temas++;
  casas[0].objetos++;
  dados.set('votacoes/index.json', { ...indice, total: indice.total + 1, casas });

  const cabecalho = ({ id, data, orgao, proposicao, descricao, objeto, materia, temas, autoria, por_voto, total }, caminho) => ({
    id,
    data,
    orgao,
    proposicao,
    descricao,
    ...(objeto ? { objeto } : {}),
    ementa: materia?.ementa ?? null,
    ...(temas ? { temas: temas.nomes } : {}),
    ...(materia ? { materia_id: materia.id_fonte } : {}),
    ...(autoria ? { autores: autoria.autores.map((a) => a.nome) } : {}),
    por_voto,
    total,
    caminho,
  });
  const publicar = (caminho, documento) => dados.set(caminho, gzipSync(JSON.stringify(documento)));
  publicar('votacoes/camara-2026.json.gz', lista);
  publicar(lista.votacoes[0].caminho, plenario);
  publicar(lista.votacoes[1].caminho, semProposicao);
  publicar('votacoes/camara-2025.json.gz', { ...lista, ano: 2025, votacoes: [cabecalho(anterior, 'votacoes/camara/8000001-3.json.gz')] });
  publicar('votacoes/camara/8000001-3.json.gz', anterior);
  publicar('votacoes/alesp-2026.json.gz', { ...lista, casa: 'alesp', votacoes: [cabecalho(comissao, 'votacoes/alesp/comissao-900-901.json.gz')] });
  publicar('votacoes/alesp/comissao-900-901.json.gz', comissao);
  montarVotosDosPerfis(perfis, [plenario, semProposicao, anterior], dados);
}

/** Proposições de uma pessoa: uma com tema e outra sem, para o filtro da lista (ADR-0154), e uma votada, no ano anterior (ADR-0155). */
function montarProposicoes(perfil, dados) {
  const { recentes: [molde], ...bloco } = BLOCOS_DE_CARAGUATATUBA.proposicoes;
  const fonte = { fonte_id: 'camara-arquivos', url_origem: 'https://dadosabertos.camara.leg.br/arquivos/proposicoes/json/proposicoes-2026.json', capturado_em: GERADO_EM };
  const registros = [
    { ...molde, ...fonte, id_fonte: '9101', tipo: 'PL', numero: 12, identificacao: 'PL 12/2026', ementa: 'Dispõe sobre uma escola fictícia.', temas: ['Educação'], situacao: 'Transformado em Norma Jurídica', proponente: true, destino: 'norma', norma: 'Lei Ordinária 99999/2026', autores_total: 27 },
    { ...molde, ...fonte, id_fonte: '9102', tipo: 'REQ', numero: 13, identificacao: 'REQ 13/2026', ementa: 'Requer uma audiência fictícia.' },
  ];
  const votada = { ...molde, ...fonte, id_fonte: '8000001', tipo: 'PEC', numero: 3, ano: 2025, identificacao: 'PEC 3/2025', data_apresentacao: '2025-02-11', temas: ['Educação'], votacoes: 1, situacao: 'Tramitando em Conjunto', proponente: false, destino: 'apensado', autores_total: 3 };
  const porAno = new Map([[2026, registros], [2025, [votada]]]);
  const arquivos = [...porAno].map(([ano, doAno]) => ({ ano, caminho: `politicos/${perfil.id}/proposicoes-${ano}.json.gz`, total: doAno.length }));
  perfil.blocos.proposicoes = { ...bloco, fontes: [fonte], total: 3, por_tipo: { PEC: 1, PL: 1, REQ: 1 }, arquivos, recentes: [...registros, votada] };
  for (const { ano, caminho } of arquivos) {
    dados.set(caminho, gzipSync(JSON.stringify({ politico_id: perfil.id, tipo: 'proposicoes', ano, gerado_em: GERADO_EM, registros: porAno.get(ano) })));
  }
}

/**
 * Tudo o que o site lê em /dados, por caminho relativo. O valor é um objeto JSON, um texto ou um Buffer.
 * @param {string} raizWeb pasta web/ do repositório
 */
export async function montarDados(raizWeb) {
  const raizSchemas = join(raizWeb, '..', 'schemas');
  const moldes = {};
  for (const [nome, relativo] of Object.entries(MOLDES)) {
    moldes[nome] = await lerJson(raizSchemas, relativo);
  }
  const execucao = await lerJson(raizSchemas, 'execucao/execucao.json');
  const detalheDespesas = await lerJson(raizSchemas, 'detalhe/despesas.json');
  const detalheEmendas = await lerJson(raizSchemas, 'detalhe/emendas.json');

  const dados = new Map();
  const perfis = PESSOAS.map((pessoa) => perfilDe(moldes[pessoa.molde], pessoa));
  // Um segundo ano de despesas, com um estorno, para a lista de todos os anos (ADR-0148).
  const estorno = { ...detalheDespesas.registros[0], data: '2025-08-12', ano: 2025, mes: 8, valor: -50.25 };
  const { despesas } = perfis[0].blocos;
  despesas.arquivos.push({ ano: 2025, caminho: `politicos/${perfis[0].id}/despesas-2025.json.gz`, total: 1 });
  despesas.total++;
  montarProposicoes(perfis[0], dados);
  perfis[0].custo_do_mandato = `politicos/${perfis[0].id}/custo.json.gz`;
  const custo = { ...(await lerJson(raizSchemas, 'custo/duas-casas.json')), id: perfis[0].id };
  dados.set(perfis[0].custo_do_mandato, gzipSync(JSON.stringify(custo)));
  for (const perfil of perfis) {
    for (const bloco of ['votos', 'despesas']) {
      for (const arquivo of perfil.blocos[bloco]?.arquivos ?? []) {
        const registros = arquivo.ano === 2025 ? [estorno] : detalheDespesas.registros;
        const detalhe = { ...detalheDespesas, politico_id: perfil.id, tipo: bloco, ano: arquivo.ano, registros: bloco === 'despesas' ? registros : [] };
        dados.set(arquivo.caminho, gzipSync(JSON.stringify(detalhe)));
      }
    }
    for (const arquivo of perfil.blocos.emendas?.arquivos ?? []) {
      const registros = detalheEmendas.registros.map((r) => ({ ...r, ano: arquivo.ano }));
      const detalhe = { ...detalheEmendas, politico_id: perfil.id, ano: arquivo.ano, registros };
      dados.set(arquivo.caminho, gzipSync(JSON.stringify(detalhe)));
    }
  }
  dados.set('index.json', { gerado_em: GERADO_EM, total: perfis.length, politicos: perfis.map(entradaDoIndice), aliases: {} });
  dados.set('fontes.json', FONTES);
  dados.set('casas.json', await lerJson(raizSchemas, 'casas/casas.json'));
  await montarVotacoes(raizSchemas, dados, perfis);
  dados.set('eleitos/2026.json', await lerJson(raizSchemas, 'eleitos/2026.json'));
  dados.set('fornecedores/index.json.gz', gzipSync(JSON.stringify(await lerJson(raizSchemas, 'fornecedores/index.json'))));
  dados.set('fornecedores/003.json.gz', gzipSync(JSON.stringify(await lerJson(raizSchemas, 'fornecedor/003.json'))));
  dados.set('emendas/index.json.gz', gzipSync(JSON.stringify(await lerJson(raizSchemas, 'emendas_indice/indice.json'))));
  for (const lugar of ['rn-campo-grande', 'sp', 'sp-santa-barbara-d-oeste']) {
    dados.set(`emendas/lugares/${lugar}.json.gz`, gzipSync(JSON.stringify(await lerJson(raizSchemas, `emendas_lugar/${lugar}.json`))));
  }
  for (const pessoa of ['cam-900001', 'cam-900002']) {
    dados.set(`emendas/apoios/${pessoa}.json.gz`, gzipSync(JSON.stringify(await lerJson(raizSchemas, `emendas_apoios/${pessoa}.json`))));
  }
  dados.set('emendas/coletivas.json.gz', gzipSync(JSON.stringify(await lerJson(raizSchemas, 'emendas_coletivas/coletivas.json'))));
  for (const autor of ['9000', '9001', '7125']) {
    dados.set(`emendas/autores/${autor}.json.gz`, gzipSync(JSON.stringify(await lerJson(raizSchemas, `emendas_autor/${autor}.json`))));
  }
  dados.set('_meta/execucao.json', execucao);

  const csv = 'id,nome,cargo\ncam-900001,Ana Exemplo,deputado_federal\n';
  const arquivos = [
    { arquivo: 'politicos.csv', formato: 'CSV', titulo: 'Todos os políticos catalogados', descricao: 'Consolidado nacional de todos os parlamentares e governantes', total_registros: perfis.length, tamanho_bytes: csv.length },
    { arquivo: 'politicos-federal.csv', formato: 'CSV', titulo: 'Esfera Federal', descricao: 'Deputados federais, senadores e Presidência da República', total_registros: 6, tamanho_bytes: csv.length },
    { arquivo: 'politicos-SP.csv', formato: 'CSV', titulo: 'São Paulo', descricao: 'Políticos de São Paulo', total_registros: 9, tamanho_bytes: csv.length },
  ];
  dados.set('dumps/manifest.json', { gerado_em: GERADO_EM, total_arquivos: arquivos.length, arquivos });
  for (const { arquivo } of arquivos) {
    dados.set(`dumps/${arquivo}`, csv);
  }
  // O perfil sai compactado, como no ETL (ADR-0193). Fica para o fim: os passos acima ainda mexem nos perfis.
  for (const perfil of perfis) {
    dados.set(`politicos/${perfil.id}.json.gz`, gzipSync(JSON.stringify(perfil)));
  }
  return dados;
}
