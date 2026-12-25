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
