# ADR-0125: Decretos do Governo de Rondônia

- **Status**: Aceita
- **Data**: 2026-12-10

## Contexto

Treze governos seguiam sem nenhum bloco do Executivo no site: AL, AM, AP, CE, MA, MT, PA, PB, PI, RJ, RO, RR e TO.
A sondagem de 2026-11-28 deu o portal de legislação de Rondônia como bloqueado: a resposta foi "Request Rejected".

Conferido em 2026-12-10, de uma rede no Brasil:

- O pedido de 2026-11-28 foi ao endereço da pasta, `https://ditel.casacivil.ro.gov.br/COTEL/Livros/`. Esse endereço segue respondendo "Request Rejected", a qualquer cliente.
- As páginas do sistema respondem 200. É o Consulegis, o sistema de consulta à legislação da Diretoria Técnica Legislativa da Casa Civil.
- A resposta das páginas não depende de quem pede. Receberam 200 um cliente genérico, o cliente da sondagem e um pedido com os cabeçalhos do ETL e outro nome.
- A página "Decreto Numerado" dá acesso por ano, de 1981 a 2026. A lista de um ano é `listdecnum.aspx?ano={ano}`, por GET e sem sessão.
- A lista vem numa página só, de 1,8 MB a 2,3 MB, em menos de 1 s. A página diz quantos resultados achou.
- Cada decreto traz o título ("Decreto n. 32330, de 26-11-2026"), o arquivo, a ementa e o código do documento.
- A página de cada decreto é `detalhes.aspx?coddoc={código}`. O nome do arquivo varia: cerca de 6% dos 5.516 não seguem o padrão `D{número}.pdf`.
- São 5.516 registros de 2022 a 2026: 980, 981, 1.160, 1.246 e 1.149 por ano da lista. O mais recente é de 2026-11-26.
- A série é uma só. De 2022 a 2026, vai do nº 26.804 ao nº 32.330, e faltam 30 números.
- Onze números estão cadastrados duas vezes, com a mesma data e a mesma ementa.
- Três registros de 2025 não têm "Decreto n." no título, e o arquivo deles é de teste.
- A data do título é digitada à mão. Em 17 decretos da série, ela fica a mais de dez dias da data dos vizinhos na numeração, quase sempre com o mês trocado.
- 40% da série são decretos de pessoal: cedência, reversão e promoção de militar, nomeação de candidato aprovado em concurso e de membro de colegiado, exoneração e demissão de servidor.
- A ementa do decreto de pessoal não traz o nome da pessoa: "Cede Praça da Polícia Militar do Estado de Rondônia e dá outras providências". O arquivo traz.
- A lista não diz quem assinou. Nos arquivos de dois decretos, de 2022-01-06 e de 2026-11-24, quem assina é o governador.
- O portal avisa: "estamos trabalhando para completar nossa base de dados de decretos numerados".
- O servidor não tem `robots.txt`: o pedido responde 404.
- Fora do país, a resposta é instável. Das sondas do Globalping, a da AWS, nos EUA, recebeu 200. Das cinco na Microsoft, nos EUA, duas receberam 200, e três tiveram a conexão encerrada. A da Hetzner, na Alemanha, não resolveu o nome.

Na mesma data, os SAPL das assembleias não serviram de fonte de decretos:

- Os de AL, PI e PB têm um tipo de norma para decreto. São 1 norma em AL, 144 no PI, a mais recente de 2017, e 5 na PB.
- Os de AM, RO, RR e TO não têm o tipo.

## Decisão

1. Um adaptador `executivoro`, com a fonte T0 `ro-consulegis`: os decretos numerados, desde 2022.
2. Uma consulta por ano. O ano aberto renova todo dia. O ano fechado vem do cache.
3. O cache guarda só a tabela da lista, compactada. A página sem a tabela, ou com menos decretos que o total que ela anuncia, falha e deixa a cópia anterior.
4. A lista vazia só entra no cache quando não há cópia com decretos: é a do ano que começa.
5. Os decretos de pessoal ficam de fora, pela ementa:
   - a que começa por promover, nomear, reconduzir, exonerar, demitir, absolver, agregar, dispensar ou negar recurso;
   - a que começa por um verbo que também serve a coisas ("cede", "reverte", "transfere", "prorroga", "inclui") e traz logo depois o militar, o servidor, o candidato ou o membro de colegiado;
   - a que prorroga cedência, disponibilização ou convocação, a que homologa avaliação de desempenho, a que declara vacância e a que anula nomeação.
