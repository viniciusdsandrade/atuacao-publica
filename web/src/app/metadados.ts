// Título e descrição de cada página (ADR-0165).
// Sem Angular e sem importar outro módulo: o site e o gerador das páginas estáticas (web/paginas) usam as mesmas funções,
// e o título que o servidor entrega é o mesmo que o site escreve depois.
// São modelos fixos preenchidos com dados da fonte. Nenhum texto sobre político é redigido caso a caso.

export const NOME_DO_SITE = 'Atuação Pública';

/** Descrição das páginas sem descrição própria. É a mesma de src/index.html. */
export const DESCRICAO_PADRAO = 'Atividade de políticos brasileiros a partir de fontes oficiais, com proveniência em cada registro.';

export function comSite(titulo: string): string {
  return `${titulo} · ${NOME_DO_SITE}`;
}

/** Títulos das páginas de endereço fixo. A chave é o caminho da rota. */
export const TITULOS = {
  '': comSite('Votos, despesas e emendas de políticos'),
  votacoes: comSite('Votações nominais: como cada parlamentar votou'),
  representantes: comSite('Quem me representa, por município e estado'),
  emendas: comSite('Emendas parlamentares por município'),
  fornecedores: comSite('Fornecedores nas despesas de parlamentares'),
  partidos: comSite('História dos partidos: registro, fusões e mudanças de nome'),
  comparar: comSite('Lado a lado'),
  acompanhados: comSite('Acompanhados'),
  'dados-abertos': comSite('Dados abertos sobre políticos, em CSV e JSON'),
  estado: comSite('Estado das coletas'),
  metodologia: comSite('Metodologia'),
  fontes: comSite('Fontes'),
  'politica-editorial': comSite('Política editorial'),
  contribuir: comSite('Contribuir'),
  'como-funciona': comSite('Como funciona uma votação'),
} as const;

export type PaginaFixa = keyof typeof TITULOS;

/** Descrições das mesmas páginas. Só o gerador usa: no site, a descrição que vale é a do HTML servido. */
export const DESCRICOES: Record<PaginaFixa, string> = {
  '': 'Consulte votos, despesas, emendas, proposições e candidaturas de deputados, senadores, governadores e do Presidente. Dados de fontes oficiais, com fonte e data de captura.',
  votacoes:
    'Votações nominais da Câmara dos Deputados, do Senado e de assembleias legislativas, com a ementa, a contagem e o voto de cada parlamentar.',
  representantes:
    'Quem está no cargo hoje pelo seu município, pelo seu estado e no Congresso: deputados, senadores, governador, prefeito e vereadores.',
  emendas:
    'Quem propôs as emendas individuais ao Orçamento da União que chegaram a cada município ou governo de estado, e quem recebeu o dinheiro.',
  fornecedores:
    'As empresas que aparecem nas despesas dos parlamentares e quem registrou despesa com cada uma, nas casas que publicam o CNPJ.',
  partidos:
    'De onde veio cada partido registrado no TSE: a data do registro, os nomes que já teve, as fusões, as incorporações e as federações.',
  comparar: 'Dois parlamentares da mesma casa, com os mesmos blocos e o período de cada número. O site não ordena nem pontua ninguém.',
  acompanhados: 'As pessoas que você escolheu acompanhar. A lista fica só no seu navegador.',
  'dados-abertos':
    'Arquivos CSV e JSON com os políticos, as votações, as emendas e os fornecedores do site, para baixar e reutilizar. Dados sob licença CC BY 4.0.',
  estado: 'Situação da coleta de cada fonte oficial: data da última execução, coletas concluídas e coletas incompletas.',
  metodologia: 'Como o site coleta, vincula e publica os dados: fontes, cálculos, limites e o que fica fora.',
  fontes: 'As fontes oficiais de cada dado do site, com o endereço, o formato e os limites de cada uma.',
  'politica-editorial': 'Princípios do projeto: apartidário, factual, só fonte oficial e proveniência em cada registro.',
  'como-funciona': 'O que é votação nominal, PEC, medida provisória, urgência, destaque e veto, e quantos votos aprovam cada matéria, com o artigo de cada regra.',
  contribuir: 'Como corrigir um dado, acrescentar um registro manual ou indicar uma fonte. Toda contribuição passa por revisão.',
};

/** "a", "a e b" ou "a, b e c". */
export function enumerar(itens: readonly string[]): string {
  if (itens.length <= 1) {
    return itens.join('');
  }
  return `${itens.slice(0, -1).join(', ')} e ${itens[itens.length - 1]}`;
}

