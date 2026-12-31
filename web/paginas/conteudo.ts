// Conteúdo de cada página estática (ADR-0165).
// São resumos de fato: os mesmos rótulos e números do site, tirados dos arquivos publicados pelo ETL.
// Nenhuma frase sobre uma pessoa é redigida aqui: nome, cargo, partido, situação e contagens vêm da fonte.
// Só entram links para páginas que existem como arquivo, para arquivos de dados e para páginas oficiais.

import { composicaoPorPartido } from '../src/app/casas.ts';
import { NOMES_DAS_COLETAS, resumoDasColetas } from '../src/app/coletas.ts';
import {
  DESCRICOES,
  NOME_DO_SITE,
  TITULOS,
  blocosComRegistro,
  comSite,
  descricaoDaCasa,
  descricaoDoPartido,
  descricaoDoPerfil,
  descricaoDosEleitos,
  tituloDaCasa,
  tituloDoPartido,
  tituloDoPerfil,
  tituloDosEleitos,
} from '../src/app/metadados.ts';
import type { PaginaFixa } from '../src/app/metadados.ts';
import type {
  Bloco,
  EntradaIndice,
  Execucao,
  Fonte,
  Indice,
  IndiceDeEmendas,
  IndiceDeFornecedores,
  IndiceDeVotacoes,
  ListaDeEleitos,
  Perfil,
} from '../src/app/modelo.ts';
import {
  FONTE_DAS_FEDERACOES,
  FONTE_DOS_PARTIDOS,
  PARTIDOS,
  TERMOS,
  federacaoDoPartido,
  fraseDoPasso,
  historiaDoPartido,
  nomeComSigla,
  partidoPorId,
  partidosExtintos,
  FONTE_DA_ARENA_E_DO_MDB,
  REGRAS_ANTERIORES,
} from '../src/app/partidos.ts';
import type { Partido } from '../src/app/partidos.ts';
import { nomeDoRepresentado, quemRepresenta } from '../src/app/representantes.ts';
import {
  NOMES_DAS_UFS,
  ORDEM_CARGOS,
  SEM_REGISTRO,
  SITUACOES,
  casaLegislativa,
  data,
  iniciais,
  inteiro,
  moeda,
  nomeDaCasa,
  nomeDoEnte,
  nomeDoLugar,
  nomeDoPartido,
  notaDoBloco,
  partidoComNome,
  periodoDosAnos,
  rotuloCargo,
  rotuloLocal,
  situacaoDe,
  tituloDoBloco,
} from '../src/app/rotulos.ts';
import type { Pagina, Site } from './casca.ts';
import { link } from './casca.ts';
import { Html, enderecoExterno, html } from './html.ts';

/** Identificador de perfil que pode virar nome de arquivo e trecho de endereço. */
export const ID_DE_PERFIL = /^[a-z0-9-]+$/;

/** O mesmo para a casa legislativa. A sigla do estado entra em maiúsculas: "assembleia-SP". */
const ID_DE_CASA = /^[A-Za-z0-9-]+$/;

/** Eleição geral mais recente com lista de eleitos publicada (ADR-0145). */
export const ELEICAO = '2026';

/** dumps/manifest.json: os arquivos da página de dados abertos. */
export interface ManifestoDeArquivos {
  gerado_em: string;
  arquivos: { arquivo: string; formato: string; titulo: string; descricao: string; total_registros: number; tamanho_bytes: number }[];
}

// Dados estruturados (schema.org).

const CONTEXTO = 'https://schema.org';
const LICENCA_DOS_DADOS = 'https://creativecommons.org/licenses/by/4.0/';

function siteEstruturado(site: Site): object {
  return { '@type': 'WebSite', '@id': `${site.url}#site`, name: NOME_DO_SITE, url: site.url, inLanguage: 'pt-BR' };
}

/** Trilha de navegação: nome e caminho de cada nível, da página inicial até a página. */
type Trilha = ReadonlyArray<readonly [nome: string, caminho: string]>;

function paginaEstruturada(site: Site, pagina: Pick<Pagina, 'caminho' | 'descricao' | 'modificado'>, nome: string, trilha: Trilha, extras: object = {}): object {
  const url = site.url + pagina.caminho;
  return {
    '@context': CONTEXTO,
    '@type': 'WebPage',
    '@id': url,
    url,
    name: nome,
    description: pagina.descricao,
    inLanguage: 'pt-BR',
    isPartOf: siteEstruturado(site),
    ...(pagina.modificado ? { dateModified: pagina.modificado } : {}),
    ...(trilha.length > 1
      ? {
          breadcrumb: {
            '@type': 'BreadcrumbList',
            itemListElement: trilha.map(([nomeDoNivel, caminho], i) => ({ '@type': 'ListItem', position: i + 1, name: nomeDoNivel, item: site.url + caminho })),
          },
        }
      : {}),
    ...extras,
  };
}

function migalhas(trilha: Trilha): Html {
  const ultimo = trilha.length - 1;
  return html`<nav class="migalhas" aria-label="Você está em"><ol>${trilha.map(([nome, caminho], i) =>
    i === ultimo ? html`<li aria-current="page">${nome}</li>` : html`<li><a href="${link(caminho)}">${nome}</a></li>`,
  )}</ol></nav>`;
}

const INICIO: readonly [string, string] = ['Políticos', ''];

/** Dia (AAAA-MM-DD) de um instante ISO, ou null. */
function dia(instante: string | null | undefined): string | null {
  return typeof instante === 'string' && /^\d{4}-\d{2}-\d{2}/.test(instante) ? instante.slice(0, 10) : null;
}

