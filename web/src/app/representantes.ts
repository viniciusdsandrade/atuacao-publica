import type { EntradaIndice, Lugar } from './modelo';

// Quem exerce cargo eletivo por um município, um estado e o país (ADR-0185).

export interface GrupoDeCargo {
  cargo: string;
  pessoas: EntradaIndice[];
  /** Sem ninguém em exercício na chefia do governo, quem saiu por último: a situação dele diz o que houve. */
  ultimo: EntradaIndice | null;
}

export interface Representacao {
  /** null quando o site não tem dado municipal do lugar. Vazia na página de um estado. */
  municipio: GrupoDeCargo[] | null;
  estado: GrupoDeCargo[];
  congresso: GrupoDeCargo[];
  presidencia: GrupoDeCargo[];
}

/**
 * Só quem está em exercício, em ordem alfabética. O índice identifica o município pelo código do IBGE, e o lugar das emendas, pelo
 * nome: `nomeDoEnte` liga os dois.
 */
export function quemRepresenta(lugar: Pick<Lugar, 'uf' | 'municipio'>, politicos: EntradaIndice[], nomeDoEnte: (ente: string) => string): Representacao {
  const doEstado = politicos.filter((p) => p.uf === lugar.uf && p.esfera !== 'municipal');
  const doMunicipio = politicos.filter((p) => p.esfera === 'municipal' && p.uf === lugar.uf && nomeDoEnte(p.ente) === lugar.municipio);
  return {
    municipio: !lugar.municipio ? [] : doMunicipio.length > 0 ? porCargo(doMunicipio, ['prefeito', 'vice_prefeito', 'vereador']) : null,
    estado: porCargo(doEstado, ['governador', 'vice_governador', lugar.uf === 'DF' ? 'deputado_distrital' : 'deputado_estadual']),
    congresso: porCargo(doEstado, ['senador', 'deputado_federal']),
    presidencia: porCargo(politicos, ['presidente', 'vice_presidente']),
  };
}

/** Cargo sem ninguém em exercício continua na lista: a página diz que falta. */
function porCargo(politicos: EntradaIndice[], cargos: string[]): GrupoDeCargo[] {
  return cargos.map((cargo) => {
    const doCargo = politicos.filter((p) => p.cargo === cargo);
    const pessoas = doCargo.filter((p) => p.em_exercicio).sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'));
    return { cargo, pessoas, ultimo: pessoas.length === 0 && CHEFIAS.includes(cargo) ? quemSaiuPorUltimo(doCargo) : null };
  });
}

const CHEFIAS = ['presidente', 'governador', 'prefeito'];

/** Pela data que a situação traz. O eleito que ainda não tomou posse não saiu do cargo. */
function quemSaiuPorUltimo(doCargo: EntradaIndice[]): EntradaIndice | null {
  const saida = (p: EntradaIndice) => /\d{4}-\d{2}-\d{2}/.exec(p.situacao ?? '')?.[0] ?? '';
  return doCargo.filter((p) => saida(p) && !p.situacao?.includes('posse prevista')).sort((a, b) => saida(b).localeCompare(saida(a)))[0] ?? null;
}

/** "Campinas (SP)", "Estado de São Paulo" ou "Distrito Federal". Recebe o nome do lugar das emendas, em que o estado é o governo. */
export function nomeDoRepresentado(lugar: Pick<Lugar, 'uf' | 'municipio'>, nomeDoLugar: string): string {
  return lugar.municipio ? nomeDoLugar : nomeDoLugar.replace(/^Governo( do (?=Distrito))?/, (_, distrito) => (distrito ? '' : 'Estado'));
}
