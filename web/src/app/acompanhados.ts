import type { Perfil, Registro } from './modelo';

/** Lista de acompanhados (ADR-0162). Fica só no navegador: o site não tem conta nem servidor que a receba. */
export const CHAVE_STORAGE_ACOMPANHADOS = 'atuacao-publica:acompanhados';

/** Cada pessoa é um arquivo de perfil baixado ao abrir a página. */
export const LIMITE_DE_ACOMPANHADOS = 30;

export interface Acompanhado {
  id: string;
  /** Total de registros por bloco na última vez que a pessoa marcou como visto. null: o perfil ainda não carregou nenhuma vez. */
  vistos: Record<string, number> | null;
  /** Dia em que os totais foram guardados. */
  em: string | null;
}

/** Quantos registros há em um bloco e quantos entraram desde então. */
export interface BlocoAcompanhado {
  bloco: string;
  total: number;
  novos: number;
}

export interface RegistroRecente {
  data: string;
  politico: { id: string; nome: string };
  bloco: string;
  titulo: string;
  detalhe: string | null;
  /** Só no voto: a casa e a votação, para a página com todos os votos. */
  votacao: string | null;
  fonte_id: string;
  url: string;
}

/** Blocos com data em cada registro e os campos que os descrevem. */
const RECENTES: Record<string, { data: string; titulo: string[]; detalhe: string[] }> = {
  votos: { data: 'data', titulo: ['proposicao', 'descricao'], detalhe: ['descricao'] },
  proposicoes: { data: 'data_apresentacao', titulo: ['identificacao'], detalhe: ['ementa'] },
  discursos: { data: 'data', titulo: ['tipo'], detalhe: ['resumo'] },
  eventos: { data: 'data', titulo: ['titulo', 'tipo'], detalhe: ['orgao'] },
  atos_normativos: { data: 'data', titulo: ['nome'], detalhe: ['ementa'] },
  agenda_oficial: { data: 'data', titulo: ['titulo'], detalhe: ['local'] },
};

const ID_VALIDO = /^[a-z0-9-]{1,80}$/;

export function lerAcompanhados(armazenamento: Storage | null): Acompanhado[] {
  try {
    const salvo: unknown = JSON.parse(armazenamento?.getItem(CHAVE_STORAGE_ACOMPANHADOS) ?? '[]');
    return Array.isArray(salvo) ? salvo.map(aproveitar).filter((a) => a !== null).slice(0, LIMITE_DE_ACOMPANHADOS) : [];
  } catch {
    return []; // Sem permissão de armazenamento ou texto que não é nosso.
  }
}

function aproveitar(item: unknown): Acompanhado | null {
  const { id, vistos, em } = (item ?? {}) as Record<string, unknown>;
  if (typeof id !== 'string' || !ID_VALIDO.test(id)) {
    return null;
  }
  const totais = vistos && typeof vistos === 'object' ? Object.entries(vistos).filter(([, n]) => typeof n === 'number') : null;
  return { id, vistos: totais && Object.fromEntries(totais), em: typeof em === 'string' ? em : null };
}

/** Falso quando o navegador não deixa guardar. */
export function salvarAcompanhados(lista: Acompanhado[], armazenamento: Storage | null): boolean {
  try {
    if (!armazenamento) {
      return false;
    }
    if (lista.length === 0) {
      armazenamento.removeItem(CHAVE_STORAGE_ACOMPANHADOS);
    } else {
      armazenamento.setItem(CHAVE_STORAGE_ACOMPANHADOS, JSON.stringify(lista));
    }
    return true;
  } catch {
    return false;
  }
}

/** Identificadores do link que leva a lista a outro aparelho, sem repetição e sem o que já está na lista. */
export function idsDoLink(parametro: string | null, lista: Acompanhado[]): string[] {
  const ids = (parametro ?? '').split(',').filter((id) => ID_VALIDO.test(id) && !lista.some((a) => a.id === id));
  return [...new Set(ids)].slice(0, Math.max(0, LIMITE_DE_ACOMPANHADOS - lista.length));
}

export function totaisDe(perfil: Perfil): Record<string, number> {
  return Object.fromEntries(
    Object.entries(perfil.blocos)
      .filter(([, bloco]) => bloco.total > 0)
      .map(([nome, bloco]) => [nome, bloco.total]),
  );
}

/**
 * Compara totais, e não datas: a fonte atrasada publica hoje um registro do mês passado, e ele também é novo no site.
 * Total que diminuiu não é novidade: a fonte tirou ou corrigiu registros.
 */
export function blocosAcompanhados(perfil: Perfil, acompanhado: Acompanhado): BlocoAcompanhado[] {
  return Object.entries(totaisDe(perfil)).map(([bloco, total]) => ({
    bloco,
    total,
    novos: acompanhado.vistos ? Math.max(0, total - (acompanhado.vistos[bloco] ?? 0)) : 0,
  }));
}

/** Registros com data dos perfis dados, do mais novo para o mais antigo. No mesmo dia, em ordem alfabética de nome. */
export function registrosRecentes(perfis: Perfil[]): RegistroRecente[] {
  const recentes: RegistroRecente[] = [];
  for (const perfil of perfis) {
    for (const [bloco, campos] of Object.entries(RECENTES)) {
      for (const r of perfil.blocos[bloco]?.recentes ?? []) {
        const data = texto(r, [campos.data]);
        const titulo = texto(r, campos.titulo);
        if (data && titulo) {
          const detalhe = texto(r, campos.detalhe);
          const voto = bloco === 'votos' ? (texto(r, ['voto']) ?? '(vazio na fonte)') : null;
          recentes.push({
            data: data.substring(0, 10),
            politico: { id: perfil.id, nome: perfil.nome },
            bloco,
            titulo: voto ? `${voto} em ${titulo}` : titulo,
            detalhe: detalhe === titulo ? null : detalhe,
            votacao: voto ? texto(r, ['votacao_id']) : null,
            fonte_id: r.fonte_id,
            url: r.url_origem,
          });
        }
      }
    }
  }
  return recentes.sort((a, b) => b.data.localeCompare(a.data) || a.politico.nome.localeCompare(b.politico.nome, 'pt-BR'));
}

function texto(registro: Registro, campos: string[]): string | null {
  for (const campo of campos) {
    const valor = registro[campo];
    if (typeof valor === 'string' && valor !== '') {
      return valor;
    }
  }
  return null;
}