export function plural(quantos: number, um: string, varios: string): string {
  return `${inteiro(quantos)} ${quantos === 1 ? um : varios}`;
}

// Perfil.

/** Como cada bloco entra na descrição do perfil. Ficam fora os blocos do período do mandato sem autoria na fonte. */
const CONTAGENS: ReadonlyArray<readonly [bloco: string, um: string, varios: string]> = [
  ['votos', 'voto', 'votos'],
  ['despesas', 'lançamento de despesa', 'lançamentos de despesa'],
  ['proposicoes', 'proposição', 'proposições'],
  ['emendas', 'emenda', 'emendas'],
  ['discursos', 'discurso', 'discursos'],
  ['agenda_oficial', 'compromisso de agenda', 'compromissos de agenda'],
  ['eventos', 'evento', 'eventos'],
  ['candidaturas', 'candidatura', 'candidaturas'],
];

/** Blocos em que o tipo de cada registro é um rótulo da fonte ("Sim", "PL", "Sessão Deliberativa") e entra na linha. */
const BLOCOS_COM_TIPOS = ['votos', 'proposicoes', 'discursos', 'eventos'];

/** Quantos tipos de registro a linha de um bloco mostra, do mais frequente para o menos. */
const TIPOS_POR_BLOCO = 6;

/**
 * Blocos que somam dinheiro ou cobrem o período do mandato sem autoria na fonte. A linha deles leva a nota de método
 * do site: o número não sai sem dizer o que ele soma.
 */
const BLOCOS_COM_NOTA = ['despesas', 'emendas', 'despesas_executivo', 'atos_normativos'];

/** Blocos fora do resumo: os dois têm lista própria, e a participação conta períodos, não registros. */
const BLOCOS_FORA_DO_RESUMO = ['mandatos', 'candidaturas', 'participacao_votacoes'];

function tiposDoBloco(nome: string, bloco: Bloco): string {
  if (!BLOCOS_COM_TIPOS.includes(nome)) {
    return '';
  }
  const tipos = Object.entries(bloco.por_tipo ?? {})
    .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0], 'pt-BR'))
    .slice(0, TIPOS_POR_BLOCO)
    .map(([tipo, quantos]) => `${tipo}: ${inteiro(quantos)}`);
  return tipos.length > 1 ? ` (${tipos.join('; ')})` : '';
}

/** Linha de um bloco no resumo do perfil: o título do site, a contagem e os valores que o próprio arquivo já soma. */
function linhaDoBloco(nome: string, bloco: Bloco, perfil: Perfil): Html {
  const titulo = tituloDoBloco(nome, perfil.esfera);
  const nota = BLOCOS_COM_NOTA.includes(nome) ? notaDoBloco(nome, perfil.esfera, perfil.ente, perfil.cargo_atual) : null;
  const comNota = nota ? ` ${nota}` : '';
  if (nome === 'despesas' && typeof bloco.valor_total === 'number') {
    const anos = periodoDosAnos([...new Set((bloco.por_mes ?? []).map((m) => m.ano))]);
    return html`<li>${titulo}: ${plural(bloco.total, 'lançamento', 'lançamentos')}${anos ? `, de ${anos}` : ''}. Soma: ${moeda(bloco.valor_total)}.${comNota}</li>`;
  }
  if (nome === 'emendas' && bloco.por_ano?.length) {
    const anos = periodoDosAnos(bloco.por_ano.map((a) => a.ano));
    const pago = bloco.por_ano.reduce((soma, a) => soma + (a.valor_pago ?? 0), 0);
    return html`<li>${titulo}: ${plural(bloco.total, 'emenda', 'emendas')}, orçamentos de ${anos}. Valor pago: ${moeda(pago)}.${comNota}</li>`;
  }
  return html`<li>${titulo}: ${plural(bloco.total, 'registro', 'registros')}${tiposDoBloco(nome, bloco)}.${comNota}</li>`;
}

function texto(valor: unknown): string {
  return typeof valor === 'string' || typeof valor === 'number' ? String(valor) : '';
}

function linhaDoMandato(m: Record<string, unknown>): Html {
  const cargo = rotuloCargo(texto(m['cargo']));
  const local = rotuloLocal(texto(m['esfera']), texto(m['ente']), texto(m['uf']) || null);
  const inicio = dia(texto(m['inicio']));
  const fim = dia(texto(m['fim']));
  const periodo = inicio && fim ? `de ${data(inicio)} a ${data(fim)}` : inicio ? `desde ${data(inicio)}` : '';
  return html`<li>${[cargo, local, periodo, texto(m['condicao'])].filter(Boolean).join(' · ')}</li>`;
}

/** Candidatura como o TSE registra: os textos da fonte entram sem reescrita. */
function linhaDaCandidatura(c: Record<string, unknown>): Html {
  const partes = [texto(c['cargo']), nomeDoEnte(texto(c['ente'])), texto(c['partido'])].filter(Boolean).join(' · ');
  const resultado = texto(c['resultado']);
  return html`<li>Eleição de ${texto(c['eleicao'])}: ${partes}${resultado ? `. Resultado: ${resultado}` : ''}.</li>`;
}

/** Dia da captura mais recente entre os blocos: a última vez em que alguma fonte do perfil foi lida. */
function ultimaCaptura(perfil: Perfil): string | null {
  const dias = Object.values(perfil.blocos)
    .map((b) => dia(b.atualizado_em))
    .filter((d): d is string => d !== null)
    .sort();
  return dias[dias.length - 1] ?? dia(perfil.atualizado_em);
}

