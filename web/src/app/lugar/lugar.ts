import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, map, merge, of, startWith, switchMap } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { autorDaEmenda, linhasDoLugar, mes, nomeDaEmenda, planilhaDoLugar, soma, tipoDaEmenda } from '../emendas';
import { cnpjComPontuacao } from '../fornecedores';
import { Icone } from '../icone/icone';
import { EmendasDoLugar, PagamentoDeEmenda } from '../modelo';
import { NOMES_DAS_UFS, TODOS_OS_ANOS, chaveDeBusca, data, inteiro, moeda, moedaEmPartes, nomeDoLugar, valorLongo } from '../rotulos';

/** Quantas linhas entram a cada "Mostrar mais". */
const LOTE = 100;
/** Com poucas linhas, o filtro só ocupa espaço. */
const LINHAS_SEM_FILTRO = 10;
/** Último orçamento em que a maior parte do dinheiro da saúde saiu em nome do Banco do Brasil. */
const ULTIMO_ANO_PARCIAL = 2024;

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; lugar: EmendasDoLugar };

/**
 * Emendas individuais que chegaram a um município ou a um governo de estado: quem propôs e quem recebeu (ADR-0159). A mesma
 * tela lista as de bancada estadual, à parte (ADR-0187).
 */
@Component({
  selector: 'app-lugar',
  imports: [RouterLink, Icone, BaixarCsv],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './lugar.html',
})
export class Lugar {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly bancada = toSignal(this.rota.data.pipe(map((d) => d['bancada'] === true)), { requireSync: true });

  protected readonly id = toSignal(this.rota.paramMap.pipe(map((p) => p.get('lugar') ?? '')), { requireSync: true });

  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.dados.emendasDoLugar(p.get('lugar') ?? '').pipe(
          map((lugar): Carga => ({ estado: 'pronto', lugar })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly lugar = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.lugar : null;
  });

  /** O arquivo só traz o id de quem tem perfil. Sem o índice, a página mostra o id. */
  private readonly nomes = toSignal(
    this.dados.indice$.pipe(
      map((i) => new Map(i.politicos.map((p) => [p.id, p.nome]))),
      catchError(() => of(new Map<string, string>())),
    ),
  );
  protected readonly carregando = computed(() => this.carga().estado === 'carregando' || (this.lugar() !== null && this.nomes() === undefined));

  protected readonly titulo = computed(() => {
    const l = this.lugar();
    return l ? nomeDoLugar(l) : 'Emendas';
  });

  protected readonly quem = signal('');
  protected readonly ano = signal('');
  protected readonly filtro = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  private readonly linhas = computed(() => linhasDoLugar((this.bancada() ? this.lugar()?.bancada : this.lugar()?.pagamentos) ?? [], this.nomes() ?? new Map()));
  protected readonly semLinhas = computed(() => this.linhas().length === 0);
  protected readonly emendasDeBancada = computed(() => new Set((this.lugar()?.bancada ?? []).map((p) => p.codigo)).size);
  /** O endereço desta lista. */
  protected readonly caminho = computed(() => ['/emendas', this.id(), ...(this.bancada() ? ['bancada'] : [])]);
  /** A escolha só aparece quando há os dois. */
  protected readonly comEntidades = computed(() => this.linhas().some((l) => l.entidade) && this.linhas().some((l) => !l.entidade));
  protected readonly quemValido = computed(() => (this.comEntidades() && ['governo', 'entidades'].includes(this.quem()) ? this.quem() : ''));
  private readonly deQuem = computed(() => this.linhas().filter((l) => !this.quemValido() || l.entidade === (this.quemValido() === 'entidades')));

  protected readonly anos = computed(() => {
    const emendas = new Map<number, Set<string>>();
    for (const l of this.deQuem()) {
      emendas.set(l.ano, (emendas.get(l.ano) ?? new Set()).add(l.codigo));
    }
    return [...emendas].map(([ano, codigos]) => ({ ano, total: codigos.size })).sort((a, b) => b.ano - a.ano);
  });
  protected readonly anoValido = computed(() => this.anos().find((a) => String(a.ano) === this.ano())?.ano ?? null);
  protected readonly emendasDeTodosOsAnos = computed(() => this.anos().reduce((total, a) => total + a.total, 0));

