# ADR-0189: os discursos do dia sobre a matéria na página da votação

- Estado: aceito
- Data: 2026-12-24

## Contexto

A página da votação mostra como cada um votou, e não por quê. O site já publica os discursos de cada pessoa, com o resumo que a casa escreve.

A fonte não liga o discurso à votação. O resumo, em boa parte, cita a matéria pelo número.

## Decisão

1. **Liga pelo resumo oficial**: tipo, número e ano da matéria, no dia da votação. Sem número e ano, não liga.
2. **A matéria de "REQ => PL" é a depois da seta.**
3. **Só Câmara e Senado.** Os discursos das outras casas não têm resumo com essa forma.
4. **A fala de quem preside fica fora.**
5. **Separa por voto**: Sim, Não e os demais. Em cada grupo, ordem alfabética.
6. **Os grupos começam fechados**, com a contagem de discursos.
7. **O título não promete "os dois lados".** É "Discursos sobre a matéria no dia", com o aviso de que a fala pode ser de outra votação da matéria.
8. **O texto é o da fonte**, sem resumo do site e sem destaque de trecho.

## Consequências

- O arquivo de cada votação com discurso cresce com os resumos. Há repetição entre votações da mesma matéria no mesmo dia.
- O publish guarda em memória os discursos que citam matéria.

## Verificação

- Testes do ETL: a leitura da matéria por extenso e abreviada, o dia, a presidência, a casa estadual e o voto de quem falou.
- Testes do site: a separação por voto e a seção na página.

## Alternativas consideradas

- **Ligar pelo dia, sem citar a matéria.** Juntaria falas sobre outro assunto.
- **Modelo de linguagem para classificar a posição.** O site não redige nem interpreta.

## Limitações

- O resumo que não cita o número fica fora, mesmo que trate da matéria.
- A sessão que passa da meia-noite divide as falas em dois dias.
- O voto é o da votação da página. A pessoa pode ter falado sobre outra votação da matéria.