/** Nomes dos blocos de um perfil que têm pelo menos um registro. */
export function blocosComRegistro(blocos: Record<string, { total: number }>): string[] {
  return Object.keys(blocos).filter((nome) => blocos[nome].total > 0);
}

/**
 * Palavra de cada bloco no título do perfil, na ordem em que entram.
 * Ficam fora os blocos do período do mandato sem autoria na fonte (atos e despesas do Executivo):
 * o título não diz que são da pessoa.
 */
const PALAVRAS_DO_TITULO: ReadonlyArray<readonly [bloco: string, palavra: string]> = [
  ['votos', 'votos'],
  ['despesas', 'despesas'],
  ['emendas', 'emendas'],
  ['proposicoes', 'proposições'],
  ['agenda_oficial', 'agenda'],
  ['discursos', 'discursos'],
  ['candidaturas', 'candidaturas'],
  ['mandatos', 'mandatos'],
];

/** Quantas palavras de bloco cabem no título. */
const PALAVRAS_NO_TITULO = 3;

export interface PessoaDoTitulo {
  nome: string;
  partido: string | null;
  uf: string | null;
}

/**
 * Título do perfil: "Nome (PARTIDO-UF): votos, despesas e emendas · Atuação Pública".
 * Entram até três blocos com registro. Sem bloco com registro, fica só o nome.
 */
export function tituloDoPerfil(p: PessoaDoTitulo, comRegistro: readonly string[]): string {
  const palavras: string[] = [];
  for (const [bloco, palavra] of PALAVRAS_DO_TITULO) {
    if (palavras.length < PALAVRAS_NO_TITULO && comRegistro.includes(bloco)) {
      palavras.push(palavra);
    }
  }
  const sigla = [p.partido, p.uf].filter(Boolean).join('-');
  const pessoa = sigla ? `${p.nome} (${sigla})` : p.nome;
  return comSite(palavras.length ? `${pessoa}: ${enumerar(palavras)}` : pessoa);
}

export interface PessoaDaDescricao {
  nome: string;
  /** Rótulo do cargo: "Deputado(a) federal". */
  cargo: string;
  /** "AP", "Campinas (SP)" ou vazio. */
  local: string;
  partido: string | null;
  /** "Em exercício", "Aguardando posse" ou "Fora de exercício". */
  situacao: string;
}

/** Quantas contagens cabem na descrição. */
const CONTAGENS_NA_DESCRICAO = 5;

/**
 * Descrição do perfil: quem é, a situação e quantos registros o site tem em cada bloco.
 * "Nome, Deputado(a) federal, AP, MDB. Em exercício. No site: 2.343 votos e 39 emendas, com fonte oficial e data de captura."
 * Cada contagem já vem escrita: "2.343 votos".
 */
export function descricaoDoPerfil(p: PessoaDaDescricao, contagens: readonly string[]): string {
  const pessoa = [p.nome, p.cargo, p.local, p.partido].filter(Boolean).join(', ');
  const registros = contagens.length
    ? `No site: ${enumerar(contagens.slice(0, CONTAGENS_NA_DESCRICAO))}, com fonte oficial e data de captura.`
    : 'Perfil com fonte oficial e data de captura.';
  return `${pessoa}. ${p.situacao}. ${registros}`;
}

/** Título da lista de eleitos de uma eleição. */
export function tituloDosEleitos(eleicao: string): string {
  return comSite(`Eleitos em ${eleicao}, por cargo, estado e partido`);
}

/** Descrição da lista de eleitos de uma eleição. */
export function descricaoDosEleitos(eleicao: string): string {
  return `Quem foi eleito em ${eleicao}, por qual partido, quando é a posse e o cargo que cada pessoa exerce hoje. Fonte: Tribunal Superior Eleitoral.`;
}

/** Título da página de uma casa legislativa. */
export function tituloDaCasa(nome: string | null | undefined): string {
  return comSite(`${nome ?? 'Casas legislativas'}, por partido`);
}

/** Título da página de um partido. */
export function tituloDoPartido(nome: string | null): string {
  return comSite(nome ? `${nome}: de onde veio` : 'Partido não encontrado');
}

/** Descrição da página de um partido. */
export function descricaoDoPartido(nome: string): string {
  return `${nome}: registro no TSE, nomes que já teve, fusões, incorporações e federação, com a data e o processo de cada decisão.`;
}

/** Descrição da página de uma casa legislativa. A eleição só entra na casa que tem eleitos na lista publicada. */
export function descricaoDaCasa(nome: string, eleicao: string | null): string {
  return `${nome}: quantas pessoas de cada partido exercem o cargo hoje${eleicao ? ` e quantas foram eleitas em ${eleicao}` : ''}, com o nome de quem está no cargo.`;
}
