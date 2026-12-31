import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, defer, forkJoin, from, map, of, shareReplay, switchMap, tap } from 'rxjs';

import {
  CoberturaDasCasas,
  CustoDoMandato,
  ArquivoAnual,
  ArquivoDeFornecedores,
  CasaComVotacoes,
  Detalhe,
  EmendasApoiadas,
  EmendasColetivas,
  EmendasDoAutor,
  EmendasDoLugar,
  Execucao,
  Fonte,
  Fornecedor,
  Indice,
  IndiceDeEmendas,
  IndiceDeFornecedores,
  IndiceDeVotacoes,
  ListaDeEleitos,
  ListaDeVotacoes,
  MateriaDaVotacao,
  Perfil,
  Votacao,
} from './modelo';
import { VotacaoDaCasa, arquivoDaVotacao, chaveDaVotacao, daMaisNova } from './votacoes';

export interface ItemManifestDump {
  arquivo: string;
  formato: string;
  titulo: string;
  descricao: string;
  total_registros: number;
  tamanho_bytes: number;
}

export interface ManifestDumps {
  gerado_em: string;
  total_arquivos: number;
  arquivos: ItemManifestDump[];
}

/**
 * public/arranque.js pede o arquivo da página antes de o site iniciar e deixa o pedido aqui:
 * o índice na página inicial e o perfil na página de um político. O perfil vem em bytes, ainda compactado (ADR-0193).
 */
type JanelaComPedidos = Window & { indiceAdiantado?: Promise<Indice>; perfilAdiantado?: { id: string; pedido: Promise<ArrayBuffer> } };

function janelaComPedidos(): JanelaComPedidos | null {
  return typeof window === 'undefined' ? null : window;
}

/** Os últimos arquivos abertos ficam em memória: voltar a uma página já vista não baixa o arquivo de novo. */
class Recentes<T> {
  private readonly itens = new Map<string, Observable<T>>();

  constructor(
    private readonly limite: number,
    private readonly pedir: (chave: string) => Observable<T>,
  ) {}

  obter(chave: string): Observable<T> {
    let item$ = this.itens.get(chave);
    if (item$) {
      this.itens.delete(chave);
    } else {
      item$ = this.pedir(chave).pipe(shareReplay(1));
      if (this.itens.size >= this.limite) {
        const maisAntigo = this.itens.keys().next().value;
        if (maisAntigo !== undefined) {
          this.itens.delete(maisAntigo);
        }
      }
    }
    this.itens.set(chave, item$);
    return item$;
  }
}

/** Lê os JSON publicados pelo ETL. Tudo vem do próprio site: nenhuma chamada a terceiros. */
@Injectable({ providedIn: 'root' })
export class Dados {
  private readonly http = inject(HttpClient);
  private readonly base = 'dados/';

  /** O índice, quando já foi baixado. Serve a quem aproveita o que está em memória sem pedir o arquivo (prévia do perfil). */
  readonly indiceEmMemoria = signal<Indice | null>(null);

  /**
   * O pedido adiantado vale uma vez. Sem ele, ou se ele falhar, o índice vem pelo caminho normal;
   * nova tentativa depois de erro também.
   */
  readonly indice$: Observable<Indice> = defer(() => {
    const pedido$ = this.http.get<Indice>(this.base + 'index.json');
    const janela = janelaComPedidos();
    const adiantado = janela?.indiceAdiantado;
    if (!janela || !adiantado) {
      return pedido$;
    }
    janela.indiceAdiantado = undefined;
    return from(adiantado).pipe(catchError(() => pedido$));
  }).pipe(
    tap((indice) => this.indiceEmMemoria.set(indice)),
    shareReplay(1),
  );
  readonly execucao$: Observable<Execucao> = this.http.get<Execucao>(this.base + '_meta/execucao.json').pipe(shareReplay(1));
  readonly fontes$: Observable<Fonte[]> = this.http.get<Fonte[]>(this.base + 'fontes.json').pipe(shareReplay(1));
  readonly coberturaDasCasas$: Observable<CoberturaDasCasas> = this.http.get<CoberturaDasCasas>(this.base + 'casas.json').pipe(shareReplay(1));
  readonly manifestDumps$: Observable<ManifestDumps> = this.http.get<ManifestDumps>(this.base + 'dumps/manifest.json').pipe(shareReplay(1));

  readonly votacoes$: Observable<IndiceDeVotacoes> = this.http.get<IndiceDeVotacoes>(this.base + 'votacoes/index.json').pipe(shareReplay(1));
  readonly fornecedores$: Observable<IndiceDeFornecedores> = this.compactado<IndiceDeFornecedores>('fornecedores/index.json.gz').pipe(shareReplay(1));

