import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';

import { Planilha, csv } from '../csv';
import { Icone } from '../icone/icone';

/** Monta a planilha. Recebe como transformar uma rota do site em endereço completo. */
export type MontarPlanilha = (endereco: (rota: string) => string) => Planilha;

/** Baixa em CSV a lista filtrada na tela, inteira (ADR-0153). Tudo é feito no navegador, no clique. */
@Component({
  selector: 'app-baixar-csv',
  imports: [Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <button type="button" class="botao botao--pequeno" (click)="baixar()">
      <app-icone nome="seta-baixo" [pequeno]="true" />
      Baixar em CSV
    </button>
  `,
})
export class BaixarCsv {
  readonly planilha = input.required<MontarPlanilha>();

  private readonly location = inject(Location);

  protected baixar(): void {
    const planilha = this.planilha()((rota) => new URL(this.location.prepareExternalUrl(rota), document.baseURI).href);
    const endereco = URL.createObjectURL(new Blob([csv(planilha)], { type: 'text/csv;charset=utf-8' }));
    const link = document.createElement('a');
    link.href = endereco;
    link.download = planilha.arquivo;
    link.click();
    // O navegador ainda lê o endereço depois do clique.
    setTimeout(() => URL.revokeObjectURL(endereco), 30_000);
  }
}
