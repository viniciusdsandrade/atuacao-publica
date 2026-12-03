# ADR-0100: Presença em comissão e situação das proposições da ALESP

- **Status**: Aceita
- **Data**: 2026-11-28

## Contexto

O portal de dados abertos da ALESP (ADR-0094) tem 29 conjuntos. O projeto usava cinco.
Três frentes seguiam abertas: a presença dos deputados, a situação das proposições, que saíam todas como "Apresentada", e os votos nominais de plenário.

Conferido em 2026-11-28, da rede do mantenedor:

- O conjunto "Presença nas Comissões" (`presenca-comissoes.xml`, 8,5 MB) tem 28.674 registros, desde 2006. Cada um traz a reunião, a comissão, a matrícula do deputado e a data da reunião, em UTC.
- O arquivo lista só quem esteve presente. Desde 2022, são 5.009 registros, de 134 deputados, em 25 comissões. 123 repetem o deputado na mesma reunião: a reunião conjunta lista o deputado em cada comissão.
- Todas essas reuniões estão na API do processo legislativo, que dá a data local, o título, as comissões e a situação. O campo de presentes da API (`parlamentaresPresentes`) vem vazio nas 1.716 reuniões desde 2022.
- Das 688 reuniões realizadas desde 2022 na API, 557 têm presença no arquivo: 550 das 576 de comissão permanente e 7 das 112 de CPI ou comissão especial.
- O conjunto "Tramitação" tem dois arquivos. `tramitacao.xml` (603 MB, 2.467.091 andamentos) traz a base inteira. `tramitacao-atual.xml` traz só os últimos meses.
- Cada andamento traz o processo, o texto, a data e o número de ordem. Das 93.251 proposituras de 2022 em diante, 92.080 têm andamento.
- Dois textos são avisos do sistema, não andamento: "Esta propositura tramita exclusivamente no Alesp Sem Papel…" e "O presente processo foi convertido para o formato digital…".
- O último andamento pelo número de ordem é o último do arquivo em todas as proposituras. Pela data, difere em uma, com dois andamentos no mesmo dia.
- Os textos têm mediana de 33 caracteres. 220 passam de 300, e o maior tem 2.521. Dois trazem sequência com formato de CPF.
- Votos de plenário: nenhum dos 29 conjuntos traz. A API lista as votações nominais de cada ano (`/votacao/{ano}`: 12 em 2026 e 39 em 2025), e cada uma aponta para um PDF. `/sessoes-plenarias/{id}/votacoes` vem vazio.

## Decisão

1. A presença em reunião de comissão entra no bloco de eventos: tipo "Reunião de comissão", com o título, as comissões e a situação da reunião na API, e a presença "registrada".
2. A data é o dia local da reunião na API, como no voto em comissão (ADR-0094). A presença sem a reunião na API fica de fora.
3. A presença entra uma vez por deputado e reunião, de 2022 em diante.
4. A situação da proposição é o texto do último andamento, pelo número de ordem, sem os dois avisos do sistema. Sem andamento, segue "Apresentada".
5. O texto sai numa linha, sem CPF, telefone e e-mail, com até 300 caracteres. O texto mais longo é cortado numa palavra e termina em reticências. A data do andamento não entra, como no ADR-0088.
6. Do arquivo de 603 MB, o cache guarda só o último andamento de cada propositura de 2022 em diante. O arquivo renova uma vez por semana, no dia dos outros arquivos da ALESP, e é o último pedido da coleta.
7. O bloco de proposições cita os três arquivos de que sai: proposituras, autores e, com andamento, tramitação.
8. Os votos nominais de plenário não entram. Só existem em PDF, e o ETL não lê PDF.

## Consequências

Coleta real em 2026-11-28, da rede do mantenedor: `fetch alesp` com 22 arquivos baixados e 144 do cache, em 1 min 38 s.
O cache ganha 0,4 MB de presença e 0,4 MB de andamentos.

- Eventos: 4.886 presenças em reunião de comissão, de 134 deputados: 613 em 2022, 1.492 em 2023, 1.272 em 2024, 1.044 em 2025 e 465 em 2026.
- 4.651 são de reunião realizada, e 235, de reunião sem quórum.
- Proposições: das 92.704 publicadas, 91.600 ganham a situação da tramitação. 1.104 seguem "Apresentada". 198 saem cortadas.
- As situações mais comuns começam por "Publicado no Diário" (72.136), "Arquivo - Arquivado" (8.317), "Início da tramitação eletrônica" (1.586) e "Encaminhado o Avulso" (1.466).
- Ensaio de `publish` com o cache local: 3.021 perfis, sem rejeição nova. Os 153 perfis da ALESP saem sem bloco desatualizado.

## Limitações

- O arquivo de presença quase não traz CPI: 7 das 112 reuniões realizadas. 26 reuniões realizadas de comissão permanente também ficam sem presença.
- A fonte lista só quem esteve presente. A falta não aparece, e o site não calcula taxa de presença.
- A presença em plenário não é coletada. A API traz a lista por deputado e mês (`/lista-presenca-parlamentar/{matrícula}/{mês}/{ano}`), com "Presente", "Justificada" e outras situações. São cerca de 9.000 consultas desde 2022.
- A situação é o texto da fonte, sem padronização. A maior parte das indicações termina em "Publicado no Diário da Assembleia".
- O texto cortado em 300 caracteres segue inteiro na página da propositura.
- A tramitação soma 603 MB por semana. No runner, o passo `fetch alesp` levou 3 min 40 s em 2026-11-29, 54 s em 2026-11-30 e 9 min 50 s em 2026-12-01, sem falha, dentro dos 22 min do orçamento. A execução de 2026-11-29 foi a primeira com a tramitação, sem cópia no cache.
- Os votos nominais de plenário seguem fora do site.

## Alternativas consideradas

- **Usar `tramitacao-atual.xml`**: descartada. O arquivo traz só os últimos meses, e a propositura parada há mais tempo perderia a situação.
- **Guardar a tramitação inteira no cache**: descartada. São 603 MB, e o site usa só o último andamento.
- **Datar a presença pelo arquivo de presença**: descartada. A data vem em UTC, sem o fuso, como no arquivo de reuniões (ADR-0094).
- **Ler os PDFs de votação de plenário**: descartada. O ETL não tem leitor de PDF, e as dependências são fixas (AGENTS.md).

## Atualização em 2026-11-28

Os votos nominais de plenário entraram pelo relatório do painel, lido com a JDK, sem biblioteca de PDF (ADR-0102).
A participação da ALESP passou a contar só essas votações.

## Atualização em 2026-12-03

A presença em plenário entrou no bloco de eventos, pela lista de cada deputado e mês (ADR-0111).
