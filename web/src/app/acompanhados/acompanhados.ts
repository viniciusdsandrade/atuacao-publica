import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, catchError, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';

import { LIMITE_DE_ACOMPANHADOS, blocosAcompanhados, idsDoLink, registrosRecentes } from '../acompanhados';
import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { Perfil } from '../modelo';
import { data, inteiro, partidoComNome, rotuloCargo, rotuloCurtoBloco, rotuloLocal } from '../rotulos';
import { casaDaFonte } from '../votacoes';
import { MemoriaAcompanhados } from './memoria-acompanhados';

/** 'erro': o arquivo não respondeu ou o identificador não existe mais. */
type Carga = { id: string; estado: 'carregando' | 'erro' } | { id: string; estado: 'pronto'; perfil: Perfil };

const LINHAS = 30;

/** Quem a pessoa escolheu acompanhar, o que entrou desde que marcou como visto e os registros mais novos (ADR-0162). */
@Component({
  selector: 'app-acompanhados',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './acompanhados.html',
})
export class Acompanhados {
  private readonly dados = inject(Dados);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  protected readonly memoria = inject(MemoriaAcompanhados);
  private readonly parametros = toSignal(inject(ActivatedRoute).queryParamMap);

  private readonly ids = computed(() => this.memoria.lista().map((a) => a.id));
  private readonly cargas = toSignal(
    toObservable(this.ids).pipe(
      distinctUntilChanged((a, b) => a.join() === b.join()),
      switchMap((ids) => (ids.length ? combineLatest(ids.map((id) => this.carregar(id))) : of<Carga[]>([]))),
    ),
    { initialValue: [] as Carga[] },
  );

  private readonly prontos = computed(() => new Map(this.cargas().flatMap((c) => (c.estado === 'pronto' ? [[c.id, c.perfil] as const] : []))));
  protected readonly carregando = computed(() => this.cargas().filter((c) => c.estado === 'carregando').length);
  protected readonly semResposta = computed(() => this.cargas().filter((c) => c.estado === 'erro').map((c) => c.id));

  /** Em ordem alfabética. */
  protected readonly pessoas = computed(() =>
    this.memoria
      .lista()
      .flatMap((a) => {
        const perfil = this.prontos().get(a.id);
        if (!perfil) {
          return [];
        }
        const blocos = blocosAcompanhados(perfil, a);
        return [{ id: a.id, em: a.em, perfil, blocos, novos: blocos.reduce((soma, b) => soma + b.novos, 0) }];
      })
      .sort((a, b) => a.perfil.nome.localeCompare(b.perfil.nome, 'pt-BR')),
  );
  protected readonly novos = computed(() => this.pessoas().reduce((soma, p) => soma + p.novos, 0));

  private readonly recentes = computed(() => registrosRecentes([...this.prontos().values()]));
  protected readonly mostrando = signal(LINHAS);
  protected readonly visiveis = computed(() => this.recentes().slice(0, this.mostrando()));
  protected readonly restantes = computed(() => this.recentes().length - this.visiveis().length);

  /** Pessoas que o link traz e que ainda não estão na lista. */
  protected readonly doLink = computed(() => idsDoLink(this.parametros()?.get('ids') ?? null, this.memoria.lista()));
  protected readonly copia = signal<'feita' | 'falhou' | null>(null);

  protected readonly LIMITE = LIMITE_DE_ACOMPANHADOS;
  protected readonly LINHAS = LINHAS;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly rotuloCargo = rotuloCargo;
  protected readonly rotuloLocal = rotuloLocal;
  protected readonly rotuloCurtoBloco = rotuloCurtoBloco;
  protected readonly partidoComNome = partidoComNome;
  protected readonly casaDaFonte = casaDaFonte;

  constructor() {
    // Quem veio de um link ainda não tem totais guardados: a primeira carga é o ponto de partida da conta.
    effect(() => {
      const prontos = this.prontos();
      untracked(() => {
        const semTotais = this.memoria.lista().filter((a) => a.vistos === null && prontos.has(a.id));
        if (semTotais.length > 0) {
          this.memoria.marcarVistos(new Map(semTotais.map((a) => [a.id, prontos.get(a.id)!])));
        }
      });
    });
  }

  /** Identificador antigo (fusão de perfis) abre o vigente, pelo índice. */
  private carregar(id: string): Observable<Carga> {
    return this.dados.perfil(id).pipe(
      catchError(() =>
        this.dados.indice$.pipe(
          switchMap((indice) => {
            const vigente = indice.aliases[id];
            if (!vigente) {
              throw new Error('perfil não encontrado');
            }
            return this.dados.perfil(vigente);
          }),
        ),
      ),
      map((perfil): Carga => ({ id, estado: 'pronto', perfil })),
      catchError(() => of<Carga>({ id, estado: 'erro' })),
      startWith<Carga>({ id, estado: 'carregando' }),
    );
  }

  protected marcarVistos(): void {
    this.memoria.marcarVistos(this.prontos());
  }

  protected acompanharDoLink(): void {
    for (const id of this.doLink()) {
      this.memoria.incluir(id, null);
    }
    void this.router.navigate(['/acompanhados'], { replaceUrl: true });
  }

  protected async copiarLink(): Promise<void> {
    const caminho = this.location.prepareExternalUrl('/acompanhados?ids=' + this.ids().join(','));
    try {
      await navigator.clipboard.writeText(new URL(caminho, document.baseURI).href);
      this.copia.set('feita');
    } catch {
      this.copia.set('falhou');
    }
  }
}
