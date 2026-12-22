import type { Celula, Planilha } from './csv';
import type { EmendaIndividual, FonteUsada, Lugar, LugarNaBusca, PagamentoDeEmenda, RecebedorDeEmenda } from './modelo';

// Regras das páginas de emendas por lugar (ADR-0159).

/** Código do autor, que dá o nome do arquivo. O da emenda é o ano do orçamento, o autor e o número, com quatro algarismos cada. */
export function autorDaEmenda(codigo: unknown): string | null {
  return typeof codigo === 'string' && /^\d{12}$/.test(codigo) ? codigo.slice(4, 8) : null;
}

/** "Nº 0001 de 2026". O ano é o do orçamento. */
export function nomeDaEmenda(codigo: string): string {
  return `Nº ${codigo.slice(8)} de ${codigo.slice(0, 4)}`;
}

/** O tipo sem o começo, que é igual em todas: "Emenda Individual - Transferências Especiais". */
export function tipoDaEmenda(tipo: string | null): string | null {
  return tipo?.replace(/^Emenda Individual - /, '') ?? null;
}

/** "2026-05" vira "05/2026". */
export function mes(valor: string): string {
  return `${valor.slice(5, 7)}/${valor.slice(0, 4)}`;
}

/** Sem acento, maiúscula nem pontuação, com um espaço em volta de cada palavra. */
function palavras(texto: string): string {
  const limpo = texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
  return ` ${limpo.replace(/[^a-z0-9]+/g, ' ').trim()} `;
}

/** Nome do lugar, UF e nome na fonte, prontos para a busca. */
export function textoDoLugar(lugar: Lugar, nome: string): string {
  return palavras([nome, lugar.uf, lugar.nome_na_fonte ?? ''].join(' '));
}

/**
 * Lugares do estado escolhido que casam com a busca: primeiro os que têm as palavras inteiras, depois os que têm palavras
 * começadas assim. Cada grupo segue a ordem do índice. Quem procura "una" quer Una antes de Unaí.
 */
export function procurarLugares(lugares: LugarNaBusca[], textos: string[], busca: string, uf: string): LugarNaBusca[] {
  const termos = palavras(busca).trim().split(' ').filter(Boolean);
  const inteiras: LugarNaBusca[] = [];
  const comecos: LugarNaBusca[] = [];
  lugares.forEach((lugar, i) => {
    if (uf && lugar.uf !== uf) {
      return;
    }
    if (termos.every((t) => textos[i].includes(` ${t} `))) {
      inteiras.push(lugar);
    } else if (termos.every((t) => textos[i].includes(` ${t}`))) {
      comecos.push(lugar);
    }
  });
  return [...inteiras, ...comecos];
}

/** Soma em centavos, para não acumular erro. A devolução entra com o sinal da fonte. */
export function soma(valores: number[]): number {
  return valores.reduce((total, valor) => total + Math.round(valor * 100), 0) / 100;
}

const { compare } = new Intl.Collator('pt-BR');

export type LinhaDoLugar = PagamentoDeEmenda & { nome: string };

/** Em ordem alfabética de quem propôs. Na mesma pessoa, a emenda mais nova antes. Quem não está no índice fica com o id. */
export function linhasDoLugar(pagamentos: PagamentoDeEmenda[], nomes: Map<string, string>): LinhaDoLugar[] {
  return pagamentos
    .map((p) => ({ ...p, nome: p.autor ?? nomes.get(p.politico_id ?? '') ?? p.politico_id ?? '' }))
    .sort((a, b) => compare(a.nome, b.nome) || compare(b.codigo, a.codigo) || compare(a.recebedor_nome ?? '', b.recebedor_nome ?? ''));
}

const DA_FONTE = ['Fonte', 'Endereço na fonte', 'Capturado em (UTC)'];

function daFonte(fonte: FonteUsada): Celula[] {
  return [fonte.fonte_id, fonte.url_origem, fonte.capturado_em];
}

/** Sem o apóstrofo, a planilha lê o código de doze algarismos como número. */
function codigoNaPlanilha(codigo: string): string {
  return `Emenda ${codigo}`;
}

export function planilhaDoLugar(
  arquivo: string,
  lugar: string,
  fonte: FonteUsada,
  linhas: LinhaDoLugar[],
  cnpj: (cnpj: string) => string,
  pagina: (linha: LinhaDoLugar) => string,
): Planilha {
  return {
    arquivo,
    colunas: [
      ...['Lugar', 'Autoria', 'Id da pessoa', 'Emenda', 'Ano do orçamento', 'Tipo', 'Função'],
      ...['Quem recebeu', 'CNPJ', 'É entidade', 'Valor recebido', 'Último pagamento', 'Página da emenda', ...DA_FONTE],
    ],
    linhas: linhas.map((l): Celula[] => [
      ...[lugar, l.nome, l.politico_id, codigoNaPlanilha(l.codigo), l.ano, l.tipo, l.funcao],
      ...[l.recebedor_nome, cnpj(l.recebedor_cnpj), l.entidade, l.valor, l.ultimo_pagamento, pagina(l), ...daFonte(fonte)],
    ]),
  };
}

