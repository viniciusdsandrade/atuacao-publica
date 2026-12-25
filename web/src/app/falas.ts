import type { FalaNaVotacao } from './modelo';

// Discursos do dia sobre a matéria, separados pelo voto de quem falou (ADR-0189). A ordem de cada grupo é a do arquivo,
// alfabética.

export interface GrupoDeFalas {
  id: 'sim' | 'nao' | 'outros';
  titulo: string;
  falas: FalaNaVotacao[];
}

/** "Sim", "Não" e o resto, nesta ordem. Grupo vazio fica fora. */
export function gruposDeFalas(falas: readonly FalaNaVotacao[]): GrupoDeFalas[] {
  const grupos: GrupoDeFalas[] = [
    { id: 'sim', titulo: 'De quem votou Sim', falas: falas.filter((f) => f.voto === 'Sim') },
    { id: 'nao', titulo: 'De quem votou Não', falas: falas.filter((f) => f.voto === 'Não') },
    { id: 'outros', titulo: 'De quem não votou Sim nem Não', falas: falas.filter((f) => f.voto !== 'Sim' && f.voto !== 'Não') },
  ];
  return grupos.filter((g) => g.falas.length > 0);
}

/** "20:36" de "2026-10-27T20:36". null quando a fonte só informa o dia. */
export function horaDaFala(data: string): string | null {
  return /T(\d{2}:\d{2})/.exec(data)?.[1] ?? null;
}
