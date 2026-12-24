import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { Dados } from '../dados';
import { FiltroDeObjeto } from '../filtro-de-objeto/filtro-de-objeto';
import { FiltroDeTema } from '../filtro-de-tema/filtro-de-tema';
import { Icone } from '../icone/icone';
import { CasaComVotacoes, IndiceDeVotacoes } from '../modelo';
import { TODOS_OS_ANOS, chaveDeBusca, contemTermo, data, inteiro, periodoDosAnos, rotuloEsfera } from '../rotulos';
import {
  ContagemDeVoto,
  TODAS_AS_CASAS,
  VotacaoDaCasa,
  anosDasCasas,
  chaveDaMateria,
  nomeCurtoDaCasa,
  marcaDaMateria,
  nomeDaVotacao,
  objetosDaLista,
  planilhaDeVotacoes,
  resumoDosVotos,
  rotuloDoObjeto,
  rotuloDoOrgao,
  siglasDaVotacao,
  temasDaLista,
  textoDaAutoria,
  textoDoObjeto,
  textoDosTemas,
} from '../votacoes';

/** Quantas votações entram a cada "Mostrar mais". */
const LOTE = 50;

/** O que o seletor de casa escolhe: uma casa ou todas (ADR-0152). */
interface OpcaoDeCasa {
  /** Como vai no endereço. */
  casa: string;
  nome: string;
  casas: CasaComVotacoes[];
  total: number;
  ementas: number;
  temas: number;
  objetos: number;
  anos: { ano: number; total: number }[];
}

/** Casa e ano que a página mostra. A lista chega depois. */
interface Escolha {
  indice: IndiceDeVotacoes;
  casa: OpcaoDeCasa;
  /** Como vai no endereço: um ano ou "todos". */
  ano: string;
  anos: number[];
}

type Carga =
  | { estado: 'carregando' | 'erro'; escolha: Escolha | null }
  | { estado: 'pronto'; escolha: Escolha; votacoes: VotacaoDaCasa[] };

interface Linha extends VotacaoDaCasa {
  nomeDaCasa: string;
  titulo: string;
  /** Vazia quando já é o título. */
  descricao: string | null;
  objeto: string | null;
  ementa: string | null;
  temas: string | null;
  autoria: string | null;
  orgao: string | null;
  contagem: ContagemDeVoto[];
}

function opcaoDeCasa({ casas, total }: IndiceDeVotacoes, pedida: string | null): OpcaoDeCasa {
  if (pedida === TODAS_AS_CASAS) {
    const somar = (campo: 'ementas' | 'temas' | 'objetos') => casas.reduce((soma, c) => soma + c[campo], 0);
    return { casa: TODAS_AS_CASAS, nome: 'Todas as casas', casas, total, ementas: somar('ementas'), temas: somar('temas'), objetos: somar('objetos'), anos: anosDasCasas(casas) };
  }
  const casa = casas.find((c) => c.casa === pedida) ?? casas[0];
  return { ...casa, casas: [casa] };
}

/** A casa e o ano vêm do endereço. Valor que não existe no índice cai na primeira casa e no ano mais novo dela. */
function escolher(indice: IndiceDeVotacoes, p: ParamMap): Escolha {
  const casa = opcaoDeCasa(indice, p.get('casa'));
  const anos = casa.anos.map((a) => a.ano);
  if (p.get('ano') === TODOS_OS_ANOS && anos.length > 1) {
    return { indice, casa, ano: TODOS_OS_ANOS, anos };
  }
  const ano = anos.find((a) => String(a) === p.get('ano')) ?? anos[0];
  return { indice, casa, ano: String(ano), anos: [ano] };
}

