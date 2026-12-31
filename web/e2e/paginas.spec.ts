import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

// Páginas estáticas (ADR-0165): o que o servidor entrega em cada endereço, antes de o site iniciar.
// É o que o buscador e o agente de IA leem. O servidor de teste gera as páginas com o gerador de produção
// (web/paginas) sobre os dados sintéticos, e resolve os endereços como o GitHub Pages.

const TAGS_WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'];
const DESCRICAO_PADRAO = 'Atividade de políticos brasileiros a partir de fontes oficiais, com proveniência em cada registro.';

/** Os blocos de dados estruturados de um HTML, já lidos. */
function estruturados(marcacao: string): Array<Record<string, any>> {
  return [...marcacao.matchAll(/<script type="application\/ld\+json">(.*?)<\/script>/gs)].map((m) => JSON.parse(m[1]));
}

/** Espera o site assumir a página: o Angular marca o elemento raiz quando inicia. */
async function esperarSite(page: Page): Promise<void> {
  await expect(page.locator('app-root[ng-version]')).toBeVisible();
}

/** Impede o site de iniciar: sobra a página como o servidor entregou. */
async function semSite(page: Page): Promise<void> {
  await page.route(/\/main-[^/]*\.js$/, (rota) => rota.abort());
}

test.describe('o que o servidor entrega', () => {
  test('o perfil já chega com nome, descrição, endereço canônico e dados estruturados', async ({ request, baseURL }) => {
    const resposta = await request.get('/politico/cam-900001');
    expect(resposta.status()).toBe(200);
    const marcacao = await resposta.text();

    expect(marcacao).toContain('<title>Ana Exemplo (PL-SP): votos, despesas e emendas · Atuação Pública</title>');
    expect(marcacao).toContain('<meta name="description" content="Ana Exemplo, Deputado(a) federal, SP, PL. Em exercício. No site: 3 votos,');
    expect(marcacao).toContain(`<link rel="canonical" href="${baseURL}/politico/cam-900001">`);
    expect(marcacao).toContain(`<meta property="og:image" content="${baseURL}/cartao.png">`);
    expect(marcacao).toContain('<link rel="alternate" type="application/gzip" href="dados/politicos/cam-900001.json.gz">');
    expect(marcacao).toContain('<h1>Ana Exemplo</h1>');
    expect(marcacao).toContain('<a href="casas/camara-dos-deputados">Câmara dos Deputados</a>');
    expect(marcacao).not.toContain('Carregando o site');

    const [pagina] = estruturados(marcacao);
    expect(pagina['@type']).toBe('WebPage');
    expect(pagina['url']).toBe(`${baseURL}/politico/cam-900001`);
    expect(pagina['mainEntity']).toMatchObject({
      '@type': 'Person',
      name: 'Ana Exemplo',
      jobTitle: 'Deputado(a) federal',
      affiliation: { '@type': 'GovernmentOrganization', name: 'Câmara dos Deputados' },
      memberOf: { '@type': 'PoliticalParty', alternateName: 'PL' },
    });
    expect(pagina['breadcrumb']['itemListElement']).toHaveLength(3);
  });

  test('a página inicial chega com a busca do site descrita e o link de cada casa', async ({ request, baseURL }) => {
    const marcacao = await (await request.get('/')).text();
    expect(marcacao).toContain('<title>Votos, despesas e emendas de políticos · Atuação Pública</title>');
    expect(marcacao).toContain(`<link rel="canonical" href="${baseURL}/">`);
    expect(marcacao).toContain('<a href="casas/camara-dos-deputados">Câmara dos Deputados</a>');
    expect(marcacao).toContain('<a href="politico/tse-990000000010">Jorge Exemplo</a>');
    const [site] = estruturados(marcacao);
    expect(site['@type']).toBe('WebSite');
    expect(site['potentialAction']['target']['urlTemplate']).toBe(`${baseURL}/?q={termo}`);
  });

  test('casa, eleitos, documento e dados abertos têm página própria', async ({ request, baseURL }) => {
    const casa = await (await request.get('/casas/camara-dos-deputados')).text();
    expect(casa).toContain('<h1>Câmara dos Deputados, por partido</h1>');
    expect(casa).toContain('<a href="politico/cam-900001">Ana Exemplo</a> (PL)');

    const eleitos = await (await request.get('/eleitos/2026')).text();
    expect(eleitos).toContain('<h1>Eleitos em 2026</h1>');
    expect(eleitos).toContain(`<link rel="canonical" href="${baseURL}/eleitos/2026">`);

    const metodologia = await (await request.get('/metodologia')).text();
    expect(metodologia).toContain('<title>Metodologia · Atuação Pública</title>');
    expect(metodologia).toMatch(/<h2 id="doc-[a-z0-9-]+">/);

    const abertos = await (await request.get('/dados-abertos')).text();
    const conjunto = estruturados(abertos).find((e) => e['@type'] === 'Dataset');
    expect(conjunto?.['license']).toBe('https://creativecommons.org/licenses/by/4.0/');
    expect(conjunto?.['distribution'][0]['contentUrl']).toContain(`${baseURL}/dados/dumps/`);
  });

  test('os endereços sem eleição e sem casa entregam a página de destino, com o endereço canônico dela', async ({ request, baseURL }) => {
    const eleitos = await request.get('/eleitos');
    expect(eleitos.status()).toBe(200);
    expect(await eleitos.text()).toContain(`<link rel="canonical" href="${baseURL}/eleitos/2026">`);
    const casas = await request.get('/casas');
    expect(casas.status()).toBe(200);
    expect(await casas.text()).toContain(`<link rel="canonical" href="${baseURL}/casas/camara-dos-deputados">`);
  });

  test('as páginas de escolha pessoal ficam fora da busca', async ({ request }) => {
    for (const caminho of ['/comparar', '/acompanhados']) {
      const marcacao = await (await request.get(caminho)).text();
      expect(marcacao, caminho).toContain('<meta name="robots" content="noindex">');
      expect(marcacao, caminho).not.toContain('rel="canonical"');
    }
  });

  test('o mapa do site, robots.txt e llms.txt apontam para as páginas e os dados', async ({ request, baseURL }) => {
    const mapa = await request.get('/sitemap.xml');
    expect(mapa.headers()['content-type']).toContain('xml');
    const xml = await mapa.text();
    expect(xml).toContain(`<loc>${baseURL}/</loc>`);
    expect(xml).toContain(`<loc>${baseURL}/politico/cam-900001</loc>`);
    expect(xml).toContain(`<loc>${baseURL}/casas/camara-dos-deputados</loc>`);
    expect(xml).toContain(`<loc>${baseURL}/metodologia</loc>`);
    expect(xml).not.toContain('comparar');
    expect(xml).not.toContain('acompanhados');
    // Toda página do mapa responde com o HTML dela.
    const enderecos = [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
    expect(enderecos.length).toBeGreaterThan(20);
    for (const endereco of enderecos) {
      const resposta = await request.get(endereco);
      expect(resposta.status(), endereco).toBe(200);
      expect(await resposta.text(), endereco).toContain(`<link rel="canonical" href="${endereco}">`);
    }

    expect(await (await request.get('/robots.txt')).text()).toContain(`Sitemap: ${baseURL}/sitemap.xml`);
    const llms = await (await request.get('/llms.txt')).text();
    expect(llms.startsWith('# Atuação Pública\n')).toBe(true);
    expect(llms).toContain(`${baseURL}/dados/politicos/{id}.json.gz. `);
  });

  test('o manifesto e os ícones existem', async ({ request }) => {
    const manifesto = await (await request.get('/manifest.webmanifest')).json();
    expect(manifesto.name).toBe('Atuação Pública');
    for (const icone of manifesto.icons) {
      expect((await request.get('/' + icone.src)).status(), icone.src).toBe(200);
    }
    for (const arquivo of ['/cartao.png', '/icone-180.png', '/icone-32.png', '/favicon.svg']) {
      expect((await request.get(arquivo)).status(), arquivo).toBe(200);
    }
  });

  test('o link de uma votação responde 200 com o título e a descrição dela, e o site abre a página', async ({ page, request }) => {
    const resposta = await request.get('/votacao/camara/9000001-10');
    expect(resposta.status()).toBe(200);
    const marcacao = await resposta.text();
    expect(marcacao).toContain('<meta property="og:title" content="PL 1/2026 · Câmara dos Deputados · Atuação Pública">');
    expect(marcacao).toMatch(/<meta property="og:description" content="Votação de \d{2}\/\d{2}\/\d{4}\./);

    await page.goto('/votacao/camara/9000001-10');
    await expect(page).toHaveTitle(/^PL 1\/2026 · Câmara dos Deputados/);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  });

  test('endereço sem página própria responde 404 com a casca do site, e o site abre a página', async ({ page, request }) => {
    const casca = await request.get('/emenda/202590000001');
    expect(casca.status()).toBe(404);
    const marcacao = await casca.text();
    expect(marcacao).toContain('<meta name="robots" content="noindex">');
    expect(marcacao).toContain('<title>Atuação Pública</title>');

    await page.goto('/emenda/202590000001');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Emenda nº');
  });
});

test.describe('a página estática sem o site', () => {
  for (const tema of ['claro', 'escuro'] as const) {
    for (const [nome, caminho, titulo] of [
      ['página inicial', '/', 'Atividade de políticos brasileiros, com fonte e data'],
      ['perfil', '/politico/cam-900001', 'Ana Exemplo'],
      ['casa legislativa', '/casas/camara-dos-deputados', 'Câmara dos Deputados, por partido'],
      ['votações', '/votacoes', 'Votações nominais'],
      ['documento', '/politica-editorial', 'Política editorial'],
    ]) {
      test(`${nome}, tema ${tema}: lê-se sozinha e não tem violações de WCAG 2.2 AA`, async ({ page }) => {
        await page.emulateMedia({ colorScheme: tema === 'escuro' ? 'dark' : 'light' });
        await semSite(page);
        await page.goto(caminho);
        await page.waitForLoadState('load');
        await expect(page.locator('app-root[ng-version]')).toHaveCount(0);
        await expect(page.getByRole('heading', { level: 1 })).toHaveText(titulo);
        await expect(page.getByRole('banner').getByRole('link', { name: 'Atuação Pública' })).toBeVisible();
        await expect(page.getByRole('navigation', { name: 'Transparência' }).getByRole('link', { name: 'Metodologia' })).toBeVisible();

        const resultado = await new AxeBuilder({ page }).withTags(TAGS_WCAG).analyze();
        const resumo = resultado.violations.map((v) => ({
          regra: v.id,
          impacto: v.impact,
          ocorrencias: v.nodes.length,
          exemplos: v.nodes.slice(0, 3).map((n) => n.target.join(' ')),
        }));
        expect(resumo, `violações em ${caminho}`).toEqual([]);
      });
    }
  }

  test('os links da página estática levam a outras páginas estáticas e aos dados', async ({ page }) => {
    await semSite(page);
    await page.goto('/politico/cam-900001');
    await expect(page.getByRole('link', { name: 'arquivo JSON deste perfil' })).toHaveAttribute('href', 'dados/politicos/cam-900001.json.gz');
    await page.getByRole('navigation', { name: 'Você está em' }).getByRole('link', { name: 'Câmara dos Deputados' }).click();
    await expect(page).toHaveURL(/\/casas\/camara-dos-deputados$/);
    await page.getByRole('link', { name: 'Bruno Exemplo' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900002$/);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Bruno Exemplo');
    await page.getByRole('banner').getByRole('link', { name: 'Atuação Pública' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Atividade de políticos brasileiros, com fonte e data');
  });
});

test.describe('o site sobre a página estática', () => {
  test('o site assume a página sem repetir conteúdo, e o título servido é o que fica', async ({ page, request, baseURL }) => {
    const servido = /<title>([^<]*)<\/title>/.exec(await (await request.get('/politico/cam-900001')).text())?.[1] ?? '';
    const erros: string[] = [];
    page.on('console', (mensagem) => {
      if (mensagem.type() === 'error') {
        erros.push(mensagem.text());
      }
    });
    page.on('pageerror', (erro) => erros.push(String(erro)));
    const pedidosDoPerfil: string[] = [];
    page.on('request', (pedido) => {
      if (pedido.url().endsWith('/dados/politicos/cam-900001.json.gz')) {
        pedidosDoPerfil.push(pedido.url());
      }
    });

    await page.goto('/politico/cam-900001');
    await esperarSite(page);
    await expect(page.getByRole('navigation', { name: 'Blocos do perfil' })).toBeVisible();
    await page.waitForLoadState('networkidle');

    await expect(page.locator('h1')).toHaveCount(1);
    await expect(page.locator('main')).toHaveCount(1);
    await expect(page.locator('footer')).toHaveCount(1);
    await expect(page).toHaveTitle(servido);
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute('href', `${baseURL}/politico/cam-900001`);
    await expect(page.locator('script[type="application/ld+json"]')).toHaveCount(1);
    // O arquivo do perfil é pedido uma vez só: o site usa o pedido que o arranque adiantou.
    expect(pedidosDoPerfil).toHaveLength(1);
    // Nada fere a política de segurança de conteúdo: os dados estruturados não são script que roda.
    expect(erros).toEqual([]);
  });

  test('a página inicial pede o índice uma vez só', async ({ page }) => {
    const pedidos: string[] = [];
    page.on('request', (pedido) => {
      if (pedido.url().endsWith('/dados/index.json')) {
        pedidos.push(pedido.url());
      }
    });
    await page.goto('/');
    await esperarSite(page);
    await expect(page.getByRole('heading', { level: 2, name: 'Por onde começar' })).toBeVisible();
    await page.waitForLoadState('networkidle');
    expect(pedidos).toHaveLength(1);
    await expect(page.locator('h1')).toHaveCount(1);
  });

  test('ao trocar de página dentro do site, o cabeçalho deixa de ser o da página de chegada', async ({ page, baseURL }) => {
    await page.goto('/politico/cam-900001');
    await esperarSite(page);
    await page.getByRole('contentinfo').getByRole('link', { name: 'Metodologia' }).click();
    await expect(page).toHaveURL(/\/metodologia$/);
    await expect(page).toHaveTitle('Metodologia · Atuação Pública');
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute('href', `${baseURL}/metodologia`);
    await expect(page.locator('meta[property="og:url"]')).toHaveAttribute('content', `${baseURL}/metodologia`);
    await expect(page.locator('meta[property="og:title"]')).toHaveAttribute('content', 'Metodologia · Atuação Pública');
    await expect(page.locator('meta[name="description"]')).toHaveAttribute('content', DESCRICAO_PADRAO);
    await expect(page.locator('meta[property="og:type"]')).toHaveAttribute('content', 'website');
    await expect(page.locator('script[type="application/ld+json"]')).toHaveCount(0);
    await expect(page.locator('link[rel="alternate"]')).toHaveCount(0);
  });

  test('com filtro no endereço não há endereço canônico, e as páginas pessoais ficam fora da busca', async ({ page, baseURL }) => {
    await page.goto('/');
    await esperarSite(page);
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute('href', `${baseURL}/`);
    await page.getByRole('navigation', { name: 'Pelo estado' }).getByRole('link', { name: /Santa Catarina/ }).click();
    await expect(page).toHaveURL(/uf=SC/);
    await expect(page.locator('link[rel="canonical"]')).toHaveCount(0);
    await expect(page.locator('meta[property="og:url"]')).toHaveAttribute('content', /\/\?uf=SC/);

    await page.getByRole('contentinfo').getByRole('link', { name: 'Lado a lado' }).click();
    await expect(page).toHaveURL(/\/comparar$/);
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute('content', 'noindex');
    await expect(page.locator('link[rel="canonical"]')).toHaveCount(0);

    await page.getByRole('contentinfo').getByRole('link', { name: 'Fontes' }).click();
    await expect(page).toHaveURL(/\/fontes$/);
    await expect(page.locator('meta[name="robots"]')).toHaveCount(0);
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute('href', `${baseURL}/fontes`);
  });
});

test.describe('link antigo, com a rota depois de "#/"', () => {
  test('leva ao perfil, no endereço novo', async ({ page }) => {
    await page.goto('/#/politico/cam-900001');
    await expect(page).toHaveURL(/\/politico\/cam-900001$/);
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Ana Exemplo');
    await expect(page.getByRole('navigation', { name: 'Blocos do perfil' })).toBeVisible();
  });

  test('mantém a busca da lista', async ({ page }) => {
    await page.goto('/#/?uf=SC');
    await expect(page).toHaveURL(/\/\?uf=SC$/);
    await expect(page.getByRole('link', { name: /Irene Exemplo/ })).toBeVisible();
  });

  test('mantém a busca e o trecho de outra página', async ({ page }) => {
    await page.goto('/#/politico/cam-900001/despesas/todos?q=combust');
    await expect(page).toHaveURL(/\/politico\/cam-900001\/despesas\/todos\?q=combust$/);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();

    await page.goto('/#/fontes#doc-camara-api-camara-dos-deputados-api-v2');
    await expect(page).toHaveURL(/\/fontes#doc-camara-api-camara-dos-deputados-api-v2$/);
    await expect(page.locator('#doc-camara-api-camara-dos-deputados-api-v2')).toBeVisible();
  });

  test('não leva para fora do site', async ({ page, baseURL }) => {
    for (const trecho of ['#//example.org/x', '#/\\\\example.org/x', '#/https://example.org/x', '#/%2F%2Fexample.org']) {
      await page.goto('/' + trecho);
      await expect(page.getByRole('heading', { level: 1 }), trecho).toContainText('Atividade de políticos brasileiros');
      expect(new URL(page.url()).origin, trecho).toBe(baseURL);
    }
  });

  test('trecho que não é rota fica como está', async ({ page }) => {
    await page.goto('/#conteudo');
    await expect(page).toHaveURL(/\/#conteudo$/);
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Atividade de políticos brasileiros');
  });
});
