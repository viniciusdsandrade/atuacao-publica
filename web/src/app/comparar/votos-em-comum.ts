import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, forkJoin, map, of, startWith, switchMap } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { FiltroDeObjeto } from '../filtro-de-objeto/filtro-de-objeto';
import { FiltroDeTema } from '../filtro-de-tema/filtro-de-tema';
import { Icone } from '../icone/icone';
import { ArquivoAnual, Perfil } from '../modelo';
import { TODOS_OS_ANOS, chaveDeBusca, contemTermo, data, inteiro } from '../rotulos';
import {
  VAZIO_NA_FONTE,
  VotacaoEmComum,
  chaveDaVotacao,
  marcaDaMateria,
  nomeDaVotacao,
  objetosDaLista,
  rotuloDoObjeto,
  siglasDaVotacao,
  temasDaLista,
  textoDaAutoria,
  textoDoObjeto,
  textoDosTemas,
  votacoesEmComum,
  votoPorExtenso,
} from '../votacoes';

/** Quantas votações entram a cada "Mostrar mais". */
const LOTE = 50;

const COMPARACOES = [
  { valor: '', rotulo: 'Todas' },
  { valor: 'igual', rotulo: 'Mesmo voto' },
  { valor: 'diferente', rotulo: 'Votos diferentes' },
];

type Carga = { estado: 'carregando' | 'erro' } | { estado: 'pronto'; votacoes: VotacaoEmComum[] };

interface Linha {
  v: VotacaoEmComum;
  titulo: string;
  /** Vazia quando já é o título. */
  descricao: string | null;
  objeto: string | null;
  ementa: string | null;
  temas: string | null;
  autoria: string | null;
  votos: { texto: string; extenso: string | null }[];
  chave: string;
}

function arquivosDeVotos(p: Perfil): ArquivoAnual[] {
  return p.blocos['votos']?.arquivos ?? [];
}

