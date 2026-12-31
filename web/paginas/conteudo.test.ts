import test from 'node:test';
import assert from 'node:assert/strict';

import type { EntradaIndice, Perfil } from '../src/app/modelo.ts';
import type { Site } from './casca.ts';
import { casasDoIndice, paginaDaCasa, paginaDoPerfil } from './conteudo.ts';

const site: Site = { url: 'https://exemplo.org/' };
const FONTE = { fonte_id: 'camara-api', url_origem: 'https://dadosabertos.camara.leg.br/api/v2/deputados', capturado_em: '2026-12-20T10:00:00Z' };

function bloco(total: number, extra: object = {}) {
  return { fontes: total ? [FONTE] : [], atualizado_em: total ? '2026-12-20T10:00:00Z' : null, desatualizado: false, total, ...extra };
}

function perfil(extra: Partial<Perfil> = {}): Perfil {
  return {
    id: 'cam-1',
    nome: 'Ana Exemplo',
    cargo_atual: 'deputado_federal',
    esfera: 'federal',
    ente: 'BR',
    uf: 'SP',
    partido_atual: 'PL',
    situacao: 'Exercício',
    em_exercicio: true,
    foto_url: null,
    ids_externos: {},
    links_oficiais: [{ ...FONTE, rotulo: 'Página na Câmara dos Deputados', url: 'https://www.camara.leg.br/deputados/1' }],
    atualizado_em: '2026-12-22T15:00:00Z',
    blocos: {
      mandatos: bloco(1, { registros: [{ ...FONTE, cargo: 'deputado_federal', esfera: 'federal', ente: 'BR', uf: 'SP', inicio: '2023-02-01', fim: '2027-01-31', condicao: 'Titular' }] }),
      votos: bloco(1200, { por_tipo: { Sim: 700, Não: 500 } }),
      despesas: bloco(30, { valor_total: 1234.5, por_mes: [{ ...FONTE, ano: 2025, mes: 3, categoria: null, valor: 1234.5, quantidade: 30 }] }),
      discursos: bloco(0),
    },
    ...extra,
  };
}

const NOMES = new Map([['camara-api', 'Câmara dos Deputados, dados abertos']]);

function estruturado(pagina: { estruturados?: object[] }): Record<string, any> {
  return pagina.estruturados?.[0] as Record<string, any>;
}

test('o perfil sai com o título e a descrição do site, a contagem de cada bloco e a fonte', () => {
  const pagina = paginaDoPerfil(site, perfil(), NOMES);
  assert.equal(pagina.caminho, 'politico/cam-1');
  assert.equal(pagina.titulo, 'Ana Exemplo (PL-SP): votos, despesas e mandatos · Atuação Pública');
  assert.equal(
    pagina.descricao,
    'Ana Exemplo, Deputado(a) federal, SP, PL. Em exercício. No site: 1.200 votos e 30 lançamentos de despesa, com fonte oficial e data de captura.',
  );
  assert.equal(pagina.json, 'dados/politicos/cam-1.json.gz');
  assert.equal(pagina.modificado, '2026-12-20');
  const texto = pagina.conteudo.texto;
  assert.ok(texto.includes('<h1>Ana Exemplo</h1>'));
  assert.ok(texto.includes('<li>Votos: 1.200 registros (Sim: 700; Não: 500).</li>'));
  // O formato de moeda do pt-BR põe um espaço inquebrável depois de "R$".
  assert.ok(texto.includes('Despesas da cota parlamentar: 30 lançamentos, de 2025. Soma: R$\u00a01.234,50. Valores líquidos informados pela casa legislativa.'));
  assert.ok(texto.includes('<li>Deputado(a) federal · SP · de 01/02/2023 a 31/01/2027 · Titular</li>'));
  assert.ok(texto.includes('<li>Câmara dos Deputados, dados abertos</li>'));
  assert.ok(texto.includes('<a href="casas/camara-dos-deputados">Câmara dos Deputados</a>'));
  // Bloco sem registro não entra no resumo.
  assert.ok(!texto.includes('Discursos'));
});

test('texto de fonte com marcação entra escapado no conteúdo e intacto nos dados estruturados', () => {
  const nome = 'Ana <img src=x onerror=alert(1)> "Exemplo"';
  const pagina = paginaDoPerfil(site, perfil({ nome }), NOMES);
  assert.ok(!pagina.conteudo.texto.includes('<img'));
  assert.ok(pagina.conteudo.texto.includes('Ana &lt;img src=x onerror=alert(1)&gt; &quot;Exemplo&quot;'));
  assert.equal(estruturado(pagina)['mainEntity'].name, nome);
});

test('link oficial que não é http(s) não é escrito', () => {
  const links = [{ ...FONTE, rotulo: 'Perigoso', url: 'javascript:alert(1)' }];
  const pagina = paginaDoPerfil(site, perfil({ links_oficiais: links }), NOMES);
  assert.ok(!pagina.conteudo.texto.includes('javascript:'));
  assert.ok(!pagina.conteudo.texto.includes('Páginas oficiais'));
  assert.equal(estruturado(pagina)['mainEntity'].sameAs, undefined);
});

