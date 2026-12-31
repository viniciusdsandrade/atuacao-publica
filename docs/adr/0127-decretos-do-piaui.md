# ADR-0127: Decretos do Governo do Piauí

- **Status**: Aceita
- **Data**: 2026-12-10

## Contexto

Depois do Tocantins (ADR-0126), onze governos seguiam sem nenhum bloco do Executivo no site: AL, AM, AP, CE, MA, MT, PA, PB, PI, RJ e RR.
No Piauí, a sondagem de 2026-11-28 só olhou o SAPL da Assembleia, que tem 144 decretos, o mais recente de 2017.

Conferido em 2026-12-10, de uma rede no Brasil, com um cliente genérico:

- A Procuradoria-Geral do Estado publica o "LEGIBUS — Legislação do Estado do Piauí", em `https://www.pge.pi.gov.br/legislacao/`. A página diz que é um projeto dela com a Diretoria de Assuntos Jurídicos, com o apoio da Secretaria de Governo e da Secretaria de Administração.
- A página traz um formulário de pesquisa, com a pasta, o tipo de arquivo, o termo e o tamanho da página. Uma das pastas é "Decretos (Diários Oficiais)".
- A pesquisa vai por GET a `wp-admin/admin-ajax.php`, o endereço que o script da própria página usa. A resposta é a tabela dos resultados, em HTML, com o total.
- A pesquisa leva um token. A página entrega o token no formulário, a qualquer visitante, sem cookie. Sem ele, a resposta é 200, com o aviso "A checagem de segurança falhou. Por favor, atualize a página e tente novamente."
- O termo é procurado no nome, no título e na descrição do arquivo. O termo `DE {ano}.pdf` devolve os decretos cujo nome termina no ano: 719 de 2023, 733 de 2024, 630 de 2025 e 481 de 2026. O total anunciado confere com as linhas.
- O maior tamanho de página é 300. A página cheia tem cerca de 960 kB e chega em 3 s a 5 s. A resposta não vem compactada, mesmo quando o cliente pede.
- A lista vem em ordem crescente do nome do arquivo. O decreto novo entra no fim.
- Cada linha traz o nome do arquivo ("024869 - Decreto 24.869, DE 02 DE DEZEMBRI DE 2026.pdf"), a ementa, como descrição, e o identificador do arquivo.
- O nome do arquivo é digitado à mão. Em cinco registros, ele não traz a data de forma legível: o mês é "MIO" em dois e "NOMEAÇÕES" em um, falta em um, e falta o "DE" antes do dia em outro.
- Dois registros não têm ementa.
- O endereço `?alfresco_view={identificador}` abre o arquivo: a página do Diário Oficial com o decreto, em PDF com texto. O do Decreto nº 24.869, de 2026-12-02, traz a assinatura do governador.
- A numeração é uma só e cresce com o tempo. De 2023 a 2026, vai do nº 21.761 ao nº 24.869.
- A base não tem todos os decretos. Dessa faixa, ela tem 2.550 números, e faltam 559.
- Quatro decretos estão cadastrados duas vezes, com o mesmo número e a mesma data.
- Dois registros trazem 23 de dezembro de 2023 no nome, com os números 20.396 e 20.397, anteriores a todos os de 2022. A ementa do primeiro cita um parecer de 2021.
- O nº 23.010 aparece em dois registros, de 2024-05-23 e de 2024-07-04. O nº 23.281 traz 2024-08-03, entre decretos de setembro.
- O nº 23.007 aparece em dois registros, de 2024-05-21 e de 2024-05-23, com ementas diferentes.
- Cerca de um quarto da série são decretos de pessoal: convocação de militar da reserva e o fim dela, afastamento de secretário, nomeação, designação, progressão, promoção e enquadramento de servidor, conselho de justificação.
- A ementa do decreto de pessoal traz o nome da pessoa e, às vezes, a matrícula: "Autoriza a progressão da servidora", seguido do nome.
- A pasta não tem decreto em arquivo do Word.
- O servidor não tem `robots.txt`: o pedido responde 404.
- A resposta da consulta traz o cabeçalho `X-Robots-Tag: noindex`. É a instrução para buscador não indexar aquela resposta.
- De fora do país, a página e a consulta respondem. As oito sondas do Globalping receberam 200 nas duas: quatro na Microsoft, uma na AWS, nos EUA, uma na Hetzner, na Alemanha, e duas no Brasil. A consulta levou o token lido no Brasil.

