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
