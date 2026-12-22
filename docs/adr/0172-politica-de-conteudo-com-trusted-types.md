# ADR-0172: Política de conteúdo com Trusted Types

- **Status**: Aceita
- **Data**: 2026-12-22

## Contexto

O site declara a política de conteúdo numa marca `<meta>`: script, estilo, imagem e conexão só do próprio endereço.
O GitHub Pages não deixa configurar cabeçalho HTTP.
O único ponto do site que recebe HTML é a página de documento, e o Angular o filtra antes de escrever.

Faltavam duas travas que cabem em `<meta>`:

- A política não fechava `<object>` e `<embed>`.
- Nada impedia um código futuro de escrever texto em `innerHTML` sem filtro. É o caminho clássico de injeção de script por dado.

## Decisão

1. A política ganha `object-src 'none'`.
2. A política ganha `require-trusted-types-for 'script'` e `trusted-types angular`. O navegador recusa texto cru nos pontos que executam HTML ou script, e só aceita a política de nome `angular`, que é a do filtro do Angular.
3. O site não usa `bypassSecurityTrust*`. Quem usar faz o Angular criar outra política, que a lista não aceita.
4. A opção `subresourceIntegrity` do build do Angular não entra.
5. `style-src` segue com `'unsafe-inline'`. O Angular depende disso.

## Verificação

- Trusted Types por `<meta>` vale nos três motores, medido com o Playwright 1.64.1 no Chromium 156, no Firefox 157 e no WebKit 27.2: texto cru em `innerHTML` é recusado, política fora da lista é recusada, e a política `angular` funciona.
- E2E nos cinco perfis (Chrome, Pixel 7, Firefox, WebKit e iPhone): 938 testes passam, e 2 são pulados.
- 17 rotas nos três motores: nenhum erro de página e nenhuma violação da política. As quatro páginas de documento desenham o conteúdo.
- Controle negativo: com outro nome no lugar de `angular`, a página de documento fica vazia nos três motores, com as duas violações no console.
- O CI segue só com o Chromium (ADR-0028): 375 testes passam.

## Limitações

- `frame-ancestors` não vale em `<meta>`. O site ainda pode ser embutido em página de terceiro. Fica para quando houver cabeçalho HTTP, com o domínio próprio.
- Também ficam para o cabeçalho: `X-Content-Type-Options`, `Permissions-Policy` e `Cross-Origin-Opener-Policy`.
- O navegador sem Trusted Types ignora as duas diretivas. Nele, a proteção é o filtro do Angular, como antes.
- A política em `<meta>` só vale para o que o navegador lê depois dela. Ela vem antes de todo script e de toda folha de estilo da página.
- Os testes de Firefox e WebKit rodam na máquina de quem desenvolve, e não no CI.

## Alternativas consideradas

- **Hash de cada pacote no HTML (`subresourceIntegrity`)**: descartada por ora. O build marca 11 referências do HTML. Os 19 pacotes carregados depois e o `arranque.js` ficam de fora. O HTML e os pacotes saem do mesmo servidor: quem troca um troca o outro. Volta a ser avaliada quando houver uma borda na frente da origem.
- **Tirar `'unsafe-inline'` do estilo**: sem prazo. Pede mudança na forma como o Angular entrega o estilo dos componentes.
