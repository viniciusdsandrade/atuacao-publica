# Metodologia

Este documento explica como cada número é calculado e quais são os limites de cada cálculo.
As fontes estão descritas em `docs/FONTES.md`.

## Regras gerais

- **Cobertura temporal.** Na esfera federal, começa em 2019 (ADR-0135, que amplia o ADR-0009): a 56ª legislatura da Câmara e do Senado entra inteira, desde 2019-02-01, e o mandato presidencial de 2019 a 2023 entra com atos, cartão de pagamento e viagens desde 2019. As emendas individuais entram dos orçamentos de 2019 em diante. A agenda da Presidência segue desde 2022-01-01. Nas assembleias, nos governos estaduais e nos municípios, começa em 2022-01-01 (ADR-0009, que revisa o ADR-0006). Só entra quem exerceu mandato a partir do início da cobertura da casa. A cobertura só cresce: quem sai do cargo continua no arquivo. Histórico anterior a 2022 fica fora. No piloto municipal, a 18ª legislatura da câmara (2021 a 2024) entra pela parte a partir de 2022-01-01, e o mandato de prefeito de 2021 a 2025 entra com as despesas a partir dessa data.
- **Transição.** As datas de posse vêm dos dados: `contrib/mandatos.yaml` para presidente e governador e, por UF, para deputado estadual (ADR-0070), e a legislatura da Câmara para deputado federal e senador. A troca de mandatos não exige mudança de código. Na assembleia e na Câmara Legislativa, o mandato novo só sai quando a lista da casa é a da legislatura nova. Onde a fonte não escreve o número, a lista é reconhecida pelos estreantes: da posse em diante, ao menos 15% dos nomes, e nunca menos de três, que a casa não tinha antes (ADR-0166). As 27 UFs têm regra de deputado estadual ou distrital para a eleição de 2026, com o texto da constituição estadual, da Lei Orgânica do DF ou do regimento interno da assembleia quando a constituição não fixa o dia (AM e MG): posse em 2027-02-01, no Rio Grande do Sul em 2027-01-31, em Roraima em 2027-01-05 e no Distrito Federal em 2027-01-06.
- **Situação.** Cada perfil diz se a pessoa está em exercício. A situação mostrada é a do papel principal:
  - deputado e senador: a situação informada pela casa legislativa. A publicação uniformiza a grafia: `Exercício`, `em exercício` e `Em exercício` saem como `Em exercício`, e o texto da fonte sai com a inicial maiúscula e sem espaço repetido. A situação de cada mandato, no bloco de mandatos, fica como a fonte escreve;
  - presidente, governador e os vices da chapa: "Mandato vigente" ou "Mandato encerrado em {data}". O vice toma posse com o titular e não precisa renunciar para concorrer (ADR-0072). O TSE registra a eleição; o exercício é deduzido das datas legais de posse. Renúncia ou sucessão entram por contribuição com fonte T0. O vice que assumiu o governo sai como governador em exercício, com a situação da contribuição (ADR-0074);
  - chefe do Executivo com candidatura a outro cargo na eleição seguinte, no próprio TSE: "Deixou o cargo para concorrer a {cargo}". O mandato termina no prazo de renúncia, seis meses antes do pleito (Constituição, art. 14, § 6º), e o texto avisa que o TSE não informa a data exata (ADR-0033);
  - eleito que ainda não tomou posse: "Eleito em {ano}; posse prevista em {data}";
  - eleito que a casa ainda não registra em exercício depois da data de posse: "Eleito em {ano}; sem registro de exercício".
  - parlamentar que a casa lista como ativo, com todos os mandatos registrados pela casa já encerrados: "Mandato encerrado em {data}". Na assembleia, a regra espera a posse dos sucessores (ADR-0071). A posse dos eleitos numa eleição posterior encerra o mandato, mesmo com fim posterior na fonte: "Mandato encerrado em {data da posse}" (ADR-0073);
  - vereador do piloto municipal: em exercício é quem a câmara lista como ativo, uma pessoa por cadeira. O titular licenciado segue com o mandato aberto na fonte e sai como "Fora de exercício" (ADR-0065). O afastamento sai pela descrição do tipo que a câmara registra;
  - vereador de Paulínia: em exercício é quem está na página "Vereadores em Exercício" do portal da Câmara (ADR-0066);
  - deputado estadual licenciado: a ALECE e a ALEMA listam também quem está de licença, com marca própria. Ele sai como "Fora de exercício (licença)" enquanto a listagem o trouxer (ADR-0118);
  - deputado estadual em AL e TO: o SAPL mantém aberto o mandato de quem já saiu. Em exercício é quem também está na lista do portal da casa. A lista só vale inteira: se um nome dela não tem mandato aberto no SAPL, ou se ela traz menos da metade, vale o SAPL, e a fonte fica com status `parcial` (ADR-0118);
  - deputado estadual da ALESP: cada mandato tem o período que a fonte informa. O mandato que terminou sai como "Fim de mandato" (ADR-0118);
  - listagem suspeita: a lista de quem está em exercício com menos da metade das pessoas da última válida não tira ninguém do cargo. Na Câmara e no Senado, o limite é a metade das cadeiras. Vale a lista anterior, e a fonte fica com status `parcial` (ADR-0104).
- **Condição do mandato.** Nas assembleias, titular ou suplente só aparece quando a fonte informa: no SAPL, na ALESC, na ALMG, na ALECE e, na CLDF, só no mandato de 2019 a 2022 (ADR-0164), com o período em que o suplente exerceu. Na ALECE, a condição vem da seção da listagem. Nas demais, o campo fica vazio, como no piloto municipal. O resultado da eleição de cada pessoa está na candidatura (ADR-0118).
- **Ausência.** Campo sem valor na fonte é `null` no JSON e "sem registro na fonte" na tela.
- **Não coletado.** Dado que existe numa fonte oficial que o projeto não coleta aparece como "não coletado pelo site", com uma nota no bloco. Hoje vale para proposições, votos e presença dos vereadores de Paulínia: a Câmara os publica num sistema que recusa coleta automática (ADR-0066).
- **Datas.** ISO 8601. Instantes de captura em UTC.
- **Atualização.** Cada bloco do perfil mostra a data de captura. Quando a última coleta de uma fonte falha, o bloco mostra o aviso "fonte desatualizada" e mantém o último dado válido.
- **Renovação.** A cada execução, o ETL baixa de novo os arquivos do ano corrente. Os do ano anterior são baixados de novo até 31 de março. Os anos mais antigos vêm da cópia já coletada. O detalhe e as frentes de cada deputado são renovados uma vez por semana, em rodízio. Partido e UF vêm da lista diária da Câmara. O arquivo do ano corrente que a fonte ainda não publicou é aceito como vazio, e o de ano fechado é obrigatório (ADR-0105).
- **Coleta parcial.** Se um arquivo não puder ser atualizado e existir cópia de coleta anterior, o ETL usa a cópia, com a data de captura original. A fonte fica com status `parcial`, e o bloco mostra o aviso. Depois de 3 falhas no mesmo tipo de arquivo, o ETL não tenta de novo naquela execução. Cada coleta tem um orçamento de tempo (`ETL_ORCAMENTO_MINUTOS`): esgotado, o restante vem do cache. O prazo vale também para a requisição que já esperava vaga ou nova tentativa no cliente HTTP. Na Câmara, discursos e frentes são complementares, e um deputado sem detalhe ou histórico coletado, sem cópia anterior, fica fora da publicação até a próxima execução; a fonte fica parcial, não em falha. O cursor da fonte e a página "Estado das coletas" dizem desde quando parte dos dados está sem atualização, e o mantenedor recebe um aviso depois de 10 dias (ADR-0107).
- **Dado parado.** A coleta pode responder e o dado não andar: a fonte deixa de publicar, ou muda o formato e o projeto deixa de entender. A cada publicação, o site compara a data mais nova de cada fonte e bloco com o maior intervalo que a própria fonte já teve. O mantenedor recebe um aviso quando o silêncio passa desse intervalo, quando os nomes deixam de casar e quando o bloco encolhe (ADR-0117). O aviso não muda o que está no ar.
- **Trava das despesas.** A publicação para quando a soma das despesas de uma fonte num ano fica muito negativa ou perde mais de 20% de uma vez (ADR-0160). O site segue com a versão anterior até alguém conferir. As somas ficam em `dados/_meta/somas.json`.
- **Conferência com a fonte.** A cada publicação, o ETL sorteia registros publicados de proposições e votos da Câmara, de proposições do Senado e de matérias das assembleias em SAPL. Pede de novo cada registro à fonte oficial e compara os campos que ela também traz. Na cota da Câmara, compara a soma de um mês com a da página do deputado no portal (ADR-0158). O resultado fica em `_meta/conferencia.json`, publicado com o site. A divergência abre um aviso para o mantenedor (ADR-0136).
- **Data impossível.** A despesa com data depois da captura, ou a mais de cinco anos do ano de referência, sai sem a data do documento e fica no mês que a fonte informa. A proposição com data a mais de 60 dias depois da captura sai sem data. São erros de digitação da fonte, como o ano 4202. O projeto não corrige por suposição (ADR-0117).
- **Quem sai do cargo.** Algumas fontes deixam de responder por quem saiu. A resposta sem dado não apaga o que já foi coletado: vale a cópia, com a data dela. Onde a fonte publica com atraso, a coleta acompanha a pessoa por mais um ano (ADR-0114).
- **Lista paginada.** Quando a fonte pagina uma lista que desloca a cada item novo, todas as páginas do período aberto renovam no mesmo dia. Com um dia por página, um item que muda de página entre duas renovações ficaria fora.
- **URL de origem.** Cada registro aponta para o recurso na fonte oficial (por exemplo, a votação na API da Câmara). Quando o dado saiu de um arquivo anual em massa, o arquivo aparece na lista de fontes do bloco, com hash e data de captura em `_meta/{fonte}.json`.
- **Partido (ADR-0058).** O perfil mostra a sigla como o TSE a grafa no arquivo de candidaturas da eleição mais recente em que o partido aparece. A comparação com a grafia da casa ignora caixa, acento, espaço e pontuação. Nome por extenso e abreviação que não são a sigla entram por uma tabela curta, em `Partidos.java`. "Sem partido" é o que a casa informa quando não há filiação, e não ausência de registro. Sigla antiga de partido que mudou de nome ou se fundiu fica como está. O partido na data de cada voto e o de cada candidatura continuam com a grafia do registro.
- **Nome.** É o nome parlamentar da casa ou o nome de urna do TSE. Nome que a fonte escreve todo em maiúsculas sai com iniciais maiúsculas. Grafia mista fica como a fonte escreve. Palavra sem vogal é sigla e sai em maiúsculas (`JHC`, `TV`), fora tratamento e patente (`Dr.`, `Jr.`, `Sgt`).
- **Fotos.** O site não embute a foto oficial: carregar a imagem faria o navegador do visitante chamar o servidor da fonte. O perfil traz o link para a foto.
- **Texto.** O texto sai como o leitor o vê. A publicação tira o caractere invisível: espaço de largura zero, hífen opcional, marca de direção e os demais que o Unicode manda não desenhar. O caractere de controle vira espaço, e a quebra de linha do Windows vira a quebra comum. O texto visível não muda, e o site não o corrige nem o julga (ADR-0171).
- **Conexão com a fonte.** O ETL só aceita a resposta do servidor que prova quem é: o certificado tem de valer para o nome do portal, estar no prazo e chegar a uma autoridade conhecida. Sem isso, a fonte fica com a cópia anterior e o status `parcial` (ADR-0170). Uma fonte é lida sem TLS, porque o servidor não o oferece de forma válida: a API de proposições da ALEP.

