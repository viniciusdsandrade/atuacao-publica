// Desenha as imagens fixas do site em public/ (ADR-0165): o cartão de compartilhamento e os ícones em PNG.
// Não roda no build: as imagens ficam versionadas. Rode de novo só quando o logotipo, as cores ou a frase mudarem:
//   node paginas/imagens.mjs
// Usa o Chromium dos testes E2E (npx playwright install chromium). O título sai na fonte Charter, a do site, quando o
// sistema a tem; sem ela, sai na serifa que o sistema tiver.
import { fileURLToPath } from 'node:url';

import { chromium } from '@playwright/test';

import { CENTRO, COLCHETES, montarAssentos } from '../src/app/marca-desenho.ts';

const PUBLICO = fileURLToPath(new URL('../public/', import.meta.url));

// Cores de src/styles/base.css, tema claro.
const PAPEL = '#f5f3ee';
const TINTA = '#1b4d7e';
const TEXTO = '#121820';
const TEXTO_2 = '#3b4754';

const plenario = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 32" width="168" height="112" fill="${TINTA}">
  <path d="${COLCHETES}" fill="none" stroke="${TINTA}" stroke-width="3"/>
  ${montarAssentos()
    .map((a) => `<circle cx="${a.x}" cy="${a.y}" r="1.7"/>`)
    .join('')}
  <circle cx="${CENTRO.x}" cy="${CENTRO.y}" r="2.6"/>
</svg>`;

const cartao = `<!doctype html><html lang="pt-BR"><meta charset="utf-8"><style>
  html, body { margin: 0; }
  body { box-sizing: border-box; width: 1200px; height: 630px; padding: 60px 76px 58px; border-top: 16px solid ${TINTA};
    display: flex; flex-direction: column; justify-content: space-between; background: ${PAPEL}; color: ${TEXTO};
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; -webkit-font-smoothing: antialiased; }
  .marca { display: flex; align-items: center; gap: 30px; font: 700 58px Charter, "Bitstream Charter", Cambria, serif; }
  h1 { margin: 0; max-width: 1010px; font: 700 70px/1.1 Charter, "Bitstream Charter", Cambria, serif; letter-spacing: -0.01em; }
  p { margin: 0; color: ${TEXTO_2}; font-size: 31px; font-weight: 500; }
</style><body>
  <div class="marca">${plenario}<span>Atuação Pública</span></div>
  <h1>Votos, despesas e emendas de políticos, com a fonte oficial em cada registro.</h1>
  <p>Sem ranking. Sem cookies nem rastreadores. Dados abertos.</p>
</body></html>`;

/**
 * O favicon em PNG: quadrado de tinta, colchetes e o ponto da tribuna.
 * Com "sangria", o quadrado ocupa a imagem toda, sem canto arredondado: quem arredonda é o sistema.
 * A escala encolhe o desenho para caber na área que a máscara do Android preserva (o círculo de 80% do lado).
 */
function icone(lado, { sangria = false, escala = 1 } = {}) {
  const margem = (32 - 32 * escala) / 2;
  return `<!doctype html><html><meta charset="utf-8"><style>html, body { margin: 0; background: transparent; } svg { display: block; }</style><body>
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" width="${lado}" height="${lado}">
  <rect width="32" height="32" rx="${sangria ? 0 : 7}" fill="${TINTA}"/>
  <g transform="translate(${margem} ${margem}) scale(${escala})">
    <path d="M12 8H6v16h6M20 8h6v16h-6" fill="none" stroke="#fff" stroke-width="4"/>
    <circle cx="16" cy="16" r="4" fill="#fff"/>
  </g>
</svg></body></html>`;
}

const navegador = await chromium.launch();
try {
  const desenhar = async (arquivo, largura, altura, marcacao, transparente) => {
    const pagina = await navegador.newPage({ viewport: { width: largura, height: altura }, deviceScaleFactor: 1 });
    await pagina.setContent(marcacao);
    await pagina.screenshot({ path: PUBLICO + arquivo, omitBackground: transparente });
    await pagina.close();
    console.log(arquivo);
  };
  await desenhar('cartao.png', 1200, 630, cartao, false);
  await desenhar('icone-32.png', 32, 32, icone(32), true);
  await desenhar('icone-192.png', 192, 192, icone(192), true);
  await desenhar('icone-512.png', 512, 512, icone(512), true);
  // O iOS não aceita transparência no ícone da tela de início: o quadrado ocupa a imagem toda, e o sistema arredonda.
  await desenhar('icone-180.png', 180, 180, icone(180, { sangria: true }), false);
  await desenhar('icone-mascara-512.png', 512, 512, icone(512, { sangria: true, escala: 0.8 }), false);
} finally {
  await navegador.close();
}
