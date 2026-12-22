# ADR-0154: O tema oficial da matéria votada

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0150 e ADR-0152

## Contexto

A busca nas votações acha palavras da ementa. Quem quer ver as votações de saúde precisa adivinhar as palavras: "SUS", "vacina", "hospital", "plano de saúde".
A Câmara e o Senado já classificam a matéria por assunto. O site não usava essa classificação nas votações.

| Casa | Classificação | Onde está | Já é coletada? |
|---|---|---|---|
| Câmara | 32 temas, um ou mais por proposição | arquivo anual `proposicoesTemas-{ano}`, pelo ano da proposição | de 2019 em diante |
| Senado | árvore de 181 classes, em até três níveis | `/processo?codigoClasse=`, uma consulta por classe | não |

Nas outras casas com votação nominal no site, o tema não está nos dados que a coleta traz. O SAPL tem um cadastro de assuntos, e só duas casas o usam: na ALEAM, 36 das 3.397 votações são de matéria com assunto; na ALEPI, nenhuma das 160.

No Senado, a lista de processos não diz a classe. O detalhe de um processo diz, um por vez. A consulta por classe não traz os processos das classes de baixo.

## Decisão

1. **Cada votação da Câmara e do Senado ganha os temas da matéria votada**, com os nomes que a casa usa, a página de origem e a data de captura. O site não cria tema, não junta nomes parecidos e não classifica nada.
2. **Na Câmara, a coleta pede também o arquivo de temas dos anos das matérias votadas anteriores à cobertura.** Há matéria votada de 1995. São 19 arquivos, renovados uma vez por semana.
3. **No Senado, a coleta faz duas consultas por classe**: os processos deliberados desde o início da cobertura e os que ainda tramitam. As duas de uma classe são renovadas no mesmo dia, e as classes se espalham pela semana. São cerca de 52 consultas por dia.
4. **No Senado, a classe leva junto as de cima.** O processo em "Política Social > Saúde > Saúde Pública" tem os três temas. Quem escolhe "Política Social" vê também os de Saúde.
5. **As proposições dos senadores ganham os mesmos temas.** Até aqui o site dizia que a fonte não os informa.
6. **As duas coletas são dado complementar.** A falha deixa a fonte parcial, vale a cópia anterior, e o resto da casa segue.
7. **No site, "Tema" é um filtro** na lista de votações, nos votos e nas proposições de uma pessoa e no lado a lado. As opções são os temas presentes na lista, em ordem alfabética, sem contagem por voto nem por partido. A escolha fica no endereço. Nas proposições, vale também para a ALMG e a CLDF, que já publicavam o tema: 49.427 de 58.945 registros na primeira e os 26.232 da segunda.
8. **Os temas aparecem em cada votação**, também nos votos recentes do perfil, e entram na busca por palavra. Na página da votação, cada tema leva às outras votações dele na mesma casa.
9. **O filtro diz o que deixou de fora.** Com um tema escolhido, a página informa quantas votações da lista não têm tema na fonte.
10. **O endereço de origem é o que mostra os temas ao público.** Na Câmara, a consulta de temas da proposição. No Senado, a página da matéria, no campo "Assunto". A página da medida provisória é do Congresso e não o mostra: para ela, vale o processo no serviço de dados do Senado.
11. **A planilha ganha a coluna de temas** nas listas de votações, nos votos e no lado a lado.

## Consequências

- No ensaio, 3.364 das 3.916 votações da Câmara têm tema, e 598 das 1.165 do Senado. No Senado, toda PEC, PL, PLP e MPV votada tem classe. A indicação de autoridade, que é quase metade das votações, não tem.
- "Saúde" acha 422 votações, 370 na Câmara e 52 no Senado. Em 277 delas a palavra não aparece na proposição, na descrição nem na ementa.
- Oito nomes existem nas duas casas: Administração Pública, Comunicações, Direitos Humanos e Minorias, Educação, Indústria, Comércio e Serviços, Saúde, Trabalho e Emprego e Turismo.
- 7.592 das 30.663 proposições de senadores ganham tema. Requerimento e indicação não têm classe na fonte.
- As listas de votações das duas casas crescem 5%. A coleta da Câmara ganha 5 s por semana. A do Senado levou 93 s na primeira vez, com 363 consultas.
- O bloco de proposições dos senadores passa a citar a árvore de classes entre as fontes, e a data do bloco é a da captura mais nova delas.

## Verificação

- 710 testes do ETL, com a coleta, a junção e a publicação dos temas.
- Ensaio com dados reais, 18.105 votações de 12 casas. Dos 62.131 arquivos publicados, só mudou o que esta decisão acrescenta, além dos dois arquivos de `_meta` que registram a execução.
- Conta à parte, em Python, a partir dos arquivos brutos: 5.081 votações e 62.646 registros de proposições de senadores, sem nenhuma diferença.
- Na fonte: as 968 matérias votadas no Senado, uma a uma, pelo serviço de dados da matéria, e 13 matérias da Câmara pela consulta de temas. Todas iguais.
- 57 testes unitários do site. De ponta a ponta, 219 passam no Chromium, no computador e no celular, e 329 no Firefox, no Safari e no iPhone, com um pulado em cada grupo.
- 22 planilhas baixadas pelo navegador e comparadas com os arquivos publicados: 788.185 células, sem diferença.
- Telas em 1280, 800, 390 e 320 px, nos dois temas de cor: sem rolagem lateral, sem erro de console e sem pedido a outro site.
- Com o processador 4 vezes mais lento, o filtro de tema responde em 46 ms na lista de todas as casas e todos os anos.

## Alternativas consideradas

- Classificar as outras casas por palavras da ementa: descartado. Seria uma classificação do site, e não da fonte.
- Juntar os temas das duas casas numa lista comum: descartado pelo mesmo motivo. "Saúde" existe nas duas, e "Finanças Públicas e Orçamento", só na Câmara. Com todas as casas na tela, o nome igual vale para as duas, e o diferente aparece à parte.
- Uma consulta de temas por matéria na API da Câmara: descartado. Seriam 1.606 consultas no lugar de 19.
- Ler a classe no detalhe de cada processo do Senado: descartado. Seriam 968 consultas só das matérias votadas, e mais de 30 mil das proposições dos senadores. O detalhe serve para conferir.
- Usar os assuntos do SAPL na ALEAM: descartado. O filtro acharia 36 votações em 3.397 e pareceria dizer que as outras não tratam do assunto.
- Contar os votos de cada pessoa por tema: descartado. "Sim" muda de sentido de uma votação para outra, e a soma pareceria uma posição sobre o tema.

## Limitações

- O tema é da matéria, e não do que se votou. O requerimento de adiar a votação de um projeto de saúde fica em Saúde.
- Requerimento, recurso, relatório e indicação de autoridade ficam sem tema: as fontes não os classificam. Alguns projetos também: na Câmara, 16 votações de PL e de PLP; no Senado, 6 de PDL e de PRS.
- Os temas são os de hoje. Se a casa reclassifica a matéria, as votações antigas acompanham.
