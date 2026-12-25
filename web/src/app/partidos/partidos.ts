import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, map, of, startWith } from 'rxjs';

import { Dados } from '../dados';
import {
  FONTE_DA_ARENA_E_DO_MDB,
  FONTE_DOS_PARTIDOS,
  LEI_DOS_PARTIDOS,
  PARTIDOS,
  REGRAS_ANTERIORES,
  TERMOS,
  nomeComSigla,
  nomesAnteriores,
  partidoDaSigla,
  partidosExtintos,
} from '../partidos';
import { data, inteiro } from '../rotulos';

/** Os partidos registrados no TSE, com os nomes que já tiveram, e os que deixaram de existir (ADR-0181). */
@Component({
  selector: 'app-partidos',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './partidos.html',
})
export class Partidos {
  private readonly dados = inject(Dados);

  /** Pessoas em exercício por partido. A história não depende do índice: sem ele, a coluna sai da tela. */
  protected readonly emExercicio = toSignal(
    this.dados.indice$.pipe(
      map((indice) => {
        const contagem = new Map<string, number>();
        for (const p of indice.politicos) {
          const id = p.em_exercicio ? partidoDaSigla(p.partido)?.id : undefined;
          if (id) {
            contagem.set(id, (contagem.get(id) ?? 0) + 1);
          }
        }
        return contagem;
      }),
      startWith(null),
      catchError(() => of(null)),
    ),
    { requireSync: true },
  );

  protected readonly linhas = computed(() =>
    [...PARTIDOS]
      .sort((a, b) => a.sigla.localeCompare(b.sigla, 'pt-BR'))
      .map((p) => ({ p, antes: nomesAnteriores(p), pessoas: this.emExercicio()?.get(p.id) ?? 0 })),
  );
  protected readonly extintos = partidosExtintos();
  protected readonly termos = TERMOS;
  protected readonly fonte = FONTE_DOS_PARTIDOS;
  protected readonly lei = LEI_DOS_PARTIDOS;
  protected readonly regras = REGRAS_ANTERIORES;
  protected readonly fonteDaArena = FONTE_DA_ARENA_E_DO_MDB;
  protected readonly nomeComSigla = nomeComSigla;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
}
