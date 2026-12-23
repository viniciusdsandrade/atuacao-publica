import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, map, of } from 'rxjs';

import { NOMES_DAS_COLETAS, resumoDasColetas } from '../coletas';
import { Dados } from '../dados';
import { Icone } from '../icone/icone';
import { Execucao } from '../modelo';
import { ancoraFonte, data, inteiro } from '../rotulos';

type Fonte = Execucao['fontes'][number];

/** Estado da última coleta de cada fonte, como o ETL registrou em `_meta/execucao.json`.
 *  As coletas com aviso vêm primeiro, em cartões; as concluídas vêm depois, numa lista compacta (ADR-0130).
 *  Dentro de cada grupo, a ordem é a da execução do ETL. */
@Component({
  selector: 'app-estado',
  imports: [RouterLink, Icone],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <nav class="migalhas" aria-label="Você está em">
      <ol>
        <li><a routerLink="/">Políticos</a></li>
        <li aria-current="page">Estado das coletas</li>
      </ol>
    </nav>
    <h1 class="titulo-pagina">Estado das coletas</h1>
    <p class="lead">
      Cada fonte é coletada numa etapa própria. Se uma coleta falha ou fica incompleta, o site mantém os dados da última
      coleta válida e avisa nos blocos que dependem dela.
    </p>

    @if (resultado(); as r) {
      @if (r.execucao; as e) {
        <p class="meta-pagina">
          Última execução em {{ data(e.terminado_em) }}. {{ inteiro(e.publicados) }} perfis publicados.
          {{ resumo(e.fontes) }}
        </p>
        @let avisos = comAviso(e.fontes);
        @let concluidas = soConcluidas(e.fontes);
        @if (avisos.length) {
          <section class="estado-grupo" aria-labelledby="titulo-avisos">
            <h2 id="titulo-avisos">
              <app-icone class="estado-icone-aviso" nome="alerta" />
              Coletas com aviso <span class="estado-contagem numero">{{ inteiro(avisos.length) }}</span>
            </h2>
            <ul class="estado-lista estado-lista--avisos">
              @for (f of avisos; track f.fonte) {
                <li class="painel estado-item">
                  <div>
                    <h3>
                      <a class="estado-link" [routerLink]="['/fontes']" [fragment]="ancora(f.fonte)">{{ nome(f.fonte) }}</a>
                    </h3>
                    <p class="estado-id"><code>{{ f.fonte }}</code></p>
                  </div>
                  @switch (f.status) {
                    @case ('parcial') {
                      <span class="selo selo--aviso selo--incompleta">Coleta incompleta</span>
                    }
                    @case ('falha') {
                      <span class="selo selo--aviso selo--falha"><app-icone nome="alerta" [pequeno]="true" /> Coleta com falha</span>
                    }
                    @case ('nao_executada') {
                      <span class="selo selo--fora">Sem coleta</span>
                    }
                    @default {
                      <span class="selo">{{ f.status }}</span>
                    }
                  }
                  <p>
                    @switch (f.status) {
                      @case ('parcial') {
                        Coleta incompleta em {{ data(f.ultima_coleta_ok) }}: parte dos dados
                        @if (f.parcial_desde) {
                          está sem atualização desde {{ data(f.parcial_desde) }}.
                        } @else {
                          vem de coleta anterior.
                        }
                      }
                      @case ('falha') {
                        A última coleta falhou. Última coleta válida em {{ data(f.ultima_coleta_ok) }}.
                      }
                      @case ('nao_executada') {
                        Esta fonte ainda não foi coletada.
                      }
                      @default {
                        Última coleta válida em {{ data(f.ultima_coleta_ok) }}.
                      }
                    }
                    @if (f.mensagem) {
                      <span class="estado-mensagem">{{ f.mensagem }}</span>
                    }
                  </p>
                </li>
              }
            </ul>
          </section>
        }
        @if (concluidas.length) {
          <section class="estado-grupo" aria-labelledby="titulo-concluidas">
            <h2 id="titulo-concluidas">
              <app-icone nome="verificado" />
              Coletas concluídas <span class="estado-contagem numero">{{ inteiro(concluidas.length) }}</span>
            </h2>
            <ul class="estado-lista estado-lista--concluidas">
              @for (f of concluidas; track f.fonte) {
                <li class="estado-concluida">
                  <h3>
                    <a class="estado-link" [routerLink]="['/fontes']" [fragment]="ancora(f.fonte)">{{ nome(f.fonte) }}</a>
                  </h3>
                  <p>
                    <code>{{ f.fonte }}</code> · última coleta em {{ data(f.ultima_coleta_ok) }}.
                    @if (f.mensagem) {
                      <span class="estado-mensagem">{{ f.mensagem }}</span>
                    }
                  </p>
                </li>
              }
            </ul>
          </section>
        }
        <p class="nota-pagina">
          <app-icone nome="info" [pequeno]="true" />
          <span>
            Limites conhecidos de cada fonte estão em <a routerLink="/fontes">Fontes</a> e em
            <a routerLink="/metodologia">Metodologia</a>.
          </span>
        </p>
      } @else {
        <div class="caixa-vazia" role="alert">
          <app-icone nome="alerta" />
          <h2>Não foi possível carregar o relatório de coletas</h2>
          <p>O arquivo do relatório não respondeu. Tente de novo mais tarde.</p>
        </div>
      }
    } @else {
      <p class="sr-only" role="status">Carregando o relatório de coletas.</p>
      <ul class="estado-lista" aria-hidden="true">
        @for (n of esqueletos; track n) {
          <li class="painel estado-item"><span class="esqueleto esqueleto--texto"></span></li>
        }
      </ul>
    }
  `,
})
export class Estado {
  private readonly dados = inject(Dados);

  protected readonly resultado = toSignal(
    this.dados.execucao$.pipe(
      map((execucao) => ({ execucao })),
      catchError(() => of({ execucao: null })),
    ),
  );

  protected readonly esqueletos = [1, 2, 3, 4, 5];
  protected readonly data = data;
  protected readonly inteiro = inteiro;
  protected readonly resumo = resumoDasColetas;

  protected comAviso(fontes: readonly Fonte[]): Fonte[] {
    return fontes.filter((f) => f.status !== 'ok');
  }

  protected soConcluidas(fontes: readonly Fonte[]): Fonte[] {
    return fontes.filter((f) => f.status === 'ok');
  }

  protected nome(fonte: string): string {
    return NOMES_DAS_COLETAS[fonte] ?? fonte;
  }

  protected ancora(fonte: string): string | undefined {
    return ancoraFonte(fonte);
  }
}
