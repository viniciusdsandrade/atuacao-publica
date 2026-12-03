# ADR-0117: Alerta de dado parado

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

A coleta sai `ok` quando a fonte responde.
O cursor não diz se o dado andou, nem se o adaptador entendeu o que leu.
Dois defeitos de 2026-12-03 ficaram meses no ar com a coleta `ok`: as proposições da ALECE sem autor desde agosto (ADR-0116) e a agenda de outras autoridades no perfil do governador de São Paulo (ADR-0115).
Quem achou os dois foi uma auditoria feita à mão.

A medição é da publicação de 2026-12-03 (execução 47119460274): 95 pares de fonte e bloco com data, com 4.591.931 registros.

- Cada fonte tem o próprio ritmo. O Senado publica o discurso cerca de três semanas depois. A ALEAC já ficou 194 dias sem votação nominal.
- Um prazo só para todas não serve. Com 45 dias, o recesso de qualquer casa abriria issue. Com 200, a ALECE passaria o ano.
- Duas fontes não têm data no registro: as proposições da ALMT e da ALRS.
- Há data impossível na fonte: despesa de 2022 com documento de 2002, e de abril de 2026 com documento de 4202.
- Há data futura correta. O protocolo do fim de semana sai com a data do próximo dia útil: no ensaio com a cópia local, 31 proposições da ALESP, da ALERJ e do piloto municipal. No recesso, a data da volta pode estar a mais de um mês.

## Decisão

1. O `publish` mede cada par de fonte e bloco e grava `_meta/frescor.json`: registros, data mais nova, dias sem registro, limite, datas impossíveis, nomes sem perfil e avisos.
2. **Dado parado**: os dias desde a data mais nova passam do maior intervalo entre duas datas da própria fonte, nos três anos antes da última, mais 15. O limite nunca fica abaixo de 45 dias, ou de 120 na despesa. A data futura não conta, e a despesa sem data vale pelo mês de referência.
3. **Data impossível**: na despesa, mais de um dia depois da captura ou a mais de cinco anos do ano de referência; nos outros blocos, mais de 60 dias depois da captura. A despesa e a proposição saem sem essa data, e seguem no mês e no ano que a fonte informa. Nos outros blocos, a data fica como a fonte escreve. O aviso vale com 10 casos ou mais e 1% dos registros ou mais. O evento e o compromisso podem estar marcados para qualquer dia, e não entram.
4. **Nomes sem perfil**: o adaptador que liga pelo nome conta, por mês, os nomes ligados e os sem perfil. O aviso vale quando a parcela sem perfil do mês e dos dois anteriores passa em 25 pontos a dos doze meses antes desses, com 30 nomes ou mais em cada período. O autor que não é parlamentar também conta: o aviso olha a mudança, e não a parcela.
5. **Encolheu**: menos de 80% dos registros da publicação anterior, no par que tinha 100 ou mais. O bloco que some entra com zero.
6. O alerta abre uma issue por aviso, fonte e bloco, com o rótulo `coleta`. Ela fecha sozinha quando o aviso sai. A de "encolheu" só se vê na publicação em que aconteceu, e fica até alguém conferir.
7. O bloco em que a própria fonte parou fica em `scripts/dado-parado-conhecido.txt`, com a data do último registro e o motivo. Se a data mudar, o alerta volta a valer.
8. Nenhum aviso bloqueia a publicação.

## Consequências

- A fonte que muda o formato ou deixa de publicar aparece em semanas.
- Testado para trás, dia a dia, de 2025-01-01 a 2026-12-03, o dado parado abriria issue em 13 dos 95 pares. A ALECE seria avisada em 2026-10-01.
- Na primeira execução, só a ALEAC está acima do limite, nos votos e na presença. A conferência na fonte, em 2026-12-03, está na lista de conhecidos.
- 58 despesas publicadas perdem a data impossível: 29 do Senado, 25 da ALEGO, 3 da ALEPE e 1 da Câmara. Nenhuma fonte chega ao aviso.

## Limitações

- O alerta olha a fonte inteira. Um só deputado sem registro, com a casa andando, não aparece.
- O bloco sem data no registro fica fora: remuneração, emendas, candidaturas, financiamento, despesas do Executivo, órgãos e lideranças.
- As proposições da ALMT e da ALRS só têm o aviso de "encolheu".
- A ligação pelo nome na ALEP (votos) e no SAPL acontece depois do adaptador, e não é contada.
- O silêncio longo que a fonte já teve alarga o limite dela por três anos.
- A queda lenta, de menos de 20% por publicação, não aparece.

## Alternativas consideradas

- **Prazo único**: descartada. Cada casa tem um ritmo, e o recesso muda de uma para outra.
- **Contar perfis em exercício sem registro em 90 dias**: descartada. No teste para trás, não acusou nenhum dos casos conhecidos.
- **Bloquear a publicação**: descartada. A fonte parada não estraga o que já está no ar.
- **Corrigir a data impossível**: descartada. O projeto não corrige dado da fonte por suposição.
