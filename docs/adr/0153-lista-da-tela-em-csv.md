# ADR-0153: Lista da tela em CSV

- **Status**: Aceita
- **Data**: 2026-12-22

## Contexto

O site publica JSON para programas e CSV só da lista de políticos e dos eleitos.
Quem filtra as despesas de um deputado por fornecedor, ou as votações por assunto, não consegue levar o resultado para uma planilha.
A saída era copiar a tabela à mão, 100 linhas por vez.

Alguns dados quebram numa planilha comum:

- O CNPJ é publicado só com algarismos, e o zero da frente some. Quase metade dos lançamentos com CNPJ começa com zero.
- Cerca de 6 mil textos começam com sinal de fórmula, como `+BRASIL CONSULTORIA` e `==---000--`.
- A data com hora vem com `T` no meio, e a planilha a lê como texto.

## Decisão

1. **"Baixar em CSV" aparece em quatro lugares**: lista de votações, voto de cada pessoa numa votação, registros de um bloco do perfil e votos nas mesmas votações.
2. **O arquivo traz o que está filtrado na tela, inteiro**, e não só as linhas já abertas.
3. **É montado no navegador, no clique.** Nenhum arquivo novo no servidor, nenhum pedido a mais e nenhuma dependência.
4. **Formato para planilha em português**: ponto e vírgula entre as colunas, vírgula decimal e UTF-8 com marca de ordem de bytes. Os CSV da página de dados abertos não mudam.
5. **Cada linha se sustenta sozinha.** Nos registros do perfil, ela traz a pessoa, todos os campos publicados, a fonte, o endereço na fonte e a data de captura. Nas listas de votações, traz o endereço da página da votação, que tem os três.
6. **Os valores não mudam, com três exceções de forma**: o CNPJ sai com a pontuação, a data com hora perde o `T`, e o texto que começa com sinal de fórmula ganha um apóstrofo na frente.
7. **O nome do arquivo diz o recorte**: `despesas-cam-204379-2025-passagem.csv`.

## Consequências

- Campo novo no JSON do perfil entra na planilha sem mudança no código. Sem título conhecido, a coluna leva o nome do campo.
- Na lista de votações, cada tipo de voto é uma coluna. Dá para ordenar e somar.

## Alternativas

- **Arquivo do Excel (`.xlsx`).** Guardaria o tipo de cada célula. Pediria uma dependência, ou um compactador escrito à mão que não se consegue testar no Excel.
- **Vírgula entre as colunas, como nos dados abertos.** No Excel em português, o arquivo abriria numa coluna só.
- **Publicar um CSV por perfil e por bloco.** Repetiria todos os dados do site e não acompanharia o filtro.

## Verificação

Em 2026-12-22, 16 planilhas foram baixadas pelo navegador com dados reais e comparadas com os JSON publicados, em outra linguagem.
Foram 760.675 células, sem diferença: os oito blocos com arquivo anual, três listas de votações, os votos de uma votação e os votos em comum de duas pessoas.

O download foi testado no Chromium, no Firefox, no Safari e no iPhone emulados.
O arquivo não foi aberto no Excel.

## Limitações

- A planilha converte sozinha o texto que parece número ou data. Um documento `00123` vira 123, e `12/2025` vira data. Quem precisa do valor exato importa a coluna como texto.
- O apóstrofo aparece na célula.
