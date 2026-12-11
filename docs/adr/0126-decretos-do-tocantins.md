# ADR-0126: Decretos do Governo do Tocantins

- **Status**: Aceita
- **Data**: 2026-12-10

## Contexto

Depois de Rondônia (ADR-0125), doze governos seguiam sem nenhum bloco do Executivo no site: AL, AM, AP, CE, MA, MT, PA, PB, PI, RJ, RR e TO.
No Tocantins, o ADR-0110 só achou a busca da Assembleia, que só tem leis.

Conferido em 2026-12-10, de uma rede no Brasil, com um cliente genérico:

- A página de legislação da Casa Civil leva ao "Acervo Digital de Decretos", em `https://servicos.casacivil.to.gov.br/decretos/`.
- A página inicial mostra o último decreto, os dez mais recentes e a pesquisa, por número ou por conteúdo e período.
- A pesquisa é um formulário com o estado na sessão do servidor. A página dá um cookie de sessão e o estado do formulário. A pesquisa vai por POST, com esse estado, e a resposta traz o estado da pesquisa seguinte.
- Seis pesquisas seguidas, uma por ano, responderam na mesma sessão, cada uma com o estado da anterior.
- A lista de um ano vem inteira numa página, de 100 kB a 120 kB, em cerca de 5 s. A página diz quantos decretos achou.
- A pesquisa com o estado que não vale responde 200, com a página de erro do acervo. A página sem pesquisa traz a lista vazia, sem o total.
- Cada decreto traz o título ("Decreto Nº 7.282, de 02/12/2026"), o link para a página dele e a ementa.
- A página do decreto traz a edição do Diário Oficial, o arquivo e o texto, com a assinatura.
- A série é uma só. De 2023 a 2026, são 672 registros: 147, 160, 183 e 182 por ano. O mais recente é de 2026-12-02.
- Da faixa de 6.561 a 7.282, faltam 51 números: 15 de 2023, 2 de 2024 e 34 de 2026.
- Um registro repete um decreto com o número errado. "Decreto Nº 6.229, de 21/08/2024" é o Decreto nº 6.829: a página dele traz esse número, a mesma ementa e a mesma edição do Diário Oficial.
- A data é digitada à mão. Em dois decretos, ela não combina com a dos vizinhos na numeração: o nº 6.948, de 2025-01-22, entre decretos de abril, e o nº 7.060, de 2025-11-22, entre decretos de dezembro.
- Todos os registros têm ementa.
- Os decretos numerados são normativos. Na lista, não há decreto de nomeação nem de exoneração.
- Um decreto trata de uma pessoa: o nº 6.626, de 2023-05-02, releva a penalidade de um oficial reformado. A ementa não traz o nome. A página do decreto traz.
- Os servidores não têm `robots.txt`. O do portal responde 404. O do acervo responde 200, com a página de erro.
- Fora do país, a resposta é instável. Das sondas do Globalping, as duas no Brasil receberam a página. Das quatro na Microsoft, nos EUA, uma recebeu a página, uma recebeu a página de erro e duas receberam 404. A da AWS, nos EUA, e a da Hetzner, na Alemanha, receberam 404.

A lista não diz quem assinou. A página de cada decreto diz. Conferido nas páginas:

- De 2022-01-04 a 2022-03-04, os decretos trazem a assinatura do vice-governador, no exercício do cargo. São os 35 primeiros de 2022. A pesquisa por conteúdo acha "VICE-GOVERNADOR" em 34 deles, e dois foram lidos.
- De 2022-03-11 em diante, os três decretos lidos trazem a assinatura dele como governador.
- No site, o governador eleito em 2018 tem mandato até 2022-04-02, o prazo da Constituição para quem concorre a outro cargo. O TSE não informa a data em que ele deixou o cargo.
- No site, de 2022-04-02 ao fim de 2022, o Tocantins não tem governador: quem assumiu só tem o mandato de vice.
- De 2023 em diante, o site tem o governador eleito em 2022.
- De 2025-09-11 a 2025-12-03, 34 dos 41 decretos trazem a assinatura do vice-governador, no exercício do cargo. As 41 páginas foram lidas. Os outros sete são de abertura de crédito, com data de 2025-12-01, e trazem a do governador.
- Os decretos de 2025-09-02 e de 2025-12-08 trazem a assinatura do governador.
- Em 2023, seis decretos trazem a assinatura do vice-governador, no exercício do cargo: dois de 2023-06-02, um de 2023-06-28, um de 2023-06-29, um de 2023-12-05 e um de 2023-12-11.

## Decisão

