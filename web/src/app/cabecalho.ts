import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { NavigationEnd, Router, RouterStateSnapshot, TitleStrategy } from '@angular/router';
import { filter } from 'rxjs';

import { DESCRICAO_PADRAO, NOME_DO_SITE } from './metadados';

/**
 * O HTML servido já traz o título da página pedida (ADR-0165). Na chegada, o título da rota não entra por cima:
 * no perfil e na casa ele é genérico, e a aba piscaria até o dado chegar. Nas navegações seguintes, vale o da rota.
 * A casca sem página própria (404.html) chega só com o nome do site, e ali o título da rota entra já na chegada.
 */
@Injectable()
export class TituloDaRota extends TitleStrategy {
  private readonly titulo = inject(Title);
  private chegada = true;

  override updateTitle(estado: RouterStateSnapshot): void {
    const daRota = this.buildTitle(estado);
    const veioPronto = this.chegada && this.titulo.getTitle() !== NOME_DO_SITE;
    this.chegada = false;
    if (daRota !== undefined && !veioPronto) {
      this.titulo.setTitle(daRota);
    }
  }
}

/**
 * Mantém o <head> de acordo com a página aberta (ADR-0165).
 * O HTML servido traz endereço canônico, descrição e dados estruturados da página pedida. Dali em diante quem troca de
 * página é o site, e o que ficou no <head> seria da página anterior. O Safari e o Chrome compartilham o endereço canônico:
 * com ele parado na página de chegada, o link compartilhado seria o de outra página.
 */
@Injectable({ providedIn: 'root' })
export class Cabecalho {
  private readonly documento = inject(DOCUMENT);
  private readonly router = inject(Router);
  private caminhoAnterior: string | null = null;

  iniciar(): void {
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => this.aoNavegar());

    // O título muda depois da navegação, quando o dado chega. O og:title acompanha.
    const titulo = this.documento.querySelector('title');
    if (titulo && typeof MutationObserver === 'function') {
      new MutationObserver(() => this.meta('property', 'og:title', this.documento.title)).observe(titulo, { childList: true });
    }
  }

  private aoNavegar(): void {
    const local = this.documento.location;
    const endereco = local.origin + local.pathname;
    let rota = this.router.routerState.snapshot.root;
    while (rota.firstChild) {
      rota = rota.firstChild;
    }
    const indexar = rota.data['indexar'] !== false;

    // Com filtro no endereço não há canônico: quem compartilha pelo navegador leva o endereço que está vendo.
    this.canonico(indexar && !local.search ? endereco : null);
    this.meta('name', 'robots', indexar ? null : 'noindex');
    this.meta('property', 'og:url', endereco + local.search);

    if (this.caminhoAnterior !== null && this.caminhoAnterior !== local.pathname) {
      this.meta('name', 'description', DESCRICAO_PADRAO);
      this.meta('property', 'og:description', DESCRICAO_PADRAO);
      this.meta('property', 'og:type', 'website');
      this.documento.querySelectorAll('script[type="application/ld+json"], link[rel="alternate"]').forEach((e) => e.remove());
    }
    this.caminhoAnterior = local.pathname;
  }

  private canonico(endereco: string | null): void {
    let link = this.documento.querySelector<HTMLLinkElement>('link[rel="canonical"]');
    if (!endereco) {
      link?.remove();
      return;
    }
    if (!link) {
      link = this.documento.createElement('link');
      link.rel = 'canonical';
      this.documento.head.appendChild(link);
    }
    link.href = endereco;
  }

  /** Escreve a meta, ou a remove quando o conteúdo é null. */
  private meta(atributo: 'name' | 'property', chave: string, conteudo: string | null): void {
    let meta = this.documento.querySelector<HTMLMetaElement>(`meta[${atributo}="${chave}"]`);
    if (conteudo === null) {
      meta?.remove();
      return;
    }
    if (!meta) {
      meta = this.documento.createElement('meta');
      meta.setAttribute(atributo, chave);
      this.documento.head.appendChild(meta);
    }
    meta.content = conteudo;
  }
}
