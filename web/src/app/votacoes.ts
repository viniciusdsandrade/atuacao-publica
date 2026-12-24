import type { Celula, Planilha } from './csv';
import type { Bancada, CasaComVotacoes, ObjetoDaVotacao, Registro, Votacao, VotacaoNaLista, VotoNaVotacao } from './modelo';

// Regras das votações nominais (ADR-0143). `casaDaFonte` e `arquivoDaVotacao` repetem etl/Votacoes.java:
// o endereço da votação sai do próprio voto do perfil, sem consultar o índice.

/** Casa da votação: o começo do fonte_id, até o hífen. */
export function casaDaFonte(fonteId: string): string {
  return fonteId.split('-', 1)[0];
}

/** Identifica a votação entre todas as casas: o id só é único dentro de cada uma. */
export function chaveDaVotacao(casa: string, id: unknown): string {
  return `${casa} ${id}`;
}

/** O voto com o que foi votado, a ementa, os temas e os autores, que só estão na lista de votações da casa. */
export function comMateria(r: Registro, materia: Partial<Pick<VotacaoNaLista, 'objeto' | 'ementa' | 'temas' | 'autores'>> | undefined): Registro {
  return {
    ...r,
    ...(materia?.objeto ? { objeto: materia.objeto } : {}),
    ementa: materia?.ementa ?? null,
    ...(materia?.temas ? { temas: materia.temas } : {}),
    ...(materia?.autores ? { autores: materia.autores } : {}),
  };
}

/** Nome do arquivo da votação, sem maiúscula nem caractere que precise de escape em URL. */
export function arquivoDaVotacao(id: string): string {
  let nome = '';
  for (let i = 0; i < id.length; i++) {
    const c = id[i];
    if (/[a-z0-9.-]/.test(c)) {
      nome += c;
    } else if (/[A-Z]/.test(c)) {
      nome += '~' + c.toLowerCase();
    } else {
      nome += '~~' + c.charCodeAt(0).toString(16).padStart(4, '0');
    }
  }
  return nome;
}

/** Votos, na ordem em que as páginas os mostram. O resto do que a fonte registra (ausência, licença, presidência) vai em "Outros registros". */
const VOTOS = ['Sim', 'Favorável', 'Não', 'Contrário', 'Em separado', 'Abstenção', 'ABSTER', 'Em branco', 'Obstrução', 'Votou', 'votou', 'Secreto'];
export const OUTROS_REGISTROS = 'Outros registros';
export const VAZIO_NA_FONTE = '(vazio na fonte)';

/** Nome por extenso das siglas de voto do Senado, como a fonte publica em `descricaoVotoParlamentar`. */
const SIGLAS_DO_SENADO: Record<string, string> = {
  AP: 'Atividade parlamentar',
  LAP: 'Licença paternidade ou ao adotante',
  LG: 'Licença à gestante',
  LP: 'Licença particular',
  LS: 'Licença saúde',
  MIS: 'Missão da Casa no País ou no exterior',
  NA: 'Dispositivo não citado',
  NCom: 'Não compareceu',
  'P-NRV': 'Presente, não registrou voto',
  'P-OD': 'Presente, obstrução declarada',
};

/** Voto por extenso, quando a fonte usa sigla. As siglas só valem no Senado: "NA" em outra casa pode ser outra coisa. */
export function votoPorExtenso(casa: string, voto: string): string | null {
  return casa === 'senado' ? (SIGLAS_DO_SENADO[voto] ?? null) : null;
}

const ORGAOS: Record<string, string> = { PLEN: 'Plenário', SF: 'Plenário do Senado', CN: 'Congresso Nacional' };

/** Órgão da votação: sigla conhecida por extenso; as outras, como na fonte. */
export function rotuloDoOrgao(orgao: string | null): string | null {
  return orgao === null ? null : (ORGAOS[orgao] ?? orgao);
}

/** Descrições de algumas casas passam de mil letras. */
const TAMANHO_DO_RESUMO = 160;

/**
 * Como chamar a votação numa lista: a proposição ou, sem ela, o começo da descrição.
 * A Assembleia de Goiás, por exemplo, publica o autor e o assunto, mas não o número da matéria.
 */
