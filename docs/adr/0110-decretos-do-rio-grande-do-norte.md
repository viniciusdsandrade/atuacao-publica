# ADR-0110: Decretos do Governo do Rio Grande do Norte

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

Dezesseis governos seguiam sem nenhum bloco do Executivo no site.
A sondagem de 2026-11-28 apontou portais que respondem no Rio Grande do Norte, no Pará e no Tocantins.

Conferido em 2026-12-03, de uma rede no Brasil:

- Rio Grande do Norte: o acervo do Gabinete Civil (`http://adcon.rn.gov.br/ACERVO/gac/`) tem uma pasta por ano de "Decretos Normativos". Cada página da pasta traz 50 documentos, com a data de publicação, o título, a ementa e o arquivo.
- As pastas de 2022 a 2026 somam 4.850 documentos: 1.159, 954, 973, 970 e 794.
- O acervo só responde por HTTP. A porta 443 não aceita conexão.
- O título traz o número e a data do ato e é digitado à mão. Em cerca de 2% dos documentos, a data tem erro ("08.04.022", "10.11.3023") ou falta.
- Entre a data do título e a da publicação, há de zero a três dias. Onze títulos ficam de 29 a 185 dias antes, e os vizinhos na numeração mostram que o erro é do título, em geral no mês.
- A lista não diz quem assinou. Nos arquivos de oito decretos, de 2022-03-31 a 2026-11-12, quem assina é a governadora do período.
- A retificação entra como outro documento, com o número do decreto que corrige. Alguns decretos foram enviados mais de uma vez, um deles com a ementa "teste".
- Pará: o SISLEIS (`www.sistemas.pa.gov.br/sisleis`) mistura leis estaduais, leis municipais e decretos, e termina no Decreto nº 2.323, de 2022-05-02. Os identificadores seguintes respondem 404, "Esta lei ainda não foi publicada".
- Tocantins: a busca da Assembleia (`www.al.to.leg.br/legislacaoEstadual`) só tem leis.

## Decisão

1. Um adaptador `executivorn`, com a fonte T0 `rn-gabinete-civil`: os decretos normativos das pastas do acervo, desde 2022.
2. O número da pasta de cada ano vem do catálogo do acervo, todo dia. O ano aberto renova todas as páginas. O ano fechado vem do cache.
3. O identificador é o do documento no acervo (`rn-gac-299088`). O link leva ao arquivo.
4. A data publicada é a do título. A data incompleta, inexistente, posterior à publicação ou mais de 15 dias antes dela dá lugar à data da publicação.
5. Título que não é de decreto fica de fora.
6. A retificação só entra quando o decreto que ela corrige não está na pasta.
7. De um decreto enviado mais de uma vez, com o mesmo número e a mesma data, fica o documento de ementa mais longa.
8. A ementa passa pela remoção de CPF, telefone e e-mail.
9. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).
10. A fonte vem da semente da coleta local (ADR-0034). No CI, o passo só roda sem a semente.
11. Pará e Tocantins ficam sem adaptador.

## Consequências

- 4.744 decretos de 2022 a 2026. Três saem sem ementa, como na fonte.
- A coleta completa são 101 consultas.
- Da faixa de 31.263 a 36.028, faltam 23 números no acervo.

## Limitações

- O acervo responde sem cifra. Quem estiver no caminho da rede pode ler ou trocar a resposta. O conteúdo é público, e não há alternativa cifrada.
- Em 2026-12-03, o acervo não aceitou conexão das sondas do Globalping na Microsoft e na AWS, nos EUA, e na Hetzner, na Alemanha. Quem abre o link do decreto fora do país pode não conseguir.
- A data da publicação, usada no lugar da data com erro, fica em geral um dia depois da data do ato.
- Um decreto sai com o número da fonte, com erro de digitação: "Decreto nº 3.530", de 2024-04-18. O ETL não corrige o número.
- A lista não informa quem assinou cada ato. O decreto assinado por governador em exercício vai para o titular do período.
- O acervo traz os decretos normativos. Decretos de pessoal não estão nele.
- Pará e Tocantins seguem sem fonte de decretos. Não avaliados: os diários oficiais, que publicam os decretos em edição, `semas.pa.gov.br/legislacao` e `bancodeleis.alepa.pa.gov.br`.

## Alternativas consideradas

- **Usar sempre a data da publicação**: descartada. Em 98% dos documentos, a data do ato está certa no título.
- **Ler o número e a data no PDF**: descartada. São 4.850 arquivos, e o ETL não tem leitor de PDF geral.
- **Publicar os decretos do Pará até maio de 2022**: descartada. O bloco cobriria quatro meses de um período de cinco anos.