  readonly emendas$: Observable<IndiceDeEmendas> = this.compactado<IndiceDeEmendas>('emendas/index.json.gz').pipe(shareReplay(1));

  private readonly perfis = new Recentes<Perfil>(6, (id) => this.pedirPerfil(id));
  /** Cabem todas as casas com todos os anos: quem volta de uma votação não baixa dezenas de listas de novo. */
  private readonly listasDeVotacoes = new Recentes<ListaDeVotacoes>(160, (nome) => this.compactado(`votacoes/${nome}.json.gz`));
  private readonly listasDeEleitos = new Recentes<ListaDeEleitos>(2, (nome) => this.http.get<ListaDeEleitos>(this.enderecoDosEleitos(nome)));
  private readonly arquivosDeFornecedores = new Recentes<ArquivoDeFornecedores>(6, (prefixo) => this.compactado(`fornecedores/${prefixo}.json.gz`));

  private readonly lugares = new Recentes<EmendasDoLugar>(6, (id) => this.compactado(`emendas/lugares/${encodeURIComponent(id)}.json.gz`));
  private readonly apoios = new Recentes<EmendasApoiadas>(6, (id) => this.compactado(`emendas/apoios/${encodeURIComponent(id)}.json.gz`));
  private readonly autoresDeEmendas = new Recentes<EmendasDoAutor>(6, (codigo) => this.compactado(`emendas/autores/${encodeURIComponent(codigo)}.json.gz`));

  perfil(id: string): Observable<Perfil> {
    return this.perfis.obter(id);
  }

  /** O pedido adiantado do perfil vale uma vez, e só para o perfil do endereço de chegada. Se falhar, vale o caminho normal. */
  private pedirPerfil(id: string): Observable<Perfil> {
    const pedido$ = this.compactado<Perfil>(caminhoDoPerfil(id));
    const janela = janelaComPedidos();
    const adiantado = janela?.perfilAdiantado;
    if (!janela || adiantado?.id !== id) {
      return pedido$;
    }
    janela.perfilAdiantado = undefined;
    return from(adiantado.pedido.then((bytes) => lerJson<Perfil>(bytes))).pipe(catchError(() => pedido$));
  }

  /** Votações das casas nos anos dados, sem os votos, da mais nova para a mais antiga. */
  votacoesDasCasas(casas: CasaComVotacoes[], anos: number[]): Observable<VotacaoDaCasa[]> {
    const listas = casas.flatMap((casa) =>
      casa.anos
        .filter((a) => anos.includes(a.ano))
        .map((a) => this.listasDeVotacoes.obter(`${casa.casa}-${a.ano}`).pipe(map((l) => l.votacoes.map((v) => ({ casa, v }))))),
    );
    return forkJoin(listas).pipe(map((partes) => daMaisNova(partes.flat())));
  }

  /**
   * O que foi votado e a ementa, os temas e os autores da matéria de cada votação (ADR-0150, ADR-0154, ADR-0155 e ADR-0182), pela
   * chave da votação. O arquivo de votos de uma pessoa não os traz: eles saem das listas das casas, e só das que têm um deles. Sem
   * resposta, a página mostra os votos sem eles.
   */
  materias(votacoes: { casa: string; data: string }[]): Observable<Map<string, MateriaDaVotacao>> {
    const nomes = new Set(votacoes.map((v) => `${v.casa}-${v.data.slice(0, 4)}`));
    return this.votacoes$.pipe(
      switchMap(({ casas }) => {
        const listas = casas.filter((c) => c.ementas > 0 || c.objetos > 0).flatMap((c) => c.anos.map((a) => `${c.casa}-${a.ano}`).filter((nome) => nomes.has(nome)));
        return listas.length > 0 ? forkJoin(listas.map((nome) => this.listasDeVotacoes.obter(nome))) : of([]);
      }),
      map((listas) => new Map(listas.flatMap((l) => l.votacoes.map((v) => [chaveDaVotacao(l.casa, v.id), v] as const)))),
      catchError(() => of(new Map<string, MateriaDaVotacao>())),
    );
  }

  /** Uma votação, com o voto de cada pessoa. */
  votacao(casa: string, id: string): Observable<Votacao> {
    return this.compactado(caminhoDaVotacao(casa, id));
  }

