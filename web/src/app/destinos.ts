import type { Registro } from './modelo';

/** Até onde foi o projeto (ADR-0183), do fim da tramitação para o começo. A classificação é do site, pela situação da casa. */
const DESTINOS: Record<string, string> = {
  norma: 'Virou lei ou outra norma',
  outra_casa: 'Enviado à outra casa',
  vetado: 'Vetado',
  tramitacao: 'Em tramitação',
  apensado: 'Apensado a outro projeto',
  encerrado: 'Arquivado, rejeitado ou retirado',
};

/** null quando o registro não tem destino ou o valor não é um deles, como num endereço escrito à mão. */
export function rotuloDoDestino(destino: unknown): string | null {
  return typeof destino === 'string' && Object.hasOwn(DESTINOS, destino) ? DESTINOS[destino] : null;
}

/** "Até onde foi: Virou lei ou outra norma (Lei nº 15.301 de 22/12/2025)". */
export function textoDoDestino(r: Registro): string | null {
  const rotulo = rotuloDoDestino(r['destino']);
  return rotulo && `Até onde foi: ${rotulo}${typeof r['norma'] === 'string' ? ` (${r['norma']})` : ''}`;
}

/** Quem só assinou em apoio não é autor: a Câmara separa os dois. */
export function textoDaAssinatura(r: Registro): string | null {
  if (!rotuloDoDestino(r['destino'])) {
    return null;
  }
  if (r['proponente'] === false) {
    return 'Assinou em apoio, sem ser autor';
  }
  return typeof r['autores_total'] === 'number' ? `Um dos ${r['autores_total']} autores` : null;
}

/**
 * Destinos presentes numa lista, para o seletor. Sem a contagem: o site não soma projetos aprovados nem rejeitados de ninguém
 * (ADR-0155). O escolhido entra mesmo quando nada na lista é dele: a pessoa precisa ver o filtro para poder tirá-lo.
 */
export function destinosDaLista(destinos: unknown[], escolhido: string): { destino: string; rotulo: string }[] {
  const presentes = new Set(destinos);
  return Object.entries(DESTINOS)
    .map(([destino, rotulo]) => ({ destino, rotulo }))
    .filter(({ destino }) => presentes.has(destino) || destino === escolhido);
}
