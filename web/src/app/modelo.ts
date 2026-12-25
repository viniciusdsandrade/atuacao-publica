// Tipos dos arquivos publicados pelo ETL. Fonte da verdade: schemas/*.schema.json.

export interface FonteUsada {
  fonte_id: string;
  url_origem: string;
  capturado_em: string;
}

export interface Proveniencia extends FonteUsada {
  snapshot_url?: string;
  contribuidor?: string;
}

export interface EntradaIndice {
  id: string;
  nome: string;
  cargo: string;
  esfera: string;
  ente: string;
  uf: string | null;
  partido: string | null;
  situacao: string | null;
  em_exercicio: boolean;
  foto_url: string | null;
}

export interface Indice {
  gerado_em: string;
  total: number;
  politicos: EntradaIndice[];
  aliases: Record<string, string>;
}

export interface ArquivoAnual {
  ano: number;
  caminho: string;
  total: number;
}

export interface Bloco<T = Registro> {
  fontes: FonteUsada[];
  atualizado_em: string | null;
  desatualizado: boolean;
  total: number;
  por_tipo?: Record<string, number>;
  arquivos?: ArquivoAnual[];
  arquivo_completo?: string;
  registros?: T[];
  recentes?: T[];
  valor_total?: number;
  por_mes?: DespesaAgregada[];
  por_categoria?: DespesaAgregada[];
  por_ano?: EmendaPorAno[];
  /** Só no bloco de emendas: dão o nome dos arquivos em emendas/autores. */
  codigos_de_autor?: string[];
  /** Só no bloco de emendas: empenhos de emendas de comissão e de relator que a pessoa apoiou (ADR-0186). */
  apoios?: { desde_2024: number; ate_2023: number; retirados: number };
}

/** Soma dos valores das emendas de um ano do orçamento (ADR-0030). */
export interface EmendaPorAno extends Proveniencia {
  ano: number;
  quantidade: number;
  valor_empenhado: number;
  valor_liquidado: number;
  valor_pago: number;
  restos_inscritos: number;
  restos_cancelados: number;
  restos_pagos: number;
}

export type Registro = Proveniencia & Record<string, unknown>;

export interface DespesaAgregada extends Proveniencia {
  ano: number;
  mes: number | null;
  categoria: string | null;
  valor: number;
  quantidade: number;
}

/** Soma de uma categoria da prestação de contas (ADR-0032). */
export interface SomaDeCampanha {
  categoria: string;
  valor: number;
  quantidade: number;
}

export interface FornecedorDeCampanha {
  nome: string | null;
  cnpj: string;
  valor: number;
  quantidade: number;
}

/** Receitas ou despesas contratadas de uma candidatura, como publicadas no bloco financiamento_campanha. */
export interface ContasDeCampanha extends Proveniencia {
  eleicao: number;
  cargo: string;
  tipo: 'receitas' | 'despesas contratadas';
  total: number;
  quantidade: number;
  por_fonte?: SomaDeCampanha[];
  por_origem?: SomaDeCampanha[];
  por_tipo?: SomaDeCampanha[];
  maiores_fornecedores?: FornecedorDeCampanha[];
}

/** Rede social ou site declarado ao TSE no registro da candidatura (ADR-0031). */
export interface RedeDeclarada extends Proveniencia {
  rede: string;
  url: string;
}

export interface LinkOficial extends Proveniencia {
  rotulo: string;
  url: string;
}

export interface Perfil {
  id: string;
  nome: string;
  cargo_atual: string;
  esfera: string;
  ente: string;
  uf: string | null;
  partido_atual: string | null;
  situacao: string | null;
  em_exercicio: boolean;
  foto_url: string | null;
  ids_externos: Record<string, unknown>;
  links_oficiais: LinkOficial[];
  atualizado_em: string;
  blocos: Record<string, Bloco>;
  /** Caminho de politicos/{id}/custo.json.gz, quando há dado (ADR-0192). */
  custo_do_mandato?: string;
}

/** Um ano do que uma casa publica sobre o custo do mandato. */
export interface AnoDoCusto {
  casa: 'camara' | 'senado';
  ano: number;
  verba_de_gabinete?: { mes: number; valor: number }[];
  pessoas_no_gabinete?: number;
  pessoas_nos_escritorios?: number;
  auxilio_moradia?: string | null;
  imovel_funcional?: string | null;
  outros_gastos?: { item: string; valor: number }[];
  fonte_id: string;
  url_origem: string;
  capturado_em: string;
}

/** politicos/{id}/custo.json.gz */
export interface CustoDoMandato {
  id: string;
  gerado_em: string;
  anos: AnoDoCusto[];
}

