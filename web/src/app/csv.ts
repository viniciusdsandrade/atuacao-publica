import type { Registro } from './modelo';

// A lista da tela em planilha (ADR-0153).

export type Celula = string | number | boolean | null | undefined | string[];

export interface Planilha {
  arquivo: string;
  colunas: string[];
  linhas: Celula[][];
}

/** Texto que a planilha calcularia como fórmula: "+BRASIL CONSULTORIA", "==---000--". Um sinal sozinho fica como está. */
const FORMULA = /^[=+\-@\t\r]./s;
/** A planilha só lê como data a que tem espaço antes da hora. */
const DATA_COM_HORA = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2}(?::\d{2})?)$/;

function celula(valor: Celula): string {
  if (valor === null || valor === undefined) {
    return '';
  }
  if (typeof valor === 'number') {
    return String(valor).replace('.', ',');
  }
  if (typeof valor === 'boolean') {
    return valor ? 'sim' : 'não';
  }
  const texto = (Array.isArray(valor) ? valor.join('; ') : valor).replace(DATA_COM_HORA, '$1 $2');
  const seguro = FORMULA.test(texto) ? "'" + texto : texto;
  return /[";\r\n]/.test(seguro) ? `"${seguro.replaceAll('"', '""')}"` : seguro;
}

/** CSV para planilha em português: ponto e vírgula, vírgula decimal e a marca que diz que o arquivo é UTF-8. */
export function csv({ colunas, linhas }: Planilha): string {
  return '\uFEFF' + [colunas, ...linhas].map((linha) => linha.map(celula).join(';') + '\r\n').join('');
}

/** Nome de arquivo com o recorte da tela. O que está vazio não entra. */
export function nomeDoArquivo(...partes: string[]): string {
  const nome = partes
    .map((parte) =>
      parte
        .normalize('NFD')
        .replace(/\p{M}/gu, '')
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, '-')
        .replace(/^-|-$/g, ''),
    )
    .filter(Boolean)
    .join('-');
  return `${nome.slice(0, 120)}.csv`;
}

/** Nome de cada campo publicado. Campo sem nome aqui sai com o do JSON. */
const TITULOS: Record<string, string> = {
  acao: 'Ação',
  ano: 'Ano',
  autor_na_fonte: 'Autor na fonte',
  autores: 'Autores',
  autores_total: 'Total de autores',
  categoria: 'Categoria',
  codigo: 'Código',
  data: 'Data',
  data_apresentacao: 'Apresentação',
  descricao: 'Descrição',
  destino: 'Até onde foi',
  documento_numero: 'Número do documento',
  documento_url: 'Endereço do documento',
  ementa: 'Ementa',
  fase: 'Fase',
  fornecedor_cnpj: 'CNPJ do fornecedor',
  fornecedor_nome: 'Fornecedor',
  funcao: 'Função',
  hora: 'Hora',
  id_fonte: 'Id na fonte',
  identificacao: 'Proposição',
  local: 'Local',
  localidade: 'Localidade',
  mes: 'Mês',
  nome: 'Nome',
  norma: 'Norma gerada',
  numero: 'Número',
  objeto: 'O que foi votado',
  ordem_assinatura: 'Ordem da assinatura',
  orgao: 'Órgão',
  orientacao_governo: 'Orientação do governo',
  orientacao_partido: 'Orientação do partido',
  orientacao_partido_bancada: 'Bancada que orientou',
  participantes: 'Participantes',
  partido_na_data: 'Partido na data',
  presenca: 'Presença',
  programa: 'Programa',
  proponente: 'Proponente',
  proposicao: 'Proposição',
  restos_cancelados: 'Restos a pagar cancelados',
  restos_inscritos: 'Restos a pagar inscritos',
  restos_pagos: 'Restos a pagar pagos',
  resumo: 'Resumo oficial',
  situacao: 'Situação',
  subfuncao: 'Subfunção',
  temas: 'Temas',
  texto_oficial: 'Texto oficial',
  tipo: 'Tipo',
  titulo: 'Descrição oficial',
  transcricao_url: 'Transcrição',
  url_texto: 'Inteiro teor',
  valor: 'Valor',
  valor_empenhado: 'Valor empenhado',
  valor_liquidado: 'Valor liquidado',
  valor_pago: 'Valor pago',
  votacao_id: 'Id da votação',
  votacoes: 'Votações nominais',
  voto: 'Voto',
};
const PROVENIENCIA: Record<string, string> = {
  fonte_id: 'Fonte',
  url_origem: 'Endereço na fonte',
  snapshot_url: 'Cópia arquivada',
  capturado_em: 'Capturado em (UTC)',
};

/** Os zeros da frente somem quando a planilha lê o CNPJ como número. */
function comPontuacao(cnpj: string): string {
  return cnpj.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');
}

/** Todos os campos publicados dos registros de um bloco, com a pessoa na frente e a proveniência no fim. */
export function planilhaDeRegistros(arquivo: string, pessoa: { nome: string; id: string }, registros: Registro[]): Planilha {
  const presentes = new Set(registros.flatMap((r) => Object.keys(r)));
  const campos = [...[...presentes].filter((c) => !(c in PROVENIENCIA)), ...Object.keys(PROVENIENCIA).filter((c) => presentes.has(c))];
  return {
    arquivo,
    colunas: ['Pessoa', 'Id da pessoa', ...campos.map((c) => PROVENIENCIA[c] ?? TITULOS[c] ?? c)],
    linhas: registros.map((r) => [
      pessoa.nome,
      pessoa.id,
      ...campos.map((c) => (c === 'fornecedor_cnpj' && typeof r[c] === 'string' ? comPontuacao(r[c]) : (r[c] as Celula))),
    ]),
  };
}