export function paginaDoPerfil(site: Site, perfil: Perfil, nomesDasFontes: ReadonlyMap<string, string>): Pagina {
  const caminho = `politico/${perfil.id}`;
  const situacao = situacaoDe(perfil);
  const cargo = rotuloCargo(perfil.cargo_atual);
  const local = rotuloLocal(perfil.esfera, perfil.ente, perfil.uf);
  const comRegistro = blocosComRegistro(perfil.blocos);
  const contagens = CONTAGENS.filter(([bloco]) => comRegistro.includes(bloco)).map(([bloco, um, varios]) => plural(perfil.blocos[bloco].total, um, varios));
  const titulo = tituloDoPerfil({ nome: perfil.nome, partido: perfil.partido_atual, uf: perfil.uf }, comRegistro);
  const descricao = descricaoDoPerfil({ nome: perfil.nome, cargo, local, partido: perfil.partido_atual, situacao: SITUACOES[situacao] }, contagens);
  const modificado = ultimaCaptura(perfil);

  const idDaCasa = casaLegislativa(perfil.cargo_atual, perfil.uf, perfil.ente);
  const casa = idDaCasa ? nomeDaCasa(perfil.cargo_atual, perfil.uf, perfil.ente) : null;
  const trilha: Trilha = idDaCasa && casa ? [INICIO, [casa, `casas/${idDaCasa}`], [perfil.nome, caminho]] : [INICIO, [perfil.nome, caminho]];

  const oficiais = (perfil.links_oficiais ?? [])
    .map((l) => ({ rotulo: l.rotulo, url: enderecoExterno(l.url) }))
    .filter((l): l is { rotulo: string; url: string } => l.url !== null);
  const fontes = [...new Set(Object.values(perfil.blocos).flatMap((b) => b.fontes.map((f) => f.fonte_id)))]
    .map((id) => nomesDasFontes.get(id) ?? id)
    .sort((a, b) => a.localeCompare(b, 'pt-BR'));
  const mandatos = perfil.blocos['mandatos']?.registros ?? [];
  const candidaturas = perfil.blocos['candidaturas']?.registros ?? [];
  const noResumo = comRegistro.filter((nome) => !BLOCOS_FORA_DO_RESUMO.includes(nome));
  const seloDaSituacao = situacao === 'exercicio' ? 'selo--ativo' : situacao === 'posse' ? 'selo--posse' : 'selo--fora';

  const conteudo = html`<article class="perfil">${migalhas(trilha)}<header class="perfil-topo"><div class="perfil-identidade"><span class="avatar avatar--grande" aria-hidden="true">${iniciais(
    perfil.nome,
  )}</span><div class="perfil-titulos"><h1>${perfil.nome}</h1><p class="perfil-cargo">${[cargo, local].filter(Boolean).join(' · ')}</p><p class="perfil-selos"><span class="selo ${seloDaSituacao}">${
    SITUACOES[situacao]
  }</span> <span class="selo selo--partido">Partido: ${partidoComNome(perfil.partido_atual) ?? 'sem registro na fonte'}</span></p></div></div></header><div class="prosa"><h2>Registros no site</h2>${
    noResumo.length
      ? html`<ul>${noResumo.map((nome) => linhaDoBloco(nome, perfil.blocos[nome], perfil))}</ul>`
      : html`<p>${SEM_REGISTRO}</p>`
  }${mandatos.length ? html`<h2>Mandatos</h2><ul>${mandatos.map(linhaDoMandato)}</ul>` : null}${
    candidaturas.length ? html`<h2>Candidaturas</h2><ul>${candidaturas.map(linhaDaCandidatura)}</ul>` : null
  }${
    oficiais.length ? html`<h2>Páginas oficiais</h2><ul>${oficiais.map((l) => html`<li><a href="${l.url}" rel="noopener noreferrer">${l.rotulo}</a></li>`)}</ul>` : null
  }${fontes.length ? html`<h2>Fontes deste perfil</h2><ul>${fontes.map((f) => html`<li>${f}</li>`)}</ul>` : null}<p>Dados abertos: <a href="dados/politicos/${
    perfil.id
  }.json.gz">arquivo JSON deste perfil</a>, compactado com gzip, com a fonte e a data de captura de cada registro.${modificado ? ` Última captura em ${data(modificado)}.` : ''}</p></div></article>`;

  const sigla = perfil.partido_atual;
  const pessoa = {
    '@type': 'Person',
    '@id': `${site.url}${caminho}#pessoa`,
    name: perfil.nome,
    // O cargo e a casa só entram para quem exerce o cargo hoje.
    ...(perfil.em_exercicio ? { jobTitle: cargo } : {}),
    ...(perfil.em_exercicio && casa ? { affiliation: { '@type': 'GovernmentOrganization', name: casa } } : {}),
    ...(sigla && nomeDoPartido(sigla) ? { memberOf: { '@type': 'PoliticalParty', name: nomeDoPartido(sigla), alternateName: sigla } } : {}),
    ...(oficiais.length ? { sameAs: oficiais.map((l) => l.url) } : {}),
  };

  return {
    caminho,
    titulo,
    descricao,
    indexar: true,
    tipo: 'profile',
    conteudo,
    json: `dados/politicos/${perfil.id}.json.gz`,
    modificado,
    estruturados: [paginaEstruturada(site, { caminho, descricao, modificado }, perfil.nome, trilha, { mainEntity: pessoa })],
  };
}

// Casas legislativas.

export interface Casa {
  id: string;
  nome: string;
  esfera: string;
  uf: string | null;
  ente: string;
  membros: EntradaIndice[];
}

