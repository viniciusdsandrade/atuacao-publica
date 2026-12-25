import type { AnoDoCusto } from './modelo';

const DL_276 = { norma: 'Decreto Legislativo 276/2014', fonte: 'https://normas.leg.br/?urn=urn:lex:br:federal:decreto.legislativo:2014-12-18;276' };
const DL_172 = { norma: 'Decreto Legislativo 172/2022', fonte: 'https://normas.leg.br/?urn=urn:lex:br:federal:decreto.legislativo:2022-12-21;172' };

/** O subsídio é o mesmo para deputado federal e senador (ADR-0192). */
export const SUBSIDIOS = [
  { periodo: 'de fevereiro de 2025 em diante', valor: 46366.19, ...DL_172 },
  { periodo: 'de fevereiro de 2024 a janeiro de 2025', valor: 44008.52, ...DL_172 },
  { periodo: 'de abril de 2023 a janeiro de 2024', valor: 41650.92, ...DL_172 },
  { periodo: 'de janeiro a março de 2023', valor: 39293.32, ...DL_172 },
  { periodo: 'de fevereiro de 2015 a dezembro de 2022', valor: 33763, ...DL_276 },
];

const MESES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro'];

/** Os anos de uma casa, do mais novo ao mais antigo. */
export function anosDaCasa(anos: AnoDoCusto[], casa: AnoDoCusto['casa']): AnoDoCusto[] {
  return anos.filter((a) => a.casa === casa).sort((a, b) => b.ano - a.ano);
}

/** A soma da verba de gabinete e os meses que a Câmara publicou, ou null quando o ano não tem a verba. */
export function verbaDoAno(a: AnoDoCusto): { total: number; meses: string } | null {
  const lancados = [...(a.verba_de_gabinete ?? [])].sort((x, y) => x.mes - y.mes);
  if (lancados.length === 0) {
    return null;
  }
  // Soma em centavos, para o total não herdar o erro da soma de decimais.
  const total = lancados.reduce((soma, m) => soma + Math.round(m.valor * 100), 0) / 100;
  const [primeiro, ultimo] = [lancados[0].mes, lancados[lancados.length - 1].mes];
  const intervalo = primeiro === ultimo ? MESES[primeiro - 1] : `${MESES[primeiro - 1]} a ${MESES[ultimo - 1]}`;
  // Com mês faltando no meio, o intervalo sozinho diria mais do que a fonte.
  const meses = ultimo - primeiro + 1 === lancados.length ? intervalo : `${lancados.length} meses, entre ${MESES[primeiro - 1]} e ${MESES[ultimo - 1]}`;
  return { total, meses };
}

export function totalDosOutrosGastos(a: AnoDoCusto): number {
  return (a.outros_gastos ?? []).reduce((soma, g) => soma + Math.round(g.valor * 100), 0) / 100;
}