## Participação em votações nominais

Não é presença. É a contagem de votos registrados em votações nominais.

### Câmara

1. Universo: votações do Plenário (`siglaOrgao = PLEN`) com pelo menos um voto individual no arquivo `votacoesVotos`.
2. Exercício: intervalos em que o deputado estava com situação `Exercício` em `/deputados/{id}/historico`. Registros com situação nula (troca de nome ou partido) não mudam o intervalo.
3. `votacoes_nominais`: votações do universo realizadas durante o exercício (pelo instante `dataHoraRegistro` da votação).
4. `votos_registrados`: votações do item 3 em que o deputado votou `Sim`, `Não`, `Abstenção` ou `Obstrução`.
5. `por_tipo`: contagem de cada valor da fonte, inclusive `Artigo 17` (presidente da sessão, que não vota por regra) e valor vazio.
6. `sem_registro`: votações do item 3 em que o deputado não aparece na lista da fonte.

### Senado

1. Universo: votações de `/votacao` em que o senador aparece em `votos[]`, nas sessões do Senado (`casaSessao = SF`) e do Congresso (`CN`). O Senado lista todos os senadores, inclusive ausentes. A coluna "órgão" dos votos mostra `SF` ou `CN`.
2. `votos_registrados`: votos `Sim`, `Não`, `Abstenção`, `Obstrução` ou `Votou` (votação secreta).
3. `por_tipo`: contagem de cada sigla da fonte (`siglaVotoParlamentar` do endpoint `/votacao` da API do Senado Federal). O nome por extenso é o do campo `descricaoVotoParlamentar`. A frase depois dos dois-pontos é leitura do projeto, sem definição oficial conferida:
   - **AP** (*Atividade parlamentar*): ausência de voto em razão do exercício de outra atividade parlamentar oficial declarada na sessão.
   - **LS** (*Licença saúde*): parlamentar em afastamento médico oficial no momento da votação.
   - **NCom** (*Não Compareceu*): parlamentar que não registrou presença na sessão deliberativa.
   - **P-NRV** (*Presente, não registrou voto*): parlamentar presente na sessão cujo voto não foi computado no painel eletrônico.
   - **MIS** (*Missão da Casa no País/exterior*): parlamentar em missão oficial designada pelo Senado no Brasil ou no exterior.
   - **LP** (*Licença Particular*): parlamentar afastado por licença de interesse particular no momento da votação.
   - **LAP** (*Licença paternidade ou ao adotante*): parlamentar afastado em gozo de licença-paternidade ou licença ao adotante.
   - **NA** (*Dispositivo não citado*): ocorrência sem classificação específica na listagem oficial de votos da sessão.
   - **Presidente (art. 51 RISF)**: presidência da sessão deliberativa, em que o titular só vota nos casos regimentais previstos no art. 51 do Regimento Interno do Senado Federal.

### Câmara municipal (piloto, SAPL)

1. Universo: votos individuais de `sessao/votoparlamentar` cujo registro de votação (`sessao/registrovotacao`) aponta para um item da ordem do dia ou do expediente da legislatura vigente. Item com resultado "Não votado" fica fora: não houve votação, e a fonte guarda nele marcas sem sentido ("[", "]") no lugar do voto (ADR-0065).
2. Data: o voto individual não traz data confiável (votos migrados trazem a data da migração). A data é a do item votado (`data_ordem` da ordem do dia ou do expediente). Quando o item traz data anterior à da sessão em que foi votado, vale a data da sessão (ADR-0067).
3. `votacoes_nominais`: votos individuais do item 1, por ano.
4. `votos_registrados`: votos `Sim`, `Não` ou `Abstenção`.
5. `por_tipo`: contagem de cada valor da fonte, inclusive `Não Votou` e `Ausente`.
6. Grafia: a câmara grafa o mesmo voto de mais de um jeito ("Nao" e "Não"). `Sim`, `Não` e `Abstenção` saem numa grafia só. Valor sem nenhuma letra vira ausência de registro (ADR-0065).
6. `sem_registro`: a fonte lista só quem teve voto lançado. O campo fica `null`.
7. Voto sem registro de votação ou sem item votado na coleta fica fora. A quantidade aparece na saída do `normalize`.

### ALEGO

1. Universo: JSON anual de detalhes (`/api/transparencia/votacoes.json?todos=true&ano={ano}&tipo=detalhes`), um arquivo por ano da 20ª legislatura (2023–2026).
2. Vínculo: nome do parlamentar na pauta, sem acento, sem pontuação, sem título e sem patente.
3. Desde 2025, a fonte lista cada voto duas vezes, com o nome em maiúsculas e com as iniciais maiúsculas. Vale um voto por pessoa em cada votação (ADR-0142).
4. Entram os blocos `votos` e `participacao_votacoes`.

### ALEPA

1. Universo: votações da lista mensal de votações nominais, desde 2022, com o detalhe de cada uma. Cada detalhe lista os deputados em exercício na data, inclusive quem não votou.
2. Vínculo: nome do deputado na página de votos, sem acento e sem pontuação, igual ao nome do perfil. Grafia diferente da do perfil fica numa tabela fixa, conferida deputado a deputado.
3. `votacoes_nominais`: votações em que o deputado aparece, em qualquer seção, por ano.
4. `votos_registrados`: votos `Sim`, `Não` ou `Abstenção`.
5. `sem_registro`: a seção "NÃO VOTARAM", que entra como `Não votou`.
6. `por_tipo`: contagem de cada seção.

### ALESP

1. Universo: votações da lista anual de votações nominais do plenário (`/votacao/{ano}` da API do processo legislativo), desde 2022, com o relatório do painel de cada uma, em PDF (ADR-0102).
2. Vínculo: nome do deputado no relatório, sem acento e sem pontuação, igual ao nome do perfil. Grafia diferente da do perfil fica numa tabela fixa, conferida deputado a deputado.
3. O deputado licenciado na data não entra.
4. `votacoes_nominais`: votações em que o deputado aparece, por ano.
5. `votos_registrados`: votos `Sim`, `Não`, `Abstenção` ou `Obstrução`.
6. `sem_registro`: voto "---" no relatório. O do presidente da sessão, que não vota por regra, sai como `Presidente`; o dos demais, como `Não votou`.
7. `por_tipo`: contagem de cada valor.
8. Os votos em comissão entram no bloco de votos e não na participação.

### Limites

- Votação simbólica não tem voto individual e fica fora.
- As casas registram ausência de forma diferente. Os números das casas não são comparáveis entre si.
- No piloto municipal, a orientação de partido e de governo fica `null`: a fonte não publica orientação.
- Na ALRS, a fonte lista só o voto dado (Sim ou Não), por deputado e ano. Sem ausência registrada, o perfil tem os votos e não tem bloco de participação.
- Na ALESC, o extrato de cada votação nominal lista só quem votou, com nome e voto, sem partido. Sem ausência registrada, o perfil tem os votos e não tem bloco de participação. A votação simbólica da ordem do dia não tem voto individual e fica fora.
- Na ALRN, o detalhamento de cada votação lista quem votou, com o voto pelo código do portal (Sim, Não, Abstenção). A participação conta só as votações em plenário que listam mais de um voto; a votação em plenário sem voto listado é simbólica e fica fora da conta. Os votos em comissão entram no bloco de votos e não na participação (ADR-0081).
- Na ALRN, a presença sai por sessão deliberativa do plenário: presença ou ausência justificada, como a fonte registra. Sem registro, a presença fica vazia, sem virar falta (ADR-0084).
- Na ALES, as votações nominais saem só em boletim PDF. O ETL não lê PDF.
- Na ALEPA, a seção NÃO VOTARAM não separa ausência de presença sem voto. A página de votos não traz ementa nem orientação de bancada.

## Página de cada votação

A página de votações junta, por votação, os votos que já estão nos perfis (ADR-0143). Não há coleta separada.

- **Quem entra.** Só quem tem perfil no site. Por isso a conta pode ser menor que o placar oficial, que é o da casa. Em 2022, a ALEPA e a ALRS só têm os votos de quem continuou na legislatura seguinte.
- **Ordem.** Pessoas e partidos em ordem alfabética. O site não calcula percentual e não diz quem seguiu ou contrariou a orientação.
- **Filtro.** Lê a data, o órgão, a proposição, a descrição, a ementa, os autores e os temas. A matéria escrita por extenso também responde pela sigla: "Proposta de Emenda à Constituição nº 26, de 2026" aparece em `PEC 26/2026`, e o veto, no projeto que a ementa cita (ADR-0151). O projeto de lei complementar é `PLP` na Câmara e no Senado e `PLC` nas outras casas. O número só casa do começo: `PL 2/2025` não traz o PL 12/2025.
- **Ementa.** Diz do que trata a matéria votada, e não o que a votação decidiu (ADR-0150). É o texto da fonte, com o link da matéria na página da votação. Na Câmara, vem da consulta de proposições; no Senado, da própria votação; na ALESP, do arquivo de proposituras; na ALPB, na ALERO, na ALEAC, na ALEAM, na ALEPI e no piloto municipal, da lista de matérias do SAPL; na ALEPA, do painel de proposições (ADR-0151); na ALRN, da lista de votações; na ALESC, da ordem do dia; na ALRS, da página da proposição (ADR-0163); na ALEP, da lista anual de proposições (ADR-0167). A emenda e a proposição apensada levam a ementa da matéria principal. Quando a Câmara troca a ementa, o texto traz a antiga e a nova.
- **Emenda no piloto municipal.** A fonte dá à emenda e ao substitutivo só a folha: "Emenda fls. 23". A proposição mostrada é a matéria a que a emenda está anexada na fonte, e a folha vai para a descrição. Emenda anexada a duas matérias fica como está.
- **Votação sem ementa.** Na ALECE e na ALEGO, a descrição já é a ementa ou o assunto. Na ALEP, isso vale para a emenda, o substitutivo e o projeto de antes de 2023, que ficam sem a ligação com a matéria.
- **Descrição igual à ementa.** O texto sai uma vez só, no campo da ementa. Vale para qualquer casa (ADR-0163).
- **Partido.** É o partido na data da votação, como a fonte informa. A ALESC, a ALRS e as comissões da ALESP não informam, e ali não há tabela por partido.
- **Orientação das bancadas.** Todas as que a Câmara e o Senado listam na votação, juntas pela orientação (ADR-0146). Em cada grupo vêm primeiro governo, maioria, minoria e oposição, e depois as outras em ordem alfabética. "Sem orientação na fonte" é a bancada que a fonte lista sem dizer como orientou.
- **Outros registros.** Soma do que a fonte registra e não é voto: ausência, licença, missão, presidência da sessão. A lista de votos mostra cada um.
- **Voto secreto.** A fonte diz quem votou e não como. A Câmara deixa o voto vazio, o Senado escreve `Votou`, e a ALEGO, `Secreto`.
- **Placar na descrição.** Em algumas votações da Câmara, o placar escrito na descrição não é o dos votos do arquivo da própria Câmara. Na votação `2165194-100`, a descrição diz 71 a 224, e os votos somam 343 a 6. O site mostra os dois como vieram.