export function nomeDaVotacao(proposicao: string | null, descricao: string | null): string | null {
  if (proposicao) {
    return proposicao;
  }
  const texto = (descricao ?? '').replace(/\s+/g, ' ').trim();
  if (texto.length <= TAMANHO_DO_RESUMO) {
    return texto || null;
  }
  const corte = texto.lastIndexOf(' ', TAMANHO_DO_RESUMO);
  return texto.slice(0, corte > 0 ? corte : TAMANHO_DO_RESUMO) + '…';
}

/** Tipos de matéria por extenso, sem acento, com a sigla da Câmara dos Deputados. */
const SIGLA_POR_EXTENSO: Record<string, string> = {
  'proposta de emenda a constituicao': 'PEC',
  'proposta de emenda constitucional': 'PEC',
  'projeto de emenda constitucional': 'PEC',
  'projeto de lei complementar': 'PLP',
  'projeto de lei de conversao': 'PLV',
  'projeto de lei ordinaria': 'PL',
  'projeto de lei': 'PL',
  'projeto de decreto legislativo': 'PDL',
  'projeto decreto legislativo': 'PDL',
  'projeto de resolucao legislativa': 'PRL',
  'projeto de resolucao': 'PRC',
  'medida provisoria': 'MPV',
};
/** As mesmas matérias nas assembleias e nas câmaras municipais. No Congresso, "PLC" é o projeto de lei da Câmara. */
const SIGLA_FORA_DO_CONGRESSO: Record<string, string> = { PLP: 'PLC', PRC: 'PR' };
const MATERIA_POR_EXTENSO = new RegExp(
  `(${Object.keys(SIGLA_POR_EXTENSO).join('|')})(?: do (?:governo|estado))? (?:n ?\\S{0,2} ?)?(\\d[\\d.]*)(?:-[a-z])?,? ?(?:de (\\d{4})|/ ?(\\d{4}|\\d{2})\\b)`,
  'g',
);

/** Matérias escritas por extenso num texto, com a sigla: "Projeto de Lei nº 4.162, de 2019" vira "PL 4162/2019". */
export function materiasCitadas(casa: string, texto: string | null): string[] {
  const limpo = (texto ?? '').normalize('NFD').replace(/\p{M}/gu, '').replace(/\s+/g, ' ').toLowerCase();
  return [...limpo.matchAll(MATERIA_POR_EXTENSO)].map(([, tipo, numero, porExtenso, daBarra]) => {
    const sigla = SIGLA_POR_EXTENSO[tipo];
    const ano = porExtenso ?? (daBarra.length === 4 ? daBarra : (daBarra < '50' ? '20' : '19') + daBarra);
    const noCongresso = casa === 'camara' || casa === 'senado';
    return `${noCongresso ? sigla : (SIGLA_FORA_DO_CONGRESSO[sigla] ?? sigla)} ${Number(numero.replaceAll('.', ''))}/${ano}`;
  });
}

/**
 * Siglas das matérias que a votação escreve por extenso. Só para a busca (ADR-0151): o SAPL escreve "Projeto de Lei
 * Complementar nº 12 de 2025", o veto só cita o projeto na ementa, e a Câmara vota a apensada na matéria principal.
 */
export function siglasDaVotacao(casa: string, v: { proposicao: string | null; descricao: string | null; ementa: string | null }): string[] {
  // "Veto a Projeto de Lei nº 5 de 2024": o número no nome do veto é o do próprio veto.
  const nome = /^veto/i.test(v.proposicao ?? '') ? null : v.proposicao;
  return [nome, v.descricao, v.ementa].flatMap((texto) => materiasCitadas(casa, texto));
}

/** Número e ano de cada matéria de um texto: "nº 4.162, de 2019" e "PL 4162/2019" dão "4162/2019". */
function numerosDeMateria(texto: string): string[] {
  const limpo = texto.replace(/(\d)\.(?=\d{3})/g, '$1').replace(/(\d)(?:-[A-Z])?,? de (?=\d{4}\b)/g, '$1/');
  return limpo.match(/\d+\/\d{4}\b/g) ?? [];
}

