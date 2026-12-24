import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, map, of, startWith, switchMap } from 'rxjs';

import { nomeDaComissao } from '../apoios';
import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { planilhaDasColetivas, porAutor, totaisPorTipo } from '../coletivas';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { EmendasColetivas } from '../modelo';
import { TODOS_OS_ANOS, data, inteiro, moeda } from '../rotulos';

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; doc: EmendasColetivas };

/** Emendas sem um parlamentar como autor: o que é cada tipo e quanto teve cada bancada e cada comissão (ADR-0187). */
@Component({
  selector: 'app-coletivas',
  imports: [RouterLink, Icone, BaixarCsv],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './coletivas.html',
})
export class Coletivas {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  private readonly carga = toSignal(
    this.tentar$.pipe(
      switchMap(() =>
        this.dados.emendasColetivas().pipe(
          map((doc): Carga => ({ estado: 'pronto', doc })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly carregando = computed(() => this.carga().estado === 'carregando');
  protected readonly doc = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.doc : null;
  });

  protected readonly ano = signal('');
  protected readonly anos = computed(() => [...new Set((this.doc()?.linhas ?? []).map((l) => l.ano))].sort((a, b) => b - a));
  protected readonly anoValido = computed(() => this.anos().find((a) => String(a) === this.ano()) ?? null);
  private readonly linhas = computed(() => (this.doc()?.linhas ?? []).filter((l) => this.anoValido() === null || l.ano === this.anoValido()));

  protected readonly tabelas = computed(() => [
    { id: 'tipos', titulo: 'Os três tipos', coluna: 'Tipo', linhas: totaisPorTipo(this.linhas()) },
    { id: 'bancadas', titulo: 'Bancadas estaduais', coluna: 'Bancada', linhas: porAutor(this.linhas(), 'bancada', nomeDaComissao) },
    { id: 'comissoes', titulo: 'Comissões', coluna: 'Comissão', linhas: porAutor(this.linhas(), 'comissao', nomeDaComissao) },
  ]);

  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;

  constructor() {
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => this.ano.set(p.get('ano') ?? ''));

    // Um ano que não existe sai do endereço.
    effect(() => {
      if (this.doc() && this.ano() && this.anoValido() === null) {
        this.location.replaceState('/emendas/coletivas', '', this.location.getState());
      }
    });
  }

  protected readonly planilha: MontarPlanilha = () =>
    planilhaDasColetivas(nomeDoArquivo('emendas-coletivas', String(this.anoValido() ?? TODOS_OS_ANOS)), this.doc()!, this.linhas());

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