A lista não diz quem assinou. No site:

- O governador eleito em 2018 tem mandato até 2022-04-02, o prazo da Constituição para quem concorre a outro cargo. O TSE não informa a data em que ele deixou o cargo.
- De 2022-04-02 ao fim de 2022, o site não tem governador do Piauí. A chapa eleita em 2018 só tem, nesse período, o mandato de vice-governador.
- De 2023 em diante, o site tem o governador eleito em 2022.
- A pasta tem 1.267 registros de 2022. Pela ementa, entrariam 482: 94 anteriores a 2022-04-02 e 388 dessa data em diante.

## Decisão

1. Um adaptador `executivopi`, com a fonte T0 `pi-legibus`: os decretos numerados, de 2023 em diante.
2. A série começa em 2023, como no Tocantins. Os 388 decretos de 2022-04-02 em diante não sairiam em perfil nenhum. Os 94 anteriores sairiam no perfil do governador eleito em 2018, até uma data que é a do prazo, e não a da saída dele.
3. Uma pesquisa por ano, na pasta dos decretos, com o termo `DE {ano}.pdf` e 300 por página. O ano aberto renova todo dia. O ano fechado vem do cache.
4. A coleta abre a página uma vez, só quando há pesquisa a fazer, e lê o token no formulário. É o que o navegador faz.
5. O token vai só no endereço do pedido. Ele não é guardado: o cache identifica a cópia pelo endereço sem ele, e o motivo de uma falha vai para o cursor sem ele.
6. Sem o token, não há pesquisa. A coleta não insiste: a página que vem sem o formulário, ou a consulta que responde sem a lista, encerra as pesquisas daquela coleta. Vale a cópia de cada ano, e a fonte fica parcial.
7. A resposta sem a lista, com menos linhas que o total que anuncia, com total diferente do da primeira página ou com decreto de outro ano falha e deixa a cópia anterior.
8. A lista vazia só entra no cache quando não há cópia com decretos: é a do ano que começa.
9. Os decretos de pessoal ficam de fora, pela ementa:
   - entra a ementa que começa por uma palavra de uma lista fechada, como "abre", "altera", "dispõe", "institui", "regulamenta", "declara", "aprova" e "autoriza";
   - dela, sai a que traz a fórmula de um ato de pessoal: nomeação, exoneração, designação, demissão, reintegração, recondução, progressão, enquadramento, promoção de servidor ou de militar, afastamento, agregação, reserva remunerada, serviço ativo, conselho de justificação ou de disciplina, pensão e cumprimento de decisão judicial;
   - sai também a que traz "servidor" ou "servidora" antes de um nome, a matrícula de servidor, o CPF ou o RG;
   - "convoca" só entra com conferência, assembleia ou audiência pública, e "concede", com benefício fiscal.
