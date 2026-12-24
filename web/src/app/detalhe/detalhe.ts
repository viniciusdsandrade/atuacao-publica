import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { BehaviorSubject, Observable, catchError, combineLatest, map, merge, of, startWith, switchMap, throwError } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo, planilhaDeRegistros } from '../csv';
import { Dados } from '../dados';
import { destinosDaLista, rotuloDoDestino } from '../destinos';
import { FiltroDeDestino } from '../filtro-de-destino/filtro-de-destino';
import { FiltroDeObjeto } from '../filtro-de-objeto/filtro-de-objeto';
import { FiltroDeTema } from '../filtro-de-tema/filtro-de-tema';
import { FiltroDeVoto } from '../filtro-de-voto/filtro-de-voto';
import { cnpjComPontuacao } from '../fornecedores';
import { Icone } from '../icone/icone';
import { MemoriaLista } from '../lista/memoria-lista';
import { Detalhe as DetalheAnual, Registro } from '../modelo';
import { Tabela } from '../perfil/tabela';
import {
  PRESENCAS,
  TODOS_OS_ANOS,
  chaveDeBusca,
  contemTermo,
  data,
  inteiro,
  moeda,
  notaDoBloco,
  periodoDosAnos,
  rotuloCurtoBloco,
  tituloDoBloco,
} from '../rotulos';
import {
  casaDaFonte,
  chaveDaVotacao,
  objetosDaLista,
  rotuloDoObjeto,
  siglasDaVotacao,
  temasDaLista,
  temasDoRegistro,
  textoOuNulo,
  votoDoRegistro,
  votoPorExtenso,
  votosDaLista,
} from '../votacoes';

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; detalhe: DetalheAnual };

/** Junta o texto que a tela mostra de um registro, sem endereços. Datas entram também como dd/mm/aaaa. */
function coletar(valor: unknown, saida: string[]): void {
  if (valor === null || valor === undefined) {
    return;
  }
  if (typeof valor === 'string') {
    if (/^https?:\/\//.test(valor)) {
      return;
    }
    saida.push(valor);
    const iso = /^(\d{4})-(\d{2})-(\d{2})/.exec(valor);
    if (iso) {
      saida.push(`${iso[3]}/${iso[2]}/${iso[1]}`);
    }
  } else if (typeof valor === 'number') {
    saida.push(String(valor));
  } else if (Array.isArray(valor)) {
    valor.forEach((v) => coletar(v, saida));
  } else if (typeof valor === 'object') {
    for (const [chave, v] of Object.entries(valor)) {
      saida.push(chave);
      coletar(v, saida);
    }
  }
}

/** Todos os registros de um bloco, em um ano (politicos/{id}/{bloco}-{ano}.json.gz) ou em todos (ADR-0148). */
@Component({
  selector: 'app-detalhe',
  imports: [RouterLink, Tabela, Icone, BaixarCsv, FiltroDeDestino, FiltroDeObjeto, FiltroDeTema, FiltroDeVoto],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './detalhe.html',
})
export class Detalhe {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly tituloDaAba = inject(Title);
  protected readonly consulta = inject(MemoriaLista).consulta;