function linha(item: VotacaoDaCasa): Linha {
  const { casa, v } = item;
  const marca = marcaDaMateria(casa.casa, v);
  return {
    ...item,
    nomeDaCasa: nomeCurtoDaCasa(casa.nome),
    titulo: nomeDaVotacao(v.proposicao, v.descricao) ?? `Votação de ${data(v.data)}`,
    descricao: v.proposicao ? v.descricao : null,
    objeto: textoDoObjeto(v.objeto),
    ementa: v.ementa && `Ementa${marca}: ${v.ementa}`,
    temas: textoDosTemas(v.temas, marca),
    autoria: textoDaAutoria(v.autores, marca),
    orgao: rotuloDoOrgao(v.orgao),
    contagem: resumoDosVotos(v.por_voto),
  };
}

function textoDeBusca({ casa, v }: VotacaoDaCasa): string {
  const siglas = siglasDaVotacao(casa.casa, v);
  const materia = [v.proposicao, v.descricao, rotuloDoObjeto(v.objeto), v.ementa, ...(v.temas ?? []), ...(v.autores ?? []), ...siglas];
  return chaveDeBusca([data(v.data), v.data, casa.nome, ...materia, v.orgao, rotuloDoOrgao(v.orgao)].join(' '));
}

/**
 * Votações nominais de uma casa ou de todas, em um ano ou em todos (ADR-0143, ADR-0148 e ADR-0152), ou só as de uma matéria
 * (ADR-0155). A escolha e os filtros ficam no endereço.
 */
