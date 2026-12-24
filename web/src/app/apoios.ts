import type { Celula, Planilha } from './csv';
import type { Apoiador, EmpenhoApoiado, FonteDoAno } from './modelo';

// Regras do apoio a emendas de comissão e de relator (ADR-0186).

/**
 * Nome por extenso das comissões, pelo código do autor na fonte, que abrevia e corta: "COM. DE PREVI., ASSIS. SOCI, INFAN.".
 * Quem não está aqui sai como a fonte escreve.
 */
const COMISSOES: Record<string, string> = {
  '-99': 'Relator-geral, lançado como comissão na fonte',
  '5001': 'Comissão de Segurança Pública e Combate ao Crime Organizado',
  '5003': 'Comissão de Meio Ambiente e Desenvolvimento Sustentável',
  '5004': 'Comissão de Cultura',
  '5005': 'Comissão de Educação',
  '5006': 'Comissão do Esporte',
  '5007': 'Comissão de Turismo',
  '5008': 'Comissão de Defesa dos Direitos das Pessoas com Deficiência',
  '5009': 'Comissão Mista Permanente sobre Mudanças Climáticas',
  '5010': 'Comissão de Agricultura, Pecuária, Abastecimento e Desenvolvimento Rural',
  '5011': 'Comissão de Ciência e Tecnologia, Comunicação e Informática',
  '5012': 'Comissão de Constituição e Justiça e de Cidadania',
  '5013': 'Comissão de Defesa do Consumidor',
  '5015': 'Comissão de Desenvolvimento Econômico, Indústria e Comércio',
  '5017': 'Comissão de Finanças e Tributação',
  '5018': 'Comissão de Minas e Energia',
  '5020': 'Comissão de Relações Exteriores e de Defesa Nacional',
  '5021': 'Comissão de Seguridade Social e Família',
  '5022': 'Comissão de Trabalho, de Administração e Serviço Público',
  '5023': 'Comissão de Desenvolvimento Urbano',
  '5024': 'Comissão de Viação e Transportes',
  '5027': 'Comissão Mista de Controle das Atividades de Inteligência',
  '5029': 'Comissão Senado do Futuro',
  '5030': 'Comissão de Direitos Humanos e Minorias',
  '5031': 'Comissão de Fiscalização Financeira e Controle',
  '5033': 'Comissão de Integração Nacional, Desenvolvimento Regional e da Amazônia',
  '5034': 'Comissão de Legislação Participativa',
  '5035': 'Comissão de Transparência, Governança, Fiscalização e Controle e Defesa do Consumidor',
  '5036': 'Comissão de Defesa dos Direitos da Mulher',
  '5037': 'Comissão de Defesa dos Direitos da Pessoa Idosa',
  '5038': 'Comissão Mista Permanente sobre Migrações Internacionais e Refugiados',
  '5039': 'Comissão de Segurança Pública',
  '5041': 'Comissão de Saúde',
  '5042': 'Comissão de Comunicação',
  '5047': 'Comissão de Direitos Humanos, Minorias e Igualdade',
  '5048': 'Comissão de Integração Nacional e Desenvolvimento Regional',
  '5049': 'Comissão de Previdência, Assistência Social, Infância, Adolescência e Família',
  '5051': 'Comissão de Comunicação e Direito Digital',
  '5052': 'Comissão de Defesa da Democracia',
  '6000': 'Comissão Mista de Planos, Orçamentos Públicos e Fiscalização',
  '6001': 'Comissão de Serviços de Infraestrutura',
  '6002': 'Comissão de Relações Exteriores e Defesa Nacional',
  '6003': 'Comissão de Constituição, Justiça e Cidadania',
  '6004': 'Comissão de Educação, Cultura e Esporte',
  '6005': 'Comissão de Assuntos Econômicos',
  '6006': 'Comissão de Assuntos Sociais',
  '6008': 'Comissão de Meio Ambiente',
  '6009': 'Comissão de Direitos Humanos e Legislação Participativa',
  '6011': 'Comissão de Desenvolvimento Regional e Turismo',
  '6012': 'Comissão de Agricultura e Reforma Agrária',
  '6013': 'Comissão de Ciência, Tecnologia, Inovação, Comunicação e Informática',
  '6014': 'Comissão Mista de Combate à Violência contra a Mulher',
};

/**
 * Até este orçamento, o apoio é o ofício em que o parlamentar diz ao Congresso que a emenda conta com o seu apoio "para a
 * continuidade da execução". Foi informado em 2025 e 2026, também por quem não tinha mandato na época. Depois, é de quem solicita.
 */
const ULTIMO_ANO_DE_CONTINUIDADE = 2023;

export function paraContinuar(e: Pick<EmpenhoApoiado, 'ano'>): boolean {
  return e.ano <= ULTIMO_ANO_DE_CONTINUIDADE;
}

export function nomeDaComissao(codigo: string | null, naFonte: string | null): string {
  return COMISSOES[codigo ?? ''] ?? naFonte ?? 'Comissão não informada na fonte';
}

/** De quem é a emenda: "Comissão de Saúde" ou "Relator-geral do Orçamento". */
export function autorDoEmpenho(e: Pick<EmpenhoApoiado, 'tipo' | 'codigo' | 'autor'>): string {
  if (e.tipo === 'RP9') {
    return 'Relator-geral do Orçamento';
  }
  return nomeDaComissao(e.codigo.slice(4, 8), e.autor);
}

export type ApoiadorComNome = Apoiador & { quem: string };

