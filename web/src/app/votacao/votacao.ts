import { ChangeDetectionStrategy, Component, computed, effect, inject, linkedSignal, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';

import { BaixarCsv, MontarPlanilha } from '../baixar-csv/baixar-csv';
import { nomeDoArquivo } from '../csv';
import { gruposDeFalas, horaDaFala } from '../falas';
import { Dados } from '../dados';
import { FiltroDeVoto } from '../filtro-de-voto/filtro-de-voto';
import { Icone } from '../icone/icone';
import { ObjetoDaVotacao, Votacao as VotacaoPublicada } from '../modelo';
import { SEM_REGISTRO, TODOS_OS_ANOS, chaveDeBusca, data, inteiro, nomeDoPartido, rotuloAcessivelPartido } from '../rotulos';
import {
  VAZIO_NA_FONTE,
  bancadasPorOrientacao,
  chaveDaMateria,
  contagemDosVotos,
  outrasMateriasCitadas,
  planilhaDosVotos,
  rotuloDaBancada,
  rotuloDoObjeto,
  rotuloDoOrgao,
  votoPorExtenso,
  votosPorPartido,
} from '../votacoes';

/** Quantos votos entram a cada "Mostrar mais". */
const LOTE = 100;
/** Autores que aparecem antes do botão. Há proposta de emenda com mais de cem. */
const AUTORES_NO_COMECO = 12;

/** O que quer dizer cada valor (ADR-0182). */
const EXPLICACAO_DO_OBJETO: Record<ObjetoDaVotacao, string> = {
  texto: 'O projeto, a proposta ou a medida provisória, no original ou na versão que o substituiu.',
  parte: 'Um trecho ou uma mudança do texto, votado à parte.',
  requerimento: 'Um pedido sobre o andamento, como o de urgência ou o de adiar a votação.',
  parecer: 'O parecer do relator, votado na comissão.',
  indicacao: 'O nome indicado para um cargo.',
  outro: 'Outra decisão, como a redação final, um recurso ou a admissibilidade.',
};

type Carga = { estado: 'carregando' } | { estado: 'erro' } | { estado: 'pronto'; votacao: VotacaoPublicada };

/** Uma votação nominal com o voto de cada pessoa que tem perfil no site (ADR-0143). */
@Component({
  selector: 'app-votacao',
  imports: [RouterLink, Icone, BaixarCsv, FiltroDeVoto],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './votacao.html',
  styleUrl: './votacao.css',
})
export class Votacao {
  private readonly dados = inject(Dados);
  private readonly rota = inject(ActivatedRoute);
  private readonly tituloDaAba = inject(Title);

  private readonly tentar$ = new BehaviorSubject<void>(undefined);

  protected readonly rotuloDoObjeto = rotuloDoObjeto;
  protected readonly EXPLICACAO_DO_OBJETO = EXPLICACAO_DO_OBJETO;

  protected readonly parametros = toSignal(this.rota.paramMap.pipe(map((p) => ({ casa: p.get('casa') ?? '', id: p.get('id') ?? '' }))), {
    requireSync: true,
  });

  private readonly carga = toSignal(
    combineLatest([this.rota.paramMap, this.tentar$]).pipe(
      switchMap(([p]) =>
        this.dados.votacao(p.get('casa') ?? '', p.get('id') ?? '').pipe(
          map((votacao): Carga => ({ estado: 'pronto', votacao })),
          startWith<Carga>({ estado: 'carregando' }),
          catchError(() => of<Carga>({ estado: 'erro' })),
        ),
      ),
    ),
    { requireSync: true },
  );

  protected readonly votacao = computed(() => {
    const c = this.carga();
    return c.estado === 'pronto' ? c.votacao : null;
  });
  protected readonly erro = computed(() => this.carga().estado === 'erro');

  /** O índice dá o nome da casa. Se não vier, a página funciona sem ele. */
  private readonly indice = toSignal(this.dados.votacoes$.pipe(catchError(() => of(null))), { initialValue: null });
  protected readonly nomeDaCasa = computed(() => this.indice()?.casas.find((c) => c.casa === this.parametros().casa)?.nome ?? null);

  protected readonly titulo = computed(() => {
    const v = this.votacao();
    return v ? (v.proposicao ?? `Votação de ${data(v.data)}`) : 'Votação';
  });
  protected readonly orgao = computed(() => rotuloDoOrgao(this.votacao()?.orgao ?? null));

  /** Volta ao começo quando a votação muda. */
  protected readonly todosOsAutores = linkedSignal({ source: this.votacao, computation: () => false });
  protected readonly autores = computed(() => {
    const autores = this.votacao()?.autoria?.autores ?? [];
    return this.todosOsAutores() ? autores : autores.slice(0, AUTORES_NO_COMECO);
  });
  /** Só quando a descrição não cita a matéria da votação: aí a ementa e a autoria parecem ser da citada. */
  protected readonly outrasCitadas = computed(() => {
    const v = this.votacao();
    return v?.materia ? outrasMateriasCitadas(v.casa, v) : [];
  });
  /** Endereço das outras votações da mesma matéria (ADR-0155). */
  protected readonly daMateria = computed(() => {
    const v = this.votacao();
    return v ? { casa: v.casa, ano: TODOS_OS_ANOS, materia: chaveDaMateria({ materia_id: v.materia?.id_fonte, proposicao: v.proposicao }) } : {};
  });

  protected readonly contagem = computed(() =>
    contagemDosVotos(this.votacao()?.por_voto ?? {}).map((c) => ({ ...c, extenso: votoPorExtenso(this.parametros().casa, c.voto) })),
  );

  protected readonly porPartido = computed(() => {
    const v = this.votacao();
    const tabela = votosPorPartido(v?.votos ?? []);
    const orientacoes = new Map((v?.orientacoes ?? []).map((o) => [o.partido, o]));
    return {
      ...tabela,
      linhas: tabela.linhas.map((l) => ({ ...l, nome: nomeDoPartido(l.partido), orientacao: orientacoes.get(l.partido) ?? null })),
    };
  });
  protected readonly bancadas = computed(() => bancadasPorOrientacao(this.votacao()?.bancadas ?? []));
  protected readonly falas = computed(() => gruposDeFalas(this.votacao()?.falas ?? []));
  protected readonly horaDaFala = horaDaFala;

  /** Colunas que só existem em algumas casas. */
  protected readonly colunas = computed(() => {
    const votos = this.votacao()?.votos ?? [];
    return {
      partido: votos.some((v) => v.partido),
      uf: votos.some((v) => v.uf),
      fonte: votos.some((v) => v.url_origem),
    };
  });

  protected readonly filtro = signal('');
  protected readonly votoEscolhido = signal('');
  private readonly mostrar = signal(LOTE);
  protected readonly anuncio = signal('');

  private readonly linhas = computed(() =>
    (this.votacao()?.votos ?? []).map((v) => ({
      ...v,
      valor: v.voto ?? VAZIO_NA_FONTE,
      detalhe: v.texto ?? votoPorExtenso(this.parametros().casa, v.voto ?? ''),
      chave: chaveDeBusca([v.nome, v.uf, v.partido, nomeDoPartido(v.partido)].join(' ')),
    })),
  );
  /** Cada palavra do filtro precisa aparecer no nome, no partido ou na UF. */
  protected readonly filtrados = computed(() => {
    const voto = this.votoEscolhido();
    const termos = chaveDeBusca(this.filtro()).split(/\s+/).filter(Boolean);
    return this.linhas().filter((l) => (!voto || l.valor === voto) && termos.every((t) => l.chave.includes(t)));
  });
  protected readonly visiveis = computed(() => this.filtrados().slice(0, this.mostrar()));
  protected readonly restantes = computed(() => this.filtrados().length - this.visiveis().length);
  protected readonly filtrando = computed(() => this.filtro().trim() !== '' || this.votoEscolhido() !== '');

  protected readonly lote = LOTE;
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6];
  protected readonly semRegistro = SEM_REGISTRO;
  protected readonly TODOS_OS_ANOS = TODOS_OS_ANOS;
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly rotuloAcessivelPartido = rotuloAcessivelPartido;
  protected readonly rotuloDaBancada = rotuloDaBancada;

  constructor() {
    effect(() => {
      const casa = this.nomeDaCasa();
      this.tituloDaAba.setTitle(`${this.titulo()}${casa ? ' · ' + casa : ''} · Atuação Pública`);
    });

    // Anuncia a contagem depois que a digitação para.
    effect((limpar) => {
      const total = this.filtrados().length;
      const texto = !this.filtrando() ? '' : total === 1 ? '1 voto encontrado.' : `${inteiro(total)} votos encontrados.`;
      const espera = setTimeout(() => this.anuncio.set(texto), 600);
      limpar(() => clearTimeout(espera));
    });
  }

  protected alterar(campo: 'filtro' | 'votoEscolhido', valor: string): void {
    this[campo].set(valor);
    this.mostrar.set(LOTE);
  }

  protected limparFiltros(): void {
    this.alterar('filtro', '');
    this.alterar('votoEscolhido', '');
  }

  protected mostrarMais(todos: boolean): void {
    this.mostrar.update((atual) => (todos ? this.filtrados().length : atual + LOTE));
  }

  protected readonly planilha: MontarPlanilha = () => {
    const v = this.votacao()!;
    const arquivo = nomeDoArquivo('votacao', v.casa, v.id, this.votoEscolhido(), this.filtro());
    return planilhaDosVotos(arquivo, this.nomeDaCasa() ?? v.casa, v, this.filtrados());
  };

  protected enderecoJson(v: VotacaoPublicada): string {
    return this.dados.enderecoDaVotacao(v.casa, v.id);
  }

  protected valor(evento: Event): string {
    return (evento.target as HTMLInputElement).value;
  }

  protected tentarDeNovo(): void {
    this.tentar$.next();
  }
}
