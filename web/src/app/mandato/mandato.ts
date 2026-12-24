import { ChangeDetectionStrategy, Component, computed, effect, inject } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';

import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { MemoriaLista } from '../lista/memoria-lista';
import {
  Mandato,
  anosDoMandato,
  mandatoDoAno,
  mandatoDoMes,
  mandatoDoOrcamento,
  mandatoQueDivideOAno,
  mandatosDe,
  registrosDoMandato,
} from '../mandatos';
import { ArquivoAnual, EmendaPorAno, Perfil, Registro } from '../modelo';
import { Proveniencia } from '../perfil/proveniencia';
import { Tabela } from '../perfil/tabela';
import {
  TODOS_OS_ANOS,
  data,
  inteiro,
  moeda,
  moedaEmPartes,
  notaDoBloco,
  periodoDosAnos,
  rotuloCargo,
  rotuloLocal,
  textoDoBlocoVazio,
  tituloDoBloco,
  valorLongo,
} from '../rotulos';
import { casaDaFonte, chaveDaVotacao, comMateria } from '../votacoes';

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; perfil: Perfil; mandatos: Mandato[] };
type Lista = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; registros: Registro[] };
interface Escolhido {
  perfil: Perfil;
  mandatos: Mandato[];
  mandato: Mandato;
}

/** Só nessas casas o site sabe o que foi votado (ADR-0182) e até onde foi o projeto (ADR-0183). */
const CASAS_FEDERAIS = ['camara', 'senado'];

/** O que o site tem sobre um mandato de parlamentar, numa página só (ADR-0184). */
@Component({
  selector: 'app-mandato',
  imports: [RouterLink, Icone, Proveniencia, Tabela],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './mandato.html',
})
export class PaginaDoMandato {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly tituloDaAba = inject(Title);
  protected readonly consultaDaLista = inject(MemoriaLista).consulta;

  private readonly tentar$ = new BehaviorSubject<void>(undefined);
  protected readonly id = toSignal(this.rota.paramMap.pipe(map((p) => p.get('id') ?? '')), { requireSync: true });
  private readonly inicio = toSignal(this.rota.paramMap.pipe(map((p) => p.get('inicio') ?? '')), { requireSync: true });