/**
 * Matérias citadas na descrição quando ela não cita a da votação: a proposição apensada é votada na matéria principal (ADR-0155).
 * Só o número e o ano contam: "PDC 861/2017" e "Projeto de Decreto Legislativo nº 861, de 2017" são a mesma matéria.
 */
export function outrasMateriasCitadas(casa: string, v: { proposicao: string | null; descricao: string | null }): string[] {
  const daVotacao = numerosDeMateria(v.proposicao ?? '');
  const citadas = [...new Set(materiasCitadas(casa, v.descricao))];
  const naDescricao = [...citadas, v.descricao ?? ''].flatMap(numerosDeMateria);
  return naDescricao.some((numero) => daVotacao.includes(numero)) ? [] : citadas;
}

/** " (PEC 293/2004)", para a lista dizer de qual matéria são a ementa, a autoria e os temas. Vazio quando não há dúvida. */
export function marcaDaMateria(casa: string, v: { proposicao: string | null; descricao: string | null }): string {
  return v.proposicao && outrasMateriasCitadas(casa, v).length > 0 ? ` (${v.proposicao})` : '';
}

export interface ContagemDeVoto {
  voto: string;
  total: number;
}

function posicao(voto: string): number {
  const i = VOTOS.indexOf(voto);
  return i === -1 ? VOTOS.length : i;
}

/** Contagem por voto numa ordem fixa, igual em todas as votações: os votos primeiro, depois os outros registros em ordem alfabética. */
export function contagemDosVotos(porVoto: Record<string, number>): ContagemDeVoto[] {
  return Object.entries(porVoto)
    .map(([voto, total]) => ({ voto, total }))
    .sort((a, b) => posicao(a.voto) - posicao(b.voto) || a.voto.localeCompare(b.voto, 'pt-BR'));
}

/** Voto de um registro do perfil, como a tabela o mostra. */
export function votoDoRegistro(r: Registro): string {
  return textoOuNulo(r['voto']) ?? VAZIO_NA_FONTE;
}

/**
 * Votos de uma pessoa para o seletor (ADR-0180). O escolhido entra com zero quando a lista não o tem:
 * a pessoa precisa ver o filtro para poder tirá-lo.
 */
export function votosDaLista(registros: Registro[], escolhido: string): ContagemDeVoto[] {
  const porVoto = new Map<string, number>(escolhido ? [[escolhido, 0]] : []);
  for (const voto of registros.map(votoDoRegistro)) {
    porVoto.set(voto, (porVoto.get(voto) ?? 0) + 1);
  }
  return contagemDosVotos(Object.fromEntries(porVoto));
}

/** A mesma contagem em uma linha: os votos um a um e o resto somado. */
export function resumoDosVotos(porVoto: Record<string, number>): ContagemDeVoto[] {
  const contagem = contagemDosVotos(porVoto);
  const votos = contagem.filter((c) => VOTOS.includes(c.voto));
  const outros = contagem.filter((c) => !VOTOS.includes(c.voto)).reduce((soma, c) => soma + c.total, 0);
  return outros > 0 ? [...votos, { voto: OUTROS_REGISTROS, total: outros }] : votos;
}

/** O que foi votado, na ordem do seletor (ADR-0182). */
const OBJETOS: Record<ObjetoDaVotacao, string> = {
  texto: 'Texto principal',
  parte: 'Destaque ou emenda',
  requerimento: 'Requerimento',
  parecer: 'Parecer em comissão',
  indicacao: 'Indicação de autoridade',
  outro: 'Outra decisão',
};

/** null quando a votação não tem objeto ou o valor não é um deles, como num endereço escrito à mão. */
export function rotuloDoObjeto(objeto: unknown): string | null {
  return typeof objeto === 'string' && Object.hasOwn(OBJETOS, objeto) ? OBJETOS[objeto as ObjetoDaVotacao] : null;
}

/** "O que foi votado: Destaque ou emenda", para a linha de uma votação. */
export function textoDoObjeto(objeto: unknown): string | null {
  const rotulo = rotuloDoObjeto(objeto);
  return rotulo && `O que foi votado: ${rotulo}`;
}

