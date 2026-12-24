import type { Perfil, Registro } from './modelo';

// Recorte dos registros de uma pessoa por mandato (ADR-0184). As datas são as que a fonte publica.

const CARGOS_PARLAMENTARES = ['deputado_federal', 'senador', 'deputado_estadual', 'deputado_distrital', 'vereador'];
const FEDERAIS = ['deputado_federal', 'senador'];
const SEM_FIM = '9999-12-31';

export interface Mandato {
  cargo: string;
  esfera: string;
  ente: string;
  uf: string | null;
  /** Início e fim em AAAA-MM-DD. O início também identifica o mandato no endereço. */
  inicio: string;
  fim: string | null;
  /** Casa dos registros do mandato: o começo do fonte_id, como nas votações. */
  casa: string;
  condicao: string | null;
  situacao: string | null;
}

/**
 * Mandatos de parlamentar já iniciados, do mais novo para o mais antigo. Duas linhas da fonte com o mesmo cargo e a mesma
 * legislatura são o mesmo mandato: é assim que algumas casas registram a saída e a volta.
 */
export function mandatosDe(perfil: Perfil, hoje: string): Mandato[] {
  const mandatos = new Map<string, Mandato>();
  const linhas = [...(perfil.blocos['mandatos']?.registros ?? [])].sort((a, b) => String(a['inicio']).localeCompare(String(b['inicio'])));
  for (const r of linhas) {
    const cargo = String(r['cargo']);
    const inicio = texto(r['inicio']);
    if (!CARGOS_PARLAMENTARES.includes(cargo) || !inicio || inicio > hoje) {
      continue;
    }
    const chave = `${cargo} ${casaDaFonte(r.fonte_id)} ${r['legislatura'] ?? inicio}`;
    const fim = texto(r['fim']);
    const atual = mandatos.get(chave);
    if (atual) {
      atual.fim = atual.fim && fim ? (fim > atual.fim ? fim : atual.fim) : null;
      atual.condicao = texto(r['condicao']) ?? atual.condicao;
      atual.situacao = texto(r['situacao']) ?? atual.situacao;
      continue;
    }
    mandatos.set(chave, {
      cargo,
      esfera: String(r['esfera']),
      ente: String(r['ente']),
      uf: texto(r['uf']),
      inicio,
      fim,
      casa: casaDaFonte(r.fonte_id),
      condicao: texto(r['condicao']),
      situacao: texto(r['situacao']),
    });
  }
  return [...mandatos.values()].sort((a, b) => b.inicio.localeCompare(a.inicio));
}

/** O mandato da casa que cobre a maior parte do período. No empate, o que começou depois. null quando nenhum cobre. */
function mandatoDoPeriodo(mandatos: Mandato[], casa: string, de: string, ate: string): Mandato | null {
  let escolhido: Mandato | null = null;
  let maior = 0;
  for (const m of mandatos.filter((m) => m.casa === casa)) {
    const dias = diasEmComum(m, de, ate);
    if (dias > maior) {
      maior = dias;
      escolhido = m;
    }
  }
  return escolhido;
}

export function mandatoDoDia(mandatos: Mandato[], casa: string, dia: string): Mandato | null {
  return mandatoDoPeriodo(mandatos, casa, dia, dia);
}

/** O que a fonte ou o site só dá por mês, como a soma das despesas. */
export function mandatoDoMes(mandatos: Mandato[], casa: string, ano: number, mes: number): Mandato | null {
  const inicio = `${ano}-${String(mes).padStart(2, '0')}`;
  return mandatoDoPeriodo(mandatos, casa, `${inicio}-01`, `${inicio}-${new Date(Date.UTC(ano, mes, 0)).getUTCDate()}`);
}

/** O que só existe por ano, como a participação em votações. */
export function mandatoDoAno(mandatos: Mandato[], casa: string, ano: number): Mandato | null {
  return mandatoDoPeriodo(mandatos, casa, `${ano}-01-01`, `${ano}-12-31`);
}

/**
 * O orçamento de um ano é votado no fim do ano anterior (ADCT, art. 35, § 2º, III). A emenda é de quem estava no cargo nessa hora:
 * quem estreou em fevereiro de 2023 não tem emenda ao orçamento de 2023. Sem mandato na época, vale o do próprio ano.
 */
export function mandatoDoOrcamento(mandatos: Mandato[], ano: number): Mandato | null {
  const federais = mandatos.filter((m) => FEDERAIS.includes(m.cargo)).map((m) => ({ ...m, casa: 'federal', original: m }));
  const escolhido = mandatoDoPeriodo(federais, 'federal', `${ano - 1}-10-01`, `${ano - 1}-12-31`) ?? mandatoDoAno(federais, 'federal', ano);
  return federais.find((m) => m === escolhido)?.original ?? null;
}

/** O outro mandato da mesma casa que também cobre dias do ano. Nesse ano, a contagem anual soma os dois. */
export function mandatoQueDivideOAno(mandatos: Mandato[], mandato: Mandato, ano: number): Mandato | null {
  return mandatos.find((m) => m !== mandato && m.casa === mandato.casa && diasEmComum(m, `${ano}-01-01`, `${ano}-12-31`) > 0) ?? null;
}

/** "2023 a 2027", ou "2025" quando começa e termina no mesmo ano. */
export function anosDoMandato(m: Mandato): string {
  const [de, ate] = [m.inicio.slice(0, 4), m.fim?.slice(0, 4)];
  return ate === de ? de : ate ? `${de} a ${ate}` : `desde ${de}`;
}

/** Os registros com a data dentro do mandato, do mais novo para o mais antigo. */
export function registrosDoMandato(registros: Registro[], campo: 'data' | 'data_apresentacao', mandatos: Mandato[], mandato: Mandato): Registro[] {
  return registros
    .filter((r) => mandatoDoDia(mandatos, casaDaFonte(r.fonte_id), (texto(r[campo]) ?? '').slice(0, 10)) === mandato)
    .sort((a, b) => String(b[campo]).localeCompare(String(a[campo])));
}

function diasEmComum(m: Mandato, de: string, ate: string): number {
  if (!de) {
    return 0;
  }
  const inicio = m.inicio > de ? m.inicio : de;
  const fim = (m.fim ?? SEM_FIM) < ate ? (m.fim ?? SEM_FIM) : ate;
  return inicio > fim ? 0 : (Date.parse(fim) - Date.parse(inicio)) / 86_400_000 + 1;
}

/** Igual à de votacoes.ts. */
function casaDaFonte(fonteId: string): string {
  return fonteId.split('-', 1)[0];
}

function texto(valor: unknown): string | null {
  return typeof valor === 'string' && valor ? valor : null;
}
