# ADR-0102: Votações nominais do plenário da ALESP

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O ADR-0100 deixou de fora os votos nominais do plenário da ALESP: eles só existem em PDF, e o ETL não lê PDF.
Até aqui, a participação em votações nominais da ALESP contava os votos em comissão, que só listam quem votou.

Conferido em 2026-11-28, da rede do mantenedor:

- A API do processo legislativo lista as votações nominais de cada ano (`/votacao/{ano}`): 36 em 2022, 35 em 2023, 41 em 2024, 39 em 2025 e 12 em 2026. Cada uma traz a sessão, a data, a propositura e o endereço do relatório do painel (`urlArquivoPrincipal`).
- A descrição publicada da API (`/v3/api-docs`) não tem outra consulta com o voto de cada deputado. `/sessoes-plenarias/{id}/votacoes` repete a lista, sem os votos.
- Dos 163 relatórios, 161 saem do mesmo gerador (FortesReport, PDF 1.2), com uma página. O conteúdo da página não é compactado. Cada texto vem com a posição ("42.75 693.75 Td (ÁTILA JACOMUSSI) Tj"), na codificação WinAnsi.
- A tabela tem duas colunas de deputados. Cada linha traz uma marca (L, G ou P), o nome, o partido e o voto. O pé do relatório traz os totais ("Votos Sim", "Votos Não", "Abstenção") e o resultado ("Aprovado", "Rejeitado" ou vazio).
- Votos nos 161 relatórios: Sim 7.112, Obstrução 4.652, Não 1.875, "---" 847, Licenciado 630 e Abstenção 18.
- Nos 161, a contagem das linhas bate com os totais impressos.
- A marca P aparece uma vez em cada relatório, na linha do presidente da sessão. Em 147 relatórios, o voto dele é "---".
- Os outros 2 relatórios são PDF 1.7, de outro gerador: os das eleições da Mesa de 2023-03-15 e 2025-03-15.
- O relatório traz só o nome do deputado, sem matrícula. 13.673 das 15.134 linhas têm o nome de um perfil (`txNomeParlamentar` ou `txNomePlenario`, sem acento e sem pontuação). As demais têm 18 grafias: abreviações ("CARLA S. MORANDO"), nomes de campanha de 2022 ("ENIO LULA TATTO") e nomes anteriores ("FABIANA BARROSO").
- Os relatórios ficam em `https://www.al.sp.gov.br/repositorio/ementario/votacoes/`. O host respondeu 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.

## Decisão

1. A ALESP ganha a fonte T0 `alesp-plenario-votacoes`: a lista de votações de cada ano e o relatório de cada votação, desde 2022.
2. O ETL lê o relatório do FortesReport com a JDK: expressão regular sobre os textos posicionados, e Windows-1252 para os bytes. Não entra dependência nova (AGENTS.md).
3. O nome, o partido e o voto saem pelas colunas da tabela, na mesma linha. A contagem tem de bater com os totais impressos. Se não bater, a derivação falha e nada vai para o cache.
4. O relatório de outro gerador fica no cache como não lido, sem falha. Ele não muda, e não há o que tentar de novo.
5. O relatório não muda depois de publicado: a coleta pede só o que falta no cache. A lista do ano aberto renova todo dia.
6. O cache guarda o que foi lido, em JSON, e não o PDF.
7. O voto liga ao perfil pelo nome, sem acento e sem pontuação. As 17 grafias conferidas ficam numa tabela fixa, como na ALEPA. Cada grafia foi conferida assim: em nenhum relatório ela aparece junto com o nome do perfil, e o partido é o mesmo. Fabiana Barroso e Monica da Mandata Ativista estão na biografia oficial do perfil.
8. "Patrícia Bezerra" (PSDB, 2022) fica sem perfil. Ela some dos relatórios quando entra Patrícia Gama (PSDB), mas nenhum registro oficial conferido diz que são a mesma pessoa.
9. O deputado licenciado não estava em exercício e não entra.
10. "---" é voto não registrado. O do presidente da sessão sai como "Presidente", e o dos demais, como "Não votou".
11. O voto sai com o órgão "Plenário", a propositura ("PL 407/2026"), a descrição da lista com o resultado ("PL 407/26 SALVO SUBEMENDAS E EMENDAS (Aprovado)"), o partido na data e o endereço do relatório.
12. A participação passa a contar só as votações nominais do plenário, como na ALRN (ADR-0081). Os votos registrados são Sim, Não, Abstenção e Obstrução, como na Câmara. O voto em comissão fica só no bloco de votos.
13. A participação de cada ano cita a lista de votações do ano.

## Consequências

- Coleta real em 2026-11-28, da rede do mantenedor: 188 arquivos baixados, em menos de 1 min, sem falha. O cache das votações de plenário ocupa 1,9 MB.
- 161 votações lidas e 14.480 votos em 144 deputados: Sim 7.096, Obstrução 4.646, Não 1.873, Não votou 700, Presidente 147 e Abstenção 18.
- Saem os 630 votos "Licenciado" e os 24 de Patrícia Bezerra.
- 14.207 votos saem com a propositura. Os outros 273 são de três votações de requerimento sem número na lista (prorrogação da sessão, licença e comissão de representação).
- Participação, somando os deputados: 3.276 votações e 2.918 votos registrados em 2022; 3.111 e 2.907 em 2023; 3.625 e 3.488 em 2024; 3.391 e 3.288 em 2025; 1.077 e 1.032 em 2026.
- Ensaio de `publish` com o cache local: 3.021 perfis, sem rejeição vinda dos dados da ALESP.
- ETL com 528 testes. Cinco são novos, do leitor de relatórios.

## Limitações

- A primeira coleta dos relatórios no runner foi na execução agendada de 2026-11-30 (46367641232): `fetch alesp` com 193 arquivos baixados e 141 do cache, em 54 s, sem falha. O passo tem 22 min de orçamento. A normalização leu 161 relatórios, e os votos de plenário estão no site desde a publicação de 2026-12-01.
- O leitor depende do layout do FortesReport. Se o relatório mudar, a derivação falha e o relatório novo não entra. O que já está no cache segue.
- Os 2 relatórios de outro gerador ficam de fora: as eleições da Mesa de 2023-03-15 e 2025-03-15.
- A ligação pelo nome depende da grafia do relatório. A saída do `normalize` lista os nomes sem perfil.
- O significado das marcas L e G não está no relatório. O projeto não as publica.
- Votação simbólica não tem relatório e fica fora.
- A presença em plenário segue sem coleta (ADR-0100).

## Alternativas consideradas

- **Biblioteca de PDF**: descartada. As dependências do ETL são fixas, e o relatório do painel se lê sem ela.
- **Guardar o PDF no cache**: descartada. São 25 MB, quase tudo da imagem do brasão. O JSON lido ocupa 1,9 MB.
- **Ligar "Patrícia Bezerra" a Patrícia Gama pela troca na tabela**: descartada. A troca no mesmo partido não prova que é a mesma pessoa.
- **Manter os votos em comissão na participação**: descartada. A comissão só lista quem votou, e todo voto sairia registrado.

## Atualização em 2026-12-03

A presença em plenário passou a ser coletada, pela lista de cada deputado e mês (ADR-0111).