6. O título fora do formato "Decreto n. {número}, de {dia}-{mês}-{ano}" fica de fora.
7. O decreto cadastrado duas vezes, com o mesmo número e a mesma data, entra uma vez, com o menor código. A ordem dos dois na lista da fonte varia.
8. O identificador é o código do documento no Consulegis (`ro-consulegis-45845`). O link leva à página do decreto.
9. A data publicada é a do título. A ementa passa pela remoção de CPF, telefone e e-mail.
10. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).
11. A fonte entra na semente da coleta local (ADR-0034). No CI, o passo só roda sem a semente.
12. Não há `robots.txt` a seguir (ADR-0113, item 7).
13. O adaptador pede só a lista de cada ano, que o portal oferece na navegação. O endereço da pasta, que o servidor recusa, não é pedido na coleta.

## Consequências

- 3.302 decretos de 2022 a 2026: 593, 543, 689, 781 e 696 por ano. Todos têm ementa.
- Ficam de fora 2.200 decretos de pessoal, os 11 registros repetidos e os três sem número.
- A coleta completa são cinco consultas, e uma por dia depois dela.
- O cache ocupa cerca de 0,4 MB.

## Limitações

- A regra dos decretos de pessoal é por texto. Pode tirar um decreto geral e pode deixar entrar um decreto de pessoal com outra redação.
- De 2022 a 2026, entram ao menos 16 decretos de pessoal que a regra não reconhece. A ementa deles não traz nome.
- Deles, 14 só tornam sem efeito, anulam, suspendem ou revogam um decreto de pessoal da lista: a ementa diz o número do outro decreto, e não o que ele fazia.
- Os outros dois alteram o nome de candidata nomeada e dispõem sobre a nomeação de um conselho.
- A nomeação fica de fora também quando é de cargo de direção, como a do Defensor Público-Geral, e a de membros de conselho.
- O decreto que cria um colegiado e nomeia os membros entra: a ementa começa por "Institui".
- O decreto de homenagem e o de luto oficial entram, como nos outros estados. Um deles traz o nome do homenageado.
- A data é a do título, e a lista não tem a data de publicação para conferir. Dos 17 decretos com a data longe da dos vizinhos, 11 entram, com a data da fonte.
- Dois decretos gerais aparecem duas vezes, com números diferentes: 23.375 e 27.375, de 2022-06-29, e 30.814 e 31.814, de 2026-07-16. O ETL não corrige o número.
- O Decreto nº 25.780 aparece em 2022, com a data de 2022-08-29. O portal do governo guarda um arquivo com esse número numa pasta de janeiro de 2021. Não validado: a data real.
- A lista não informa quem assinou cada ato. O decreto assinado por governador em exercício vai para o titular do período.
- O ano fechado não é coletado de novo. O decreto cadastrado depois do fim de março do ano seguinte fica fora até uma coleta sem cache.
- O link leva à página do decreto no Consulegis. O arquivo do decreto de 2024 conferido é a versão compilada, sem a assinatura.
- Conferido em 2026-12-10, na execução do CI disparada à mão, ainda sem a fonte na semente: o ETL coletou o portal, com 5 arquivos, e o site publicou os 3.302 decretos.
- A conferência do catálogo (`fetch fontes`) pede o endereço-base de cada fonte. O desta é o da pasta, e a resposta é a recusa.
- Conferido em 2026-12-11: a semente da coleta local agendada levou a fonte ao CI, que pulou a coleta própria. A fonte saiu `ok`, com os 3.302 decretos.

## Alternativas consideradas

- **Publicar a série inteira**: descartada. O decreto de pessoal é ato individual, e o arquivo dele traz o nome de quem não é agente político. O bloco teria 40% de cedências e promoções.
- **Lista fechada de verbos, como no Paraná (ADR-0108)**: descartada. Lá a súmula traz o nome e o RG, e a redação nova não pode entrar. Aqui a ementa não traz nome, e a lista fechada tiraria decretos gerais.
- **Link para o arquivo**: descartada. O nome do arquivo muda quando o decreto é compilado ou revogado.
- **Coletar só no CI**: descartada, pelas sondas que não conectaram.
- **Ler os decretos nos SAPL das assembleias**: descartada. Nenhum tem os decretos do Executivo de 2022 em diante.
