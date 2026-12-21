# ADR-0142: Um voto por pessoa e um identificador por votação na ALEGO e na ALRS

- **Status**: Aceita
- **Data**: 2026-12-21
- **Altera**: ADR-0096 (ALEGO)

## Contexto

Uma conferência de todas as votações publicadas, vista pelo lado da votação e não do perfil, achou dois defeitos em 2026-12-21.

**ALEGO.** Desde 2025, o JSON da transparência lista cada voto duas vezes: uma linha com o nome em maiúsculas ("BRUNO PEIXOTO") e outra com as iniciais maiúsculas ("Bruno Peixoto"), na mesma pauta e no mesmo dia.
O adaptador ignora a caixa ao ligar o nome ao perfil, e contava as duas linhas.
No site, 17.206 dos 35.048 votos de 2025 eram cópias. A participação em votações saía dobrada em 2025 e em 2026.
Nas 31.434 repetições dos quatro arquivos anuais, o voto e o partido são sempre os mesmos.

**ALRS.** A fonte não dá identificador à votação. O adaptador juntava proposição e data e, quando a proposição tinha mais de uma votação no dia, usava a posição na página do deputado (`-2`, `-3`).
Quem faltou à primeira tem a segunda na primeira posição. Em 184 das 875 votações, o mesmo identificador apontava para o requerimento de preferência num perfil e para o texto do projeto em outro.
O voto de cada perfil estava certo. O identificador, não.

Nas outras casas com voto publicado, cada pessoa aparece uma vez por votação, e a votação tem uma só matéria.

## Decisão

1. Na ALEGO, vale um voto por nome em cada pauta e dia. A linha repetida sai antes da contagem. Se um dia as duas trouxerem votos diferentes, vale a primeira, e o `normalize` avisa quantas são.
2. Na ALRS, o identificador da votação ganha o resumo da matéria: 8 dígitos do SHA-256 do texto. O sufixo `-2` fica só para a mesma matéria votada de novo no dia.

## Consequências

- Os votos da ALEGO em 2025 e 2026 caem à metade, e a participação também. É correção, não perda: o total anterior contava cada voto duas vezes.
- O campo `votacao_id` dos votos da ALRS muda em todos os registros. Ele é formado pelo projeto, e nenhuma página do site dependia do valor antigo.
- Os votos em comissão da ALESP passam a trazer o nome da comissão em `orgao`, que a presença já trazia. Antes saía "Comissão Permanente" em todos.

## Verificação

- Testes em `AlegoTest` (voto repetido em maiúsculas) e `AlrsTest` (mesma votação na página de quem faltou à anterior).
- Ensaio local em pasta isolada, sobre o cache da coleta local de 2026-12-21:
  - ALEGO: 53.609 votos em 2.334 votações, nenhuma com pessoa repetida. Os votos registrados de 2023 (5.381) e de 2024 (9.446) não mudam. Os de 2025 vão de 38.534 para 19.585;
  - ALRS: 36.068 votos em 941 votações, nenhuma com mais de uma matéria.

## Limitações

- Na ALRS, se a mesma matéria for votada duas vezes no dia e um deputado faltar só à primeira, o voto dele na segunda sai com o identificador da primeira. Há um caso de matéria repetida desde 2022, com todos os 41 votantes nas duas.
