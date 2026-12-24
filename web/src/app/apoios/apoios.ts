import { Location, NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, map, merge, of, startWith, switchMap } from 'rxjs';

import { LinhaDeApoio, autorDoEmpenho, linhasDeApoio, paraContinuar, partesDosApoios, planilhaDosApoios, resumoDosApoios } from '../apoios';
import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { cnpjComPontuacao } from '../fornecedores';
import { Icone } from '../icone/icone';
import { EmendasDoLugar, FonteDoAno } from '../modelo';
import { TODOS_OS_ANOS, chaveDeBusca, data, inteiro, moeda, moedaEmPartes, nomeDoLugar, valorLongo } from '../rotulos';

/** Quantas linhas entram a cada "Mostrar mais". */
const LOTE = 100;
/** Com poucas linhas, o filtro só ocupa espaço. */
const LINHAS_SEM_FILTRO = 10;
/** Um empenho chega a ter mais de duzentos apoiadores. Os demais ficam num bloco que abre. */
const APOIADORES_A_VISTA = 4;

interface Conteudo {
  /** Na página de uma pessoa. */
  pessoa: { id: string; nome: string } | null;
  /** Na página de um município ou de um governo de estado. */
  lugar: EmendasDoLugar | null;
  linhas: LinhaDeApoio[];
  fontes: FonteDoAno[];
}

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; conteudo: Conteudo };

/**
 * Empenhos de emendas de comissão e de relator com o apoio informado pelo Congresso Nacional (ADR-0186): os que uma pessoa
 * apoiou, ou os que têm como destino um lugar.
 */
@Component({
  selector: 'app-apoios',
  imports: [NgTemplateOutlet, RouterLink, Icone, BaixarCsv],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './apoios.html',
})
export class Apoios {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly location = inject(Location);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.carregar(p.get('id'), p.get('lugar') ?? '').pipe(
          map((conteudo): Carga => ({ estado: 'pronto', conteudo })),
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
  protected readonly nome = computed(() => {
    const c = this.conteudo();
    return c?.pessoa?.nome ?? (c?.lugar ? nomeDoLugar(c.lugar) : '');
  });

  protected readonly ano = signal('');
  protected readonly filtro = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  private readonly linhas = computed(() => this.conteudo()?.linhas ?? []);
  protected readonly anos = computed(() => {
    const total = new Map<number, number>();
    this.linhas().forEach((l) => total.set(l.ano, (total.get(l.ano) ?? 0) + 1));
    return [...total].map(([ano, empenhos]) => ({ ano, empenhos }));
  });
  protected readonly anoValido = computed(() => this.anos().find((a) => String(a.ano) === this.ano())?.ano ?? null);
  private readonly doAno = computed(() => this.linhas().filter((l) => this.anoValido() === null || l.ano === this.anoValido()));
  protected readonly comFiltro = computed(() => this.doAno().length > LINHAS_SEM_FILTRO || this.filtro() !== '');
  protected readonly filtradas = computed(() => {
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return termos.length === 0 ? this.doAno() : this.doAno().filter((l) => termos.every((t) => this.textoDe(l).includes(t)));
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);
  protected readonly resumo = computed(() => resumoDosApoios(this.filtradas()));
  protected readonly partes = computed(() => partesDosApoios(this.filtradas()));
  protected readonly comContinuidade = computed(() => this.linhas().some(paraContinuar));
  protected readonly comRelator = computed(() => this.linhas().some((l) => l.tipo === 'RP9'));

  protected readonly lote = LOTE;
  protected readonly aVista = APOIADORES_A_VISTA;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly autorDoEmpenho = autorDoEmpenho;
  protected readonly paraContinuar = paraContinuar;
  protected readonly cnpjComPontuacao = cnpjComPontuacao;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;
  protected readonly moedaEmPartes = moedaEmPartes;
  protected readonly valorLongo = valorLongo;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(`Emendas de comissão e de relator${this.nome() ? ` · ${this.nome()}` : ''} · Atuação Pública`));

    // Link ou Voltar trazem outra escolha, e outra página não herda a desta.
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
      const c = this.conteudo();
      if (!c) {
        return;
      }
      const pagina = c.pessoa ? `/politico/${c.pessoa.id}/emendas-apoiadas` : `/emendas/${c.lugar!.id}/comissao-e-relator`;
      const consulta = new URLSearchParams(this.consulta(this.anoValido())).toString();
      const espera = setTimeout(() => this.location.replaceState(pagina, consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.filtradas().length;
      const texto = !this.conteudo() || !this.filtro().trim() ? '' : total === 1 ? '1 empenho encontrado.' : `${inteiro(total)} empenhos encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  protected consulta(ano: number | null): Record<string, string> {
    const q = this.filtro().trim();
    return { ...(ano ? { ano: String(ano) } : {}), ...(q ? { q } : {}) };
  }

  protected readonly planilha: MontarPlanilha = () => {
    const c = this.conteudo()!;
    const arquivo = nomeDoArquivo('emendas-de-comissao-e-relator', this.nome(), String(this.anoValido() ?? TODOS_OS_ANOS), this.filtro());
    return planilhaDosApoios(arquivo, this.filtradas(), c.fontes, c.pessoa?.nome ?? null, cnpjComPontuacao);
  };

  protected alterarFiltro(valor: string): void {
    this.filtro.set(valor);
    this.mostrar.set(LOTE);
  }

  protected mostrarMais(todos: boolean): void {
    this.mostrar.update((atual) => (todos ? this.filtradas().length : atual + LOTE));
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }

  private carregar(pessoa: string | null, lugar: string): Observable<Conteudo> {
    const nomes$ = this.dados.indice$.pipe(
      map((i) => new Map(i.politicos.map((p) => [p.id, p.nome]))),
      catchError(() => of(new Map<string, string>())),
    );
    if (pessoa !== null) {
      return combineLatest([this.dados.emendasApoiadas(pessoa), nomes$]).pipe(
        map(([doc, nomes]) => ({
          pessoa: { id: doc.politico_id, nome: nomes.get(doc.politico_id) ?? doc.politico_id },
          lugar: null,
          linhas: linhasDeApoio(doc.empenhos, nomes, doc.politico_id),
          fontes: doc.fontes,
        })),
      );
    }
    return combineLatest([this.dados.emendasDoLugar(lugar), nomes$]).pipe(
      map(([doc, nomes]) => ({ pessoa: null, lugar: doc, linhas: linhasDeApoio(doc.apoiadas ?? [], nomes, null), fontes: doc.fontes_dos_apoios ?? [] })),
    );
  }

  private textoDe(l: LinhaDeApoio): string {
    return chaveDeBusca(
      [l.recebedor_nome, l.recebedor_cnpj, cnpjComPontuacao(l.recebedor_cnpj ?? ''), l.empenho, l.codigo, autorDoEmpenho(l), l.orgao, l.acao, l.outros.map((a) => a.quem).join(' ')].join(' '),
    );
  }
}
