# ADR-0159: Emendas por lugar e quem recebeu cada uma

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0030 e ADR-0153

## Contexto

O perfil mostra as emendas individuais de cada deputado federal e senador, com os valores. Não mostra quem recebeu o dinheiro.
A localidade que a fonte dá na emenda ajuda pouco: em 18.686 das 47.753 emendas dos perfis (39%), ela é "MÚLTIPLO".

A pergunta mais comum é a contrária: que parlamentares destinaram emenda ao meu município, e para onde foi o dinheiro.

O ZIP de emendas da CGU, que o site já baixa, traz também `EmendasParlamentares_PorFavorecido.csv`: cada pagamento, por mês, com o CNPJ de quem recebeu, a natureza jurídica e o município.
O ADR-0030 deixou esse arquivo de fora porque ele traz nome de pessoa física.

## Decisão

1. **Cada município e cada governo de estado tem uma página**, com quem propôs cada emenda, quem recebeu e quanto. Fica em `/emendas`.
2. **O lugar vem da natureza jurídica de quem recebeu**, e não da localidade da emenda:
   - prefeitura, fundo e órgão municipal: o município;
   - governo, fundo e órgão estadual: o governo do estado;
   - entidade sem fins lucrativos e consórcio público: o município da sede, com a marca de entidade.
3. **Empresa, cooperativa, órgão federal e organização internacional não têm lugar.** A sede de quem vendeu não é onde o dinheiro foi aplicado. Aparecem só na página da emenda.
4. **Cada emenda tem uma página**, com os valores, a finalidade no orçamento e todos os que receberam. O detalhe do ano, no perfil, leva a ela.
5. **Cada parlamentar tem a lista dos lugares** que receberam as suas emendas. Ela diz também quanto fica fora e por quê.
6. **Pessoa física, empresário individual e produtor rural entram só na contagem e na soma da emenda, sem nome.** O CNPJ dos dois últimos leva ao nome da pessoa.
7. **Quem a fonte não identifica por CNPJ entra só na soma.** Em 21 casos, o código tem 11 algarismos e pode ser um CPF sem máscara.
8. **O site avisa que a soma dos orçamentos até 2024 é parcial.** Nesses anos, a maior parte do dinheiro da saúde saiu em nome do Banco do Brasil, e a fonte não diz para onde foi. A página da busca mostra o tamanho dessa parte, orçamento por orçamento.
9. **As listas vão em ordem alfabética.** O site não ordena lugar nem parlamentar por valor.
10. **O município tem o nome da lista do IBGE quando a fonte usa outro.** São 27, como "EMBU" para Embu das Artes. A página diz o nome que está na fonte, e a busca acha pelos dois.
11. **Nada novo é coletado, mas o ZIP passa a ser conferido.** É recusado o que vier sem um dos dois arquivos, com coluna trocada ou com menos de 99% das emendas ou dos recebedores da cópia anterior. Vale a cópia, como na cota da Câmara (ADR-0157).

## Consequências

- São 5.597 lugares: 5.570 municípios e 27 governos de estado.
- Com lugar: R$ 73,7 bilhões, em 134.095 linhas de emenda e CNPJ.
- A cobertura muda com o orçamento. Em 2025, têm lugar R$ 21,7 bilhões de R$ 22,7 bilhões pagos. Em 2023, R$ 9,2 bilhões de R$ 20,1 bilhões.
- São 6.803 arquivos novos, com 16 MB. O índice da busca tem 90 KB. O maior arquivo tem 73 KB.
- A etapa acrescenta cerca de 10 s à publicação.

## Verificação

- **Conta à parte.** Um programa separado refez as somas a partir do CSV da fonte, sem usar o código do projeto. Sem diferença nas 134.095 linhas, nas 51.582 emendas, nos seis valores de cada uma, nas contagens e nos nomes de quem propôs.
- **Dois arquivos da mesma fonte.** O que os recebedores somam é igual ao pago mais os restos a pagar pagos, até o centavo, em 48.384 das 51.582 emendas. No total, são R$ 117,9 bilhões contra R$ 118,8 bilhões. Quando os dois não fecham, a página da emenda diz.
- **Nomes de município.** Dos 5.570, 5.534 têm a grafia do IBGE. Os outros 36 diferem só em acento, hífen ou maiúscula.
- **Testes.** `CguTest`, `EmendasTest` e `SchemasTest` no ETL. No site, cinco testes unitários e seis de ponta a ponta, com a acessibilidade das páginas novas.
- **Não validado.** A página do Portal da Transparência com o dicionário dos dados responde com verificação humana, que o projeto não contorna. A leitura de "Valor Recebido" se apoia na conta acima.

## Alternativas consideradas

- Usar a localidade da emenda: descartado. Quatro em cada dez dizem "MÚLTIPLO", e muitas dizem só o estado.
- Pôr a empresa no município da sede: descartado. Uma empresa de São Paulo que vende para uma universidade do Norte faria o dinheiro parecer gasto em São Paulo.
- Repartir pelos municípios o que saiu em nome do Banco do Brasil: descartado. Seria estimativa. O Fundo Nacional de Saúde publica os repasses, mas a ligação com cada emenda não foi validada.
- Mostrar os municípios que mais receberam: descartado. É uma lista de classificação, e a política editorial não as publica.
- Dividir pela população: descartado pelo mesmo motivo.

## Limitações

- Só entram emendas individuais, dos orçamentos de 2019 em diante. As de bancada, de comissão e de relator não têm um parlamentar como autor.
- A entidade com sede num município pode atuar em outro. Em Brasília e nas capitais, é comum.
- Uma emenda está só no arquivo de quem recebeu, sem os dados do orçamento, e fica fora. São R$ 136 mil, pagos a uma empresa.
- A fonte diz quem recebeu, e não o que foi feito com o dinheiro.