test('os dados estruturados só dão cargo e casa a quem está em exercício', () => {
  const emExercicio = estruturado(paginaDoPerfil(site, perfil(), NOMES))['mainEntity'];
  assert.equal(emExercicio.jobTitle, 'Deputado(a) federal');
  assert.equal(emExercicio.affiliation.name, 'Câmara dos Deputados');
  assert.deepEqual(emExercicio.sameAs, ['https://www.camara.leg.br/deputados/1']);
  assert.equal(emExercicio.memberOf.alternateName, 'PL');

  const fora = paginaDoPerfil(site, perfil({ em_exercicio: false, situacao: 'Fora de exercício' }), NOMES);
  assert.equal(estruturado(fora)['mainEntity'].jobTitle, undefined);
  assert.equal(estruturado(fora)['mainEntity'].affiliation, undefined);
  assert.ok(fora.descricao.includes('Fora de exercício.'));
  assert.ok(fora.conteudo.texto.includes('<span class="selo selo--fora">Fora de exercício</span>'));
});

test('blocos do período do mandato sem autoria na fonte ficam fora do título e da descrição, e levam a nota no resumo', () => {
  const governador = perfil({
    cargo_atual: 'governador',
    esfera: 'estadual',
    ente: 'SP',
    blocos: { atos_normativos: bloco(40), despesas_executivo: bloco(900), candidaturas: bloco(1, { registros: [{ ...FONTE, eleicao: 2022, cargo: 'GOVERNADOR', ente: 'SP', partido: 'PL', resultado: 'ELEITO' }] }) },
  });
  const pagina = paginaDoPerfil(site, governador, NOMES);
  assert.equal(pagina.titulo, 'Ana Exemplo (PL-SP): candidaturas · Atuação Pública');
  assert.ok(pagina.descricao.includes('No site: 1 candidatura,'));
  assert.ok(pagina.conteudo.texto.includes('<li>Eleição de 2022: GOVERNADOR · SP · PL. Resultado: ELEITO.</li>'));
  assert.ok(pagina.conteudo.texto.includes('no período do mandato: 40 registros.'));
});

test('a página da casa lista quem tem o cargo, por situação, com link para cada perfil', () => {
  const pessoa = (id: string, nome: string, extra: Partial<EntradaIndice> = {}): EntradaIndice => ({
    id, nome, cargo: 'senador', esfera: 'federal', ente: 'BR', uf: 'SP', partido: 'PSD', situacao: 'Exercício', em_exercicio: true, foto_url: null, ...extra,
  });
  const indice = [
    pessoa('sen-2', 'Zélia'),
    pessoa('sen-1', 'Álvaro', { partido: 'PT' }),
    pessoa('sen-3', 'Fora', { em_exercicio: false, situacao: 'Fora de exercício' }),
    pessoa('tse-9', 'Governadora', { cargo: 'governador', esfera: 'estadual', ente: 'SP' }),
    pessoa('../x', 'Identificador estranho'),
  ];
  const casas = casasDoIndice(indice);
  assert.deepEqual(casas.map((c) => c.id), ['senado']);
  const pagina = paginaDaCasa(site, casas[0], null, '2026-12-22');
  assert.equal(pagina.caminho, 'casas/senado');
  assert.equal(pagina.titulo, 'Senado Federal, por partido · Atuação Pública');
  // Sem eleitos da casa na lista publicada, a descrição não cita a eleição.
  assert.equal(pagina.descricao, 'Senado Federal: quantas pessoas de cada partido exercem o cargo hoje, com o nome de quem está no cargo.');
  const texto = pagina.conteudo.texto;
  // Em ordem alfabética, com acento no lugar.
  assert.ok(texto.indexOf('Álvaro') < texto.indexOf('Zélia'));
  assert.ok(texto.includes('<li><a href="politico/sen-1">Álvaro</a> (PT)</li>'));
  assert.ok(texto.includes('<h2>Fora de exercício</h2><ul><li><a href="politico/sen-3">Fora</a> (PSD)</li></ul>'));
  // Identificador que não serve de nome de arquivo fica sem link.
  assert.ok(texto.includes('<li>Identificador estranho (PSD)</li>'));
  assert.ok(!texto.includes('../x'));

  // Com eleitos da casa, a tabela ganha a coluna e a descrição cita a eleição.
  const eleitos = { eleicao: 2026, eleitos: [{ politico_id: 'sen-9', nome: 'Eleita', cargo: 'senador', uf: 'SP', partido: 'PT' }] } as never;
  const comEleitos = paginaDaCasa(site, casas[0], eleitos, '2026-12-22');
  assert.ok(comEleitos.descricao.includes('e quantas foram eleitas em 2026'));
  assert.ok(comEleitos.conteudo.texto.includes('<th scope="col">Eleitos em 2026</th>'));

  // Casa cujo identificador não serve de nome de arquivo fica sem página.
  const estranha = pessoa('ale-1', 'Deputada', { cargo: 'deputado_estadual', esfera: 'estadual', ente: 'SP', uf: '../../fora' });
  assert.deepEqual(casasDoIndice([estranha]), []);
});
