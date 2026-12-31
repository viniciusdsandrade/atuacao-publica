# ADR-0192: custo do mandato na Câmara e no Senado

- Estado: aceito
- Data: 2026-12-24

## Contexto

O perfil mostra a cota parlamentar. O mandato tem outros custos, que as casas publicam à parte: salário, equipe e moradia.

## Decisão

1. **Página própria**, `/politico/{id}/custo`, com um link no bloco de despesas. O pacote inicial do site está perto do limite.
2. **Sem total.** As casas publicam coisas diferentes. Uma soma pareceria completa sem ser, e convidaria à comparação.
3. **Câmara:** a página oficial de cada deputado, um ano por vez, desde 2023. Verba de gabinete por mês, pessoas no gabinete, auxílio-moradia e imóvel funcional. Não há arquivo de dados.
4. **Só a página pública.** As subpáginas de pessoal e remuneração são vedadas pelo `robots.txt` e não são lidas. Nenhum nome de servidor entra.
5. **O ano marcado na página é conferido.** Para ano sem mandato, a Câmara mostra outro ano sem avisar. A coleta pede só anos de exercício, e o leitor recusa o resto.
6. **Página diferente não vira zero.** Sem a linha do tempo, ou com pessoal e sem a tabela da verba, a leitura falha e vale a cópia anterior.
7. **Senado:** API de dados abertos da administração, por senador e ano, desde 2019. Pessoal, moradia e gastos fora da cota.
8. **Só quem está em exercício e só anos de exercício no Senado.** A API responde 404 para quem saiu e zeros para ano sem mandato.
9. **Subsídio no site, e não por pessoa.** É o mesmo para todos, pelos Decretos Legislativos 276/2014 e 172/2022.
10. **O texto da moradia é o da fonte**, sem interpretação.

## Verificação

- Testes do ETL: página válida, ano trocado, quem passou o ano fora, tabela que sumiu e resposta do Senado.
- Páginas reais de deputados em exercício, suplente e licenciado.
- Testes do site: soma dos meses, página por casa, ponta a ponta e WCAG.

## Alternativas consideradas

- **Um total por ano.** Misturaria o que as casas não publicam do mesmo jeito.
- **Subpáginas com a lista de servidores.** Vedadas pelo `robots.txt`, e trariam dado pessoal.
- **Bloco no próprio perfil.** Passaria do limite do pacote inicial.

## Limitações

- A leitura da Câmara depende do HTML da página, que pode mudar.
- O Senado não diz se o pessoal é o do fim do ano ou o total do ano.
- Quem deixou o Senado antes da primeira coleta fica sem dado.
- Passagens, diárias e correios aparecem só no Senado.
- Plano de saúde e aposentadoria ficam de fora: não há fonte por pessoa.
- Vale só para deputados federais e senadores.

## Atualização em 2026-12-31: o ano que começa

A primeira virada de ano deste bloco é a de 2027. Conferido nas duas fontes em 2026-12-31, para o ano de 2027.

Senado:

- A API responde 200, com o ano, sem pessoal, com os dois benefícios em "Não utilizou" e com todos os valores em zero. É a mesma resposta do ano sem mandato (item 8).
- A partir de 2027-01-01, a coleta pede 2027 para quem está em exercício. Essa resposta viraria uma linha de 2027 no custo dos 81 senadores, com "Não utilizou" na moradia.
- Em 2026, 74 dos 81 usam o auxílio-moradia ou o imóvel funcional. A linha diria o contrário, sem a fonte ter dado do ano.

Decisão:

11. **O ano sem dado no Senado não é publicado.** A resposta sem pessoal, sem benefício em uso e com todos os valores em zero fica de fora. A coleta segue pedindo o ano, e ele entra quando o Senado tiver dado.
12. O ano sem pessoal e com benefício em uso segue publicado: é o de quem se licenciou e continua no imóvel funcional. São 6 dos 522 anos publicados.

Verificação:

- Teste do ETL com a resposta de 2027. Com o código anterior, ele falha: o leitor devolvia o ano com "Não utilizou".
- Leitor novo sobre 603 respostas reais, pedidas em 2026-12-31: as 81 de 2027 e os 522 anos publicados. Nenhuma dá erro.
- As 81 de 2027 ficam de fora. Os 522 anos publicados seguem lidos, com os 6 sem pessoal.
- Desses 522, 473 saem iguais ao publicado. Os outros 49 são de 2026: a fonte mudou o pessoal ou os gastos depois da captura publicada.
- O valor que não é número conta como ausente, para a regra não derrubar a leitura do ano.

Câmara:

- A página responde HTTP 500, "Página indisponível", para `?ano=2027` e para `?ano=2028`. Para ano passado sem mandato, ela segue mostrando outro ano (item 5).
- Não validado: o que a página responde ao ano corrente nos primeiros dias de janeiro.
- Se a página mostrar outro ano, o leitor guarda o ano vazio, e a coleta pede de novo em até uma semana.
- Se o erro seguir, cada deputado em exercício é pedido uma vez por coleta, com até cinco tentativas. Pela leitura do código, o limite de três falhas do grupo não segura esses pedidos, porque eles saem juntos.
- Nesse caso, o grupo `custo` fica parcial, e a `camara` também. Ele é o último da coleta da Câmara, e o orçamento de tempo dela interrompe os pedidos que sobrarem. Não entra dado errado.
- Não feito: pedir o ano corrente por último, com os primeiros pedidos um por vez. Fica para depois de ver a resposta de janeiro.