/** Votações em que duas pessoas têm registro, com o voto de cada uma (ADR-0149). */
@Component({
  selector: 'app-votos-em-comum',
  imports: [RouterLink, Icone, BaixarCsv, FiltroDeObjeto, FiltroDeTema],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './votos-em-comum.html',
})
export class VotosEmComum {
  readonly p1 = input.required<Perfil>();
  readonly p2 = input.required<Perfil>();

  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);

  /** O que o endereço pede. Ano ou comparação que não existe não filtra nada. */
  private readonly anoPedido = signal('');
  private readonly comparacaoPedida = signal('');
  protected readonly filtro = signal('');
  protected readonly tema = signal('');
  protected readonly objeto = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  /** Anos em que as duas pessoas têm votos, do mais novo para o mais antigo. */
  protected readonly anos = computed(() => {
    const daSegunda = new Set(arquivosDeVotos(this.p2()).map((a) => a.ano));
    return arquivosDeVotos(this.p1())
      .map((a) => a.ano)
      .filter((ano) => daSegunda.has(ano));
  });
  protected readonly ano = computed(() => {
    const anos = this.anos();
    const pedido = this.anoPedido();
    return (pedido === TODOS_OS_ANOS && anos.length > 1) || anos.some((a) => String(a) === pedido) ? pedido : String(anos[0] ?? '');
  });
  protected readonly comparacao = computed(() => COMPARACOES.find((c) => c.valor === this.comparacaoPedida())?.valor ?? '');

  private readonly pedido = computed(() => {
    const anos = this.anos().filter((a) => this.ano() === TODOS_OS_ANOS || String(a) === this.ano());
    const doAno = (p: Perfil) => arquivosDeVotos(p).filter((a) => anos.includes(a.ano));
    return { primeira: doAno(this.p1()), segunda: doAno(this.p2()) };
  });
  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  protected readonly carga = toSignal(
    combineLatest([toObservable(this.pedido), this.tentar$]).pipe(switchMap(([{ primeira, segunda }]) => this.carregar(primeira, segunda))),
    { initialValue: { estado: 'carregando' } as Carga },
  );

  private readonly linhas = computed((): Linha[] => {
    const c = this.carga();
    return c.estado !== 'pronto'
      ? []
      : c.votacoes.map((v) => {
          const dia = data(v.data);
          const marca = marcaDaMateria(v.casa, v);
          return {
            v,
            titulo: nomeDaVotacao(v.proposicao, v.descricao) ?? `Votação de ${dia}`,
            descricao: v.proposicao ? v.descricao : null,
            objeto: textoDoObjeto(v.objeto),
            ementa: v.ementa && `Ementa${marca}: ${v.ementa}`,
            temas: textoDosTemas(v.temas, marca),
            autoria: textoDaAutoria(v.autores, marca),
            votos: v.votos.map((voto) => ({ texto: voto ?? VAZIO_NA_FONTE, extenso: voto === null ? null : votoPorExtenso(v.casa, voto) })),
            chave: chaveDeBusca(
              [dia, v.data, v.proposicao, v.descricao, rotuloDoObjeto(v.objeto), v.ementa, ...(v.temas ?? []), ...(v.autores ?? []), ...siglasDaVotacao(v.casa, v)].join(' '),
            ),
          };
        });
  });
  protected readonly total = computed(() => this.linhas().length);
  /** Vazia quando nenhuma das votações tem tema: o seletor nem aparece. */
  protected readonly temas = computed(() => temasDaLista(this.linhas().map((l) => l.v.temas), this.tema()));
  protected readonly semTema = computed(() => this.linhas().filter((l) => !l.v.temas).length);
  /** Vazia quando nenhuma das votações diz o que foi votado (ADR-0182). */
  protected readonly objetos = computed(() => objetosDaLista(this.linhas().map((l) => l.v.objeto), this.objeto()));
  protected readonly semObjeto = computed(() => this.linhas().filter((l) => !l.v.objeto).length);
  protected readonly temAutores = computed(() => this.linhas().some((l) => l.autoria));
  protected readonly filtradas = computed(() => {
    const comparacao = this.comparacao();
    const tema = this.tema();
    const objeto = this.objeto();
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return this.linhas().filter(
      (l) =>
        (!comparacao || l.v.comparacao === comparacao) &&
        (!tema || l.v.temas?.includes(tema)) &&
        (!objeto || l.v.objeto === objeto) &&
        termos.every((t) => contemTermo(l.chave, t)),
    );
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);
  protected readonly filtrando = computed(() => this.filtro().trim() !== '' || this.comparacao() !== '' || this.tema() !== '' || this.objeto() !== '');

  protected readonly lote = LOTE;
  protected readonly COMPARACOES = COMPARACOES;
  protected readonly TODOS_OS_ANOS = TODOS_OS_ANOS;
  protected readonly esqueletos = [1, 2, 3, 4];
  protected readonly data = data;
  protected readonly inteiro = inteiro;

  constructor() {
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => {
      this.anoPedido.set(p.get('ano') ?? '');
      this.comparacaoPedida.set(p.get('votos') ?? '');
      this.tema.set(p.get('tema') ?? '');
      const objeto = p.get('objeto') ?? '';
      this.objeto.set(rotuloDoObjeto(objeto) ? objeto : '');
      this.filtro.set(p.get('q') ?? '');
    });

    // Espelha as escolhas no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      const escolhas = {
        ano: this.anoPedido() === this.ano() ? this.ano() : '',
        votos: this.comparacao(),
        objeto: this.objeto(),
        tema: this.tema(),
        q: this.filtro().trim(),
      };
      const espera = setTimeout(() => {
        const endereco = this.router.parseUrl(this.location.path());
        endereco.queryParams = Object.fromEntries(Object.entries({ ...endereco.queryParams, ...escolhas }).filter(([, valor]) => valor !== ''));
        this.location.replaceState(endereco.toString(), '', this.location.getState());
      }, 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.filtradas().length;
      const texto = !this.filtrando() ? '' : total === 1 ? '1 votação encontrada.' : `${inteiro(total)} votações encontradas.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  private carregar(primeira: ArquivoAnual[], segunda: ArquivoAnual[]): Observable<Carga> {
    if (primeira.length === 0) {
      return of<Carga>({ estado: 'pronto', votacoes: [] });
    }
    return forkJoin([this.dados.detalheDosAnos(primeira), this.dados.detalheDosAnos(segunda)]).pipe(
      switchMap(([a, b]) => this.comMaterias(votacoesEmComum(a.registros, b.registros))),
      map((votacoes): Carga => ({ estado: 'pronto', votacoes })),
      startWith<Carga>({ estado: 'carregando' }),
      catchError(() => of<Carga>({ estado: 'erro' })),
    );
  }

  private comMaterias(votacoes: VotacaoEmComum[]): Observable<VotacaoEmComum[]> {
    return this.dados.materias(votacoes).pipe(
      map((materias) =>
        votacoes.map((v) => {
          const materia = materias.get(chaveDaVotacao(v.casa, v.id));
          return { ...v, objeto: materia?.objeto, ementa: materia?.ementa ?? null, temas: materia?.temas, autores: materia?.autores };
        }),
      ),
    );
  }

  protected readonly planilha: MontarPlanilha = (endereco) => ({
    arquivo: nomeDoArquivo('votos', this.p1().id, this.p2().id, this.ano(), this.comparacao(), rotuloDoObjeto(this.objeto()) ?? '', this.tema(), this.filtro()),
    colunas: ['Data', 'Proposição', 'Descrição', 'O que foi votado', 'Ementa', 'Temas', 'Autores', this.p1().nome, this.p2().nome, 'Página da votação'],
    linhas: this.filtradas().map(({ v, votos }) => [
      v.data,
      v.proposicao,
      v.descricao,
      rotuloDoObjeto(v.objeto),
      v.ementa,
      v.temas,
      v.autores,
      ...votos.map((voto) => voto.texto),
      endereco(`/votacao/${v.casa}/${encodeURIComponent(v.id)}`),
    ]),
  });

  protected trocarAno(ano: string): void {
    this.anoPedido.set(ano);
    this.mostrar.set(LOTE);
  }

  protected trocarComparacao(valor: string): void {
    this.comparacaoPedida.set(valor);
    this.mostrar.set(LOTE);
  }

  protected trocarObjeto(objeto: string): void {
    this.objeto.set(objeto);
    this.mostrar.set(LOTE);
  }

  protected trocarTema(tema: string): void {
    this.tema.set(tema);
    this.mostrar.set(LOTE);
  }

  protected filtrar(texto: string): void {
    this.filtro.set(texto);
    this.mostrar.set(LOTE);
  }

  protected limparFiltros(): void {
    this.trocarComparacao('');
    this.trocarTema('');
    this.filtrar('');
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
