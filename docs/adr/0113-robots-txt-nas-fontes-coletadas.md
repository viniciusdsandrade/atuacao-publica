# ADR-0113: `robots.txt` nas fontes coletadas

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O projeto tratava o `robots.txt` como recusa da fonte.
O SISCAM de Paulínia ficou fora por isso (ADR-0066, item 3), e o ADR-0065 repete a regra no item 11.
Nas demais fontes, o arquivo não era conferido.

Auditoria em 2026-12-03: o `robots.txt` de 81 servidores, contra as 73.427 URLs que os cursores publicados listam, de 52 fontes.
Oito servidores restringem algo que o projeto coleta:

| Servidor | Fonte | Regra para todos os agentes | URLs do projeto sob a regra |
|---|---|---|---|
| `docigp.alerj.rj.gov.br` | ALERJ, verba de gabinete | `Disallow: /` | 186 de 186 |
| `www.legislabahia.ba.gov.br` | Executivo da Bahia, decretos | `Disallow: /` | 171 de 171 |
| `transparencia.assembleia.pr.leg.br` | ALEP, votações | `Disallow: /api/` | 588 de 588 |
| `www.al.mt.gov.br` | ALMT, proposições | `Disallow: /proposicao?` | 1.276 de 9.447 |
| `dadosabertos.almg.gov.br` | ALMG, proposições em CSV | tudo, menos a documentação e a API v2 | 5 de 4.745 |
| `dados.rs.gov.br` | Executivo do Rio Grande do Sul, despesas | `Disallow: /api/` | 6 de 59 |
| `dadosabertos.go.gov.br` | Executivo de Goiás, despesas | `Disallow: /api/` | 1 de 15 |
| `calendar.google.com` | Executivo do Espírito Santo, agenda | tudo, menos a raiz | 1 de 1 |

- O do DOCIGP já dizia `Disallow: /` em 2021-07-30, numa cópia do Internet Archive. O projeto adotou a fonte em 2026-11-07, sem ler o arquivo.
- O da Bahia põe `User-agent: *` e `User-agent: SemrushBot` no mesmo grupo. Pela leitura literal, a regra do SemrushBot vale para todos.
- O `Crawl-delay` é de 60 s em oito servidores SAPL e de 10 s nos portais do Rio Grande do Sul e de Goiás. O ETL não segue esse intervalo.
- A Lei nº 12.527/2011, no art. 8º, § 3º, III, manda que os sítios oficiais possibilitem "o acesso automatizado por sistemas externos em formatos abertos, estruturados e legíveis por máquina". Texto conferido numa cópia do Portal Normas (`normas.leg.br`) de 2026-10-13.

## Decisão

1. Nas fontes já coletadas, o `robots.txt` não impede a leitura de dado público oficial. É decisão do mantenedor, de 2026-12-03.
2. A recusa que vale é a resposta do servidor: bloqueio, login, CAPTCHA ou desafio. O projeto segue sem contornar nenhum deles.
3. O cliente continua identificado, com um só User-Agent e com intervalo mínimo entre pedidos ao mesmo servidor. O projeto não troca de identificação para passar por uma recusa.
4. O intervalo é o do projeto, e não o do `Crawl-delay`. No DOCIGP, é de 2 segundos.
5. A restrição fica registrada em `docs/FONTES.md`, na fonte.
6. O SISCAM de Paulínia segue fora, com status "bloqueado". Coletar essa fonte é outra decisão, com ADR próprio.
7. Na fonte nova, o `robots.txt` é lido antes do adaptador, e o ADR dela registra o que diz e o que se decidiu.

## Consequências

- Nenhuma das oito fontes sai do site.
- Quem mantém um desses servidores encontra aqui o que o projeto lê e por quê.

## Limitações

- A auditoria é um retrato de 2026-12-03. O arquivo muda sem aviso, e o ETL não o confere a cada coleta.
- Dois servidores não responderam ao pedido do arquivo, dois responderam 403, e um, 405. Nos outros 28 sem arquivo, a resposta é 404.
- A auditoria cobre as URLs dos cursores publicados. A URL que só aparece numa coleta futura não foi conferida.

## Alternativas consideradas

- **Tirar do site o que os oito arquivos restringem**: descartada pelo mantenedor.
- **Seguir o `Crawl-delay`**: descartada. A 60 s por pedido, as 3.958 URLs do maior SAPL levariam 66 horas.
- **Pedir a liberação a cada órgão**: não feita. Fica com o mantenedor, como os pedidos de `docs/PEDIDOS_DE_ACESSO.md`.
