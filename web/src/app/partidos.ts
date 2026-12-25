// História dos partidos (ADR-0181): registro, fusões, incorporações, mudanças de nome e federações.
// Transcrição da relação que o TSE publica. Nenhuma frase aqui é opinião nem resumo do que o partido defende.
// Sem Angular e sem importar outro módulo: o site e o gerador das páginas estáticas (web/paginas) usam as mesmas funções.

/** Páginas do TSE e a cópia arquivada que foi transcrita. O TSE recusa o coletor do projeto, e a conferência é manual. */
export const FONTE_DOS_PARTIDOS = {
  url: 'https://www.tse.jus.br/partidos/partidos-registrados-no-tse',
  copia: 'https://web.archive.org/web/20261209023120/https://www.tse.jus.br/partidos/partidos-registrados-no-tse',
  copiadaEm: '2026-12-09',
} as const;

export const FONTE_DAS_FEDERACOES = {
  url: 'https://www.tse.jus.br/partidos/federacoes-registradas-no-tse/federacoes-partidarias-registradas-no-tse',
  copia:
    'https://web.archive.org/web/20261205102634/https://www.tse.jus.br/partidos/federacoes-registradas-no-tse/federacoes-partidarias-registradas-no-tse',
  copiadaEm: '2026-12-05',
} as const;

export const LEI_DOS_PARTIDOS = 'https://www.planalto.gov.br/ccivil_03/leis/l9096.htm';

const NORMA = 'https://normas.leg.br/?urn=urn:lex:br:federal:';

/** As regras sobre partidos antes da lei de hoje, cada uma com o texto oficial (ADR-0190). */
export const REGRAS_ANTERIORES: readonly { data: string; norma: string; url: string; texto: string }[] = [
  { data: '1937-12-02', norma: 'Decreto-Lei 37', url: `${NORMA}decreto.lei:1937-12-02;37`, texto: 'Dissolve todos os partidos políticos.' },
  {
    data: '1945-05-28',
    norma: 'Decreto-Lei 7.586',
    url: 'https://www.planalto.gov.br/ccivil_03/decreto-lei/1937-1946/del7586.htm',
    texto: 'Volta a haver partidos nacionais: associações de pelo menos dez mil eleitores, de cinco ou mais circunscrições.',
  },
  { data: '1965-10-27', norma: 'Ato Institucional 2', url: 'https://legis.senado.leg.br/norma/584054', texto: 'Extingue os partidos existentes e cancela os registros.' },
  {
    data: '1965-11-20',
    norma: 'Ato Complementar 4',
    url: 'https://legis.senado.leg.br/norma/372474',
    texto: 'Deputados e senadores criam organizações com atribuições de partido. No início de 1966 ficam organizadas duas: a Arena, do governo, e o MDB, de oposição.',
  },
  { data: '1979-12-20', norma: 'Lei 6.767', url: `${NORMA}lei:1979-12-20;6767`, texto: 'Extingue a Arena e o MDB e abre a criação de novos partidos.' },
  {
    data: '1985-05-15',
    norma: 'Emenda Constitucional 25',
    url: `${NORMA}emenda.constitucional:1985-05-15;25`,
    texto: 'Torna livre a criação de partidos. Os que tiveram o registro negado, cancelado ou cassado podem se reorganizar.',
  },
  {
    data: '1988-10-05',
    norma: 'Constituição, art. 17',
    url: 'https://www.planalto.gov.br/ccivil_03/constituicao/constituicaocompilado.htm',
    texto: 'Garante a livre criação, fusão, incorporação e extinção de partidos.',
  },
  { data: '1995-09-19', norma: 'Lei 9.096', url: LEI_DOS_PARTIDOS, texto: 'A lei dos partidos em vigor.' },
];

/** Reportagem da Agência Câmara que dá os nomes da Arena e do MDB, que os atos de 1965 e 1979 não citam. */
export const FONTE_DA_ARENA_E_DO_MDB = 'https://www.camara.leg.br/noticias/90152-anos-60-e-70-ditadura-e-bipartidarismo/';

