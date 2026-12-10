# ADR-0124: Desafio do Cloudflare nas proposições da ALMT

- **Status**: Aceita
- **Data**: 2026-12-10

## Contexto

As proposições da ALMT vêm da pesquisa do portal, em HTML (ADR-0085). O último andamento vem da tramitação de cada proposição, numa página por proposição (ADR-0088 e ADR-0121).

Em 2026-12-09, o alerta do dado publicado abriu a issue #32: o bloco de proposições da ALMT foi de 11.229 para 8.954 registros entre duas publicações (ADR-0117).

Conferido em 2026-12-10:

- O portal responde HTTP 302 aos dois caminhos, `/proposicao?...` e `/proposicao/{id}/tramitacoes`. O destino é `/challenge?destination=...`.
- A página do destino vem com HTTP 200. O título é o do portal, e o texto é "Verificando Acesso". Ela traz o desafio do Cloudflare Turnstile, em `challenges.cloudflare.com/turnstile`.
- O cliente segue o redirecionamento. A coleta guardou a página do desafio como se fosse a página pedida, sem falha.
- No cursor publicado em 2026-12-10, 9.944 das 10.162 tramitações têm 5.223 ou 5.224 bytes. Foram capturadas de 2026-12-05 a 2026-12-10. As outras 218 são de 2026-12-04, com 315 a 1.347 bytes.
- No mesmo cursor, a primeira página de cada uma das cinco listas de 2026 tem 5.335 ou 5.336 bytes, de 2026-12-09T07:31:43Z. É o dia de rodízio da pasta.
- O perfil do deputado, a lista de deputados e a Mesa Diretora seguem com o tamanho de antes.
- Da rede do mantenedor, em 2026-12-10, a resposta é a mesma, já no primeiro pedido. Depois de nove pedidos em poucos minutos, o portal respondeu HTTP 429.

O que saiu do site:

- A situação. Na publicação de 2026-12-10, 189 das 8.954 autorias têm situação. As 5.857 de 2023 e 2024 não têm nenhuma.
- As proposições de 2026. A leitura da lista para na primeira página com menos de dez itens. As proposições foram de 12.675 para 10.162, e as autorias, de 11.229 para 8.954, nos 24 perfis.

O que veio antes:

- Em 2026-12-03 e 2026-12-04, o portal respondeu HTTP 429 acima de cerca de 2 pedidos por segundo (ADR-0121).
- A carga inicial da tramitação terminou em 2026-12-04, com 12.675 páginas.
- De 2026-12-05 a 2026-12-10, a coleta baixou de 1.454 a 2.669 arquivos por dia. As cópias de tramitação que restam desses dias são todas a página do desafio.

O ADR-0121 leu as execuções de 2026-12-05 e 2026-12-06 como portal rápido, sem 429. A leitura estava errada: as páginas baixadas eram o desafio.

A cópia válida segue no cache:

- O portal manda a página pedida compactada, e a coleta a guarda como `{nome}.html.gz`. A página do desafio vem sem compactação e foi guardada como `{nome}.html`.
- Um arquivo não apaga o outro. Os metadados passaram a apontar para a página do desafio, e a cópia válida ficou ao lado, sem uso.
- O pacote de cache do CI leva a pasta inteira.
- No cursor de 2026-12-10, as 9.949 cópias do desafio não têm `.gz` no nome. As 1.241 válidas têm.
- No cursor, a última cópia válida da tramitação é de 2026-12-04T07:06:16Z, e a primeira do desafio, de 2026-12-05T06:51:55Z.

## Decisão

1. A coleta da ALMT só guarda a página que é a pedida. A página de lista tem o formulário da pesquisa, `name="almt_form_proposicao_search_proposicao"`. A página de tramitação tem o quadro da proposição, `id="proposicao-tramitacoes-{id}"`.
2. Outra resposta é falha. Ela não entra no cache, e vale a cópia anterior, com a data dela. Depois de três falhas, o grupo de arquivos para na execução, como já era a regra. A fonte fica parcial, com o motivo no cursor.
3. O motivo é "página de verificação de acesso no lugar da pedida" quando a resposta traz o Turnstile. Nos outros casos, é "página fora do formato".
4. O projeto não contorna o desafio (ADR-0113, decisão 2). A coleta segue tentando a cada execução: até três páginas por grupo, seis por execução. Quando o portal voltar a responder, a renovação volta sozinha.
5. O cache é reparado no começo da coleta seguinte. A página do desafio sai do cache. A cópia que ficou ao lado volta a valer, se passar na conferência da decisão 1.
6. A data de captura da cópia devolvida é a data de modificação do arquivo. Ela só vale se for anterior à captura da página do desafio. Sem cópia válida ao lado, ou sem essa data, a página fica sem cópia no cache.
7. O reparo sai do código depois de conferido no CI.
8. A conferência da página fica em `Coleta`, à disposição das outras fontes. Só a ALMT a usa.
9. A issue #32 é fechada à mão, depois de conferida a publicação. A issue de coleta parcial abre sozinha (ADR-0107) e fica aberta enquanto o desafio durar.
10. O pedido de acesso aos dados fica com o mantenedor. O rascunho está em `docs/PEDIDOS_DE_ACESSO.md`.

