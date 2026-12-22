import type { Celula, Planilha } from './csv';
import type { Fornecedor, FornecedorNaBusca, GastoComFornecedor } from './modelo';

// Regras das páginas de fornecedor (ADR-0156). O fornecedor é a empresa, pela raiz do CNPJ. `raizDoCnpj` repete
// etl/Fornecedores.java: o endereço da página sai do próprio registro de despesa, sem consultar o índice.

/** CNPJ ou raiz com pontuação: "02012862000160" vira "02.012.862/0001-60", e "02012862" vira "02.012.862". */
export function cnpjComPontuacao(cnpj: string): string {
  return cnpj.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5').replace(/^(\d{2})(\d{3})(\d{3})$/, '$1.$2.$3');
}

/**
 * Oito primeiros dígitos do CNPJ, iguais na matriz e nas filiais. null quando ele não identifica uma empresa: dígito verificador
 * errado, ou a raiz 00000000, que as fontes usam para ramal, correio e empresa estrangeira.
 */
export function raizDoCnpj(cnpj: unknown): string | null {
  if (typeof cnpj !== 'string' || !/^\d{14}$/.test(cnpj) || cnpj.startsWith('00000000') || cnpj.startsWith('0000', 8)) {
    return null;
  }
  for (const n of [12, 13]) {
    let soma = 0;
    for (let i = 0; i < n; i++) {
      soma += Number(cnpj[i]) * (((n - i - 1) % 8) + 2);
    }
    if (Number(cnpj[n]) !== (soma % 11 < 2 ? 0 : 11 - (soma % 11))) {
      return null;
    }
  }
  return cnpj.slice(0, 8);
}

/** Como chamar a empresa. Alguns registros trazem o CNPJ sem o nome. */
export function nomeDoFornecedor(f: { nome: string | null; raiz: string }): string {
  return f.nome ?? `CNPJ ${cnpjComPontuacao(f.raiz)}`;
}

/** A busca só responde a partir daqui: "3M" e "99" são nomes de empresa. */
export const MINIMO_DA_BUSCA = 2;

/** Sem acento, maiúscula nem pontuação, com um espaço em volta de cada palavra. */
function palavras(texto: string): string {
  const limpo = texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
  return ` ${limpo.replace(/[^a-z0-9]+/g, ' ').trim()} `;
}

/** Todos os nomes de um fornecedor, prontos para a busca. */
export function textoDoFornecedor(f: FornecedorNaBusca): string {
  return palavras([f.nome ?? '', ...(f.outros_nomes ?? [])].join(' '));
}

/**
 * Posições dos fornecedores que casam com a busca: primeiro os que têm as palavras inteiras, depois os que têm palavras
 * começadas assim, cada grupo na ordem do índice, que é a alfabética. Quem procura "gol" quer a companhia antes de "Golden".
 * Um número também vale como começo do CNPJ, com ou sem pontuação.
 */
export function procurarFornecedores(fornecedores: FornecedorNaBusca[], textos: string[], busca: string): number[] {
  const termos = palavras(busca).trim().split(' ');
  if (termos.join('').length < MINIMO_DA_BUSCA) {
    return [];
  }
  const cnpj = /^[\d./\s-]+$/.test(busca) ? busca.replace(/\D/g, '').slice(0, 8) : null;
  const inteiras: number[] = [];
  const comecos: number[] = [];
  textos.forEach((texto, i) => {
    if (termos.every((t) => texto.includes(` ${t} `)) || fornecedores[i].raiz === cnpj) {
      inteiras.push(i);
    } else if (termos.every((t) => texto.includes(` ${t}`)) || (cnpj && fornecedores[i].raiz.startsWith(cnpj))) {
      comecos.push(i);
    }
  });
  return [...inteiras, ...comecos];
}

/** O que uma pessoa registrou com o fornecedor em uma casa, somados os anos. */
export interface LinhaDoFornecedor {
  politico_id: string;
  nome: string;
  fonte_id: string;
  casa: string;
  anos: number[];
  registros: number;
  valor: number;
}

/** Soma em centavos, para não acumular erro. O estorno entra com o sinal da fonte. */
export function somaDosValores(itens: { valor: number }[]): number {
  return itens.reduce((soma, { valor }) => soma + Math.round(valor * 100), 0) / 100;
}

/** Ordem da tela e da planilha: o nome da pessoa e, na mesma pessoa, a casa. Os anos ficam como vêm, do mais novo ao mais antigo. */
function emOrdemAlfabetica(gastos: GastoComFornecedor[], nomes: Map<string, string>, casas: Map<string, string>): GastoComFornecedor[] {
  const { compare } = new Intl.Collator('pt-BR');
  const nome = (g: GastoComFornecedor) => nomes.get(g.politico_id) ?? g.politico_id;
  const casa = (g: GastoComFornecedor) => casas.get(g.fonte_id) ?? g.fonte_id;
  return [...gastos].sort((a, b) => compare(nome(a), nome(b)) || compare(a.politico_id, b.politico_id) || compare(casa(a), casa(b)));
}

/** Uma linha por pessoa e casa, em ordem alfabética. Quem não está no índice fica com o id no lugar do nome. */
export function gastosPorPessoa(gastos: GastoComFornecedor[], nomes: Map<string, string>, casas: Map<string, string>): LinhaDoFornecedor[] {
  const grupos = new Map<string, GastoComFornecedor[]>();
  for (const g of emOrdemAlfabetica(gastos, nomes, casas)) {
    const chave = `${g.politico_id} ${g.fonte_id}`;
    grupos.set(chave, [...(grupos.get(chave) ?? []), g]);
  }
  return [...grupos.values()].map((grupo) => ({
    politico_id: grupo[0].politico_id,
    nome: nomes.get(grupo[0].politico_id) ?? grupo[0].politico_id,
    fonte_id: grupo[0].fonte_id,
    casa: casas.get(grupo[0].fonte_id) ?? grupo[0].fonte_id,
    anos: grupo.map((g) => g.ano),
    registros: grupo.reduce((soma, g) => soma + g.registros, 0),
    valor: somaDosValores(grupo),
  }));
}

/** Uma linha por pessoa, casa e ano, com a fonte de cada soma (ADR-0153). */
export function planilhaDoFornecedor(
  arquivo: string,
  f: Fornecedor,
  gastos: GastoComFornecedor[],
  nomes: Map<string, string>,
  casas: Map<string, string>,
  registros: (g: GastoComFornecedor) => string,
): Planilha {
  return {
    arquivo,
    colunas: [
      ...['Fornecedor', 'Raiz do CNPJ', 'Pessoa', 'Id da pessoa', 'Casa', 'Ano', 'Registros', 'Valor'],
      ...['Fonte', 'Endereço na fonte', 'Capturado em (UTC)', 'Página dos registros'],
    ],
    // Sem a palavra na frente, a planilha lê "02.012.862" como número.
    linhas: emOrdemAlfabetica(gastos, nomes, casas).map((g): Celula[] => [
      ...[f.nome, `CNPJ ${cnpjComPontuacao(f.raiz)}`, nomes.get(g.politico_id), g.politico_id, casas.get(g.fonte_id), g.ano, g.registros, g.valor],
      ...[g.fonte_id, g.url_origem, g.capturado_em, registros(g)],
    ]),
  };
}