/** Partido com registro no TSE. */
export interface Partido {
  /** Trecho do endereço da página: a sigla sem acento, em minúsculas. */
  id: string;
  sigla: string;
  nome: string;
  numero: number;
  registro: string;
  /** Página do partido no TSE, com o estatuto e as alterações. */
  pagina: string;
  /** Partido extinto que usava o mesmo número, e a data em que o TSE autorizou o uso. */
  numeroDe?: { partido: string; data: string };
}

type TipoDeMudanca = 'fusao' | 'incorporacao' | 'nome';

interface Mudanca {
  tipo: TipoDeMudanca;
  data: string;
  de: string[];
  para: string;
  processo: string;
  /** O partido que segue depois da mudança: o id de um atual ou o de um extinto. */
  linha: string;
  /** Extintos nesta mudança que têm história própria na relação. */
  origens?: string[];
}

const TSE = FONTE_DOS_PARTIDOS.url;

/** Os partidos registrados, na ordem do registro. */
export const PARTIDOS: readonly Partido[] = [
  { id: 'mdb', sigla: 'MDB', nome: 'Movimento Democrático Brasileiro', numero: 15, registro: '1981-06-30', pagina: `${TSE}/movimento-democratico-brasileiro` },
  { id: 'pdt', sigla: 'PDT', nome: 'Partido Democrático Trabalhista', numero: 12, registro: '1981-11-10', pagina: `${TSE}/partido-democratico-trabalhista` },
  { id: 'pt', sigla: 'PT', nome: 'Partido dos Trabalhadores', numero: 13, registro: '1982-02-11', pagina: `${TSE}/partido-dos-trabalhadores` },
  { id: 'pcdob', sigla: 'PCdoB', nome: 'Partido Comunista do Brasil', numero: 65, registro: '1988-06-23', pagina: `${TSE}/partido-comunista-do-brasil` },
  { id: 'psb', sigla: 'PSB', nome: 'Partido Socialista Brasileiro', numero: 40, registro: '1988-07-01', pagina: `${TSE}/partido-socialista-brasileiro` },
  { id: 'psdb', sigla: 'PSDB', nome: 'Partido da Social Democracia Brasileira', numero: 45, registro: '1989-08-24', pagina: `${TSE}/partido-da-social-democracia-brasileira` },
  { id: 'agir', sigla: 'AGIR', nome: 'Agir', numero: 36, registro: '1990-02-22', pagina: `${TSE}/agir` },
  { id: 'mobiliza', sigla: 'MOBILIZA', nome: 'Mobilização Nacional', numero: 33, registro: '1990-10-25', pagina: `${TSE}/partido-da-mobilizacao-nacional` },
  { id: 'cidadania', sigla: 'CIDADANIA', nome: 'Cidadania', numero: 23, registro: '1992-03-19', pagina: `${TSE}/cidadania` },
  { id: 'pv', sigla: 'PV', nome: 'Partido Verde', numero: 43, registro: '1993-09-30', pagina: `${TSE}/partido-verde` },
  { id: 'avante', sigla: 'AVANTE', nome: 'Avante', numero: 70, registro: '1994-10-11', pagina: `${TSE}/partido-trabalhista-do-brasil` },
  { id: 'pp', sigla: 'PP', nome: 'Progressistas', numero: 11, registro: '1995-11-16', pagina: `${TSE}/partido-progressista` },
  { id: 'pstu', sigla: 'PSTU', nome: 'Partido Socialista dos Trabalhadores Unificado', numero: 16, registro: '1995-12-19', pagina: `${TSE}/partido-socialista-dos-trabalhadores-unificado` },
  { id: 'pcb', sigla: 'PCB', nome: 'Partido Comunista Brasileiro', numero: 21, registro: '1996-05-09', pagina: `${TSE}/partido-comunista-brasileiro` },
  { id: 'prtb', sigla: 'PRTB', nome: 'Partido Renovador Trabalhista Brasileiro', numero: 28, registro: '1997-02-18', pagina: `${TSE}/partido-renovador-trabalhista-brasileiro` },
  { id: 'dc', sigla: 'DC', nome: 'Democracia Cristã', numero: 27, registro: '1997-08-05', pagina: `${TSE}/partido-social-democrata-cristao` },
  { id: 'pco', sigla: 'PCO', nome: 'Partido da Causa Operária', numero: 29, registro: '1997-09-30', pagina: `${TSE}/partido-da-causa-operaria` },
  { id: 'pode', sigla: 'PODE', nome: 'Podemos', numero: 20, registro: '1997-10-02', pagina: `${TSE}/partido-trabalhista-nacional`, numeroDe: { partido: 'Partido Social Cristão (PSC)', data: '2024-03-05' } },
  { id: 'republicanos', sigla: 'REPUBLICANOS', nome: 'Republicanos', numero: 10, registro: '2005-08-25', pagina: `${TSE}/republicanos` },
  { id: 'psol', sigla: 'PSOL', nome: 'Partido Socialismo e Liberdade', numero: 50, registro: '2005-09-15', pagina: `${TSE}/partido-socialismo-e-liberdade` },
  { id: 'pl', sigla: 'PL', nome: 'Partido Liberal', numero: 22, registro: '2006-12-19', pagina: `${TSE}/partido-da-republica` },
  { id: 'psd', sigla: 'PSD', nome: 'Partido Social Democrático', numero: 55, registro: '2011-09-27', pagina: `${TSE}/partido-social-democratico` },
  { id: 'solidariedade', sigla: 'SOLIDARIEDADE', nome: 'Solidariedade', numero: 77, registro: '2013-09-24', pagina: `${TSE}/solidariedade` },
  { id: 'novo', sigla: 'NOVO', nome: 'Partido Novo', numero: 30, registro: '2015-09-15', pagina: `${TSE}/partido-novo`, numeroDe: { partido: 'Partido Geral dos Trabalhadores (PGT)', data: '2015-09-15' } },
  { id: 'rede', sigla: 'REDE', nome: 'Rede Sustentabilidade', numero: 18, registro: '2015-09-22', pagina: `${TSE}/rede` },
  { id: 'democrata', sigla: 'DEMOCRATA', nome: 'Democrata', numero: 35, registro: '2015-09-29', pagina: `${TSE}/democrata` },
  { id: 'up', sigla: 'UP', nome: 'Unidade Popular', numero: 80, registro: '2019-12-10', pagina: `${TSE}/unidade-popular` },
  { id: 'uniao', sigla: 'UNIÃO', nome: 'União Brasil', numero: 44, registro: '2022-02-08', pagina: `${TSE}/uniao-brasil`, numeroDe: { partido: 'Partido Republicano Progressista (PRP)', data: '2022-02-08' } },
  { id: 'prd', sigla: 'PRD', nome: 'Partido Renovação Democrática', numero: 25, registro: '2023-11-09', pagina: `${TSE}/partido-renovacao-democratica-prd`, numeroDe: { partido: 'Democratas (DEM)', data: '2023-11-09' } },
  { id: 'missao', sigla: 'MISSÃO', nome: 'Partido Missão', numero: 14, registro: '2025-11-04', pagina: `${TSE}/partido-missao`, numeroDe: { partido: 'Partido Trabalhista Brasileiro (PTB)', data: '2025-11-04' } },
];