## Consequências

- Com o reparo, voltam ao site as proposições de 2026 e a situação, como estavam nas cópias de até 2026-12-04.
- A fonte fica parcial. "Estado das coletas" mostra desde quando parte dos dados está sem atualização.
- A proposição apresentada depois da última lista válida e o andamento novo não entram enquanto o desafio durar.
- A coleta pede até seis páginas por execução aos dois caminhos, no lugar de 1.454 a 2.669.
- A ordem, o ritmo e o orçamento do ADR-0121 seguem no código. Eles só voltam a contar se o portal responder.
- Sem a cópia ao lado, o reparo só tira a página do desafio. A proposição dela fica sem situação, e a lista do ano, fora do site, até o portal responder.

## Limitações

- Não validado: por que o portal passou a pedir o desafio, e se ele vale para qualquer rede e qualquer volume de pedidos. Ele veio depois dos 429 e da carga inicial, que o projeto fez.
- Conferido em 2026-12-10, na execução do CI disparada à mão depois do push: o reparo tirou 11.378 páginas do desafio e devolveu 11.378 cópias. O `normalize` deu 12.675 proposições e 11.229 autorias. O reparo saiu do código no mesmo dia (decisão 7).
- Ensaio de 2026-12-10, numa cópia do cache da máquina do mantenedor, de 2026-11-21, com a página do desafio no lugar de 12.368 cópias. Antes do reparo, o `normalize` dá 10.162 proposições e 8.954 autorias, os números do CI em 2026-12-09 e 2026-12-10, e 204 proposições têm último andamento. Depois, dá 12.616 proposições e 11.181 autorias, como no cache sem a página do desafio, e todas têm último andamento. A saída normalizada só muda na data de captura. Os metadados devolvidos repetem os originais no endereço, no caminho, no sha256 e no tamanho.
- A data de captura original era a do início da execução. A devolvida é a da gravação do arquivo, minutos depois.
- Três pacotes do cache do CI de 2026-12-04 ainda existem em 2026-12-10. Se o reparo não achar a cópia ao lado, eles são a segunda fonte, enquanto o GitHub os mantiver: os caches somam 10,6 GB, acima do limite de 10 GB.
- A conferência depende de duas marcas do HTML do portal. Se o portal mudar a página, a página válida passa a "fora do formato": vale a cópia, a fonte fica parcial, e o alerta abre issue em dez dias.
- A conferência do formato só vale na ALMT. Desde o ADR-0128, as outras fontes barram a página de desafio pelas marcas dela.
- Varredura de 2026-12-10 nos cursores das 53 fontes, com 79.116 arquivos: só as duas pastas da ALMT têm mais de 90% das cópias capturadas desde 2026-12-01 com o mesmo tamanho, a até 3 bytes. A pasta seguinte tem 86%, em 90 cópias de conteúdo distinto. É um indício, e não uma prova, de que não há outro caso.
- O alerta do dado publicado não viu a situação sumir: a contagem de proposições não mudou até 2026-12-09. Desde o ADR-0129, o campo que esvazia sem mudar a contagem avisa.
- A máquina do mantenedor tem cópia de 2026-11-21 das listas e de 12.616 tramitações. Ela não foi usada no reparo.

## Alternativas consideradas

- **Contornar o desafio**, com navegador automatizado, com a resolução do Turnstile ou com outro User-Agent: descartada. O projeto não contorna desafio nem troca de identificação (ADR-0113, decisões 2 e 3).
- **Parar de pedir as páginas**: descartada. Sem os pedidos, a coleta não vê o portal voltar. Ficam seis por execução.
- **Recusar o desafio em todas as fontes, pelo script do Turnstile ou pelo redirecionamento**: descartada por ora. A página legítima pode trazer o Turnstile num formulário, e o redirecionamento é comum. A marca do que a página pedida tem é de cada fonte.
- **Reparar por um pacote antigo do cache do CI**: não feita. A cópia válida já está no cache atual. O pacote antigo pede um passo novo no workflow, com a chave do cache, e o GitHub pode apagá-lo antes.
- **Reparar pela cópia da máquina do mantenedor, na semente (ADR-0034)**: não feita. A cópia do CI é mais nova. A semente troca o cache inteiro da fonte pelo da máquina do mantenedor.
- **Tirar do site a situação e as proposições da ALMT**: descartada. O dado de antes do desafio é válido e tem data de captura. A regra do projeto é manter o último dado válido e marcar a fonte como desatualizada (ADR-0107).
