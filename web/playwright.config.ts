import { defineConfig, devices } from '@playwright/test';

const PORTA = Number(process.env['E2E_PORTA'] ?? 4173);
const EM_CI = !!process.env['CI'];
// E2E_MOTORES=todos acrescenta Firefox e WebKit, o motor do Safari. O CI segue só no Chromium (ADR-0028).
const TODOS_OS_MOTORES = process.env['E2E_MOTORES'] === 'todos';

// Testes de ponta a ponta e de acessibilidade (ADR-0028). Rodam contra o build do site (npm run build)
// servido por e2e/servidor.mjs, com dados sintéticos. Nenhuma chamada de rede externa.
export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: EM_CI,
  retries: EM_CI ? 1 : 0,
  reporter: EM_CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: `http://127.0.0.1:${PORTA}`,
    locale: 'pt-BR',
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'] } },
    { name: 'celular', use: { ...devices['Pixel 7'] } },
    ...(TODOS_OS_MOTORES
      ? [
          { name: 'firefox', use: { ...devices['Desktop Firefox'] } },
          { name: 'webkit', use: { ...devices['Desktop Safari'] } },
          { name: 'iphone', use: { ...devices['iPhone 13'] } },
        ]
      : []),
  ],
  webServer: {
    command: 'node e2e/servidor.mjs',
    url: `http://127.0.0.1:${PORTA}/`,
    reuseExistingServer: !EM_CI,
    timeout: 30_000,
  },
});