/** A mesma ordem do seletor de casas do site: Câmara, Senado, assembleias pelo estado e câmaras municipais pelo município. */
function ordemDaCasa(c: Casa): string {
  switch (c.esfera) {
    case 'federal':
      return `0 ${c.id}`;
    case 'estadual':
      return `1 ${NOMES_DAS_UFS[c.uf ?? '']}`;
    default:
      return `2 ${nomeDoEnte(c.ente)}`;
  }
}

/** Cada casa com as pessoas do índice que têm o cargo dela, em exercício ou não. */
export function casasDoIndice(politicos: EntradaIndice[]): Casa[] {
  const casas = new Map<string, Casa>();
  for (const p of politicos) {
    const id = casaLegislativa(p.cargo, p.uf, p.ente);
    if (!id || !ID_DE_CASA.test(id)) {
      continue;
    }
    let casa = casas.get(id);
    if (!casa) {
      casa = { id, nome: nomeDaCasa(p.cargo, p.uf, p.ente), esfera: p.esfera, uf: p.uf, ente: p.ente, membros: [] };
      casas.set(id, casa);
    }
    casa.membros.push(p);
  }
  return [...casas.values()].sort((a, b) => ordemDaCasa(a).localeCompare(ordemDaCasa(b), 'pt-BR'));
}

function porNome(a: { nome: string }, b: { nome: string }): number {
  return a.nome.localeCompare(b.nome, 'pt-BR');
}

function linkDoPerfil(p: EntradaIndice): Html | string {
  return ID_DE_PERFIL.test(p.id) ? html`<a href="politico/${p.id}">${p.nome}</a>` : p.nome;
}

function listaDePessoas(pessoas: EntradaIndice[]): Html {
  return html`<ul>${[...pessoas].sort(porNome).map((p) => html`<li>${linkDoPerfil(p)}${p.partido ? ` (${p.partido})` : ''}</li>`)}</ul>`;
}

export function paginaDaCasa(site: Site, casa: Casa, eleitos: ListaDeEleitos | null, modificado: string | null): Pagina {
  const caminho = `casas/${casa.id}`;
  const trilha: Trilha = [INICIO, [casa.nome, caminho]];
  const emExercicio = casa.membros.filter((p) => p.em_exercicio);
  const aguardando = casa.membros.filter((p) => situacaoDe(p) === 'posse');
  const fora = casa.membros.filter((p) => situacaoDe(p) === 'fora');
  const eleitosDaCasa = (eleitos?.eleitos ?? []).filter((e) => casaLegislativa(e.cargo, e.uf, null) === casa.id);
  const linhas = composicaoPorPartido(
    emExercicio.map((p) => p.partido ?? SEM_REGISTRO),
    eleitosDaCasa.map((e) => ({ partido: e.partido, jaNaCasa: false })),
  );
  const comEleitos = eleitosDaCasa.length > 0;
  const descricao = descricaoDaCasa(casa.nome, comEleitos ? ELEICAO : null);

  const conteudo = html`${migalhas(trilha)}<div class="doc-artigo prosa"><h1>${casa.nome}, por partido</h1><p>Quantas pessoas de cada partido exercem o cargo hoje${
    comEleitos ? ` e quantas foram eleitas em ${ELEICAO}` : ''
  }.</p><table><thead><tr><th scope="col">Partido</th><th scope="col">Em exercício</th>${
    comEleitos ? html`<th scope="col">Eleitos em ${ELEICAO}</th>` : null
  }</tr></thead><tbody>${linhas.map(
    (l) => html`<tr><th scope="row">${partidoComNome(l.partido) ?? l.partido}</th><td>${inteiro(l.hoje)}</td>${comEleitos ? html`<td>${inteiro(l.eleitos)}</td>` : null}</tr>`,
  )}</tbody></table>${emExercicio.length ? html`<h2>Em exercício</h2>${listaDePessoas(emExercicio)}` : null}${
    aguardando.length ? html`<h2>Aguardando posse</h2>${listaDePessoas(aguardando)}` : null
  }${fora.length ? html`<h2>Fora de exercício</h2>${listaDePessoas(fora)}` : null}</div>`;

  return {
    caminho,
    titulo: tituloDaCasa(casa.nome),
    descricao,
    indexar: true,
    conteudo,
    modificado,
    estruturados: [
      paginaEstruturada(site, { caminho, descricao, modificado }, `${casa.nome}, por partido`, trilha, { about: { '@type': 'GovernmentOrganization', name: casa.nome } }),
    ],
  };
}

// Página inicial.

export interface DadosDoInicio {
  indice: Indice;
  casas: Casa[];
  votacoes: IndiceDeVotacoes | null;
  emendas: IndiceDeEmendas | null;
  fornecedores: Pick<IndiceDeFornecedores, 'total' | 'casas'> | null;
  temEleitos: boolean;
}

const CARGOS_DO_EXECUTIVO = ['presidente', 'vice_presidente', 'governador', 'vice_governador', 'prefeito', 'vice_prefeito'];

