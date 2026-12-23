import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { CargoHoje, cargoHoje, disputasPorEstado, partidosPorCargo, porCargoEstadoENome } from '../eleitos';
import { Icone } from '../icone/icone';
import { tituloDosEleitos } from '../metadados';
import { Eleito, ListaDeEleitos } from '../modelo';
import {
  NOMES_DAS_UFS,
  ORDEM_CARGOS,
  chaveDeBusca,
  data,
  inteiro,
  nomeDoEnte,
  nomeDoPartido,
  partidoComNome,
  rotuloCargo,
} from '../rotulos';

/** Quantos eleitos entram a cada "Mostrar mais". */
const LOTE = 50;

const CAMPOS = ['cargo', 'uf', 'partido', 'hoje'] as const;
type Campo = (typeof CAMPOS)[number];
type Filtros = Record<Campo | 'q', string>;
const SEM_FILTRO: Filtros = { q: '', cargo: '', uf: '', partido: '', hoje: '' };

const ROTULOS: Record<Campo, string> = { cargo: 'Eleito(a) para', uf: 'Estado', partido: 'Partido', hoje: 'Cargo hoje' };
const CARGO_HOJE: Record<CargoHoje, string> = { mesmo: 'O mesmo cargo', outro: 'Outro cargo', nenhum: 'Nenhum no site' };

type Carga = { estado: 'carregando' } | { estado: 'erro'; naoExiste: boolean } | { estado: 'pronto'; lista: ListaDeEleitos };

interface Linha {
  e: Eleito;
  /** Valor da pessoa em cada filtro. */
  valores: Record<Campo, string>;
  hoje: string | null;
  chave: string;
}

/** Cargo em exercício com o lugar: "Senador(a), SP" ou "Vereador(a), São Paulo (SP)". */
function textoDeHoje(hoje: Eleito['hoje']): string | null {
  if (!hoje) {
    return null;
  }
  const municipio = /^\d{7}$/.test(hoje.ente) ? nomeDoEnte(hoje.ente) : null;
  const local = municipio ? `${municipio} (${hoje.uf})` : hoje.uf;
  return local ? `${rotuloCargo(hoje.cargo)}, ${local}` : rotuloCargo(hoje.cargo);
}

/** Eleitos de uma eleição geral (ADR-0145). Os filtros ficam no endereço. */
@Component({
  selector: 'app-eleitos',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './eleitos.html',
})
export class Eleitos {
  private readonly dados = inject(Dados);
  private readonly location = inject(Location);
  private readonly tituloDaAba = inject(Title);
  private readonly rota = inject(ActivatedRoute);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  private readonly eleicao$ = this.rota.paramMap.pipe(
    map((p) => p.get('eleicao') ?? ''),
    distinctUntilChanged(),
  );
  protected readonly eleicao = toSignal(this.eleicao$, { requireSync: true });