/**
 * Fusões, incorporações e mudanças de nome desde a Lei 9.096/1995, com a data e o processo da relação do TSE.
 * Partidos diferentes já usaram a mesma sigla. Por isso a linha de um extinto tem id próprio: o PL e o PSD de antes não são os de hoje.
 */
const MUDANCAS: readonly Mudanca[] = [
  // Fusões.
  { tipo: 'fusao', data: '1995-11-16', de: ['Partido Progressista Reformador (PPR)', 'Partido Progressista (PP)'], para: 'Partido Progressista Brasileiro (PPB)', processo: 'RGP nº 277 (312-46.1995.6.00.0000)', linha: 'pp' },
  { tipo: 'fusao', data: '2006-12-19', de: ['Partido da Reedificação da Ordem Nacional (PRONA)', 'Partido Liberal (PL)'], para: 'Partido da República (PR)', processo: 'RPP nº 305 (29782-39.2006.6.00.0000)', linha: 'pl', origens: ['pl-extinto'] },
  { tipo: 'fusao', data: '2022-02-08', de: ['Partido Social Liberal (PSL)', 'Democratas (DEM)'], para: 'União Brasil (UNIÃO)', processo: 'RPP nº 0600641-95.2021.6.00.0000', linha: 'uniao', origens: ['dem'] },
  { tipo: 'fusao', data: '2023-11-09', de: ['Partido Trabalhista Brasileiro (PTB)', 'Patriota (PATRIOTA)'], para: 'Partido Renovação Democrática (PRD)', processo: 'RPP nº 0601913-90.2022.6.00.0000', linha: 'prd', origens: ['ptb', 'patriota'] },
  // Incorporações.
  { tipo: 'incorporacao', data: '2003-02-20', de: ['Partido Social Democrático (PSD)'], para: 'Partido Trabalhista Brasileiro (PTB)', processo: 'PET nº 1304 (413-05.2003.6.00.0000)', linha: 'ptb' },
  { tipo: 'incorporacao', data: '2003-04-01', de: ['Partido Geral dos Trabalhadores (PGT)', 'Partido Social Trabalhista (PST)'], para: 'Partido Liberal (PL)', processo: 'PET nº 1307 (883-36.2003.6.00.0000)', linha: 'pl-extinto' },
  { tipo: 'incorporacao', data: '2007-03-15', de: ['Partido dos Aposentados da Nação (PAN)'], para: 'Partido Trabalhista Brasileiro (PTB)', processo: 'PET nº 2456 (31136-02.2006.6.00.0000)', linha: 'ptb' },
  // A relação escreve "Partido Ecológico Nacional (PEN)" e avisa, em nota, que o nome já era Patriota desde 26/04/2018.
  { tipo: 'incorporacao', data: '2019-03-28', de: ['Partido Republicano Progressista (PRP)'], para: 'Patriota (PATRI)', processo: 'PET nº 0601953-14.2018.6.00.0000', linha: 'patriota' },
  { tipo: 'incorporacao', data: '2019-05-28', de: ['Partido Pátria Livre (PPL)'], para: 'Partido Comunista do Brasil (PCdoB)', processo: 'PET nº 0601972-20.2018.6.00.0000', linha: 'pcdob' },
  { tipo: 'incorporacao', data: '2019-09-19', de: ['Partido Humanista da Solidariedade (PHS)'], para: 'Podemos (PODE)', processo: 'PET nº 0602013-84.2018.6.00.0000', linha: 'pode', origens: ['phs'] },
  { tipo: 'incorporacao', data: '2023-02-14', de: ['Partido Republicano da Ordem Social (PROS)'], para: 'Solidariedade (SOLIDARIEDADE)', processo: 'PetCiv nº 0601967-56.2022.6.00.0000', linha: 'solidariedade' },
  { tipo: 'incorporacao', data: '2023-06-15', de: ['Partido Social Cristão (PSC)'], para: 'Podemos (PODE)', processo: 'PetCiv nº 0600013-38.2023.6.00.0000', linha: 'pode' },
  // Mudanças de nome ou sigla.
  { tipo: 'nome', data: '1998-02-19', de: ['Partido Solidarista Nacional (PSN)'], para: 'Partido da Solidariedade Nacional (PSN)', processo: 'PET nº 371 (141-21.1997.6.00.0000)', linha: 'phs' },
  { tipo: 'nome', data: '2000-05-30', de: ['Partido da Solidariedade Nacional (PSN)'], para: 'Partido Humanista da Solidariedade (PHS)', processo: 'PET nº 371 (141-21.1997.6.00.0000)', linha: 'phs' },
  { tipo: 'nome', data: '2001-04-24', de: ['Partido da Reconstrução Nacional (PRN)'], para: 'Partido Trabalhista Cristão (PTC)', processo: 'PET nº 341 (1069-69.1997.6.00.0000)', linha: 'agir' },
  { tipo: 'nome', data: '2003-05-29', de: ['Partido Progressista Brasileiro (PPB)'], para: 'Partido Progressista (PP)', processo: 'PET nº 104 (1104-63.1996.6.00.0000)', linha: 'pp' },
  { tipo: 'nome', data: '2007-06-12', de: ['Partido da Frente Liberal (PFL)'], para: 'Democratas (DEM)', processo: 'PET nº 1826 (29794-53.2006.6.00.0000)', linha: 'dem' },
  { tipo: 'nome', data: '2009-09-21', de: ['Partido Municipalista Renovador (PMR)'], para: 'Partido Republicano Brasileiro (PRB)', processo: 'RPP nº 301 (25929-56.2005.6.00.0000)', linha: 'republicanos' },
  { tipo: 'nome', data: '2017-05-16', de: ['Partido Trabalhista Nacional (PTN)'], para: 'Podemos (PODE)', processo: 'PET nº 52 (658-94.1995.6.00.0000)', linha: 'pode' },
  { tipo: 'nome', data: '2017-09-12', de: ['Partido Trabalhista do Brasil (PT do B)'], para: 'Avante (AVANTE)', processo: 'PET nº 115 (6-43.1996.6.00.0000)', linha: 'avante' },
  { tipo: 'nome', data: '2018-04-26', de: ['Partido Ecológico Nacional (PEN)'], para: 'Patriota (PATRI)', processo: 'RPP nº 1535-72.2011.6.00.0000', linha: 'patriota' },
  { tipo: 'nome', data: '2018-05-15', de: ['Partido do Movimento Democrático Brasileiro (PMDB)'], para: 'Movimento Democrático Brasileiro (MDB)', processo: 'PET nº 128 (1286-49.1996.6.00.0000)', linha: 'mdb' },
  { tipo: 'nome', data: '2018-05-17', de: ['Partido Social Democrata Cristão (PSDC)'], para: 'Democracia Cristã (DC)', processo: 'PET nº 96 (863-89.1996.6.00.0000)', linha: 'dc' },
  { tipo: 'nome', data: '2018-06-28', de: ['Solidariedade (SD)'], para: 'Solidariedade (SOLIDARIEDADE)', processo: 'RPP nº 403-09.2013.6.00.0000', linha: 'solidariedade' },
  { tipo: 'nome', data: '2018-09-11', de: ['Partido Progressista (PP)'], para: 'Progressistas (PP)', processo: 'PET nº 104 (1104-63.1996.6.00.0000)', linha: 'pp' },
  { tipo: 'nome', data: '2019-02-09', de: ['Partido da República (PR)'], para: 'Partido Liberal (PL)', processo: 'RPP nº 305 (29782-39.2006.6.00.0000)', linha: 'pl' },
  { tipo: 'nome', data: '2019-03-28', de: ['Patriota (PATRI)'], para: 'Patriota (PATRIOTA)', processo: 'PET nº 0601953-14.2018.6.00.0000', linha: 'patriota' },
  { tipo: 'nome', data: '2019-08-15', de: ['Partido Republicano Brasileiro (PRB)'], para: 'Republicanos (REPUBLICANOS)', processo: 'RPP nº 301 (25929-56.2005.6.00.0000)', linha: 'republicanos' },
  { tipo: 'nome', data: '2019-09-19', de: ['Partido Popular Socialista (PPS)'], para: 'Cidadania (CIDADANIA)', processo: 'PET nº 74 (1782-78.1996.6.00.0000)', linha: 'cidadania' },
  { tipo: 'nome', data: '2022-03-31', de: ['Partido Trabalhista Cristão (PTC)'], para: 'Agir (AGIR)', processo: 'RPP nº 51-91.1989.6.00.0000', linha: 'agir' },
  { tipo: 'nome', data: '2023-12-05', de: ['Partido da Mobilização Nacional (PMN)'], para: 'Mobilização Nacional (MOBILIZA)', processo: 'PetCiv nº 0001624-23.1996.6.00.0000', linha: 'mobiliza' },
  { tipo: 'nome', data: '2025-12-02', de: ['Partido da Mulher Brasileira (PMB)'], para: 'Democrata (DEMOCRATA)', processo: 'RPP nº 0001554-73.2014.6.00.0000', linha: 'democrata' },
];

