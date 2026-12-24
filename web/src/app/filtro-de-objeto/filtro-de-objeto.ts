import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

import { inteiro } from '../rotulos';
import { ContagemDeObjeto } from '../votacoes';

/** Seletor do que foi votado, nas listas de votações e de votos (ADR-0182). As opções são as presentes na lista. */
@Component({
  selector: 'app-filtro-de-objeto',
  host: { class: 'campo' },
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <label [for]="campo()">O que foi votado</label>
    <div class="selecao">
      <select #seletor [id]="campo()" class="controle" (change)="escolher.emit(seletor.value)">
        <option value="" [selected]="!objeto()">Tudo</option>
        @for (o of contagem(); track o.objeto) {
          <option [value]="o.objeto" [selected]="o.objeto === objeto()">{{ o.rotulo }} ({{ inteiro(o.total) }})</option>
        }
      </select>
    </div>
  `,
})
export class FiltroDeObjeto {
  /** Id do seletor na página. */
  readonly campo = input.required<string>();
  readonly contagem = input.required<ContagemDeObjeto[]>();
  readonly objeto = input.required<string>();
  readonly escolher = output<string>();
  protected readonly inteiro = inteiro;
}
