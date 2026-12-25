import { ChangeDetectionStrategy, Component, computed, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';

import { BLOCOS_DA_CASA, composicaoPorPartido, periodoDoBloco } from '../casas';
import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { tituloDaCasa } from '../metadados';
import { CasaComVotacoes, EntradaIndice, Indice, ListaDeEleitos } from '../modelo';
import { NOMES_DAS_UFS, SEM_REGISTRO, paginaDoPartido, casaLegislativa, data, inteiro, nomeDaCasa, nomeDoEnte, nomeDoPartido, rotuloEsfera } from '../rotulos';

/** Eleição geral mais recente, com a lista de eleitos publicada (ADR-0145). */
const ELEICAO = '2026';

/** Uma casa legislativa, com os campos que filtram as listas do site. */
interface Casa {
  id: string;
  nome: string;
  esfera: string;
  cargo: string;
  uf: string | null;
  ente: string;
}

type Carga =
  | { estado: 'carregando' | 'erro' }
  | { estado: 'pronto'; indice: Indice; eleitos: ListaDeEleitos; comVotacoes: CasaComVotacoes[] };

/** Ordem do seletor: Câmara, Senado, assembleias pelo estado e câmaras municipais pelo município. */
function ordemDaCasa(c: Casa): string {
  switch (c.esfera) {
    case 'federal':
      return `0 ${c.id}`;
    case 'estadual':
      return `1 ${NOMES_DAS_UFS[c.uf ?? '']}`;
    default:
      return `2 ${nomeDoEnte(c.ente)}`;
  }
}

function casasDoIndice(politicos: EntradaIndice[]): Casa[] {
  const casas = new Map<string, Casa>();
  for (const p of politicos) {
    const id = casaLegislativa(p.cargo, p.uf, p.ente);
    if (id && !casas.has(id)) {
      casas.set(id, { id, nome: nomeDaCasa(p.cargo, p.uf, p.ente), esfera: p.esfera, cargo: p.cargo, uf: p.uf, ente: p.ente });
    }
  }
  return [...casas.values()].sort((a, b) => ordemDaCasa(a).localeCompare(ordemDaCasa(b), 'pt-BR'));
}

/** Composição de uma casa por partido: hoje e nos eleitos (ADR-0147). */
@Component({
  selector: 'app-casas',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './casas.html',
})
export class Casas {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  private readonly pedida = toSignal(this.rota.paramMap.pipe(map((p) => p.get('casa'))), { requireSync: true });

  private readonly carga = toSignal(
    this.tentar$.pipe(
      switchMap(() =>
        combineLatest([this.dados.indice$, this.dados.eleitos(ELEICAO), this.dados.votacoes$]).pipe(
          map(([indice, eleitos, votacoes]): Carga => ({ estado: 'pronto', indice, eleitos, comVotacoes: votacoes.casas })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );
  protected readonly erro = computed(() => this.carga().estado === 'erro');
  protected readonly pronto = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c : null;
  });

  private readonly casas = computed(() => casasDoIndice(this.pronto()?.indice.politicos ?? []));
  /** Sem a casa do endereço, vale a primeira. */
  protected readonly casa = computed((): Casa | null => this.casas().find((c) => c.id === this.pedida()) ?? this.casas()[0] ?? null);
  protected readonly grupos = computed(() => {
    const grupos = new Map<string, Casa[]>();
    for (const c of this.casas()) {
      grupos.set(c.esfera, [...(grupos.get(c.esfera) ?? []), c]);
    }
    return [...grupos].map(([esfera, casas]) => ({ rotulo: rotuloEsfera(esfera), casas }));
  });

  protected readonly linhas = computed(() => {
    const id = this.casa()?.id;
    const p = this.pronto();
    if (!id || !p) {
      return [];
    }
    return composicaoPorPartido(
      p.indice.politicos.filter((x) => x.em_exercicio && casaLegislativa(x.cargo, x.uf, x.ente) === id).map((x) => x.partido ?? SEM_REGISTRO),
      p.eleitos.eleitos
        .filter((e) => casaLegislativa(e.cargo, e.uf, null) === id)
        .map((e) => ({ partido: e.partido, jaNaCasa: e.hoje !== null && casaLegislativa(e.hoje.cargo, e.hoje.uf, e.hoje.ente) === id })),
    );
  });
  protected readonly totais = computed(() =>
    this.linhas().reduce(
      (soma, l) => ({ hoje: soma.hoje + l.hoje, eleitos: soma.eleitos + l.eleitos, jaNaCasa: soma.jaNaCasa + l.jaNaCasa }),
      { hoje: 0, eleitos: 0, jaNaCasa: 0 },
    ),
  );
  /** Da posse em diante, quase todo eleito exerce o cargo, e "já na casa" diria outra coisa (ADR-0147). */
  protected readonly depoisDaPosse = computed(() => {
    const id = this.casa()?.id;
    const p = this.pronto();
    const posse = p?.eleitos.eleitos.find((e) => casaLegislativa(e.cargo, e.uf, null) === id)?.posse;
    return !!p && !!posse && p.indice.gerado_em.slice(0, 10) >= posse;
  });

  /** A maior contagem da casa enche a barra: as duas colunas têm a mesma escala. */
  private readonly maior = computed(() => Math.max(1, ...this.linhas().flatMap((l) => [l.hoje, l.eleitos])));

  /** Estados desta casa sem resultado no arquivo do TSE (ADR-0145). */
  protected readonly semResultado = computed(() => {
    const id = this.casa()?.id;
    const faltam = this.pronto()?.eleitos.sem_resultado.filter((d) => casaLegislativa(d.cargo, d.uf, null) === id) ?? [];
    return new Intl.ListFormat('pt-BR').format(faltam.map((d) => NOMES_DAS_UFS[d.uf ?? ''] ?? ''));
  });

  protected readonly votacoesDaCasa = computed((): string | null => {
    const c = this.casa();
    const federal = c?.cargo === 'senador' ? 'senado' : 'camara';
    return this.pronto()?.comVotacoes.find((v) => v.esfera === c?.esfera && (v.esfera === 'federal' ? v.casa === federal : v.ente === c.ente))?.casa ?? null;
  });

  /** Sem o arquivo, a tabela não aparece e o resto da página segue. */
  protected readonly cobertura = toSignal(this.dados.coberturaDasCasas$.pipe(catchError(() => of(null))), { initialValue: null });
  protected readonly blocos = BLOCOS_DA_CASA;
  protected readonly periodo = periodoDoBloco;

  protected readonly eleicao = ELEICAO;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly nomeDoPartido = nomeDoPartido;
  protected readonly paginaDoPartido = paginaDoPartido;

  constructor() {
    // Sem a casa ainda (o índice não chegou), o título fica como está: na chegada, é o do HTML servido (ADR-0165).
    effect(() => {
      const casa = this.casa();
      if (casa) {
        this.tituloDaAba.setTitle(tituloDaCasa(casa.nome));
      }
    });

    // Endereço de casa que não existe passa a ser o da casa que a página mostra.
    effect(() => {
      const casa = this.casa();
      if (casa && casa.id !== this.pedida()) {
        void this.router.navigate(['/casas', casa.id], { replaceUrl: true });
      }
    });
  }

  protected largura(contagem: number): number {
    return (100 * contagem) / this.maior();
  }

  /** Filtros da lista da página inicial. Ela não filtra por município. */
  protected filtrosDeHoje(casa: Casa, partido?: string): Record<string, string> {
    return { cargo: casa.cargo, ...(casa.esfera === 'estadual' && casa.uf ? { uf: casa.uf } : {}), ...(partido ? { partido } : {}) };
  }

  protected filtrosDosEleitos(casa: Casa, partido?: string, jaNaCasa = false): Record<string, string> {
    return { ...this.filtrosDeHoje(casa, partido), ...(jaNaCasa ? { hoje: 'mesmo' } : {}) };
  }

  protected trocarCasa(evento: Event): void {
    void this.router.navigate(['/casas', (evento.target as HTMLSelectElement).value]);
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