export interface Detalhe {
  politico_id: string;
  tipo: string;
  ano: number | null;
  gerado_em: string;
  registros: Registro[];
}

/** fornecedores/index.json.gz: empresas com CNPJ nas despesas, em ordem alfabética, para a busca (ADR-0156). */
export interface IndiceDeFornecedores {
  gerado_em: string;
  total: number;
  casas: CasaComFornecedores[];
  fornecedores: FornecedorNaBusca[];
}

/** Casa em que a fonte publica o CNPJ do fornecedor. */
export interface CasaComFornecedores {
  fonte_id: string;
  nome: string;
  esfera: string;
  ente: string;
  /** Primeiro ano com registro. */
  inicio: number;
  registros: number;
  capturado_em: string;
}

export interface FornecedorNaBusca {
  /** Oito primeiros dígitos do CNPJ, iguais na matriz e nas filiais. */
  raiz: string;
  /** A grafia mais frequente. null quando a fonte só dá o CNPJ. */
  nome: string | null;
  outros_nomes?: string[];
  pessoas: number;
}

/** fornecedores/{três primeiros dígitos da raiz}.json.gz */
export interface ArquivoDeFornecedores {
  prefixo: string;
  gerado_em: string;
  fornecedores: Fornecedor[];
}

export interface Fornecedor {
  raiz: string;
  nome: string | null;
  outros_nomes?: string[];
  cnpjs: string[];
  gastos: GastoComFornecedor[];
}

/** Soma do que uma pessoa registrou com o fornecedor em um ano, em uma casa. */
export interface GastoComFornecedor extends Proveniencia {
  politico_id: string;
  ano: number;
  registros: number;
  valor: number;
}

/** emendas/index.json.gz: os lugares que receberam emenda individual, para a busca (ADR-0159). */
export interface IndiceDeEmendas extends Proveniencia {
  gerado_em: string;
  total: number;
  anos: CoberturaDasEmendas[];
  /** Os governos de estado e, depois, os municípios em ordem alfabética. */
  lugares: LugarNaBusca[];
}

/** Quanto do dinheiro de um orçamento a fonte deixa ligar a um lugar. */
export interface CoberturaDasEmendas {
  ano: number;
  pago: number;
  recebido: number;
  com_lugar: number;
  pelo_banco: number;
}

/** Um município ou o governo de um estado. */
export interface Lugar {
  /** "sp-lins", ou só "sp" no governo do estado. */
  id: string;
  uf: string;
  municipio: string | null;
  /** Quando a fonte chama o município por outro nome. */
  nome_na_fonte?: string;
}

export interface LugarNaBusca extends Lugar {
  /** Emendas individuais. */
  emendas: number;
  autores: number;
  /** Empenhos de emendas de comissão e de relator com apoio informado. */
  apoiadas?: number;
  /** Emendas de bancada estadual pagas ao lugar. */
  bancada?: number;
}

/** emendas/lugares/{id}.json.gz */
export interface EmendasDoLugar extends Lugar, Proveniencia {
  gerado_em: string;
  pagamentos: PagamentoDeEmenda[];
  fontes_dos_apoios?: FonteDoAno[];
  apoiadas?: EmpenhoApoiado[];
  /** Emendas de bancada estadual, com a mesma forma das individuais e à parte delas (ADR-0187). */
  bancada?: PagamentoDeEmenda[];
}

/** emendas/coletivas.json.gz (ADR-0187) */
export interface EmendasColetivas extends Proveniencia {
  gerado_em: string;
  linhas: EmendaColetiva[];
}

/** O que um autor coletivo teve num orçamento. */
export interface EmendaColetiva {
  tipo: 'bancada' | 'comissao' | 'relator';
  codigo: string | null;
  nome: string | null;
  ano: number;
  emendas: number;
  empenhado: number;
  pago: number;
  restos_pagos: number;
}

/** emendas/apoios/{id da pessoa}.json.gz (ADR-0186) */
export interface EmendasApoiadas {
  politico_id: string;
  gerado_em: string;
  fontes: FonteDoAno[];
  empenhos: EmpenhoApoiado[];
}

/** O arquivo dos apoios é um por orçamento. */
export interface FonteDoAno extends Proveniencia {
  ano: number;
}

