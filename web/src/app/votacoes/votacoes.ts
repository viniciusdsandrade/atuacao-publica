import { Location } from '@angular/common';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { CasaComVotacoes, IndiceDeVotacoes, VotacaoNaLista } from '../modelo';
import { TODOS_OS_ANOS, chaveDeBusca, contemTermo, data, inteiro, periodoDosAnos, rotuloEsfera } from '../rotulos';
import { ContagemDeVoto, nomeDaVotacao, resumoDosVotos, rotuloDoOrgao, siglasDaVotacao } from '../votacoes';

/** Quantas votações entram a cada "Mostrar mais". */
const LOTE = 50;

/** Casa e ano que a página mostra. A lista chega depois. */
interface Escolha {
  indice: IndiceDeVotacoes;
  casa: CasaComVotacoes;
  /** Como vai no endereço: um ano ou "todos". */
  ano: string;
  anos: number[];
}

type Carga =
  | { estado: 'carregando' | 'erro'; escolha: Escolha | null }
  | { estado: 'pronto'; escolha: Escolha; votacoes: VotacaoNaLista[] };

interface Linha {
  v: VotacaoNaLista;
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
  const anos = casa.anos.map((a) => a.ano);
  if (p.get('ano') === TODOS_OS_ANOS && anos.length > 1) {
    return { indice, casa, ano: TODOS_OS_ANOS, anos };
  }
  const ano = anos.find((a) => String(a) === p.get('ano')) ?? anos[0];
  return { indice, casa, ano: String(ano), anos: [ano] };
}

/** Votações nominais de uma casa, em um ano ou em todos (ADR-0143 e ADR-0148). A escolha e a busca ficam no endereço. */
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
    return c.estado === 'pronto' ? c : null;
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

  private readonly linhas = computed((): Linha[] => {
    const casa = this.lista()?.escolha.casa.casa ?? '';
    return (this.lista()?.votacoes ?? []).map((v) => {
      const orgao = rotuloDoOrgao(v.orgao) ?? '';
      const dia = data(v.data);
      return {
        v,
        titulo: nomeDaVotacao(v.proposicao, v.descricao) ?? `Votação de ${dia}`,
        descricao: v.proposicao ? v.descricao : null,
        orgao,
        contagem: resumoDosVotos(v.por_voto),
        chave: chaveDeBusca([dia, v.data, v.proposicao, v.descricao, v.ementa, ...siglasDaVotacao(casa, v), v.orgao, orgao].join(' ')),
      };
    });
  });

  protected readonly orgaos = computed(() =>
    [...new Set(this.linhas().map((l) => l.orgao))].filter(Boolean).sort((a, b) => a.localeCompare(b, 'pt-BR')),
  );
  /** Órgão que não existe nesta casa e neste ano não filtra nada. */
  protected readonly orgaoValido = computed(() => (this.orgaos().includes(this.orgao()) ? this.orgao() : ''));

  /** Cada palavra do filtro precisa aparecer na proposição, na descrição, na ementa, no órgão ou na data. */
  protected readonly filtradas = computed(() => {
    const orgao = this.orgaoValido();
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return this.linhas().filter((l) => (!orgao || l.orgao === orgao) && termos.every((t) => contemTermo(l.chave, t)));
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);
  protected readonly filtrando = computed(() => this.filtro().trim() !== '' || this.orgaoValido() !== '');

  protected readonly lote = LOTE;
  protected readonly TODOS_OS_ANOS = TODOS_OS_ANOS;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly periodoDosAnos = periodoDosAnos;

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
      const parametros = { ...this.consulta(e.casa.casa, e.ano), ...(mostrar > LOTE ? { mostrar: String(mostrar) } : {}) };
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
    return this.dados.votacoesDosAnos(escolha.casa.casa, escolha.anos).pipe(
      map((votacoes): Carga => ({ estado: 'pronto', escolha, votacoes })),
      startWith<Carga>({ estado: 'carregando', escolha }),
      catchError(() => of<Carga>({ estado: 'erro', escolha })),
    );
  }

  /** Endereço de uma casa e um ano com a busca atual: trocar de ano mantém o filtro e o órgão. */
  protected consulta(casa: string, ano: string, orgao = this.orgaoValido()): Record<string, string> {
    const q = this.filtro().trim();
    return { casa, ano, ...(orgao ? { orgao } : {}), ...(q ? { q } : {}) };
  }

  /** O órgão é de cada casa e sai na troca. O ano fica, quando a outra casa o tem. */
  protected trocarCasa(casa: string, ano: string): void {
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