10. O corte é feito na coleta, como no Paraná (ADR-0108). O cache guarda só as linhas que entram, depois do total que a resposta anuncia.
11. O nome do arquivo fora do formato "{ordem} - Decreto {número}, DE {dia} DE {mês} DE {ano}.pdf" fica de fora. A data que não existe também. O mês vale pelas três primeiras letras.
12. O número é o do título. O número da frente só ordena a pasta, e difere do título em dois registros de 2023: "021182 - Decreto 21.812" e "022018 - Decreto 22.108".
13. O decreto cadastrado duas vezes, com o mesmo número e a mesma data, entra uma vez, com o menor identificador.
14. O registro fora da ordem da série fica de fora: o decreto cuja data difere em mais de 21 dias da mediana das datas dos cinco decretos de número logo abaixo e dos cinco logo acima. Entre os decretos que ficam, a maior diferença é de 14 dias.
15. O identificador é o do arquivo na base (`pi-legibus-{identificador}`). O link abre o decreto no Diário Oficial.
16. A data publicada é a do nome do arquivo. A ementa passa pela remoção de CPF, telefone e e-mail.
17. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075).
18. A fonte é coletada no CI, sem a semente da coleta local: a página e a consulta respondem de fora do país.
19. O intervalo entre os pedidos é de 1 s.
20. Não há `robots.txt` a seguir (ADR-0113, item 7). O cabeçalho `X-Robots-Tag: noindex` é instrução de indexação a buscadores. A recusa que vale é a resposta do servidor (ADR-0113, item 2), e a consulta responde.
21. O token é o que a página pública dá a qualquer visitante, como o estado do formulário na ALESE (ADR-0047), na ALEPA (ADR-0087) e no Tocantins (ADR-0126). A coleta não pede a área de administração do site.

## Consequências

- 1.940 decretos de 2023 a 2026: 570, 556, 459 e 355 por ano. Todos têm ementa.
- Ficam de fora 613 registros pela ementa: os decretos de pessoal, 13 de honraria e os dois sem ementa. São 24% da lista.
- Ficam de fora também três decretos com o nome fora do formato, quatro registros repetidos e três fora da ordem da série.
- A coleta completa são a abertura da página e 11 pesquisas. Depois dela, a abertura e duas pesquisas por dia.
- O cache ocupa cerca de 0,3 MB.
- O coletor ganha a consulta com token (`Coleta.obterDerivadoComToken`).

## Limitações

- A base não tem todos os decretos: da faixa de 21.761 a 24.869, faltam 559 números. A página não diz por quê.
- O número e a data vêm do nome do arquivo, digitado na fonte. A regra da ordem só pega o erro de mais de 21 dias. O erro menor passa.
- Os dois registros do nº 23.007 entram. Não dá para saber, pela lista, qual deles tem o número errado.
- Ficam de fora três decretos gerais com o nome fora do formato: os nº 22.055, nº 24.210 e nº 24.244.
- A regra dos decretos de pessoal é por texto. Pode tirar um decreto geral e pode deixar entrar um decreto de pessoal com outra redação.
- Fica de fora o decreto que institui um colegiado e designa os membros. Em Rondônia, ele entra (ADR-0125).
- Ficam de fora as honrarias: o decreto que admite pessoas em ordem de mérito e o que concede medalha.
- O decreto de luto oficial entra, como nos outros estados. Ele traz o nome do homenageado.
- Fica de fora o decreto que começa por "Decreto de reabertura de crédito": a palavra não está na lista. É um de 2023 a 2026.
- Os decretos de benefício fiscal entram: 79 de 2023 a 2026 começam por "Concede". A ementa traz o nome da empresa.
- A lista não informa quem assinou cada ato. Só o arquivo de um decreto foi lido. Não foi conferido se há decreto assinado pelo vice-governador, no exercício do cargo: ele sairia no perfil do titular.
- O token muda com o tempo. Se a página vier de uma cópia com o token vencido, a consulta recusa, e a fonte fica parcial naquele dia.
- Se a segunda página de um ano falhar depois de a primeira ser renovada, o decreto que mudou de página fica de fora até a coleta seguinte. Isso só acontece quando a base ganha ou perde um registro antigo: o decreto novo entra no fim da lista.
- Os decretos de 2022 ficam de fora. Para entrarem, o site precisa da sucessão de 2022 no Piauí, com fonte de primeira parte, como em São Paulo e no Rio Grande do Sul (ADR-0097).
- Conferido em 2026-12-10, na execução do CI disparada à mão: o ETL abriu a página e fez as 11 pesquisas, e o site publicou os 1.940 decretos, no perfil do governador eleito em 2022.

## Atualização em 2026-12-31

A sucessão de 2022 no governo do Piauí foi registrada, e a série dos decretos passou a começar em 2022 (ADR-0194).
Os itens 1 e 2 da decisão e a limitação dos decretos de 2022 valem até essa data.