export interface LinhaDeApoio extends EmpenhoApoiado {
  /** Quem apoiou, em ordem alfabética. Na página de uma pessoa, só as outras. */
  outros: ApoiadorComNome[];
  /** A pessoa da página apoiou e depois retirou. */
  retirado: boolean;
  /** Dia em que o apoio da pessoa da página foi informado. */
  informadoEm: string | null;
}

const { compare } = new Intl.Collator('pt-BR');

/** Do orçamento mais novo para o mais antigo e, no ano, em ordem alfabética de quem recebe. Quem não está no índice fica com o id. */
export function linhasDeApoio(empenhos: readonly EmpenhoApoiado[], nomes: ReadonlyMap<string, string>, pessoa: string | null): LinhaDeApoio[] {
  return empenhos
    .map((e) => ({
      ...e,
      informadoEm: (pessoa !== null && e.apoiadores.find((a) => a.politico_id === pessoa)?.informado_em) || null,
      outros: e.apoiadores
        .filter((a) => pessoa === null || a.politico_id !== pessoa)
        .map((a) => ({ ...a, quem: a.nome ?? nomes.get(a.politico_id ?? '') ?? a.politico_id ?? '' }))
        .sort((a, b) => compare(a.quem, b.quem)),
      retirado: pessoa !== null && e.apoiadores.some((a) => a.politico_id === pessoa && a.retirado),
    }))
    .sort((a, b) => b.ano - a.ano || compare(a.recebedor_nome ?? '', b.recebedor_nome ?? '') || compare(a.empenho, b.empenho));
}

export interface ResumoDosApoios {
  empenhos: number;
  retirados: number;
  /** Pago nos empenhos sem outro apoio de pé. */
  pagoSozinho: number;
  /** Pago nos empenhos com outros apoiadores, com o valor inteiro. */
  pagoComOutros: number;
  /** Pessoas diferentes que apoiaram. */
  apoiadores: number;
}

/**
 * Contas da lista. A fonte não divide o valor entre os apoiadores: o do empenho com vários fica à parte, inteiro. O empenho em
 * que a pessoa retirou o apoio só entra na contagem dos retirados.
 */
export function resumoDosApoios(linhas: readonly LinhaDeApoio[]): ResumoDosApoios {
  const dePe = linhas.filter((l) => !l.retirado);
  const soma = (lista: readonly LinhaDeApoio[]) => lista.reduce((total, l) => total + Math.round(l.pago * 100), 0) / 100;
  const comOutros = (l: LinhaDeApoio) => l.outros.some((a) => !a.retirado);
  return {
    empenhos: dePe.length,
    retirados: linhas.length - dePe.length,
    pagoSozinho: soma(dePe.filter((l) => !comOutros(l))),
    pagoComOutros: soma(dePe.filter(comOutros)),
    apoiadores: new Set(dePe.flatMap((l) => l.outros.filter((a) => !a.retirado).map((a) => a.politico_id ?? a.quem))).size,
  };
}

export interface ParteDosApoios extends ResumoDosApoios {
  rotulo: string;
}

/** As contas da pessoa, sem juntar o apoio de quem solicita com o apoio dado anos depois para continuar a execução. */
export function partesDosApoios(linhas: readonly LinhaDeApoio[]): ParteDosApoios[] {
  return [
    { rotulo: 'Orçamentos de 2024 em diante', ...resumoDosApoios(linhas.filter((l) => !paraContinuar(l))) },
    { rotulo: 'Orçamentos de 2020 a 2023, para continuar a execução', ...resumoDosApoios(linhas.filter(paraContinuar)) },
  ].filter((parte) => parte.empenhos > 0);
}

export function planilhaDosApoios(arquivo: string, linhas: readonly LinhaDeApoio[], fontes: readonly FonteDoAno[], pessoa: string | null, cnpj: (cnpj: string) => string): Planilha {
  const doAno = new Map(fontes.map((f) => [f.ano, f]));
  const quem = (retirado: boolean) => (l: LinhaDeApoio) => l.outros.filter((a) => a.retirado === retirado).map((a) => a.quem);
  return {
    arquivo,
    colunas: [
      ...['Empenho', 'Emenda', 'Ano do orçamento', 'Tipo', 'Apoio para continuar a execução', 'De quem é a emenda', 'Órgão', 'Ação', 'Quem recebe', 'CNPJ', 'É entidade'],
      ...['Empenhado', 'Cancelado', 'Pago', pessoa === null ? 'Quem apoiou' : 'Outros apoiadores', 'Apoios retirados'],
      ...(pessoa === null ? [] : ['Apoio informado em', `${pessoa} retirou o apoio`]),
      ...['Fonte', 'Endereço na fonte', 'Capturado em (UTC)'],
    ],
    linhas: linhas.map((l): Celula[] => {
      const fonte = doAno.get(l.ano);
      return [
        ...[l.empenho, `Emenda ${l.codigo}`, l.ano, l.tipo === 'RP8' ? 'Comissão' : 'Relator', paraContinuar(l), autorDoEmpenho(l), l.orgao, l.acao, l.recebedor_nome],
        ...[l.recebedor_cnpj && cnpj(l.recebedor_cnpj), l.entidade, l.empenhado, l.cancelado, l.pago, quem(false)(l), quem(true)(l)],
        ...(pessoa === null ? [] : [l.informadoEm, l.retirado]),
        ...[fonte?.fonte_id, fonte?.url_origem, fonte?.capturado_em],
      ];
    }),
  };
}
