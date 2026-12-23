import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

/** Seletor de tema oficial das listas de votações e de proposições (ADR-0154). As opções são os temas presentes na lista. */
@Component({
  selector: 'app-filtro-de-tema',
  host: { class: 'campo' },
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <label [for]="campo()">Tema</label>
    <div class="selecao">
      <select #seletor [id]="campo()" class="controle" (change)="escolher.emit(seletor.value)">
        <option value="" [selected]="!tema()">Todos</option>
        @for (t of temas(); track t) {
          <option [value]="t" [selected]="t === tema()">{{ t }}</option>
        }
      </select>
    </div>
  `,
})
export class FiltroDeTema {
  /** Id do seletor na página. */
  readonly campo = input.required<string>();
  readonly temas = input.required<string[]>();
  readonly tema = input.required<string>();
  readonly escolher = output<string>();
}
