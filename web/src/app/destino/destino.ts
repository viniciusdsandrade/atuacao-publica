import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, forkJoin, map, merge, of, startWith, switchMap, throwError } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { destinoDasEmendas, planilhaDaPessoa, soma } from '../emendas';
import { Icone } from '../icone/icone';
import { MemoriaLista } from '../lista/memoria-lista';
import { EmendasDoAutor, Perfil } from '../modelo';
import { TODOS_OS_ANOS, chaveDeBusca, data, inteiro, moeda, moedaEmPartes, nomeDoLugar, periodoDosAnos, valorLongo } from '../rotulos';

/** Quantos lugares entram a cada "Mostrar mais". */
const LOTE = 100;
/** Com poucos lugares, o filtro só ocupa espaço. */
const LUGARES_SEM_FILTRO = 10;

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; perfil: Perfil; autores: EmendasDoAutor[] };

/** Municípios e governos de estado que receberam dinheiro das emendas de uma pessoa (ADR-0159). */
@Component({
  selector: 'app-destino',
  imports: [RouterLink, Icone, BaixarCsv],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './destino.html',
})
export class Destino {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);
  private readonly tituloDaAba = inject(Title);
  protected readonly consultaDaLista = inject(MemoriaLista).consulta;

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly id = toSignal(this.rota.paramMap.pipe(map((p) => p.get('id') ?? '')), { requireSync: true });

  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.carregar(p.get('id') ?? '').pipe(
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
  protected readonly erro = computed(() => this.carga().estado === 'erro');
  protected readonly nome = computed(() => this.pronta()?.perfil.nome ?? '');
  /** Os arquivos dos dois códigos saem da mesma captura. */
  protected readonly fonte = computed(() => this.pronta()?.autores[0] ?? null);

  protected readonly ano = signal('');
  protected readonly filtro = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  private readonly emendas = computed(() => (this.pronta()?.autores ?? []).flatMap((a) => a.emendas));
  /** Só os orçamentos com algum pagamento. */
  protected readonly anos = computed(() => {
    const total = new Map<number, number>();
    for (const e of this.emendas()) {
      if (e.recebedores.length || e.pessoas || e.sem_cnpj) {
        total.set(e.ano, (total.get(e.ano) ?? 0) + 1);
      }
    }
    return [...total].map(([ano, quantas]) => ({ ano, total: quantas })).sort((a, b) => b.ano - a.ano);
  });
  protected readonly anoValido = computed(() => this.anos().find((a) => String(a.ano) === this.ano())?.ano ?? null);
  protected readonly emendasDeTodosOsAnos = computed(() => this.anos().reduce((quantas, a) => quantas + a.total, 0));
  protected readonly destino = computed(() => {
    const ano = this.anoValido();
    return destinoDasEmendas(ano === null ? this.emendas() : this.emendas().filter((e) => e.ano === ano), nomeDoLugar);
  });
  protected readonly comLugar = computed(() => soma(this.destino().lugares.map((l) => l.valor)));
  /** O que não diz para onde o dinheiro foi. Linha com zero não aparece. */
  protected readonly semLugar = computed(() => {
    const d = this.destino();
    return [
      { nome: 'Em nome do Banco do Brasil, sem o destino na fonte', valor: d.peloBanco },
      { nome: 'A empresas, cooperativas, órgãos federais e organizações internacionais', valor: d.outros },
      { nome: 'A pessoas e empresários individuais', valor: d.pessoas },
      { nome: 'A quem a fonte não identifica por CNPJ', valor: d.semCnpj },
    ].filter((l) => l.valor !== 0);
  });

  protected readonly comFiltro = computed(() => this.destino().lugares.length > LUGARES_SEM_FILTRO || this.filtro() !== '');
  protected readonly filtrados = computed(() => {
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return this.destino().lugares.filter((l) => termos.every((t) => chaveDeBusca(nomeDoLugar(l)).includes(t)));
  });
  protected readonly visiveis = computed(() => this.filtrados().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtrados().length - this.visiveis().length);

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;
  protected readonly moedaEmPartes = moedaEmPartes;
  protected readonly valorLongo = valorLongo;
  protected readonly nomeDoLugar = nomeDoLugar;
  protected readonly periodoDosAnos = periodoDosAnos;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(`${['Emendas por lugar', this.nome()].filter(Boolean).join(' · ')} · Atuação Pública`));

    // Link ou Voltar trazem outra escolha, e outra pessoa não herda a desta. O que a própria página escreve no endereço
    // não passa pelo roteador.
    merge(this.rota.paramMap, this.rota.queryParamMap)
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
        const p = this.rota.snapshot.queryParamMap;
        this.ano.set(p.get('ano') ?? '');
        this.filtro.set(p.get('q') ?? '');
        this.mostrar.set(LOTE);
      });

    // Espelha a escolha no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      if (!this.pronta()) {
        return;
      }
      const consulta = new URLSearchParams(this.consulta(this.anoValido())).toString();
      const endereco = `/politico/${this.id()}/emendas-por-lugar`;
      const espera = setTimeout(() => this.location.replaceState(endereco, consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para. O filtro pode vir no endereço, antes de a lista chegar.
    effect((limpar) => {
      const total = this.filtrados().length;
      const texto = !this.pronta() || !this.filtro().trim() ? '' : total === 1 ? '1 lugar encontrado.' : `${inteiro(total)} lugares encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  private carregar(id: string) {
    return this.dados.perfil(id).pipe(
      switchMap((perfil) => {
        const codigos = perfil.blocos['emendas']?.codigos_de_autor ?? [];
        return codigos.length === 0
          ? throwError(() => new Error('perfil sem emenda individual'))
          : forkJoin(codigos.map((c) => this.dados.emendasDoAutor(c))).pipe(map((autores): Carga => ({ estado: 'pronto', perfil, autores })));
      }),
    );
  }

  /** Endereço da página com outro ano e a escolha atual. */
  protected consulta(ano: number | null): Record<string, string> {
    const q = this.filtro().trim();
    return { ...(ano ? { ano: String(ano) } : {}), ...(q ? { q } : {}) };
  }

  /** Na página do lugar, só as emendas desta pessoa. */
  protected noLugar(): Record<string, string> {
    const ano = this.anoValido();
    return { ...(ano ? { ano: String(ano) } : {}), q: this.nome() };
  }

  protected readonly planilha: MontarPlanilha = (endereco) => {
    const { perfil } = this.pronta()!;
    const arquivo = nomeDoArquivo('emendas-por-lugar', perfil.id, String(this.anoValido() ?? TODOS_OS_ANOS), this.filtro());
    return planilhaDaPessoa(arquivo, perfil, this.fonte()!, this.filtrados(), nomeDoLugar, (l) => endereco(`/emendas/${l.id}`));
  };

  protected alterar(filtro: string): void {
    this.filtro.set(filtro);
    this.mostrar.set(LOTE);
  }

  protected mostrarMais(todos: boolean): void {
    this.mostrar.update((atual) => (todos ? this.filtrados().length : atual + LOTE));
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