A lista de uma casa pode juntar todos os anos (ADR-0148). São os mesmos arquivos anuais, baixados e juntados no navegador. O mesmo vale para os registros de um perfil. Nas despesas, a página soma os valores dos registros filtrados, com os estornos.

`Todas as casas` junta as listas de todas elas, da votação mais nova para a mais antiga (ADR-0152). A mesma sigla aparece em várias casas: `PL 2/2025` é um projeto em cada uma. A falta de resultado numa casa não quer dizer que ela não votou o assunto. Só entra a votação nominal, e nem toda casa publica o voto de cada parlamentar.

## Votos de uma pessoa

A lista de votos de uma pessoa tem o filtro `Voto` (ADR-0180). As opções são os registros da própria lista, como a casa os escreve. A escolha fica no endereço: `/politico/{id}/votos/todos?voto=Sim` abre só os votos "Sim".

- **"Sim" não quer dizer a favor do projeto.** O voto responde ao que foi posto em votação. Pode ser o projeto, uma emenda, um destaque ou um requerimento, como o de adiar a votação. A descrição de cada linha diz qual.
- **A conta de cada voto.** O número ao lado do voto não muda com o tema nem com a busca, porque o site não soma os votos de uma pessoa por assunto (ADR-0154). Ele acompanha só o filtro `O que foi votado`.
- **Registro vazio.** `(vazio na fonte)` é o voto que a casa publica sem dizer qual foi, como o voto secreto na Câmara.

## O que foi votado

Um projeto passa por muitas votações. Só uma ou duas decidem o texto principal. As outras tratam de pedidos, trechos e emendas. O filtro `O que foi votado` separa umas das outras na Câmara e no Senado (ADR-0182).

**A classificação é do site.** As duas casas não publicam isso num campo. O site lê a descrição oficial, que aparece junto, e aplica a mesma regra a todas as votações, sem olhar quem votou nem como.

| Na tela | O que é | Como a fonte descreve |
|---|---|---|
| Texto principal | O projeto, a proposta ou a medida provisória, no original ou na versão que o substituiu | "Aprovado o Projeto de Lei nº…", "Aprovada a Subemenda Substitutiva Global…" |
| Destaque ou emenda | Um trecho ou uma mudança do texto, votado à parte | "Mantido o texto", "Rejeitada a Emenda nº 16" |
| Requerimento | Pedido sobre o andamento, como o de urgência ou o de adiar a votação | "Aprovado o Requerimento de Urgência" |
| Parecer em comissão | O parecer do relator, votado na comissão | "Aprovado o Parecer" |
| Indicação de autoridade | O nome indicado para um cargo, no Senado, em voto secreto | "Votação nominal da Mensagem nº…" |
| Outra decisão | A redação final, um recurso ou a admissibilidade, por exemplo | "Aprovada a Redação Final" |

- **"Mantido o texto" não é a aprovação do projeto.** É o resultado de um trecho votado em separado. O projeto tem a votação dele.
- **Sem classificação.** Quando a descrição não diz o que foi votado, como em "Aprovado." ou "Votação nominal", o site não supõe. Com o filtro ligado, a página diz quantas ficaram de fora.
- **Medida provisória no Senado.** Às vezes o texto e os pressupostos constitucionais são votados juntos. A votação fica em texto principal.
- **Descrição igual à ementa.** O Senado às vezes descreve a votação só com a ementa da matéria. Ela conta como texto principal. O destaque descrito só pelo assunto fica sem classificação.
- **Votação em dois turnos.** A proposta de emenda à Constituição tem duas votações de texto principal em cada casa. O projeto que volta do Senado tem outra na Câmara.
- **Votação simbólica.** Muitos projetos são aprovados sem registro do voto de cada pessoa. Eles não aparecem em nenhuma lista de votos.
- **As outras casas.** As assembleias e as câmaras municipais ficam sem essa classificação.

## Proposição de cada votação da Câmara

A Câmara não diz qual proposição foi votada. Ela lista os objetos possíveis: requerimentos, pareceres e emendas da mesma matéria, às vezes centenas.

- O site mostra a matéria em cuja tramitação a votação foi registrada (ADR-0144). Ela vem do id da votação e dos títulos da própria Câmara.
- O que se votou em cada caso (o texto, uma emenda, um destaque, um requerimento) está na descrição, copiada da fonte. A seção `O que foi votado` explica a classificação.
- Proposição apensada é votada na matéria principal. A PEC 45/2019, por exemplo, aparece na PEC 293/2004, e a descrição diz qual foi votada.
- O nome e a ementa vêm da consulta de proposições da Câmara, também para a matéria anterior a 2019 (ADR-0150).

## Tema da matéria

A Câmara e o Senado classificam a matéria por assunto. O filtro `Tema` usa essa classificação (ADR-0154). O site não cria tema e não classifica nada.

- **Câmara.** São 32 temas, um ou mais por proposição. Vêm do arquivo anual `proposicoesTemas`, pelo ano da proposição.
- **Senado.** É uma árvore de 181 classes, em até três níveis. A classe leva junto as de cima: a matéria em "Saúde Pública" aparece também em "Saúde" e em "Política Social".
- **É da matéria, e não do que se votou.** O requerimento de adiar a votação de um projeto de saúde fica em Saúde.
- **O que fica sem tema.** Requerimento, recurso, relatório e indicação de autoridade, que as duas casas não classificam, alguns projetos e todas as votações das outras casas. Com um tema escolhido, a página diz quantas ficaram de fora.
- **As duas casas juntas.** Em `Todas as casas`, o tema de nome igual vale para as duas. O de nome diferente aparece à parte: "Meio Ambiente" é do Senado, e "Meio Ambiente e Desenvolvimento Sustentável", da Câmara.
- **Nas proposições.** O filtro vale também para a ALMG e a CLDF, que publicam o tema de cada proposição.
- **Os temas são os de hoje.** Se a casa muda a classificação de uma matéria, as votações antigas dela acompanham.

O site não soma os votos de uma pessoa por tema. "Sim" pode ser a favor ou contra, conforme o que se vota, e a soma pareceria uma posição sobre o assunto.

## Autoria da matéria

A página da votação diz quem propôs a matéria (ADR-0155). Os nomes e a ordem são os da fonte. A autoria não diz como a pessoa votou.

- **Quem conta como autor.** Na Câmara, o proponente. Na ALESP, quem a fonte marca como autor. Nas duas, quem só assinou em apoio entra numa contagem, sem o nome. Nas outras casas, todos os que a fonte lista.
- **É da matéria em que a votação foi registrada.** A emenda e a proposição apensada podem ter outros autores. A PEC 45/2019 foi votada na PEC 293/2004, que é do Poder Executivo. Quando a descrição só cita outra matéria, a página avisa, e as listas escrevem de qual é a autoria: "Autoria (PEC 293/2004)".
- **Quem tem perfil.** O nome leva ao perfil, pelo identificador da pessoa na casa. ALECE, ALEGO, ALEP, ALEPA, ALESC, ALRN e ALRS só dão o nome, e vale a mesma ligação dos votos ou das proposições de cada uma. No Senado, o nome é procurado só entre os senadores que a fonte lista como autores daquela matéria.
- **Texto da votação.** Na ALEP, na ALEGO e na ALECE, a autoria está escrita na própria votação (ADR-0167). Na ALEP, a votação ligada à matéria usa o registro dela, que inclui quem virou coautor depois. Na ALEGO, vale o autor escrito antes do assunto. O de depois é de outro projeto, o vetado ou o apensado, e fica na descrição.
- **Emenda na ALEP.** A casa vota a emenda como um item próprio. A autoria é a da emenda: de quem a apresentou, da comissão ou do relator. O relator que assina por uma comissão fica com o texto da fonte, sem link para o perfil.
- **Autor externo.** Nas casas do SAPL, a pessoa sem cargo público não aparece pelo nome, como quem se candidatou a uma vaga no tribunal de contas. A instituição aparece. A página da matéria na fonte continua no link.
- **Sem partido.** A fonte não diz se o partido do autor é o de hoje ou o da época.
- **Só o primeiro nome.** Quando a matéria da ALRS tem vários autores, a fonte dá o primeiro nome e quantos são os outros. O site escreve "mais 18 deputados(as)" (ADR-0163). A ALEGO às vezes escreve "E OUTROS", sem dizer quem são, e a palavra fica na lista.
- **Sem autoria.** Na votação em bloco, a ALEGO às vezes escreve só "DEPUTADOS...". Sem nome na fonte, o site não mostra autoria.
- **Nas listas.** Aparecem até três nomes e quantos faltam. A busca e o CSV têm todos.

O site não soma matérias por autor, nem aprovadas nem rejeitadas.

### Votações da mesma matéria

A página da votação diz quantas votações nominais a matéria teve na casa e leva a elas. A PEC 6/2019 teve 46 na Câmara.

- A ligação é pelo identificador da matéria na fonte. A votação da ALEP só dá o nome, como "PROJETO DE LEI 243/2024", e ele leva ao identificador nas listas de 2023 em diante (ADR-0167). Vale só o nome no projeto mais antigo da ALEP e na matéria da ALRS cuja página ainda não foi coletada. A emenda fica de fora: o nome dela se repete em projetos diferentes. A ALECE dá quase sempre só o número, sem o tipo, e a ALEGO não dá o número: nelas a ligação não existe.
- A contagem é por casa. A matéria que passou pela Câmara e pelo Senado aparece em cada uma.
- A votação simbólica não conta: o site só tem as nominais.

## Lista dos eleitos

A página `Eleitos em 2026` liga o resultado do TSE aos perfis do site (ADR-0145). Não há coleta separada.

- **Quem entra.** Quem o TSE dá como eleito para presidente, governador, vice, senador ou deputado. Suplente não entra.
- **Eleições.** Só as gerais, desde 2026. Nas anteriores, o site só tem quem exerceu mandato, e a lista sairia incompleta.
- **Cargo, estado e partido.** São os da candidatura. O partido pode não ser o atual.
- **Posse.** É a data legal. A fonte dela está no mandato, no perfil de cada pessoa.
- **Cargo hoje.** É o cargo em exercício no perfil, no dia da publicação. `Nenhum no site` quer dizer que a pessoa não exerce cargo que o site acompanha. Prefeito e vereador de município fora da cobertura saem assim.
- **Resultado que falta.** Se o arquivo do TSE tem candidatos a um cargo num estado e nenhum eleito, a página avisa que a lista está incompleta.
- **Ordem.** Por cargo, estado e nome. A contagem por partido vai em ordem alfabética, sem percentual.
- **Mudança depois da eleição.** Morte, renúncia antes da posse e decisão judicial só mudam a lista quando o TSE muda o arquivo.