export function paginaInicial(site: Site, d: DadosDoInicio): Pagina {
  const { indice } = d;
  const descricao = DESCRICOES[''];
  const modificado = dia(indice.gerado_em);
  const emExercicio = indice.politicos.filter((p) => p.em_exercicio).length;
  const executivo = indice.politicos
    .filter((p) => CARGOS_DO_EXECUTIVO.includes(p.cargo))
    .sort((a, b) => ORDEM_CARGOS.indexOf(a.cargo) - ORDEM_CARGOS.indexOf(b.cargo) || porNome(a, b));
  const municipios = d.emendas?.lugares.filter((l) => l.municipio).length ?? 0;

  const conteudo = html`<div class="doc-artigo prosa"><h1>Atividade de políticos brasileiros, com fonte e data</h1><p>Votos, despesas, proposições, discursos, candidaturas e atos de quem exerce ou exerceu mandato federal desde 2019, ou estadual e municipal desde 2022.</p><p>O site tem ${plural(
    indice.politicos.length,
    'perfil',
    'perfis',
  )}, ${inteiro(emExercicio)} de quem está em exercício. Cada registro traz a fonte oficial e a data de captura.</p><h2>O que consultar</h2><ul>${
    d.votacoes
      ? html`<li><a href="votacoes">Votações nominais</a>: ${plural(d.votacoes.total, 'votação', 'votações')} de ${plural(d.votacoes.casas.length, 'casa legislativa', 'casas legislativas')}, com o voto de cada parlamentar.</li>`
      : null
  }${
    d.emendas
      ? html`<li><a href="emendas">Emendas por município</a>: ${plural(municipios, 'município', 'municípios')} e ${plural(d.emendas.lugares.length - municipios, 'governo de estado', 'governos de estado')} com emenda individual ao Orçamento da União.</li>`
      : null
  }${
    d.fornecedores
      ? html`<li><a href="fornecedores">Fornecedores</a>: ${plural(d.fornecedores.total, 'empresa', 'empresas')} nas despesas de parlamentares de ${plural(d.fornecedores.casas.length, 'casa', 'casas')}.</li>`
      : null
  }${d.temEleitos ? html`<li><a href="eleitos/${ELEICAO}">Eleitos em ${ELEICAO}</a>, por cargo, estado e partido.</li>` : null}<li><a href="dados-abertos">Dados abertos</a>, em CSV e JSON, sob licença CC BY 4.0.</li><li><a href="metodologia">Metodologia</a>, <a href="fontes">fontes</a> e <a href="politica-editorial">política editorial</a>.</li></ul>${
    d.casas.length
      ? html`<h2>Casas legislativas</h2><ul>${d.casas.map(
          (c) => html`<li><a href="casas/${c.id}">${c.nome}</a>: ${inteiro(c.membros.filter((p) => p.em_exercicio).length)} em exercício</li>`,
        )}</ul>`
      : null
  }${
    executivo.length
      ? html`<h2>Poder Executivo</h2><ul>${executivo.map(
          (p) =>
            html`<li>${linkDoPerfil(p)}: ${[rotuloCargo(p.cargo), rotuloLocal(p.esfera, p.ente, p.uf), p.partido, SITUACOES[situacaoDe(p)]].filter(Boolean).join(' · ')}</li>`,
        )}</ul>`
      : null
  }</div>`;

  return {
    caminho: '',
    titulo: TITULOS[''],
    descricao,
    indexar: true,
    conteudo,
    modificado,
    estruturados: [
      {
        '@context': CONTEXTO,
        ...siteEstruturado(site),
        description: descricao,
        // A busca do site vive no endereço da página inicial: ?q=nome.
        potentialAction: { '@type': 'SearchAction', target: { '@type': 'EntryPoint', urlTemplate: `${site.url}?q={termo}` }, 'query-input': 'required name=termo' },
      },
    ],
  };
}

// Páginas de endereço fixo.

function paginaFixa(site: Site, caminho: PaginaFixa, nome: string, corpo: Html, modificado: string | null, extras: object[] = []): Pagina {
  const descricao = DESCRICOES[caminho];
  const trilha: Trilha = [INICIO, [nome, caminho]];
  return {
    caminho,
    titulo: TITULOS[caminho],
    descricao,
    indexar: true,
    conteudo: html`${migalhas(trilha)}<div class="doc-artigo prosa"><h1>${nome}</h1>${corpo}</div>`,
    modificado,
    estruturados: [paginaEstruturada(site, { caminho, descricao, modificado }, nome, trilha), ...extras],
  };
}

function fonteTranscrita(nome: string, fonte: { url: string; copia: string; copiadaEm: string }): Html {
  return html`<a href="${fonte.url}" rel="noopener noreferrer">${nome}</a>, pela <a href="${fonte.copia}" rel="noopener noreferrer">cópia arquivada em ${data(fonte.copiadaEm)}</a>`;
}

/** A lista dos partidos registrados e a dos extintos (ADR-0181). */
export function paginaDosPartidos(site: Site): Pagina {
  const corpo = html`<p>${DESCRICOES.partidos}</p><h2>Como um partido surge, muda e acaba</h2><ul>${TERMOS.map(
    ([termo, explicacao, artigo]) => html`<li>${termo}: ${explicacao} Lei 9.096/1995, ${artigo}.</li>`,
  )}</ul><h2>Partidos registrados no TSE</h2><table><thead><tr><th scope="col">Partido</th><th scope="col">Número</th><th scope="col">Registro no TSE</th></tr></thead><tbody>${[...PARTIDOS]
    .sort((a, b) => a.sigla.localeCompare(b.sigla, 'pt-BR'))
    .map((p) => html`<tr><th scope="row"><a href="partidos/${p.id}">${nomeComSigla(p)}</a></th><td>${String(p.numero)}</td><td>${data(p.registro)}</td></tr>`)}</tbody></table><h2>Partidos que deixaram de existir</h2><ul>${partidosExtintos().map(
    (x) => html`<li>${x.nome}: ${x.tipo === 'fusao' ? 'fusão' : 'incorporação'} em ${data(x.data)}. ${x.para}. Hoje: <a href="partidos/${x.hoje.id}">${nomeComSigla(x.hoje)}</a>.</li>`,
  )}</ul><h2>As regras antes de 1995</h2><ul>${REGRAS_ANTERIORES.map(
    (r) => html`<li>${data(r.data)}: ${r.texto} <a href="${r.url}" rel="noopener noreferrer">${r.norma}</a>.</li>`,
  )}</ul><p>Os nomes Arena e MDB vêm de <a href="${FONTE_DA_ARENA_E_DO_MDB}" rel="noopener noreferrer">reportagem da Agência Câmara</a>.</p><p>Fonte: ${fonteTranscrita('partidos registrados no TSE', FONTE_DOS_PARTIDOS)}.</p>`;
  return paginaFixa(site, 'partidos', 'História dos partidos', corpo, FONTE_DOS_PARTIDOS.copiadaEm);
}

