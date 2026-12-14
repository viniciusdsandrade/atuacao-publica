# ADR-0134: Virada automática nas casas em SAPL

- **Status**: Aceita
- **Data**: 2026-12-13
- **Revisa**: ADR-0071, decisão 4, nas oito casas em SAPL

## Contexto

O ADR-0071 deixou a cobertura da legislatura nova para depois da posse, adaptador por adaptador, com a fonte validada.
Até cada atualização, o site mostra o deputado reeleito e o estreante sem registro de exercício.

Nas oito casas em SAPL (ALEAC, ALEAL, ALEAM, ALEPI, ALERO, ALERR, ALETO e ALPB), o que muda na virada vem da própria fonte:

- a lista de legislaturas dá o id, o número e as datas da nova (ADR-0132, validada em 2026-12-13);
- os mandatos de cada legislatura vêm pela mesma consulta, com o id dela;
- matérias, sessões e votos já são lidos por ano, e não por legislatura.

O motivo da espera no ADR-0071 era o id da legislatura, que no SAPL nem sempre segue o número. Lido da fonte, ele não depende de conferência à mão.

## Decisão

1. O adaptador cobre a legislatura do código e, a partir do dia do início, a seguinte que a fonte publicou, com data de fim.
2. Os mandatos da seguinte ficam em `mandatos/{id}.json`, renovados a cada execução. Os da legislatura do código seguem em `mandatos.json`, como antes.
3. Cada mandato leva o número, a eleição (o ano anterior ao início) e a descrição da sua legislatura, e a proveniência com o id dela.
4. Depois da virada, o mandato da legislatura anterior que já acabou sai com a situação "Encerrado".
5. Matérias e sessões cobrem os anos do início da primeira legislatura coberta ao fim da última.
6. A Mesa da seguinte entra pelo texto da fonte: o número da legislatura ou um ano dela posterior ao fim da do código.
7. Na ALEAL, a página do portal com quem está em exercício é a da 20ª legislatura (ADR-0118). Depois da virada, vale a regra do SAPL.
8. Antes do início da seguinte, nada muda na saída. O cursor da fonte segue com a legislatura publicada e não coberta (ADR-0132).

## Consequências

- No dia da posse, a coleta das oito casas passa a mostrar os deputados da legislatura nova, sem mudança no código.
- O publish já aceita o mandato da assembleia que começa na posse: o eleito deixa a "posse prevista" e fica com o mandato registrado (ADR-0070).
- A issue do ADR-0132 vira aviso para conferir o site no dia do início.

## Verificação

- Normalização das oito casas com o cache local, no código anterior e no novo, em 2026-12-13: os 277 arquivos são iguais.
- Ensaio da ALEAL em 2027-02-02, com a 21ª legislatura e dois mandatos sintéticos, um de deputado reeleito e um de estreante: os dois em exercício, com o mandato da 21ª, eleição de 2026 e a URL da legislatura 36. O mandato da 20ª do reeleito sai "Encerrado". Os outros 33 deputados saem de exercício.

## Limitações

- A legislatura publicada sem data de fim não entra.
- O primeiro dia depende de a casa já ter registrado os mandatos. Sem eles, o eleito segue sem registro de exercício até a coleta seguinte que os encontrar.
- Na ALERR, a 9ª legislatura termina em 2026-12-31 no código e a posse é em 2027-01-05. A seguinte entra na data de início que a fonte der.
- Nas demais casas, a virada segue manual (ADR-0071).
- O ensaio usou dados sintéticos. A forma dos mandatos da 21ª na fonte ainda não existe para conferir.

## Alternativas consideradas

- **Esperar a posse e atualizar à mão**: descartada nessas casas. A fonte já dá tudo de que o adaptador precisa, e a espera deixa as casas sem deputados em exercício por dias.
- **Cobrir a seguinte já com mandatos antes da posse**: descartada. Antes da posse, o eleito tem a "posse prevista" do ADR-0070, que cita a constituição do estado.
