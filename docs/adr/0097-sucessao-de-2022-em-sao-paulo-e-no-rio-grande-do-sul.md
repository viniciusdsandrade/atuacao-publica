# ADR-0097: Sucessão de 2022 nos governos de São Paulo e do Rio Grande do Sul

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O ADR-0074 registrou a sucessão nos governos estaduais de 2026. A de 2022 ficou de fora.
Os governadores eleitos em 2018 saem no site com o mandato inteiro, de 2019-01-01 a 2023-01-01, pela regra de `contrib/mandatos.yaml`.
Dois deles renunciaram em 2022, em estados que já têm dados do Executivo desse ano:

- São Paulo: os 1.140 atos de 2022 saíam todos no perfil de João Doria. Os decretos de 2022-04-01 em diante são assinados por Rodrigo Garcia.
- Rio Grande do Sul: os meses de despesa de 2022 saíam todos no perfil de Eduardo Leite.

Conferido em 2026-11-28:

- A Alesp noticia, em 2022-04-01, que o presidente da Assembleia deu posse a Rodrigo Garcia na manhã daquele dia, e que o ofício de renúncia de João Doria foi protocolado na tarde de 2022-03-31. A notícia tem snapshot de 2022-04-08.
- No repositório de legislação da Alesp, os decretos de 2022-03-31 (nº 66.617 e nº 66.622) trazem a assinatura de João Doria, e os de 2022-04-01 (nº 66.625 e nº 66.627), a de Rodrigo Garcia.
- A Assembleia do Rio Grande do Sul noticia, em 2022-03-31, que deu posse a Ranolfo Vieira Júnior naquela tarde, em função da renúncia de Eduardo Leite, oficializada à Casa na véspera.
- A notícia gaúcha tem snapshot de 2022-08-02, no endereço anterior do portal (`www.al.rs.gov.br/eleicoes/DetalheAgencia/...`), que hoje responde 500. O endereço atual (`ww4.al.rs.gov.br/noticia/327906`) traz o mesmo texto e não tem snapshot.

## Decisão

1. A sucessão de 2022 entra por contribuição, como a de 2026 (ADR-0074): `contrib/estadual/governador/{id}/mandato.yaml`, com fonte T0 e snapshot já existente.
2. São Paulo: João Doria, governador de 2019-01-01 a 2022-04-01; Rodrigo Garcia, governador de 2022-04-01 a 2023-01-01, com o mandato de vice encerrado em 2022-04-01.
3. Rio Grande do Sul: Eduardo Leite, governador de 2019-01-01 a 2022-03-31; Ranolfo Vieira Júnior, governador de 2022-03-31 a 2023-01-01, com o mandato de vice encerrado em 2022-03-31.
4. O mandato do titular termina na posse do sucessor, como no ADR-0074. Em São Paulo, a renúncia é de 2022-03-31 e a posse, de 2022-04-01: a situação do titular diz as duas datas.
5. Uma fonte entra na allowlist, T0 e de primeira parte: `alesp-noticias`. A notícia gaúcha usa `alrs-portal`, que já existia.
6. No Rio Grande do Sul, `url_origem` é o endereço atual da notícia, e `snapshot_url`, a captura da mesma matéria no endereço anterior. O comentário de cada arquivo diz isso.
7. Nenhuma mudança de código: a contribuição substitui o mandato da regra do mesmo cargo e período (ADR-0074).

## Consequências

Ensaio de `publish` com o cache local, em 2026-11-28: 3.004 perfis, sem rejeição nova.

- João Doria sai com 236 atos, de 2022-01-03 a 2022-03-31. Rodrigo Garcia, com 904, de 2022-04-01 a 2022-12-30. Juntos, os mesmos 1.140 de antes.
- Rodrigo Garcia e Ranolfo Vieira Júnior passam a ter governador como papel principal, com o mandato encerrado em 2023-01-01.
- Eduardo Leite segue com o mandato vigente da eleição de 2022. Na despesa, fica com janeiro a março de 2022 e com 2023 em diante: 43 meses.
- Ranolfo Vieira Júnior sai com 9 meses de despesa, de março a dezembro de 2022. A fonte não tem o arquivo de abril de 2022 (ADR-0082).
- Março de 2022 aparece nos dois perfis gaúchos: a despesa é mensal, e o mês da posse conta para quem saiu e para quem entrou.
- `normalize contrib`: 31 registros manuais válidos. As 62 URLs de `contrib` responderam.
- Cada trecho citado foi conferido no snapshot e na página atual.

## Limitações

- A data de fim de João Doria no perfil é 2022-04-01, a da posse do sucessor. O ofício de renúncia diz "a partir desta data", em 2022-03-31.
- No Rio Grande do Sul, a renúncia foi oficializada em 2022-03-30, e o mandato termina na posse do sucessor, em 2022-03-31. A notícia não diz o motivo da renúncia, e a situação do perfil também não.
- O endereço atual da notícia gaúcha não tem snapshot. Se o mantenedor pedir a captura ao Internet Archive, o registro pode citar o mesmo endereço nos dois campos.
- Não levantado: os outros estados com troca de governador em 2022. Nenhum deles tem bloco do Executivo de 2022 no site.

## Alternativas consideradas

- **Citar a notícia do governo gaúcho**, que tem snapshot no mesmo endereço: descartada. A ordem do ADR-0074 põe o portal da assembleia antes do portal de notícias do governo, e a captura da assembleia traz o mesmo texto.
- **Encerrar o mandato de João Doria em 2022-03-31**: descartada. Com o fim antes da posse do sucessor, os seis decretos de 2022-03-31, assinados por ele, ficariam sem perfil.
- **Citar o Diário Oficial**: descartada. As edições de 2022 não têm snapshot conferido.