  /** Endereço do JSON publicado de uma votação, para quem quer os dados abertos. */
  enderecoDaVotacao(casa: string, id: string): string {
    return this.base + caminhoDaVotacao(casa, id);
  }

  /** Um fornecedor, pela raiz do CNPJ, com quem registrou despesa com ele. null quando nenhum registro publicado tem a raiz. */
  fornecedor(raiz: string): Observable<Fornecedor | null> {
    return this.arquivosDeFornecedores.obter(raiz.slice(0, 3)).pipe(map((a) => a.fornecedores.find((f) => f.raiz === raiz) ?? null));
  }

  /** O que um município ou um governo de estado recebeu de emendas individuais. */
  emendasDoLugar(id: string): Observable<EmendasDoLugar> {
    return this.lugares.obter(id);
  }

  /** Totais das emendas de bancada, de comissão e de relator. */
  emendasColetivas(): Observable<EmendasColetivas> {
    return this.compactado<EmendasColetivas>('emendas/coletivas.json.gz');
  }

  /** Os empenhos de emendas de comissão e de relator que uma pessoa apoiou. */
  emendasApoiadas(politicoId: string): Observable<EmendasApoiadas> {
    return this.apoios.obter(politicoId);
  }

  /** As emendas de um autor, pelo código dele na fonte, com quem recebeu cada uma. */
  emendasDoAutor(codigo: string): Observable<EmendasDoAutor> {
    return this.autoresDeEmendas.obter(codigo);
  }

  /** Eleitos de uma eleição geral. */
  eleitos(eleicao: string): Observable<ListaDeEleitos> {
    return this.listasDeEleitos.obter(eleicao);
  }

  /** Endereço da lista de eleitos publicada, para quem quer os dados abertos. */
  enderecoDosEleitos(eleicao: string, formato: 'json' | 'csv' = 'json'): string {
    return `${this.base}eleitos/${encodeURIComponent(eleicao)}.${formato}`;
  }

  /**
   * Pede o perfil antes do clique (ponteiro parado sobre o cartão). A resposta fica na memória dos perfis.
   * Falha aqui não aparece para ninguém: quem abrir o perfil pede de novo.
   */
  aquecerPerfil(id: string): void {
    this.perfil(id).subscribe({ error: () => undefined });
  }

  /** Endereço do JSON publicado de um perfil, para quem quer os dados abertos. */
  enderecoDoPerfil(id: string): string {
    return this.base + caminhoDoPerfil(id);
  }

  custoDoMandato(politicoId: string): Observable<CustoDoMandato> {
    return this.compactado(`politicos/${encodeURIComponent(politicoId)}/custo.json.gz`);
  }

  /** Detalhe anual vem compactado com gzip (politicos/{id}/{bloco}-{ano}.json.gz). */
  detalhe(caminho: string): Observable<Detalhe> {
    return this.compactado(caminho);
  }

  /** Vários arquivos anuais de um bloco numa lista só, na ordem dada. */
  detalheDosAnos(arquivos: ArquivoAnual[]): Observable<Detalhe> {
    return forkJoin(arquivos.map((a) => this.detalhe(a.caminho))).pipe(
      map((partes) => ({ ...partes[0], ano: null, registros: partes.flatMap((p) => p.registros) })),
    );
  }

  private compactado<T>(caminho: string): Observable<T> {
    return this.http
      .get(this.base + caminho, { responseType: 'arraybuffer' })
      .pipe(switchMap((bytes) => from(lerJson<T>(bytes))));
  }

  documento(arquivo: string): Observable<string> {
    return this.http.get('docs/' + arquivo, { responseType: 'text' });
  }
}

/** O perfil vem compactado com gzip, como os arquivos de detalhe (ADR-0193). */
function caminhoDoPerfil(id: string): string {
  return `politicos/${encodeURIComponent(id)}.json.gz`;
}

function caminhoDaVotacao(casa: string, id: string): string {
  return `votacoes/${encodeURIComponent(casa)}/${arquivoDaVotacao(id)}.json.gz`;
}

/** Descompacta com a API nativa do navegador. Se o servidor já entregou descompactado, lê direto. */
async function lerJson<T>(bytes: ArrayBuffer): Promise<T> {
  const cabecalho = new Uint8Array(bytes, 0, Math.min(2, bytes.byteLength));
  const gzip = cabecalho[0] === 0x1f && cabecalho[1] === 0x8b;
  const fluxo = gzip ? new Blob([bytes]).stream().pipeThrough(new DecompressionStream('gzip')) : new Blob([bytes]).stream();
  return JSON.parse(await new Response(fluxo).text()) as T;
}
