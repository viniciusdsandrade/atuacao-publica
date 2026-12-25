// Composição de cada casa por partido (ADR-0147).

/** Contagens de um partido em uma casa. */
export interface LinhaDaComposicao {
  partido: string;
  hoje: number;
  eleitos: number;
  /** Eleitos que já exercem o mesmo cargo na casa. */
  jaNaCasa: number;
}

/** Como a fonte escreve quem não tem filiação. */
const SEM_PARTIDO = 'Sem partido';

/** Uma linha por partido, em ordem alfabética, com "Sem partido" no fim. */
export function composicaoPorPartido(hoje: string[], eleitos: { partido: string; jaNaCasa: boolean }[]): LinhaDaComposicao[] {
  const linhas = new Map<string, LinhaDaComposicao>();
  const linha = (partido: string): LinhaDaComposicao => {
    const nova = linhas.get(partido) ?? { partido, hoje: 0, eleitos: 0, jaNaCasa: 0 };
    linhas.set(partido, nova);
    return nova;
  };
  for (const partido of hoje) {
    linha(partido).hoje++;
  }
  for (const e of eleitos) {
    linha(e.partido).eleitos++;
    if (e.jaNaCasa) {
      linha(e.partido).jaNaCasa++;
    }
  }
  return [...linhas.values()].sort(
    (a, b) => Number(a.partido === SEM_PARTIDO) - Number(b.partido === SEM_PARTIDO) || a.partido.localeCompare(b.partido, 'pt-BR'),
  );
}

/** As colunas da tabela do que o site tem de cada casa (ADR-0191), na ordem do arquivo. */
export const BLOCOS_DA_CASA: readonly (readonly [id: string, rotulo: string])[] = [
  ['votos', 'Votos nominais'],
  ['despesas', 'Despesas'],
  ['proposicoes', 'Proposições'],
  ['discursos', 'Discursos'],
  ['eventos', 'Presença e eventos'],
  ['orgaos_e_frentes', 'Comissões e frentes'],
];

/** "2023 a 2026", "2026", "com registro" quando não há data, ou "sem registro". */
export function periodoDoBloco(periodo: { de?: number; ate?: number } | undefined): string {
  if (!periodo) {
    return 'sem registro';
  }
  if (!periodo.de) {
    return 'com registro';
  }
  return periodo.de === periodo.ate ? String(periodo.de) : `${periodo.de} a ${periodo.ate}`;
}