/** Empenho de emenda de comissão ou de relator, com quem apoiou. O valor é o do empenho inteiro. */
export interface EmpenhoApoiado {
  empenho: string;
  codigo: string;
  ano: number;
  /** RP8 é emenda de comissão. RP9 é emenda de relator. */
  tipo: 'RP8' | 'RP9';
  autor: string | null;
  orgao: string | null;
  acao: string | null;
  recebedor_cnpj: string | null;
  recebedor_nome: string | null;
  lugar: string | null;
  entidade: boolean;
  empenhado: number;
  /** Não é descontado do empenhado: na fonte, chega a ser maior. */
  cancelado: number;
  pago: number;
  apoiadores: Apoiador[];
}

export interface Apoiador {
  politico_id: string | null;
  /** Só quando a pessoa não tem perfil no site. */
  nome: string | null;
  /** Dia do registro, que pode ser anos depois da emenda. */
  informado_em: string | null;
  retirado: boolean;
}

/** O que um CNPJ do lugar recebeu de uma emenda, somados os meses. */
export interface PagamentoDeEmenda {
  codigo: string;
  /** Do orçamento, não do pagamento. */
  ano: number;
  politico_id: string | null;
  /** Só quando quem propôs não tem perfil no site. */
  autor: string | null;
  tipo: string;
  funcao: string | null;
  recebedor_cnpj: string;
  recebedor_nome: string | null;
  /** Entidade com sede no município. As outras linhas são do governo. */
  entidade: boolean;
  valor: number;
  ultimo_pagamento: string;
}

/** emendas/autores/{código do autor}.json.gz */
export interface EmendasDoAutor extends Proveniencia {
  autor: string;
  politico_id: string | null;
  nome: string;
  gerado_em: string;
  emendas: EmendaIndividual[];
}

export interface EmendaIndividual {
  codigo: string;
  ano: number;
  numero: string | null;
  autor_na_fonte: string | null;
  partes: ParteDaEmenda[];
  recebedores: RecebedorDeEmenda[];
  /** Pessoas e empresários individuais, sem nome. */
  pessoas?: { quantidade: number; valor: number };
  sem_cnpj?: number;
}

/** Uma linha da fonte: a mesma emenda pode estar em mais de uma ação do orçamento. */
export interface ParteDaEmenda {
  tipo: string | null;
  localidade: string | null;
  funcao: string | null;
  subfuncao: string | null;
  programa: string | null;
  acao: string | null;
  valor_empenhado: number | null;
  valor_liquidado: number | null;
  valor_pago: number | null;
  restos_inscritos: number | null;
  restos_cancelados: number | null;
  restos_pagos: number | null;
}

export interface RecebedorDeEmenda {
  /** null no órgão federal. */
  cnpj: string | null;
  nome: string | null;
  natureza: string | null;
  municipio: string | null;
  uf: string | null;
  /** Id do lugar, quando quem recebeu é governo de estado, governo municipal ou entidade. */
  lugar: string | null;
  valor: number;
  ultimo_pagamento: string;
}

/** votacoes/index.json: casas com votação nominal publicada e os anos de cada uma (ADR-0143). */
export interface IndiceDeVotacoes {
  gerado_em: string;
  total: number;
  casas: CasaComVotacoes[];
}

export interface CasaComVotacoes {
  casa: string;
  nome: string;
  esfera: string;
  ente: string;
  total: number;
  /** Quantas das votações trazem a ementa da matéria (ADR-0150). */
  ementas: number;
  /** Quantas trazem o tema da matéria (ADR-0154). */
  temas: number;
  /** Em quantas a descrição diz o que foi votado (ADR-0182). */
  objetos: number;
  anos: ArquivoAnual[];
}

export interface CabecalhoDeVotacao {
  id: string;
  data: string;
  orgao: string | null;
  proposicao: string | null;
  descricao: string | null;
  por_voto: Record<string, number>;
  total: number;
}

/** O que foi posto em votação, na classificação do site pela descrição da fonte (ADR-0182). */
export type ObjetoDaVotacao = 'texto' | 'parte' | 'requerimento' | 'parecer' | 'indicacao' | 'outro';

export interface VotacaoNaLista extends CabecalhoDeVotacao {
  /** Só quando a descrição da Câmara ou do Senado diz o que foi votado. */
  objeto?: ObjetoDaVotacao;
  /** Da matéria votada. null quando a fonte não a publica. */
  ementa: string | null;
  /** Só na votação de matéria que a casa classifica por tema (ADR-0154). */
  temas?: string[];
  /** O id da matéria na fonte (ADR-0155). Só quando a votação traz a matéria. */
  materia_id?: string;
  /** Nomes, na ordem da fonte. Só quando o site tem a autoria. */
  autores?: string[];
}

/** O que foi votado, do que trata a matéria e de quem ela é, para quem só tem o voto. */
export type MateriaDaVotacao = Pick<VotacaoNaLista, 'objeto' | 'ementa' | 'temas' | 'autores'>;

