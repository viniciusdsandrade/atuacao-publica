import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { procurarLugares, textoDoLugar } from '../emendas';
import { Icone } from '../icone/icone';
import { IndiceDeEmendas } from '../modelo';
import { nomeDoRepresentado } from '../representantes';
import { NOMES_DAS_UFS, inteiro, nomeDoLugar } from '../rotulos';

/** Quantos lugares entram a cada "Mostrar mais". */
const LOTE = 60;
/** "Itu" e "Exu" são municípios. Com uma letra só, a lista teria milhares de nomes. */
const MINIMO_DA_BUSCA = 2;

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; indice: IndiceDeEmendas };

/** Busca do município ou do estado, para ver quem o representa (ADR-0185). A lista de lugares é a das emendas. */
@Component({
  selector: 'app-representantes',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './representantes.html',
})
export class Representantes {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  private readonly carga = toSignal(
    this.tentar$.pipe(
      switchMap(() =>
        this.dados.emendas$.pipe(
          map((indice): Carga => ({ estado: 'pronto', indice })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly erro = computed(() => this.carga().estado === 'erro');
  private readonly lugares = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.indice.lugares : [];
  });

  protected readonly filtro = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  /** Os estados abrem sem busca e sem esperar arquivo nenhum. */
  protected readonly estados = Object.entries(NOMES_DAS_UFS)
    .map(([uf, nome]) => ({ id: uf.toLowerCase(), nome }))
    .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'));
  protected readonly buscando = computed(() => this.filtro().replace(/[^\p{L}\p{N}]/gu, '').length >= MINIMO_DA_BUSCA);
  private readonly textos = computed(() => this.lugares().map((l) => textoDoLugar(l, nomeDoLugar(l))));
  protected readonly encontrados = computed(() => (this.buscando() ? procurarLugares(this.lugares(), this.textos(), this.filtro(), '') : []));
  protected readonly visiveis = computed(() =>
    this.encontrados()
      .slice(0, this.mostrar())
      .map((l) => ({ id: l.id, nome: nomeDoRepresentado(l, nomeDoLugar(l)) })),
  );
  protected readonly restantes = computed(() => this.encontrados().length - this.visiveis().length);
  protected readonly carregando = computed(() => this.carga().estado === 'carregando');

  protected readonly lote = LOTE;
  protected readonly inteiro = inteiro;

  constructor() {
    // Link ou Voltar trazem outra busca. O que a própria página escreve no endereço não passa pelo roteador.
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => this.alterar(p.get('q') ?? ''));

    // Espelha a busca no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      const q = this.filtro().trim();
      const espera = setTimeout(() => this.location.replaceState('/representantes', q ? new URLSearchParams({ q }).toString() : '', this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.encontrados().length;
      const texto = this.carregando() || !this.buscando() ? '' : total === 1 ? '1 lugar encontrado.' : `${inteiro(total)} lugares encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  protected alterar(valor: string): void {
    this.filtro.set(valor);
    this.mostrar.set(LOTE);
  }

  protected mostrarMais(): void {
    this.mostrar.update((atual) => atual + LOTE);
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
