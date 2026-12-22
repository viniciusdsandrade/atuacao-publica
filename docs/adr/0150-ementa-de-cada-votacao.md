# ADR-0150: A ementa da matéria em cada votação

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0143 e ADR-0144

## Contexto

A lista de votações mostra a sigla da proposição e a descrição da fonte: "PEC 287/2016. Mantido o texto."
Quem não conhece a sigla não sabe do que se trata, e a busca por assunto quase não acha nada. "Saneamento básico" não aparecia em nenhuma das 3.916 votações da Câmara.

O assunto da matéria está na ementa, que a fonte publica:

| Casa | Onde está a ementa | Já é coletada? |
|---|---|---|
| Câmara | API de proposições, `/proposicoes?id=`, até cem por consulta | não |
| Senado | campo `ementa` de cada votação | sim |
| ALESP | arquivo de proposituras do portal de dados abertos | sim, de 2022 em diante |

Em outras casas a descrição da votação já é a ementa ou o assunto: ALESC, ALEP, ALRN, ALRS, ALECE e ALEGO.
Nas casas que usam o SAPL e na ALEPA, a votação só traz a sigla e o resultado.

## Decisão

1. **Cada votação ganha a matéria votada**: a ementa, a página da matéria na fonte, a fonte e a data de captura. Sem ementa na fonte, o campo fica nulo.
2. **A ementa é a da matéria que o site já mostra** (ADR-0144). O que se votou em cada caso segue na descrição, e as duas saem separadas.
3. **O texto é o da fonte**, em uma linha só, sem entidade HTML e sem dado pessoal. O site não resume nem reescreve.
4. **Uma vez por votação.** O ETL grava a matéria em `normalizado/{casa}/votacoes.json`, junto com as bancadas do ADR-0146, e o `publish` a põe na votação e na lista da casa. Ela não vai em cada um dos 1,6 milhão de votos: os arquivos anuais dos perfis não mudam.
5. **Na Câmara, a coleta pede as matérias que tiveram votação nominal**, em blocos de cem, uma vez por semana. A lista de ids sai do arquivo anual de votações. O id novo muda o endereço do bloco, e o bloco é pedido no mesmo dia. A falha deixa a fonte parcial e não derruba o resto.
6. **Essa consulta também dá o nome da matéria**, quando os objetos da votação não o dão: 251 votações. Antes ele vinha do arquivo anual de proposições, que começa em 2019, e 33 delas ficavam sem proposição. Se a consulta falhar sem cópia no cache, essas votações ficam sem nome até a coleta seguinte.
7. **Na ALESP, o recorte das proposituras guarda a ementa das que foram votadas em comissão**, mesmo as de antes de 2022.
8. **No site**, a ementa aparece na página da votação, com o link da matéria na fonte, e na lista, e entra na busca. Na lista ela sai cortada em três linhas. Durante a busca, sai inteira, porque a palavra achada pode estar na parte cortada.
9. **Nos votos de uma pessoa**, os vinte mais recentes, que vão no perfil, já trazem a ementa. Na lista de um ano e no lado a lado, o navegador a busca na lista da casa. O índice das casas diz quantas votações têm ementa, para não baixar lista à toa. Se a lista não responder, os votos aparecem sem a ementa.

## Consequências

- A busca por assunto passa a valer para a Câmara, o Senado e a ALESP. Na Câmara, "saneamento básico" acha 23 votações, "arma de fogo", 31, e "energia elétrica", 33. As três buscas não achavam nenhuma.
- A ementa usa o nome oficial do assunto. "Sistema tributário" acha 49 votações da Câmara, e "reforma tributária", nenhuma. A tela sem resultado diz isso.
- A ementa pode citar texto que a votação mudou. Ela diz do que trata a matéria, e não o que foi aprovado. A página da votação avisa.
- As listas ficam maiores. Somando os anos, a da Câmara passa de 167 para 362 KB, a do Senado, de 58 para 132 KB, e a da ALESP, de 124 para 521 KB. A maior de um ano só tem 139 KB. A pasta publicada cresce 10 MB, de 603 para 613 MB.

## Verificação

Em 2026-12-22, com os dados do ensaio de 2026-12-21:

- Pelo código do ETL, 17 consultas trouxeram as 1.606 matérias da Câmara com votação nominal desde 2019, em menos de 5 segundos. O arquivo de proposituras da ALESP foi baixado de novo e recortado em 41 segundos.
- Com ementa: 3.915 das 3.916 votações da Câmara, as 1.165 do Senado e 7.141 das 7.147 da ALESP.
- Cada ementa publicada foi comparada com o arquivo bruto da fonte por uma conta feita em outra linguagem. Só duas votações diferem, da mesma matéria: a fonte escreve um CPF na ementa, e a guarda o tira.
- O resultado foi comparado, campo a campo, com o de antes: as listas, as 17.903 votações, os 3.062 perfis e os 40.384 arquivos anuais. Só entraram a ementa e o nome das 33 votações que não tinham proposição, que alcança 12.292 votos. Nas proposições da ALESP, o arquivo baixado de novo mudou a data de captura e uma data de apresentação.
- Testes do ETL: 701. Site com 44 testes unitários. Navegador: 195 testes no Chromium e 293 no Firefox, no Safari e no iPhone emulados, um pulado em cada grupo, nenhuma falha.

## Alternativas consideradas

- Pôr a ementa em cada voto: descartado. Seriam cerca de 72 MB a mais, com o mesmo texto repetido em centenas de perfis.
- Usar também a indexação da Câmara, que às vezes traz o apelido: adiado. O arquivo anual tem a indexação de 893 das 1.606 matérias. Para as anteriores a 2019, seria uma consulta por matéria.
- Escrever um resumo em linguagem simples: descartado. O site não publica texto gerado sobre a atuação de ninguém.

## Limitações

- A proposição apensada é votada na matéria principal (ADR-0144), e a ementa é a da principal.
- A ementa é a de hoje. Quando a Câmara a troca, o texto traz a antiga e a nova, depois de "NOVA EMENTA".
- Na ALESP, ficam sem ementa três requerimentos sem matéria e três votações de plenário de dois projetos de 2021.
- No cache do CI, a ementa das matérias da ALESP anteriores a 2022 só chega quando o arquivo de proposituras for baixado de novo, em até uma semana.
- As casas do SAPL e a ALEPA seguiam sem ementa. O ADR-0151 as trouxe.
