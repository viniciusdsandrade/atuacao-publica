# ADR-0167: Autoria na ALEP, na ALEGO e na ALECE

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0150, ADR-0155 e ADR-0163

## Contexto

Três casas seguiam sem autoria na votação, com o motivo de que a coleta não trazia a matéria votada (ADR-0163).
A autoria já estava no texto da própria votação, que a coleta baixa:

| Casa | Onde está | Como a fonte escreve |
|---|---|---|
| ALEP | linha `AUTORES` de cada item, na planilha da sessão | `DEPUTADO FULANO, DEPUTADA BELTRANA` |
| ALEGO | ementa da pauta | `AUTOR - DEPUTADO FULANO` e, na linha de baixo, `ASSUNTO - DECLARA...` |
| ALECE | nome da matéria, na lista de votações | `06/2026 - Autoria do Poder Executivo – Altera...` |

Na ALEP, as listas anuais de proposições, também já baixadas, trazem o projeto votado: código, ementa e autores.
O endereço publicado em cada proposição da ALEP era o da lista, que só aceita POST. Quem clicava recebia um erro 400.

## Decisão

1. **As três casas passam a mostrar a autoria.** Nenhuma coleta nova.
2. **Na ALEP, o projeto votado ganha a matéria**: código, ementa e link. A ligação é pelo nome que a planilha usa, como "PROJETO DE LEI 243/2024", nas listas de 2023 em diante. Nome que a lista repete não liga nada.
3. **Na matéria ligada, a autoria é a do registro dela**, como nas outras casas. Ela inclui quem virou coautor depois da votação.
4. **Nas outras votações da ALEP, vale a linha da planilha**: emenda, substitutivo e projeto de antes de 2023. Na emenda, o autor é o da emenda, porque a casa a vota como um item próprio.
5. **A emenda não se liga à matéria.** Na planilha, o número dela às vezes é o próprio e às vezes é o do projeto.
6. **Os nomes e a ordem são os da fonte.** A lista só é separada onde a fonte separa pessoas ou órgãos. "Comissão de Indústria, Comércio, Emprego e Renda" é um nome só.
7. **O deputado com perfil é ligado pelo nome**, com a mesma regra dos votos e das proposições da casa.
8. **O relator fica com o texto da fonte, sem link.** "DEPUTADO FULANO - RELATOR NA C.C.J." assina pela comissão. Ligar o nome ao perfil esconderia isso.
9. **Sem nome na fonte, não há autoria.** Vale para "DEPUTADOS...", para "VÁRIOS DEPUTADOS(AS)", para o assunto escrito no lugar do autor e para o nome que a origem corrompeu.
10. **Na ALEGO, o autor é o que vem antes do assunto.** O nome escrito depois é de outro projeto, o vetado ou o apensado. Ele fica na descrição, com o texto da fonte.
11. **Na ALEGO, a descrição perde a linha do autor e o rótulo "ASSUNTO"**, porque a autoria já aparece ao lado. Sem autoria reconhecida, o texto fica como veio.
12. **O erro de acentuação da origem é desfeito, quando o texto volta inteiro.** Em quatro votações da ALEGO, de dezembro de 2023, a acentuação foi codificada de forma errada até nove vezes seguidas. O nome do Tribunal de Justiça ocupava 5.680 sinais. A letra que a origem perdeu continua marcada como perdida.
13. **Cada proposição da ALEP cita o endereço dela**, pelo código. Ele abre no navegador, em JSON. As listas anuais continuam como fontes do bloco.

## Consequências

- O site não muda. A página da votação, as listas, a busca e o CSV já mostram a autoria e a matéria quando o dado existe.
- No perfil, a proposição da ALEP que foi a voto diz quantas votações teve e leva a elas.
- "Ver na fonte", na proposição da ALEP, abre o registro certo.

## Verificação

Ensaio com dado real, em 2026-12-22. A mesma entrada passou pelo código anterior e pelo novo.

| Casa | Votações | Com autoria | Com autor que tem perfil | Com matéria |
|---|---|---|---|---|
| ALEP | 4.135 | 4.128 | 2.278 | 3.318 |
| ALEGO | 2.334 | 2.053 | 1.055 | 0 |
| ALECE | 61 | 60 | 6 | 0 |

- Cada nome da ALEP e da ALEGO foi comparado com o texto bruto da fonte, numa conta à parte. Na ALEP, conferem 4.122 das 4.128, e em 6 a conta não achou a linha da planilha. Na ALEGO, conferem as 2.053: em 25 o texto tem outro projeto ou o rótulo errado, e elas foram lidas uma a uma.
- Nas 3.318 votações da ALEP ligadas à matéria, a ementa da planilha é a da lista em 3.293. Em 23 muda pouco. Em 2 a planilha só diz que o texto é o do substitutivo.
- Entre a planilha e a lista, os autores são os mesmos em 3.227 das 3.318. Nas outras 91, muda a grafia ou entrou um coautor depois.
- Das proposições da ALEP, 24 sorteadas, de 2023 a 2026, abrem pelo código com o mesmo número, ano e ementa.
- Na ALEGO, mudaram 2.053 descrições. Em 2.037, o texto novo é o antigo sem o autor e sem o rótulo. As outras 16 só tinham o autor, e ficam sem descrição.
- Publicação inteira comparada com a do código anterior: fora das três casas e da ALEPA (atualização do ADR-0087), nenhum registro mudou. Na ALEP, a conta de votações da mesma matéria é a mesma.
- Telas em 1280, 800, 390 e 320 pixels, sem rolagem lateral e sem erro.

## Limitações

- Na ALEGO, 281 votações seguem sem autoria. A fonte escreve só "DEPUTADOS...", na votação em bloco, ou não escreve nada.
- A ALEGO não dá o número nem o identificador do projeto. Por isso não há link da matéria nem a conta das votações dela.
- Quando a fonte escreve "E OUTROS", a palavra fica na lista. Ela não diz quem são.
- Nome com erro de digitação na fonte fica como está, sem link para o perfil.
- As sessões da ALEP de outubro a dezembro de 2026 ainda não têm dados abertos (`docs/FONTES.md`).

## Alternativas consideradas

- **Ligar a emenda da ALEP ao projeto pelo número**: descartada. Em 218 das 258 emendas de plenário, o autor da planilha é o da emenda de mesmo número na lista. Em 2, é o do projeto de mesmo número. Nas outras 38, nenhum dos dois. Já na emenda de comissão, o número costuma ser o do projeto.
- **Corrigir a grafia do nome para ligar ao perfil**: descartada. Nome parecido pode ser de outra pessoa. Só serviria uma tabela conferida nome a nome, como a da ALEPA.
