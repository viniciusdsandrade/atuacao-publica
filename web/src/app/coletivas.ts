import type { Celula, Planilha } from './csv';
import type { EmendaColetiva, EmendasColetivas } from './modelo';

// Regras da página das emendas de bancada, de comissão e de relator (ADR-0187).

/** Os três valores como a fonte publica. Um campo nunca é somado a outro. */
export interface Valores {
  emendas: number;
  empenhado: number;
  pago: number;
  restos_pagos: number;
}

export interface LinhaColetiva extends Valores {
  nome: string;
}

export const NOMES_DOS_TIPOS: Record<EmendaColetiva['tipo'], string> = { bancada: 'Bancada estadual', comissao: 'Comissão', relator: 'Relator-geral' };
const TIPOS = Object.keys(NOMES_DOS_TIPOS) as EmendaColetiva['tipo'][];

const { compare } = new Intl.Collator('pt-BR');

/** Soma em centavos, para não acumular erro. */
function somar(linhas: readonly Valores[]): Valores {
  const total = (campo: 'empenhado' | 'pago' | 'restos_pagos') => linhas.reduce((t, l) => t + Math.round(l[campo] * 100), 0) / 100;
  return { emendas: linhas.reduce((t, l) => t + l.emendas, 0), empenhado: total('empenhado'), pago: total('pago'), restos_pagos: total('restos_pagos') };
}

/** Um total por tipo, na ordem bancada, comissão, relator. Tipo sem linha fica fora. */
export function totaisPorTipo(linhas: readonly EmendaColetiva[]): LinhaColetiva[] {
  return TIPOS.map((tipo) => ({ tipo, linhas: linhas.filter((l) => l.tipo === tipo) }))
    .filter((t) => t.linhas.length > 0)
    .map((t) => ({ nome: NOMES_DOS_TIPOS[t.tipo], ...somar(t.linhas) }));
}

/** "Bancada de São Paulo" ordena por "São Paulo", e não pela preposição. */
function chaveDaOrdem(nome: string): string {
  return nome.replace(/^(Bancada|Comissão) (de |do |da )?/, '');
}

/**
 * Uma linha por bancada ou por comissão, em ordem alfabética do nome do estado ou da área. O nome por extenso da comissão vem
 * de quem chama: a fonte abrevia, corta e muda a grafia de um ano para o outro, com o mesmo código.
 */
export function porAutor(
  linhas: readonly EmendaColetiva[],
  tipo: 'bancada' | 'comissao',
  nomeDaComissao: (codigo: string | null, naFonte: string | null) => string,
): LinhaColetiva[] {
  // A fonte muda a grafia de um ano para o outro, e o código é o mesmo. Vale o nome do orçamento mais novo.
  const grupos = new Map<string, EmendaColetiva[]>();
  for (const l of linhas.filter((l) => l.tipo === tipo).sort((a, b) => b.ano - a.ano)) {
    const chave = l.codigo ?? '';
    grupos.set(chave, [...(grupos.get(chave) ?? []), l]);
  }
  // A linha sem autor vai para o fim, fora da ordem alfabética.
  return [...grupos]
    .map(([chave, doAutor]) => {
      const { codigo, nome } = doAutor[0];
      return { semAutor: chave === '', nome: tipo === 'comissao' ? nomeDaComissao(codigo, nome) : (nome ?? 'Bancada não informada na fonte'), ...somar(doAutor) };
    })
    .sort((a, b) => Number(a.semAutor) - Number(b.semAutor) || compare(chaveDaOrdem(a.nome), chaveDaOrdem(b.nome)))
    .map(({ semAutor: _, ...linha }) => linha);
}

export function planilhaDasColetivas(arquivo: string, doc: EmendasColetivas, linhas: readonly EmendaColetiva[]): Planilha {
  return {
    arquivo,
    colunas: ['Ano do orçamento', 'Tipo', 'Autor', 'Código na fonte', 'Emendas', 'Empenhado', 'Pago', 'Restos a pagar pagos', 'Fonte', 'Endereço na fonte', 'Capturado em (UTC)'],
    linhas: linhas.map((l): Celula[] => [
      ...[l.ano, NOMES_DOS_TIPOS[l.tipo], l.nome, l.codigo, l.emendas, l.empenhado, l.pago, l.restos_pagos],
      ...[doc.fonte_id, doc.url_origem, doc.capturado_em],
    ]),
  };
}
