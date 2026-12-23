import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { MINIMO_DA_BUSCA, cnpjComPontuacao, nomeDoFornecedor, procurarFornecedores, textoDoFornecedor } from '../fornecedores';
import { Icone } from '../icone/icone';
import { IndiceDeFornecedores } from '../modelo';
import { data, inteiro } from '../rotulos';

/** Quantos fornecedores entram a cada "Mostrar mais". */
const LOTE = 50;

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; indice: IndiceDeFornecedores };

/** Busca de fornecedor por nome ou CNPJ (ADR-0156). Nada é listado antes da busca: não há "maiores fornecedores". */
@Component({
  selector: 'app-fornecedores',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './fornecedores.html',
})
export class Fornecedores {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly carga = toSignal(
    this.tentar$.pipe(
      switchMap(() =>
        this.dados.fornecedores$.pipe(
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
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');
  /** Com uma letra só, a lista teria milhares de nomes. */
  protected readonly buscando = computed(() => this.filtro().replace(/[^\p{L}\p{N}]/gu, '').length >= MINIMO_DA_BUSCA);

  /** Só é montado quando alguém digita: são dezenas de milhares de nomes. */
  private readonly textos = computed(() => (this.indice()?.fornecedores ?? []).map(textoDoFornecedor));
  protected readonly encontrados = computed(() => {
    const indice = this.indice();
    return indice && this.buscando() ? procurarFornecedores(indice.fornecedores, this.textos(), this.filtro()) : [];
  });
  protected readonly visiveis = computed(() => {
    const fornecedores = this.indice()?.fornecedores ?? [];
    return this.encontrados()
      .slice(0, this.mostrar())
      .map((i) => ({ ...fornecedores[i], titulo: nomeDoFornecedor(fornecedores[i]), outros: fornecedores[i].outros_nomes?.join('; ') }));
  });
  protected readonly restantes = computed(() => this.encontrados().length - this.visiveis().length);

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly cnpjComPontuacao = cnpjComPontuacao;

  constructor() {
    // Link ou Voltar trazem outra busca. O que a própria página escreve no endereço não passa pelo roteador.
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => {
      this.filtro.set(p.get('q') ?? '');
      this.mostrar.set(Math.max(LOTE, Number(p.get('mostrar')) || 0));
    });

    // Espelha a busca no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      const q = this.filtro().trim();
      const mostrar = this.mostrar();
      const consulta = new URLSearchParams({ ...(q ? { q } : {}), ...(mostrar > LOTE ? { mostrar: String(mostrar) } : {}) }).toString();
      const espera = setTimeout(() => this.location.replaceState('/fornecedores', consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.encontrados().length;
      const texto = !this.indice() || !this.buscando() ? '' : total === 1 ? '1 fornecedor encontrado.' : `${inteiro(total)} fornecedores encontrados.`;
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