@Component({
  selector: 'app-votacoes',
  imports: [RouterLink, Icone, BaixarCsv, FiltroDeObjeto, FiltroDeTema],
  changeDetection: ChangeDetectionStrategy.Eager,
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
          distinctUntilChanged((a, b) => a.casa.casa === b.casa.casa && a.ano === b.ano),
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
  protected readonly tema = signal('');
  protected readonly objeto = signal('');
  protected readonly materia = signal('');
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

  private readonly votacoes = computed(() => this.lista()?.votacoes ?? []);
  /** Só é montado quando alguém digita: as casas juntas somam dezenas de milhares de votações. */
  private readonly textos = computed(() => this.votacoes().map(textoDeBusca));

  protected readonly todasAsCasas = computed(() => this.escolha()?.casa.casa === TODAS_AS_CASAS);
  /** Cada casa tem os seus: com todas juntas não há filtro. */
  protected readonly orgaos = computed(() => {
    const orgaos = this.todasAsCasas() ? [] : this.votacoes().map(({ v }) => rotuloDoOrgao(v.orgao));
    return [...new Set(orgaos)].filter((o) => o !== null).sort((a, b) => a.localeCompare(b, 'pt-BR'));
  });
  /** Órgão que não existe nesta casa e neste ano não filtra nada. */
  protected readonly orgaoValido = computed(() => (this.orgaos().includes(this.orgao()) ? this.orgao() : ''));

  /** O id da matéria é de cada casa: com todas juntas, outra casa pode ter o mesmo. */
  protected readonly materiaValida = computed(() => (this.todasAsCasas() ? '' : this.materia()));
  /** null quando a lista do ano não tem a matéria. */
  protected readonly nomeDaMateria = computed(() => {
    const materia = this.materiaValida();
    return materia ? (this.votacoes().find(({ v }) => chaveDaMateria(v) === materia)?.v.proposicao ?? null) : null;
  });

  protected readonly temas = computed(() => temasDaLista(this.votacoes().map(({ v }) => v.temas), this.tema()));
  protected readonly semTema = computed(() => this.votacoes().filter(({ v }) => !v.temas).length);
  protected readonly objetos = computed(() => objetosDaLista(this.votacoes().map(({ v }) => v.objeto), this.objeto()));
  protected readonly semObjeto = computed(() => this.votacoes().filter(({ v }) => !v.objeto).length);
  /** Só algumas casas dizem de quem é a matéria: nas outras, o campo não sugere procurar por autor. */
  protected readonly temAutores = computed(() => this.votacoes().some(({ v }) => v.autores));

  /** Cada palavra do filtro precisa aparecer na proposição, na descrição, na ementa, nos autores, nos temas, no órgão ou na data. */
  protected readonly filtradas = computed(() => {
    const orgao = this.orgaoValido();
    const tema = this.tema();
    const objeto = this.objeto();
    const materia = this.materiaValida();
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    const textos = termos.length > 0 ? this.textos() : [];
    return this.votacoes().filter(
      ({ v }, i) =>
        (!orgao || rotuloDoOrgao(v.orgao) === orgao) &&
        (!tema || v.temas?.includes(tema)) &&
        (!objeto || v.objeto === objeto) &&
        (!materia || chaveDaMateria(v) === materia) &&
        termos.every((t) => contemTermo(textos[i], t)),
    );
  });
  protected readonly visiveis = computed(() => this.filtradas().slice(0, this.mostrar()).map(linha));
  protected readonly restantes = computed(() => this.filtradas().length - this.visiveis().length);
  protected readonly filtrando = computed(
    () => this.filtro().trim() !== '' || this.orgaoValido() !== '' || this.tema() !== '' || this.objeto() !== '' || this.materiaValida() !== '',
  );

  protected readonly lote = LOTE;
  protected readonly TODAS_AS_CASAS = TODAS_AS_CASAS;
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
      this.tema.set(p.get('tema') ?? '');
      const objeto = p.get('objeto') ?? '';
      this.objeto.set(rotuloDoObjeto(objeto) ? objeto : '');
      this.materia.set(p.get('materia') ?? '');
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

  protected readonly planilha: MontarPlanilha = (endereco) => {
    const { casa, ano } = this.escolha()!;
    const filtros = [this.nomeDaMateria() ?? '', this.orgaoValido(), rotuloDoObjeto(this.objeto()) ?? '', this.tema(), this.filtro()];
    const arquivo = nomeDoArquivo('votacoes', casa.casa, ano, ...filtros);
    return planilhaDeVotacoes(arquivo, this.filtradas(), (daCasa, id) => endereco(`/votacao/${daCasa}/${encodeURIComponent(id)}`));
  };

  private carregar(escolha: Escolha): Observable<Carga> {
    return this.dados.votacoesDasCasas(escolha.casa.casas, escolha.anos).pipe(
      map((votacoes): Carga => ({ estado: 'pronto', escolha, votacoes })),
      startWith<Carga>({ estado: 'carregando', escolha }),
      catchError(() => of<Carga>({ estado: 'erro', escolha })),
    );
  }

  /** Endereço de uma casa e um ano com a busca atual. O órgão e a matéria são de cada casa: só seguem na troca de ano. */
  protected consulta(casa: string, ano: string, tema = this.tema(), objeto = this.objeto()): Record<string, string> {
    const mesmaCasa = casa === this.escolha()?.casa.casa;
    const orgao = mesmaCasa ? this.orgaoValido() : '';
    const materia = mesmaCasa ? this.materiaValida() : '';
    const q = this.filtro().trim();
    return {
      casa,
      ano,
      ...(materia ? { materia } : {}),
      ...(orgao ? { orgao } : {}),
      ...(objeto ? { objeto } : {}),
      ...(tema ? { tema } : {}),
      ...(q ? { q } : {}),
    };
  }

  /** O tema e o que foi votado só ficam se a outra casa os tem. O ano também. */
  protected trocarCasa({ indice }: Escolha, casa: string, ano: string): void {
    const { temas, objetos } = opcaoDeCasa(indice, casa);
    const queryParams = this.consulta(casa, ano, temas > 0 ? this.tema() : '', objetos > 0 ? this.objeto() : '');
    void this.router.navigate(['/votacoes'], { queryParams });
  }

  protected alterar(campo: 'filtro' | 'orgao' | 'objeto' | 'tema' | 'materia', valor: string): void {
    this[campo].set(valor);
    this.mostrar.set(LOTE);
  }

  protected limparFiltros(): void {
    this.alterar('filtro', '');
    this.alterar('orgao', '');
    this.alterar('objeto', '');
    this.alterar('tema', '');
    this.alterar('materia', '');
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
