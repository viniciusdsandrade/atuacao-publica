import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, map, merge, of, startWith, switchMap } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { cnpjComPontuacao, gastosPorPessoa, nomeDoFornecedor, planilhaDoFornecedor, somaDosValores } from '../fornecedores';
import { Icone } from '../icone/icone';
import { Fornecedor as FornecedorPublicado, GastoComFornecedor } from '../modelo';
import { TODOS_OS_ANOS, chaveDeBusca, data, inteiro, moeda, moedaEmPartes, periodoDosAnos, valorLongo } from '../rotulos';

/** Quantas pessoas entram a cada "Mostrar mais". */
const LOTE = 100;
/** Com poucas pessoas, o filtro por nome só ocupa espaço. */
const PESSOAS_SEM_FILTRO = 10;

/** Cadastro oficial da empresa, com o CNPJ já preenchido. Conferido em 2026-12-22. */
const RECEITA_FEDERAL = 'https://solucoes.receita.fazenda.gov.br/Servicos/cnpjreva/cnpjreva_solicitacao.asp?cnpj=';

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; fornecedor: FornecedorPublicado | null };

/** Quem registrou despesa com uma empresa, por casa e por ano (ADR-0156). */
@Component({
  selector: 'app-fornecedor',
  imports: [RouterLink, Icone, BaixarCsv],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './fornecedor.html',
})
export class Fornecedor {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly raiz = toSignal(this.rota.paramMap.pipe(map((p) => p.get('raiz') ?? '')), { requireSync: true });

  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.dados.fornecedor(p.get('raiz') ?? '').pipe(
          map((fornecedor): Carga => ({ estado: 'pronto', fornecedor })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly fornecedor = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.fornecedor : null;
  });
  protected readonly carregando = computed(() => this.carga().estado === 'carregando' || (this.fornecedor() !== null && !this.pessoasProntas()));

  /** O arquivo do fornecedor só traz o id de cada pessoa. Sem o índice, a página mostra o id. */
  private readonly nomes = toSignal(
    this.dados.indice$.pipe(
      map((i) => new Map(i.politicos.map((p) => [p.id, p.nome]))),
      catchError(() => of(new Map<string, string>())),
    ),
  );
  protected readonly pessoasProntas = computed(() => this.nomes() !== undefined);
  private readonly casas = toSignal(
    this.dados.fontes$.pipe(
      map((fontes) => new Map(fontes.map((f) => [f.id, f.orgao]))),
      catchError(() => of(new Map<string, string>())),
    ),
    { initialValue: new Map<string, string>() },
  );

  protected readonly titulo = computed(() => {
    const f = this.fornecedor();
    return f ? nomeDoFornecedor(f) : 'Fornecedor';
  });
  /** A matriz, quando aparece, é a primeira. */
  protected readonly enderecoNaReceita = computed(() => RECEITA_FEDERAL + (this.fornecedor()?.cnpjs[0] ?? ''));

  protected readonly casa = signal('');
  protected readonly ano = signal('');
  protected readonly filtro = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  private readonly gastos = computed(() => this.fornecedor()?.gastos ?? []);
  protected readonly casasPresentes = computed(() =>
    [...new Set(this.gastos().map((g) => g.fonte_id))]
      .map((id) => ({ id, nome: this.casas().get(id) ?? id }))
      .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')),
  );
  /** Casa e ano que o fornecedor não tem não filtram nada. */
  protected readonly casaValida = computed(() => (this.casasPresentes().some((c) => c.id === this.casa()) ? this.casa() : ''));
  private readonly daCasa = computed(() => this.gastos().filter((g) => !this.casaValida() || g.fonte_id === this.casaValida()));
  protected readonly anos = computed(() => {
    const registros = new Map<number, number>();
    for (const g of this.daCasa()) {
      registros.set(g.ano, (registros.get(g.ano) ?? 0) + g.registros);
    }
    return [...registros].map(([ano, total]) => ({ ano, total })).sort((a, b) => b.ano - a.ano);
  });
  protected readonly anoValido = computed(() => this.anos().find((a) => String(a.ano) === this.ano())?.ano ?? null);
  protected readonly registrosDaCasa = computed(() => this.anos().reduce((soma, a) => soma + a.total, 0));