export interface Federacao {
  nome: string;
  registro: string;
  /** Ids dos partidos que a integram. */
  partidos: readonly string[];
}

export const FEDERACOES: readonly Federacao[] = [
  { nome: 'Federação Brasil da Esperança (FE Brasil)', registro: '2022-05-24', partidos: ['pt', 'pcdob', 'pv'] },
  { nome: 'Federação PSDB Cidadania', registro: '2022-05-26', partidos: ['psdb', 'cidadania'] },
  { nome: 'Federação PSOL REDE', registro: '2022-05-26', partidos: ['psol', 'rede'] },
  { nome: 'Federação Renovação Solidária', registro: '2025-12-04', partidos: ['prd', 'solidariedade', 'avante'] },
  { nome: 'Federação União Progressista', registro: '2026-03-26', partidos: ['uniao', 'pp'] },
];

/** Um passo da linha do tempo de um partido. */
export interface Passo {
  tipo: TipoDeMudanca | 'registro';
  data: string;
  de: string[];
  para: string;
  processo: string | null;
  /** O passo é da história de um partido que depois entrou neste. */
  deAntecessor: boolean;
}

export interface PartidoExtinto {
  nome: string;
  data: string;
  tipo: 'fusao' | 'incorporacao';
  /** O partido que resultou da fusão ou que o incorporou, com o nome da época. */
  para: string;
  /** O partido registrado hoje em que essa história chegou. */
  hoje: Partido;
}

