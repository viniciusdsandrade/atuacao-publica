# ADR-0128: Página de desafio em qualquer fonte

- **Status**: Aceita
- **Data**: 2026-12-10

## Contexto

Na ALMT, o portal passou a responder 200 com a página de um desafio, e a coleta a guardou como dado por cinco dias (ADR-0124).
O ADR-0124 pôs a conferência da página na ALMT, e registrou como limitação que, nas outras fontes, um desafio com HTTP 200 ainda entraria no cache.

Na coleta comum, o download era gravado direto no lugar da cópia anterior. Uma resposta errada apagava a cópia antes de qualquer conferência.

Conferido em 2026-12-10, nos caches locais: o da cópia de trabalho, de 2026-11-21 a 2026-11-28, com 49 fontes, e o da semente, de 2026-12-10, com 16 fontes. São 96.893 arquivos de texto.

- Nenhum arquivo traz uma marca própria da página de desafio: `_cf_chl_opt`, `<title>Just a moment`, `/cdn-cgi/challenge-platform/h/`, "Attention Required! | Cloudflare", `_Incapsula_Resource`, "Incapsula incident ID", "Sucuri WebSite Firewall", "DDoS-Guard" e `awswaf`.
- 836 páginas válidas da ALESE trazem o componente Turnstile, do Cloudflare, na pesquisa.
- 238 páginas válidas da ALES, da ALECE, da ALEPA e da ALRN trazem o reCAPTCHA.
- 1.126 páginas válidas da ALBA trazem o script de detecção do Cloudflare, em `/cdn-cgi/challenge-platform/scripts/`.
- A página da ALMT era do próprio portal, com o título do portal e o componente Turnstile (ADR-0124). Ela não tinha marca própria de desafio.

## Decisão

1. Toda resposta da coleta vai para um arquivo temporário. A cópia anterior só sai depois que a resposta passa nas conferências.
2. A resposta que é texto, começando por `<`, `{` ou `[`, é conferida no primeiro 1 MB. PDF, ZIP e outros arquivos binários não são lidos.
3. A marca própria de desafio, da lista do contexto, faz da resposta uma falha.
4. O componente de verificação, Turnstile, reCAPTCHA ou hCaptcha, faz da resposta uma falha quando a cópia anterior não o tinha. A cópia que já o tinha mostra que ele faz parte da página válida.
5. A falha é a comum da coleta: vale a cópia anterior, com a data dela, a fonte fica parcial, e o grupo para depois de três falhas. O motivo é "página de verificação de acesso no lugar da pedida", o mesmo da ALMT.
6. O projeto não contorna o desafio (ADR-0113, decisão 2).
7. A conferência própria da ALMT fica (ADR-0124). Ela também pega a página fora do formato.

## Consequências

- Um desafio com HTTP 200 deixa de entrar no cache, em qualquer fonte que passa pelo `Coleta`.
- A comparação das cópias de 2026-12-10 com as de 2026-11 dos mesmos arquivos, 28.759 pares, não barrou nenhuma. Nenhum dos 97.886 arquivos lidos sem cópia foi barrado.
- O download comum passa a ser movido do arquivo temporário para o lugar da cópia, na mesma pasta de dados.

## Limitações

- A lista de marcas é fechada. O desafio de outro serviço, ou com outra redação, passa. A conferência do formato, como a da ALMT, segue sendo a proteção de cada adaptador.
- Sem cópia anterior, o componente de verificação não basta. A primeira coleta de uma fonte guarda a página com o componente, e as coletas seguintes passam a aceitá-lo.
- A fonte cuja página válida já traz o componente, como a ALESE, só é protegida pela marca própria do desafio.
- A marca depois do primeiro 1 MB não é lida.
- O ZIP pedido por trechos (`ZipRemoto`) e os pedidos fora do `Coleta`, como a página do formulário no Tocantins, no Piauí e na ALESE, não passam pela conferência. Neles, a página de desafio já falha na leitura.
- Não validado: a conferência contra um desafio real, fora o da ALMT. Os casos dos testes são sintéticos, com as marcas públicas de cada serviço.

## Alternativas consideradas

- **Conferir o formato em cada adaptador**: é a proteção mais forte, mas exige uma regra por página, em mais de 50 fontes. Fica para quando a fonte mostrar o problema.
- **Barrar qualquer página com componente de verificação**: descartada. Barraria a ALESE e as quatro casas com reCAPTCHA todo dia.
- **Barrar o script `/cdn-cgi/challenge-platform/`**: descartada. Ele está nas páginas válidas da ALBA.