  private readonly carga = toSignal(
    combineLatest([toObservable(this.id), this.tentar$]).pipe(
      switchMap(([id]) =>
        this.dados.perfil(id).pipe(
          map((perfil): Carga => ({ estado: 'pronto', perfil, mandatos: mandatosDe(perfil, new Date().toISOString().slice(0, 10)) })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { initialValue: { estado: 'carregando' } as Carga },
  );
  protected readonly erro = computed(() => this.carga().estado === 'erro');
  protected readonly pronta = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c : null;
  });
  protected readonly nome = computed(() => this.pronta()?.perfil.nome ?? '');
  protected readonly escolhido = computed((): Escolhido | null => {
    const c = this.pronta();
    const inicio = this.inicio();
    // A volta ao cargo tem outra data na fonte, dentro do mesmo mandato.
    const mandato = c?.mandatos.find((m) => m.inicio === inicio) ?? c?.mandatos.find((m) => /^\d{4}-\d{2}-\d{2}$/.test(inicio) && m.inicio < inicio && (!m.fim || inicio <= m.fim));
    return c && mandato ? { perfil: c.perfil, mandatos: c.mandatos, mandato } : null;
  });
  protected readonly federal = computed(() => CASAS_FEDERAIS.includes(this.escolhido()?.mandato.casa ?? ''));

  /** Votos no texto principal. O arquivo de votos não diz o que foi votado: a lista de votações da casa diz. */
  protected readonly votos = this.lista((e) =>
    this.doBloco(e, 'votos', 'data').pipe(
      switchMap((registros) =>
        this.dados.materias(registros.map((r) => ({ casa: casaDaFonte(r.fonte_id), data: String(r['data']) }))).pipe(
          map((materias) => {
            // Sem a lista de votações, nada diria o que foi votado, e a página afirmaria que não há voto no texto principal.
            if (registros.length > 0 && materias.size === 0) {
              throw new Error('Lista de votações indisponível');
            }
            return registros.map((r) => comMateria(r, materias.get(chaveDaVotacao(casaDaFonte(r.fonte_id), r['votacao_id'])))).filter((r) => r['objeto'] === 'texto');
          }),
        ),
      ),
    ),
  );
  protected readonly normas = this.lista((e) =>
    this.doBloco(e, 'proposicoes', 'data_apresentacao').pipe(map((registros) => registros.filter((r) => r['destino'] === 'norma'))),
  );

  protected readonly participacao = computed(() => {
    const e = this.escolhido();
    return e ? this.registros(e, 'participacao_votacoes').filter((r) => mandatoDoAno(e.mandatos, casaDaFonte(r.fonte_id), Number(r['periodo'])) === e.mandato) : [];
  });
  /** Anos da participação que o mandato divide com outro. A contagem é anual, e o ano entra inteiro. */
  protected readonly anosDivididos = computed(() => {
    const e = this.escolhido();
    return e
      ? this.participacao().flatMap((r) => {
          const outro = mandatoQueDivideOAno(e.mandatos, e.mandato, Number(r['periodo']));
          return outro ? [{ ano: Number(r['periodo']), outro }] : [];
        })
      : [];
  });

  /** As somas publicadas são por mês. O estorno entra com o sinal da fonte, e a conta é em centavos para não acumular erro. */
  protected readonly despesas = computed(() => {
    const e = this.escolhido();
    const anos = new Map<number, { ano: number; centavos: number; quantidade: number }>();
    for (const m of e?.perfil.blocos['despesas']?.por_mes ?? []) {
      if (e && m.mes !== null && mandatoDoMes(e.mandatos, casaDaFonte(m.fonte_id), m.ano, m.mes) === e.mandato) {
        const a = anos.get(m.ano) ?? { ano: m.ano, centavos: 0, quantidade: 0 };
        a.centavos += Math.round(m.valor * 100);
        a.quantidade += m.quantidade;
        anos.set(m.ano, a);
      }
    }
    return [...anos.values()].sort((a, b) => b.ano - a.ano).map((a) => ({ ano: a.ano, valor: a.centavos / 100, quantidade: a.quantidade }));
  });
  protected readonly totalDasDespesas = computed(() => this.despesas().reduce((soma, a) => soma + Math.round(a.valor * 100), 0) / 100);

  protected readonly emendas = computed((): EmendaPorAno[] => {
    const e = this.escolhido();
    return (e?.perfil.blocos['emendas']?.por_ano ?? []).filter((a) => e && mandatoDoOrcamento(e.mandatos, a.ano) === e.mandato).sort((a, b) => b.ano - a.ano);
  });
  /** O orçamento do ano da posse foi votado antes dela. Se a pessoa tem emenda nele, a página diz onde ela está. */
  protected readonly orcamentoAnterior = computed(() => {
    const e = this.escolhido();
    const ano = Number(e?.mandato.inicio.slice(0, 4));
    const outro = e && e.perfil.blocos['emendas']?.por_ano?.some((a) => a.ano === ano) ? mandatoDoOrcamento(e.mandatos, ano) : null;
    return outro && outro !== e?.mandato ? { ano, outro } : null;
  });

  /** O primeiro ano com registro desta casa no site, quando o mandato começou antes. */
  protected readonly registrosDesde = computed(() => {
    const e = this.escolhido();
    if (!e) {
      return null;
    }
    const anos = [
      ...this.registros(e, 'participacao_votacoes').map((r) => Number(r['periodo'])),
      ...['votos', 'proposicoes', 'despesas'].flatMap((b) => e.perfil.blocos[b]?.arquivos ?? []).map((a) => a.ano),
    ];
    const primeiro = Math.min(...anos);
    return anos.length > 0 && primeiro > Number(e.mandato.inicio.slice(0, 4)) ? primeiro : null;
  });

  protected readonly TODOS_OS_ANOS = TODOS_OS_ANOS;
  protected readonly esqueletos = [1, 2, 3, 4];
  protected readonly anosDoMandato = anosDoMandato;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;
  protected readonly moedaEmPartes = moedaEmPartes;
  protected readonly periodoDosAnos = periodoDosAnos;
  protected readonly rotuloCargo = rotuloCargo;
  protected readonly rotuloLocal = rotuloLocal;
  protected readonly tituloDoBloco = tituloDoBloco;
  protected readonly valorLongo = valorLongo;

  constructor() {
    effect(() => {
      const e = this.escolhido();
      this.tituloDaAba.setTitle(`${[e ? `Mandato de ${anosDoMandato(e.mandato)}` : 'Balanço do mandato', this.nome()].filter(Boolean).join(' · ')} · Atuação Pública`);
    });
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }

  protected nota(bloco: string): string | null {
    const m = this.escolhido()?.mandato;
    return m ? notaDoBloco(bloco, m.esfera, m.ente, m.cargo) : null;
  }

  protected vazio(bloco: string): string {
    const m = this.escolhido()?.mandato;
    return textoDoBlocoVazio(bloco, m?.esfera, m?.ente, m?.cargo);
  }

  /** Anos do bloco que caem neste mandato, para abrir a lista completa. */
  protected arquivos(bloco: string): ArquivoAnual[] {
    const e = this.escolhido();
    return e ? (e.perfil.blocos[bloco]?.arquivos ?? []).filter((a) => mandatoDoAno(e.mandatos, e.mandato.casa, a.ano) === e.mandato).sort((a, b) => b.ano - a.ano) : [];
  }

  private registros(e: Escolhido, bloco: string): Registro[] {
    return (e.perfil.blocos[bloco]?.registros ?? []).filter((r) => casaDaFonte(r.fonte_id) === e.mandato.casa);
  }

  /** Os registros do bloco com data dentro do mandato. Baixa só os anos que ele alcança. */
  private doBloco(e: Escolhido, bloco: string, campo: 'data' | 'data_apresentacao'): Observable<Registro[]> {
    const { inicio, fim } = e.mandato;
    const arquivos = (e.perfil.blocos[bloco]?.arquivos ?? []).filter((a) => a.ano >= Number(inicio.slice(0, 4)) && (!fim || a.ano <= Number(fim.slice(0, 4))));
    return arquivos.length > 0 ? this.dados.detalheDosAnos(arquivos).pipe(map((d) => registrosDoMandato(d.registros, campo, e.mandatos, e.mandato))) : of([]);
  }

  /** Cada lista carrega sozinha: se uma falhar, o resto da página continua. */
  private lista(carregar: (e: Escolhido) => Observable<Registro[]>) {
    return toSignal(
      toObservable(this.escolhido).pipe(
        switchMap((e) =>
          e && CASAS_FEDERAIS.includes(e.mandato.casa)
            ? carregar(e).pipe(
                map((registros): Lista => ({ estado: 'pronto', registros })),
                startWith<Lista>({ estado: 'carregando' }),
                catchError(() => of<Lista>({ estado: 'erro' })),
              )
            : of<Lista>({ estado: 'carregando' }),
        ),
      ),
      { initialValue: { estado: 'carregando' } as Lista },
    );
  }
}
