# ADR-0094: Portal de dados abertos da ALESP

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O repositório de dados abertos da ALESP (`https://www.al.sp.gov.br/repositorioDados/`) responde HTTP 503 desde 2026-11-17, ao runner e à rede do mantenedor.
Dele vinham as despesas de gabinete, os votos em comissão, as proposituras e os autores (ADR-0013) e as normas do Estado, usadas nos atos do Governador (ADR-0014).
A última captura boa é de 2026-11-12. Desde então, os blocos de São Paulo saem no site com a cópia anterior, marcados como desatualizados.

Conferido em 2026-11-28, da rede do mantenedor:

- O repositório anterior responde 503 em todos os arquivos.
- A página inicial da ALESP aponta para um portal novo, `https://dadosabertos.al.sp.gov.br/` (CKAN 2.11.3), com 29 conjuntos em quatro grupos.
- Os arquivos ficam em `https://www3.al.sp.gov.br/repositorio/dados-abertos/output/xml/` e em `.../output/json/`. São gerados todo dia.
- O portal avisa que, desde 2026-10-16, os arquivos são gerados pela API de dados abertos, com outros nomes de elemento.
- Cada conjunto tem documentação técnica, com os campos novos e os que saíram.
- Os identificadores de reunião, de processo e de norma são os mesmos do repositório anterior.
- Os arquivos novos são XML sem compressão: 207 MB de despesas, 144 MB de proposituras, 75 MB de autores, 49 MB de votações, 2 MB de reuniões e 113 MB de normas.
- A API do processo legislativo (`legis-api-portal-prd.al.sp.gov.br`), que o adaptador já usa, lista as reuniões de comissão de cada ano em `/colegiado/reunioes?ano={ano}`, com a data e a hora locais (`dtReuniao`).

O que mudou nos dados:

- Cada arquivo traz a matrícula do deputado. Antes, o voto trazia um identificador interno, e o autor, outro.
- O voto em comissão perdeu o código do tipo de voto (`TipoVoto`). Ficou só o texto.
- A data da reunião passou de dia com fuso (`2024-02-28T00:00:00-03:00`) a instante em UTC (`2026-11-24T17:00:00.000+00:00`).
- A despesa ganhou um identificador (`id`) e o CPF do fornecedor pessoa física num campo próprio (`cpf`).
- A data de publicação da propositura passou a `dd/mm/aaaa`.
- O arquivo de autores ganhou `tipoAutor` e `tipoAutoria`, que a documentação não explica.

## Decisão

1. Os adaptadores `alesp` e `executivosp` leem os arquivos XML do portal novo. O endereço anterior deixa de ser pedido.
2. A leitura é em fluxo (`etl.Xml`). Cada registro vira um mapa do nome do campo para o texto.
3. O cache guarda o recorte usado de cada arquivo, compactado:
   - despesas: de 2022 em diante, sem o campo `cpf` e sem o CPF dentro do nome do fornecedor;
   - proposituras: de 2022 em diante, inteiras; das anteriores, só a natureza, o número e o ano;
   - autores: só a autoria de deputado, que tem matrícula, sem o nome;
   - votações: tudo;
   - normas: só decretos, leis e leis complementares do Executivo, de 2022 em diante.
4. O recorte que não acha nenhum registro falha, e a cópia anterior fica. É o que acontece se a fonte trocar de novo o nome dos elementos.
5. Os quatro arquivos da ALESP e as reuniões se cruzam pelos identificadores. Eles renovam no mesmo dia da semana.
6. O voto padronizado sai do começo do texto oficial: "Favorável", "Contrário" ou "Em separado" ("Com o Voto em Separado"). O texto que começa de outro jeito sai como a fonte escreveu.
7. A data do voto é o dia da reunião na API do processo legislativo, que dá a data e a hora locais. O arquivo de reuniões do portal novo não é usado: ele dá o instante em UTC, sem o fuso, e o projeto não fixa fuso no código.
8. Só entra como autor o registro com `tipoAutoria` "A". O conjunto se descreve como "autores e apoiadores". Desde 2022, o "S" aparece em 20 proposituras, 18 delas requerimentos com vários autores.
9. O lançamento de despesa é único pelo `id`. A chave anterior (mês, categoria, valor e fornecedor) fundia lançamentos iguais.
10. Cada norma entra uma vez nos atos do Governador.
11. O voto em comissão cita a propositura votada ("PL 780/2025"), pelo arquivo de proposituras. Antes, citava o número interno ("Documento 1000621615").
12. A natureza 7 sai como "Requerimento", e a 5, como "Proposta de Emenda à Constituição", os nomes da tabela da fonte. O projeto chamava a 7 de "Requerimento de Congratulações", mas ela também reúne votos de pesar e comissões de representação.
13. Enquanto o cache não tiver o arquivo novo de um bloco, a normalização lê a cópia do repositório anterior, no formato antigo. O bloco não some se o endereço novo falhar na primeira coleta do CI. Essa leitura saiu do código depois da primeira coleta no CI (ver a atualização abaixo).

## Consequências

Coleta real em 2026-11-28, da rede do mantenedor: `fetch alesp` com 164 arquivos em 2 min 39 s, e `fetch executivosp` com 7 arquivos em 35 s, sem falha.
Dos 588 MB baixados, o cache guarda 12 MB.

Comparação com o que o site publicava (capturas de 2026-11-08 a 2026-11-12), deputado por deputado:

