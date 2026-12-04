# ADR-0120: Autor e páginas das matérias no SAPL

- **Status**: Aceita
- **Data**: 2026-12-04

## Contexto

As matérias das oito assembleias em SAPL vêm de `materia/materialegislativa/?autores={autor}&ano={ano}` (ADR-0045). O piloto municipal usa a mesma consulta. A conferência de 2026-12-04 achou dois defeitos, e o ensaio da correção achou mais dois.

- **Páginas.** A API do SAPL 3 indica a página seguinte em `pagination.links.next`. O código das assembleias procurava `next` na raiz da resposta, onde ele não existe. A coleta parava na primeira página, de 100 matérias. Na cópia local de 2026-12-04, faltavam 74.494 matérias, em 894 páginas: ALPB 33.582, ALERO 17.842, ALEAM 17.312, ALEAC 2.526, ALEAL 1.623, ALETO 1.468, ALERR 124 e ALEPI 17. O piloto municipal já seguia `pagination.links.next`.
- **Autor.** `base/autor/?object_id={id}` traz todo autor com aquele número: o parlamentar e também a comissão, a frente parlamentar, o bloco parlamentar ou o órgão de mesmo `object_id`. Em 55 parlamentares havia mais de um autor, e sempre um só do tipo "Parlamentar". O código ficava com o primeiro da lista.
- Em 40 deputados e vereadores, o primeiro era outro autor: uma comissão em 39 casos e uma frente parlamentar em um. São ALERR 21, ALETO 7, ALEAL 6, ALEPI 3, ALEAM 1 e o piloto municipal 2. O perfil mostrava as matérias da comissão, 54 no total, e nenhuma do parlamentar.
- **404 passageiro.** No ensaio, a API da ALEAM respondeu 404 a uma página que existia, em meio a respostas 503. Minutos depois, a mesma página respondeu 200. O código guardava o 404 como página vazia, e a lista parava ali. No ano fechado, a cópia vale para sempre: a lista ficaria incompleta sem volta.
- **Fontes do bloco.** O bloco de proposições das assembleias citava uma fonte por matéria, porque o código não declarava as páginas lidas. O perfil da ALPB chegava a 400 fontes. Com todas as páginas, chegaria a milhares, e o site lista cada uma.

## Decisão

1. A coleta segue `pagination.links.next` até a última página. O `next` na raiz, do formato antigo da API, continua aceito.
2. O autor do parlamentar é o do tipo "Parlamentar". O id desse tipo vem de `base/tipoautor/`, coletado uma vez por semana em cada casa. Bancada, bloco e frente parlamentar são outros tipos.
3. Sem a lista de tipos, vale só o autor único do `object_id`. Com dois ou mais, o parlamentar fica sem matérias até a lista voltar.
4. As páginas de matérias de cada ano renovam juntas, uma vez por semana, como as listas de sessão das mesmas casas (ADR-0063). A lista não vem por data: a matéria nova entra no meio e desloca as seguintes. Quando as páginas em cache são de coletas com mais de 12 horas de diferença, a lista inteira renova já, também no ano fechado, como no piloto municipal (ADR-0067).
5. A normalização lê só as páginas cuja URL traz o autor atual. A página de outro autor, que ficou no cache, fica fora. A matéria repetida em duas páginas entra uma vez, como no piloto municipal (ADR-0067).
6. O 404 nas páginas, no autor e nos tipos de autor conta como falha, como no piloto municipal. A fonte fica parcial, sem página vazia, e a página volta na execução seguinte. A página que uma coleta anterior guardou vazia é refeita já.
7. O bloco de proposições cita as páginas da API que a normalização leu, como o piloto municipal. Cada matéria continua com o seu link.

## Consequências

- Entram as matérias que faltavam, e saem as das comissões. Os 40 parlamentares com autor trocado passam a ter as próprias matérias. No ensaio, a fonte tinha 126.784 matérias de autoria dos deputados das oito assembleias, contadas por deputado.
- A primeira coleta faz cerca de 900 pedidos a mais nas assembleias. No ensaio, com uma cópia local de semanas antes, cada assembleia levou de 32 s a 13 min, com o resto da coleta junto. No CI, com o cache do dia, essas casas levam de 0,2 a 3,9 min, e o orçamento é de 15 a 25 min.
- A primeira coleta junta as páginas novas à primeira página, que é de antes. A execução seguinte renova essas listas inteiras, uma vez só, com o custo da primeira coleta. No ensaio, a fonte tinha mudado em 2 das 1.044 listas das assembleias nesse intervalo: uma matéria a mais na ALEAL e uma a menos na ALERR.
- Depois, o ano aberto renova inteiro uma vez por semana: de 25 páginas na ALERR a 123 na ALPB, com os números de 2026. O ano fechado vem do cache.
- A primeira execução com este código coleta todas as fontes, e a semente local (ADR-0034) é renovada antes dela. Sem a lista de tipos no cache, a normalização tiraria as matérias de quem tem mais de um autor.

## Limitações

- O tipo "Parlamentar" foi conferido nas nove instâncias em 2026-12-04. O id é 2 na ALERR e na ALPB, e 1 nas demais. Se uma casa mudar o nome do tipo, o parlamentar com mais de um autor fica sem matérias.
- O limite é de 50 páginas, ou 5.000 matérias por deputado e ano. A maior lista tem 30 páginas, de um deputado da ALERO em 2026.
- A matéria nova do ano aberto espera o rodízio semanal, como antes.
- Depois de três falhas no mesmo tipo de arquivo, a coleta deixa o resto para a execução seguinte. Com a API instável, a lista pode levar mais de uma execução para ficar completa.

## Alternativas consideradas

- **Escolher o autor pelo nome**: descartada. O nome do autor é livre e pode trazer o título antes do nome, como "DEPUTADO".
- **Escolher o autor com mais matérias**: descartada. Pede uma consulta por candidato, e uma comissão pode ter mais matérias que o deputado.
- **Renovar cada página no seu dia de rodízio**: descartada. A página renovada sozinha perde a matéria que mudou de página e repete a que voltou (ADR-0067).
