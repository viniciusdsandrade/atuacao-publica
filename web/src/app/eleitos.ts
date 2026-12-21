// Regras da lista de eleitos de uma eleição geral (ADR-0145).
import type { DisputaSemResultado, Eleito } from './modelo';

/** O cargo que a pessoa exerce hoje, comparado com o cargo para o qual foi eleita. */
export type CargoHoje = 'mesmo' | 'outro' | 'nenhum';

export function cargoHoje(e: Eleito): CargoHoje {
  if (e.hoje === null) {
    return 'nenhum';
  }
  return e.hoje.cargo === e.cargo ? 'mesmo' : 'outro';
}

/** Cargo na ordem dada, depois estado e nome. O arquivo já vem em ordem alfabética de nome, e a ordenação a mantém. */
export function porCargoEstadoENome(eleitos: Eleito[], ordemDosCargos: string[]): Eleito[] {
  return [...eleitos].sort(
    (a, b) => ordemDosCargos.indexOf(a.cargo) - ordemDosCargos.indexOf(b.cargo) || (a.uf ?? '').localeCompare(b.uf ?? ''),
  );
}

export interface PartidosPorCargo {
  /** Só os cargos que aparecem na lista. */
  cargos: string[];
  linhas: { partido: string; porCargo: number[]; total: number }[];
  porCargo: number[];
  total: number;
}

/** Quantos eleitos cada partido tem em cada cargo, em ordem alfabética do partido. */
export function partidosPorCargo(eleitos: Eleito[], ordemDosCargos: string[]): PartidosPorCargo {
  const presentes = new Set(eleitos.map((e) => e.cargo));
  const cargos = ordemDosCargos.filter((c) => presentes.has(c));
  const porCargo = cargos.map(() => 0);
  const linhas = new Map<string, number[]>();
  for (const e of eleitos) {
    const coluna = cargos.indexOf(e.cargo);
    const linha = linhas.get(e.partido) ?? cargos.map(() => 0);
    linha[coluna]++;
    porCargo[coluna]++;
    linhas.set(e.partido, linha);
  }
  return {
    cargos,
    linhas: [...linhas]
      .sort(([a], [b]) => a.localeCompare(b, 'pt-BR'))
      .map(([partido, votos]) => ({ partido, porCargo: votos, total: votos.reduce((soma, n) => soma + n, 0) })),
    porCargo,
    total: eleitos.length,
  };
}

/** Disputas sem resultado na fonte, juntas por estado: "Amapá: deputado(a) federal e deputado(a) estadual". */
export function disputasPorEstado(
  disputas: DisputaSemResultado[],
  nomeDoEstado: (uf: string) => string,
  nomeDoCargo: (cargo: string) => string,
): string {
  const lista = new Intl.ListFormat('pt-BR');
  const porEstado = new Map<string, string[]>();
  for (const d of disputas) {
    const estado = d.uf === null ? 'Brasil' : nomeDoEstado(d.uf);
    porEstado.set(estado, [...(porEstado.get(estado) ?? []), nomeDoCargo(d.cargo)]);
  }
  return [...porEstado].map(([estado, cargos]) => `${estado}: ${lista.format(cargos)}`).join('; ');
}
