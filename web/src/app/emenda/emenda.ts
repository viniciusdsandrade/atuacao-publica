import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap, throwError } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { autorDaEmenda, mes, nomeDaEmenda, planilhaDaEmenda, recebedoresEmOrdem, soma, tipoDaEmenda } from '../emendas';
import { cnpjComPontuacao } from '../fornecedores';
import { Icone } from '../icone/icone';
import { EmendaIndividual, EmendasDoAutor, ParteDaEmenda, RecebedorDeEmenda } from '../modelo';
import { chaveDeBusca, data, inteiro, moeda, moedaEmPartes, valorLongo } from '../rotulos';

/** Quantas linhas entram a cada "Mostrar mais". */
const LOTE = 100;
/** Com poucas linhas, o filtro só ocupa espaço. */
const LINHAS_SEM_FILTRO = 10;

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; autor: EmendasDoAutor; emenda: EmendaIndividual };

/** Uma emenda individual: os valores e quem recebeu o dinheiro (ADR-0159). */
@Component({
  selector: 'app-emenda',
  imports: [RouterLink, Icone, BaixarCsv],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './emenda.html',
})
export class Emenda {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.carregar(p.get('codigo') ?? '').pipe(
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

  /** Nome do perfil, igual ao do resto do site. Sem o índice, fica o nome da fonte. */
  private readonly nomes = toSignal(
    this.dados.indice$.pipe(
      map((i) => new Map(i.politicos.map((p) => [p.id, p.nome]))),
      catchError(() => of(new Map<string, string>())),
    ),
    { initialValue: new Map<string, string>() },
  );
  protected readonly autoria = computed(() => {
    const autor = this.pronta()?.autor;
    return autor ? (this.nomes().get(autor.politico_id ?? '') ?? autor.nome) : '';
  });
  protected readonly titulo = computed(() => {
    const emenda = this.pronta()?.emenda;
    return emenda ? `Emenda ${nomeDaEmenda(emenda.codigo).toLowerCase()}` : 'Emenda';
  });

  protected readonly valores = computed(() => {
    const partes = this.pronta()?.emenda.partes ?? [];
    const total = (campo: 'valor_empenhado' | 'valor_pago' | 'restos_pagos') => soma(partes.map((p) => p[campo] ?? 0));
    return [
      { nome: 'Empenhado', valor: total('valor_empenhado') },
      { nome: 'Pago', valor: total('valor_pago') },
      { nome: 'Restos a pagar pagos', valor: total('restos_pagos') },
    ];
  });

  protected readonly filtro = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  protected readonly recebedores = computed(() => recebedoresEmOrdem(this.pronta()?.emenda.recebedores ?? []));
  protected readonly recebido = computed(() => {
    const e = this.pronta()?.emenda;
    return soma([...this.recebedores().map((r) => r.valor), e?.pessoas?.valor ?? 0, e?.sem_cnpj ?? 0]);
  });
  /** São dois arquivos da fonte. Em algumas emendas, um não fecha com o outro. */
  protected readonly pago = computed(() => soma(this.valores().slice(1).map((v) => v.valor)));
  protected readonly filtrados = computed(() => {
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return termos.length === 0 ? this.recebedores() : this.recebedores().filter((r) => termos.every((t) => textoDe(r).includes(t)));
  });
  protected readonly comFiltro = computed(() => this.recebedores().length > LINHAS_SEM_FILTRO);
  protected readonly visiveis = computed(() => this.filtrados().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtrados().length - this.visiveis().length);

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly mes = mes;
  protected readonly moeda = moeda;
  protected readonly moedaEmPartes = moedaEmPartes;
  protected readonly valorLongo = valorLongo;
  protected readonly cnpjComPontuacao = cnpjComPontuacao;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(`${[this.titulo(), this.autoria()].filter(Boolean).join(', de ')} · Atuação Pública`));

    // Outra emenda não herda o filtro desta.
    this.rota.paramMap.pipe(takeUntilDestroyed()).subscribe(() => this.alterar(''));

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.filtrados().length;
      const texto = !this.filtro().trim() ? '' : total === 1 ? '1 linha encontrada.' : `${inteiro(total)} linhas encontradas.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  private carregar(codigo: string) {
    const autor = autorDaEmenda(codigo);
    if (!autor) {
      return throwError(() => new Error('código de emenda inválido'));
    }
    return this.dados.emendasDoAutor(autor).pipe(
      map((doAutor): Carga => {
        const emenda = doAutor.emendas.find((e) => e.codigo === codigo);
        return emenda ? { estado: 'pronto', autor: doAutor, emenda } : { estado: 'erro' };
      }),
    );
  }

  /** Campos da emenda que a fonte preenche. */
  protected campos(parte: ParteDaEmenda): { nome: string; valor: string }[] {
    return [
      { nome: 'Tipo', valor: tipoDaEmenda(parte.tipo) },
      { nome: 'Localidade do gasto', valor: parte.localidade },
      { nome: 'Função', valor: parte.funcao },
      { nome: 'Subfunção', valor: parte.subfuncao },
      { nome: 'Programa', valor: parte.programa },
      { nome: 'Ação', valor: parte.acao },
    ].filter((c): c is { nome: string; valor: string } => c.valor !== null);
  }

  protected readonly planilha: MontarPlanilha = () => {
    const { autor, emenda } = this.pronta()!;
    const arquivo = nomeDoArquivo('emenda', emenda.codigo, this.filtro());
    return planilhaDaEmenda(arquivo, { codigo: emenda.codigo, autoria: this.autoria() }, autor, this.filtrados(), cnpjComPontuacao);
  };

  protected alterar(filtro: string): void {
    this.filtro.set(filtro);
    this.mostrar.set(LOTE);
  }

  protected mostrarMais(todas: boolean): void {
    this.mostrar.update((atual) => (todas ? this.filtrados().length : atual + LOTE));
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}

function textoDe(r: RecebedorDeEmenda): string {
  return chaveDeBusca([r.nome, r.cnpj, r.cnpj && cnpjComPontuacao(r.cnpj), r.municipio, r.uf, r.natureza].filter(Boolean).join(' '));
}
