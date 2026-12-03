# ADR-0103: Sucessão no Rio de Janeiro, em Roraima e em Alagoas

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ADR-0098 deixou nove governadores por conferir (AL, MA, PR, RJ, RN, RO, RR, RS e TO).
Todos saem em exercício no site, e nenhum tem candidatura em 2026 no arquivo do TSE. Sem candidatura, o ADR-0033 não encerra o mandato.

Conferido em 2026-12-02 e 2026-12-03, em fonte oficial:

- **Rio de Janeiro**: Cláudio Castro renunciou em 2026-03-23 (notícia do STF de 2026-04-08). O vice-governador, Thiago Pampolha, tinha renunciado em 2025-05-21 (notícia da Alerj). O governo interino ficou a cargo do presidente do Tribunal de Justiça.
- **Rio de Janeiro, 2021**: a Alerj deu posse a Cláudio Castro no governo em 2021-05-01, no dia seguinte ao impeachment de Wilson Witzel. No site, os dois saíam com os mandatos de 2019 a 2023.
- **Roraima**: Edilson Damião tomou posse no governo em 2026-03-27, com a renúncia de Antonio Denarium. Em 2026-04-30, com o mandato dele cassado pelo TSE, o presidente da Assembleia, Soldado Sampaio, assumiu como interino. As duas trocas saem nas notícias da Assembleia.
- **Roraima, hoje**: a Lei Complementar nº 383, de 2026-11-30, traz a assinatura de Francisco dos Santos Sampaio como "Governador do Estado de Roraima - Interino" (sistema da Assembleia, norma 5479).
- **Alagoas**: o governador segue no cargo. O vice-governador, Ronaldo Lessa, renunciou: o Ofício nº 65 de 2026, do Gabinete Civil, informa a renúncia à Assembleia, com apresentação em 2026-10-09.
- **Seguem no cargo os governadores de** AL (Diário Oficial de 2026-12-02), MA (Assembleia, 2026-11-24), PR (Agência Estadual de Notícias, 2026-11-16), RN (Diário Oficial de 2026-12-02), RO (Lei nº 6.577, de 2026-11-24, e Diário Oficial de 2026-11-26), RS (portal do governo, 2026-12-02) e TO (Decreto nº 7.282, no Diário Oficial de 2026-12-02).
- **Seguem no cargo os vice-governadores de** PR (2026-11-17), RN (Diário Oficial de 2026-12-02) e RS (2026-11-30).

## Decisão

1. As correções entram por contribuição com fonte T0, como no ADR-0074.
2. Cláudio Castro: governador de 2021-05-01 a 2023-01-01, com o mandato de vice encerrado em 2021-05-01, e de 2023-01-01 a 2026-03-23.
3. Na renúncia de 2026 não houve posse de sucessor eleito na chapa. O mandato termina na renúncia, como no Amazonas (ADR-0086).
4. O governador interino do Rio de Janeiro é desembargador e não tem perfil. O estado sai sem governador em exercício. A situação do perfil de Cláudio Castro diz quem ficou com o governo interino.
5. Wilson Witzel: governador de 2019-01-01 a 2021-05-01. O mandato do titular termina na posse do sucessor, como no ADR-0074.
6. Thiago Pampolha: vice-governador de 2023-01-01 a 2025-05-21.
7. Antonio Denarium: governador de 2023-01-01 a 2026-03-27. O mandato de 2019 a 2023 não muda.
8. Edilson Damião: vice-governador de 2023-01-01 a 2026-03-27, e governador de 2026-03-27 a 2026-04-30.
9. Soldado Sampaio: governador interino de 2026-04-30 a 2027-01-06, data da posse dos eleitos em 2026.
10. Ronaldo Lessa: vice-governador de 2023-01-01 a 2026-10-09, a data em que a renúncia foi apresentada à Assembleia.
11. Entram na allowlist `stf-noticias` e `alerr-noticias`. `alerj-portal` e `aleal-proposicoes` já estavam nela.
12. Código: quando a contribuição muda a situação do papel principal, muda também a prioridade dele. Sem isso, quem deixou de ser vice seguia com a prioridade de quem está em exercício. O mandato de governador já encerrado perdia a disputa, e Edilson Damião saía com "vice-governador" como cargo principal.

## Consequências

- No site, o Rio de Janeiro deixa de ter governador e vice em exercício. Roraima passa a ter o governador interino e fica sem vice. Alagoas fica sem vice.
- São 26 os governos com governador em exercício.
- A situação repete o que a fonte diz. O impeachment, a cassação e a renúncia saem como a fonte oficial registra, sem juízo.
- `normalize contrib`: 44 registros manuais válidos. As 88 URLs de `contrib` responderam.
- Cada trecho citado foi conferido no snapshot e na página atual.

## Limitações

- **Alagoas**: o ofício não tem o texto publicado. A data é a da apresentação. No Diário Oficial do Estado, o expediente de 2026-11-03 ainda traz o vice-governador, e o de 2026-11-10, não. O snapshot do ofício foi pedido ao Internet Archive em 2026-12-03.
- **Rio de Janeiro**: a notícia da Alerj sobre o vice não traz o ano por extenso. O ano vem da mensagem votada ("Mensagem 15/25"). O site não registra o interino, porque ele não tem perfil.
- **Rio de Janeiro, 2021**: Cláudio Castro exerceu o governo como interino desde agosto de 2020. O site não registra substituição temporária (ADR-0098): o mandato começa na posse.
- **Roraima**: a norma que mostra o interino no cargo é um PDF digitalizado, sem snapshot. Ela está só no comentário do arquivo.
- **Não conferido em fonte oficial recente**: os vice-governadores de MA, RO e TO, e os dos estados fora da lista do ADR-0098 (AP, BA, CE, MS, PE, PI, SC, SE e SP).

## Alternativas consideradas

- **Dar perfil ao governador interino do Rio de Janeiro**: descartada. O site cobre quem exerceu mandato eletivo. O presidente do Tribunal de Justiça não foi eleito.
- **Encerrar o mandato de Cláudio Castro na decisão do TSE de 2026-03-24**: descartada. A notícia do TSE diz que ele tinha renunciado na véspera.
- **Deduzir a saída do cargo pela ausência de candidatura no TSE**: descartada. Sete dos nove governadores sem candidatura seguem no cargo.
- **Usar a imprensa**: descartada. Ela serviu só de pista para achar a fonte oficial (política editorial).