export interface ContagemDeObjeto {
  objeto: string;
  rotulo: string;
  total: number;
}

/** O que foi votado numa lista, para o seletor. Como o voto, o escolhido entra com zero quando a lista não o tem. */
export function objetosDaLista(objetos: unknown[], escolhido: string): ContagemDeObjeto[] {
  return Object.entries(OBJETOS)
    .map(([objeto, rotulo]) => ({ objeto, rotulo, total: objetos.filter((o) => o === objeto).length }))
    .filter((c) => c.total > 0 || c.objeto === escolhido);
}

/**
 * Temas de uma lista para o seletor, em ordem alfabética (ADR-0154). O escolhido entra mesmo quando nada na lista é dele:
 * a pessoa precisa ver o filtro para poder tirá-lo.
 */
export function temasDaLista(listas: (string[] | null | undefined)[], escolhido: string): string[] {
  const temas = new Set(escolhido ? [escolhido] : []);
  for (const daVez of listas) {
    daVez?.forEach((t) => temas.add(t));
  }
  return [...temas].sort((a, b) => a.localeCompare(b, 'pt-BR'));
}

/** Votos e proposições têm temas, quando a fonte os publica. */
export function temasDoRegistro(r: Registro): string[] {
  return Array.isArray(r['temas']) ? r['temas'] : [];
}

/** "Tema: Saúde" ou "Temas: Educação; Saúde", para a linha de uma votação. */
export function textoDosTemas(temas: string[] | undefined, marca = ''): string | null {
  return temas?.length ? `${temas.length === 1 ? 'Tema' : 'Temas'}${marca}: ${temas.join('; ')}` : null;
}

/** Quantos autores uma linha mostra pelo nome. Há proposta de emenda com mais de cem. */
const AUTORES_NA_LINHA = 3;

/** "Autoria: Ana, Bruno e Carla" ou "Autoria: Ana, Bruno, Carla e mais 9" (ADR-0155). O perfil traz só os primeiros nomes e o total. */
export function textoDaAutoria(autores: string[] | undefined, marca = '', total = autores?.length ?? 0): string | null {
  if (!autores?.length) {
    return null;
  }
  const nomes = autores.slice(0, AUTORES_NA_LINHA);
  const resto = total > nomes.length ? `mais ${total - nomes.length}` : nomes.length > 1 ? nomes.pop() : null;
  return `Autoria${marca}: ${nomes.join(', ')}${resto ? ` e ${resto}` : ''}`;
}

/** Matéria da votação, como vai no endereço: o id da fonte ou, na casa que não o publica, o nome (ADR-0155). */
export function chaveDaMateria(v: Pick<VotacaoNaLista, 'materia_id' | 'proposicao'>): string | null {
  return v.materia_id ?? v.proposicao;
}

/** No endereço, no lugar da casa: todas numa lista só (ADR-0152). */
export const TODAS_AS_CASAS = 'todas';

/** "Assembleia Legislativa do Estado da Bahia" vira "Assembleia da Bahia", para caber numa coluna. */
export function nomeCurtoDaCasa(nome: string): string {
  return nome.replace(' Legislativa do Estado', '');
}

/** Anos com votação em alguma das casas, do mais novo para o mais antigo, com a soma delas. */
export function anosDasCasas(casas: Pick<CasaComVotacoes, 'anos'>[]): { ano: number; total: number }[] {
  const totais = new Map<number, number>();
  for (const { ano, total } of casas.flatMap((c) => c.anos)) {
    totais.set(ano, (totais.get(ano) ?? 0) + total);
  }
  return [...totais].map(([ano, total]) => ({ ano, total })).sort((a, b) => b.ano - a.ano);
}

/** Uma votação da lista com a casa dela: o mesmo id existe em casas diferentes. */
export interface VotacaoDaCasa {
  casa: CasaComVotacoes;
  v: VotacaoNaLista;
}

/** Listas de várias casas numa só, da votação mais nova para a mais antiga. No mesmo dia, na ordem em que as casas vieram. */
export function daMaisNova(votacoes: VotacaoDaCasa[]): VotacaoDaCasa[] {
  return [...votacoes].sort((a, b) => (a.v.data === b.v.data ? 0 : a.v.data < b.v.data ? 1 : -1));
}