## Composição das casas

A página `Casas legislativas, por partido` conta pessoas, e não cadeiras (ADR-0147). A conta é feita no navegador, com o índice e a lista de eleitos que o site publica.

- **Em exercício hoje.** Quem exerce o cargo na casa, no dia da publicação, com o partido atual. O suplente em exercício conta. O titular licenciado, não.
- **Eleitos em 2026.** Quem o TSE dá como eleito para a casa, com o partido da eleição. Vale o mesmo que na lista dos eleitos.
- **Já na casa.** Os eleitos que hoje exercem o mesmo cargo na mesma casa. Inclui o suplente em exercício. Por isso, a página não usa a palavra "reeleito". Depois da posse, a coluna passa a se chamar `Destes, em exercício`.
- **Comparação.** O partido atual e o da eleição podem ser diferentes. A diferença entre as duas contagens não diz quem trocou de partido.
- **Senado.** Em 2026 foram eleitos dois terços do Senado. O outro terço tem mandato até 2031.
- **Câmaras municipais.** Não houve eleição municipal em 2026. A página mostra só quem exerce o cargo.
- **Ordem.** Alfabética, com "Sem partido" no fim. Não há percentual. A barra usa a mesma escala e a mesma cor para todos os partidos.
- **Total menor que o número de cadeiras.** Acontece com cadeira vaga e com pessoa que a fonte ainda não lista.

## O que o site tem de cada casa

A página das casas mostra, para cada casa legislativa, quais dados o site tem e de que anos (ADR-0191).

- **Casa.** É o órgão da fonte de cada registro, como no catálogo de fontes. Registro do TSE ou da CGU não conta para casa nenhuma.
- **Anos.** O primeiro e o último ano com registro em algum perfil. Não quer dizer que todos os anos do meio estejam completos.
- **Sem registro.** O site não tem o dado. A casa pode não publicar, publicar num formato que o site não lê ou recusar a coleta.
- **Comissões e frentes.** A fonte não data esses registros, e a tabela só diz que há registro.

## Quem me representa

A página `Quem me representa` mostra quem exerce cargo eletivo hoje por um município ou por um estado (ADR-0185).

- **Quem entra.** Quem a fonte de cada casa ou governo dá como em exercício. O eleito que ainda não tomou posse fica na lista dos eleitos.
- **Senadores e deputados.** São eleitos pelo estado inteiro. A página de um município traz os do estado dele.
- **Prefeito e vereadores.** Só nos municípios que o site cobre: São Paulo, Campinas, Caraguatatuba e Paulínia.
- **Distrito Federal.** Não se divide em municípios (Constituição, art. 32). O governo e a Câmara Legislativa cuidam também do que cabe a uma prefeitura e a uma câmara municipal.
- **Cargo sem ninguém.** A página diz que não tem registro. No governo, diz também quem saiu por último e a situação que está no perfil.
- **Ordem.** Alfabética, em cada cargo.
- **Lista de municípios.** É a das emendas: municípios que receberam emenda individual desde o orçamento de 2019.

## História dos partidos

A página `História dos partidos` mostra de onde veio cada partido registrado no TSE (ADR-0181). Cada partido tem a sua página, em `/partidos/{sigla}`.

- **Fonte.** As relações de partidos e de federações do TSE. O TSE recusa o coletor do projeto. Por isso, a tabela é transcrita à mão da cópia arquivada, e a página mostra o endereço e a data da cópia.
- **O que entra.** Registro, número, fusão, incorporação, mudança de nome ou de sigla e federação, com a data e o processo.
- **Frases.** São modelos fixos, preenchidos com os nomes da relação. O site não escreve resumo da história nem do que o partido defende, e não usa rótulo de esquerda, centro ou direita. Para isso, a página leva ao estatuto, no TSE.
- **Começo.** A relação do TSE de fusões, incorporações e mudanças de nome começa na Lei 9.096/1995. O que veio antes não aparece.
- **Partido que entrou em outro.** A história dele aparece na do partido que ficou, marcada como história de um partido que depois entrou neste.
- **Sigla repetida.** O PL e o PSD citados em 2003 não são os de hoje. Cada um tem história própria.
- **Em exercício, neste site.** Conta quem exerce cargo hoje nas casas e nos governos que o site acompanha, com o partido atual. Não é o total de eleitos do partido no país.
- **Patriota.** A relação data a sigla PATRIOTA de 28/03/2019, e uma nota da mesma página fala em 26/03/2019. O site usa a data da relação. Na incorporação do PRP, a relação escreve o nome antigo, PEN. O site escreve Patriota, que já era o nome desde 26/04/2018.

## Lado a lado

A página `Lado a lado` põe dois parlamentares da mesma casa com os mesmos blocos do perfil (ADR-0036). Não há nota, diferença calculada nem destaque de valor maior ou menor.

O bloco `Votos nas mesmas votações` junta os votos das duas pessoas pela casa e pelo identificador da votação (ADR-0149).

- **Quais votações entram.** Só aquelas em que as duas pessoas têm registro na fonte. A falta de registro não quer dizer ausência.
- **O registro.** Sai como a casa escreve. A sigla do Senado vem com o nome por extenso.
- **Mesmo voto e votos diferentes.** O filtro compara só votos abertos: sim, não, favorável, contrário, abstenção, voto em branco e obstrução. Obstrução e voto contrário contam como diferentes.
- **O que fica fora da comparação.** Ausência, licença, presidência da sessão, voto secreto, voto em separado e registro vazio. Essas votações aparecem na lista completa.
- **Sem percentual.** O site não calcula índice de concordância entre pessoas.

## Balanço do mandato

A página `Balanço do mandato` junta os votos, os projetos, as despesas e as emendas de um mandato de parlamentar (ADR-0184). O perfil leva ao mandato mais recente.

- **Datas.** São as da fonte. Se a pessoa saiu e voltou na mesma legislatura, é um mandato só.
- **Votos e projetos.** Entram pela data da votação e pela data de apresentação.
- **Despesas.** Entram pelo mês.
- **Participação em votações.** A contagem é por ano. O ano em que o mandato troca entra inteiro no que cobre a maior parte dele, e a página avisa.
- **Emendas.** O orçamento de um ano é votado no fim do ano anterior (ADCT, art. 35, § 2º, III). Por isso a emenda ao orçamento de 2023 está no mandato que terminou em janeiro de 2023.
- **Projetos que viraram lei.** São os apresentados no mandato. A lista não tem total por pessoa, e cada linha diz quantos são os autores.
- **O que falta.** Registro com data fora de todos os mandatos fica só no perfil. Nas assembleias e nas câmaras municipais, a página não separa o voto no texto principal nem o projeto que virou lei.
- **Quem fica fora.** Presidente, governadores, prefeitos e vices, e quem ainda não tomou posse.
- **Sem nota.** O site não calcula média nem compara o mandato com o de outra pessoa.

## Acompanhados

A página `Acompanhados` junta as pessoas que o visitante escolheu (ADR-0162). A lista fica no navegador dele, e o site não a recebe.
Novo é o registro que passou do total que havia quando o visitante começou a acompanhar ou marcou como visto. A conta usa o total de cada bloco, e não a data: a fonte pode publicar hoje um registro antigo.

## Lista em CSV

O botão `Baixar em CSV` leva para uma planilha a lista filtrada na tela, inteira (ADR-0153). O arquivo é montado no navegador, com os mesmos dados da página.

- **Formato.** Ponto e vírgula entre as colunas, vírgula decimal e UTF-8. Os CSV da página de dados abertos usam vírgula entre as colunas.
- **Origem de cada linha.** Nos registros do perfil e nos votos de uma votação: a fonte, o endereço na fonte e a data de captura. Nas listas de votações: o endereço da página da votação, que traz os três. No fornecedor, cada linha é a soma de uma pessoa em uma casa e em um ano: leva o endereço e a data do registro capturado por último e o endereço da página com todos.
- **O que muda de forma.** O CNPJ sai com a pontuação, para a planilha não cortar o zero da frente. A data com hora perde o `T`. O texto que começa com `=`, `+`, `-` ou `@` ganha um apóstrofo, para a planilha não o ler como fórmula.
- **O que a planilha pode mudar sozinha.** Um documento `00123` vira 123, e `12/2025` vira data. Para o valor exato, importe a coluna como texto.

## Orientação de voto

- **Partido.** A orientação vale quando a sigla da bancada é a sigla do partido do parlamentar na data do voto. Também vale quando a bancada é uma federação (`Fdr PT-PCdoB-PV`) e o partido está no nome da federação. Comparação sem acento e sem diferença de maiúsculas. Rótulo truncado pela fonte (`Solidaried`) vale como prefixo de ao menos 6 letras. Apelidos fixos: `Progressistas` = `PP`, `PROGRES` = `PP`, `Podemos` = `PODE`, `Republica` = `REPUBLICANOS`, `União Brasil` = `UNIÃO`.
- **Bloco (ADR-0146).** Desde 2023, muitos partidos da Câmara orientam em bloco, e a fonte trunca o nome dele (`Bl UniPpPsd...`). Os partidos vêm de outro serviço da Câmara, com a data de entrada e de saída de cada um. A orientação do bloco vale para os partidos dele na data da votação, quando o partido não tem orientação própria nem de federação. O perfil mostra o nome do bloco ao lado da orientação.
- **Quando o bloco não resolve.** O rótulo precisa combinar com um só bloco da data. A federação só recebe a orientação do bloco se o rótulo a cita. Por isso, PSDB e Cidadania ficam sem orientação em boa parte de 2025 e 2026. Se a fonte lista o bloco sem dizer a orientação, ela fica vazia, como na metade dos votos de 2025.
- **Governo.** Bancada `Governo` ou `GOV.` (grafia usada pela Câmara de 2019 a 2022, ADR-0139). No Senado, quando `/votacao` traz `sequencialVotacao` nulo, a ligação com `/plenario/votacao/orientacaoBancada` usa data e placar Sim/Não apenas quando a correspondência é única nos dois lados; meses sem registro na API oficial (como março a setembro de 2020) seguem sem orientação.
- O campo `orientacao_partido_bancada` guarda o rótulo da bancada usada, como a fonte escreve. Na tela, `Bl` sai como "Bloco", e `Fdr`, como "Federação".

## Despesas

### Câmara (CEAP)

