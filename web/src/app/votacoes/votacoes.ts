import { Location } from '@angular/common';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { ArquivoAnual, CabecalhoDeVotacao, CasaComVotacoes, IndiceDeVotacoes, ListaDeVotacoes } from '../modelo';
import { chaveDeBusca, data, inteiro, rotuloEsfera } from '../rotulos';
import { ContagemDeVoto, materiasCitadas, nomeDaVotacao, resumoDosVotos, rotuloDoOrgao } from '../votacoes';

/** Quantas votações entram a cada "Mostrar mais". */
const LOTE = 50;

/** Casa e ano que a página mostra. A lista chega depois. */
interface Escolha {
  indice: IndiceDeVotacoes;
  casa: CasaComVotacoes;
  ano: ArquivoAnual;
}

type Carga =
  | { estado: 'carregando' | 'erro'; escolha: Escolha | null }
  | { estado: 'pronto'; escolha: Escolha; lista: ListaDeVotacoes };

interface Linha {
  v: CabecalhoDeVotacao;
  titulo: string;
  /** Vazia quando já é o título. */
  descricao: string | null;
  orgao: string;
  contagem: ContagemDeVoto[];
  chave: string;
}

/** A casa e o ano vêm do endereço. Valor que não existe no índice cai na primeira casa e no ano mais novo dela. */
function escolher(indice: IndiceDeVotacoes, p: ParamMap): Escolha {
  const casa = indice.casas.find((c) => c.casa === p.get('casa')) ?? indice.casas[0];
  return { indice, casa, ano: casa.anos.find((a) => String(a.ano) === p.get('ano')) ?? casa.anos[0] };
}

/** Votações nominais de uma casa em um ano (ADR-0143). A escolha e a busca ficam no endereço. */
@Component({
  selector: 'app-votacoes',
  imports: [RouterLink, Icone],
  templateUrl: './votacoes.html',
})
export class Votacoes {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly carga = toSignal(
    this.tentar$.pipe(
      switchMap(() =>
        combineLatest([this.dados.votacoes$, this.rota.queryParamMap]).pipe(
          map(([indice, p]) => escolher(indice, p)),
          distinctUntilChanged((a, b) => a.casa === b.casa && a.ano === b.ano),
          switchMap((escolha) => this.carregar(escolha)),
          startWith<Carga>({ estado: 'carregando', escolha: null }),
          catchError(() => of<Carga>({ estado: 'erro', escolha: null })),
        ),
      ),
    ),
    { requireSync: true },
  );

  protected readonly escolha = computed(() => this.carga().escolha);
  protected readonly erro = computed(() => this.carga().estado === 'erro');
  protected readonly lista = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.lista : null;
  });

  protected readonly filtro = signal('');
  protected readonly orgao = signal('');
  protected readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  /** Casas por esfera, na ordem do índice. */
  protected readonly grupos = computed(() => {
    const grupos = new Map<string, CasaComVotacoes[]>();
    for (const c of this.escolha()?.indice.casas ?? []) {
      grupos.set(c.esfera, [...(grupos.get(c.esfera) ?? []), c]);
    }
    return [...grupos].map(([esfera, casas]) => ({ rotulo: rotuloEsfera(esfera), casas }));
  });

  private readonly linhas = computed((): Linha[] =>
    (this.lista()?.votacoes ?? []).map((v) => {
      const orgao = rotuloDoOrgao(v.orgao) ?? '';
      const dia = data(v.data);
      return {
        v,
        titulo: nomeDaVotacao(v.proposicao, v.descricao) ?? `Votação de ${dia}`,
        descricao: v.proposicao ? v.descricao : null,
        orgao,
        contagem: resumoDosVotos(v.por_voto),
        chave: chaveDeBusca([dia, v.data, v.proposicao, v.descricao, ...materiasCitadas(v.descricao), v.orgao, orgao].join(' ')),
      };
    }),
  );

  protected readonly orgaos = computed(() =>
    [...new Set(this.linhas().map((l) => l.orgao))].filter(Boolean).sort((a, b) => a.localeCompare(b, 'pt-BR')),
  );
  /** Órgão que não existe nesta casa e neste ano não filtra nada. */
  protected readonly orgaoValido = computed(() => (this.orgaos().includes(this.orgao()) ? this.orgao() : ''));

  /** Cada palavra do filtro precisa aparecer na proposição, na descrição, no órgão ou na data. */
  protected readonly filtradas = computed(() => {
    const orgao = this.orgaoValido();
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return this.linhas().filter((l) => (!orgao || l.orgao === orgao) && termos.every((t) => l.chave.includes(t)));
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);
  protected readonly filtrando = computed(() => this.filtro().trim() !== '' || this.orgaoValido() !== '');

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;

  constructor() {
    // Link ou Voltar trazem outra busca. O que a própria página escreve no endereço não passa pelo roteador.
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((p) => {
      this.filtro.set(p.get('q') ?? '');
      this.orgao.set(p.get('orgao') ?? '');
      this.mostrar.set(Math.max(LOTE, Number(p.get('mostrar')) || 0));
    });

    // Espelha a busca no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      const e = this.escolha();
      if (!e) {
        return;
      }
      const mostrar = this.mostrar();
      const parametros = { ...this.consulta(e.casa.casa, e.ano.ano), ...(mostrar > LOTE ? { mostrar: String(mostrar) } : {}) };
      const consulta = new URLSearchParams(parametros).toString();
      const espera = setTimeout(() => this.location.replaceState('/votacoes', consulta, this.location.getState()), 200);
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

  private carregar(escolha: Escolha): Observable<Carga> {
    return this.dados.votacoesDoAno(escolha.casa.casa, escolha.ano.ano).pipe(
      map((lista): Carga => ({ estado: 'pronto', escolha, lista })),
      startWith<Carga>({ estado: 'carregando', escolha }),
      catchError(() => of<Carga>({ estado: 'erro', escolha })),
    );
  }

  /** Endereço de uma casa e um ano com a busca atual: trocar de ano mantém o filtro e o órgão. */
  protected consulta(casa: string, ano: number, orgao = this.orgaoValido()): Record<string, string> {
    const q = this.filtro().trim();
    return { casa, ano: String(ano), ...(orgao ? { orgao } : {}), ...(q ? { q } : {}) };
  }

  /** O órgão é de cada casa e sai na troca. O ano fica, quando a outra casa o tem. */
  protected trocarCasa(casa: string, ano: number): void {
    void this.router.navigate(['/votacoes'], { queryParams: this.consulta(casa, ano, '') });
  }

  protected alterar(campo: 'filtro' | 'orgao', valor: string): void {
    this[campo].set(valor);
    this.mostrar.set(LOTE);
  }

  protected limparFiltros(): void {
    this.alterar('filtro', '');
    this.alterar('orgao', '');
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