/** "UNIÃO", "União" e "PC do B" viram "uniao" e "pcdob". */
function idDaSigla(sigla: string): string {
  return sigla.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9]/g, '');
}

const POR_ID = new Map(PARTIDOS.map((p) => [p.id, p]));

export function partidoPorId(id: string | null | undefined): Partido | null {
  return POR_ID.get(id ?? '') ?? null;
}

/** O partido registrado hoje com a sigla, em qualquer grafia. Nulo no extinto e em quem não tem partido. */
export function partidoDaSigla(sigla: string | null | undefined): Partido | null {
  return sigla ? partidoPorId(idDaSigla(sigla)) : null;
}

/** "Partido Liberal (PL)", ou só o nome quando a sigla é o próprio nome: "Avante". */
export function nomeComSigla(p: Pick<Partido, 'nome' | 'sigla'>): string {
  return idDaSigla(p.nome) === idDaSigla(p.sigla) ? p.nome : `${p.nome} (${p.sigla})`;
}

function passosDaLinha(linha: string, deAntecessor: boolean): Passo[] {
  return MUDANCAS.filter((m) => m.linha === linha).flatMap((m) => [
    { tipo: m.tipo, data: m.data, de: m.de, para: m.para, processo: m.processo, deAntecessor },
    ...(m.origens ?? []).flatMap((o) => passosDaLinha(o, true)),
  ]);
}