- Fonte: arquivo anual `Ano-{ano}.json.zip`.
- Valor: `valorLiquido` (valor do documento menos glosa), sem o sinal. O sinal da fonte não separa gasto de devolução: ele já veio dos dois jeitos para o mesmo documento (ADR-0157).
- Mês e ano: campos `mes` e `ano` da fonte.
- Categoria: campo `descricao` da fonte, sem alteração.
- Registros sem `idDeputado` (gastos de liderança) ficam fora dos perfis.
- O valor negativo só existe nas passagens que a Câmara emite (`SIGEPA` e `RPA`). É o bilhete devolvido, e entra na soma. O total é líquido.
- O arquivo de ano fechado renova uma vez por semana. O que chega com menos registros que a cópia anterior é recusado.
- Todo registro do arquivo conta, também o que se repete. É assim que o portal da Câmara soma: a passagem de dois trechos, por exemplo, pode vir em duas linhas quase iguais (ADR-0157).
- Conferência: a soma do ano foi comparada com o total da cota na página do deputado no portal da Câmara. É igual, até o centavo, em 148 de 150 pares sorteados de deputado e ano, entre 2020 e 2026. O portal não mostra todos os meses: em 2019, vai de fevereiro a novembro, e em 2023, começa em fevereiro, com a nova legislatura. Ele também pode omitir o mês em que o deputado estava de licença ou fora do mandato. A passagem devolvida nesse mês entra na soma do site e deixa o total do portal maior. A cada publicação, o ETL compara mais oito meses sorteados (ADR-0158).

### Senado (CEAPS)

- Fonte: CSV anual `despesa_ceaps_{ano}.csv`.
- Valor: `VALOR_REEMBOLSADO`.
- Categoria: `TIPO_DESPESA`.
- Junção com o senador: nome da coluna `SENADOR` igual ao `NomeParlamentar` da lista atual, depois de tirar acentos, padronizar maiúsculas e espaços.
- Nome sem correspondência na lista atual (ex-senador ou suplente fora de exercício) fica fora dos perfis. A contagem aparece em `_meta/senado.json`.
- Deduplicação: linhas idênticas em todas as colunas contam uma vez.
- A fonte não publica URL do documento fiscal.

### Câmara municipal (piloto, portal da transparência)

- Fonte: API interna do portal da transparência da câmara, por vereador e ano.
- Categorias: `Combustível` e `Material de escritório` (`custo_total` de cada lançamento), `Hospedagem` e `Passagens` (`valor_hospedagem` e `valor_passagens` de cada viagem).
- Ponte com o SAPL: campo `idSAPL` da lista de vereadores do portal.
- A fonte não publica fornecedor, CNPJ nem documento fiscal. Esses campos ficam `null`.
- Reprografia e correspondência vêm só em quantidade, sem valor, e ficam fora.
- Não há verba de gabinete nem ressarcimento na fonte. O total não é comparável com a cota parlamentar federal.

### Câmara Municipal de Caraguatatuba (ADR-0057)

- Fonte: `execucao/diarias/diarias` da API do Portal da Transparência do município, entidade Câmara, por ano.
- Categoria única: `Diária`. Valor e data de concessão como a fonte registra. Sem a data de concessão, vale a do empenho e, sem ela, a da saída.
- `documento_numero` traz o número do empenho. `descricao` traz destino e motivo, como a fonte registra, sem telefone, e-mail nem CPF. Campo vazio ou só com traço fica fora.
- A fonte identifica o beneficiário só pelo nome. Entra a diária cujo beneficiário tem o nome civil do vereador e cuja data cai num mandato dele. Com o cargo "vereador" ou "presidente" na fonte, vale também o nome civil seguido de mais sobrenomes.
- Diária de servidor não é lida nem guardada.
- A fonte não publica fornecedor, CNPJ nem documento fiscal. Não há outra despesa por vereador com fonte validada.

### Assembleias com total por categoria

- ALRS e ALES não publicam fornecedor nem nota. Cada linha é um total por categoria (ALRS) ou por produto (ALES) em um mês, sem CNPJ. Não é uma nota fiscal, e o total do deputado é a soma dessas linhas.
- ALES: o valor é o solicitado pelo gabinete.
- ALEPE: documento com total e sem nota entra como uma linha, na categoria "Sem detalhamento na fonte".
- ALBA: a lista da verba indenizatória traz o lançamento com número da nota, categoria e valor, sem fornecedor. O fornecedor fica no detalhe do lançamento, que o projeto não coleta; a despesa publicada aponta para esse detalhe. A competência dá o ano e o mês, e a data fica vazia.
- ALAP (`alap-ceap`): a CEAP do portal de transparência entra por gabinete, mês e subelemento, com fornecedor, CNPJ quando a fonte traz 14 dígitos, número de documento e valor. A competência dá o ano e o mês; a data fica vazia. Gabinetes sem perfil em exercício ficam fora.
- CLDF: os arquivos de verbas indenizatórias do CKAN não entram. Os formatos de data misturam dia e mês, número serial de planilha e texto; em 2026, 112 datas têm dia e mês indistinguíveis. O projeto não adivinha a data.

### Minimização

- CPF de fornecedor pessoa física é descartado. Só CNPJ (14 dígitos) é publicado.
- O CPF no nome do fornecedor (caso do MEI) é removido, também quando a fonte o corta ou tira o zero da frente: sai a sequência de 9 a 13 dígitos e, no fim do nome, a de 7 ou 8.
- O número do documento que é um CPF não é publicado. No aluguel e na diária, a fonte às vezes põe ali o CPF de quem recebeu. O número que por acaso tem dígitos de CPF também sai.
- Nome de passageiro é descartado.

### Página do fornecedor

A página junta, por empresa, as despesas com CNPJ que já estão nos perfis (ADR-0156). Não há coleta separada.

- **Quem é o fornecedor.** A empresa, pela raiz do CNPJ: os oito primeiros dígitos, iguais na matriz e nas filiais. Empresas do mesmo grupo com raízes diferentes têm páginas separadas.
- **Nome.** É a grafia mais frequente na fonte, que pode ser a razão social ou a marca. A companhia aérea Latam, por exemplo, aparece como "TAM". Para o nome oficial, a página abre o cadastro da Receita Federal com o CNPJ preenchido. Às vezes a fonte escreve a despesa no lugar da empresa: o auxílio-moradia dos deputados federais traz o CNPJ da própria Câmara, com o nome "COMPLEMENTAÇÃO DO AUXÍLIO-MORADIA".
- **Outras grafias.** Entram na página e na busca as que trazem alguma palavra nova, foram registradas por mais de uma pessoa e passam de um registro a cada 500. São até três. Na conta de telefone, é comum a fonte trazer o titular da linha no lugar da empresa, e por isso a grafia de uma pessoa só fica fora.
- **Busca.** Lê o nome, as outras grafias e o CNPJ, com ou sem pontuação. Primeiro vêm as empresas com a palavra inteira, depois as com palavra que começa assim. O meio da palavra não conta.
- **Casas.** Só as que publicam o CNPJ de quem recebeu. A página de busca diz quais são, desde quando e a data da captura.
- **Soma.** Junta os valores que cada casa publica, com os estornos. Cobre só quem tem perfil no site: não é o total que a casa gastou com a empresa.
- **Registro.** A despesa é da cota ou da verba do mandato. Registrar despesa não quer dizer que a pessoa pagou do próprio bolso.
- **Ordem.** Pessoas em ordem alfabética. O site não lista os fornecedores com mais despesas nem quem mais gastou.
- **O que fica fora.** Despesa sem CNPJ, CNPJ com dígito verificador errado e a raiz `00000000`. A Câmara usa essa raiz para ramal, celular funcional e correio, e a ALESP, para empresa estrangeira sem CNPJ. Esses registros continuam no perfil. A despesa de campanha também não entra: o perfil traz só os até 10 maiores fornecedores de cada candidatura.

## Proposições

A proposição que foi a voto diz quantas votações nominais teve na casa e leva a elas (ADR-0155). Vale nas casas em que a votação leva ao identificador da matéria: Câmara, Senado, ALEAC, ALEAM, ALEP, ALEPA, ALEPI, ALERO, ALESC, ALESP, ALPB, ALRN, ALRS e piloto municipal.

- **Câmara.** Arquivos `proposicoesAutores` dos anos da legislatura, filtrados pelo deputado. Tipo, número, ano, ementa, situação e link vêm de `proposicoes`. Temas vêm de `proposicoesTemas`. O campo `ordem_assinatura` e o campo `proponente` vêm da fonte.
- **Senado.** `/processo?codigoParlamentarAutor={codigo}`, filtrado por apresentação a partir do início da cobertura (2019-02-01, início da 56ª legislatura). A listagem não traz temas. Eles vêm das consultas por classe (ADR-0154). Requerimento e indicação não têm classe na fonte.
- **ALECE.** Listagens HTML paginadas da 31ª legislatura (2023–2026). Tipos: projeto de lei (PL), indicação (PI), decreto legislativo (PDL), lei complementar (PLC), emenda constitucional (PEC) e resolução (PR). O autor vem pelo nome: o parlamentar ou, sem deputado com ele, o completo da página oficial, se a primeira e a última palavra forem as mesmas e só uma pessoa servir (ADR-0116). A data de entrada que cai em outro ano que não o do número, antes da legislatura ou depois da captura não é publicada. Sequência de 11 dígitos na ementa (CPF) é removida.
- **ALESC.** Portal e-Legis paginado por iniciativa parlamentar. Cobre a 20ª legislatura, a partir de 2023-02-01. O que é anterior fica fora. Autoria e proponente vêm da listagem; o slug da iniciativa no portal pode ser o apelido ou o título parlamentar.
- **ALBA.** API pública do NoPaper, por ano, de 2022 em diante. Entram todos os tipos com autor ou coautor deputado em exercício. O autor vem pelo nome civil, ligado ao nome civil do perfil, sem a marca "(INATIVO)" que a fonte põe no fim do nome. O primeiro autor é o proponente. Sequência de 11 dígitos na ementa (CPF) é removida.
- **ALESE.** Consulta de produção legislativa do sistema da casa (`consulta-producao.aspx`), por autor e por tipo, a partir dos pares que a ficha do parlamentar lista. Entram as proposições com data de apresentação de 2022 em diante; sem data, vale o ano do título. Tipo, número, ano, ementa, data e situação vêm da listagem. O projeto não distingue autor de coautor nessa listagem, e os temas ficam vazios. Telefone, e-mail e sequência de 11 dígitos na ementa são removidos.
- **Assembleias em SAPL (ADR-0045 e ADR-0120).** ALEAC, ALEAL, ALEAM, ALEPI, ALERO, ALERR, ALETO e ALPB. `materia/materialegislativa?autores={autor}&ano={ano}`, por ano da legislatura até o corrente, com todas as páginas. O `autor` vem de `base/autor`, pelo `object_id` do deputado e pelo tipo "Parlamentar": a comissão e a frente parlamentar de mesmo número ficam fora. Entram todos os tipos de matéria. Situação: `resultado` da fonte, ou "Em tramitação" e "Tramitação encerrada" pelo campo `em_tramitacao`. Temas ficam vazios. As páginas de cada ano renovam juntas, e a matéria repetida em duas páginas entra uma vez.
- **Câmara municipal (piloto).** `materia/materialegislativa?autores={autor}&ano={ano}` do SAPL, por ano da legislatura vigente. O `autor` vem de `base/autor`, pelo `object_id` do parlamentar e pelo tipo "Parlamentar" (ADR-0120). Entram todos os tipos de matéria, inclusive indicações e requerimentos. Situação: `resultado` da fonte, ou "Em tramitação" e "Tramitação encerrada" pelo campo `em_tramitacao`. Temas ficam vazios: a fonte não classifica. As páginas de cada lista renovam juntas, e a matéria repetida em duas páginas entra uma vez (ADR-0067).
- **Câmara Municipal de São Paulo (ADR-0027 e ADR-0067).** Listas de autoria do serviço da câmara, por vereador: leis aprovadas, projetos vetados e projetos em tramitação, de 2022 em diante. Ementa e data vêm da lista anual de projetos. Situação: a lei com número e data de publicação, o tipo de veto, ou "Em tramitação". O projeto da lista de tramitação que a lista anual registra como norma sai com a norma, como "Decreto nº 90/2024, de 2024-10-29". O projeto encerrado sem virar norma fica fora: o serviço não informa o autor dele.
- **Câmara Municipal de Caraguatatuba (ADR-0057).** Pesquisa de matérias do sistema legislativo (SAGL), por código de autor e ano de mandato desde 2022. Entram todos os tipos, com tipo, número, ano, ementa, data de apresentação e link do texto integral. A pesquisa não separa autor de coautor: `proponente` fica `null`. A situação fica `null`: a Câmara não mantém o campo de tramitação, e o site não publica um "em tramitação" que a fonte não sustenta. Telefone, e-mail e CPF são removidos da ementa.

