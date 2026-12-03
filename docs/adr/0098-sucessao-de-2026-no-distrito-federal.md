# ADR-0098: Sucessão de 2026 no governo do Distrito Federal

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O ADR-0074 registrou a sucessão de 2026 em oito estados. O Distrito Federal ficou de fora.
No site, Ibaneis Rocha saía como governador em exercício, e Celina Leão, como vice-governadora em exercício.
O ADR-0033 encerra o mandato do titular que aparece como candidato a outro cargo no arquivo de candidaturas de 2026.
Ibaneis Rocha não aparece nesse arquivo, e a regra não se aplicou.

Conferido em 2026-11-28:

- A Câmara Legislativa noticia, em 2026-03-30, que Celina Leão assumiu o governo naquele dia, em solenidade na Casa, e que Ibaneis Rocha renunciou no sábado, 2026-03-28. A notícia tem snapshot de 2026-04-14.
- No SINJ-DF, o Decreto nº 48.441, de 2026-03-27, traz a assinatura de Ibaneis Rocha. O Decreto nº 48.442, de 2026-03-30, e o nº 48.448, de 2026-04-01, trazem a de Celina Leão.
- Não há decreto com data de 2026-03-28 nem de 2026-03-29.
- No SINJ-DF, a origem dos decretos passa de "Gabinete do Governador" a "Gabinete da Governadora" em abril de 2026.

## Decisão

1. A sucessão entra por contribuição, como no ADR-0074: `contrib/estadual/governador/{id}/mandato.yaml`, com a fonte `cldf-portal`, que já estava na allowlist, e o snapshot existente.
2. Ibaneis Rocha: governador de 2023-01-01 a 2026-03-30. A situação diz a renúncia, em 2026-03-28, no prazo de desincompatibilização, e a posse da sucessora, em 2026-03-30. Não diz que ele concorreu: a fonte não diz, e o TSE não traz a candidatura.
3. Celina Leão: governadora de 2026-03-30 a 2027-01-06, com o mandato de vice encerrado em 2026-03-30.
4. O mandato do titular termina na posse da sucessora, como no ADR-0074.
5. Nenhuma mudança de código.

## Consequências

- Celina Leão passa a governadora em exercício no site, e Ibaneis Rocha, a fora de exercício.
- O mandato da contribuição vai até 2027-01-06, data da posse dos eleitos em 2026. O mandato seguinte vem do arquivo de candidaturas do TSE.
- `normalize contrib`: 34 registros manuais válidos. As 68 URLs de `contrib` responderam. O trecho citado foi conferido no snapshot e na página atual.

## Limitações

- A data da posse vem da própria notícia, publicada em 2026-03-30 ("nesta segunda-feira (30)"). O comentário do arquivo diz isso.
- No SINJ-DF, 205 dos 206 decretos de 2023-01-09 a 2023-03-15 trazem a assinatura de Celina Leão, 204 deles como "Governadora em exercício". O outro, o nº 44.221, republicado, traz a de Ibaneis Rocha. Os de 2023-01-06 e os de 2023-03-16 em diante trazem a de Ibaneis Rocha.
- O site não registra substituição temporária: os decretos desse período saem no perfil do titular. A nota do bloco diz isso.
- Não conferido: outros nove governadores em exercício no site também não têm candidatura em 2026 no arquivo do TSE (AL, MA, PR, RJ, RN, RO, RR, RS e TO). Conferidos em 2026-12-03 no ADR-0103: Rio de Janeiro e Roraima trocaram de governador em 2026; os outros sete seguem no cargo.

## Alternativas consideradas

- **Citar o Diário Oficial do Distrito Federal**: descartada nesta etapa. A edição com a renúncia não teve o snapshot conferido.
- **Deduzir a posse da origem "Gabinete da Governadora" no SINJ-DF**: descartada. O Decreto nº 48.442, de 2026-03-30, já assinado pela sucessora, e 30 decretos de abril ainda saem como "Gabinete do Governador".
