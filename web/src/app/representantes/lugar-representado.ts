import { ChangeDetectionStrategy, Component, computed, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, forkJoin, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { Lugar, LugarNaBusca } from '../modelo';
import { Representacao, nomeDoRepresentado, quemRepresenta } from '../representantes';
import { NOMES_DAS_UFS, data, inteiro, nomeDoEnte, nomeDoLugar, rotuloCargo } from '../rotulos';

/** Eleição geral mais recente, a mesma do menu. */
const ELEICAO = '2026';

type Carga =
  | { estado: 'carregando' }
  | { estado: 'erro' }
  | { estado: 'inexistente' }
  | { estado: 'pronto'; lugar: Pick<Lugar, 'id' | 'uf' | 'municipio'>; emendas: LugarNaBusca | null; quem: Representacao; geradoEm: string };

/** Quem exerce cargo eletivo por um município ou por um estado (ADR-0185). */
@Component({
  selector: 'app-lugar-representado',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './lugar-representado.html',
})
export class LugarRepresentado {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  protected readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.carregar(p.get('lugar') ?? '').pipe(
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly pronta = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c : null;
  });
  /** "Quem representa Campinas (SP)" ou "Quem representa o Estado de São Paulo". */
  protected readonly titulo = computed(() => {
    const l = this.pronta()?.lugar;
    return l ? `Quem representa ${l.municipio ? '' : 'o '}${nomeDoRepresentado(l, nomeDoLugar(l))}` : 'Quem me representa';
  });
  protected readonly blocos = computed(() => {
    const c = this.pronta();
    if (!c) {
      return [];
    }
    const { municipio, estado, congresso, presidencia } = c.quem;
    return [
      ...(c.lugar.municipio && c.lugar.uf !== 'DF' ? [{ id: 'municipio', titulo: 'No município', grupos: municipio }] : []),
      { id: 'estado', titulo: c.lugar.uf === 'DF' ? 'No Distrito Federal' : 'No estado', grupos: estado },
      { id: 'congresso', titulo: 'No Congresso Nacional', grupos: congresso },
      { id: 'presidencia', titulo: 'Na Presidência da República', grupos: presidencia },
    ];
  });

  protected readonly ELEICAO = ELEICAO;
  protected readonly NOMES_DAS_UFS = NOMES_DAS_UFS;
  protected readonly esqueletos = [1, 2, 3, 4];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly rotuloCargo = rotuloCargo;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(`${this.titulo()} · Atuação Pública`));
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }

  /** O estado sai do próprio endereço. O nome do município vem do índice das emendas. */
  private carregar(id: string): Observable<Carga> {
    const uf = id.toUpperCase();
    const estado = uf in NOMES_DAS_UFS && id === id.toLowerCase() ? { id, uf, municipio: null } : null;
    const lugares$ = this.dados.emendas$.pipe(map((i) => i.lugares.find((l) => l.id === id) ?? null));
    return forkJoin({ indice: this.dados.indice$, emendas: estado ? lugares$.pipe(catchError(() => of(null))) : lugares$ }).pipe(
      map(({ indice, emendas }): Carga => {
        const lugar = estado ?? emendas;
        return lugar
          ? { estado: 'pronto', lugar, emendas, quem: quemRepresenta(lugar, indice.politicos, nomeDoEnte), geradoEm: indice.gerado_em }
          : { estado: 'inexistente' };
      }),
    );
  }
}