1. Um adaptador `executivoto`, com a fonte T0 `to-acervo-decretos`: os decretos numerados, de 2023 em diante.
2. A série começa em 2023. Os 48 decretos de 2022 anteriores a 2022-04-02 sairiam no perfil do governador eleito em 2018, e nenhum dos conferidos traz a assinatura dele. Os outros 101 de 2022 não sairiam em perfil nenhum.
3. Uma pesquisa por ano, do dia 1º de janeiro ao dia 31 de dezembro. O ano aberto renova todo dia. O ano fechado vem do cache.
4. A coleta abre a página uma vez, como um navegador, e pesquisa ano a ano na mesma sessão. Cada pesquisa leva o estado da resposta anterior. O nome do botão é lido no formulário.
5. O cookie de sessão fica na memória, só durante a coleta (ADR-0087). O estado do formulário não é guardado.
6. O cache guarda só a lista, compactada, sem os campos ocultos.
7. A página sem a lista, com menos decretos que o total que ela anuncia, ou com decreto de outro ano falha e deixa a cópia anterior.
8. A lista vazia só entra no cache quando não há cópia com decretos: é a do ano que começa.
9. Sem o formulário, não há pesquisa. A coleta não insiste: a página que vem sem ele, ou a pesquisa sem resposta, encerra as pesquisas daquela coleta. Vale a cópia de cada ano, e a fonte fica parcial.
10. O título fora do formato "Decreto Nº {número}, de {dia}/{mês}/{ano}" fica de fora. A data que não existe também.
11. O registro com número de outro ano fica de fora. A numeração cresce com o tempo: o número não é menor que a mediana do ano anterior, nem maior que a do ano seguinte. A mediana só vale para o ano com 20 decretos ou mais.
12. O decreto sobre uma pessoa fica de fora, pela ementa: a que começa por nomear, exonerar, demitir, reintegrar, relevar penalidade, cassar aposentadoria ou conceder pensão.
13. O identificador é o número do decreto (`to-acervo-decretos-7282`). O link leva à página do decreto.
14. A data publicada é a do título. A ementa passa pela remoção de CPF, telefone e e-mail.
15. Os decretos vão para o governador de cada período, como nos outros estados (ADR-0075). O decreto assinado pelo vice-governador, no exercício do cargo, sai no perfil do titular. A nota do bloco diz o período de 2025 e os decretos de 2023, como no Distrito Federal (ADR-0098).
16. A fonte entra na semente da coleta local (ADR-0034). No CI, o passo só roda sem a semente.
17. Não há `robots.txt` a seguir (ADR-0113, item 7).
18. O estado do formulário é o que a página pública dá a qualquer visitante, como na ALESE (ADR-0047) e na ALEPA (ADR-0087). A coleta não pede a área de administração, que tem login.

## Consequências

- 670 decretos de 2023 a 2026: 146, 159, 183 e 182 por ano. Todos têm ementa.
- Ficam de fora o registro com o número errado e o decreto sobre o oficial reformado.
- A coleta completa são a abertura da página e quatro pesquisas. Depois dela, a abertura e uma pesquisa por dia.
- O cache ocupa cerca de 35 kB.
- O coletor ganha a pesquisa por formulário com conferência da resposta (`Coleta.obterFormularioDerivado`).

## Limitações

- O acervo não tem todos os decretos: faltam 51 números de 2023 a 2026, 34 deles de 2026. O acervo não diz por quê.
- A data é a do título, digitada na fonte. Os decretos nº 6.948 e nº 7.060 entram com a data da fonte.
- A regra do número de outro ano só pega o erro grande. O decreto com o número de um ano vizinho passa.
- A lista não informa quem assinou cada ato. O decreto assinado pelo vice-governador, no exercício do cargo, vai para o titular do período.
- A contagem de 2023 vem da pesquisa por conteúdo, que só acha o decreto que traz "VICE-GOVERNADOR" no texto. Em 2025, doze decretos assinados pelo vice não trazem o termo. Pode haver outros em 2023, em 2024 e em 2026.
- A regra do decreto sobre uma pessoa é por texto. Pode deixar entrar um ato individual com outra redação.
- O decreto de luto oficial e o que dá nome a prédio público entram, como nos outros estados. Eles trazem o nome do homenageado.
- Os decretos de 2022 ficam de fora. Para entrarem, o site precisa da sucessão de 2022 no Tocantins, com fonte de primeira parte, como em São Paulo e no Rio Grande do Sul (ADR-0097).
- O ano fechado não é coletado de novo. O decreto cadastrado depois do fim de março do ano seguinte fica fora até uma coleta sem cache.
- O nome do botão e o dos campos são gerados pelo sistema do acervo. Se mudarem os campos, a pesquisa responde sem a lista, e a fonte fica parcial.
- Quando o servidor aceita a conexão e não responde, a abertura da página espera até dez minutos. Conferido em ensaio.
- Conferido em 2026-12-10, na execução do CI disparada à mão, ainda sem a fonte na semente: a página do formulário respondeu 404 ao CI, como a algumas sondas, e o bloco saiu vazio e desatualizado. A coleta pelo ETL contra o portal fica com a coleta local agendada.
- Conferido em 2026-12-11: a coleta local agendada baixou 4 arquivos, e a semente levou a fonte ao CI, que pulou a coleta própria. A fonte saiu `ok`, e o site publicou os 670 decretos, sem o bloco desatualizado.

## Alternativas consideradas

- **Começar em 2022, como nos outros estados**: descartada. O site poria no perfil do governador eleito em 2018 decretos que ele não assinou.
- **Ler a assinatura na página de cada decreto**: descartada. Seriam centenas de páginas na primeira coleta, e o site liga o ato ao mandato, não à assinatura.
- **Pesquisar por número, um decreto por vez**: descartada. A pesquisa por período traz o ano inteiro num pedido.
- **Guardar a página inteira no cache**: descartada. Ela traz o estado da sessão, que muda a cada resposta.
- **Coletar só no CI**: descartada, pelas sondas que receberam 404.
- **Ler os decretos no Diário Oficial**: descartada. O Diário só sai em PDF.
