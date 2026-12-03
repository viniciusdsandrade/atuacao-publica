# ADR-0104: Listagem suspeita e portal novo da CLDF

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ensaio de `publish` do ADR-0103 comparou os dados locais com o índice de produção.
A comparação mostrou um erro no site: os 24 deputados distritais em exercício saíam como "Fora de exercício", ou só como eleitos em 2026.

Conferido em 2026-12-03, da rede do mantenedor:

- A Câmara Legislativa refez o portal, entre 2026-11-21 e 2026-11-28. `https://www.cl.df.gov.br/deputados-2023-2026` redireciona para a lista da legislatura atual, com outra marcação.
- A coleta de 2026-11-28 baixou a página nova. O adaptador não achou nenhum cartão, e a lista de deputados saiu vazia.
- Em 17 assembleias, na CMSP e em Paulínia, o exercício sai da listagem da casa (ADR-0059): quem não está nela sai como "Fora de exercício". Com a lista vazia, saíram todos.
- A página respondeu 200. O cursor da fonte ficou com status `ok`, e o alerta de coleta não viu nada.
- A lista nova traz os mesmos 24 deputados. O endereço da página de 13 deles mudou ("chico-vigilante-2019-2022" passou a "chico-vigilante"), e o portal redireciona o antigo para o novo.
- A lista diz a legislatura ("9ª legislatura", "2023 - 2026"). A página de todos os deputados dá o período de exercício como 01/01/2023 a 31/12/2026. O adaptador usava 2027-01-31.
- O partido de Jorge Vianna é "Democrata". O adaptador trocava por União Brasil. No TSE, a candidatura dele em 2026 é pelo Democrata (35).
- O site publicava as redes da própria Câmara Legislativa como redes de cada distrital. O mesmo valia para as da ALEPE (49 perfis) e as da ALMT (24 perfis).

## Decisão

1. **Listagem suspeita**: a listagem com menos da metade das pessoas da última válida não tira ninguém do cargo. Vale a anterior, e ela não entra no histórico. A ausência não é dado negativo (política editorial).
2. A última válida é a das pessoas com a data mais recente em `ultimoVistoEm`.
3. Na coleta, a listagem suspeita deixa a fonte com status `parcial`, com o motivo no cursor.
4. A regra fica em `HistoricoDeputados` e vale para as 17 assembleias do ADR-0059, a CMSP e Paulínia.
5. **CLDF**: o adaptador lê a lista nova, em `https://www.cl.df.gov.br/deputados`.
6. O id do perfil não muda (ADR-0002). Uma tabela fixa liga os 13 endereços novos aos antigos, conferida nos redirecionamentos do portal.
7. Só entra a lista da 9ª legislatura. A de outra legislatura conta como vazia, e a fonte fica parcial até o adaptador cobrir a legislatura nova.
8. O fim da 9ª legislatura passa a 2026-12-31, como o portal publica. Quem está no cargo segue em exercício até a posse dos sucessores, em 2027-01-06 (ADR-0071 e ADR-0073).
9. "Democrata" sai como DEMOCRATA.
10. As redes da pessoa saem da lista de redes do perfil dela. Na ALEPE e na ALMT, as redes da própria casa ficam fora.
11. Na Câmara e no Senado, o exercício sai da lista atual da API. A lista com menos da metade das cadeiras (513 e 81) não substitui a cópia anterior, e a fonte fica `parcial`. É a proteção do dia da posse, em 2027-02-01: a API da Câmara responde 200, com a lista vazia, quando ainda não conhece a legislatura (ADR-0105).

## Consequências

- Os 24 distritais voltam a "Em exercício". O partido de Jorge Vianna passa a Democrata.
- O erro da mesma forma, em outra casa, não chega ao site e aparece no cursor da fonte.
- O fim em 2026-12-31 também protege a virada: o histórico do ADR-0059 usa essa data para deixar fora da 9ª legislatura quem aparecer depois dela. Com 2027-01-31, o estreante visto entre 2027-01-07 e 2027-01-31 ganharia um mandato de 2023 a 2027 que não exerceu.

## Limitações

- O limite é a metade. Uma listagem que perde menos da metade das pessoas por erro de leitura ainda tira do cargo quem faltou.
- Uma casa que perdesse de verdade mais da metade dos membros, sem substitutos, ficaria com a listagem anterior até a correção. Não há caso conhecido.
- As casas em SAPL, a ALESP e a ALMG não usam a listagem do ADR-0059. Nelas, o exercício vem do registro de cada mandato, e a regra não vale.
- A legislatura nova da CLDF segue pendente: depende da posse (ADR-0071).

## Alternativas consideradas

- **Aceitar a lista vazia e só alertar**: descartada. O site ficaria com o erro até alguém ler o alerta.
- **Parar a coleta da casa na listagem vazia**: descartada. As proposições e as despesas da casa não dependem da listagem.
- **Ligar o endereço novo ao perfil pelo nome**: descartada. O id do perfil passaria a depender do histórico no cache.
- **Trocar o id do perfil e guardar o antigo como alias**: descartada. O id publicado não muda sem necessidade.