/** Um lugar que recebeu dinheiro das emendas de uma pessoa. */
export interface LugarDaPessoa extends Lugar {
  emendas: number;
  anos: number[];
  valor: number;
}

/** Para onde foi o dinheiro das emendas de uma pessoa. */
export interface DestinoDasEmendas {
  lugares: LugarDaPessoa[];
  /** Emendas com algum pagamento. */
  emendas: number;
  /** O que a fonte não liga a um lugar. */
  peloBanco: number;
  outros: number;
  pessoas: number;
  semCnpj: number;
}

/** Banco do Brasil: até 2024, a fonte registrava em nome dele o repasse aos fundos de saúde. */
function peloBanco(r: RecebedorDeEmenda): boolean {
  return r.cnpj?.startsWith('00000000') ?? false;
}

/** Uma linha por lugar, em ordem alfabética do nome. */
export function destinoDasEmendas(emendas: EmendaIndividual[], nomeDoLugar: (lugar: Lugar) => string): DestinoDasEmendas {
  const grupos = new Map<string, { lugar: Lugar; codigos: Set<string>; anos: Set<number>; valores: number[] }>();
  const doBanco: number[] = [];
  const outros: number[] = [];
  for (const e of emendas) {
    for (const r of e.recebedores) {
      if (!r.lugar || !r.uf) {
        (peloBanco(r) ? doBanco : outros).push(r.valor);
        continue;
      }
      let grupo = grupos.get(r.lugar);
      if (!grupo) {
        // O endereço do governo do estado é só a UF. O município da linha dele é a capital.
        const lugar = { id: r.lugar, uf: r.uf, municipio: r.lugar.length === 2 ? null : r.municipio };
        grupo = { lugar, codigos: new Set(), anos: new Set(), valores: [] };
        grupos.set(r.lugar, grupo);
      }
      grupo.codigos.add(e.codigo);
      grupo.anos.add(e.ano);
      grupo.valores.push(r.valor);
    }
  }
  return {
    lugares: [...grupos.values()]
      .map((g) => ({ ...g.lugar, emendas: g.codigos.size, anos: [...g.anos], valor: soma(g.valores) }))
      .sort((a, b) => compare(nomeDoLugar(a), nomeDoLugar(b))),
    emendas: emendas.filter((e) => e.recebedores.length > 0 || e.pessoas || e.sem_cnpj).length,
    peloBanco: soma(doBanco),
    outros: soma(outros),
    pessoas: soma(emendas.map((e) => e.pessoas?.valor ?? 0)),
    semCnpj: soma(emendas.map((e) => e.sem_cnpj ?? 0)),
  };
}

export function planilhaDaPessoa(
  arquivo: string,
  pessoa: { nome: string; id: string },
  fonte: FonteUsada,
  lugares: LugarDaPessoa[],
  nomeDoLugar: (lugar: Lugar) => string,
  pagina: (lugar: LugarDaPessoa) => string,
): Planilha {
  return {
    arquivo,
    colunas: ['Pessoa', 'Id da pessoa', 'Lugar', 'UF', 'Emendas', 'Anos do orçamento', 'Valor recebido', 'Página do lugar', ...DA_FONTE],
    linhas: lugares.map((l): Celula[] => [
      ...[pessoa.nome, pessoa.id, nomeDoLugar(l), l.uf, l.emendas],
      [...l.anos].sort((a, b) => a - b).map(String),
      ...[l.valor, pagina(l), ...daFonte(fonte)],
    ]),
  };
}

/** Em ordem alfabética do município de quem recebeu. Quem vem sem município fica no fim. */
export function recebedoresEmOrdem(recebedores: RecebedorDeEmenda[]): RecebedorDeEmenda[] {
  return [...recebedores].sort(
    (a, b) =>
      Number(a.municipio === null) - Number(b.municipio === null) ||
      compare(a.municipio ?? '', b.municipio ?? '') ||
      compare(a.uf ?? '', b.uf ?? '') ||
      compare(a.nome ?? '', b.nome ?? ''),
  );
}

export function planilhaDaEmenda(
  arquivo: string,
  emenda: { codigo: string; autoria: string },
  fonte: FonteUsada,
  recebedores: RecebedorDeEmenda[],
  cnpj: (cnpj: string) => string,
): Planilha {
  return {
    arquivo,
    colunas: ['Emenda', 'Autoria', 'Quem recebeu', 'CNPJ', 'Natureza jurídica', 'Município', 'UF', 'Valor recebido', 'Último pagamento', ...DA_FONTE],
    linhas: recebedores.map((r): Celula[] => [
      ...[codigoNaPlanilha(emenda.codigo), emenda.autoria, r.nome, r.cnpj && cnpj(r.cnpj), r.natureza, r.municipio, r.uf],
      ...[r.valor, r.ultimo_pagamento, ...daFonte(fonte)],
    ]),
  };
}