## Até onde foi o projeto

A casa descreve a situação de cada projeto com termos próprios. O filtro `Até onde foi` junta esses termos em seis grupos, na Câmara e no Senado (ADR-0183).

**A classificação é do site.** Ela lê só o que a casa publica. A situação oficial continua na linha, ao lado.

| Na tela | O que é | Exemplos na fonte |
|---|---|---|
| Virou lei ou outra norma | Lei, lei complementar, emenda à Constituição, decreto legislativo ou resolução | "Transformado em Norma Jurídica" |
| Enviado à outra casa | A casa aprovou e mandou para a outra | "Aguardando Apreciação pelo Senado Federal", "Remetida à Câmara dos Deputados" |
| Vetado | O presidente da República vetou o texto todo | "Vetado totalmente", "Vetada" |
| Em tramitação | Ainda anda na casa | "Aguardando Parecer", "Matéria com a relatoria" |
| Apensado a outro projeto | Anda junto com outro, de assunto igual ou parecido | "Tramitando em Conjunto" |
| Arquivado, rejeitado ou retirado | Parou. Entram também o prejudicado e o devolvido ao autor | "Arquivada", "Retirado pelo(a) Autor(a)", "Prejudicada" |

- **O que entra.** Só o que pode virar norma: projeto de lei, de lei complementar, de decreto legislativo e de resolução, e proposta de emenda à Constituição. Requerimento, emenda e parecer ficam fora do filtro.
- **Vários autores.** Um projeto pode ter dezenas de autores. A linha diz quantos são. Na Câmara, ela diz também quando a pessoa só assinou em apoio.
- **Sem total por pessoa.** O site não conta quantos projetos de cada um viraram lei.
- **Projeto arquivado.** O texto dele pode ter entrado em outro projeto que virou lei. A fonte não diz.
- **Nome da norma.** Só aparece quando a fonte diz. O Senado tem um campo para isso. Na Câmara, o nome está no despacho, e some quando a casa registra um despacho mais novo.
- **Atraso.** O destino é o da última coleta, e uma casa pode demorar a registrar o que aconteceu na outra.
- **As outras casas.** As assembleias e as câmaras municipais ficam sem o filtro. A situação delas aparece como a fonte escreve.

## Emendas parlamentares (ADR-0030)

- Fonte: `EmendasParlamentares.csv`, no ZIP único `download-de-dados/emendas-parlamentares/UNICO` do Portal da Transparência. Sem chave.
- Entram as emendas individuais de deputados federais e senadores, dos orçamentos a partir de 2019: transferência com finalidade definida e transferência especial.
- Emendas de bancada, de comissão e de relator ficam fora desta conta. A fonte não as atribui a um parlamentar. As de bancada e o apoio às de comissão e de relator têm páginas próprias, descritas abaixo.
- Valores como a fonte publica, por emenda: empenhado, liquidado, pago e restos a pagar inscritos, cancelados e pagos. O perfil soma cada campo por ano do orçamento. Um campo nunca é somado a outro.
- Localidade de aplicação como na fonte: município com UF, estado com "(UF)", "Nacional" ou "MÚLTIPLO".
- Vínculo com o perfil: pelo código do autor na fonte. O código liga ao deputado ou senador cujo nome parlamentar é um dos nomes do autor na fonte, sem acento e sem pontuação, desde que o perfil tenha mandato federal em pelo menos um dos anos de orçamento das emendas do código (ADR-0140). Sem perfil com esse nome, valem, nesta ordem, o nome de urna de uma candidatura do perfil, o nome civil que a Câmara ou o Senado publica e o nome sem título (ADR-0052).
- Código com mais de um perfil possível só entra se um único deles teve mandato federal em todos os anos de orçamento das emendas do código. Senão, fica fora.
- Quando o nome do autor na linha difere do nome mais frequente do código, a emenda mostra o texto da fonte como "Autor na fonte". É o caso da emenda de ex-parlamentar indicada por outro.
- Convênios não entram.

### Emendas por lugar

As páginas de município, de governo de estado e de emenda dizem quem recebeu o dinheiro (ADR-0159). Usam `EmendasParlamentares_PorFavorecido.csv`, do mesmo ZIP: um registro por mês, emenda e recebedor.

- **Lugar.** Vem de quem recebeu, pela natureza jurídica do CNPJ, e não da localidade da emenda, que muitas vezes é "MÚLTIPLO". Prefeitura, fundo e órgão municipal vão para o município. Governo, fundo e órgão estadual, para o governo do estado.
- **Entidade.** Associação, fundação privada, organização religiosa ou social, serviço social autônomo, entidade sindical e consórcio público vão para o município da sede, com a marca de entidade. Podem atuar em outro lugar.
- **Sem lugar.** Empresa, cooperativa, órgão federal e organização internacional aparecem só na página da emenda. A sede de quem vendeu não é onde o dinheiro foi aplicado.
- **Soma parcial até 2024.** Nos orçamentos de 2019 a 2024, a maior parte do dinheiro da saúde saiu em nome do Banco do Brasil. A fonte não diz para qual município ou estado foi, e o site não estima. A página da busca mostra essa parte, orçamento por orçamento.
- **Valor recebido.** É a soma dos pagamentos da emenda a cada CNPJ, com as devoluções. Costuma ser igual ao pago mais os restos a pagar pagos. Quando não é, a página da emenda diz: são dois arquivos da fonte.
- **Ano.** É o do orçamento da emenda. O pagamento pode sair em anos seguintes, e a página traz o mês do último.
- **Pessoa física.** Pessoa, empresário individual e produtor rural entram só na contagem e na soma da emenda, sem nome. Quem a fonte não identifica por CNPJ entra só na soma.
- **Nome do município.** Em 27 casos, a fonte usa um nome que não é o da lista do IBGE, como "EMBU" para Embu das Artes. O site mostra o do IBGE e diz o da fonte.
- **Ordem.** Alfabética, de lugar e de quem propôs. O site não lista quem mais recebeu nem quem mais destinou.
- **Arquivo incompleto.** O ZIP que vem com menos emendas ou menos recebedores que o anterior é recusado, e o site segue com a cópia que tem.
- **O que fica fora.** Desta lista, as emendas de bancada, de comissão e de relator, descritas abaixo. Do site, os orçamentos anteriores a 2019.

### Emendas de comissão e de relator

A emenda de comissão é de uma comissão da Câmara, do Senado ou do Congresso. A de relator é do relator-geral do Orçamento. Nenhuma tem um parlamentar como autor. O Congresso Nacional informa quais parlamentares apoiaram cada empenho, e o Portal da Transparência publica (ADR-0186).

- **Fonte.** `apoiamento-emendas-parlamentares-documentos/{ano}`, um arquivo por orçamento, de 2020 em diante. Segundo o Portal, os dados seguem o plano de trabalho homologado pelo STF na ADPF 854.
- **Onde aparece.** Numa página da pessoa que apoiou e numa página do município ou do governo de estado que recebe. O perfil traz a contagem e o link.
- **Apoiar não é ser autor.** O site não junta estes empenhos às emendas individuais, nem nas contagens nem nas somas.
- **Até 2023, o apoio é posterior.** Nos orçamentos de 2020 a 2023, o parlamentar informa ao Congresso que a emenda conta com o seu apoio "para a continuidade da execução". Isso foi feito em 2025 e 2026, também por quem não tinha mandato no ano do orçamento. Não diz quem indicou o dinheiro, que pode ter sido pago antes. O site mostra esses anos à parte e não os soma aos de 2024 em diante.
- **Um empenho pode ter vários apoiadores.** A fonte não divide o valor entre eles. O site separa o que foi pago só com o apoio da pessoa do que foi pago com outros apoiadores. O segundo valor é o do empenho inteiro e se repete na página de cada um. Somar pessoas conta o mesmo dinheiro mais de uma vez.
- **Apoio retirado.** Alguns apoios foram retirados depois. O empenho continua na lista, com o aviso, e fica fora da contagem e das somas da pessoa.
- **Valores.** Empenhado, cancelado e pago como na fonte. O cancelado não é descontado, porque em parte dos empenhos ele é maior que o empenhado. O pago inclui os restos a pagar.
- **Ano.** É o do orçamento. O dia em que o apoio foi informado pode ser anos depois.
- **Lugar.** A mesma regra das emendas individuais: a natureza jurídica do CNPJ de quem recebe.
- **Vínculo com o perfil.** Pelo código do autor que a fonte usa nas emendas individuais. Sem ele, pelo nome, com mandato federal. Quem não tem perfil aparece com o nome da fonte.
- **Nome da comissão.** Por extenso quando o site conhece o código. Nas outras, como na fonte, que abrevia.
- **Arquivo recusado.** Sem o CSV, com coluna trocada, com emenda de outro orçamento ou com menos empenhos que a cópia anterior: o site segue com a cópia.
- **O que falta.** Nem toda emenda tem apoio informado. Nas de relator, falta a maior parte do valor. Emenda de bancada estadual não está neste arquivo.

### Emendas de bancada

A emenda de bancada estadual é dos deputados e senadores de um estado em conjunto. A Lei Complementar 210/2024, nos artigos 2º e 3º, a reserva a projetos e ações estruturantes do estado, sem dividir entre os parlamentares (ADR-0187).

- **Fonte.** Os mesmos arquivos das emendas individuais, do mesmo ZIP, dos orçamentos de 2019 em diante.
- **Onde aparece.** Numa lista própria do município ou do governo de estado que recebeu, na página de cada emenda e na página dos três tipos, em `/emendas/coletivas`.
- **Sem parlamentar.** O site não liga a emenda a ninguém da bancada, e ela não entra em perfil.
- **Fora das contagens individuais.** Emendas, autores e somas da lista individual não a incluem. A página da busca mede a parte sem lugar só nas individuais.
- **Lugar e recebedor.** A mesma regra das emendas individuais.
- **Nome da bancada.** A fonte escreve sem acento. O site usa o nome do estado, pelo código do autor.

A página dos três tipos soma, por orçamento, o que a fonte publica para as emendas de bancada, de comissão e de relator.

