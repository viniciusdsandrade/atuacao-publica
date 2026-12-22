// Nomes e resumo das coletas (ADR-0130).
// Sem Angular: a página de estado do site e o gerador das páginas estáticas (web/paginas, ADR-0165) usam o mesmo texto.

import type { Execucao } from './modelo';

/** O que cada passo de coleta traz. Os identificadores são os da CLI do ETL (`fetch {fonte}`); os nomes seguem docs/FONTES.md. */
export const NOMES_DAS_COLETAS: Record<string, string> = {
  camara: 'Câmara dos Deputados',
  senado: 'Senado Federal',
  tse: 'Tribunal Superior Eleitoral (TSE)',
  executivo: 'Atos do Executivo federal (API do Senado)',
  sapl: 'Câmara municipal do piloto (SAPL)',
  tcesp: 'Tribunal de Contas do Estado de São Paulo (TCE-SP)',
  cgu: 'Portal da Transparência (cartão e viagens da Presidência)',
  agenda: 'Agenda do Presidente da República (Planalto)',
  contrib: 'Registros manuais revisados (contribuições)',
  alesp: 'Assembleia Legislativa do Estado de São Paulo (ALESP)',
  executivosp: 'Governo do Estado de São Paulo (atos normativos)',
  executivomg: 'Governo do Estado de Minas Gerais (agenda e decretos)',
  executivogo: 'Governo do Estado de Goiás (decretos e despesas)',
  executivoes: 'Governo do Estado do Espírito Santo (agenda)',
  executivors: 'Governo do Estado do Rio Grande do Sul (despesas)',
  executivoba: 'Governo do Estado da Bahia (despesas e decretos)',
  executivope: 'Governo do Estado de Pernambuco (decretos)',
  executivosc: 'Governo do Estado de Santa Catarina (decretos)',
  executivoms: 'Governo do Estado de Mato Grosso do Sul (decretos)',
  executivodf: 'Governo do Distrito Federal (decretos)',
  executivoac: 'Governo do Estado do Acre (decretos)',
  executivopr: 'Governo do Estado do Paraná (decretos)',
  executivose: 'Governo do Estado de Sergipe (decretos)',
  executivorn: 'Governo do Estado do Rio Grande do Norte (decretos)',
  executivoro: 'Governo do Estado de Rondônia (decretos)',
  executivoto: 'Governo do Estado do Tocantins (decretos)',
  executivopi: 'Governo do Estado do Piauí (decretos)',
  almg: 'Assembleia Legislativa do Estado de Minas Gerais (ALMG)',
  alep: 'Assembleia Legislativa do Estado do Paraná (ALEP)',
  alba: 'Assembleia Legislativa do Estado da Bahia (ALBA)',
  alerj: 'Assembleia Legislativa do Estado do Rio de Janeiro (ALERJ)',
  alrs: 'Assembleia Legislativa do Estado do Rio Grande do Sul (ALRS)',
  alece: 'Assembleia Legislativa do Estado do Ceará (ALECE)',
  alesc: 'Assembleia Legislativa do Estado de Santa Catarina (ALESC)',
  alego: 'Assembleia Legislativa do Estado de Goiás (ALEGO)',
  ales: 'Assembleia Legislativa do Estado do Espírito Santo (ALES)',
  alepa: 'Assembleia Legislativa do Estado do Pará (ALEPA)',
  alepe: 'Assembleia Legislativa do Estado de Pernambuco (ALEPE)',
  cldf: 'Câmara Legislativa do Distrito Federal (CLDF)',
  almt: 'Assembleia Legislativa do Estado de Mato Grosso (ALMT)',
  alems: 'Assembleia Legislativa do Estado de Mato Grosso do Sul (ALEMS)',
  alpb: 'Assembleia Legislativa do Estado da Paraíba (ALPB)',
  aleam: 'Assembleia Legislativa do Estado do Amazonas (ALEAM)',
  aleal: 'Assembleia Legislativa do Estado de Alagoas (ALEAL)',
  alero: 'Assembleia Legislativa do Estado de Rondônia (ALERO)',
  alepi: 'Assembleia Legislativa do Estado do Piauí (ALEPI)',
  alrn: 'Assembleia Legislativa do Estado do Rio Grande do Norte (ALRN)',
  aleto: 'Assembleia Legislativa do Estado do Tocantins (ALETO)',
  alese: 'Assembleia Legislativa do Estado de Sergipe (ALESE)',
  alema: 'Assembleia Legislativa do Estado do Maranhão (ALEMA)',
  aleac: 'Assembleia Legislativa do Estado do Acre (ALEAC)',
  alerr: 'Assembleia Legislativa do Estado de Roraima (ALERR)',
  alap: 'Assembleia Legislativa do Estado do Amapá (ALAP)',
  cmsp: 'Câmara Municipal de São Paulo (CMSP)',
  caraguatatuba: 'Câmara Municipal de Caraguatatuba',
  paulinia: 'Câmara Municipal de Paulínia',
};

/** "Das 24 coletas, 17 concluídas, 2 incompletas e 5 com falha." Só entram os estados que aparecem. */
export function resumoDasColetas(fontes: Execucao['fontes']): string {
  const conta = (status: string) => fontes.filter((f) => f.status === status).length;
  const partes: string[] = [];
  const ok = conta('ok');
  const parcial = conta('parcial');
  const falha = conta('falha');
  const semColeta = conta('nao_executada');
  if (ok) {
    partes.push(`${ok} ${ok === 1 ? 'concluída' : 'concluídas'}`);
  }
  if (parcial) {
    partes.push(`${parcial} ${parcial === 1 ? 'incompleta' : 'incompletas'}`);
  }
  if (falha) {
    partes.push(`${falha} com falha`);
  }
  if (semColeta) {
    partes.push(`${semColeta} sem coleta`);
  }
  const lista = partes.length > 1 ? `${partes.slice(0, -1).join(', ')} e ${partes[partes.length - 1]}` : (partes[0] ?? '');
  return `Das ${fontes.length} coletas, ${lista}.`;
}