  private readonly doAno = computed(() => {
    const ano = this.anoValido();
    return ano === null ? this.deQuem() : this.deQuem().filter((l) => l.ano === ano);
  });
  protected readonly comFiltro = computed(() => this.doAno().length > LINHAS_SEM_FILTRO || this.filtro() !== '');
  protected readonly filtradas = computed(() => {
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return termos.length === 0 ? this.doAno() : this.doAno().filter((l) => termos.every((t) => this.textoDe(l).includes(t)));
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);

  /** Quem foi deputado e senador tem dois códigos na fonte e conta uma vez. */
  protected readonly totalDeAutores = computed(() => new Set(this.filtradas().map((l) => l.politico_id ?? autorDaEmenda(l.codigo))).size);
  protected readonly totalDeEmendas = computed(() => new Set(this.filtradas().map((l) => l.codigo)).size);
  protected readonly soma = computed(() => soma(this.filtradas().map((l) => l.valor)));
  protected readonly somaParcial = computed(() => this.filtradas().some((l) => l.ano <= ULTIMO_ANO_PARCIAL));

  protected readonly lote = LOTE;
  protected readonly NOMES_DAS_UFS = NOMES_DAS_UFS;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly mes = mes;
  protected readonly moeda = moeda;
  protected readonly moedaEmPartes = moedaEmPartes;
  protected readonly valorLongo = valorLongo;
  protected readonly nomeDaEmenda = nomeDaEmenda;
  protected readonly cnpjComPontuacao = cnpjComPontuacao;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(`${this.titulo()} · ${this.bancada() ? 'Emendas de bancada' : 'Emendas por município'} · Atuação Pública`));

    // Link ou Voltar trazem outra escolha, e outro lugar não herda a deste. O que a própria página escreve no endereço
    // não passa pelo roteador.
    merge(this.rota.paramMap, this.rota.queryParamMap)
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
        const p = this.rota.snapshot.queryParamMap;
        this.quem.set(p.get('quem') ?? '');
        this.ano.set(p.get('ano') ?? '');
        this.filtro.set(p.get('q') ?? '');
        this.mostrar.set(LOTE);
      });

    // Espelha a escolha no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      if (!this.lugar()) {
        return;
      }
      const consulta = new URLSearchParams(this.consulta(this.anoValido())).toString();
      const espera = setTimeout(() => this.location.replaceState(this.caminho().join('/'), consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para. O filtro pode vir no endereço, antes de a lista chegar.
    effect((limpar) => {
      const total = this.filtradas().length;
      const texto = !this.lugar() || !this.filtro().trim() ? '' : total === 1 ? '1 pagamento encontrado.' : `${inteiro(total)} pagamentos encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  /** Tipo e função da emenda, numa linha só. */
  protected resumo(p: PagamentoDeEmenda): string {
    return [p.funcao, tipoDaEmenda(p.tipo)].filter(Boolean).join(' · ');
  }

  /** Endereço da página com outro ano e a escolha atual. */
  protected consulta(ano: number | null): Record<string, string> {
    const quem = this.quemValido();
    const q = this.filtro().trim();
    return { ...(quem ? { quem } : {}), ...(ano ? { ano: String(ano) } : {}), ...(q ? { q } : {}) };
  }

  protected readonly planilha: MontarPlanilha = (endereco) => {
    const lugar = this.lugar()!;
    const arquivo = nomeDoArquivo(this.bancada() ? 'emendas-de-bancada' : 'emendas', lugar.id, this.quemValido(), String(this.anoValido() ?? TODOS_OS_ANOS), this.filtro());
    return planilhaDoLugar(arquivo, this.titulo(), lugar, this.filtradas(), cnpjComPontuacao, (l) => endereco(`/emenda/${l.codigo}`));
  };

  protected alterar(campo: 'quem' | 'filtro', valor: string): void {
    this[campo].set(valor);
    this.mostrar.set(LOTE);
  }

  protected mostrarMais(todas: boolean): void {
    this.mostrar.update((atual) => (todas ? this.filtradas().length : atual + LOTE));
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement | HTMLSelectElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }

  private textoDe(l: PagamentoDeEmenda & { nome: string }): string {
    return chaveDeBusca([l.nome, l.codigo, l.recebedor_nome, l.recebedor_cnpj, cnpjComPontuacao(l.recebedor_cnpj), this.resumo(l)].join(' '));
  }
}
