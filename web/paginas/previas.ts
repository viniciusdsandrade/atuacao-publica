// Páginas curtas das votações, dos lugares e dos votos de cada pessoa (ADR-0188). Sem um arquivo, o endereço responde 404 e o
// link colado numa conversa não mostra o que é. Cada página leva só título, descrição e um resumo: são dezenas de milhares.

import { comSite } from '../src/app/metadados.ts';
import type { CasaComVotacoes, Lugar, LugarNaBusca, Perfil, VotacaoNaLista } from '../src/app/modelo.ts';
import { nomeDoRepresentado, quemRepresenta } from '../src/app/representantes.ts';
import { data, inteiro, nomeDoEnte, nomeDoLugar } from '../src/app/rotulos.ts';
import type { Pagina } from './casca.ts';
import { link } from './casca.ts';
import { plural } from './conteudo.ts';
import { html } from './html.ts';

/** Casa e identificador viram pastas e nome de arquivo. */
export const CASA_VALIDA = /^[a-z0-9-]+$/;
/** O identificador da Alesp traz "_" e "=". */
export const VOTACAO_VALIDA = /^[A-Za-z0-9_=-]+$/;
export const LUGAR_VALIDO = /^[a-z]{2}(-[a-z0-9]+)*$/;

/** Tamanho da descrição da fonte: o que passa disso os aplicativos cortam. */
const LIMITE_DA_DESCRICAO = 220;

function curta(caminho: string, titulo: string, descricao: string, modificado: string | null): Pagina {
  return {
    caminho,
    titulo: comSite(titulo),
    descricao,
    indexar: true,
    curta: true,
    modificado,
    conteudo: html`<div class="doc-artigo prosa"><h1>${titulo}</h1><p>${descricao}</p><p><a href="${link('')}">Atuação Pública</a></p></div>`,
  };
}

function cortar(texto: string): string {
  const limpo = texto.replace(/\s+/g, ' ').trim();
  if (limpo.length <= LIMITE_DA_DESCRICAO) {
    return limpo;
  }
  const corte = limpo.slice(0, LIMITE_DA_DESCRICAO);
  return `${corte.slice(0, corte.lastIndexOf(' ') > 0 ? corte.lastIndexOf(' ') : corte.length)}…`;
}

/** A descrição da fonte e, sem ela, a contagem de Sim, Não e Abstenção. */
function resumoDoVoto(v: VotacaoNaLista): string {
  if (v.descricao) {
    const texto = cortar(v.descricao);
    return /[.!?…]$/.test(texto) ? texto : `${texto}.`;
  }
  const contagem = ['Sim', 'Não', 'Abstenção'].filter((voto) => v.por_voto[voto]).map((voto) => `${voto}: ${inteiro(v.por_voto[voto])}`);
  return contagem.length ? `${contagem.join('; ')}.` : '';
}

export function paginaDeVotacao(casa: Pick<CasaComVotacoes, 'casa' | 'nome'>, v: VotacaoNaLista): Pagina {
  const titulo = `${v.proposicao ?? `Votação de ${data(v.data)}`} · ${casa.nome}`;
  const descricao = [`Votação de ${data(v.data)}.`, resumoDoVoto(v), 'Veja como cada parlamentar votou.'].filter(Boolean).join(' ');
  return curta(`votacao/${casa.casa}/${v.id}`, titulo, descricao, v.data.slice(0, 10));
}

export function paginaDoMunicipioRepresentado(lugar: Lugar, politicos: Parameters<typeof quemRepresenta>[1], modificado: string | null): Pagina {
  const nome = nomeDoRepresentado(lugar, nomeDoLugar(lugar));
  const doMunicipio = quemRepresenta(lugar, politicos, nomeDoEnte).municipio?.some((g) => g.pessoas.length > 0);
  const assembleia = lugar.uf === 'DF' ? 'deputados distritais' : 'deputados estaduais';
  const descricao = `Quem está no cargo por ${nome}: ${doMunicipio ? 'prefeito, vereadores, ' : ''}governador, ${assembleia}, deputados federais e senadores. Com fonte oficial e data.`;
  return curta(`representantes/${lugar.id}`, `Quem representa ${nome}`, descricao, modificado);
}

export function paginaDeEmendasDoLugar(lugar: LugarNaBusca, modificado: string | null): Pagina {
  const nome = nomeDoLugar(lugar);
  const individuais = lugar.emendas
    ? `${plural(lugar.emendas, 'emenda individual', 'emendas individuais')} de ${plural(lugar.autores, 'autor', 'autores')} ao Orçamento da União desde 2019`
    : 'Emendas ao Orçamento da União desde 2019';
  const bancada = lugar.bancada ? ` e ${inteiro(lugar.bancada)} de bancada estadual` : '';
  return curta(`emendas/${lugar.id}`, `${nome} · Emendas por município`, `${individuais}${bancada}, com quem propôs e quem recebeu.`, modificado);
}

export function paginaDasColetivas(modificado: string | null): Pagina {
  const descricao = 'O que é cada tipo de emenda sem um parlamentar como autor e quanto teve cada bancada e cada comissão no Orçamento da União, desde 2019.';
  return curta('emendas/coletivas', 'Emendas de bancada, de comissão e de relator', descricao, modificado);
}

/** As emendas de comissão e de relator que uma pessoa apoiou, ou null quando não há apoio. */
export function paginaDosApoios(perfil: Perfil): Pagina | null {
  const emendas = perfil.blocos['emendas'];
  const apoios = emendas?.apoios;
  if (!apoios || apoios.desde_2024 + apoios.ate_2023 === 0) {
    return null;
  }
  const descricao = `Empenhos de emendas ao Orçamento da União que ${perfil.nome} apoiou, segundo o Congresso Nacional, e quem recebe. Apoiar não é ser autor.`;
  return curta(`politico/${perfil.id}/emendas-apoiadas`, `Emendas de comissão e de relator · ${perfil.nome}`, descricao, emendas.atualizado_em?.slice(0, 10) ?? null);
}

/** O custo do mandato de uma pessoa, ou null quando nenhuma casa publica o dado dela. */
export function paginaDoCusto(perfil: Perfil): Pagina | null {
  if (!perfil.custo_do_mandato) {
    return null;
  }
  const descricao = `O que a Câmara e o Senado publicam sobre o mandato de ${perfil.nome} além da cota parlamentar: verba de gabinete, pessoal e moradia.`;
  return curta(`politico/${perfil.id}/custo`, `Custo do mandato · ${perfil.nome}`, descricao, perfil.atualizado_em.slice(0, 10));
}

/** A lista de todos os votos de uma pessoa, ou null quando ela não tem voto publicado. */
export function paginaDosVotos(perfil: Perfil): Pagina | null {
  const votos = perfil.blocos['votos'];
  const anos = (votos?.arquivos ?? []).map((a) => a.ano);
  if (!votos?.total || anos.length === 0) {
    return null;
  }
  const [de, ate] = [Math.min(...anos), Math.max(...anos)];
  const periodo = de === ate ? `em ${de}` : `de ${de} a ${ate}`;
  const descricao = `${perfil.nome}: ${plural(votos.total, 'voto registrado', 'votos registrados')} em votações nominais ${periodo}, com a fonte oficial de cada um.`;
  return curta(`politico/${perfil.id}/votos/todos`, `Votos, todos os anos · ${perfil.nome}`, descricao, votos.atualizado_em?.slice(0, 10) ?? null);
}
