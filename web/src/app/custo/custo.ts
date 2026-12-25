import { ChangeDetectionStrategy, Component, computed, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';

import { SUBSIDIOS, anosDaCasa, totalDosOutrosGastos, verbaDoAno } from '../custo';
import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { AnoDoCusto } from '../modelo';
import { data, inteiro, moeda } from '../rotulos';

interface Conteudo {
  id: string;
  nome: string;
  anos: AnoDoCusto[];
}

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; conteudo: Conteudo };

/** O que a Câmara e o Senado publicam sobre um mandato além da cota parlamentar (ADR-0192). */
@Component({
  selector: 'app-custo',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './custo.html',
})
export class CustoDoMandatoPagina {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.dados.perfil(p.get('id') ?? '').pipe(
          switchMap((perfil) =>
            (perfil.custo_do_mandato ? this.dados.custoDoMandato(perfil.id).pipe(map((c) => c.anos)) : of<AnoDoCusto[]>([])).pipe(
              map((anos): Carga => ({ estado: 'pronto', conteudo: { id: perfil.id, nome: perfil.nome, anos } })),
            ),
          ),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly carregando = computed(() => this.carga().estado === 'carregando');
  protected readonly conteudo = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.conteudo : null;
  });
  protected readonly camara = computed(() => anosDaCasa(this.conteudo()?.anos ?? [], 'camara'));
  protected readonly senado = computed(() => anosDaCasa(this.conteudo()?.anos ?? [], 'senado'));

  protected readonly subsidios = SUBSIDIOS;
  protected readonly verbaDoAno = verbaDoAno;
  protected readonly totalDosOutrosGastos = totalDosOutrosGastos;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;

  constructor() {
    effect(() => {
      const nome = this.conteudo()?.nome;
      this.tituloDaAba.setTitle(`Custo do mandato${nome ? ` · ${nome}` : ''} · Atuação Pública`);
    });
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
