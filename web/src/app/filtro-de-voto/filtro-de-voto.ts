import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import { inteiro } from '../rotulos';
import { ContagemDeVoto } from '../votacoes';

/** Seletor de voto da página da votação e dos votos de uma pessoa (ADR-0180). As opções são os votos presentes na lista. */
@Component({
  selector: 'app-filtro-de-voto',
  host: { class: 'segmentos', role: 'radiogroup', 'aria-labelledby': 'rotulo-voto' },
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <span id="rotulo-voto" class="campo-rotulo">Voto</span>
    <div class="segmentos-lista">
      <label class="segmento">
        <input type="radio" name="voto" value="" [checked]="!voto()" (change)="escolher.emit('')" />
        <span>Todos <small>{{ inteiro(total()) }}</small></span>
      </label>
      @for (c of contagem(); track c.voto) {
        <label class="segmento">
          <input type="radio" name="voto" [value]="c.voto" [checked]="voto() === c.voto" (change)="escolher.emit(c.voto)" />
          <span>{{ c.voto }}@if (c.extenso) {<span class="sr-only"> ({{ c.extenso }})</span>} <small>{{ inteiro(c.total) }}</small></span>
        </label>
      }
    </div>
  `,
})
export class FiltroDeVoto {
  readonly contagem = input.required<(ContagemDeVoto & { extenso?: string | null })[]>();
  readonly total = input.required<number>();
  readonly voto = input.required<string>();
  readonly escolher = output<string>();
  protected readonly inteiro = inteiro;
}
