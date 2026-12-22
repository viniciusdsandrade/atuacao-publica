import { ChangeDetectionStrategy, Component } from '@angular/core';

import { CENTRO, COLCHETES, montarAssentos } from './marca-desenho';

const ASSENTOS = montarAssentos();

/**
 * Logotipo (ADR-0060): o plenário entre colchetes.
 * Os pontos são iguais e de uma cor só: nenhum identifica partido. Os colchetes são os da citação de fonte.
 * O favicon é a redução do mesmo desenho: colchetes e o ponto da tribuna.
 * Cada assento é um círculo: com traço pontilhado, Chromium e WebKit perdem o último ponto da fileira.
 * Decorativo ao lado do nome do site.
 */
@Component({
  selector: 'app-marca',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg class="marca-logo" viewBox="0 0 48 32" aria-hidden="true" focusable="false">
      <path [attr.d]="colchetes" />
      @for (assento of assentos; track $index) {
        <circle [attr.cx]="assento.x" [attr.cy]="assento.y" r="1.7" />
      }
      <circle [attr.cx]="centro.x" [attr.cy]="centro.y" r="2.6" />
    </svg>
  `,
})
export class Marca {
  protected readonly assentos = ASSENTOS;
  protected readonly centro = CENTRO;
  protected readonly colchetes = COLCHETES;
}
