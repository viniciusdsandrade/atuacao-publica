import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';

import {
  Acompanhado,
  CHAVE_STORAGE_ACOMPANHADOS,
  LIMITE_DE_ACOMPANHADOS,
  lerAcompanhados,
  salvarAcompanhados,
  totaisDe,
} from '../acompanhados';
import { Perfil } from '../modelo';
import { obterStorage } from '../tema';

/** A lista de acompanhados na tela, igual à guardada no navegador. Outra aba aberta acompanha a mudança. */
@Injectable({ providedIn: 'root' })
export class MemoriaAcompanhados {
  readonly lista = signal<Acompanhado[]>(lerAcompanhados(obterStorage()));
  readonly cheia = computed(() => this.lista().length >= LIMITE_DE_ACOMPANHADOS);
  /** O navegador não deixou guardar: a lista vale só até a página fechar. */
  readonly semGravacao = signal(false);

  constructor() {
    const aoMudar = (e: StorageEvent) => {
      if (e.key === CHAVE_STORAGE_ACOMPANHADOS || e.key === null) {
        this.lista.set(lerAcompanhados(obterStorage()));
      }
    };
    window.addEventListener('storage', aoMudar);
    inject(DestroyRef).onDestroy(() => window.removeEventListener('storage', aoMudar));
  }

  acompanha(id: string): boolean {
    return this.lista().some((a) => a.id === id);
  }

  /** Sem o perfil em mãos (lista vinda de um link), os totais entram na primeira vez que ele carregar. */
  incluir(id: string, perfil: Perfil | null): void {
    if (!this.acompanha(id) && !this.cheia()) {
      this.gravar([...this.lista(), { id, vistos: perfil && totaisDe(perfil), em: perfil && hoje() }]);
    }
  }

  retirar(id: string): void {
    this.gravar(this.lista().filter((a) => a.id !== id));
  }

  /** Guarda os totais de agora. Só mexe em quem está em {@code perfis}, por identificador da lista. */
  marcarVistos(perfis: Map<string, Perfil>): void {
    this.gravar(
      this.lista().map((a) => {
        const perfil = perfis.get(a.id);
        return perfil ? { ...a, vistos: totaisDe(perfil), em: hoje() } : a;
      }),
    );
  }

  private gravar(lista: Acompanhado[]): void {
    this.lista.set(lista);
    this.semGravacao.set(!salvarAcompanhados(lista, obterStorage()));
  }
}

/** Dia no fuso do aparelho. */
function hoje(): string {
  const agora = new Date();
  return [agora.getFullYear(), agora.getMonth() + 1, agora.getDate()].map((n) => String(n).padStart(2, '0')).join('-');
}
