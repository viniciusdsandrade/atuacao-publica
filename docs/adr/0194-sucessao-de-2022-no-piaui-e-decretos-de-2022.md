# ADR-0194: Sucessão de 2022 no governo do Piauí e decretos de 2022

- **Status**: Aceita
- **Data**: 2026-12-31

## Contexto

O ADR-0127 pôs no site os decretos do Governo do Piauí de 2023 em diante. Os de 2022 ficaram de fora.
No site, o governador eleito em 2018 tinha mandato até 2022-04-02, o prazo da Constituição para quem concorre a outro cargo.
De 2022-04-02 ao fim de 2022, o site não tinha governador do Piauí: a vice-governadora só tinha o mandato de vice.
O ADR-0097 registrou a sucessão de 2022 em São Paulo e no Rio Grande do Sul. A do Piauí não tinha sido levantada.

Conferido em 2026-12-31, com um cliente genérico:

- A Assembleia Legislativa do Piauí publicou duas notícias em 2022-03-31, no portal `www.al.pi.leg.br`.
- A primeira diz que Wellington Dias apresentou à Mesa Diretora, "nesta quinta-feira (31)", o pedido de renúncia. O documento foi lido em Plenário na sessão que deu posse a Regina Sousa, até então vice-governadora.
- A segunda diz que Regina Sousa tomou posse na Assembleia, "na manhã desta quinta-feira", logo após a leitura da renúncia. Ela não diz o dia do mês.
- As duas páginas trazem a data de publicação e a da última modificação: 31/03/2022.
- As duas têm snapshot no Internet Archive, de 2025-09-13. Cada trecho citado foi conferido no snapshot e na página atual.
- O rodapé do portal declara a licença Creative Commons 4.0, com atribuição e compartilhamento pela mesma licença.
- No LEGIBUS, a lista de 2022 segue com 1.267 registros, do nº 20.492 ao nº 21.760. Pela ementa, entram 482.
- Nenhum dos 482 tem a data de 2022-03-31. São 93 até 2022-03-29 e 389 de 2022-04-01 em diante.
- Doze arquivos de decreto de 2022 foram lidos. Os cinco de 2022-01-07 a 2022-03-29 trazem a assinatura de Wellington Dias. Os sete de 2022-03-31 a 2022-12-30, a de Regina Sousa.
- O único registro de 2022-03-31 é o Decreto nº 20.854, de pessoal, que não entra. Ele já traz a assinatura de Regina Sousa, como governadora.
- O Decreto nº 20.895, de 2022-04-06, diz que "a Vice-Governadora sucedeu o Governador do Estado".

## Decisão

1. A sucessão de 2022 no Piauí entra por contribuição, como a de São Paulo e a do Rio Grande do Sul (ADR-0097): `contrib/estadual/governador/{id}/mandato.yaml`, com fonte T0 e snapshot já existente.
2. Wellington Dias: governador de 2019-01-01 a 2022-03-31.
3. Regina Sousa: governadora de 2022-03-31 a 2023-01-01, com o mandato de vice encerrado em 2022-03-31.
4. O mandato do titular termina na posse da sucessora, como no ADR-0074. No Piauí, a renúncia e a posse são do mesmo dia.
5. Uma fonte entra na allowlist, T0 e de primeira parte: `alepi-noticias`.
6. O registro do titular cita a notícia da renúncia. Os dois registros da sucessora citam a notícia da posse.
7. A série dos decretos do Piauí passa a começar em 2022, como nos outros estados. As regras do adaptador `executivopi` não mudam (ADR-0127).
8. O decreto vai para quem governava na data dele, como nos outros estados (ADR-0075): até 2022-03-30, Wellington Dias; de 2022-03-31 em diante, Regina Sousa.
9. A nota do bloco no site passa a dizer "de 2022 em diante" e "cerca de um terço da série".
10. Os decretos de 2022 do Tocantins seguem de fora (ADR-0126).

## Consequências

- 2.422 decretos: 482 de 2022 e os mesmos 1.940 de 2023 a 2026.
- Wellington Dias sai com 93 decretos, de 2022-01-07 a 2022-03-29. Regina Sousa, com 389, de 2022-04-01 a 2022-12-30.
- Regina Sousa passa a ter governador como papel principal, com o mandato encerrado em 2023-01-01.
- A situação de Wellington Dias passa a dizer a renúncia, com a data. Antes, dizia o prazo da Constituição.
- Com 2022, ficam de fora pela ementa 1.398 dos 3.830 registros, 36%. De 2023 a 2026, eram 24%. Em 2022, são 62%: 785 de 1.267, quase todos de pessoal.
- A coleta completa passa a ser a abertura da página e 16 pesquisas. O ano de 2022 é fechado: é pesquisado uma vez.
- O cache passa de 0,3 MB para 0,4 MB.
- `normalize contrib`: 47 registros manuais válidos.

## Verificação

- Coleta do adaptador contra a base real, em 2026-12-31, com um cliente genérico e numa pasta fora dos dados: a página e 16 pesquisas em 47 s, sem falha.
- Os 1.940 decretos de 2023 a 2026 saíram iguais aos publicados no site, campo a campo.
- Os testes do adaptador falham com o ano inicial anterior.
- `normalize contrib` recusa o registro com CPF no trecho citado e o registro com o endereço fora do domínio da fonte.
- Triagem das sequências de palavras com maiúscula nas 482 ementas de 2022 que entram: nome de lugar, de órgão, de empresa com benefício fiscal e de homenageado em luto oficial. Nenhum é de servidor.
- O ensaio de `publish`, com os registros de antes e com os de depois, está em `docs/ROADMAP.md`.

## Limitações

- A notícia da posse não diz o dia do mês. A data vem da publicação da página e da outra notícia, do mesmo dia.
- Os snapshots são de 2025-09-13, mais de três anos depois do fato.
- A lista não informa quem assinou cada ato. Dos 482 decretos de 2022 que entram, onze arquivos foram lidos.
- Não foi conferido se há decreto assinado por quem estava no exercício do cargo: ele sairia no perfil do titular.
- Não levantado: se o Diário Oficial de 2022-03-31 publica a posse e se a edição tem snapshot.
- A regra dos decretos de pessoal é por texto. Em 2022, ela tira 785 registros: 688 são de progressão, promoção, enquadramento e reenquadramento de servidor.
- Os quatro decretos de luto oficial de 2022 entram, com o nome do homenageado, como nos outros anos (ADR-0127).
- Dois decretos de benefício fiscal de 2022 trazem empresa com sobrenome de pessoa no nome. Entram, como os demais de benefício fiscal.
- Tocantins: a sucessão de 2022 não foi levantada. Os 35 primeiros decretos de 2022 trazem a assinatura do vice-governador, no exercício do cargo (ADR-0126).

## Alternativas consideradas

- **Citar a mesma notícia nos três registros**, a da renúncia, que traz o dia entre parênteses: descartada. A notícia da posse é a que trata do ato da sucessora, e a página dela traz a data.
- **Citar a notícia do governo do estado**: descartada. A ordem do ADR-0074 põe o portal da assembleia antes do portal de notícias do governo.
- **Ler os 482 arquivos para saber quem assinou cada decreto**: descartada. Seriam 482 downloads de páginas do Diário Oficial, e o adaptador não lê o arquivo de nenhum decreto.
