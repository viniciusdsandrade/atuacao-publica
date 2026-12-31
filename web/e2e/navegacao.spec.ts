import { readFile } from 'node:fs/promises';
import { gunzipSync } from 'node:zlib';

import { expect, test, type Page } from '@playwright/test';

// Fluxos principais do site, com dados sintéticos (e2e/dados-sinteticos.mjs).
// Os seletores usam papéis e rótulos acessíveis: se o teste não acha o controle, o leitor de tela também não acharia.

/** Nome e linhas do CSV que o botão da página baixa, sem a marca de UTF-8 do começo. */
async function baixarCsv(page: Page): Promise<{ nome: string; linhas: string[] }> {
  const espera = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Baixar em CSV' }).click();
  const arquivo = await espera;
  const texto = await readFile(await arquivo.path(), 'utf-8');
  expect(texto.startsWith('\uFEFF')).toBe(true);
  return { nome: arquivo.suggestedFilename(), linhas: texto.slice(1).trimEnd().split('\r\n') };
}

test.describe('lista de políticos', () => {
  test('a página inicial começa pelas portas de entrada, sem listar ninguém', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Atividade de políticos brasileiros');
    await expect(page.getByRole('heading', { level: 2, name: 'Por onde começar' })).toBeVisible();
    await expect(page.getByRole('navigation', { name: 'Pelo estado' }).getByRole('link', { name: /São Paulo/ })).toBeVisible();
    await expect(page.getByRole('navigation', { name: 'Pelo cargo' }).getByRole('link', { name: /Senador/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toHaveCount(0);
  });

  test('o estado escolhido abre a lista, e Voltar retorna ao ponto de partida', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('navigation', { name: 'Pelo estado' }).getByRole('link', { name: /Santa Catarina/ }).click();
    await expect(page).toHaveURL(/uf=SC/);
    await expect(page.getByRole('link', { name: /Irene Exemplo/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toHaveCount(0);
    await expect(page.getByRole('heading', { level: 2, name: /de [\d.]+ políticos/ })).toBeFocused();

    await page.goBack();
    await expect(page.getByRole('heading', { level: 2, name: 'Por onde começar' })).toBeVisible();
    await expect(page.getByRole('link', { name: /Irene Exemplo/ })).toHaveCount(0);
  });

  test('"Ver todos" mostra os cartões do índice, e "Limpar tudo" volta ao ponto de partida', async ({ page }) => {
    // Com a rolagem suave até os filtros ainda em curso, o clique em "Limpar tudo" pode cair fora do botão.
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.goto('/');
    await page.getByRole('link', { name: /Ver todos os \d+ em exercício/ }).click();
    await expect(page).toHaveURL(/lista=completa/);
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Leandro Exemplo/ })).toBeVisible();

    await page.getByRole('button', { name: 'Limpar tudo' }).click();
    await expect(page.getByRole('heading', { level: 2, name: 'Por onde começar' })).toBeVisible();
  });

  test('com um estado escolhido, os cargos do recorte viram chips', async ({ page }) => {
    await page.goto('/?uf=SP');
    await page.getByRole('radio', { name: /^Senador/ }).check({ force: true });
    await expect(page.getByRole('link', { name: /Fabio Exemplo/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toHaveCount(0);
  });

  test('busca por nome e limpa a busca', async ({ page }) => {
    await page.goto('/');
    const busca = page.getByLabel(/Buscar por nome/);
    await busca.fill('Leandro');
    await expect(page.getByRole('link', { name: /Leandro Exemplo/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toHaveCount(0);

    // Sem busca e sem recorte, a página volta ao ponto de partida.
    await page.getByRole('button', { name: 'Limpar a busca' }).click();
    await expect(page.getByRole('heading', { level: 2, name: 'Por onde começar' })).toBeVisible();
    await expect(page.getByRole('link', { name: /Leandro Exemplo/ })).toHaveCount(0);
  });

  test('Enter na busca leva o foco à contagem, logo acima dos cartões', async ({ page }) => {
    await page.goto('/');
    const busca = page.getByLabel(/Buscar por nome/);
    await busca.fill('Leandro');
    // O retorno fica ao lado do campo: a lista está abaixo dos filtros, fora da primeira tela.
    await expect(page.getByRole('button', { name: 'Ver na lista' })).toBeVisible();
    await busca.press('Enter');
    await expect(page.getByRole('heading', { level: 2, name: /de [\d.]+ políticos/ })).toBeFocused();
  });

  test('a busca que não acha ninguém segue nas votações de todas as casas (ADR-0152)', async ({ page }) => {
    await page.goto('/');
    await page.getByLabel(/Buscar por nome/).fill('leitura');
    await page.getByRole('link', { name: 'Procurar nas votações' }).click();
    await expect(page).toHaveURL(/\/votacoes\?casa=todas&ano=2026&q=leitura$/);
    await expect(page.getByRole('link', { name: 'PL 1/2026' })).toBeVisible();
  });

  test('a busca que não acha ninguém também segue nos fornecedores (ADR-0156)', async ({ page }) => {
    await page.goto('/');
    await page.getByLabel(/Buscar por nome/).fill('posto exemplo');
    await page.getByRole('link', { name: 'Procurar nos fornecedores' }).click();
    await expect(page).toHaveURL(/\/fornecedores\?q=posto(%20|\+)exemplo$/);
    await expect(page.getByRole('link', { name: 'POSTO EXEMPLO LTDA' })).toBeVisible();
  });

  test('filtra por UF no seletor', async ({ page }) => {
    await page.goto('/?lista=completa');
    const uf = page.getByLabel('UF', { exact: true });
    if (!(await uf.isVisible())) {
      // No celular os filtros extras ficam recolhidos.
      await page.getByRole('button', { name: /Mais filtros/ }).click();
    }
    await uf.selectOption('SC');
    await expect(page.getByRole('link', { name: /Irene Exemplo/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toHaveCount(0);
  });

  test('chip de partido filtra a lista e o filtro pode ser removido', async ({ page }) => {
    await page.goto('/?lista=completa');
    await page.getByRole('radio', { name: /^PT\b/ }).check({ force: true });
    await expect(page.getByRole('link', { name: /Bruno Exemplo/ })).toBeVisible();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toHaveCount(0);

    await page.getByRole('button', { name: /Remover filtro/ }).first().click();
    await expect(page.getByRole('link', { name: /Ana Exemplo/ })).toBeVisible();
  });
});

test.describe('perfil', () => {
  test('abre o perfil pelo cartão e mostra os blocos', async ({ page }) => {
    await page.goto('/?lista=completa');
    await page.getByRole('link', { name: /Ana Exemplo/ }).first().click();
    await expect(page).toHaveURL(/\/politico\/cam-900001$/);
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Ana Exemplo');
    await expect(page.getByRole('navigation', { name: 'Blocos do perfil' })).toBeVisible();
  });

  test('emendas mostram a soma por ano e levam ao detalhe do ano com o autor na fonte', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    const bloco = page.locator('#bloco-emendas');
    await expect(bloco.getByRole('heading', { level: 2 })).toContainText('Emendas individuais ao Orçamento da União');
    await expect(bloco.getByRole('table', { name: 'Por ano do orçamento' })).toContainText('2026');
    await bloco.getByRole('link', { name: /2026/ }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/emendas\/2026$/);
    await expect(page.getByText(/Autor na fonte: PESSOA EXEMPLO/)).toBeVisible();
  });

  test('financiamento de campanha abre a eleição com receitas por fonte e fornecedores com CNPJ', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    const bloco = page.locator('#bloco-financiamento_campanha');
    await expect(bloco.getByRole('heading', { level: 2 })).toContainText('Financiamento de campanha');
    // O primeiro summary do bloco é o da proveniência; a eleição é a sanfona de cada ano.
    await bloco.locator('details.ano-despesa > summary').first().click();
    await expect(bloco.getByRole('table', { name: 'Receitas por fonte em 2026' })).toContainText('FUNDO ESPECIAL');
    await expect(bloco.getByRole('table', { name: 'Maiores fornecedores com CNPJ em 2026' })).toContainText('99999999000199');
  });

  test('redes e sites declarados ao TSE aparecem no topo com o rótulo de declaração do próprio candidato', async ({ page }) => {
    await page.goto('/politico/tse-990000000010');
    await expect(page.getByText(/declarados ao TSE pelo próprio candidato, na eleição de 2022/)).toBeVisible();
    const lista = page.getByRole('list', { name: 'Redes e sites declarados ao TSE' });
    await expect(lista.getByRole('link', { name: /campanha\.exemplo\.invalid/ })).toHaveAttribute('href', 'https://campanha.exemplo.invalid/');
  });

  test('perfil de vereador da capital abre pela rota direta', async ({ page }) => {
    await page.goto('/politico/cmsp-940012');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Leandro Exemplo');
    await expect(page.getByText('São Paulo').first()).toBeVisible();
  });

  test('perfil de vereador de Caraguatatuba diz o que a câmara publica', async ({ page }) => {
    await page.goto('/politico/sagl-3510500-950016');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Paula Exemplo');
    await expect(page.getByText('Caraguatatuba (SP)').first()).toBeVisible();
    // Diária não é cota parlamentar: na esfera municipal o bloco tem outro título (ADR-0057).
    await expect(page.getByRole('heading', { level: 2, name: 'Despesas informadas pela câmara municipal' })).toBeVisible();
    // A situação de tramitação fica vazia, e a nota do bloco diz por quê.
    await expect(page.getByText(/não mantém a situação de tramitação/)).toBeVisible();
  });

  test('perfil de vereador de Paulínia diz o que o site não coleta', async ({ page }) => {
    await page.goto('/politico/portal-3536505-quirino-exemplo');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Quirino Exemplo');
    await expect(page.getByText('Paulínia (SP)').first()).toBeVisible();
    // Proposições, votos, participação e presença ficam no sistema legislativo da câmara, que o projeto não coleta (ADR-0066).
    const votos = page.locator('#bloco-votos');
    await expect(votos.getByText('Não coletado pelo site.')).toBeVisible();
    await expect(votos.getByText(/não permite coleta automática/)).toBeVisible();
    await expect(page.locator('#bloco-proposicoes').getByText('Não coletado pelo site.')).toBeVisible();
    // O mandato vem do portal da câmara e segue com registro.
    await expect(page.locator('#bloco-mandatos').getByText('Sem registro na fonte.')).toHaveCount(0);
  });

  test('diária mostra destino e motivo abaixo da categoria', async ({ page }) => {
    await page.goto('/politico/sagl-3510500-950016/despesas/2026');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('2026');
    await expect(page.getByText('Destino: São Paulo/SP - Brasil. Motivo: Reunião de exemplo.')).toBeVisible();
  });

  test('despesas de todos os anos numa lista só, com a soma do que a busca acha (ADR-0148)', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    await page.locator('#bloco-despesas').getByRole('link', { name: /^Todos/ }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/despesas\/todos$/);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(/: todos os anos$/);
    const linhas = page.getByRole('table', { name: /2025 a 2026$/ }).getByRole('row');
    await expect(linhas).toHaveCount(4);
    await expect(page.getByText('Soma dos valores:')).toContainText('R$ 700,50');

    await page.getByLabel('Filtrar nesta lista').fill('combustíveis');
    await expect(linhas).toHaveCount(3);
    await expect(page.getByText('Soma dos valores:')).toContainText('R$ 200,50');

    // A busca vai para o endereço e acompanha a troca de ano.
    await expect(page).toHaveURL(/despesas\/todos\?q=combust/);
    await page.getByRole('navigation', { name: 'Anos com registros neste bloco' }).getByRole('link', { name: /^2025/ }).click();
    await expect(page.getByLabel('Filtrar nesta lista')).toHaveValue('combustíveis');
    await expect(page.getByText('Soma dos valores:')).toContainText('-R$ 50,25');
  });

  test('os registros filtrados saem em CSV, com a pessoa, a fonte e o valor que a planilha soma (ADR-0153)', async ({ page }) => {
    await page.goto('/politico/cam-900001/despesas/todos?q=combust%C3%ADveis');
    const { nome, linhas } = await baixarCsv(page);
    expect(nome).toBe('despesas-cam-900001-todos-combustiveis.csv');
    const colunas = linhas[0].split(';');
    expect(colunas.slice(0, 2)).toEqual(['Pessoa', 'Id da pessoa']);
    expect(colunas.slice(-3)).toEqual(['Fonte', 'Endereço na fonte', 'Capturado em (UTC)']);
    const registros = linhas.slice(1).map((linha) => linha.split(';'));
    expect(registros.map((r) => r[colunas.indexOf('Valor')])).toEqual(['250,75', '-50,25']);
    expect(registros.every((r) => r[0] === 'Ana Exemplo' && r[1] === 'cam-900001')).toBe(true);
    expect(registros[0][colunas.indexOf('CNPJ do fornecedor')]).toMatch(/^\d{2}\.\d{3}\.\d{3}\/\d{4}-\d{2}$/);
  });

  test('falha de rede no perfil oferece tentar de novo e recupera', async ({ page }) => {
    let falhar = true;
    await page.route('**/dados/politicos/cam-900001.json.gz', (rota) => (falhar ? rota.abort('failed') : rota.continue()));
    await page.goto('/politico/cam-900001');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Não foi possível carregar o perfil');
    falhar = false;
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Ana Exemplo');
  });

  test('perfil inexistente mostra a mensagem de erro', async ({ page }) => {
    await page.goto('/politico/nao-existe');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Perfil não encontrado');
  });
});

test.describe('votações nominais (ADR-0143)', () => {
  test('a lista começa pela primeira casa e pelo ano mais novo, e leva à votação e ao perfil', async ({ page }) => {
    await page.goto('/votacoes');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Votações nominais');
    const tabela = page.getByRole('table', { name: 'Câmara dos Deputados, 2026' });
    await expect(tabela.getByRole('link', { name: 'PL 1/2026' })).toBeVisible();
    await expect(page).toHaveURL(/\/votacoes\?casa=camara&ano=2026$/);

    await tabela.getByRole('link', { name: 'PL 1/2026' }).click();
    await expect(page).toHaveURL(/\/votacao\/camara\/9000001-10$/);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('PL 1/2026');
    await expect(page).toHaveTitle(/^PL 1\/2026 · Câmara dos Deputados/);
    await expect(page.getByRole('link', { name: /Ver na fonte/ })).toHaveAttribute('href', 'https://dadosabertos.camara.leg.br/api/v2/votacoes/9000001-10');

    const partidos = page.getByRole('table', { name: 'Votos por partido na data da votação' });
    await expect(partidos.getByRole('row').nth(1)).toContainText('MDB');
    await expect(partidos.getByRole('row').nth(2)).toContainText('Não (Bloco PlPp...)');
    const bancadas = page.getByRole('region', { name: 'Orientação das bancadas' });
    await expect(bancadas.getByRole('term')).toHaveText(['Sim', 'Não', 'Liberado', 'Sem orientação na fonte']);
    await expect(bancadas.getByRole('definition').nth(1).getByRole('listitem')).toHaveText(['Oposição', 'Bloco PlPp... (PL, PP)']);

    await page.getByRole('link', { name: 'Ana Exemplo' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001$/);
  });

  test('o voto no perfil leva à votação inteira', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    await page.locator('#bloco-votos').getByRole('link', { name: /todos os votos/ }).first().click();
    await expect(page).toHaveURL(/\/votacao\/camara\/9000001-10$/);
    await expect(page.getByRole('table', { name: /3 votos, em ordem alfabética/ })).toBeVisible();
  });

  test('filtra os votos por nome e por voto', async ({ page }) => {
    await page.goto('/votacao/camara/9000001-10');
    const votos = page.getByRole('region', { name: 'Voto de cada pessoa, tabela rolável' });
    await page.getByRole('radio', { name: /^Não/ }).check({ force: true });
    await expect(votos.getByRole('link', { name: 'Ana Exemplo' })).toBeVisible();
    await expect(votos.getByRole('link', { name: 'Bruno Exemplo' })).toHaveCount(0);

    await page.getByLabel(/Filtrar por nome/).fill('bruno');
    await expect(page.getByRole('heading', { name: 'Nenhum voto com esse filtro' })).toBeVisible();
    await page.getByRole('button', { name: 'Limpar o filtro' }).last().click();
    await expect(votos.getByRole('link', { name: 'Bruno Exemplo' })).toBeVisible();
  });

  test('troca de ano e de casa pelo endereço, com a busca mantida', async ({ page }) => {
    await page.goto('/votacoes?casa=camara&ano=2026&q=inexistente');
    await expect(page.getByRole('heading', { name: 'Nenhuma votação com esse filtro' })).toBeVisible();
    await page.getByLabel('Filtrar nesta lista').fill('emenda');
    await page.getByRole('navigation', { name: 'Anos com votações' }).getByRole('link', { name: /2025/ }).click();
    await expect(page).toHaveURL(/ano=2025/);
    await expect(page.getByRole('link', { name: 'PEC 3/2025' })).toBeVisible();
    await expect(page.getByLabel('Filtrar nesta lista')).toHaveValue('emenda');

    await page.getByRole('button', { name: 'Limpar o filtro' }).first().click();
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Assembleia Legislativa do Estado de São Paulo' });
    await expect(page).toHaveURL(/casa=alesp/);
    await expect(page.getByRole('link', { name: 'PL 2/2026' })).toBeVisible();
  });

  test('sem resultado no ano, a mesma busca segue em todos os anos (ADR-0148)', async ({ page }) => {
    await page.goto('/votacoes?casa=camara&ano=2026&q=PEC');
    await page.getByRole('link', { name: 'Procurar em todos os anos' }).click();
    await expect(page).toHaveURL(/casa=camara&ano=todos&q=PEC$/);
    const linhas = page.getByRole('table', { name: 'Câmara dos Deputados, 2025 a 2026' }).getByRole('row');
    await expect(linhas).toHaveCount(2);
    await expect(linhas.nth(1)).toContainText('PEC 3/2025');

    await page.getByRole('button', { name: 'Limpar o filtro' }).first().click();
    await expect(linhas).toHaveCount(4);
    await expect(page.getByRole('link', { name: 'Procurar em todos os anos' })).toHaveCount(0);
  });

  test('todas as casas numa lista só, com a casa de cada votação e a mesma busca (ADR-0152)', async ({ page }) => {
    await page.goto('/votacoes?casa=alesp&ano=2026&q=PL');
    await expect(page.getByRole('link', { name: 'PL 2/2026' })).toBeVisible();
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Todas as casas' });
    await expect(page).toHaveURL(/casa=todas&ano=2026&q=PL$/);
    const linhas = page.getByRole('table', { name: 'Todas as casas, 2026' }).getByRole('row');
    // No mesmo dia, a Câmara vem antes da assembleia.
    await expect(linhas).toHaveCount(3);
    await expect(linhas.nth(1)).toContainText('PL 1/2026');
    await expect(linhas.nth(1)).toContainText('Câmara dos Deputados');
    await expect(linhas.nth(2)).toContainText('PL 2/2026');
    await expect(linhas.nth(2)).toContainText('Assembleia de São Paulo');
    await expect(page.getByLabel('Órgão')).toHaveCount(0);

    await page.getByRole('navigation', { name: 'Anos com votações' }).getByRole('link', { name: /^Todos/ }).click();
    const todas = page.getByRole('table', { name: 'Todas as casas, 2025 a 2026' }).getByRole('row');
    await expect(todas).toHaveCount(4);
    await page.getByLabel('Filtrar nesta lista').fill('assembleia paulo');
    await expect(todas).toHaveCount(2);
    await todas.nth(1).getByRole('link').click();
    await expect(page).toHaveURL(/\/votacao\/alesp\/comissao-900-901$/);
  });

  test('sem resultado numa casa, a mesma busca segue em todas (ADR-0152)', async ({ page }) => {
    await page.goto('/votacoes?casa=alesp&ano=2026&q=leitura');
    await page.getByRole('link', { name: 'Procurar em todas as casas' }).click();
    await expect(page).toHaveURL(/casa=todas&ano=2026&q=leitura$/);
    await expect(page.getByRole('link', { name: 'PL 1/2026' })).toBeVisible();
  });

  test('se a lista de uma casa não vem, a página não mostra uma lista incompleta (ADR-0152)', async ({ page }) => {
    await page.route('**/votacoes/alesp-2026.json.gz', (rota) => rota.abort());
    await page.goto('/votacoes?casa=todas&ano=2026');
    await expect(page.getByRole('heading', { name: 'Não foi possível carregar as votações' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'PL 1/2026' })).toHaveCount(0);

    await page.unroute('**/votacoes/alesp-2026.json.gz');
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await expect(page.getByRole('link', { name: 'PL 2/2026' })).toBeVisible();
  });

  test('a lista filtrada sai em CSV, com o endereço de cada votação (ADR-0153)', async ({ page }) => {
    await page.goto('/votacoes?casa=todas&ano=todos&q=leitura');
    const lista = await baixarCsv(page);
    expect(lista.nome).toBe('votacoes-todas-todos-leitura.csv');
    expect(lista.linhas[0]).toBe('Data;Casa;Órgão;Proposição;Descrição;O que foi votado;Ementa;Temas;Autores;Sim;Não;Outros registros;Total;Página da votação');
    expect(lista.linhas).toHaveLength(2);
    expect(lista.linhas[1]).toMatch(/^2026-06-10;Câmara dos Deputados;Plenário;PL 1\/2026;Aprovado o projeto\.;Texto principal;Institui o Programa.*;"Arte, Cultura e Religião; Educação";"Bruno Exemplo; Comissão Exemplo";1;1;1;3;http.*\/votacao\/camara\/9000001-10$/);
  });

  test('os votos filtrados de uma votação saem em CSV, com a fonte em cada linha (ADR-0153)', async ({ page }) => {
    await page.goto('/votacao/camara/9000001-10');
    await page.getByRole('radio', { name: /^Não/ }).check({ force: true });
    const votos = await baixarCsv(page);
    expect(votos.nome).toBe('votacao-camara-9000001-10-nao.csv');
    expect(votos.linhas).toHaveLength(2);
    expect(votos.linhas[1]).toMatch(/^Câmara dos Deputados;9000001-10;2026-06-10;.*;Ana Exemplo;cam-900001;.*;Não;.*;https:/);
  });

  test('id com maiúscula chega ao arquivo certo, e a votação sem proposição usa a data', async ({ page }) => {
    await page.goto('/votacao/camara/5QgL2');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Votação de 04/03/2026');
    await expect(page.getByRole('link', { name: 'Bruno Exemplo' })).toBeVisible();
  });

  test('a ementa diz do que trata a matéria e entra na busca (ADR-0150)', async ({ page }) => {
    await page.goto('/votacoes?casa=camara&ano=todos&q=leitura escolas');
    const linhas = page.getByRole('table', { name: 'Câmara dos Deputados, 2025 a 2026' }).getByRole('row');
    await expect(linhas).toHaveCount(2);
    await expect(linhas.nth(1)).toContainText('Ementa: Institui o Programa Exemplo de Leitura nas Escolas.');

    await linhas.nth(1).getByRole('link').click();
    const ementa = page.getByRole('region', { name: 'Ementa da matéria' });
    await expect(ementa).toContainText('Institui o Programa Exemplo de Leitura nas Escolas.');
    await expect(ementa.getByRole('link', { name: /Ver a matéria na fonte/ })).toHaveAttribute(
      'href',
      'https://www.camara.leg.br/propostas-legislativas/9000001',
    );

    // Sem ementa na fonte, a seção não aparece.
    await page.goto('/votacao/camara/5QgL2');
    await expect(page.getByRole('heading', { name: 'Votos publicados no site' })).toBeVisible();
    await expect(ementa).toHaveCount(0);
  });

  test('a busca sem resultado lembra que a ementa usa o nome oficial, nas casas com ementa', async ({ page }) => {
    const semResultado = page.getByRole('heading', { name: 'Nenhuma votação com esse filtro' });
    const dica = page.getByText('A ementa usa o nome oficial do assunto');
    await page.goto('/votacoes?casa=camara&ano=2026&q=reforma tributária');
    await expect(semResultado).toBeVisible();
    await expect(dica).toBeVisible();

    await page.goto('/votacoes?casa=alesp&ano=2026&q=reforma tributária');
    await expect(page.getByLabel('Casa legislativa')).toHaveValue('alesp');
    await expect(semResultado).toBeVisible();
    await expect(dica).toHaveCount(0);
  });

  test('a ementa acompanha o voto no perfil, na lista do ano e no lado a lado (ADR-0150)', async ({ page }) => {
    const ementa = 'Ementa: Institui o Programa Exemplo de Leitura nas Escolas.';
    await page.goto('/politico/cam-900001');
    await expect(page.locator('#bloco-votos')).toContainText(ementa);

    await page.goto('/politico/cam-900001/votos/todos?q=leitura');
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText(ementa);

    await page.goto('/comparar?p1=cam-900001&p2=cam-900002&q=leitura');
    await expect(page.getByText('1 de 2 votações em comum')).toBeVisible();
    await expect(page.locator('app-votos-em-comum')).toContainText(ementa);
  });

  test('o tema oficial filtra as votações, acompanha a troca de ano e diz o que ficou de fora (ADR-0154)', async ({ page }) => {
    await page.goto('/votacoes?casa=camara&ano=2026');
    const tema = page.getByLabel('Tema', { exact: true });
    await expect(tema.locator('option')).toHaveText(['Todos', 'Arte, Cultura e Religião', 'Educação']);
    await expect(page.getByText('não ter tema na fonte')).toHaveCount(0);
    await tema.selectOption({ label: 'Educação' });
    await expect(page.getByText('1 de 2 votações')).toBeVisible();
    await expect(page.getByText('Fora deste filtro, por não ter tema na fonte: 1 de 2.')).toBeVisible();
    await expect(page).toHaveURL(/casa=camara&ano=2026&tema=Educa%C3%A7%C3%A3o$/);

    await page.getByRole('navigation', { name: 'Anos com votações' }).getByRole('link', { name: /^Todos/ }).click();
    const linhas = page.getByRole('table', { name: 'Câmara dos Deputados, 2025 a 2026' }).getByRole('row');
    await expect(linhas).toHaveCount(3);
    await expect(linhas.nth(1)).toContainText('Temas: Arte, Cultura e Religião; Educação');
    await expect(linhas.nth(2)).toContainText('Tema (PEC 3/2025): Educação');
    await expect(tema).toHaveValue('Educação');

    // Com o texto, os dois filtros valem juntos, e o botão da lista vazia limpa os dois.
    await page.getByLabel('Filtrar nesta lista').fill('inexistente');
    await expect(page.getByRole('heading', { name: 'Nenhuma votação com esse filtro' })).toBeVisible();
    await page.getByRole('button', { name: 'Limpar o filtro' }).last().click();
    await expect(linhas).toHaveCount(4);
    await expect(tema).toHaveValue('');
  });

  test('o tema fica em todas as casas e sai na casa que não o publica (ADR-0154)', async ({ page }) => {
    await page.goto('/votacoes?casa=camara&ano=2026&tema=Educação');
    const tema = page.getByLabel('Tema', { exact: true });
    await expect(page.getByText('1 de 2 votações')).toBeVisible();
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Todas as casas' });
    await expect(page.getByText('1 de 3 votações')).toBeVisible();
    await expect(page.getByText('Fora deste filtro, por não ter tema na fonte: 2 de 3.')).toBeVisible();
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Assembleia Legislativa do Estado de São Paulo' });
    await expect(page).toHaveURL(/casa=alesp&ano=2026$/);
    await expect(page.getByRole('link', { name: 'PL 2/2026' })).toBeVisible();
    await expect(tema).toHaveCount(0);

    // Tema que não está na lista: o seletor o mostra, e a pessoa pode tirá-lo.
    await page.goto('/votacoes?casa=camara&ano=2025&tema=Turismo');
    await expect(page.getByRole('heading', { name: 'Nenhuma votação com esse filtro' })).toBeVisible();
    await expect(tema).toHaveValue('Turismo');
    await expect(page.getByRole('link', { name: 'Procurar em todos os anos' })).toHaveAttribute('href', /ano=todos&tema=Turismo$/);
    await tema.selectOption({ label: 'Todos' });
    await expect(page.getByRole('link', { name: 'PEC 3/2025' })).toBeVisible();
  });

  test('a votação mostra os temas da matéria, com a fonte, e cada um leva às votações dele (ADR-0154)', async ({ page }) => {
    await page.goto('/votacao/camara/9000001-10');
    const temas = page.getByRole('region', { name: 'Temas da matéria' });
    await expect(temas.getByRole('listitem')).toHaveCount(2);
    await expect(temas.getByRole('link', { name: /Ver os temas na fonte/ })).toHaveAttribute(
      'href',
      'https://dadosabertos.camara.leg.br/api/v2/proposicoes/9000001/temas',
    );
    await temas.getByRole('link', { name: 'Votações com o tema Educação' }).click();
    await expect(page).toHaveURL(/\/votacoes\?casa=camara&ano=todos&tema=Educa%C3%A7%C3%A3o$/);
    await expect(page.getByText('2 de 3 votações')).toBeVisible();

    // Sem tema na fonte, a seção não aparece.
    await page.goto('/votacao/camara/5QgL2');
    await expect(page.getByRole('heading', { name: 'Votos publicados no site' })).toBeVisible();
    await expect(page.getByRole('region', { name: /^Temas? da matéria/ })).toHaveCount(0);
  });

  test('o tema filtra os votos de uma pessoa, os votos em comum e as proposições (ADR-0154)', async ({ page }) => {
    const linhaDosTemas = 'Temas: Arte, Cultura e Religião; Educação';
    const tema = page.getByLabel('Tema', { exact: true });
    await page.goto('/politico/cam-900001');
    await expect(page.locator('#bloco-votos')).toContainText(linhaDosTemas);

    await page.goto('/politico/cam-900001/votos/2026');
    await tema.selectOption({ label: 'Educação' });
    await expect(page.getByText('1 de 2 registros')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText(linhaDosTemas);
    await expect(page.getByText('Fora deste filtro, por não ter tema na fonte: 1 de 2.')).toBeVisible();
    await page.getByRole('navigation', { name: 'Anos com registros' }).getByRole('link', { name: /^Todos/ }).click();
    await expect(page.getByText('2 de 3 registros')).toBeVisible();
    expect((await baixarCsv(page)).nome).toBe('votos-cam-900001-todos-educacao.csv');

    await page.goto('/comparar?p1=cam-900001&p2=cam-900002&ano=todos');
    await expect(page.getByText('3 votações em comum')).toBeVisible();
    await tema.selectOption({ label: 'Arte, Cultura e Religião' });
    await expect(page.getByText('1 de 3 votações em comum')).toBeVisible();
    await expect(page.locator('app-votos-em-comum')).toContainText(linhaDosTemas);
    await expect(page).toHaveURL(/&ano=todos&tema=Arte,%20Cultura%20e%20Religi%C3%A3o$/);

    await page.goto('/politico/cam-900001/proposicoes/2026');
    await expect(page.getByText('REQ 13/2026')).toBeVisible();
    await tema.selectOption({ label: 'Educação' });
    await expect(page.getByText('1 de 2 registros')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText('PL 12/2026');

    await page.goto('/politico/cam-900001/despesas/2026');
    await expect(page.getByRole('heading', { level: 1, name: /Despesas/ })).toBeVisible();
    await expect(page.getByLabel('Filtrar nesta lista')).toBeVisible();
    await expect(tema).toHaveCount(0);
  });

  test('o voto filtra os votos de uma pessoa, vai no endereço e acompanha a troca de ano (ADR-0180)', async ({ page }) => {
    const voto = page.getByRole('radiogroup', { name: 'Voto' });
    const linhas = page.getByRole('table').getByRole('row');
    await page.goto('/politico/cam-900001');
    await page.locator('#bloco-votos').getByRole('link', { name: 'Sim 1' }).click();
    await expect(page).toHaveURL(/\/votos\/todos\?voto=Sim$/);
    await expect(voto.getByRole('radio', { name: 'Sim 1' })).toBeChecked();
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(linhas).toHaveCount(2);
    await expect(page.getByText('A descrição de cada linha diz qual.')).toBeVisible();

    // Sem "force": a página ainda rola para o topo, e o clique precisa esperar.
    await voto.getByRole('radio', { name: 'Não 2' }).check();
    await expect(page).toHaveURL(/\?voto=N%C3%A3o$/);
    await expect(linhas).toHaveCount(3);
    const { nome, linhas: planilha } = await baixarCsv(page);
    expect(nome).toBe('votos-cam-900001-todos-nao.csv');
    expect(planilha).toHaveLength(3);

    // O tema estreita a lista e não muda a conta de cada voto: o site não soma votos por assunto.
    await page.getByLabel('Tema', { exact: true }).selectOption({ label: 'Arte, Cultura e Religião' });
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(voto.getByRole('radio', { name: 'Não 2' })).toBeChecked();
    await page.getByRole('navigation', { name: 'Anos com registros' }).getByRole('link', { name: /^2025/ }).click();
    await expect(page.getByRole('heading', { name: 'Nenhum registro com esse filtro' })).toBeVisible();
    await expect(voto.getByRole('radio', { name: 'Não 1' })).toBeChecked();
    await page.getByRole('button', { name: 'Limpar o filtro' }).last().click();
    await expect(linhas).toHaveCount(2);
    await expect(page).toHaveURL(/\/votos\/2025$/);
  });

  test('o que foi votado filtra os votos de uma pessoa, e a conta de cada voto acompanha (ADR-0182)', async ({ page }) => {
    const objeto = page.getByLabel('O que foi votado', { exact: true });
    const voto = page.getByRole('radiogroup', { name: 'Voto' });
    const linhas = page.getByRole('table').getByRole('row');
    await page.goto('/politico/cam-900001');
    await page.locator('#bloco-votos').getByRole('link', { name: 'Ver só os votos no texto principal' }).click();
    await expect(page).toHaveURL(/\/votos\/todos\?objeto=texto$/);
    await expect(objeto).toHaveValue('texto');
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(linhas).toHaveCount(2);
    await expect(linhas.nth(1)).toContainText('O que foi votado: Texto principal');
    await expect(voto.getByRole('radio', { name: 'Todos 1' })).toBeChecked();
    await expect(voto.getByRole('radio', { name: 'Não 1' })).toBeVisible();
    await expect(voto.getByRole('radio', { name: 'Sim 0' })).toBeVisible();
    await expect(page.getByText('Fora deste filtro, sem classificação: 1 de 3.')).toBeVisible();

    await objeto.selectOption({ label: 'Destaque ou emenda (1)' });
    await expect(page).toHaveURL(/\?objeto=parte$/);
    await voto.getByRole('radio', { name: 'Não 1' }).check();
    await expect(page).toHaveURL(/\?objeto=parte&voto=N%C3%A3o$/);
    const { nome, linhas: planilha } = await baixarCsv(page);
    expect(nome).toBe('votos-cam-900001-todos-destaque-ou-emenda-nao.csv');
    expect(planilha[0]).toContain('O que foi votado');
    expect(planilha[1]).toContain('Destaque ou emenda');

    // Em 2026 não há destaque: a escolha acompanha a troca de ano, com zero, e dá para tirá-la.
    await page.getByRole('navigation', { name: 'Anos com registros' }).getByRole('link', { name: /^2026/ }).click();
    await expect(page.getByRole('heading', { name: 'Nenhum registro com esse filtro' })).toBeVisible();
    await expect(objeto.getByRole('option', { name: 'Destaque ou emenda (0)' })).toHaveAttribute('value', 'parte');
    await page.getByRole('button', { name: 'Limpar o filtro' }).last().click();
    await expect(linhas).toHaveCount(3);
    await expect(page).toHaveURL(/\/votos\/2026$/);

    // Valor que não existe não filtra nada. Outro bloco não tem o filtro.
    await page.goto('/politico/cam-900001/votos/todos?objeto=a-favor');
    await expect(linhas).toHaveCount(4);
    await expect(objeto).toHaveValue('');
    await page.goto('/politico/cam-900001/proposicoes/2026?objeto=texto');
    await expect(page.getByText('REQ 13/2026')).toBeVisible();
    await expect(objeto).toHaveCount(0);
  });

  test('o que foi votado filtra as votações e os votos em comum, e a página da votação explica (ADR-0182)', async ({ page }) => {
    const objeto = page.getByLabel('O que foi votado', { exact: true });
    await page.goto('/votacoes?casa=camara&ano=todos&objeto=parte');
    await expect(page.getByText('1 de 3 votações')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText('O que foi votado: Destaque ou emenda');
    await objeto.selectOption({ label: 'Texto principal (1)' });
    await expect(page).toHaveURL(/objeto=texto$/);
    expect((await baixarCsv(page)).nome).toBe('votacoes-camara-todos-texto-principal.csv');
    // A casa que não diz o que foi votado não herda a escolha.
    await page.getByLabel('Casa legislativa').selectOption('alesp');
    await expect(page).toHaveURL(/\?casa=alesp&ano=(todos|2026)$/);
    await expect(objeto).toHaveCount(0);

    await page.goto('/comparar?p1=cam-900001&p2=cam-900002&ano=todos');
    await expect(page.getByText('3 votações em comum')).toBeVisible();
    await objeto.selectOption({ label: 'Texto principal (1)' });
    await expect(page.getByText('1 de 3 votações em comum')).toBeVisible();
    await expect(page).toHaveURL(/&ano=todos&objeto=texto$/);

    await page.goto('/votacao/camara/8000001-3');
    await expect(page.getByText('O que foi votado: Destaque ou emenda. Um trecho ou uma mudança do texto, votado à parte.')).toBeVisible();
    await page.getByRole('link', { name: 'Como o site classifica a votação' }).click();
    await expect(page).toHaveURL(/\/metodologia#doc-o-que-foi-votado$/);
    await expect(page.locator('#doc-o-que-foi-votado')).toBeInViewport();
    await page.goto('/votacao/alesp/comissao-900-901');
    await expect(page.getByRole('heading', { name: 'Votos publicados no site' })).toBeVisible();
    await expect(page.getByText('O que foi votado')).toHaveCount(0);
  });

  // O filtro vem no endereço: ele já vale antes de a lista chegar, e o leitor de tela não pode ouvir "0 registros".
  for (const [nome, caminho] of [
    ['votos de uma pessoa', '/politico/cam-900001/votos/todos?voto=Sim'],
    ['emendas de um lugar', '/emendas/sp-santa-barbara-d-oeste?q=a'],
    ['destino das emendas de uma pessoa', '/politico/cam-900001/emendas-por-lugar?q=a'],
  ]) {
    test(`a contagem só é anunciada depois que a lista chega: ${nome}`, async ({ page }) => {
      await page.route('**/dados/**', async (rota) => {
        await new Promise((r) => setTimeout(r, 1000));
        await rota.continue();
      });
      await page.addInitScript(() => {
        const ouvidos: string[] = ((window as unknown as { ouvidos: string[] }).ouvidos = []);
        new MutationObserver(() => {
          const texto = document.querySelector('p.sr-only[role="status"]')?.textContent?.trim();
          if (texto?.includes('encontrado') && texto !== ouvidos.at(-1)) {
            ouvidos.push(texto);
          }
        }).observe(document, { childList: true, subtree: true, characterData: true });
      });
      await page.goto(caminho);
      await expect(page.locator('p.sr-only[role="status"]')).toHaveText(/^[1-9][\d.]* .+ encontrados?\.$/, { timeout: 15_000 });
      expect(await page.evaluate(() => (window as unknown as { ouvidos: string[] }).ouvidos)).toHaveLength(1);
    });
  }

  test('voto que a lista não tem aparece com zero, e outro bloco não tem o filtro (ADR-0180)', async ({ page }) => {
    const voto = page.getByRole('radiogroup', { name: 'Voto' });
    await page.goto('/politico/cam-900001/votos/2026?voto=Abstenção');
    await expect(page.getByRole('heading', { name: 'Nenhum registro com esse filtro' })).toBeVisible();
    await expect(voto.getByRole('radio', { name: 'Abstenção 0' })).toBeChecked();
    await voto.getByRole('radio', { name: 'Todos 2' }).check();
    await expect(page.getByRole('table').getByRole('row')).toHaveCount(3);

    // Voto secreto: a fonte deixa o campo vazio.
    await page.goto('/politico/cam-900003/votos/todos?voto=(vazio na fonte)');
    await expect(voto.getByRole('radio', { name: '(vazio na fonte) 2' })).toBeChecked();
    await expect(page.getByRole('table').getByRole('row')).toHaveCount(3);

    await page.goto('/politico/cam-900001/proposicoes/2026?voto=Sim');
    await expect(page.getByText('REQ 13/2026')).toBeVisible();
    await expect(voto).toHaveCount(0);
  });

  test('a votação diz de quem é a matéria, com o perfil de quem tem um (ADR-0155)', async ({ page }) => {
    const autoria = page.getByRole('region', { name: 'Autoria da matéria' });
    await page.goto('/votacao/camara/9000001-10');
    await expect(autoria.getByRole('listitem')).toHaveText(['Bruno Exemplo', 'Comissão Exemplo']);
    await expect(autoria.getByRole('listitem').getByRole('link')).toHaveCount(1);
    await expect(autoria).toContainText('Mais 171 pessoas assinam em apoio.');
    await expect(autoria.getByRole('button')).toHaveCount(0);
    await expect(autoria.getByRole('link', { name: /Ver a autoria na fonte/ })).toHaveAttribute('href', 'https://www.camara.leg.br/propostas-legislativas/9000001');
    await autoria.getByRole('link', { name: 'Bruno Exemplo' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900002$/);

    // A lista longa abre pelo botão, e volta fechada em outra votação.
    await page.goto('/votacao/camara/8000001-3');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('PEC 3/2025');
    await expect(autoria.getByRole('listitem')).toHaveCount(12);
    await expect(autoria).not.toContainText('em apoio');
    await autoria.getByRole('button', { name: 'Mostrar os 14 autores' }).click();
    await expect(autoria.getByRole('listitem')).toHaveCount(14);
    await expect(autoria.getByRole('button')).toHaveCount(0);

    // A descrição só cita outra matéria: a página diz de qual são a ementa e os autores.
    const aviso = page.getByRole('note').filter({ hasText: 'A descrição cita outra matéria: PL 1234/2024.' });
    await expect(aviso).toContainText('são os de PEC 3/2025, em que a votação foi registrada.');
    await page.goto('/votacao/camara/9000001-10');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('PL 1/2026');
    await expect(aviso).toHaveCount(0);

    // Sem autoria na fonte, a seção não aparece.
    await page.goto('/votacao/camara/5QgL2');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Votação de 04/03/2026');
    await expect(page.getByRole('heading', { name: 'Votos publicados no site' })).toBeVisible();
    await expect(autoria).toHaveCount(0);
  });

  test('os autores aparecem nas listas e respondem à busca (ADR-0155)', async ({ page }) => {
    const autoria = 'Autoria: Bruno Exemplo e Comissão Exemplo';
    await page.goto('/votacoes?casa=camara&ano=todos&q=autora 14');
    await expect(page.getByText('1 de 3 votações')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText('Autoria (PEC 3/2025): Ana Exemplo, Pessoa Autora 2, Pessoa Autora 3 e mais 11');
    await expect(page.getByPlaceholder('Proposição, autor ou assunto')).toBeVisible();

    // A casa sem autoria não sugere procurar por autor.
    await page.goto('/votacoes?casa=alesp&ano=2026');
    await expect(page.getByRole('link', { name: 'PL 2/2026' })).toBeVisible();
    await expect(page.getByPlaceholder('Proposição, assunto ou data')).toBeVisible();

    await page.goto('/politico/cam-900001');
    await expect(page.locator('#bloco-votos')).toContainText('Autoria: Bruno Exemplo, Comissão Exemplo, Carla Exemplo e mais 9');

    await page.goto('/politico/cam-900001/votos/todos?q=comissão exemplo');
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText(autoria);

    await page.goto('/comparar?p1=cam-900001&p2=cam-900002&q=comissão exemplo');
    await expect(page.getByText('1 de 2 votações em comum')).toBeVisible();
    await expect(page.locator('app-votos-em-comum')).toContainText(autoria);
  });

  test('as votações da mesma matéria abrem numa lista só, até a pessoa tirar o filtro (ADR-0155)', async ({ page }) => {
    // A segunda votação do projeto só existe aqui: nos outros testes, a conta da lista é a do exemplo do schema.
    await page.route('**/dados/votacoes/camara-2026.json.gz', async (rota) => {
      const lista = JSON.parse(gunzipSync(await (await rota.fetch()).body()).toString('utf-8'));
      lista.votacoes.splice(1, 0, { ...lista.votacoes[0], id: '9000001-4', data: '2026-05-20', descricao: 'Aprovada a urgência.' });
      await rota.fulfill({ json: lista });
    });
    await page.goto('/votacao/camara/9000001-10');
    await page.getByRole('link', { name: 'Ver as 2 votações nominais desta matéria' }).click();
    await expect(page).toHaveURL(/\/votacoes\?casa=camara&ano=todos&materia=9000001$/);
    const linhas = page.getByRole('table', { name: 'Câmara dos Deputados, 2025 a 2026' }).getByRole('row');
    await expect(linhas).toHaveCount(3);
    await expect(page.getByText('Só as votações da matéria PL 1/2026.')).toBeVisible();
    await expect(page.getByText('2 de 4 votações')).toBeVisible();
    expect((await baixarCsv(page)).nome).toBe('votacoes-camara-todos-pl-1-2026.csv');

    // O filtro segue na troca de ano. No ano sem a matéria, a saída é procurar em todos.
    await page.getByRole('navigation', { name: 'Anos com votações' }).getByRole('link', { name: /2025/ }).click();
    await expect(page.getByRole('heading', { name: 'Nenhuma votação com esse filtro' })).toBeVisible();
    await expect(page.getByText('Só as votações da matéria escolhida.')).toBeVisible();
    await expect(page.getByRole('link', { name: 'Procurar em todas as casas' })).toHaveCount(0);
    await page.getByRole('link', { name: 'Procurar em todos os anos' }).click();
    await expect(linhas).toHaveCount(3);
    await page.getByRole('button', { name: 'Ver todas as matérias' }).click();
    await expect(linhas).toHaveCount(5);
    await expect(page).toHaveURL(/\/votacoes\?casa=camara&ano=todos$/);

    // O id é de cada casa: na troca, o filtro sai.
    await page.goto('/votacoes?casa=camara&ano=2026&materia=9000001');
    await expect(page.getByText('2 de 3 votações')).toBeVisible();
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Todas as casas' });
    await expect(page).toHaveURL(/casa=todas&ano=2026$/);
    await expect(page.getByRole('button', { name: 'Ver todas as matérias' })).toHaveCount(0);
  });

  test('a proposição votada leva às votações dela (ADR-0155)', async ({ page }) => {
    await page.goto('/politico/cam-900001/proposicoes/todos');
    const linhas = page.getByRole('table').getByRole('row');
    await expect(linhas).toHaveCount(4);
    await expect(page.getByRole('link', { name: /votaç(ão|ões) nomina/ })).toHaveCount(1);
    await linhas.nth(3).getByRole('link', { name: '1 votação nominal de PEC 3/2025' }).click();
    await expect(page).toHaveURL(/\/votacoes\?casa=camara&ano=todos&materia=8000001$/);
    await expect(page.getByText('1 de 3 votações')).toBeVisible();
    await expect(page.getByRole('table').getByRole('link', { name: 'PEC 3/2025' })).toBeVisible();
  });

  test('o destino filtra os projetos de uma pessoa, sem contagem nas opções (ADR-0183)', async ({ page }) => {
    const destino = page.getByLabel('Até onde foi');
    const linhas = page.getByRole('table').getByRole('row');
    await page.goto('/politico/cam-900001');
    await page.getByRole('link', { name: 'Ver só os projetos que viraram lei ou outra norma' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/proposicoes\/todos\?destino=norma$/);
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(linhas.nth(1)).toContainText('Até onde foi: Virou lei ou outra norma (Lei Ordinária 99999/2026)');
    await expect(linhas.nth(1)).toContainText('Um dos 27 autores');
    await expect(page.getByText('por não ser projeto ou por a situação não dizer: 1 de 3.')).toBeVisible();
    expect((await destino.locator('option').allTextContents()).map((o) => o.trim())).toEqual(['Tudo', 'Virou lei ou outra norma', 'Apensado a outro projeto']);
    const { nome, linhas: csv } = await baixarCsv(page);
    expect(nome).toBe('proposicoes-cam-900001-todos-virou-lei-ou-outra-norma.csv');
    expect(csv.join('\n')).toContain('Lei Ordinária 99999/2026');

    await destino.selectOption({ label: 'Apensado a outro projeto' });
    await expect(page).toHaveURL(/\?destino=apensado$/);
    await expect(linhas.nth(1)).toContainText('PEC 3/2025');
    await expect(linhas.nth(1)).toContainText('Assinou em apoio, sem ser autor');

    // Na troca de ano, o filtro fica: em 2026 nada é apensado, e a opção segue à vista para poder sair.
    await page.getByRole('navigation', { name: 'Anos com registros neste bloco' }).getByRole('link', { name: /^2026/ }).click();
    await expect(page.getByRole('heading', { name: 'Nenhum registro com esse filtro' })).toBeVisible();
    await expect(destino).toHaveValue('apensado');

    // Valor inventado e outro bloco não filtram nada.
    await page.goto('/politico/cam-900001/proposicoes/todos?destino=fracassou');
    await expect(linhas).toHaveCount(4);
    await page.goto('/politico/cam-900001/votos/todos?destino=norma');
    await expect(linhas).toHaveCount(4);
    await expect(destino).toHaveCount(0);
  });

  test('o balanço junta votos, projetos, despesas e emendas de um mandato (ADR-0184)', async ({ page }) => {
    const bloco = (nome: string) => page.getByRole('region', { name: nome, exact: true });
    await page.goto('/politico/cam-900001');
    await page.getByRole('link', { name: 'Balanço do mandato' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/mandato\/2023-02-01$/);
    await expect(page).toHaveTitle('Mandato de 2023 a 2027 · Ana Exemplo · Atuação Pública');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Mandato de 2023 a 2027');
    await expect(page.getByRole('navigation', { name: 'Mandatos desta pessoa' })).toHaveCount(0);

    const votos = bloco('Votos no texto principal');
    await expect(votos.getByRole('row').nth(1)).toContainText('O que foi votado: Texto principal');
    await expect(votos.getByText('O que foi votado: Requerimento')).toHaveCount(0);
    const projetos = bloco('Projetos que viraram lei ou outra norma');
    await expect(projetos.getByRole('row')).toHaveCount(2);
    await expect(projetos.getByRole('row').nth(1)).toContainText('Até onde foi: Virou lei ou outra norma (Lei Ordinária 99999/2026)');
    await expect(projetos.getByRole('row').nth(1)).toContainText('Um dos 27 autores');
    await expect(bloco('Despesas da cota parlamentar')).toContainText('1.500,50');
    await expect(bloco('Emendas individuais ao Orçamento da União').getByRole('row')).toHaveCount(3);
    await votos.getByRole('link', { name: /^2025/ }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/votos\/2025$/);
  });

  test('na troca de mandato, cada registro fica no mandato da data dele (ADR-0184)', async ({ page }) => {
    const bloco = (nome: string) => page.getByRole('region', { name: nome, exact: true });
    const participacao = bloco('Participação em votações nominais');
    const despesas = bloco('Despesas da cota parlamentar');
    const emendas = bloco('Emendas individuais ao Orçamento da União');
    // O link do perfil não vai para a posse prevista.
    await page.goto('/politico/cam-900003');
    await page.getByRole('link', { name: 'Balanço do mandato' }).click();
    await expect(page).toHaveURL(/\/mandato\/2023-02-01$/);
    await expect(participacao.getByRole('row').nth(1)).toContainText('2023');
    await expect(participacao).toContainText('A de 2023 soma este mandato e o de 2019 a 2023.');
    await expect(despesas.getByRole('row')).toHaveCount(2);
    await expect(despesas.locator('.estatisticas')).toContainText('200,00');
    await expect(emendas.getByRole('row').nth(1)).toContainText('2024');

    await emendas.getByRole('link', { name: 'mandato de 2019 a 2023' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Mandato de 2019 a 2023');
    await expect(participacao.getByRole('row')).toHaveCount(2);
    await expect(participacao.getByRole('row').nth(1)).toContainText('2022');
    await expect(despesas.locator('.estatisticas')).toContainText('150,00');
    await expect(emendas.getByRole('row')).toHaveCount(2);
    await expect(emendas.getByRole('row').nth(1)).toContainText('2023');
    await expect(page.getByText('Os registros desta pessoa no site começam em 2022.')).toBeVisible();
    const mandatos = page.getByRole('navigation', { name: 'Mandatos desta pessoa' }).getByRole('link');
    await expect(mandatos).toHaveCount(2);
    await expect(mandatos.nth(1)).toHaveAttribute('aria-current', 'page');
  });

  test('o balanço diz quando não há mandato, e não afirma que falta voto quando a lista não carrega (ADR-0184)', async ({ page }) => {
    await page.goto('/politico/cam-900003/mandato/2015-02-01');
    await expect(page.getByRole('heading', { name: 'Mandato não encontrado' })).toBeVisible();
    await expect(page.locator('main').getByRole('link', { name: '2023 a 2027' })).toBeVisible();
    await page.goto('/politico/tse-990000000010');
    await expect(page.getByRole('link', { name: /Balanço do mandato/ })).toHaveCount(0);
    await page.goto('/politico/tse-990000000010/mandato/2023-01-01');
    await expect(page.getByText('O balanço existe só para mandatos de parlamentar já iniciados.')).toBeVisible();
    await page.goto('/politico/nao-existe/mandato/2023-02-01');
    await expect(page.getByRole('heading', { name: 'Mandato não carregado' })).toBeVisible();

    await page.route('**/dados/votacoes/camara-*', (rota) => rota.abort());
    await page.goto('/politico/cam-900001/mandato/2023-02-01');
    await expect(page.getByText('Não foi possível carregar os votos.')).toBeVisible();
    await expect(page.getByText('Nenhum registro deste mandato no texto principal.')).toHaveCount(0);
    await expect(page.getByText('Lei Ordinária 99999/2026')).toBeVisible();
    await page.unroute('**/dados/votacoes/camara-*');
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await expect(page.getByText('O que foi votado: Texto principal').first()).toBeVisible();
  });

  test('a matéria escrita por extenso responde pela sigla nas três buscas de votos (ADR-0151)', async ({ page }) => {
    const q = 'q=PL 1234/2024';
    await page.goto(`/votacoes?casa=camara&ano=todos&${q}`);
    await expect(page.getByText('1 de 3 votações')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText('PEC 3/2025');

    await page.goto(`/politico/cam-900001/votos/todos?${q}`);
    await expect(page.getByText('1 de 3 registros')).toBeVisible();
    await expect(page.getByRole('table').getByRole('row').nth(1)).toContainText('PEC 3/2025');

    await page.goto(`/comparar?p1=cam-900001&p2=cam-900002&ano=2025&${q}`);
    await expect(page.locator('app-votos-em-comum').getByRole('row').nth(1)).toContainText('PEC 3/2025');
  });

  test('sem a lista da casa, os votos aparecem do mesmo jeito, só que sem a ementa', async ({ page }) => {
    await page.route('**/dados/votacoes/camara-2026.json.gz', (rota) => rota.abort());
    await page.goto('/politico/cam-900001/votos/2026');
    const linhas = page.getByRole('table').getByRole('row');
    await expect(linhas).toHaveCount(3);
    await expect(linhas.nth(1)).toContainText('PL 1/2026');
    await expect(linhas.nth(1)).not.toContainText('Ementa');
  });

  test('votação que não existe mostra a mensagem de erro', async ({ page }) => {
    await page.goto('/votacao/camara/nao-existe');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Votação não encontrada');
    await page.getByRole('link', { name: 'Ver as votações' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Votações nominais');
  });
});

test.describe('eleitos de uma eleição geral (ADR-0145)', () => {
  const lista = (page: Page) => page.getByRole('region', { name: 'Eleitos, tabela rolável' });

  test('a página inicial leva à lista, na ordem dos cargos, com o que falta na fonte', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('navigation', { name: 'Pelo assunto' }).getByRole('link', { name: 'Eleitos em 2026' }).click();
    await expect(page).toHaveURL(/\/eleitos\/2026$/);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Eleitos em 2026');
    await expect(page).toHaveTitle(/^Eleitos em 2026/);
    await expect(page.getByText('Amapá: deputado(a) estadual.')).toBeVisible();

    const linhas = lista(page).getByRole('row');
    await expect(linhas).toHaveCount(6);
    // Presidente, governador, senador e deputados federais, estes por estado e nome.
    for (const [i, nome] of ['Jorge Exemplo', 'Elisa Exemplo', 'Carla Exemplo', 'Ana Exemplo', 'Heitor Exemplo'].entries()) {
      await expect(linhas.nth(i + 1)).toContainText(nome);
    }
    await expect(linhas.nth(1)).toContainText('Governador(a), SP');
    await expect(linhas.nth(2)).toContainText('Nenhum no site');
  });

  test('os filtros ficam no endereço, valem para a contagem por partido e voltam com o botão Voltar', async ({ page }) => {
    await page.goto('/eleitos/2026');
    await page.getByLabel('Eleito(a) para').selectOption({ label: 'Deputado(a) federal' });
    await expect(lista(page).getByRole('row')).toHaveCount(3);
    // Com o cargo escolhido, só resta o estado de quem foi eleito para ele.
    await expect(page.getByLabel('Estado').getByRole('option')).toHaveText(['Todos', 'São Paulo']);

    await page.getByText('Contagem por partido e cargo').click();
    const partidos = page.getByRole('table', { name: 'Eleitos por partido e cargo, com os filtros da página' });
    await expect(partidos.getByRole('row')).toHaveCount(4);
    await expect(partidos.getByRole('row').last()).toContainText(/Todos os partidos.*2/);

    await page.getByLabel('Cargo hoje').selectOption({ label: 'Outro cargo' });
    await expect(page).toHaveURL(/\/eleitos\/2026\?cargo=deputado_federal&hoje=outro$/);
    await lista(page).getByRole('link', { name: 'Heitor Exemplo' }).click();
    await expect(page).toHaveURL(/\/politico\/alesp-900008$/);
    await page.goBack();
    await expect(lista(page).getByRole('row')).toHaveCount(2);
    await expect(page.getByLabel('Cargo hoje')).toHaveValue('outro');

    await page.getByLabel('Filtrar por nome').fill('ninguém');
    await expect(page.getByRole('heading', { name: 'Ninguém com esses filtros' })).toBeVisible();
    await page.getByRole('button', { name: 'Limpar os filtros' }).click();
    await expect(lista(page).getByRole('row')).toHaveCount(6);
    await expect(page).toHaveURL(/\/eleitos\/2026$/);
  });

  test('valor que a lista não tem não filtra nada, e eleição sem lista diz isso', async ({ page }) => {
    await page.goto('/eleitos/2026?cargo=prefeito&uf=XX&q=exemplo');
    await expect(lista(page).getByRole('row')).toHaveCount(6);
    await expect(page).toHaveURL(/\/eleitos\/2026\?q=exemplo$/);

    await page.goto('/eleitos/2022');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Não há lista de eleitos de 2022');
    await page.getByRole('link', { name: 'Ver os eleitos em 2026' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Eleitos em 2026');
  });
});

test.describe('casas legislativas por partido (ADR-0147)', () => {
  const tabela = (page: Page) => page.getByRole('table', { name: 'Por partido, em ordem alfabética' });

  test('mostra quem está na casa e quem foi eleito, e cada número leva aos nomes', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('navigation', { name: 'Pelo assunto' }).getByRole('link', { name: 'Casas legislativas, por partido' }).click();
    await expect(page).toHaveURL(/\/casas\/camara-dos-deputados$/);
    await expect(page).toHaveTitle(/^Câmara dos Deputados, por partido/);

    const linhas = tabela(page).getByRole('row');
    await expect(linhas).toHaveCount(4);
    for (const [i, celulas] of [['MDB', /^1 /, '0', '0'], ['PL', /^2 /, /^1 /, '1'], ['PT', /^1 /, /^1 /, '0']].entries()) {
      await expect(linhas.nth(i + 1).getByRole('cell')).toHaveText(celulas);
    }

    await linhas.nth(2).getByRole('link', { name: '2 do partido PL: ver quem são' }).click();
    await expect(page).toHaveURL(/\/\?cargo=deputado_federal&partido=PL$/);
    await expect(page.getByRole('link', { name: /Carla Exemplo/ })).toBeVisible();
    await page.goBack();
    await linhas.nth(3).getByRole('link', { name: '1 pelo partido PT: ver quem são' }).click();
    await expect(page).toHaveURL(/\/eleitos\/2026\?cargo=deputado_federal&partido=PT$/);
    await expect(page.getByRole('link', { name: 'Heitor Exemplo' })).toBeVisible();
  });

  test('o seletor troca de casa, e a casa sem eleição em 2026 só mostra hoje', async ({ page }) => {
    await page.goto('/casas/senado');
    await expect(page.getByText('um terço das cadeiras não estava em disputa')).toBeVisible();
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Câmara Municipal de São Paulo' });
    await expect(page).toHaveURL(/\/casas\/camara-municipal-3550308$/);
    await expect(tabela(page).getByRole('columnheader')).toHaveText(['Partido', 'Em exercício hoje']);
    await expect(page.getByText('Não houve eleição municipal em 2026')).toBeVisible();
  });

  test('depois da posse, a última coluna fala de quem exerce o cargo', async ({ page }) => {
    await page.route('**/dados/index.json', async (rota) => {
      const resposta = await rota.fetch();
      await rota.fulfill({ response: resposta, json: { ...(await resposta.json()), gerado_em: '2027-02-01T03:10:00Z' } });
    });
    await page.goto('/casas/camara-dos-deputados');
    await expect(tabela(page).getByRole('columnheader')).toHaveText(['Partido', 'Em exercício hoje', 'Eleitos em 2026', 'Destes, em exercício']);
  });

  test('casa que não existe abre a primeira, com o endereço dela', async ({ page }) => {
    await page.goto('/casas/nao-existe');
    await expect(page.getByRole('heading', { level: 2, name: 'Câmara dos Deputados' })).toBeVisible();
    await expect(page).toHaveURL(/\/casas\/camara-dos-deputados$/);
  });
});

test.describe('lado a lado', () => {
  test('põe dois parlamentares da mesma casa lado a lado', async ({ page }) => {
    await page.goto('/comparar');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Lado a lado');

    await page.getByLabel('Escolha o primeiro parlamentar:').fill('Ana');
    await page.getByRole('button', { name: /Ana Exemplo/ }).click();
    await page.getByLabel('Escolha o segundo parlamentar:').fill('Bruno');
    await page.getByRole('button', { name: /Bruno Exemplo/ }).click();

    const comparativo = page.getByRole('region', { name: 'Dados comparativos' });
    await expect(comparativo).toContainText('Ana Exemplo');
    await expect(comparativo).toContainText('Bruno Exemplo');
  });

  test('mostra o voto de cada pessoa nas mesmas votações (ADR-0149)', async ({ page }) => {
    await page.goto('/comparar?p1=cam-900001&p2=cam-900002');
    const linhas = page.getByRole('region', { name: 'Votos nas mesmas votações, tabela rolável' }).getByRole('row');
    await expect(linhas).toHaveCount(3);
    await expect(linhas.nth(0).getByRole('columnheader')).toHaveText(['Data', 'Votação', 'Ana Exemplo', 'Bruno Exemplo']);
    await expect(linhas.nth(1).getByRole('cell')).toHaveText(['10/06/2026', /^\s*PL 1\/2026/, 'Não', 'Sim']);

    await page.getByLabel('Mostrar').selectOption({ label: 'Mesmo voto' });
    await expect(linhas).toHaveCount(2);
    await expect(linhas.nth(1).getByRole('cell')).toHaveText(['04/03/2026', /Votação de 04\/03\/2026/, 'Sim', 'Sim']);

    await page.getByLabel('Ano', { exact: true }).selectOption({ label: 'Todos' });
    await page.getByLabel('Mostrar').selectOption({ label: 'Votos diferentes' });
    await expect(linhas).toHaveCount(3);
    await expect(linhas.nth(2)).toContainText('PEC 3/2025');
    await expect(page.getByText('2 de 3 votações em comum')).toBeVisible();

    // As escolhas ficam no endereço, também depois de trocar os lados e de abrir uma votação.
    await expect(page).toHaveURL(/p1=cam-900001&p2=cam-900002&ano=todos&votos=diferente$/);
    await page.getByRole('button', { name: 'Trocar os lados' }).click();
    await expect(linhas.nth(1).getByRole('cell')).toHaveText(['10/06/2026', /^\s*PL 1\/2026/, 'Sim', 'Não']);
    await linhas.nth(1).getByRole('link', { name: 'PL 1/2026' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('PL 1/2026');
    await page.goBack();
    await expect(page.getByText('2 de 3 votações em comum')).toBeVisible();

    const { nome, linhas: baixadas } = await baixarCsv(page);
    expect(nome).toBe('votos-cam-900002-cam-900001-todos-diferente.csv');
    expect(baixadas[0]).toBe('Data;Proposição;Descrição;O que foi votado;Ementa;Temas;Autores;Bruno Exemplo;Ana Exemplo;Página da votação');
    expect(baixadas[1]).toMatch(/^2026-06-10;PL 1\/2026;.*;Sim;Não;http.*\/votacao\/camara\/9000001-10$/);
  });

  test('registro que não é voto aberto fica fora da comparação', async ({ page }) => {
    // Na única votação das duas, o voto de uma está vazio na fonte.
    await page.goto('/comparar?p1=cam-900001&p2=cam-900003&ano=2026');
    const votos = page.locator('app-votos-em-comum');
    await expect(votos.getByText('(vazio na fonte)')).toBeVisible();
    for (const opcao of ['Mesmo voto', 'Votos diferentes']) {
      await votos.getByLabel('Mostrar').selectOption({ label: opcao });
      await expect(votos.getByRole('heading', { name: 'Nenhuma votação com esse filtro' })).toBeVisible();
    }
  });
});

test.describe('quem me representa (ADR-0185)', () => {
  test('o município traz quem está no cargo nele, no estado e no Congresso', async ({ page }) => {
    const bloco = (nome: string) => page.getByRole('region', { name: nome, exact: true });
    await page.goto('/');
    await page.getByRole('navigation', { name: 'Pelo assunto' }).getByRole('link', { name: 'Quem me representa' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Quem me representa');
    await page.getByLabel('Seu município').fill('santa barbara');
    await expect(page).toHaveURL(/\/representantes\?q=santa\+barbara$/);
    await page.getByRole('link', { name: "Santa Bárbara d'Oeste (SP)" }).click();
    await expect(page).toHaveURL(/\/representantes\/sp-santa-barbara-d-oeste$/);
    await expect(page).toHaveTitle("Quem representa Santa Bárbara d'Oeste (SP) · Atuação Pública");

    await expect(bloco('No município')).toContainText('O site ainda não tem os dados da prefeitura nem da câmara deste município.');
    await expect(bloco('No estado').getByRole('link', { name: /Gabriela Exemplo/ })).toBeVisible();
    await expect(bloco('No estado').getByRole('link', { name: /Irene Exemplo/ })).toHaveCount(0); // é de Santa Catarina
    await expect(bloco('No Congresso Nacional').getByRole('link')).toHaveText([/Fabio Exemplo/, /Ana Exemplo/, /Bruno Exemplo/]);
    await expect(bloco('Na Presidência da República')).toContainText('O site não tem registro de quem está neste cargo hoje.');
    await expect(page.getByRole('link', { name: 'Emendas que chegaram ao município' })).toHaveAttribute('href', /\/emendas\/sp-santa-barbara-d-oeste$/);

    await page.getByRole('navigation', { name: 'Você está em' }).getByRole('link', { name: 'São Paulo' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Quem representa o Estado de São Paulo');
    await expect(bloco('No município')).toHaveCount(0);
    await bloco('No Congresso Nacional').getByRole('link', { name: /Ana Exemplo/ }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001$/);
  });

  test('sem o arquivo dos municípios, os estados continuam, e lugar que não existe tem saída', async ({ page }) => {
    await page.goto('/representantes?q=zzzz');
    await expect(page.getByRole('heading', { name: 'Nenhum município com essa busca' })).toBeVisible();
    await page.goto('/representantes/xx-exemplo');
    await expect(page.getByRole('heading', { name: 'Lugar não encontrado' })).toBeVisible();

    await page.route('**/dados/emendas/index.json.gz', (rota) => rota.abort());
    await page.goto('/representantes/rn-campo-grande');
    await expect(page.getByRole('heading', { name: 'Não foi possível carregar a página' })).toBeVisible();
    await page.getByRole('link', { name: 'Procurar o município' }).click();
    await page.getByLabel('Seu município').fill('campo');
    await expect(page.getByRole('heading', { name: 'Não foi possível carregar os municípios' })).toBeVisible();
    await page.getByRole('link', { name: 'Distrito Federal' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Quem representa o Distrito Federal');
    await expect(page.getByRole('region', { name: 'No Distrito Federal', exact: true })).toContainText('Deputado(a) distrital');
  });
});

test.describe('emendas por lugar (ADR-0159)', () => {
  const numero = (page: Page, rotulo: string) => page.locator('.estatistica', { hasText: rotulo }).locator('dd');

  test('a busca acha o município pelo nome, pelo nome que a fonte usa e pelo estado', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('navigation', { name: 'Pelo assunto' }).getByRole('link', { name: 'Emendas por município' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Emendas por município');
    const achados = page.getByRole('table', { name: 'Municípios e governos de estado encontrados' }).getByRole('row');
    await expect(page.getByText('A lista aparece depois da busca ou da escolha do estado.')).toBeVisible();
    await expect(achados).toHaveCount(0);
    await expect(page.getByRole('table', { name: 'Valores das emendas individuais por ano do orçamento' }).getByRole('row')).toHaveCount(4);

    const busca = page.getByRole('searchbox', { name: 'Município', exact: true });
    for (const q of ['campo grande', 'augusto severo', 'CAMPO rn']) {
      await busca.fill(q);
      await expect(achados, q).toHaveCount(2);
      await expect(achados.nth(1)).toContainText('Campo Grande (RN)');
      await expect(achados.nth(1)).toContainText('Na fonte: Augusto Severo');
    }
    await page.getByLabel('Estado', { exact: true }).selectOption({ label: 'São Paulo' });
    await expect(page.getByRole('heading', { name: 'Nenhum município com essa busca' })).toBeVisible();
    await busca.fill('');
    await expect(achados).toHaveCount(3);
    await expect(achados.nth(1)).toContainText('Governo de São Paulo');
    await expect(achados.nth(2)).toContainText("Santa Bárbara d'Oeste (SP)");
    await expect(page).toHaveURL(/\/emendas\?uf=SP$/);
  });

  test('o lugar diz quem propôs e quem recebeu, em ordem alfabética, por ano e por quem recebeu', async ({ page }) => {
    await page.goto('/emendas?q=santa');
    await page.getByRole('link', { name: "Santa Bárbara d'Oeste (SP)" }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText("Santa Bárbara d'Oeste (SP)");
    const linhas = page.getByRole('table', { name: /Emendas recebidas em Santa Bárbara/ }).getByRole('row');
    await expect(linhas).toHaveCount(4);
    await expect(linhas.nth(1)).toContainText('Ana Exemplo');
    await expect(linhas.nth(1)).toContainText('ASSOCIACAO DE EXEMPLO');
    await expect(linhas.nth(2)).toContainText('FUNDO MUNICIPAL DE EXEMPLO');
    await expect(linhas.nth(3)).toContainText('Beltrano Exemplo');
    await expect(numero(page, 'Autores')).toHaveText('2');
    await expect(numero(page, 'Emendas')).toHaveText('2');
    await expect(numero(page, 'Soma do que foi recebido')).toContainText('261.500,25');

    // O orçamento de 2024 tem dinheiro da saúde sem município na fonte. O de 2026, não.
    const aviso = page.getByText('Falta dinheiro nesta soma.');
    await expect(aviso).toBeVisible();
    await page.getByRole('navigation', { name: 'Anos do orçamento' }).getByRole('link', { name: /^2026/ }).click();
    await expect(page).toHaveURL(/\/emendas\/sp-santa-barbara-d-oeste\?ano=2026$/);
    await expect(linhas).toHaveCount(3);
    await expect(aviso).toHaveCount(0);

    await page.getByLabel('Quem recebeu', { exact: true }).selectOption({ label: 'Só as entidades' });
    await expect(linhas).toHaveCount(2);
    await expect(numero(page, 'Soma do que foi recebido')).toContainText('60.000,00');
    await expect(page).toHaveURL(/\/emendas\/sp-santa-barbara-d-oeste\?quem=entidades&ano=2026$/);
  });

  test('a emenda mostra os valores e quem recebeu, sem nome de pessoa', async ({ page }) => {
    await page.goto('/politico/cam-900001/emendas/2026');
    await page.getByRole('link', { name: 'ver quem recebeu da emenda nº 0001 de 2026' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Emenda nº 0001 de 2026');
    await expect(page.locator('.lead').getByRole('link', { name: 'Ana Exemplo' })).toHaveAttribute('href', '/politico/cam-900001');
    await expect(numero(page, 'Pago').first()).toContainText('300.000,00');
    const linhas = page.getByRole('table', { name: /Quem recebeu dinheiro da emenda/ }).getByRole('row');
    await expect(linhas).toHaveCount(4);
    await expect(linhas.nth(3)).toContainText('UNIVERSIDADE FEDERAL DE EXEMPLO');
    await expect(page.getByText('Mais 2 pessoas ou empresários individuais receberam R$ 9.000,00. O site não publica o nome.')).toBeVisible();
    await expect(page.getByText('Outros R$ 1.000,00 foram a quem a fonte não identifica por CNPJ.')).toBeVisible();
    await expect(page.getByText('Os dois arquivos da fonte não fecham')).toHaveCount(0);
    await linhas.nth(1).getByRole('link', { name: "Santa Bárbara d'Oeste (SP)" }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText("Santa Bárbara d'Oeste (SP)");

    await page.goto('/emenda/202590000001');
    await expect(page.getByText('Os dois arquivos da fonte não fecham nesta emenda: o pago e os restos a pagar pagos somam R$ 500.000,00.')).toBeVisible();
    await page.goto('/emenda/202690000002');
    await expect(page.getByText('Nada foi pago até a captura.')).toBeVisible();
    await expect(page.getByText('Autoria nesta emenda, na fonte: PESSOA EXEMPLO')).toBeVisible();
  });

  test('do perfil aos lugares que receberam, e do lugar às emendas da pessoa', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    await page.getByRole('link', { name: 'Ver para quais municípios e estados foi o dinheiro das emendas' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/emendas-por-lugar$/);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Para onde foi o dinheiro das emendas');
    const linhas = page.getByRole('table', { name: /receberam emendas de Ana Exemplo/ }).getByRole('row');
    await expect(linhas).toHaveCount(4);
    await expect(linhas.nth(1)).toContainText('Campo Grande (RN)');
    await expect(linhas.nth(2)).toContainText('Governo de São Paulo');
    await expect(linhas.nth(3)).toContainText("Santa Bárbara d'Oeste (SP)");
    await expect(numero(page, 'Recebido por eles')).toContainText('749.989,50');
    const fora = page.getByRole('region', { name: 'O que foi pago e fica fora da lista de lugares' });
    await expect(fora.getByRole('definition')).toHaveText(['R$ 10.000,00', 'R$ 30.000,00', 'R$ 9.000,00', 'R$ 1.000,00']);

    await page.getByRole('navigation', { name: 'Anos do orçamento' }).getByRole('link', { name: /^2026/ }).click();
    await expect(linhas).toHaveCount(2);
    await linhas.nth(1).getByRole('link').click();
    await expect(page).toHaveURL(/\/emendas\/sp-santa-barbara-d-oeste\?ano=2026&q=Ana(%20|\+)Exemplo$/);
    await expect(page.getByRole('table', { name: /Emendas recebidas em/ }).getByRole('row')).toHaveCount(3);
  });

  test('as listas saem em CSV com a fonte de cada linha (ADR-0153)', async ({ page }) => {
    await page.goto('/emendas/sp-santa-barbara-d-oeste?quem=entidades');
    await expect(page.getByRole('row')).toHaveCount(3);
    const doLugar = await baixarCsv(page);
    expect(doLugar.nome).toBe('emendas-sp-santa-barbara-d-oeste-entidades-todos.csv');
    expect(doLugar.linhas[1]).toMatch(/^Santa Bárbara d'Oeste \(SP\);Ana Exemplo;cam-900001;Emenda 202690000001;2026;.*;ASSOCIACAO DE EXEMPLO;33\.000\.167\/0001-01;sim;60000;2026-04;.*\/emenda\/202690000001;cgu-portal-arquivos;/);

    await page.goto('/politico/cam-900001/emendas-por-lugar');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Para onde foi o dinheiro das emendas');
    const daPessoa = await baixarCsv(page);
    expect(daPessoa.nome).toBe('emendas-por-lugar-cam-900001-todos.csv');
    expect(daPessoa.linhas[1]).toMatch(/^Ana Exemplo;cam-900001;Campo Grande \(RN\);RN;1;2025;89989,5;.*\/emendas\/rn-campo-grande;cgu-portal-arquivos;/);

    await page.goto('/emenda/202690000001');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Emenda nº 0001 de 2026');
    const daEmenda = await baixarCsv(page);
    expect(daEmenda.nome).toBe('emenda-202690000001.csv');
    expect(daEmenda.linhas).toHaveLength(4);
  });

  test('endereço sem página diz que não achou, e a falha de rede oferece tentar de novo', async ({ page }) => {
    await page.goto('/emendas/sp-exemplo');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Lugar não encontrado');
    await page.goto('/emenda/202690009999');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Emenda não encontrada');
    await page.goto('/emenda/abc');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Emenda não encontrada');
    await page.goto('/politico/cmsp-940012/emendas-por-lugar');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Emendas não encontradas');

    let falhar = true;
    await page.route('**/dados/emendas/index.json.gz', (rota) => (falhar ? rota.abort('failed') : rota.continue()));
    await page.goto('/emendas?uf=RN');
    await expect(page.getByRole('heading', { name: 'Não foi possível carregar os municípios' })).toBeVisible();
    falhar = false;
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await expect(page.getByRole('link', { name: 'Campo Grande (RN)' })).toBeVisible();
  });
});

test.describe('apoio a emendas de comissão e de relator (ADR-0186)', () => {
  test('o perfil leva aos empenhos que a pessoa apoiou, com os outros apoiadores e as contas separadas', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    await page.getByRole('link', { name: 'Empenhos de emendas de comissão e de relator que esta pessoa apoiou' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/emendas-apoiadas$/);
    await expect(page).toHaveTitle('Emendas de comissão e de relator · Ana Exemplo · Atuação Pública');
    const principal = page.getByRole('main');
    await expect(principal).toContainText('Apoiar não é ser autor.');
    // O apoio dado anos depois, para continuar a execução, não se soma ao de quem solicita.
    await expect(principal).toContainText('também por quem não tinha mandato na época');
    const contas = principal.getByRole('region', { name: /^Contas dos apoios/ }).getByRole('row');
    await expect(contas.nth(1)).toHaveText(/2024 em diante\s*2\s*R\$\s*40\.000,00\s*R\$\s*100\.000,00/);
    await expect(contas.nth(2)).toHaveText(/para continuar a execução\s*1\s*R\$\s*5\.000,00\s*R\$\s*0,00/);
    const linhas = principal.getByRole('region', { name: /^Empenhos de emendas/ }).getByRole('row');
    await expect(linhas).toHaveCount(5);
    await expect(linhas.nth(1)).toContainText('Comissão do Esporte, 2025');
    await expect(linhas.nth(1)).toContainText('Nenhum');
    await expect(linhas.nth(2)).toContainText('Bruno Exemplo, Suplente Exemplo');
    await expect(linhas.nth(3)).toContainText('Não identificado por CNPJ na fonte');
    await expect(linhas.nth(4)).toContainText('Apoio para continuar a execução');
    await expect(linhas.nth(4)).toContainText('Apoio informado em 06/03/2025');
    await expect(linhas.nth(4)).toContainText('Ana Exemplo retirou o apoio');
    await expect(linhas.nth(4)).toContainText(/Cancelado: R\$\s*60\.000,00/);

    await page.getByRole('navigation', { name: 'Anos do orçamento' }).getByRole('link', { name: /^2020/ }).click();
    await expect(page).toHaveURL(/emendas-apoiadas\?ano=2020$/);
    await expect(linhas).toHaveCount(3);
    await page.goBack();
    await linhas.nth(2).getByRole('link', { name: 'Bruno Exemplo' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900002$/);
  });

  test('o município mostra quem apoiou o que chegou nele, e o lugar sem apoio diz isso', async ({ page }) => {
    await page.goto('/emendas/sp-santa-barbara-d-oeste');
    await page.getByRole('link', { name: 'Emendas de comissão e de relator para este lugar' }).click();
    await expect(page).toHaveURL(/\/emendas\/sp-santa-barbara-d-oeste\/comissao-e-relator$/);
    const principal = page.getByRole('main');
    await expect(principal.locator('.estatistica')).toHaveText([/Empenhos\s*3/, /Apoiadores\s*3/, /Valor pago\s*R\$\s*140\.000,00/]);
    await expect(principal.getByRole('row').nth(2)).toContainText('Ana Exemplo, Bruno Exemplo, Suplente Exemplo');
    await expect(principal.getByRole('row').nth(3)).toContainText('Ana Exemplo (apoio retirado)');
    await page.goto('/emendas/sp/comissao-e-relator');
    await expect(page.getByRole('heading', { name: 'Nenhum empenho com apoio informado' })).toBeVisible();
    await page.goto('/politico/cam-000000/emendas-apoiadas');
    await expect(page.getByRole('heading', { name: 'Emendas não encontradas' })).toBeVisible();
  });
});

test.describe('o que o site tem de cada casa (ADR-0191)', () => {
  test('a tabela diz os anos de cada dado e o que não tem registro', async ({ page }) => {
    await page.goto('/casas/camara-dos-deputados');
    const secao = page.getByRole('region', { name: 'O que o site tem de cada casa' });
    const camara = secao.getByRole('row').filter({ hasText: 'Câmara dos Deputados' });
    await expect(camara).toContainText('2025 a 2026');
    await expect(camara).toContainText('com registro');
    const exemplo = secao.getByRole('row').filter({ hasText: 'Assembleia Legislativa do Estado de Exemplo' });
    await expect(exemplo).toContainText('2023 a 2026');
    await expect(exemplo).toContainText('sem registro');
    await secao.getByRole('link', { name: 'Fontes e limites de cada casa' }).click();
    await expect(page).toHaveURL(/\/fontes$/);
  });
});

test.describe('contexto para quem consulta (ADR-0190)', () => {
  test('a votação leva à explicação, com os quóruns e o artigo de cada regra', async ({ page }) => {
    await page.goto('/votacao/camara/9000001-10');
    await page.getByRole('main').getByRole('link', { name: 'Como funciona uma votação' }).click();
    await expect(page).toHaveURL(/\/como-funciona$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Como funciona uma votação' })).toBeVisible();
    await expect(page.getByRole('row').filter({ hasText: 'Três quintos' })).toContainText('308');
    await page.getByRole('main').getByRole('link', { name: 'metodologia' }).click();
    await expect(page).toHaveURL(/\/metodologia$/);
  });

  test('a página de partidos mostra as regras antes de 1995, com o texto oficial', async ({ page }) => {
    await page.goto('/partidos');
    const secao = page.getByRole('region', { name: 'As regras antes de 1995' });
    await expect(secao.getByRole('listitem')).toHaveCount(8);
    await expect(secao.getByRole('listitem').first()).toContainText('02/12/1937');
    await expect(secao.getByRole('link', { name: /Ato Institucional 2/ })).toHaveAttribute('href', 'https://legis.senado.leg.br/norma/584054');
  });
});

test.describe('discursos na votação (ADR-0189)', () => {
  test('a votação separa os discursos do dia pelo voto de quem falou', async ({ page }) => {
    await page.goto('/votacao/camara/9000001-10');
    const secao = page.getByRole('region', { name: 'Discursos sobre a matéria no dia' });
    await expect(secao.locator('summary')).toHaveText([/De quem votou Sim: 1 discurso/, /De quem votou Não: 1 discurso/, /não votou Sim nem Não: 1 discurso/]);
    await secao.getByText('De quem votou Sim').click();
    const fala = secao.getByRole('listitem').filter({ hasText: 'Bruno Exemplo' });
    await expect(fala).toContainText('MDB · 14:20 · DISCUSSÃO');
    await expect(fala.getByRole('link', { name: /Transcrição/ })).toHaveAttribute('href', 'https://exemplo.invalid/transcricao');
    await fala.getByRole('link', { name: 'Bruno Exemplo', exact: true }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900002$/);
  });
});

test.describe('emendas de bancada estadual (ADR-0187)', () => {
  test('o município leva às emendas de bancada, à parte das individuais e sem parlamentar', async ({ page }) => {
    await page.goto('/emendas/sp-santa-barbara-d-oeste');
    await page.getByRole('link', { name: 'Emendas de bancada estadual para este lugar' }).click();
    await expect(page).toHaveURL(/\/emendas\/sp-santa-barbara-d-oeste\/bancada$/);
    await expect(page).toHaveTitle(/Emendas de bancada/);
    const principal = page.getByRole('main');
    await expect(principal).toContainText('proíbe dividi-la entre eles');
    await expect(principal.locator('.estatistica')).toHaveText([/Bancadas\s*1/, /Emendas\s*1/, /R\$\s*250\.000,00/]);
    const linha = principal.getByRole('row').nth(1);
    await expect(linha).toContainText('Bancada de São Paulo');
    await expect(linha.getByRole('link', { name: /Bancada/ })).toHaveCount(1);
    await linha.getByRole('link', { name: /Nº 0001/ }).click();
    await expect(principal).toContainText('Emenda de bancada estadual ao Orçamento da União');
    await page.goBack();
    await principal.getByRole('link', { name: 'Emendas individuais para este lugar' }).click();
    await expect(page).toHaveURL(/\/emendas\/sp-santa-barbara-d-oeste$/);
    await page.goto('/emendas/sp/bancada');
    await expect(page.getByRole('heading', { name: 'Nenhuma emenda de bancada paga a este lugar' })).toBeVisible();
  });

  test('a página dos três tipos soma por ano e lista bancadas e comissões em ordem alfabética', async ({ page }) => {
    await page.goto('/emendas');
    await page.getByRole('link', { name: 'Emendas de bancada, de comissão e de relator' }).click();
    await expect(page).toHaveURL(/\/emendas\/coletivas$/);
    const bancadas = page.getByRole('region', { name: 'Bancadas estaduais, tabela rolável' }).getByRole('row');
    await expect(bancadas.nth(1)).toContainText('Bancada do Acre');
    await expect(bancadas.nth(1)).toContainText(/R\$\s*900\.000,00/);
    await expect(bancadas.nth(2)).toContainText('Bancada de São Paulo');
    await page.getByRole('navigation', { name: 'Anos do orçamento' }).getByRole('link', { name: '2024' }).click();
    await expect(page).toHaveURL(/coletivas\?ano=2024$/);
    await expect(bancadas).toHaveCount(2);
    await expect(page.getByRole('region', { name: 'Comissões, tabela rolável' })).toContainText('Comissão não informada na fonte');
  });
});

test.describe('fornecedores (ADR-0156)', () => {
  test('a lista só aparece depois da busca, por nome, por outra grafia ou por CNPJ', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('navigation', { name: 'Pelo assunto' }).getByRole('link', { name: 'Fornecedores' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Fornecedores');
    await expect(page.getByText('2 empresas.')).toBeVisible();
    await expect(page.getByRole('table', { name: 'Fornecedores encontrados' })).toHaveCount(0);
    await expect(page.getByRole('table', { name: 'Casas que publicam o CNPJ do fornecedor' }).getByRole('row')).toHaveCount(3);

    const busca = page.getByLabel('Nome ou CNPJ da empresa');
    const achados = page.getByRole('table', { name: 'Fornecedores encontrados' }).getByRole('row');
    for (const q of ['posto', 'combustiveis', '00.360.305/0001-04', '00360305', '00.360']) {
      await busca.fill(q);
      await expect(achados, q).toHaveCount(2);
      await expect(achados.nth(1)).toContainText('POSTO EXEMPLO LTDA');
      await expect(achados.nth(1)).toContainText('Também aparece como: Rede Exemplo de Combustíveis');
    }
    await expect(page).toHaveURL(/\/fornecedores\?q=00\.360$/);

    // Sem nome na fonte, a empresa é chamada pelo CNPJ.
    await busca.fill('00352294');
    await expect(page.getByRole('link', { name: 'CNPJ 00.352.294' })).toBeVisible();

    await busca.fill('osto');
    await expect(page.getByRole('heading', { name: 'Nenhum fornecedor com essa busca' })).toBeVisible();
    await page.getByRole('button', { name: 'Limpar a busca' }).last().click();
    await expect(busca).toBeFocused();
    await expect(page.getByText('2 empresas.')).toBeVisible();
  });

  test('o fornecedor lista quem registrou despesa, em ordem alfabética, por casa e por ano', async ({ page }) => {
    await page.goto('/fornecedores?q=posto');
    await page.getByRole('link', { name: 'POSTO EXEMPLO LTDA' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('POSTO EXEMPLO LTDA');
    await expect(page).toHaveTitle('POSTO EXEMPLO LTDA · Fornecedores · Atuação Pública');
    const linhas = page.getByRole('table', { name: /Quem registrou despesa com POSTO EXEMPLO LTDA/ }).getByRole('row');
    await expect(linhas).toHaveCount(4);
    await expect(linhas.nth(1)).toContainText('Ana Exemplo');
    // O estorno de 2025 entra na soma com o sinal da fonte.
    await expect(linhas.nth(1).getByRole('cell')).toContainText(['Ana Exemplo', 'Câmara dos Deputados', '2025 a 2026', '2', 'R$ 200,50']);
    await expect(linhas.nth(2)).toContainText('Bruno Exemplo');
    await expect(linhas.nth(3)).toContainText('Fabio Exemplo');
    const numero = (rotulo: string) => page.locator('.estatistica', { hasText: rotulo }).locator('dd');
    await expect(numero('Pessoas')).toHaveText('3');
    await expect(numero('Registros')).toHaveText('7');
    await expect(numero('Soma dos valores')).toContainText('630,90');

    await page.getByRole('navigation', { name: 'Anos com registros' }).getByRole('link', { name: /^2025/ }).click();
    await expect(page).toHaveURL(/\/fornecedor\/00360305\?ano=2025$/);
    await expect(linhas).toHaveCount(2);
    await expect(linhas.nth(1)).toContainText('-R$ 50,25');

    // O Senado não tem registro de 2025: a escolha da casa mostra todos os anos dela.
    await page.getByLabel('Casa legislativa').selectOption({ label: 'Senado Federal' });
    await expect(linhas).toHaveCount(2);
    await expect(linhas.nth(1)).toContainText('Fabio Exemplo');
    await expect(page).toHaveURL(/\/fornecedor\/00360305\?casa=senado-ceaps$/);

    await page.goBack();
    await expect(linhas).toHaveCount(4);
  });

  test('a página mostra os CNPJs, as outras grafias e o cadastro oficial', async ({ page }) => {
    await page.goto('/fornecedor/00360305');
    await expect(page.getByText('Também aparece como: Rede Exemplo de Combustíveis.')).toBeVisible();
    await page.getByText('Os 2 CNPJs, da matriz e das filiais').click();
    await expect(page.getByRole('listitem').filter({ hasText: '00.360.305/0002-95' })).toBeVisible();
    await expect(page.getByRole('link', { name: /Consultar na Receita Federal/ })).toHaveAttribute('href', /\?cnpj=00360305000104$/);
  });

  test('do CNPJ da despesa ao fornecedor, e de volta aos registros da pessoa', async ({ page }) => {
    await page.goto('/politico/cam-900001/despesas/todos');
    await page.getByRole('link', { name: /^00360305000104/ }).first().click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('POSTO EXEMPLO LTDA');
    await page.getByRole('link', { name: 'ver os registros de Ana Exemplo com este fornecedor' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/despesas\/todos\?q=00360305$/);
    await expect(page.getByText('Soma dos valores:')).toContainText('R$ 200,50');
    // O CNPJ copiado da página do fornecedor vem com pontuação, e o dado só tem os dígitos.
    await page.getByLabel('Filtrar nesta lista').fill('00.360.305/0001-04');
    await expect(page.getByText('Soma dos valores:')).toContainText('R$ 200,50');
    await page.getByLabel('Filtrar nesta lista').fill('00.360.305/0001-05');
    await expect(page.getByRole('heading', { name: 'Nenhum registro com esse filtro' })).toBeVisible();
  });

  test('quem registrou despesa sai em CSV, uma linha por ano, com a fonte de cada soma (ADR-0153)', async ({ page }) => {
    await page.goto('/fornecedor/00360305?casa=camara-cotas');
    await expect(page.getByRole('row')).toHaveCount(3);
    const { nome, linhas } = await baixarCsv(page);
    expect(nome).toBe('fornecedor-00360305-camara-cotas-todos.csv');
    expect(linhas).toHaveLength(4);
    expect(linhas[0]).toBe('Fornecedor;Raiz do CNPJ;Pessoa;Id da pessoa;Casa;Ano;Registros;Valor;Fonte;Endereço na fonte;Capturado em (UTC);Página dos registros');
    expect(linhas[2]).toMatch(/^POSTO EXEMPLO LTDA;CNPJ 00\.360\.305;Ana Exemplo;cam-900001;Câmara dos Deputados;2025;1;-50,25;camara-cotas;.*Ano-2025.*\/politico\/cam-900001\/despesas\/2025\?q=00360305$/);
  });

  test('CNPJ sem página diz que não achou e leva à busca', async ({ page }) => {
    await page.goto('/fornecedor/00399999');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Fornecedor não encontrado');
    await page.getByRole('link', { name: 'Procurar outro fornecedor' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Fornecedores');
  });

  test('falha de rede oferece tentar de novo e recupera', async ({ page }) => {
    let falhar = true;
    await page.route('**/dados/fornecedores/*.json.gz', (rota) => (falhar ? rota.abort('failed') : rota.continue()));
    await page.goto('/fornecedores?q=posto');
    await expect(page.getByRole('heading', { name: 'Não foi possível carregar os fornecedores' })).toBeVisible();
    falhar = false;
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await expect(page.getByRole('link', { name: 'POSTO EXEMPLO LTDA' })).toBeVisible();
  });
});

test.describe('dados abertos e documentos', () => {
  test('lista os arquivos do manifest com link de download', async ({ page }) => {
    await page.goto('/dados-abertos');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Dados abertos');
    await expect(page.locator('a[href$="dados/dumps/politicos.csv"]').first()).toBeVisible();
    await expect(page.getByRole('link', { name: 'Baixar votacoes.json' })).toHaveAttribute('href', 'dados/votacoes/index.json');
    await expect(page.getByRole('link', { name: 'Baixar eleitos-2026.csv' })).toHaveAttribute('href', 'dados/eleitos/2026.csv');
    await expect(page.getByRole('link', { name: 'Baixar fornecedores.json.gz' })).toHaveAttribute('href', 'dados/fornecedores/index.json.gz');
    await expect(page.getByRole('link', { name: 'Baixar emendas.json.gz' })).toHaveAttribute('href', 'dados/emendas/index.json.gz');
  });

  test('a metodologia carrega o documento', async ({ page }) => {
    await page.goto('/metodologia');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  });

  test('rota desconhecida volta para a lista', async ({ page }) => {
    await page.goto('/nao-existe');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Atividade de políticos brasileiros');
  });
});

test.describe('teclado', () => {
  test('o primeiro Tab chega ao link de pular para o conteúdo, e Enter leva ao conteúdo principal', async ({ page, isMobile, browserName }) => {
    test.skip(isMobile, 'Teclado físico não se aplica ao celular emulado.');
    await page.goto('/');
    // No Safari, o Tab só para em link com a preferência do sistema ligada. Option+Tab para sempre.
    await page.keyboard.press(browserName === 'webkit' ? 'Alt+Tab' : 'Tab');
    const pular = page.locator('a[href="#conteudo"]').first();
    await expect(pular).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.locator('main#conteudo')).toBeFocused();
  });
});

test.describe('partidos e navegação para fontes (ADR-0064)', () => {
  test('busca na lista acha pelo nome completo do partido e o perfil exibe sigla e nome', async ({ page }) => {
    await page.goto('/');
    await page.getByLabel('Buscar por nome, estado, município, cargo ou partido').fill('Movimento Democrático Brasileiro');
    await expect(page.getByRole('link', { name: /Diego Exemplo/ })).toBeVisible();

    await page.goto('/politico/cam-900001');
    await expect(page.getByRole('heading', { level: 1, name: /Ana Exemplo/ })).toBeVisible();
    await expect(page.locator('.selo--partido')).toContainText('PL · Partido Liberal');
  });

  test('estado das coletas liga direto para a seção da fonte e leva o foco ao título', async ({ page }) => {
    await page.goto('/estado');
    await page.getByRole('link', { name: 'Câmara dos Deputados' }).click();
    await expect(page).toHaveURL(/\/fontes#doc-camara-api-camara-dos-deputados-api-v2$/);
    const camara = page.locator('#doc-camara-api-camara-dos-deputados-api-v2');
    await expect(camara).toBeVisible();
    await expect(camara).toBeFocused();

    await page.goto('/fontes#doc-senado-api-senado-federal-dados-abertos');
    const senado = page.locator('#doc-senado-api-senado-federal-dados-abertos');
    await expect(senado).toBeFocused();
  });
});

test.describe('história dos partidos (ADR-0181)', () => {
  test('o selo do perfil abre a linha do tempo do partido, e o cargo leva à lista filtrada', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    await page.getByRole('link', { name: 'Partido: PL · Partido Liberal' }).click();
    await expect(page).toHaveURL(/\/partidos\/pl$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Partido Liberal (PL)' })).toBeVisible();
    await expect(page).toHaveTitle('Partido Liberal (PL): de onde veio · Atuação Pública');
    await expect(page.getByText('Partido da Reedificação da Ordem Nacional (PRONA) e Partido Liberal (PL) se fundiram.')).toBeVisible();
    await page.getByRole('link', { name: /^Deputado\(a\) federal: \d/ }).click();
    await expect(page).toHaveURL(/cargo=deputado_federal&partido=PL/);
    await expect(page.getByRole('link', { name: 'Ana Exemplo' }).first()).toBeVisible();
  });

  test('a lista leva o partido extinto ao que existe hoje, e sigla sem registro não tem página', async ({ page }) => {
    await page.goto('/partidos');
    await expect(page.getByRole('table').getByRole('row')).toHaveCount(31);
    await page.getByRole('listitem').filter({ hasText: 'Partido dos Aposentados da Nação (PAN)' }).getByRole('link').click();
    await expect(page.getByRole('heading', { level: 1, name: 'Partido Renovação Democrática (PRD)' })).toBeVisible();

    expect((await page.goto('/partidos/dem'))?.status()).toBe(404);
    await expect(page.getByRole('heading', { level: 1, name: 'Partido não encontrado' })).toBeVisible();
  });
});

test.describe('acompanhados', () => {
  const CHAVE = 'atuacao-publica:acompanhados';

  test('acompanhar pelo perfil guarda a pessoa, e o que entrou depois conta como novo', async ({ page }) => {
    await page.goto('/acompanhados');
    await expect(page.getByRole('heading', { name: 'Ninguém na lista ainda' })).toBeVisible();

    await page.goto('/politico/cam-900001');
    await page.getByRole('button', { name: 'Acompanhar', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Deixar de acompanhar' })).toBeVisible();
    await page.getByRole('link', { name: 'Ver acompanhados' }).click();
    await expect(page.getByRole('heading', { level: 3, name: 'Ana Exemplo' })).toBeVisible();
    await expect(page.getByText(/Nada novo desde/)).toBeVisible();
    await expect(page.getByRole('table', { name: 'Registros mais novos dos acompanhados' }).getByRole('row').nth(1)).toBeVisible();

    // A visita anterior tinha um voto a menos.
    await page.evaluate((chave) => {
      const lista = JSON.parse(localStorage.getItem(chave)!);
      lista[0].vistos.votos -= 1;
      localStorage.setItem(chave, JSON.stringify(lista));
    }, CHAVE);
    await page.reload();
    await expect(page.getByText('1 registro novo', { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Marcar tudo como visto' }).click();
    await expect(page.getByText(/Nada novo desde/)).toBeVisible();

    await page.getByRole('button', { name: 'Deixar de acompanhar Ana Exemplo' }).click();
    await expect(page.getByRole('heading', { name: 'Ninguém na lista ainda' })).toBeVisible();
    expect(await page.evaluate((chave) => localStorage.getItem(chave), CHAVE)).toBeNull();
  });

  test('o link leva a lista a outro navegador, e só entra quem a pessoa confirma', async ({ page }) => {
    await page.goto('/acompanhados?ids=cam-900001,nao-existe-1');
    await expect(page.getByRole('heading', { name: 'Ninguém na lista ainda' })).toBeVisible();
    await page.getByRole('button', { name: 'Acompanhar as 2' }).click();
    await expect(page).toHaveURL(/acompanhados$/);
    await expect(page.getByRole('heading', { level: 3, name: 'Ana Exemplo' })).toBeVisible();
    await expect(page.getByRole('heading', { level: 3, name: 'nao-existe-1' })).toBeVisible();
    await expect(page.getByText(/O perfil não carregou/)).toBeVisible();
  });
});

test.describe('custo do mandato (ADR-0192)', () => {
  test('o perfil leva ao custo do mandato, por casa e sem total', async ({ page }) => {
    await page.goto('/politico/cam-900001');
    await page.getByRole('link', { name: 'Custo do mandato além da cota' }).click();
    await expect(page).toHaveURL(/\/politico\/cam-900001\/custo$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Custo do mandato' })).toBeVisible();
    const camara = page.getByRole('region', { name: 'Gabinete e moradia na Câmara, tabela rolável' });
    await expect(camara).toContainText('210.000,50');
    await expect(camara).toContainText('janeiro a fevereiro');
    await expect(page.getByRole('region', { name: 'Gabinete e moradia no Senado, tabela rolável' })).toContainText('1.500,25');
    await expect(page.getByRole('region', { name: 'Subsídio por período, tabela rolável' })).toContainText('46.366,19');
    await page.goto('/politico/cam-900002/custo');
    await expect(page.getByRole('heading', { name: 'Nenhum dado publicado' })).toBeVisible();
  });
});