/** A linha do tempo de um partido (ADR-0181). */
export function paginaDoPartido(site: Site, partido: Partido): Pagina {
  const caminho = `partidos/${partido.id}`;
  const nome = nomeComSigla(partido);
  const trilha: Trilha = [INICIO, ['História dos partidos', 'partidos'], [nome, caminho]];
  const descricao = descricaoDoPartido(nome);
  const modificado = FONTE_DOS_PARTIDOS.copiadaEm;
  const federacao = federacaoDoPartido(partido);
  const outros = (federacao?.partidos ?? []).filter((id) => id !== partido.id).flatMap((id) => partidoPorId(id) ?? []);
  const conteudo = html`${migalhas(trilha)}<div class="doc-artigo prosa"><h1>${nome}</h1><p>Número na urna: ${String(partido.numero)}. Registro no TSE: ${data(partido.registro)}.</p><h2>De onde veio</h2><ol>${historiaDoPartido(
    partido,
  ).map((x) => html`<li>${data(x.data)}: ${fraseDoPasso(x)}${x.processo ? ` Processo no TSE: ${x.processo}.` : ''}</li>`)}</ol>${
    federacao
      ? html`<h2>Federação</h2><p>Desde ${data(federacao.registro)}, integra a ${federacao.nome}, com:</p><ul>${outros.map(
          (o) => html`<li><a href="partidos/${o.id}">${nomeComSigla(o)}</a></li>`,
        )}</ul><p>Fonte: ${fonteTranscrita('federações registradas no TSE', FONTE_DAS_FEDERACOES)}.</p>`
      : null
  }<p>Fonte: ${fonteTranscrita('partidos registrados no TSE', FONTE_DOS_PARTIDOS)}. <a href="${partido.pagina}" rel="noopener noreferrer">Estatuto do partido, no TSE</a>.</p></div>`;
  return {
    caminho,
    titulo: tituloDoPartido(nome),
    descricao,
    indexar: true,
    conteudo,
    modificado,
    estruturados: [
      paginaEstruturada(site, { caminho, descricao, modificado }, nome, trilha, { about: { '@type': 'PoliticalParty', name: partido.nome, alternateName: partido.sigla } }),
    ],
  };
}

export function paginaDeVotacoes(site: Site, votacoes: IndiceDeVotacoes | null): Pagina {
  const corpo = html`<p>Como cada parlamentar votou, votação por votação, nas casas que publicam o voto de cada um.</p>${
    votacoes
      ? html`<p>${plural(votacoes.total, 'votação', 'votações')} de ${plural(votacoes.casas.length, 'casa legislativa', 'casas legislativas')}.</p><table><thead><tr><th scope="col">Casa</th><th scope="col">Votações</th><th scope="col">Anos</th></tr></thead><tbody>${votacoes.casas.map(
          (c) => html`<tr><th scope="row">${c.nome}</th><td>${inteiro(c.total)}</td><td>${periodoDosAnos(c.anos.map((a) => a.ano))}</td></tr>`,
        )}</tbody></table>`
      : null
  }<p>Os arquivos de cada casa estão em <a href="dados-abertos">dados abertos</a>.</p>`;
  return paginaFixa(site, 'votacoes', 'Votações nominais', corpo, dia(votacoes?.gerado_em));
}

/** Porta da busca por município, com os estados, que têm página própria (ADR-0185). */
export function paginaDeRepresentantes(site: Site, modificado: string | null): Pagina {
  const estados = Object.entries(NOMES_DAS_UFS).sort((a, b) => a[1].localeCompare(b[1], 'pt-BR'));
  const corpo = html`<p>${DESCRICOES.representantes}</p><h2>Pelo estado</h2><ul>${estados.map(([uf, nome]) => html`<li><a href="representantes/${uf.toLowerCase()}">${nome}</a></li>`)}</ul>`;
  return paginaFixa(site, 'representantes', 'Quem me representa', corpo, modificado);
}

/** Quem está no cargo por um estado. O município não tem HTML próprio: são mais de cinco mil. */
export function paginaDoEstadoRepresentado(site: Site, uf: string, politicos: EntradaIndice[], modificado: string | null): Pagina {
  const caminho = `representantes/${uf.toLowerCase()}`;
  const lugar = { uf, municipio: null };
  const titulo = `Quem representa o ${nomeDoRepresentado(lugar, nomeDoLugar(lugar))}`;
  const quem = quemRepresenta(lugar, politicos, nomeDoEnte);
  const trilha: Trilha = [INICIO, ['Quem me representa', 'representantes'], [NOMES_DAS_UFS[uf], caminho]];
  const descricao = `${titulo} hoje: governo, ${uf === 'DF' ? 'Câmara Legislativa' : 'Assembleia Legislativa'}, Câmara dos Deputados e Senado. Cada nome leva ao perfil, com fonte oficial e data.`;
  const conteudo = html`${migalhas(trilha)}<div class="doc-artigo prosa"><h1>${titulo}</h1><p>Quem está no cargo hoje. Senadores e deputados são eleitos pelo ${uf === 'DF' ? 'Distrito Federal' : 'estado'} inteiro.</p>${[
    ...quem.estado,
    ...quem.congresso,
    ...quem.presidencia,
  ].map((g) => html`<h2>${rotuloCargo(g.cargo)}</h2>${g.pessoas.length ? listaDePessoas(g.pessoas) : html`<p>O site não tem registro de quem está neste cargo hoje.${g.ultimo ? html` Quem saiu por último foi ${linkDoPerfil(g.ultimo)}. Situação: ${g.ultimo.situacao}.` : null}</p>`}`)}<p><a href="representantes">Procurar por município ou por outro estado</a></p></div>`;
  return {
    caminho,
    titulo: comSite(titulo),
    descricao,
    indexar: true,
    conteudo,
    modificado,
    estruturados: [paginaEstruturada(site, { caminho, descricao, modificado }, titulo, trilha)],
  };
}