/** Uma linha por votação, com uma coluna por voto (ADR-0153). A página da votação traz a fonte e a data de captura. */
export function planilhaDeVotacoes(arquivo: string, votacoes: VotacaoDaCasa[], pagina: (casa: string, id: string) => string): Planilha {
  const contagens = votacoes.map(({ v }) => new Map(resumoDosVotos(v.por_voto).map((c) => [c.voto, c.total])));
  const votos = [...VOTOS, OUTROS_REGISTROS].filter((voto) => contagens.some((c) => c.has(voto)));
  return {
    arquivo,
    colunas: ['Data', 'Casa', 'Órgão', 'Proposição', 'Descrição', 'O que foi votado', 'Ementa', 'Temas', 'Autores', ...votos, 'Total', 'Página da votação'],
    linhas: votacoes.map(({ casa, v }, i): Celula[] => [
      v.data,
      casa.nome,
      rotuloDoOrgao(v.orgao),
      v.proposicao,
      v.descricao,
      rotuloDoObjeto(v.objeto),
      v.ementa,
      v.temas,
      v.autores,
      ...votos.map((voto) => contagens[i].get(voto) ?? 0),
      v.total,
      pagina(casa.casa, v.id),
    ]),
  };
}

/** Uma linha por pessoa. A votação se repete em cada uma: quem junta planilhas não perde de onde o voto veio (ADR-0153). */
export function planilhaDosVotos(arquivo: string, nomeDaCasa: string, v: Votacao, votos: (VotoNaVotacao & { valor: string; detalhe: string | null })[]): Planilha {
  return {
    arquivo,
    colunas: [
      ...['Casa', 'Id da votação', 'Data', 'Órgão', 'Proposição', 'Descrição', 'O que foi votado', 'Ementa', 'Temas', 'Autores'],
      ...['Pessoa', 'Id da pessoa', 'Partido na data', 'UF', 'Voto', 'Voto por extenso', 'Fonte', 'Endereço na fonte', 'Capturado em (UTC)'],
    ],
    linhas: votos.map((voto): Celula[] => [
      ...[nomeDaCasa, v.id, v.data, rotuloDoOrgao(v.orgao), v.proposicao, v.descricao, rotuloDoObjeto(v.objeto)],
      ...[v.materia?.ementa, v.temas?.nomes, v.autoria?.autores.map((a) => a.nome)],
      ...[voto.nome, voto.politico_id, voto.partido, voto.uf, voto.valor, voto.detalhe],
      ...[v.fonte_id, voto.url_origem ?? v.url_origem, v.capturado_em],
    ]),
  };
}

/** Rótulo da bancada na tela: a Câmara abrevia "Bloco" e "Federação". */
export function rotuloDaBancada(bancada: string): string {
  return bancada.replace(/^Bl /, 'Bloco ').replace(/^Fdr /, 'Federação ');
}

export interface GrupoDeBancadas {
  /** null: a fonte lista a bancada sem dizer a orientação. */
  orientacao: string | null;
  bancadas: Bancada[];
}

function lugarDaOrientacao(orientacao: string | null): number {
  if (orientacao === null) {
    return 3;
  }
  // A Câmara escreve "Sim", e o Senado, "SIM".
  const i = ['sim', 'não'].indexOf(orientacao.toLowerCase());
  return i === -1 ? 2 : i;
}

/** Bancadas juntas pela orientação: "Sim" e "Não" primeiro, as outras em ordem alfabética e, por último, as sem orientação. */
export function bancadasPorOrientacao(bancadas: Bancada[]): GrupoDeBancadas[] {
  const grupos = new Map<string | null, Bancada[]>();
  for (const b of bancadas) {
    grupos.set(b.orientacao, [...(grupos.get(b.orientacao) ?? []), b]);
  }
  return [...grupos]
    .map(([orientacao, delas]) => ({ orientacao, bancadas: delas }))
    .sort(
      (a, b) => lugarDaOrientacao(a.orientacao) - lugarDaOrientacao(b.orientacao) || (a.orientacao ?? '').localeCompare(b.orientacao ?? '', 'pt-BR'),
    );
}