- Despesas: 103.763 lançamentos, R$ 157.607.229,52, em 141 deputados. Em 138, a contagem e o valor são iguais aos do site. Os outros 3 ganham 6 lançamentos, R$ 1.187,10, que a chave anterior fundia.
- Votos em comissão: 57.097, em 129 deputados. O site tinha 57.785, em 130.
  - 55.383 são os mesmos, com o mesmo texto e a mesma data.
  - 1.714 são novos, 1.574 deles de novembro de 2026.
  - 2.402 saem: são de 330 processos, e 314 deles não são proposituras. O arquivo novo só traz voto sobre propositura.
  - 4.802 votos "Favorável ao projeto", "Favorável à moção" e parecidos saíam como "Em separado": o código `P` do arquivo anterior era lido assim. Agora saem como "Favorável".
  - "Com o Voto em Separado", que saía com o texto inteiro, passa a "Em separado": 223 votos.
  - Os 57.097 votos saem com a propositura identificada: 48.119 de projeto de lei, 6.124 de moção, 1.907 de projeto de lei complementar, 544 de projeto de resolução, 235 de projeto de decreto legislativo e 168 de proposta de emenda à Constituição. 11.935 votos são sobre propositura anterior a 2022.
- Proposições: 112.004 autorias, em 147 deputados. O site tinha 106.610, em 146.
  - 5.563 são novas, a maior parte de agosto a novembro de 2026.
  - 169 saem: 113 de Requerimento a Comissão, que o arquivo novo não traz, e 56 de apoiador.
- Atos do Governador: 5.647 normas (4.578 decretos, 996 leis e 73 leis complementares), até o Decreto nº 70.999, de 2026-11-24.
  - O site tinha 6.805 registros de 5.605 normas: o arquivo anterior repetia normas.
  - 43 normas são novas. Uma sai: a "Lei nº 9999", de 2025-02-06, que não está no arquivo novo.

Ensaio de `publish` com o cache local: 3.004 perfis, sem rejeição vinda dos dados da ALESP. Os 153 perfis da ALESP saem sem bloco desatualizado. João Doria sai com 1.140 atos, e Tarcísio de Freitas, com 4.507.

A fonte `sp-legislacao`, citada nos atos publicados, não estava no catálogo de fontes. Entra agora.

## Limitações

- `www3.al.sp.gov.br` responde ao runner do GitHub: conferido na execução de 2026-11-28 (ver a atualização abaixo). Antes dela, o host e a API do processo legislativo responderam 200 a sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha.
- A data do voto depende de a API listar a reunião. As 375 reuniões com voto desde 2022 estão nela.
- Pelo arquivo de reuniões do portal novo, 9 reuniões que começaram às 21h ou depois, com 93 votos, sairiam com a data do dia seguinte.
- O significado de `tipoAutor` e de `tipoAutoria` não está na documentação da fonte. A leitura de "S" como apoiador vem da descrição do conjunto e dos dados.
- O voto "Favorável ao projeto e contrário ao substitutivo" sai como "Favorável": vale o começo do texto. O texto inteiro segue publicado.
- Os votos sobre processo que não é propositura e os Requerimentos a Comissão deixam de ser publicados, porque saíram dos arquivos.
- A proposição continua com a situação "Apresentada". O portal novo tem um arquivo de tramitação, ainda não usado.
- Os arquivos da ALESP renovam uma vez por semana, como antes.
- Os arquivos do repositório anterior seguem no cache do CI, sem uso. Apagá-los fica para o mantenedor.
- A licença está só no rodapé do portal ("Creative Commons Attribution"), sem versão. Os conjuntos não trazem o campo de licença preenchido.

## Alternativas consideradas

- **Datar o voto pelo arquivo de reuniões do portal novo**: descartada. O instante vem em UTC, e a fonte não declara o fuso.
- **Ler os arquivos JSON**: descartada. Trazem os mesmos campos, e o XML em fluxo já era o caminho dos arquivos grandes.
- **Guardar os arquivos inteiros no cache**: descartada. São 590 MB por semana, com o CPF de fornecedor pessoa física.
- **Trocar só o endereço, no mesmo caminho do cache**: descartada. Se a primeira coleta falhasse no CI, a cópia antiga seria lida com os nomes de campo novos, e os blocos sairiam vazios.
- **Esperar o repositório anterior voltar**: descartada. O portal da ALESP já aponta para o endereço novo.

## Atualização em 2026-11-28

A situação da proposição passou a vir da tramitação, e a presença em reunião de comissão entrou no bloco de eventos (ADR-0100).

## Atualização em 2026-11-28: primeira coleta no CI

A execução 46176766065 do `dados`, em 2026-11-28, coletou o endereço novo no runner do GitHub, sem falha:

- `fetch alesp`: 29 arquivos baixados e 135 do cache, em 6 min.
- `fetch executivosp`: 2 arquivos baixados e 5 do cache, em 1 min.
- Normalização: 153 deputados da ALESP e 5.647 atos do Governador.
- No site publicado, `_meta/alesp.json` e `_meta/executivosp.json` saem com status `ok`.

Com isso, a leitura do formato antigo saiu do código: as despesas, os votos em comissão e as proposições da ALESP, e o ZIP de normas do Governo de São Paulo.
Sem o arquivo novo no cache, o bloco fica vazio.
O recorte que não acha registro falha e deixa a cópia anterior, e o bloco não some se o portal mudar de novo os nomes dos elementos.
