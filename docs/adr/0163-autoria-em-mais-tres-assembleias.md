# ADR-0163: Autoria e matéria na ALRN, na ALESC e na ALRS

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0150 e ADR-0155

## Contexto

O ADR-0155 deixou seis casas sem autoria, com o motivo de que a coleta não trazia a matéria votada. Em três delas isso se resolve.

| Casa | Onde está | O que falta coletar |
|---|---|---|
| ALRN | campo `iniciativa` da lista de votações, já baixada, com o id do processo | nada |
| ALESC | ordem do dia, já baixada: autoria, ementa e endereço da proposição | nada |
| ALRS | página da proposição, que abre pelo tipo, número e ano do voto | uma página por matéria votada, uma vez só |

Na ALRS a descrição do voto às vezes é a do requerimento ("Requer preferência para a votação do texto"), e o site não dizia do que tratava o projeto.

## Decisão

1. **As três casas passam a ter matéria, com id, ementa e link, e autoria**, com as regras do ADR-0155.
2. **O deputado com perfil é ligado pelo nome**, com a mesma regra dos votos e das proposições da casa. Órgão, comissão e bancada ficam com o nome da fonte.
3. **Na ALRS, a fonte dá só o primeiro nome quando são vários**: "Deputado(a) Fulano + 18 Deputado(s)". O site escreve o primeiro nome e "mais 18 deputados(as)". Não completa a lista por conta própria.
4. **Da página da ALRS ficam três campos**: id, proponente e ementa. O resto da página não é guardado.
5. **A descrição que repete a ementa não sai duas vezes.** Vale também quando ela só corta o fim ou muda a pontuação, em qualquer casa. Na ALRN e na ALESC, a descrição da votação era a própria ementa. Ela passa ao campo da ementa, na página da votação e nas listas. No arquivo de votos de cada pessoa por ano, que não leva a ementa, a descrição continua.
6. **As aspas da ALRN voltam.** O e-Legis corta o código das aspas curvas e do travessão ao último byte, e o texto saía com caracteres de controle. O ETL devolve os seis sinais. Os outros controles ficam como a fonte manda.

## Verificação

Ensaio com dado real, em 2026-12-22:

| Casa | Votações | Com autoria | Com autor que tem perfil |
|---|---|---|---|
| ALRS | 941 | 941 | 279 |
| ALRN | 862 | 861 | 748 |
| ALESC | 226 | 226 | 23 |

- As 810 páginas de matéria da ALRS responderam.
- Em 277 votações da ALRS, a página do deputado também dá o proponente. O nome é o mesmo nas 277.
- O identificador da matéria e o nome dela batem com os das proposições dos perfis em todas as votações em que os dois existem.
- Na ALRS, 141 votações ficam com a descrição própria, quase todas de requerimento, agora com a ementa do projeto ao lado.
- Publicação inteira comparada com a anterior: os mesmos 69.877 arquivos. Fora das casas mudadas, só mudaram as datas, a descrição de 17 votações do Senado que repetia a ementa e o que veio de coleta mais nova.
- Telas em 1280, 800, 390 e 320 pixels, sem rolagem lateral e sem erro.

## Limitações

- ALEGO, ALEP e ALECE seguem sem autoria na votação.
- A autoria é da matéria, e não do requerimento nem da emenda que foi a voto.
- Na ALRN, o link da matéria é o da consulta pública da casa, em JSON, como já é nas proposições.
- A ALRS vem da coleta local. A matéria votada desde a última semente espera a seguinte.