export interface LinhaDePartido {
  partido: string;
  /** Votos de cada coluna, na ordem de `colunas`. */
  votos: number[];
  outros: number;
  total: number;
}

export interface TabelaPorPartido {
  colunas: string[];
  temOutros: boolean;
  linhas: LinhaDePartido[];
}

/**
 * Votos por partido na data, em ordem alfabética do partido. Vazia quando a fonte não informa o partido de ninguém.
 * Quem está sem partido na fonte fica na última linha.
 */
export function votosPorPartido(votos: { partido: string | null; voto: string | null }[]): TabelaPorPartido {
  if (!votos.some((v) => v.partido)) {
    return { colunas: [], temOutros: false, linhas: [] };
  }
  const presentes = new Set(votos.map((v) => v.voto));
  const colunas = VOTOS.filter((c) => presentes.has(c));
  const linhas = new Map<string, LinhaDePartido>();
  for (const v of votos) {
    const partido = v.partido ?? '';
    let linha = linhas.get(partido);
    if (!linha) {
      linha = { partido, votos: colunas.map(() => 0), outros: 0, total: 0 };
      linhas.set(partido, linha);
    }
    const coluna = v.voto === null ? -1 : colunas.indexOf(v.voto);
    if (coluna === -1) {
      linha.outros++;
    } else {
      linha.votos[coluna]++;
    }
    linha.total++;
  }
  const ordenadas = [...linhas.values()].sort(
    (a, b) => Number(a.partido === '') - Number(b.partido === '') || a.partido.localeCompare(b.partido, 'pt-BR'),
  );
  return { colunas, temOutros: ordenadas.some((l) => l.outros > 0), linhas: ordenadas };
}

/**
 * Votos que dizem como a pessoa votou. "Votou" e "Secreto" só dizem que votou, e o voto em separado é o texto de cada um:
 * dois deles não são o mesmo voto.
 */
const VOTOS_ABERTOS = new Set(['Sim', 'Favorável', 'Não', 'Contrário', 'Abstenção', 'ABSTER', 'Em branco', 'Obstrução']);

export interface VotacaoEmComum {
  casa: string;
  id: string;
  data: string;
  proposicao: string | null;
  descricao: string | null;
  /** Não vem nos votos, nem os temas, nem os autores, nem o objeto: a página os busca na lista da casa (ADR-0150, ADR-0154, ADR-0155 e ADR-0182). */
  ementa: string | null;
  objeto?: ObjetoDaVotacao;
  temas?: string[];
  autores?: string[];
  votos: [string | null, string | null];
  /** null: um dos registros não é voto aberto, e não há o que comparar. */
  comparacao: 'igual' | 'diferente' | null;
}

function chaveDoVoto(r: Registro): string {
  return chaveDaVotacao(casaDaFonte(r.fonte_id), r['votacao_id']);
}

export function textoOuNulo(valor: unknown): string | null {
  return typeof valor === 'string' && valor !== '' ? valor : null;
}

/** Votações em que as duas pessoas têm registro, na ordem dos votos da primeira (ADR-0149). */
export function votacoesEmComum(daPrimeira: Registro[], daSegunda: Registro[]): VotacaoEmComum[] {
  const segunda = new Map(daSegunda.map((r) => [chaveDoVoto(r), r]));
  return daPrimeira.flatMap((r) => {
    const outro = segunda.get(chaveDoVoto(r));
    if (!outro) {
      return [];
    }
    const a = textoOuNulo(r['voto']);
    const b = textoOuNulo(outro['voto']);
    const comparaveis = a !== null && b !== null && VOTOS_ABERTOS.has(a) && VOTOS_ABERTOS.has(b);
    return [
      {
        casa: casaDaFonte(r.fonte_id),
        id: String(r['votacao_id']),
        data: String(r['data']),
        proposicao: textoOuNulo(r['proposicao']),
        descricao: textoOuNulo(r['descricao']),
        ementa: null,
        votos: [a, b],
        comparacao: comparaveis ? (a === b ? 'igual' : 'diferente') : null,
      },
    ];
  });
}
