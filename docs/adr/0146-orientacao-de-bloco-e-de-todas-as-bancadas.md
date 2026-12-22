# ADR-0146: Orientação do bloco parlamentar e de todas as bancadas

- **Status**: Aceita
- **Data**: 2026-12-21
- **Amplia**: ADR-0139 e ADR-0143

## Contexto

O voto mostra a orientação do partido da pessoa.
Desde 2023, boa parte dos partidos da Câmara orienta em bloco: MDB, PSD, PP, União, Republicanos e Podemos, entre outros.
O arquivo da Câmara traz o nome do bloco truncado (`Bl UniPpPsd...`). Dele só não dá para saber os partidos, e a orientação saía nula.
Na tela, isso aparecia como "sem registro na fonte". O registro existia, no nome do bloco.
Em 2023, só 41% dos votos tinham a orientação do partido. Em 2025, 19%.

A Câmara publica a composição de cada bloco num serviço mais antigo, com a data de entrada e de saída de cada partido:
`https://www.camara.leg.br/SitCamaraWS/Deputados.asmx/ObterPartidosBlocoCD?idBloco=&numLegislatura={legislatura}`.
A API nova (`/blocos`) só traz a composição de hoje.

Além disso, a página da votação mostrava a orientação do governo e a do partido de quem votou.
Oposição, Maioria e Minoria também orientam, e não apareciam.

## Decisão

1. **A coleta da Câmara baixa a composição dos blocos**, um arquivo por legislatura coberta. A legislatura fechada fica no cache, e a aberta é pedida todo dia. Na aberta, o 404 quer dizer que ainda não há bloco, e não é falha. Resposta que não é a lista de blocos é recusada, e vale a cópia anterior.
2. **A orientação do bloco vale para cada partido dele na data da votação.** A ordem é: a bancada do próprio partido, a federação e, por último, o bloco. A orientação própria é a mais específica.
3. **O rótulo só vale para um bloco.** Cada pedaço do nome (`Uni`, `Pp`, `Psd`) precisa ser o começo da sigla de um partido do bloco naquela data. Se nenhum bloco serve, ou se mais de um serve, a orientação fica nula.
4. **Nome completo vale como está.** Sem as reticências, o rótulo lista todos os partidos (`Bl MdbPsdRepPode`), e só eles recebem a orientação.
5. **Federação dentro do bloco** só recebe a orientação quando o rótulo a cita (`Fdr`). O serviço da Câmara não lista a federação entre os partidos do bloco.
6. **O campo `orientacao_partido_bancada` guarda o rótulo da fonte**, como já fazia. Quem lê sabe que a orientação veio do bloco.
7. **O arquivo da votação ganha `bancadas`**: todas as bancadas que a fonte lista, com a orientação de cada uma e, no bloco, os partidos na data. Vale para a Câmara e para o Senado. Bancada sem orientação preenchida sai com `null`.
8. **A página da votação mostra as bancadas agrupadas pela orientação**: quem orientou "Sim", quem orientou "Não" e assim por diante. Primeiro vão governo, maioria, minoria e oposição. Depois, as demais, em ordem alfabética. A ordem da fonte muda de uma votação para outra e não quer dizer nada.

## Consequências

- O perfil também muda: a orientação do partido passa a aparecer em cerca de 229 mil votos.
- A comparação entre o voto e a orientação continua com quem lê. O site não calcula fidelidade nem alinhamento.
- Se o serviço da Câmara não responder na primeira coleta, a orientação do bloco segue nula, como antes, e a fonte fica parcial.

## Verificação

Em 2026-12-21, com os arquivos da coleta local e a composição dos blocos baixada no dia:

- Votos da Câmara com a orientação do partido, por ano:

  | Ano | Antes | Depois |
  |---|---|---|
  | 2019 | 72,8% | 96,4% |
  | 2020 | 93,1% | 93,8% |
  | 2021 | 94,0% | 94,0% |
  | 2022 | 92,4% | 92,8% |
  | 2023 | 40,8% | 97,1% |
  | 2024 | 42,0% | 93,2% |
  | 2025 | 18,8% | 39,8% |
  | 2026 | 41,2% | 83,9% |

- No total, de 884.811 para 1.113.750 dos 1.289.485 votos. Uma medição independente, em outra linguagem, deu os mesmos números.
- Nenhum voto que já tinha orientação mudou, e nenhum outro campo do voto mudou. No Senado, os votos são os mesmos.
- Os 17 rótulos de bloco do arquivo resolvem, cada um, para um só bloco na data. A exceção é `Bloco Parlamentar`, sem nome, em 5 votações: segue sem partidos.
- Nas 5.081 votações da Câmara e do Senado, as 67.347 orientações de partido citam uma bancada da lista, com a mesma orientação. Quando a bancada é bloco, o partido está nele.
- Em 29 casos o partido aparece sozinho e também dentro de um bloco. Vale a linha dele, mesmo nas 2 vezes em que ela vem sem orientação.
- Pelo código do ETL, o serviço respondeu com a 56ª e a 57ª legislatura. Para a 58ª, que ainda não começou, respondeu 404, e a coleta não ficou parcial.

## Limitações

- Bloco com o rótulo sem a federação: em 2025 e 2026, PSDB e Cidadania ficam sem orientação quando votam no bloco `Bl UniPpPsd...`. O nome atual do bloco cita a federação, mas a fonte não diz desde quando.
- Em 2025, metade dos votos é de votações em que a fonte lista o bloco sem a orientação preenchida.
- A data de saída conta como dia dentro do bloco. É o que os rótulos mostram: `Bl PlUniPpPsd...` vale até 2025-10-28, o dia da saída do PL, e `Bl UniPpPsd...` começa no dia seguinte.