export function paginaDeEmendas(site: Site, emendas: IndiceDeEmendas | null): Pagina {
  const municipios = emendas?.lugares.filter((l) => l.municipio).length ?? 0;
  const origem = enderecoExterno(emendas?.url_origem);
  const corpo = html`<p>${DESCRICOES.emendas}</p>${
    emendas
      ? html`<p>${plural(municipios, 'município', 'municípios')} e ${plural(emendas.lugares.length - municipios, 'governo de estado', 'governos de estado')} com emenda individual registrada.</p><table><thead><tr><th scope="col">Orçamento</th><th scope="col">Pago até a captura</th><th scope="col">Com lugar, na busca</th></tr></thead><tbody>${emendas.anos.map(
          (a) => html`<tr><th scope="row">${a.ano}</th><td>${moeda(a.pago)}</td><td>${moeda(a.com_lugar)}</td></tr>`,
        )}</tbody></table><p>Nos orçamentos até 2024, a maior parte do dinheiro da saúde saiu em nome do Banco do Brasil, e a fonte não diz para qual município foi. Nesses anos, a soma de cada lugar é menor que o total que ele recebeu.</p>${
          origem
            ? html`<p>Fonte: <a href="${origem}" rel="noopener noreferrer">Portal da Transparência, arquivo de emendas parlamentares (ZIP)</a>, capturado em ${data(emendas.capturado_em)}.</p>`
            : null
        }`
      : null
  }`;
  return paginaFixa(site, 'emendas', 'Emendas por município', corpo, dia(emendas?.gerado_em));
}

export function paginaDeFornecedores(site: Site, fornecedores: Pick<IndiceDeFornecedores, 'total' | 'casas' | 'gerado_em'> | null): Pagina {
  const corpo = html`<p>${DESCRICOES.fornecedores}</p>${
    fornecedores
      ? html`<p>${plural(fornecedores.total, 'empresa', 'empresas')} com CNPJ nas despesas publicadas.</p><h2>De onde vêm os registros</h2><table><thead><tr><th scope="col">Casa</th><th scope="col">Desde</th><th scope="col">Registros</th></tr></thead><tbody>${fornecedores.casas.map(
          (c) => html`<tr><th scope="row">${c.nome}</th><td>${c.inicio}</td><td>${inteiro(c.registros)}</td></tr>`,
        )}</tbody></table>`
      : null
  }`;
  return paginaFixa(site, 'fornecedores', 'Fornecedores', corpo, dia(fornecedores?.gerado_em));
}

export function paginaDosEleitos(site: Site, eleitos: ListaDeEleitos): Pagina {
  const eleicao = String(eleitos.eleicao);
  const caminho = `eleitos/${eleicao}`;
  const nome = `Eleitos em ${eleicao}`;
  const descricao = descricaoDosEleitos(eleicao);
  const modificado = dia(eleitos.gerado_em);
  const trilha: Trilha = [INICIO, [nome, caminho]];
  const cargos = [...new Set(eleitos.eleitos.map((e) => e.cargo))].sort((a, b) => ORDEM_CARGOS.indexOf(a) - ORDEM_CARGOS.indexOf(b));
  const origem = enderecoExterno(eleitos.url_origem);

  const conteudo = html`${migalhas(trilha)}<div class="doc-artigo prosa"><h1>${nome}</h1><p>Quem foi eleito, por qual partido, quando é a posse e o cargo que cada pessoa exerce hoje.</p><p>${plural(
    eleitos.eleitos.length,
    'pessoa eleita com perfil no site',
    'pessoas eleitas com perfil no site',
  )}.${origem ? html` Fonte: <a href="${origem}" rel="noopener noreferrer">Tribunal Superior Eleitoral</a>, capturado em ${data(eleitos.capturado_em)}.` : null}</p>${cargos.map((cargo) => {
    const doCargo = eleitos.eleitos.filter((e) => e.cargo === cargo).sort((a, b) => (a.uf ?? '').localeCompare(b.uf ?? '') || porNome(a, b));
    return html`<h2>${rotuloCargo(cargo)}</h2><ul>${doCargo.map(
      (e) =>
        html`<li>${ID_DE_PERFIL.test(e.politico_id) ? html`<a href="politico/${e.politico_id}">${e.nome}</a>` : e.nome} (${[e.partido, e.uf].filter(Boolean).join('-')})</li>`,
    )}</ul>`;
  })}</div>`;

  return {
    caminho,
    titulo: tituloDosEleitos(eleicao),
    descricao,
    indexar: true,
    conteudo,
    modificado,
    json: `dados/eleitos/${eleicao}.json`,
    estruturados: [paginaEstruturada(site, { caminho, descricao, modificado }, nome, trilha)],
  };
}

function tamanho(bytes: number): string {
  return bytes >= 1_000_000 ? `${inteiro(Math.round(bytes / 100_000) / 10)} MB` : `${inteiro(Math.max(1, Math.round(bytes / 1000)))} kB`;
}