/** A linha do tempo do partido, do mais antigo ao mais novo, com a dos partidos que entraram nele. */
export function historiaDoPartido(p: Partido): Passo[] {
  const passos = passosDaLinha(p.id, false);
  // O partido que nasce de uma fusão é registrado na própria decisão: os dois fatos são um passo só.
  if (!passos.some((x) => x.tipo === 'fusao' && x.data === p.registro)) {
    const primeiraTroca = MUDANCAS.filter((m) => m.linha === p.id && m.tipo === 'nome').sort((a, b) => a.data.localeCompare(b.data))[0];
    passos.push({ tipo: 'registro', data: p.registro, de: [], para: primeiraTroca?.de[0] ?? nomeComSigla(p), processo: null, deAntecessor: false });
  }
  return passos.sort((a, b) => a.data.localeCompare(b.data));
}

/** Os nomes que o próprio partido já teve, do mais antigo ao mais novo, sem o de hoje. */
export function nomesAnteriores(p: Partido): string[] {
  return MUDANCAS.filter((m) => m.linha === p.id && m.tipo === 'nome')
    .sort((a, b) => a.data.localeCompare(b.data))
    .map((m) => m.de[0]);
}

export function federacaoDoPartido(p: Partido): Federacao | null {
  return FEDERACOES.find((f) => f.partidos.includes(p.id)) ?? null;
}

