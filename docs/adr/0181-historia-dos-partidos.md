# ADR-0181: História dos partidos

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0058, ADR-0064 e ADR-0165

## Contexto

Um visitante pediu uma ferramenta que explique o contexto e a história dos partidos.
O site mostra a sigla em cada perfil e não diz de onde o partido veio. Siglas mudam: o PL de hoje já foi PR, e o DEM deixou de existir.
O TSE publica uma relação com os partidos registrados, as fusões, as incorporações e as mudanças de nome, com data e processo.
A política editorial só aceita fato de fonte oficial e não aceita texto gerado por IA sobre político.

## Decisão

1. **Duas páginas novas**: `/partidos`, com a lista, e `/partidos/{sigla}`, com a linha do tempo de um partido.
2. **Só entram fatos da relação do TSE**: registro, número, fusão, incorporação, mudança de nome e federação. As frases são modelos fixos.
3. **Não há resumo do que o partido defende, nem rótulo de esquerda, centro ou direita.** A fonte oficial não classifica. A página leva ao estatuto, no TSE.
4. **A tabela fica no código, em `web/src/app/partidos.ts`**, como a dos nomes (ADR-0064). O TSE responde 403 ao projeto, e o projeto não contorna. A transcrição é manual, da cópia do Wayback Machine, e a página mostra o endereço e a data da cópia.
5. **Partido extinto tem linha própria.** A história dele aparece na do partido que ficou, com marca. O PL e o PSD de 2003 não se misturam com os de hoje.
6. **Os cinco termos (registro, fusão, incorporação, mudança de nome e federação) citam o artigo da Lei 9.096/1995.**
7. **Todos os partidos têm o mesmo tom, e a ordem é a alfabética da sigla.**
8. **O nome do presidente do partido fica fora.** Ele muda sem aviso, e a tabela é manual.

## Consequências

- Mais 31 páginas estáticas e no mapa do site.
- Nenhum pedido a mais: a contagem de pessoas usa o índice que o site já baixa.
- A tabela fica fora do pacote inicial. O perfil só leva a lista das siglas que têm página, e um teste confere as duas.
- Fusão, federação ou nome novo exige atualizar a tabela à mão.

## Verificação

- Testes unitários: 30 partidos, sigla com e sem acento, linha do PL, PSD antigo fora do PSD de hoje e destino dos 17 extintos.
- Datas, números, nomes e processos comparados por programa com a cópia da página do TSE.
- Testes de ponta a ponta: do perfil ao partido, do partido à lista filtrada, do extinto ao atual, e 404 em sigla sem registro. Varredura de acessibilidade nos dois temas, no computador e no celular.
- Contagem de três partidos igual à do índice publicado.

## Alternativas consideradas

- Conversa ou resumo por IA no site: descartado neste ADR. Contraria a política editorial, tem custo por uso e põe texto sem fonte ao lado de dado oficial. Exigiria mudar a política e um ADR próprio, com modelo de ameaças e limite de gasto (`docs/planos/SEGURANCA_DO_DEPLOY.md`).
- Texto de enciclopédia: descartado. Não é fonte oficial.
- Coletar a página do TSE no ETL: não é possível hoje, pelo 403.

## Limitações

- A relação do TSE de fusões, incorporações e nomes começa na Lei 9.096/1995. A história anterior não aparece.
- A página conta a história formal, e não as ideias nem os episódios de cada partido.
- A sigla de partido extinto, no perfil, ainda não leva à página.