- **Valores.** Empenhado, pago e restos a pagar pagos, cada um na sua coluna. Um campo nunca é somado a outro.
- **Emendas.** São os códigos de emenda diferentes. Linha sem código soma o valor e não entra na contagem.
- **Sem autor.** Em 2019 e 2020, parte das linhas de bancada vem sem código de autor e de emenda. Entra no total como "Bancada não informada na fonte" e não aparece em lugar nenhum.
- **Ordem.** Alfabética, pelo nome do estado ou da comissão. O site não lista quem teve mais.

## Discursos

- **Câmara.** `/deputados/{id}/discursos`. Publica tipo, data, fase, sumário oficial e link do texto quando a fonte informa.
- **Senado.** `/senador/{codigo}/discursos`. Publica tipo de uso da palavra, data, resumo oficial e link do texto.
- **Câmara municipal (piloto).** `sessao/oradorexpediente` e `sessao/orador` do SAPL. A fonte registra só a ordem de fala e a hora: tipo ("Orador do Expediente" ou "Orador das Explicações Pessoais"), data e hora da sessão e observação. Não há texto nem resumo.
- Entidades HTML do texto oficial (`&nbsp;`) viram caractere comum. O conteúdo não muda.

### Discursos sobre a matéria

A página de uma votação da Câmara ou do Senado mostra discursos do mesmo dia sobre a matéria, separados pelo voto de quem falou (ADR-0189).

- **Ligação.** A fonte não diz a qual votação um discurso pertence. O site liga quando o resumo oficial cita a matéria com tipo, número e ano, como "PEC 45/2019" ou "Projeto de Lei nº 1, de 2026", e o discurso é do dia da votação.
- **Matéria da votação.** Em "REQ 1/2026 => PL 2/2026", vale o que vem depois da seta.
- **O que o resumo não diz.** Uma fala pode ser sobre outra votação da mesma matéria no mesmo dia, como a de um destaque ou de um requerimento.
- **O que fica fora.** Discurso sem resumo, resumo que não cita o número, sessão que passa da meia-noite e a fala de quem preside.
- **Grupos.** Sim, Não e os demais, em ordem alfabética dentro de cada um. O voto é o da votação da página.
- **Texto.** O resumo é o da casa, sem corte e sem comentário do site.

## Eventos e presença em eventos

- **Câmara.** Eventos com presença registrada em `eventosPresencaDeputados`, com tipo, situação e descrição de `eventos` e órgão de `eventosOrgaos`.
- A lista da fonte traz só presentes. O projeto não calcula taxa de presença em evento.
- **Senado.** Sem fonte equivalente na POC: "sem registro na fonte".
- **ALESP (ADR-0100 e ADR-0111).** Duas fontes no mesmo bloco. Nas comissões, a fonte lista só quem esteve presente. No plenário, a lista de cada deputado e mês traz a situação em cada sessão: "Presente" vira `registrada`; "Justificada", `ausencia_justificada`; "Não Justificada", `falta`; e "Ausência em Sessão Extraordinária", `ausencia`, porque a fonte não diz se foi justificada. Na contagem por tipo do perfil, cada ausência conta à parte da presença registrada. O tipo "Reunião" é a sessão que não abriu por número insuficiente de presentes, e a lista registra quem estava nela. Ficam fora a sessão não deliberativa, em que a lista não registra ninguém, e as situações de licença, afastamento para outro cargo, missão e trabalho da Casa fora do plenário. O projeto não publica o motivo da licença e não calcula taxa de presença.
- **ALESC.** Presença em sessão plenária ordinária, pela página de presença de cada sessão no e-Legis. A fonte lista os deputados da sessão como "Presente" ou "Ausência justificada", e as duas situações entram: `registrada` e `ausencia_justificada`. Na contagem por tipo do perfil, a ausência justificada conta à parte. A sessão extraordinária não tem presença publicada e fica fora. O projeto não calcula taxa de presença.
- **ALBA.** Presença em sessão plenária, pela página de presença de cada sessão no NoPaper. A fonte lista os deputados da sessão como "Presente", "Falta Justificada" ou "Falta", e as três situações entram: `registrada`, `ausencia_justificada` e `falta`. Na contagem por tipo do perfil, a ausência justificada e a falta contam à parte da presença registrada. A situação "Licenciado" fica fora por indicar afastamento temporário do mandato e não comparecimento à sessão. O projeto não calcula taxa de presença.
- **Câmara municipal (piloto).** Presença em sessão plenária de `sessao/sessaoplenariapresenca` do SAPL, nas sessões da legislatura vigente já realizadas. Tipo, número e data vêm de `sessao/sessaoplenaria`. A fonte lista só presentes. O projeto não calcula taxa de presença.
- **Câmara Municipal de Caraguatatuba (ADR-0057).** Lista de presença de cada sessão, do portal da Câmara, em 2025 e 2026. A fonte marca cada vereador com `P`, `FJ`, `F` ou `L`. Entram `registrada`, `ausencia_justificada` e `falta`. Licença (`L`) não vira evento. Tipo, número e data da sessão vêm da listagem das listas. Lista sem marcação e sessão futura ficam fora. O endereço de origem de cada registro é a lista da sessão em PDF. Na contagem por tipo do perfil, a ausência justificada e a falta contam à parte.

## Órgãos e frentes

- **Câmara.** `orgaosDeputados-L{legislatura}` de cada legislatura coberta (cargo, início e fim) e `/deputados/{id}/frentes` filtrado pelas legislaturas cobertas. O cargo que vem igual no arquivo de duas legislaturas (mesmo órgão, cargo, início e fim) entra uma vez (ADR-0068).
- **Senado.** `/senador/{codigo}/comissoes`, com participação ativa em algum momento desde o início da cobertura (2019-02-01).
- **ALMT.** Composição da Mesa Diretora por sessão legislativa da 20ª Legislatura (2023 a 2026), com cargos institucionais (Presidente, Vice-Presidentes e Secretários) e o período de cada sessão escrito na página. Sem ele, o cargo sai sem data (ADR-0119).
- **ALEMS.** Composição da Mesa Diretora da 12ª Legislatura (2023–2027), com cargos institucionais (Presidente, Vice-Presidentes e Secretários) e o período que a página escreve. Sem ele, o cargo sai sem data (ADR-0119).
- **ALEMA (ADR-0119).** Mesa Diretora de cada sessão legislativa da 20ª Legislatura, pela API pública do sistema legislativo, com o período da sessão. Quem ficou no mesmo cargo em duas sessões sai em duas linhas.
- **ALESE (ADR-0119).** Mesa Diretora com o período do biênio de cada coluna da página.
- **ALRS (ADR-0119).** Comissões do perfil do deputado, sem data e com o papel "Membro". A participação em comissão encerrada sai como "Membro (comissão encerrada)".
- **ALPB.** Composição da Mesa Diretora nas sessões legislativas da 20ª Legislatura (2023–2027) via SAPL, com cargos institucionais (Presidente, Vice-Presidentes, Secretários e Corregedores).
- **ALEAM.** Composição da Mesa Diretora nas sessões legislativas da 20ª Legislatura (2023–2027) via SAPL, com cargos institucionais (Presidente, Vice-Presidentes, Secretários, Ouvidor e Corregedor).
- **ALEAL.** Composição da Mesa Diretora nas sessões legislativas da 20ª Legislatura (2023–2027) via SAPL, com cargos institucionais (Presidente, Vice-Presidentes, Secretários e Suplentes).
- **ALERO.** Composição da Mesa Diretora nas sessões legislativas da 11ª Legislatura (2023–2027) via SAPL, com cargos institucionais (Presidente, Vice-Presidentes e Secretários).
- **ALEPI.** Composição da Mesa Diretora nas sessões legislativas da 20ª Legislatura (2023–2027) via SAPL, com cargos institucionais (Presidente, Vice-Presidentes e Secretários).
- **Mesa nas casas em SAPL (ADR-0106).** As datas do cargo são as da Mesa. Quando a Mesa vem sem data, valem as da sessão legislativa a que a fonte a liga. Sem nenhuma das duas, o cargo sai sem data.
- **Data só da fonte (ADR-0119).** A data de Mesa e de comissão vem da fonte, em todas as casas. Sem ela, o registro sai sem data, e o site trata a participação como atual. É o caso da composição atual das comissões de ALBA, ALECE, ALEGO, ALEP, ALEPA, ALEPE, ALES, ALESC e CLDF, e da Mesa de ALAP e ALRN.
- **ALRN.** Composição oficial da Mesa Diretora da 63ª Legislatura (2023–2027) via portal institucional, com cargos institucionais (Presidente, Vice-Presidentes e Secretários). A página traz a Mesa atual, sem data.
- **Câmara municipal (piloto).** `comissoes/participacao` do SAPL por vereador, com a comissão e o período vindos de `comissoes/composicao` (coletada por período), `comissoes/comissao` e `comissoes/periodo`. Papel: cargo da fonte (`Presidente`, `Membro`, `Relator`, `Suplente`); membro não titular recebe o sufixo "(suplente)". Entram as participações cujo fim é posterior ao início da cobertura ou está aberto.
- **Câmara Municipal de Caraguatatuba (ADR-0057).** Cargos na Mesa Diretora e em comissões da ficha do vereador no sistema legislativo, com o período da fonte, quando o período toca a cobertura. A ficha para em 2022 nas comissões. A composição atual vem da página de comissões do portal, com o papel da fonte e sem data de início e de fim.
- **Câmara Municipal de Paulínia (ADR-0066).** Composição atual da Mesa Diretora e das comissões, das páginas do portal da Câmara, com o cargo da fonte e sem data de início e de fim. Nome que não é de vereador em exercício fica fora.

## Candidaturas

