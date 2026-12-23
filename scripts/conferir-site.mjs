// Confere o site no ar depois do deploy (ADR-0169). Sem dependência: roda com o Node do runner.
// Uso: SITE=https://exemplo.invalid/caminho/ node scripts/conferir-site.mjs
// Opcionais: SHA_INDEX e SHA_EXECUCAO, os hashes SHA-256 do index.html e do dados/_meta/execucao.json que a execução
// montou. Com eles, a conferência espera a publicação nova chegar à borda e prova que o que está no ar é o que foi montado.
import { createHash } from 'node:crypto';

const site = process.env.SITE ?? '';
const shaIndex = (process.env.SHA_INDEX ?? '').trim();
const shaExecucao = (process.env.SHA_EXECUCAO ?? '').trim();
const esperaMs = Number(process.env.ESPERA_SEGUNDOS ?? '300') * 1000;

if (!/^https?:\/\/[^\s]+\/$/.test(site)) {
  console.error('conferir-site: SITE precisa ser um endereço http(s) com a barra no fim');
  process.exit(2);
}

let falhas = 0;
let total = 0;

function conferir(nome, passou, detalhe = '') {
  total += 1;
  if (!passou) {
    falhas += 1;
  }
  console.log(`${passou ? 'ok   ' : 'FALHA'} ${nome}${detalhe ? ` · ${detalhe}` : ''}`);
}

const sha256 = (bytes) => createHash('sha256').update(bytes).digest('hex');

const pausa = (ms) => new Promise((resolver) => setTimeout(resolver, ms));

// O GitHub Pages às vezes responde 5xx ou derruba a conexão uma vez só (visto em 2026-12-23). A busca tenta três vezes,
// e só a falha que persiste conta: sem isso, um soluço abriria o alerta de site que não confere.
async function buscar(caminho, opcoes = {}) {
  for (const espera of [5_000, 10_000]) {
    try {
      const resposta = await buscarUmaVez(caminho, opcoes);
      if (resposta.status < 500) {
        return resposta;
      }
    } catch {
      // Sem resposta: vale a próxima tentativa.
    }
    await pausa(espera);
  }
  return buscarUmaVez(caminho, opcoes);
}

async function buscarUmaVez(caminho, { semCache = false } = {}) {
  const url = new URL(caminho, site);
  if (semCache) {
    // A borda guarda cada endereço por dez minutos. O parâmetro muda a chave do cache, e o arquivo servido é o mesmo.
    url.searchParams.set('conferencia', String(Date.now()));
  }
  const resposta = await fetch(url, { redirect: 'manual', signal: AbortSignal.timeout(30_000) });
  const bytes = Buffer.from(await resposta.arrayBuffer());
  return { status: resposta.status, cabecalhos: resposta.headers, bytes, texto: bytes.toString('utf8') };
}

// Espera a publicação nova chegar à borda: até ESPERA_SEGUNDOS, de 15 em 15 s.
async function esperarPublicacao() {
  const esperados = [];
  if (shaIndex) {
    esperados.push({ nome: 'a página inicial no ar é a que esta execução montou', caminho: '', sha: shaIndex });
  }
  if (shaExecucao) {
    esperados.push({ nome: 'os dados no ar são os desta execução', caminho: 'dados/_meta/execucao.json', sha: shaExecucao });
  }
  if (esperados.length === 0) {
    return;
  }
  const fim = Date.now() + esperaMs;
  let vistos = [];
  for (;;) {
    vistos = await Promise.all(
      esperados.map(async (esperado) => {
        try {
          return sha256((await buscar(esperado.caminho, { semCache: true })).bytes);
        } catch (erro) {
          return `sem resposta (${erro.name})`;
        }
      }),
    );
    if (vistos.every((visto, i) => visto === esperados[i].sha) || Date.now() >= fim) {
      break;
    }
    await pausa(15_000);
  }
  esperados.forEach((esperado, i) => {
    const igual = vistos[i] === esperado.sha;
    conferir(esperado.nome, igual, igual ? '' : `no ar: ${vistos[i]}`);
  });
}

async function principal() {
  await esperarPublicacao();

  const inicio = await buscar('', { semCache: true });
  conferir('página inicial responde 200', inicio.status === 200, `status ${inicio.status}`);
  conferir('página inicial é HTML', (inicio.cabecalhos.get('content-type') ?? '').startsWith('text/html'));
  conferir('página inicial tem título e endereço canônico', /<title>[^<]+<\/title>/.test(inicio.texto) && inicio.texto.includes('rel="canonical"'));
  conferir('nenhuma resposta grava cookie', !inicio.cabecalhos.has('set-cookie'));
  if (site.startsWith('https://')) {
    conferir('HSTS presente', inicio.cabecalhos.has('strict-transport-security'));
  }

  const execucao = await buscar('dados/_meta/execucao.json', { semCache: true });
  conferir('relatório da execução responde 200', execucao.status === 200, `status ${execucao.status}`);

  const indice = await buscar('dados/index.json', { semCache: true });
  let perfis = [];
  try {
    perfis = JSON.parse(indice.texto).politicos ?? [];
  } catch {
    perfis = [];
  }
  conferir('índice de perfis responde com perfis', indice.status === 200 && perfis.length > 0, `${perfis.length} perfis`);

  const id = perfis[0]?.id;
  if (typeof id === 'string' && /^[A-Za-z0-9-]+$/.test(id)) {
    const perfil = await buscar(`politico/${id}`, { semCache: true });
    const canonico = new URL(`politico/${id}`, site).href;
    conferir('página de um perfil responde 200 no endereço sem extensão', perfil.status === 200, `status ${perfil.status}`);
    conferir('página de perfil tem o endereço canônico dela', perfil.texto.includes(`<link rel="canonical" href="${canonico}"`));
    conferir('página de perfil tem dados estruturados', perfil.texto.includes('application/ld+json'));
  } else {
    conferir('índice traz o identificador do primeiro perfil', false);
  }

  const mapa = await buscar('sitemap.xml', { semCache: true });
  const enderecos = (mapa.texto.match(/<loc>/g) ?? []).length;
  conferir('mapa do site lista os perfis', mapa.status === 200 && enderecos >= perfis.length && perfis.length > 0, `${enderecos} endereços`);

  const robots = await buscar('robots.txt', { semCache: true });
  conferir('robots.txt aponta o mapa do site', robots.status === 200 && /^Sitemap: /m.test(robots.texto));
  const llms = await buscar('llms.txt', { semCache: true });
  conferir('llms.txt responde 200', llms.status === 200, `status ${llms.status}`);

  const ausente = await buscar(`conferencia-${Date.now()}`);
  conferir('caminho desconhecido responde 404', ausente.status === 404, `status ${ausente.status}`);

  console.log(`conferir-site: ${total - falhas} de ${total} conferências passaram`);
  process.exit(falhas === 0 ? 0 : 1);
}

principal().catch((erro) => {
  console.error(`conferir-site: ${erro.name}: ${erro.message}${erro.cause?.code ? ` (${erro.cause.code})` : ''}`);
  process.exit(1);
});
