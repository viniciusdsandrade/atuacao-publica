import { ChangeDetectionStrategy, Component, computed, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, startWith } from 'rxjs';

import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { tituloDoPartido } from '../metadados';
import {
  FONTE_DAS_FEDERACOES,
  FONTE_DOS_PARTIDOS,
  ROTULOS_DOS_PASSOS,
  federacaoDoPartido,
  fraseDoPasso,
  historiaDoPartido,
  nomeComSigla,
  partidoDaSigla,
  partidoPorId,
} from '../partidos';
import { ORDEM_CARGOS, data, inteiro, rotuloCargo } from '../rotulos';

/** A história de um partido, passo a passo, e quem é dele hoje (ADR-0181). */
@Component({
  selector: 'app-partido',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './partido.html',
})
export class Partido {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly tituloDaAba = inject(Title);

  protected readonly partido = toSignal(this.rota.paramMap.pipe(map((p) => partidoPorId(p.get('partido')))), { requireSync: true });
  private readonly indice = toSignal(this.dados.indice$.pipe(startWith(null), catchError(() => of(null))), { requireSync: true });

  protected readonly passos = computed(() => {
    const p = this.partido();
    return p ? historiaDoPartido(p) : [];
  });

  protected readonly federacao = computed(() => {
    const p = this.partido();
    const f = p && federacaoDoPartido(p);
    return f ? { ...f, outros: f.partidos.filter((id) => id !== p.id).flatMap((id) => partidoPorId(id) ?? []) } : null;
  });

  /** Quem exerce cargo hoje, por cargo. Cada linha leva à lista com o mesmo filtro. Nulo enquanto o índice não chega. */
  protected readonly cargos = computed(() => {
    const id = this.partido()?.id;
    const indice = this.indice();
    if (!id || !indice) {
      return null;
    }
    const cargos = new Map<string, { cargo: string; partido: string; total: number }>();
    for (const p of indice.politicos) {
      if (p.em_exercicio && p.partido && partidoDaSigla(p.partido)?.id === id) {
        const linha = cargos.get(p.cargo) ?? { cargo: p.cargo, partido: p.partido, total: 0 };
        linha.total++;
        cargos.set(p.cargo, linha);
      }
    }
    return [...cargos.values()].sort((a, b) => ORDEM_CARGOS.indexOf(a.cargo) - ORDEM_CARGOS.indexOf(b.cargo));
  });
  protected readonly total = computed(() => this.cargos()?.reduce((soma, c) => soma + c.total, 0) ?? null);

  protected readonly fonte = FONTE_DOS_PARTIDOS;
  protected readonly fonteDasFederacoes = FONTE_DAS_FEDERACOES;
  protected readonly rotulos = ROTULOS_DOS_PASSOS;
  protected readonly frase = fraseDoPasso;
  protected readonly nomeComSigla = nomeComSigla;
  protected readonly rotuloCargo = rotuloCargo;
  protected readonly data = data;
  protected readonly inteiro = inteiro;

  constructor() {
    effect(() => {
      const p = this.partido();
      this.tituloDaAba.setTitle(tituloDoPartido(p ? nomeComSigla(p) : null));
    });
  }
}