export function paginaDeDadosAbertos(site: Site, manifesto: ManifestoDeArquivos | null, indice: Indice): Pagina {
  const arquivos = (manifesto?.arquivos ?? []).filter((a) => /^[\w.-]+$/.test(a.arquivo));
  const modificado = dia(manifesto?.gerado_em ?? indice.gerado_em);
  const corpo = html`<p>Arquivos com os políticos do site, para baixar e reutilizar. Cada perfil também tem o próprio arquivo JSON, com fonte e data de captura de cada registro.</p><h2>Licença CC BY 4.0</h2><p>Você pode copiar, redistribuir e adaptar os dados para qualquer fim, inclusive comercial, desde que cite a fonte.</p>${
    arquivos.length
      ? html`<h2>Arquivos para baixar</h2><ul>${arquivos.map(
          (a) =>
            html`<li><a href="dados/dumps/${a.arquivo}">${a.titulo}</a> (${a.formato}, ${plural(a.total_registros, 'registro', 'registros')}, ${tamanho(a.tamanho_bytes)}). ${a.descricao}</li>`,
        )}</ul>`
      : null
  }<h2>Arquivos que o site lê</h2><ul><li><a href="dados/index.json">dados/index.json</a>: identificador, nome, cargo, partido, estado e situação de cada perfil.</li><li>dados/politicos/{id}.json.gz: o perfil de cada pessoa, com os blocos de registros, em JSON compactado com gzip. O {id} é o do índice.</li><li><a href="dados/fontes.json">dados/fontes.json</a>: as fontes oficiais, com endereço, formato e limites.</li><li><a href="dados/_meta/execucao.json">dados/_meta/execucao.json</a>: a situação da última coleta de cada fonte.</li><li><a href="sitemap.xml">sitemap.xml</a>: o endereço de cada página do site.</li><li><a href="llms.txt">llms.txt</a>: o que o site tem e onde estão os dados, em texto, para quem lê por programa.</li></ul>`;

  const conjunto = {
    '@context': CONTEXTO,
    '@type': 'Dataset',
    '@id': `${site.url}dados-abertos#dados`,
    name: `${NOME_DO_SITE}: atividade de políticos brasileiros`,
    description:
      'Votos, despesas, proposições, discursos, emendas, mandatos e candidaturas de políticos brasileiros, reunidos de fontes oficiais. Cada registro traz a fonte e a data de captura.',
    url: `${site.url}dados-abertos`,
    license: LICENCA_DOS_DADOS,
    isAccessibleForFree: true,
    inLanguage: 'pt-BR',
    spatialCoverage: { '@type': 'Place', name: 'Brasil' },
    temporalCoverage: '2019/..',
    creator: { '@type': 'Organization', name: NOME_DO_SITE, url: site.url },
    ...(modificado ? { dateModified: modificado } : {}),
    ...(arquivos.length
      ? {
          distribution: arquivos.map((a) => ({
            '@type': 'DataDownload',
            name: a.titulo,
            encodingFormat: a.formato === 'CSV' ? 'text/csv' : a.formato === 'JSON' ? 'application/json' : a.formato,
            contentUrl: `${site.url}dados/dumps/${a.arquivo}`,
            contentSize: `${a.tamanho_bytes} B`,
          })),
        }
      : {}),
  };
  return paginaFixa(site, 'dados-abertos', 'Dados abertos', corpo, modificado, [conjunto]);
}

/** Os mesmos rótulos da página de estado do site. */
const SITUACOES_DA_COLETA: Record<string, string> = { ok: 'Coleta concluída', parcial: 'Coleta incompleta', falha: 'Coleta com falha', nao_executada: 'Sem coleta' };

export function paginaDeEstado(site: Site, execucao: Execucao | null): Pagina {
  const corpo = html`<p>${DESCRICOES.estado}</p>${
    execucao
      ? html`<p>Última execução terminada em ${data(execucao.terminado_em)}, com ${plural(execucao.publicados, 'perfil publicado', 'perfis publicados')}. ${resumoDasColetas(
          execucao.fontes,
        )}</p><table><thead><tr><th scope="col">Coleta</th><th scope="col">Situação</th><th scope="col">Última coleta válida</th></tr></thead><tbody>${execucao.fontes.map(
          (f) => html`<tr><th scope="row">${NOMES_DAS_COLETAS[f.fonte] ?? f.fonte}</th><td>${SITUACOES_DA_COLETA[f.status] ?? f.status}</td><td>${data(f.ultima_coleta_ok)}</td></tr>`,
        )}</tbody></table>`
      : null
  }`;
  return paginaFixa(site, 'estado', 'Estado das coletas', corpo, dia(execucao?.terminado_em));
}

/** Página que depende da escolha de cada visitante. O conteúdo é do navegador da pessoa: o HTML só diz o que ela faz. */
export function paginaPessoal(caminho: 'comparar' | 'acompanhados'): Pagina {
  const nome = caminho === 'comparar' ? 'Lado a lado' : 'Acompanhados';
  return {
    caminho,
    titulo: TITULOS[caminho],
    descricao: DESCRICOES[caminho],
    indexar: false,
    conteudo: html`${migalhas([INICIO, [nome, caminho]])}<div class="doc-artigo prosa"><h1>${nome}</h1><p>${DESCRICOES[caminho]}</p></div>`,
  };
}

/** Nome de cada fonte pelo identificador, para o resumo do perfil. */
export function nomesDasFontes(fontes: Fonte[] | null): Map<string, string> {
  return new Map((fontes ?? []).map((f) => [f.id, f.nome]));
}
