import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

// Auditoria WCAG 2.2 AA com axe-core (ADR-0028 e ADR-0064). Cada rota é varrida nos temas claro e escuro,
// no desktop e no celular emulado. Qualquer violação falha o teste.
const TAGS_WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'];

const ROTAS: Array<[nome: string, caminho: string]> = [
  ['ponto de partida', '/'],
  ['lista completa', '/?lista=completa'],
  ['lista de um estado, com chips de cargo', '/?uf=SP'],
  ['perfil de deputado federal', '/politico/cam-900001'],
  ['votos de uma pessoa, filtrados', '/politico/cam-900001/votos/todos?voto=Sim'],
  ['votos de uma pessoa no texto principal', '/politico/cam-900001/votos/todos?objeto=texto'],
  ['emendas de um ano', '/politico/cam-900001/emendas/2026'],
  ['despesas de todos os anos', '/politico/cam-900001/despesas/todos'],
  ['perfil de vereador da capital', '/politico/cmsp-940012'],
  ['perfil de vereador de Caraguatatuba', '/politico/sagl-3510500-950016'],
  ['perfil de vereador de Paulínia', '/politico/portal-3536505-quirino-exemplo'],
  ['perfil de governador', '/politico/tse-990000000010'],
  ['votações da Câmara em um ano', '/votacoes'],
  ['votações da Câmara em todos os anos', '/votacoes?casa=camara&ano=todos'],
  ['votações de uma comissão', '/votacoes?casa=alesp'],
  ['votações de uma matéria', '/votacoes?casa=camara&ano=todos&materia=8000001'],
  ['votação com orientação e partido', '/votacao/camara/9000001-10'],
  ['votação com muitos autores', '/votacao/camara/8000001-3'],
  ['votação de comissão, sem partido na fonte', '/votacao/alesp/comissao-900-901'],
  ['proposições de um ano', '/politico/cam-900001/proposicoes/2025'],
  ['proposições pelo destino', '/politico/cam-900001/proposicoes/todos?destino=norma'],
  ['balanço do mandato', '/politico/cam-900001/mandato/2023-02-01'],
  ['balanço de um de dois mandatos', '/politico/cam-900003/mandato/2023-02-01'],
  ['mandato que não existe', '/politico/cam-900003/mandato/2015-02-01'],
  ['quem me representa, antes da busca', '/representantes'],
  ['quem me representa, com busca', '/representantes?q=campo'],
  ['quem representa um estado', '/representantes/sp'],
  ['quem representa um município', '/representantes/sp-santa-barbara-d-oeste'],
  ['lugar que não existe', '/representantes/xx-exemplo'],
  ['emendas de comissão e de relator que a pessoa apoiou', '/politico/cam-900001/emendas-apoiadas'],
  ['custo do mandato', '/politico/cam-900001/custo'],
  ['emendas de comissão e de relator para um lugar', '/emendas/sp-santa-barbara-d-oeste/comissao-e-relator'],
  ['lugar sem emenda de comissão com apoio', '/emendas/sp/comissao-e-relator'],
  ['emendas de bancada, de comissão e de relator', '/emendas/coletivas'],
  ['emendas de bancada para um município', '/emendas/sp-santa-barbara-d-oeste/bancada'],
  ['lugar sem emenda de bancada', '/emendas/sp/bancada'],
  ['emenda de bancada', '/emenda/202571250001'],
  ['emendas antes da busca', '/emendas'],
  ['municípios de um estado', '/emendas?uf=SP'],
  ['emendas de um município, com entidades', '/emendas/sp-santa-barbara-d-oeste'],
  ['emendas de um lugar sem página', '/emendas/sp-exemplo'],
  ['emenda com quem recebeu', '/emenda/202690000001'],
  ['destino das emendas de uma pessoa', '/politico/cam-900001/emendas-por-lugar'],
  ['fornecedores antes da busca', '/fornecedores'],
  ['fornecedores achados pela busca', '/fornecedores?q=posto'],
  ['fornecedor de duas casas, com filiais', '/fornecedor/00360305'],
  ['fornecedor sem página', '/fornecedor/99999999'],
  ['eleitos de uma eleição geral', '/eleitos/2026'],
  ['eleição sem lista publicada', '/eleitos/2022'],
  ['composição de uma casa por partido', '/casas/camara-dos-deputados'],
  ['história dos partidos', '/partidos'],
  ['história de um partido, com federação', '/partidos/prd'],
  ['partido que não existe', '/partidos/nao-existe'],
  ['lado a lado', '/comparar'],
  ['lado a lado com votos em comum', '/comparar?p1=cam-900001&p2=cam-900002'],
  ['acompanhados sem ninguém', '/acompanhados'],
  ['acompanhados vindos de um link', '/acompanhados?ids=cam-900001,cam-900002'],
  ['dados abertos', '/dados-abertos'],
  ['estado das coletas', '/estado'],
  ['como-funciona', '/como-funciona'],
  ['metodologia', '/metodologia'],
  ['fontes', '/fontes'],
];

async function esperarConteudo(page: Page): Promise<void> {
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible();
  await page.waitForLoadState('networkidle');
}

for (const tema of ['claro', 'escuro'] as const) {
  test.describe(`tema ${tema}`, () => {
    test.use({ colorScheme: tema === 'escuro' ? 'dark' : 'light' });

    for (const [nome, caminho] of ROTAS) {
      test(`${nome} sem violações de WCAG 2.2 AA`, async ({ page }) => {
        await page.goto(caminho);
        await esperarConteudo(page);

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

    for (const [nome, caminho] of [
      ['perfil', '/politico/cam-900001'],
      ['lista de eleitos', '/eleitos/2026'],
    ]) {
      test(`blocos expandidos (${nome}) sem violações de WCAG 2.2 AA`, async ({ page }) => {
        await page.goto(caminho);
        await esperarConteudo(page);
        for (const summary of await page.locator('details > summary').all()) {
          if (await summary.isVisible()) {
            await summary.click();
          }
        }
        const resultado = await new AxeBuilder({ page }).withTags(TAGS_WCAG).analyze();
        const resumo = resultado.violations.map((v) => ({
          regra: v.id,
          impacto: v.impact,
          ocorrencias: v.nodes.length,
          exemplos: v.nodes.slice(0, 3).map((n) => n.target.join(' ')),
        }));
        expect(resumo, `violações com painéis expandidos em ${caminho}`).toEqual([]);
      });
    }
  });
}
