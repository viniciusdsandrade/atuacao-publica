# ADR-0186: Apoio a emendas de comissão e de relator

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0030 e ADR-0159

## Contexto

O site mostra as emendas individuais, que têm um parlamentar como autor. As de comissão e de relator ficavam fora, e somam dezenas de bilhões de reais desde 2019.

O Portal da Transparência publica, desde 2025, quem apoiou cada empenho dessas emendas. Os dados são enviados pelo Congresso Nacional, pelo plano de trabalho homologado pelo STF na ADPF 854.

O arquivo tem duas coisas diferentes com o mesmo nome de apoio:

- nos orçamentos de 2020 a 2023, o parlamentar informa ao Congresso que a emenda conta com o seu apoio "para a continuidade da execução". Foi informado em 2025 e 2026, também por quem não tinha mandato no ano do orçamento;
- de 2024 em diante, é quem solicitou.

Nos 122 mil registros, o apoio foi informado em 2025 ou 2026. Em 4.842 ligações de pessoa e empenho até 2023, a pessoa não tinha mandato federal no ano do orçamento.

## Decisão

1. **A pessoa e o lugar têm página própria**: `/politico/{id}/emendas-apoiadas` e `/emendas/{lugar}/comissao-e-relator`.
2. **Apoiar não é ser autor.** Os empenhos não entram nas emendas individuais, em contagem nem em soma.
3. **O valor do empenho não é dividido.** A página da pessoa separa o pago só com o apoio dela do pago com outros apoiadores, que é o valor inteiro.
4. **Orçamentos até 2023 ficam à parte**, na conta, na linha e no perfil, com o aviso do que o apoio quer dizer. As duas contas não se somam.
5. **Apoio retirado continua na lista**, com o aviso, e fica fora das contas.
6. **Emenda de relator leva o aviso da ADPF 854**, com o que o STF declarou e o link da publicação no Senado.
7. **Empenhado, cancelado e pago saem como na fonte.** O cancelado não é descontado: em 988 empenhos, ele é maior que o empenhado.
8. **O lugar e a minimização seguem o ADR-0159.** Pessoa física e empresário individual não têm nome.
9. **Vínculo**: pelo código do autor nas emendas individuais e, sem ele, pelo nome, com mandato federal.
10. **As listas vão do orçamento mais novo para o mais antigo** e, no ano, em ordem alfabética de quem recebe. As páginas de apoio não somam por comissão nem ordenam por valor. O total de cada comissão está na página dos três tipos (ADR-0187).
11. **O arquivo é recusado** quando vem sem o CSV, com coluna trocada, com emenda de outro orçamento ou com menos de 99% dos empenhos da cópia anterior. Vale a cópia.

## Consequências

- São 58.554 empenhos de 2020 a 2026. Têm perfil 637 de 645 apoiadores.
- São 629 arquivos de pessoa, com 6 MB. O maior tem 114 KB e 2.992 empenhos.
- Têm lugar 48.215 empenhos, com R$ 28,8 bilhões pagos, de R$ 31,6 bilhões.
- O perfil ganha a contagem e o link, também o de quem não tem emenda individual.
- O estilo da comparação lado a lado passa a carregar com a página, para o pacote inicial seguir abaixo de 520 kB.

## Verificação

- **Conta à parte.** Um programa separado leu os CSVs da fonte, sem o código do projeto, e comparou com o publicado no ensaio. Sem diferença nos valores, no ano, no tipo, no número de apoiadores, na contagem de cada perfil e no valor de cada lugar. Os 128 empenhos que não estão em perfil nenhum têm só apoiadores sem perfil.
- **Vínculo.** Conferidos os 32 códigos em que o nome do apoiador difere do nome do perfil.
- **Testes.** `CguTest`, `EmendasTest`, `VinculoTest` e `SchemasTest` no ETL. No site, testes unitários e de ponta a ponta, com a acessibilidade das páginas novas.

## Alternativas consideradas

- Juntar os apoios às emendas individuais do perfil: descartado. Diria que a pessoa é autora.
- Uma soma só, com todos os anos: descartado. Somaria o que a pessoa solicitou com o que ela disse, anos depois, apoiar.
- Deixar de fora os orçamentos até 2023: descartado. É dado oficial, e o aviso diz o que ele é.
- Dividir o valor pelo número de apoiadores: descartado. A fonte não diz a parte de cada um.
- Ligar à página de cada empenho no Portal: descartado. A página responde com verificação humana, e o endereço não foi validado.

## Limitações

- O apoio informado cobre parte das emendas. Nas de relator, cerca de 18% do valor em 2020, 24% em 2021 e 12% em 2022.
- Emenda de bancada estadual não está no arquivo.
- O site não conhece as indicações registradas só em ata de comissão ou de bancada.
- A fonte troca o acento de alguns nomes por "?".
- O dicionário de dados do arquivo responde com verificação humana. O sentido das colunas se apoia nos próprios dados.
