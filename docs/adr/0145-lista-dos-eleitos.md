# ADR-0145: Lista dos eleitos de uma eleição geral

- **Status**: Aceita
- **Data**: 2026-12-21

## Contexto

Em janeiro e fevereiro de 2027 tomam posse os eleitos de 2026.
O site já dá a cada um o mandato com posse prevista (ADR-0006, ADR-0070 e ADR-0072), mas não tem uma lista deles.
O filtro "Aguardando posse" mostra 614 pessoas. São só as que não exercem cargo nenhum hoje.
Quem está em exercício e foi eleito de novo, para o mesmo cargo ou para outro, aparece como "Em exercício", e a eleição fica dentro do perfil.
Faltava responder: quem foi eleito em 2026, por qual partido, quando toma posse e o que faz hoje?

## Decisão

1. **O `publish` grava `eleitos/2026.json` e `eleitos/2026.csv`.** Cada eleito é anotado no momento em que a candidatura do TSE é ligada ao perfil. Não há coleta nova.
2. **Entram os cargos com regra de posse no projeto**: presidente, governador, os vices, senador e deputado federal, estadual e distrital. Suplente de senador não entra: não foi eleito para exercer o cargo.
3. **Só eleição geral, a partir de 2026.** Nas anteriores, o site só tem quem exerceu mandato, e a lista sairia incompleta. A municipal cobre quatro municípios.
4. **Cada linha traz** o cargo, a UF e o partido da candidatura, o resultado como o TSE escreve, a data da posse e o cargo em exercício hoje, se houver. O partido é o da eleição, e não o atual.
5. **Falta de resultado aparece.** Cargo e UF com candidatura e nenhum eleito saem em `sem_resultado`, e a página avisa. A regra lê os dados e não cita estado nenhum no código.
6. **A lista continua valendo depois da posse.** Ela vem da candidatura e da data legal, e não do texto da situação. Muda só o cargo de hoje.
7. **Uma página no site**, `/eleitos/2026`, com filtro por cargo, estado, partido, cargo de hoje e nome. Os filtros ficam no endereço, e cada um só oferece o que traz alguém. A lista vai por cargo, estado e nome. A contagem por partido e cargo segue os filtros, em ordem alfabética, sem percentual nem ranking.

## Consequências

- O cargo de hoje é o que o site conhece. Quem é prefeito ou vereador de município fora da cobertura sai como "Nenhum no site". A página explica.
- A página inicial ganha o bloco "Pelo assunto", com três caminhos: eleitos, votações e lado a lado. O menu do topo não tem espaço para mais um item.
- Lista fora do schema vira rejeição na execução e não sai. O resto da publicação segue.

## Verificação

Ensaio de 2026-12-21, com os dados da coleta local de 2026-12-13:

- 1.650 eleitos, sem repetição: 1 presidente, 27 governadores, 28 vices, 54 senadores, 505 deputados federais, 1.011 estaduais e 24 distritais.
- São as 1.682 cadeiras em disputa menos as 32 do Amapá para deputado. O arquivo usado é de 2026-11-13, sem o resultado delas, e as duas disputas saíram em `sem_resultado`. Nas outras 26 unidades, cada cargo fecha com o número de cadeiras.
- Cargo, estado, partido e resultado iguais aos do arquivo do TSE. Cargo, estado e data de posse iguais aos dos mandatos previstos nos perfis, um a um.
- Hoje, 946 exercem o mesmo cargo, 102 exercem outro e 602 não exercem cargo que o site acompanha.
- Os arquivos que já existiam não mudaram de conteúdo.

## Limitações

- Renúncia antes da posse, morte e decisão judicial só mudam a lista quando o TSE muda o arquivo.
- O TSE não informa, no arquivo coletado, se a candidatura era à reeleição. A página não usa a palavra: diz qual cargo a pessoa exerce hoje.