  private readonly carga = toSignal(
    combineLatest([this.eleicao$, this.tentar$]).pipe(
      switchMap(([eleicao]) =>
        this.dados.eleitos(eleicao).pipe(
          map((lista): Carga => ({ estado: 'pronto', lista })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError((e: unknown) => of<Carga>({ estado: 'erro', naoExiste: e instanceof HttpErrorResponse && e.status === 404 })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly lista = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.lista : null;
  });
  protected readonly erro = computed(() => {
    const c = this.carga();
    return c.estado === 'erro' ? c : null;
  });

  private readonly escolhidos = signal<Filtros>(SEM_FILTRO);
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  private readonly linhas = computed((): Linha[] =>
    porCargoEstadoENome(this.lista()?.eleitos ?? [], ORDEM_CARGOS).map((e) => {
      const uf = e.uf ?? '';
      return {
        e,
        valores: { cargo: e.cargo, uf, partido: e.partido, hoje: cargoHoje(e) },
        hoje: textoDeHoje(e.hoje),
        chave: chaveDeBusca([e.nome, uf, NOMES_DAS_UFS[uf], e.partido, nomeDoPartido(e.partido), rotuloCargo(e.cargo)].join(' ')),
      };
    }),
  );

  /** Valores de cada filtro que existem na lista, na ordem em que aparecem na tela. */
  private readonly valores = computed((): Record<Campo, string[]> => {
    const existentes = (campo: Campo) => [...new Set(this.linhas().map((l) => l.valores[campo]))].filter(Boolean);
    return {
      cargo: existentes('cargo'),
      uf: existentes('uf').sort((a, b) => this.nomeDoValor('uf', a).localeCompare(this.nomeDoValor('uf', b), 'pt-BR')),
      partido: existentes('partido').sort((a, b) => a.localeCompare(b, 'pt-BR')),
      hoje: Object.keys(CARGO_HOJE),
    };
  });

  /** O endereço pode trazer um valor que a lista não tem: ele não filtra nada. */
  protected readonly filtros = computed((): Filtros => {
    const f = { ...this.escolhidos() };
    for (const campo of CAMPOS) {
      if (!this.valores()[campo].includes(f[campo])) {
        f[campo] = '';
      }
    }
    return f;
  });

  /** Cada filtro só oferece o que traz alguém com os outros filtros ligados. */
  protected readonly campos = computed(() =>
    CAMPOS.map((campo) => {
      const comGente = new Set(this.filtrar(campo).map((l) => l.valores[campo])).add(this.filtros()[campo]);
      return {
        campo,
        rotulo: ROTULOS[campo],
        opcoes: this.valores()[campo].filter((v) => comGente.has(v)).map((valor) => ({ valor, rotulo: this.nomeDoValor(campo, valor) })),
      };
    }),
  );

  protected readonly filtrados = computed(() => this.filtrar());
  protected readonly visiveis = computed(() => this.filtrados().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtrados().length - this.visiveis().length);
  protected readonly filtrando = computed(() => Object.values(this.filtros()).some((v) => v.trim() !== ''));
  protected readonly partidos = computed(() =>
    partidosPorCargo(
      this.filtrados().map((l) => l.e),
      ORDEM_CARGOS,
    ),
  );
  protected readonly semResultado = computed(() =>
    disputasPorEstado(
      this.lista()?.sem_resultado ?? [],
      (uf) => NOMES_DAS_UFS[uf] ?? uf,
      (cargo) => rotuloCargo(cargo).toLowerCase(),
    ),
  );

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly nenhumNoSite = CARGO_HOJE.nenhum;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly nomeDoPartido = nomeDoPartido;
  protected readonly rotuloCargo = rotuloCargo;

  constructor() {
    effect(() => this.tituloDaAba.setTitle(tituloDosEleitos(this.eleicao())));

    // Link ou Voltar trazem outros filtros. O que a própria página escreve no endereço não passa pelo roteador.
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => {
      const lido = (campo: Campo | 'q') => p.get(campo) ?? '';
      this.escolhidos.set({ q: lido('q'), cargo: lido('cargo'), uf: lido('uf'), partido: lido('partido'), hoje: lido('hoje') });
      this.mostrar.set(Math.max(LOTE, Number(p.get('mostrar')) || 0));
    });

    // Espelha os filtros no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      if (!this.lista()) {
        return;
      }
      const mostrar = this.mostrar();
      const parametros = Object.entries({ ...this.filtros(), mostrar: mostrar > LOTE ? String(mostrar) : '' })
        .map(([campo, valor]) => [campo, valor.trim()])
        .filter(([, valor]) => valor);
      const endereco = `/eleitos/${this.eleicao()}`;
      const consulta = new URLSearchParams(parametros).toString();
      const espera = setTimeout(() => this.location.replaceState(endereco, consulta, this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.filtrados().length;
      const texto = !this.filtrando() ? '' : total === 1 ? '1 pessoa encontrada.' : `${inteiro(total)} pessoas encontradas.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  /** Cada palavra do filtro precisa aparecer no nome, no estado, no partido ou no cargo da eleição. */
  private filtrar(ignorado?: Campo): Linha[] {
    const f = this.filtros();
    const termos = chaveDeBusca(f.q).split(/\s+/).filter(Boolean);
    return this.linhas().filter(
      (l) =>
        CAMPOS.every((campo) => campo === ignorado || !f[campo] || l.valores[campo] === f[campo]) && termos.every((t) => l.chave.includes(t)),
    );
  }

  private nomeDoValor(campo: Campo, valor: string): string {
    switch (campo) {
      case 'cargo':
        return rotuloCargo(valor);
      case 'uf':
        return NOMES_DAS_UFS[valor] ?? valor;
      case 'partido':
        return partidoComNome(valor) ?? valor;
      case 'hoje':
        return CARGO_HOJE[valor as CargoHoje];
    }
  }

  protected enderecoDoArquivo(formato: 'json' | 'csv'): string {
    return this.dados.enderecoDosEleitos(this.eleicao(), formato);
  }

  protected alterar(campo: Campo | 'q', valor: string): void {
    this.escolhidos.set({ ...this.filtros(), [campo]: valor });
    this.mostrar.set(LOTE);
  }

  protected limparFiltros(): void {
    this.escolhidos.set(SEM_FILTRO);
    this.mostrar.set(LOTE);
  }

  protected mostrarMais(todos: boolean): void {
    this.mostrar.update((atual) => (todos ? this.filtrados().length : atual + LOTE));
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement | HTMLSelectElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
