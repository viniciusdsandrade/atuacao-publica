// Geometria do logotipo (ADR-0060). Sem Angular: o site e as páginas estáticas (ADR-0165) desenham o mesmo plenário.

/** Fileiras do plenário, de dentro para fora: raio e assentos. Somam 27, um por unidade da federação. */
const FILEIRAS: ReadonlyArray<readonly [raio: number, assentos: number]> = [
  [7.5, 6],
  [12, 9],
  [16.5, 12],
];

/** Centro do hemiciclo no desenho de 48 por 32. É também o lugar da tribuna. */
export const CENTRO = { x: 24, y: 23.8 };

/** Os dois colchetes, os da citação de fonte. */
export const COLCHETES = 'M7 1.5H1.5v29H7M41 1.5h5.5v29H41';

export interface Assento {
  x: number;
  y: number;
}

/** Assentos em meia-volta, da esquerda para a direita. O passo entre assentos é o mesmo nas três fileiras. */
export function montarAssentos(): Assento[] {
  const assentos: Assento[] = [];
  for (const [raio, quantos] of FILEIRAS) {
    for (let i = 0; i < quantos; i++) {
      const angulo = Math.PI * (1 - i / (quantos - 1));
      assentos.push({
        x: Number((CENTRO.x + raio * Math.cos(angulo)).toFixed(2)),
        y: Number((CENTRO.y - raio * Math.sin(angulo)).toFixed(2)),
      });
    }
  }
  return assentos;
}