- Fonte: arquivos `consulta_cand` e `bem_candidato` do TSE das eleições gerais que alimentam mandatos vigentes: as dos últimos 8 anos (mandato de senador). Em 2026: 2018, 2022 e 2026. A lista de anos sai do calendário eleitoral (anos com resto 2 na divisão por 4), sem ano fixo no código.
- Cargos lidos: Presidente, vice, governador, vice, senador, suplentes de senador e deputado federal.
- Resultado: `DS_SIT_TOT_TURNO` do último turno disputado.
- Bens: soma de `VR_BEM_CANDIDATO` do candidato. A descrição de cada bem não é publicada.
- Plano de governo (Presidência e governos estaduais): arquivo PDF dentro do ZIP `proposta_governo_{ano}_{UF}.zip` do TSE. O perfil publica a URL do ZIP e o caminho do arquivo. O ETL confere o nome no índice do ZIP: `{UF}/{ANO}{UF}{SQ}.pdf` (ou `{UF}/proposta_governo_{ANO}_{UF}_{SQ}.pdf` na eleição de 2018 em SP) e `{UF}/{ANO}{UF}{SQ}_01.pdf` em 2026. Vale o primeiro arquivo do candidato.
- Planos de governo: eleições gerais a partir de 2018 (2018, 2022 e 2026) e municipais a partir de 2022 (`2020` fica fora).
- Quando o ZIP da fonte não traz o arquivo do candidato, o campo fica "sem registro na fonte". Em 2022, 1 dos 28 eleitos para cargo executivo está nessa situação.
- Vínculo com o perfil: CPF, em memória, para deputados. Nome civil, UF e data de nascimento, em memória, para senadores. O vínculo entre eleições usa CPF. Quando o TSE mascara o CPF (arquivo de 2024), o título de eleitor, completo no mesmo arquivo, traz o CPF da mesma pessoa em outra eleição. Isso só vale se a correspondência for inequívoca: um CPF por título, um título por CPF e a mesma data de nascimento. Sem ela, o vínculo usa nome civil e data de nascimento, também em memória. Quem passou de uma casa a outra dentro da cobertura (deputado que virou senador ou vereador) tem um perfil só, com os blocos das duas casas; a ponte é o CPF ou, sem ele, o nome civil com a data de nascimento. Nem CPF, nem título, nem data de nascimento são gravados.
- Redes e sites (ADR-0031): endereços que o próprio candidato declarou ao TSE no registro da candidatura, do arquivo `rede_social_candidato`. Só o endereço é publicado, com o nome da rede tirado do domínio. O site não lê nem arquiva o conteúdo das páginas.
- Ficam fora: endereço que leva a telefone ou e-mail (WhatsApp, exceto canal; Telegram por número; `tel:` e `mailto:`), texto que não é endereço e o que passa de 20 endereços por candidatura, na ordem declarada. Esquema e domínio vão para minúsculas; o caminho fica como a fonte publica.
- O topo do perfil mostra os endereços da candidatura mais recente que declarou algum, com o ano da eleição. O endereço é o declarado naquela eleição: a conta pode ter mudado depois.
- **Piloto municipal.** Eleições de 2020 e 2024 (`consulta_cand` e `bem_candidato`), filtradas pelo município piloto. O SAPL não publica CPF: a candidatura mais recente com o mesmo nome civil ou nome de urna normalizado, dentro do município, serve de ponte; as demais eleições da pessoa vêm pelo CPF dessa candidatura, em memória, como nas outras casas. Planos de governo municipais: só a partir de 2022, como no federal; 2020 fica sem plano.
- **Caraguatatuba (ADR-0057).** Eleições de 2020 e 2024, filtradas pela unidade eleitoral do município. O sistema legislativo da Câmara publica o nome civil: a candidatura mais recente com o mesmo nome civil, sem acento e sem caixa, dentro do município, serve de ponte. Sem ela, vale o nome parlamentar contra o nome de urna, só sem a pontuação. As demais eleições da pessoa vêm pelo CPF dessa candidatura, em memória.
- **Capital (ADR-0027 e ADR-0065).** Eleições a partir de 2024. O serviço da câmara só tem o nome parlamentar: vale a candidatura com nome de urna ou nome civil igual a ele, só sem a pontuação. Sem ela, vale a única candidatura a vereador eleita na eleição municipal vigente, do mesmo partido, em que todas as palavras do nome de urna estão no nome parlamentar, ou todas as do nome parlamentar estão no nome de urna ou no nome civil. Título ("Dr.", "Professor") não conta como palavra. Com duas pessoas possíveis, não há vínculo.
- **Paulínia (ADR-0066).** Eleições de 2020 e 2024, filtradas pela unidade eleitoral do município. A página de legislaturas do portal da Câmara publica o nome civil: a candidatura mais recente com o mesmo nome civil serve de ponte. Sem ela, vale o nome parlamentar contra o nome de urna e, por último, a regra da única eleita do mesmo partido (ADR-0065). O nome civil não é publicado.

## Financiamento de campanha (ADR-0032)

- Fonte: prestação de contas eleitorais dos candidatos, do TSE. Entradas de receitas e de despesas contratadas: CSV `_BRASIL` na eleição geral e `_SP` na municipal.
- Candidaturas: as mesmas do bloco de candidaturas, ligadas ao perfil pela chave `SQ_CANDIDATO`.
- Receitas: total, quantidade e soma por fonte (`DS_FONTE_RECEITA`: Fundo Especial, Fundo Partidário, outros recursos) e por origem (`DS_ORIGEM_RECEITA`). Fonte e origem repartem o mesmo total: o site não soma uma com a outra.
- Despesas contratadas: total, quantidade e soma por tipo (`DS_ORIGEM_DESPESA`), com os até 10 maiores fornecedores com CNPJ pelo valor contratado.
- A fonte repete a chave (`SQ_RECEITA` e `SQ_DESPESA`) a cada item da mesma receita ou despesa. O valor soma todas as linhas. A quantidade conta cada chave uma vez (ADR-0067).
- A linha de chave `-1` e valor zero é o marcador da prestação entregue sem lançamento. Ela não conta: o registro sai com total zero e quantidade zero.
- Doador e fornecedor pessoa física entram só nas somas. Nome e CPF nunca são publicados. Fornecedor com CNPJ aparece pelo nome da Receita Federal, quando a fonte traz, sem a sequência de CPF do nome de MEI.
- Ficam fora: despesas pagas (regime de caixa) e doador originário.
- A eleição mais recente renova por semana: a prestação final chega até o 30º dia depois da eleição, ou até o 20º depois do segundo turno, e ainda pode ser retificada.
- O recorte de cada eleição guarda só as candidaturas cobertas quando foi feito. Estado ou município que entra depois muda a assinatura da cobertura, e o recorte daquela eleição é refeito (ADR-0057).

## Executivo

- **Mandatos.** Datas de início e fim vêm de `contrib/mandatos.yaml`, com proveniência na EC 111/2021: eleitos em 2022 tomaram posse em 2023-01-01; os mandatos vão até 2027-01-05 (Presidente) e 2027-01-06 (governadores).
- **Governadores.** O TSE registra a eleição, não o exercício do cargo. Renúncia, afastamento ou sucessão dependem de ato estadual. Correção desse tipo entra por contribuição com fonte T0 (diário oficial do estado, portal da assembleia ou portal do governo). A exceção é a candidatura a outro cargo, que o próprio TSE registra e que obriga a renúncia (ADR-0033). Quem assume o governo sem ter perfil no site não ganha um: o estado sai sem governador em exercício, como o Rio de Janeiro desde 2026-03-23 (ADR-0103).
- **Atos normativos.** Leis, leis complementares, medidas provisórias e decretos de `/legislacao/lista` do Senado, e vetos de `/materia/vetos/{ano}`, publicados no período do mandato. A fonte não informa quem assinou cada ato. O bloco se chama "atos do Poder Executivo federal no período do mandato".
- **Agenda oficial (ADR-0011).** Página de cada dia da agenda do Planalto, no endereço dado por `contrib/mandatos.yaml`. Dia com 404 fica sem registro. Para o mandato de 2019 a 2023, a página vem da captura do Internet Archive do próprio dia. Cada compromisso publica data, hora, título literal, local e participantes como na fonte. Registro manual com snapshot continua aceito e não repete compromisso coletado.
- **Cartão de pagamento e viagens da Presidência (ADR-0010).** Bloco `despesas_executivo` do presidente, pelos arquivos abertos do Portal da Transparência: `cpgf/{AAAAMM}` (um por mês do mandato) e `viagens/{ano}`. Entra só o órgão 20101, Presidência da República. Cartão: `VALOR TRANSAÇÃO` somado por ano e mês do extrato e por unidade gestora; transação sob sigilo entra pelo valor. Viagens: só as realizadas, no mês da data de início, em diárias (menos devolução), passagens e outros gastos. Portador, favorecido e viajante nunca são lidos. Os 6 meses mais recentes do cartão e o ano corrente de viagens renovam toda semana.
- **Despesas do Executivo municipal (piloto, ADR-0008).** Bloco `despesas_executivo` do prefeito. Fonte: `despesas/{municipio}/{ano}/{mes}` da API do TCE-SP, para cada mês do mandato já iniciado. Entram só os lançamentos do órgão cujo nome começa com "PREFEITURA MUNICIPAL" (administração direta) e do evento `Valor Pago`. O ETL soma por mês e por órgão e conta os pagamentos. Fornecedor, empenho e data de cada lançamento não são publicados. Os 6 meses mais recentes são renovados toda semana; os anteriores vêm do cache. Mês sem resposta da fonte fica sem registro.
- **Atos normativos municipais (piloto, ADR-0009).** Leis, leis complementares e decretos de `norma/normajuridica` do SAPL, por ano e tipo, publicados no período de cada mandato de prefeito. Os tipos seguem o schema federal: `LEI`, `LCP` e `DEC`. A fonte não informa quem assinou cada ato: o bloco se chama "atos normativos do município no período do mandato".
- **Prefeito e vice-prefeito (piloto).** Os perfis vêm das candidaturas eleitas no TSE de 2020 e de 2024. Os mandatos vêm de `contrib/mandatos.yaml` (posse em 1º de janeiro do ano seguinte à eleição e fim na posse do sucessor, art. 29 da Constituição). A prefeitura não publica dados abertos: agenda entra por contribuição com fonte T0.
- **Prefeito e vice-prefeito de Caraguatatuba (ADR-0057).** Mesmas regras do piloto: candidaturas eleitas em 2020 e em 2024, mandatos de `contrib/mandatos.yaml` e despesas do TCE-SP (`despesas/caraguatatuba/{ano}/{mes}`). O portal da Câmara registra que os eleitos em 2020 ficaram no cargo de 2021 a 2024. Atos normativos e agenda: sem fonte validada.
- **Prefeito e vice-prefeito de Paulínia (ADR-0066).** Candidaturas eleitas em 2024, mandatos de `contrib/mandatos.yaml` e despesas do TCE-SP (`despesas/paulinia/{ano}/{mes}`). O mandato dos eleitos em 2020 fica fora: não há fonte oficial validada que registre o exercício dos quatro anos. Atos normativos e agenda: sem fonte validada.

## Custo do mandato

A página de cada deputado federal e senador reúne o que a casa publica além da cota (ADR-0192). Não há total, e o site não compara pessoas.

- **Salário.** O subsídio é o mesmo para todos: Decreto Legislativo 276/2014 até 2022 e Decreto Legislativo 172/2022 desde 2023. O valor é bruto.
- **Câmara, desde 2023.** Os números vêm da página oficial do deputado, um ano por vez. A verba de gabinete é a soma dos meses publicados. A contagem de pessoas é a de quem passou pelo gabinete no ano.
- **Senado, desde 2019.** Os números vêm da API de dados abertos da administração. O Senado não diz se o número de pessoal é o do fim do ano ou o total do ano. A API só responde por quem está em exercício.
- **Moradia.** O texto é o da fonte: uso de imóvel funcional e auxílio-moradia.
- **Sem nome de servidor.** Só a contagem entra.
- **Fora.** Plano de saúde, aposentadoria e o que as casas não informam por pessoa.

## Validação antes de publicar

1. Schema JSON de cada arquivo publicado.
2. Campos obrigatórios de proveniência.
3. Regex de bloqueio para CPF, telefone e e-mail em todo texto publicado. O texto é avaliado como vai ser publicado, sem o caractere invisível (ADR-0171).
4. Arquivo que falha na validação não é publicado. A falha aparece em `_meta/execucao.json`.