  protected readonly parametros = toSignal(
    this.rota.paramMap.pipe(map((p) => ({ id: p.get('id') ?? '', bloco: p.get('bloco') ?? '', ano: p.get('ano') ?? '' }))),
    { requireSync: true },
  );

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.carregar(p.get('id') ?? '', p.get('bloco') ?? '', p.get('ano') ?? '').pipe(
          map((detalhe): Carga => ({ estado: 'pronto', detalhe })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );

  /** O perfil dá o nome, a esfera e os outros anos. Se não vier, a página funciona sem eles. */
  protected readonly perfil = toSignal(
    this.rota.paramMap.pipe(switchMap((p) => this.dados.perfil(p.get('id') ?? '').pipe(catchError(() => of(null))))),
    { initialValue: null },
  );

  protected readonly detalhe = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.detalhe : null;
  });
  protected readonly erro = computed(() => this.carga().estado === 'erro');

  protected readonly esfera = computed(() => this.perfil()?.esfera ?? null);
  protected readonly titulo = computed(() => tituloDoBloco(this.parametros().bloco, this.esfera()));
  protected readonly nota = computed(() => notaDoBloco(this.parametros().bloco, this.esfera(), this.perfil()?.ente));
  protected readonly arquivos = computed(() => this.perfil()?.blocos[this.parametros().bloco]?.arquivos ?? []);
  protected readonly total = computed(() => this.arquivos().reduce((soma, a) => soma + a.total, 0));
  protected readonly todos = computed(() => this.parametros().ano === TODOS_OS_ANOS);
  protected readonly legenda = computed(() =>
    this.todos() ? `${this.titulo()}, ${periodoDosAnos(this.arquivos().map((a) => a.ano))}` : `${this.titulo()} em ${this.parametros().ano}`,
  );

  protected readonly filtro = signal('');
  protected readonly tema = signal('');
  /** Só no bloco de votos (ADR-0180). */
  protected readonly voto = signal('');
  /** O que foi votado. Só no bloco de votos (ADR-0182). */
  protected readonly objeto = signal('');
  /** Até onde foi o projeto. Só no bloco de proposições (ADR-0183). */
  protected readonly destino = signal('');
  protected readonly filtrando = computed(() => [this.filtro().trim(), this.tema(), this.voto(), this.objeto(), this.destino()].some(Boolean));
  protected readonly anuncio = signal('');
  private readonly textos = new WeakMap<Registro, string>();
  /** Siglas das matérias que o voto escreve por extenso (ADR-0151). Só para o filtro: não são campo publicado. */
  private readonly siglas = new WeakMap<Registro, string[]>();

  /** Vazia nos blocos sem tema: o seletor nem aparece. */
  protected readonly temas = computed(() => temasDaLista((this.detalhe()?.registros ?? []).map(temasDoRegistro), this.tema()));
  protected readonly semTema = computed(() => (this.detalhe()?.registros ?? []).filter((r) => temasDoRegistro(r).length === 0).length);

  /** Vazia nos blocos e nas casas sem o que foi votado: o seletor nem aparece. */
  protected readonly objetos = computed(() => objetosDaLista((this.detalhe()?.registros ?? []).map((r) => r['objeto']), this.objeto()));
  protected readonly semObjeto = computed(() => (this.detalhe()?.registros ?? []).filter((r) => !r['objeto']).length);
  protected readonly doObjeto = computed(() => {
    const todos = this.detalhe()?.registros ?? [];
    const objeto = this.objeto();
    return objeto ? todos.filter((r) => r['objeto'] === objeto) : todos;
  });

  /** Vazia nos blocos e nas casas sem o destino do projeto: o seletor nem aparece. */
  protected readonly destinos = computed(() => destinosDaLista((this.detalhe()?.registros ?? []).map((r) => r['destino']), this.destino()));
  protected readonly semDestino = computed(() => (this.detalhe()?.registros ?? []).filter((r) => !r['destino']).length);

  /**
   * As opções são as da lista inteira. A conta acompanha o que foi votado (ADR-0182), e não o tema nem a busca: o site não soma os
   * votos de uma pessoa por assunto (ADR-0154).
   */
  protected readonly votos = computed(() => {
    const registros = this.detalhe()?.registros ?? [];
    if (this.parametros().bloco !== 'votos' || registros.length === 0) {
      return [];
    }
    const casa = casaDaFonte(registros[0].fonte_id);
    const totais = new Map(votosDaLista(this.doObjeto(), '').map((c) => [c.voto, c.total]));
    return votosDaLista(registros, this.voto()).map(({ voto }) => ({ voto, total: totais.get(voto) ?? 0, extenso: votoPorExtenso(casa, voto) }));
  });

  private readonly dosSeletores = computed(() => {
    const todos = this.doObjeto();
    const tema = this.tema();
    const voto = this.voto();
    const destino = this.destino();
    return tema || voto || destino
      ? todos.filter((r) => (!tema || temasDoRegistro(r).includes(tema)) && (!voto || votoDoRegistro(r) === voto) && (!destino || r['destino'] === destino))
      : todos;
  });
  /** Cada palavra do filtro precisa aparecer em algum campo do registro. */
  protected readonly filtrados = computed(() => {
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    if (termos.length === 0) {
      return this.dosSeletores();
    }
    return this.dosSeletores().filter((r) => {
      const texto = this.textoDe(r);
      return termos.every((t) => contemTermo(texto, t));
    });
  });

  /** Soma da coluna Valor das despesas filtradas, em centavos para não acumular erro. O estorno entra com o sinal da fonte. */
  protected readonly soma = computed(() =>
    this.parametros().bloco === 'despesas' ? this.filtrados().reduce((soma, r) => soma + Math.round(Number(r['valor'] ?? 0) * 100), 0) / 100 : null,
  );

  /** A busca e os seletores acompanham a troca de ano. */
  protected readonly busca = computed((): Record<string, string> => {
    const q = this.filtro().trim();
    const tema = this.tema();
    const voto = this.voto();
    const objeto = this.objeto();
    const destino = this.destino();
    return { ...(objeto ? { objeto } : {}), ...(destino ? { destino } : {}), ...(voto ? { voto } : {}), ...(tema ? { tema } : {}), ...(q ? { q } : {}) };
  });

  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly TODOS_OS_ANOS = TODOS_OS_ANOS;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly moeda = moeda;
  protected readonly rotuloCurtoBloco = rotuloCurtoBloco;

  constructor() {
    effect(() => {
      const par = this.parametros();
      const p = this.perfil();
      this.tituloDaAba.setTitle(
        `${rotuloCurtoBloco(par.bloco, p?.esfera)}${this.todos() ? ', todos os anos' : ' ' + par.ano}${p ? ' · ' + p.nome : ''} · Atuação Pública`,
      );
    });

    // Link ou Voltar trazem outra busca, e outro bloco não herda a deste. O que a própria página escreve no endereço não passa
    // pelo roteador: para ele, a busca segue igual, e só os parâmetros mudam.
    merge(this.rota.paramMap, this.rota.queryParamMap)
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
        const busca = this.rota.snapshot.queryParamMap;
        this.filtro.set(busca.get('q') ?? '');
        this.tema.set(busca.get('tema') ?? '');
        const bloco = this.rota.snapshot.paramMap.get('bloco');
        const votos = bloco === 'votos';
        const destino = busca.get('destino') ?? '';
        const objeto = busca.get('objeto') ?? '';
        this.voto.set(votos ? (busca.get('voto') ?? '') : '');
        this.objeto.set(votos && rotuloDoObjeto(objeto) ? objeto : '');
        this.destino.set(bloco === 'proposicoes' && rotuloDoDestino(destino) ? destino : '');
      });

    // Espelha a busca no endereço sem passar pelo roteador, que rolaria a página ao topo.
    effect((limpar) => {
      const { id, bloco, ano } = this.parametros();
      const endereco = this.router.createUrlTree(['/politico', id, bloco, ano], { queryParams: this.busca() }).toString();
      const espera = setTimeout(() => this.location.replaceState(endereco, '', this.location.getState()), 200);
      limpar(() => clearTimeout(espera));
    });

    // Anuncia a contagem filtrada depois que a digitação para. O filtro pode vir no endereço, antes de a lista chegar.
    effect((limpar) => {
      const total = this.filtrados().length;
      const texto = !this.detalhe() || !this.filtrando() ? '' : total === 1 ? '1 registro encontrado.' : `${inteiro(total)} registros encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  protected readonly planilha: MontarPlanilha = () => {
    const { id, bloco, ano } = this.parametros();
    const registros = this.filtrados().map((r) => {
      const presenca = PRESENCAS[String(r['presenca'])];
      const objeto = rotuloDoObjeto(r['objeto']);
      const destino = rotuloDoDestino(r['destino']);
      return presenca ? { ...r, presenca } : objeto ? { ...r, objeto } : destino ? { ...r, destino } : r;
    });
    const filtros = [rotuloDoObjeto(this.objeto()) ?? '', rotuloDoDestino(this.destino()) ?? '', this.voto(), this.tema(), this.filtro()];
    return planilhaDeRegistros(nomeDoArquivo(bloco, id, ano, ...filtros), { nome: this.perfil()?.nome ?? id, id }, registros);
  };

  private carregar(id: string, bloco: string, ano: string): Observable<DetalheAnual> {
    const detalhe$ = ano === TODOS_OS_ANOS ? this.carregarTodos(id, bloco) : this.dados.detalhe(`politicos/${id}/${bloco}-${ano}.json.gz`);
    return bloco === 'votos' ? detalhe$.pipe(switchMap((d) => this.comMaterias(d))) : detalhe$;
  }

  /**
   * O arquivo de votos não traz o que foi votado nem a ementa, os temas e os autores da matéria: eles saem da lista de votações da
   * casa (ADR-0150, ADR-0154, ADR-0155 e ADR-0182).
   */
  private comMaterias(detalhe: DetalheAnual): Observable<DetalheAnual> {
    const votos = detalhe.registros.map((r) => ({ r, casa: casaDaFonte(r.fonte_id), data: String(r['data']) }));
    return this.dados.materias(votos).pipe(
      map((materias) => ({
        ...detalhe,
        registros: votos.map(({ r, casa }) => {
          const materia = materias.get(chaveDaVotacao(casa, r['votacao_id']));
          const ementa = materia?.ementa ?? null;
          const registro = { ...r, ...(materia?.objeto ? { objeto: materia.objeto } : {}), ementa, ...(materia?.temas ? { temas: materia.temas } : {}), ...(materia?.autores ? { autores: materia.autores } : {}) };
          this.siglas.set(registro, siglasDaVotacao(casa, { proposicao: textoOuNulo(r['proposicao']), descricao: textoOuNulo(r['descricao']), ementa }));
          return registro;
        }),
      })),
    );
  }

  /** Os anos de cada bloco estão no perfil. */
  private carregarTodos(id: string, bloco: string): Observable<DetalheAnual> {
    return this.dados.perfil(id).pipe(
      switchMap((p) => {
        const arquivos = p.blocos[bloco]?.arquivos ?? [];
        return arquivos.length > 0 ? this.dados.detalheDosAnos(arquivos) : throwError(() => new Error(`Bloco sem arquivo anual: ${bloco}`));
      }),
    );
  }

  private textoDe(r: Registro): string {
    let texto = this.textos.get(r);
    if (texto === undefined) {
      const partes = [...(this.siglas.get(r) ?? [])];
      // Do que foi votado e do destino, a busca lê o rótulo da tela, e não o código do dado.
      coletar({ ...r, objeto: rotuloDoObjeto(r['objeto']), destino: rotuloDoDestino(r['destino']) }, partes);
      // O dado guarda só os dígitos, e a página do fornecedor mostra o CNPJ com pontuação: a busca aceita os dois.
      if (typeof r['fornecedor_cnpj'] === 'string') {
        partes.push(cnpjComPontuacao(r['fornecedor_cnpj']));
      }
      texto = chaveDeBusca(partes.join(' '));
      this.textos.set(r, texto);
    }
    return texto;
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement).value;
  }

  protected limparFiltros(): void {
    this.filtro.set('');
    this.tema.set('');
    this.voto.set('');
    this.objeto.set('');
    this.destino.set('');
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
