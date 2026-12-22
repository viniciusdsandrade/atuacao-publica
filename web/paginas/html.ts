// HTML das páginas estáticas (ADR-0165).
// Todo dado que entra numa página vem de fora: nome, partido, cargo, endereço. Nada entra na marcação sem escapar.

const ENTIDADES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

/** Texto dentro de HTML, em conteúdo ou em atributo entre aspas. */
export function escapar(texto: unknown): string {
  return String(texto ?? '').replace(/[&<>"']/g, (c) => ENTIDADES[c]);
}

/** Trecho de HTML já conferido. Só nasce de html`...` e de cru(). */
export class Html {
  readonly texto: string;

  constructor(texto: string) {
    this.texto = texto;
  }

  toString(): string {
    return this.texto;
  }
}

function emHtml(valor: unknown): string {
  if (valor instanceof Html) {
    return valor.texto;
  }
  if (Array.isArray(valor)) {
    return valor.map(emHtml).join('');
  }
  if (valor === null || valor === undefined || valor === false) {
    return '';
  }
  return escapar(valor);
}

/**
 * Modelo de HTML. O texto fixo é o do código. Cada valor interpolado é escapado, a não ser que já seja Html.
 * Lista de valores entra um depois do outro. null, undefined e false não escrevem nada.
 */
export function html(partes: TemplateStringsArray, ...valores: unknown[]): Html {
  let saida = partes[0];
  valores.forEach((valor, i) => {
    saida += emHtml(valor) + partes[i + 1];
  });
  return new Html(saida);
}

/** HTML escrito no código do gerador ou produzido por ele mesmo. Nunca dado de fonte. */
export function cru(texto: string): Html {
  return new Html(texto);
}

/** Endereço http ou https, normalizado. Qualquer outro (javascript:, data:) dá null, e o link não é escrito. */
export function enderecoExterno(url: unknown): string | null {
  if (typeof url !== 'string') {
    return null;
  }
  try {
    const endereco = new URL(url);
    return endereco.protocol === 'https:' || endereco.protocol === 'http:' ? endereco.href : null;
  } catch {
    return null;
  }
}

/**
 * Dados estruturados (JSON-LD) num bloco <script>. "<", ">" e "&" viram escapes do próprio JSON:
 * nenhum texto de fonte fecha o bloco, abre comentário ou vira entidade.
 */
export function jsonLd(dado: unknown): Html {
  const json = JSON.stringify(dado).replace(/[<>&\u2028\u2029]/g, (c) => '\\u' + c.charCodeAt(0).toString(16).padStart(4, '0'));
  return new Html(`<script type="application/ld+json">${json}</script>`);
}
