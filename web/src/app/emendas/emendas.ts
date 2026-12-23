import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { procurarLugares, soma, textoDoLugar } from '../emendas';
import { Icone } from '../icone/icone';
import { IndiceDeEmendas } from '../modelo';
import { NOMES_DAS_UFS, data, inteiro, moeda, nomeDoLugar } from '../rotulos';

/** Quantos lugares entram a cada "Mostrar mais". */
const LOTE = 50;
/** "Itu" e "Exu" são municípios. Com uma letra só, a lista teria milhares de nomes. */
const MINIMO_DA_BUSCA = 2;

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; indice: IndiceDeEmendas };

/** Busca do município ou do governo de estado que recebeu emenda individual (ADR-0159). Não há "quem recebeu mais". */
@Component({
  selector: 'app-emendas',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './emendas.html',
})
export class Emendas {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly carga = toSignal(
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
  protected readonly indice = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.indice : null;
  });

  protected readonly filtro = signal('');
  protected readonly uf = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  protected readonly ufs = Object.entries(NOMES_DAS_UFS)
    .map(([sigla, nome]) => ({ sigla, nome }))
    .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR'));
  protected readonly ufValida = computed(() => (this.uf() in NOMES_DAS_UFS ? this.uf() : ''));
  protected readonly buscando = computed(() => this.ufValida() !== '' || this.filtro().replace(/[^\p{L}\p{N}]/gu, '').length >= MINIMO_DA_BUSCA);

  private readonly textos = computed(() => (this.indice()?.lugares ?? []).map((l) => textoDoLugar(l, nomeDoLugar(l))));
  protected readonly encontrados = computed(() => {
    const indice = this.indice();
    return indice && this.buscando() ? procurarLugares(indice.lugares, this.textos(), this.filtro(), this.ufValida()) : [];
  });
  protected readonly visiveis = computed(() => this.encontrados().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.encontrados().length - this.visiveis().length);
  protected readonly municipios = computed(() => (this.indice()?.lugares ?? []).filter((l) => l.municipio !== null).length);
  /** Pagos a empresas, órgãos federais e pessoas: a sede de quem vendeu não é o lugar da emenda. */
  protected readonly cobertura = computed(() =>
    (this.indice()?.anos ?? []).map((a) => ({ ...a, sem_lugar: soma([a.recebido, -a.com_lugar, -a.pelo_banco]) })),
  );

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;
  protected readonly nomeDoLugar = nomeDoLugar;

  constructor() {
    // Link ou Voltar trazem outra busca. O que a própria página escreve no endereço não passa pelo roteador.
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => {
      this.filtro.set(p.get('q') ?? '');
      this.uf.set(p.get('uf') ?? '');
      this.mostrar.set(Math.max(LOTE, Number(p.get('mostrar')) || 0));
    });

    // Espelha a busca no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      const q = this.filtro().trim();
      const uf = this.ufValida();
      const mostrar = this.mostrar();
      const consulta = new URLSearchParams({
        ...(uf ? { uf } : {}),
        ...(q ? { q } : {}),
        ...(mostrar > LOTE ? { mostrar: String(mostrar) } : {}),
      }).toString();
      const espera = setTimeout(() => this.location.replaceState('/emendas', consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.encontrados().length;
      const texto = !this.indice() || !this.buscando() ? '' : total === 1 ? '1 lugar encontrado.' : `${inteiro(total)} lugares encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  protected alterar(campo: 'filtro' | 'uf', valor: string): void {
    this[campo].set(valor);
    this.mostrar.set(LOTE);
  }

  protected limpar(): void {
    this.alterar('filtro', '');
    this.alterar('uf', '');
  }

  protected mostrarMais(): void {
    this.mostrar.update((atual) => atual + LOTE);
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement | HTMLSelectElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
