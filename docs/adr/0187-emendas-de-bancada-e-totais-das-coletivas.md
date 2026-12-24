# ADR-0187: emendas de bancada por lugar e totais por bancada e comissão

- Estado: aceito
- Data: 2026-12-24

## Contexto

O site mostrava as emendas individuais (ADR-0159) e o apoio a emendas de comissão e de relator (ADR-0186). A emenda de bancada estadual não aparecia. Os arquivos de emendas já coletados a trazem, com quem recebeu.

Ela não tem um parlamentar como autor. A Lei Complementar 210/2024, artigos 2º e 3º, a reserva a ações estruturantes do estado e proíbe a individualização.

## Decisão

1. **A bancada entra pelo mesmo caminho da individual**: a mesma leitura, a mesma página de emenda e a mesma regra de lugar (ADR-0159).
2. **Não há vínculo com perfil.** O vínculo ignora o autor de bancada.
3. **No arquivo do lugar, vai numa lista à parte** (`bancada`). Emendas, autores, somas e a parte sem lugar continuam só das individuais.
4. **A tela do lugar ganha `/emendas/{lugar}/bancada`**, com a mesma tabela e os mesmos filtros.
5. **O nome da bancada** vem do código do autor, com o acento que a fonte não usa.
6. **Nova página `/emendas/coletivas`**: o que é cada um dos três tipos e quanto teve cada bancada e cada comissão, por orçamento.
7. **Empenhado, pago e restos a pagar pagos** ficam em colunas separadas. Um campo nunca é somado a outro.
8. **Ordem alfabética**, pelo nome do estado ou da comissão. Sem ordenar por valor.

## Consequências

- O arquivo de cada lugar cresce com as emendas de bancada.
- A recusa de arquivo incompleto passa a contar emendas individuais e de bancada juntas.
- Um lugar que só recebeu emenda de bancada entra na busca, com zero emendas individuais.

## Verificação

- Testes do ETL: soma por autor e orçamento, lista à parte no lugar e contagens individuais sem a bancada.
- Testes do site: ordem alfabética, soma por campo e as duas telas.

## Alternativas consideradas

- **Juntar à lista das individuais.** Misturaria quem tem autor com quem não tem, e mudaria contagens já publicadas.
- **Repartir o valor entre os parlamentares do estado.** A lei proíbe a individualização, e o site não estima.

## Limitações

- Até 2024, parte do dinheiro saiu em nome do Banco do Brasil, sem lugar.
- Em 2019 e 2020, parte das linhas de bancada vem sem código de autor e de emenda. Entra só no total.
- O arquivo não diz quem, na bancada, indicou o gasto. As atas da comissão mista não foram validadas como fonte.
- A comissão aparece nos totais e no apoio. O site não tem a lista de quem recebeu de cada emenda de comissão.
