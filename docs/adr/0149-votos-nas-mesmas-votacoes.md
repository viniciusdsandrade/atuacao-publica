# ADR-0149: Votos de duas pessoas nas mesmas votações

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0036

## Contexto

O lado a lado mostra quantos votos cada pessoa tem, e não como as duas votaram.
Para saber, era preciso abrir a lista de votos de cada uma e procurar as votações iguais.
O ADR-0036 pede um ADR para qualquer forma nova de pôr políticos lado a lado.

O dado já está publicado. Cada voto do perfil traz a casa e o identificador da votação.
Nos dados do ensaio de 2026-12-21, com 1.501 perfis com votos, ninguém tem dois votos na mesma votação, e nenhum identificador se repete entre casas.

## Decisão

1. **Um bloco novo em `/comparar`**, depois da participação em votações: as votações em que as duas pessoas têm registro, com a data, a matéria e o registro de cada uma.
2. **Só entra a votação com registro das duas.** A falta de registro não é publicada como ausência: a fonte nem sempre diz o motivo.
3. **A chave é a casa mais o identificador da votação.** Quem foi deputado e senador tem votos nas duas casas.
4. **O registro sai como a fonte escreve.** No Senado, a sigla vem com o nome por extenso.
5. **Um filtro acha as votações com o mesmo voto ou com votos diferentes.** Os dois sentidos têm o mesmo peso na tela. O padrão mostra todas.
6. **O filtro só compara votos abertos**: sim, não, abstenção, obstrução e os equivalentes de cada casa. Ausência, licença, presidência, voto secreto, voto em separado e campo vazio aparecem na lista, mas não contam como voto igual nem como voto diferente.
7. **Sem percentual, índice de concordância ou número em destaque.** A contagem aparece ao lado do filtro, como em toda lista do site. Nenhuma linha tem cor ou marca.
8. **O ano fica no endereço**, com "Todos" quando há mais de um ano em comum. A busca por texto é a mesma das outras listas.

## Consequências

- A regra 5 do ADR-0036 continua: nenhum destaque de valor maior ou menor, nenhuma diferença calculada entre totais.
- O bloco não aparece quando uma das casas ou das pessoas não tem voto publicado.

## Verificação

Em 2026-12-22, com os dados do ensaio de 2026-12-21:

- Doze pares sorteados em sete casas: quatro na Câmara, três no Senado, e um na ALESP, na ALEGO, na ALRS, na ALRN e no piloto municipal. O total em comum, os votos iguais e os diferentes, no ano mais novo e em todos os anos, são os de uma conta feita em outra linguagem.
- Nenhuma votação mistura vocabulários, como "Sim" com "Favorável". Por isso, comparar o texto do voto basta. Conferido nas dezesseis casas com votação publicada.
- Teste unitário da regra e testes de navegador: filtro nos dois sentidos, ano no endereço, troca dos lados e registro vazio fora da comparação.
- Site com 44 testes unitários. Navegador: 187 testes no Chromium e 281 no Firefox, no Safari e no iPhone emulados, um pulado em cada grupo, nenhuma falha. A conta inclui os testes do ADR-0148.

## Alternativas consideradas

- Percentual de votos iguais: descartado. Seria uma nota de proximidade entre duas pessoas, e o resultado muda com as votações que entram na conta.
- Votos em cores: descartado. O verde e o vermelho fariam juízo sobre o voto.
- Comparar com o partido ou com o governo: descartado aqui. A orientação já está em cada voto do perfil e na página da votação, sem marca de quem a seguiu (ADR-0143).

## Limitações

- Duas pessoas que nunca exerceram o mandato ao mesmo tempo não têm votação em comum.
- Voto igual não quer dizer mesmo motivo, e obstrução não é o mesmo que voto contrário. O site mostra o registro, e não a intenção.