/** votacoes/{casa}-{ano}.json.gz: as votações de uma casa em um ano, da mais nova para a mais antiga. */
export interface ListaDeVotacoes {
  casa: string;
  ano: number;
  gerado_em: string;
  votacoes: VotacaoNaLista[];
}

export interface VotoNaVotacao {
  politico_id: string;
  nome: string;
  uf?: string;
  partido: string | null;
  voto: string | null;
  texto?: string;
  url_origem?: string;
}

/** Uma bancada na votação (ADR-0146). `partidos` só vem no bloco parlamentar com a composição conhecida. */
export interface Bancada {
  bancada: string;
  orientacao: string | null;
  partidos?: string[];
}

/** Matéria votada (ADR-0150): do que ela trata, e não o que foi decidido. */
export interface Materia {
  id_fonte: string;
  ementa: string;
  fonte_id: string;
  url_origem: string;
  capturado_em: string;
}

/** Temas da matéria votada, com os nomes que a casa usa (ADR-0154). */
export interface TemasDaMateria {
  nomes: string[];
  fonte_id: string;
  url_origem: string;
  capturado_em: string;
}

/** Quem propôs a matéria votada (ADR-0155). `politico_id` só vem para quem tem perfil no site. */
export interface Autoria {
  autores: { nome: string; politico_id?: string }[];
  /** Quantos assinam em apoio, sem propor. */
  apoiadores: number;
  fonte_id: string;
  url_origem: string;
  capturado_em: string;
}

/** votacoes/{casa}/{arquivo}.json.gz: uma votação com o voto de cada pessoa com perfil no site. */
export interface Votacao extends CabecalhoDeVotacao {
  casa: string;
  /** null quando a descrição não diz o que foi votado ou a casa não é federal. */
  objeto: ObjetoDaVotacao | null;
  materia: Materia | null;
  /** null quando a fonte não classifica a matéria. */
  temas: TemasDaMateria | null;
  /** null quando a fonte não diz de quem é a matéria ou o site não a coleta. */
  autoria: Autoria | null;
  /** Votações nominais da matéria na casa, com esta. */
  votacoes_da_materia: number;
  orientacao_governo: string | null;
  orientacoes: { partido: string; orientacao: string; bancada: string | null }[];
  bancadas: Bancada[];
  votos: VotoNaVotacao[];
  /** Discursos do dia cujo resumo cita a matéria (ADR-0189). */
  falas?: FalaNaVotacao[];
  fonte_id: string;
  url_origem: string | null;
  capturado_em: string;
  gerado_em: string;
}

export interface FalaNaVotacao {
  politico_id: string;
  nome: string;
  partido: string | null;
  /** null quando a pessoa não está na votação. */
  voto: string | null;
  data: string;
  tipo: string | null;
  resumo: string;
  transcricao_url: string | null;
  url_origem: string;
}

/** O que o site tem de cada casa e de que anos (casas.json, ADR-0191). Sem "de" e "ate": há registro, sem data. */
export interface CoberturaDasCasas {
  gerado_em: string;
  casas: { nome: string; esfera: string; ente: string | null; blocos: Record<string, { de?: number; ate?: number } | undefined> }[];
}

export interface Eleito {
  politico_id: string;
  nome: string;
  /** Cargo, UF e partido da candidatura. A chapa presidencial não tem UF. */
  cargo: string;
  uf: string | null;
  partido: string;
  resultado: string;
  posse: string;
  /** Cargo em exercício na data da publicação, quando o site conhece algum. */
  hoje: { cargo: string; ente: string; uf: string | null } | null;
}

export interface DisputaSemResultado {
  cargo: string;
  uf: string | null;
  candidaturas: number;
}

/** eleitos/{ano}.json: os eleitos de uma eleição geral que têm perfil no site, em ordem alfabética (ADR-0145). */
export interface ListaDeEleitos {
  eleicao: number;
  total: number;
  fonte_id: string;
  url_origem: string;
  capturado_em: string;
  gerado_em: string;
  sem_resultado: DisputaSemResultado[];
  eleitos: Eleito[];
}

export interface Fonte {
  id: string;
  nome: string;
  orgao: string;
  nivel_confianca: string;
  url_base: string;
  status: string;
  validado_em: string | null;
}

export interface Execucao {
  projeto: { nome: string; versao: string; repositorio_url: string | null };
  iniciado_em: string;
  terminado_em: string;
  fontes: {
    fonte: string;
    status: string;
    ultima_coleta_ok: string | null;
    mensagem: string | null;
    parcial_desde?: string | null;
  }[];
  publicados: number;
}