function linhaDeHoje(linha: string): Partido {
  const atual = partidoPorId(linha);
  if (atual) {
    return atual;
  }
  const seguinte = MUDANCAS.find((m) => m.origens?.includes(linha));
  if (!seguinte) {
    throw new Error(`linha de partido sem destino: ${linha}`);
  }
  return linhaDeHoje(seguinte.linha);
}

/** Os partidos que deixaram de existir por fusão ou incorporação, do mais novo ao mais antigo. */
export function partidosExtintos(): PartidoExtinto[] {
  return MUDANCAS.flatMap((m) =>
    m.tipo === 'nome' ? [] : m.de.map((nome) => ({ nome, data: m.data, tipo: m.tipo as 'fusao' | 'incorporacao', para: m.para, hoje: linhaDeHoje(m.linha) })),
  ).sort((a, b) => b.data.localeCompare(a.data) || a.nome.localeCompare(b.nome, 'pt-BR'));
}

/** O passo em uma frase. São modelos fixos: só entram nomes da relação do TSE. */
export function fraseDoPasso(p: Passo): string {
  const lista = new Intl.ListFormat('pt-BR').format(p.de);
  switch (p.tipo) {
    case 'registro':
      return `O TSE registrou o partido, com o nome ${p.para}.`;
    case 'fusao':
      return `${lista} se fundiram. O partido novo: ${p.para}.`;
    case 'incorporacao':
      return `${lista} ${p.de.length > 1 ? 'foram incorporados' : 'foi incorporado'}. O partido que ficou: ${p.para}.`;
    case 'nome':
      return `${lista} mudou de nome ou de sigla para ${p.para}.`;
  }
}

export const ROTULOS_DOS_PASSOS: Record<Passo['tipo'], string> = {
  registro: 'Registro',
  fusao: 'Fusão',
  incorporacao: 'Incorporação',
  nome: 'Novo nome',
};

/** Como um partido surge, muda e acaba, pela Lei 9.096/1995. */
export const TERMOS: ReadonlyArray<readonly [termo: string, explicacao: string, artigo: string]> = [
  ['Registro', 'O partido só disputa eleição e recebe dinheiro do Fundo Partidário depois que o TSE registra o estatuto dele. Para isso, ele prova o apoio de eleitores em pelo menos um terço dos estados.', 'art. 7º'],
  ['Fusão', 'Dois ou mais partidos se juntam e formam um novo. Os registros antigos são cancelados.', 'arts. 27 e 29'],
  ['Incorporação', 'Um partido entra em outro que já existe e adota o estatuto e o programa dele. Só o registro de quem entrou é cancelado.', 'arts. 27 e 29'],
  ['Mudança de nome', 'O partido é o mesmo, com outro nome ou outra sigla. O registro continua valendo.', 'art. 10'],
  ['Federação', 'Os partidos atuam como um só por no mínimo quatro anos, e cada um mantém o nome e a autonomia.', 'art. 11-A'],
];
