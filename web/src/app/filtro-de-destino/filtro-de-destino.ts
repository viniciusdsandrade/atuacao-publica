import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

/** Seletor de até onde foi o projeto, na lista de proposições de uma pessoa (ADR-0183). */
@Component({
  selector: 'app-filtro-de-destino',
  host: { class: 'campo' },
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <label [for]="campo()">Até onde foi</label>
    <div class="selecao">
      <select #seletor [id]="campo()" class="controle" (change)="escolher.emit(seletor.value)">
        <option value="" [selected]="!destino()">Tudo</option>
        @for (d of destinos(); track d.destino) {
          <option [value]="d.destino" [selected]="d.destino === destino()">{{ d.rotulo }}</option>
        }
      </select>
    </div>
  `,
})
export class FiltroDeDestino {
  /** Id do seletor na página. */
  readonly campo = input.required<string>();
  readonly destinos = input.required<{ destino: string; rotulo: string }[]>();
  readonly destino = input.required<string>();
  readonly escolher = output<string>();
}