  private readonly doAno = computed(() => {
    const ano = this.anoValido();
    return ano === null ? this.daCasa() : this.daCasa().filter((g) => g.ano === ano);
  });
  private readonly pessoas = computed(() => gastosPorPessoa(this.doAno(), this.nomes() ?? new Map(), this.casas()));
  protected readonly comFiltro = computed(() => this.pessoas().length > PESSOAS_SEM_FILTRO || this.filtro() !== '');
  protected readonly filtradas = computed(() => {
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return termos.length === 0 ? this.pessoas() : this.pessoas().filter((l) => termos.every((t) => chaveDeBusca(l.nome).includes(t)));
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);

  /** Quem passou por duas casas tem duas linhas e conta uma vez. */
  protected readonly totalDePessoas = computed(() => new Set(this.filtradas().map((l) => l.politico_id)).size);
  protected readonly totalDeRegistros = computed(() => this.filtradas().reduce((soma, l) => soma + l.registros, 0));
  protected readonly soma = computed(() => somaDosValores(this.filtradas()));

  protected readonly fontes = computed(() =>
    this.casasPresentes().map((c) => ({
      ...c,
      capturadoEm: this.gastos().reduce((nova, g) => (g.fonte_id === c.id && g.capturado_em > nova ? g.capturado_em : nova), ''),
    })),
  );

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly TODOS_OS_ANOS = TODOS_OS_ANOS;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;
  protected readonly moedaEmPartes = moedaEmPartes;
  protected readonly valorLongo = valorLongo;
  protected readonly periodoDosAnos = periodoDosAnos;
  protected readonly cnpjComPontuacao = cnpjComPontuacao;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(`${this.titulo()} · Fornecedores · Atuação Pública`));

    // Link ou Voltar trazem outra escolha, e outro fornecedor não herda a deste. O que a própria página escreve no endereço
    // não passa pelo roteador.
    merge(this.rota.paramMap, this.rota.queryParamMap)
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
        const p = this.rota.snapshot.queryParamMap;
        this.casa.set(p.get('casa') ?? '');
        this.ano.set(p.get('ano') ?? '');
        this.filtro.set(p.get('q') ?? '');
        this.mostrar.set(LOTE);
      });

    // Espelha a escolha no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      if (!this.fornecedor()) {
        return;
      }
      const consulta = new URLSearchParams(this.consulta(this.anoValido())).toString();
      const espera = setTimeout(() => this.location.replaceState(`/fornecedor/${this.raiz()}`, consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.totalDePessoas();
      const texto = !this.filtro().trim() ? '' : total === 1 ? '1 pessoa encontrada.' : `${inteiro(total)} pessoas encontradas.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  /** Endereço da página com outro ano e a escolha atual. */
  protected consulta(ano: number | null): Record<string, string> {
    const casa = this.casaValida();
    const q = this.filtro().trim();
    return { ...(casa ? { casa } : {}), ...(ano ? { ano: String(ano) } : {}), ...(q ? { q } : {}) };
  }

  protected readonly planilha: MontarPlanilha = (endereco) => {
    const f = this.fornecedor()!;
    const mostradas = new Set(this.filtradas().map((l) => `${l.politico_id} ${l.fonte_id}`));
    const gastos = this.doAno().filter((g) => mostradas.has(`${g.politico_id} ${g.fonte_id}`));
    const arquivo = nomeDoArquivo('fornecedor', f.raiz, this.casaValida(), String(this.anoValido() ?? TODOS_OS_ANOS), this.filtro());
    const registros = (g: GastoComFornecedor) => endereco(`/politico/${g.politico_id}/despesas/${g.ano}?q=${f.raiz}`);
    return planilhaDoFornecedor(arquivo, f, gastos, this.nomes() ?? new Map(), this.casas(), registros);
  };

  protected alterar(campo: 'casa' | 'filtro', valor: string): void {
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
}
