# ADR-0176: Decretos do Rio Grande do Norte pelo portal com HTTPS

- **Status**: Aceita
- **Data**: 2026-12-23
- **Altera**: ADR-0110 (endereço, identificador e data do ato) e ADR-0170 (uma fonte a menos sem TLS)

## Contexto

Os decretos do Rio Grande do Norte vinham do acervo do Gabinete Civil em `adcon.rn.gov.br`, que só responde por HTTP. Quem estivesse no caminho da rede podia trocar a resposta.

Conferido em 2026-12-23, de uma rede no Brasil:

- O portal do Gabinete Civil (`www.gabinetecivil.rn.gov.br`) tem a área "Documentos", com uma pasta de decretos normativos por ano. O endereço é HTTPS, com certificado válido, e o `robots.txt` permite a leitura.
- O acervo antigo parou no Decreto nº 36.028, de 2026-11-12. O portal tem os decretos seguintes, até o dia anterior à consulta.
- Cada documento traz o título, o arquivo e o dia do envio ao portal. A ementa vem na maioria.
- O dia do envio não é o da publicação. O mesmo documento foi reenviado até anos depois do ato.

Comparação dos dois, documento a documento, com a coleta inteira de 2022 a 2026:

| | Acervo antigo | Portal com HTTPS |
|---|---|---|
| Documentos | 4.848 | 4.975 |
| Decretos | 4.744 | 4.863 |
| Decretos que só estão aqui | 1 (nº 35.245) | 120 |
| Decretos sem ementa | 3 | 121 |

Dos 121 sem ementa no portal, 84 têm ementa no acervo antigo.

## Decisão

1. **O adaptador `executivorn` lê o portal com HTTPS.** São 25 documentos por página. A primeira página diz quantas são.
2. **O link de cada decreto passa a ser o arquivo no portal**, também por HTTPS.
3. **A data do ato é a do título, quando combina com a numeração.** Ela vale se fica a até 15 dias da data mediana dos decretos com número até dez acima ou abaixo. O título é digitado à mão, e o erro mais comum é no ano ("24.03.3023"): nesse caso, valem o dia e o mês do título com o ano da pasta. Sem data que combine, vale o dia do envio.
4. **O identificador passa a ser o número e a data do ato** (`rn-gac-32388-2022-12-30`). O portal não tem número de documento.
5. **A pasta vazia não troca a cópia boa.** A página do meio que vem sem documento é falha, e a fonte fica parcial. A pasta do ano novo, antes do primeiro decreto, responde vazia e não é falha.
6. **A cópia do acervo antigo, já coletada, completa o portal.** O decreto que o portal não traz, ou traz sem ementa, sai como estava, com o link de lá. O ETL não pede mais nada ao acervo antigo. A mesma regra cobre os dias entre esta mudança e a primeira coleta local com o código novo.
7. **As outras regras do ADR-0110 seguem**: título que não é de decreto fica de fora, a retificação só entra sem o decreto que corrige, e do documento repetido fica o de ementa mais longa.

## Consequências

- São 4.864 decretos, 120 a mais. Nenhum sai, e nenhum perde a ementa. Ficam 37 sem ementa, 35 deles de 2026.
- A resposta passa a ser cifrada e a vir de um servidor com identidade conferida (ADR-0170).
- Em 85 decretos, a data muda. Em 76, passa a ser a do ato, no lugar da data da publicação. Em nove, com o título ilegível ou longe dos vizinhos, vale o dia do envio: em sete, até quatro dias depois da publicação, e nos outros dois, 9 e 23 dias.
- 84 decretos seguem com o link do acervo antigo, em HTTP.
- Sem o cache antigo, num clone novo, esses decretos ficam sem ementa, e o nº 35.245 não entra.
- A coleta faz cerca de 200 consultas na primeira vez e cerca de 40 por dia depois, com um segundo entre elas.
- A fonte segue na coleta local (ADR-0034). Em 2026-12-23, seis sondas fora do país, em três provedores, não conectaram ao portal. A do Brasil conectou.

## ALEP: sem alternativa com HTTPS

A API de proposições da ALEP segue por HTTP. Conferido em 2026-12-23:

- `webservices.assembleia.pr.leg.br`, na porta 443, apresenta um certificado autoassinado, com o nome `BLACKHOLE`.
- `consultas.assembleia.pr.leg.br` tem HTTPS válido e a mesma API, mas exige reCAPTCHA. O projeto não contorna essa barreira.
- `transparencia.assembleia.pr.leg.br`, que já é a fonte das votações, não traz as proposições.

O caminho que resta é pedir à ALEP o certificado válido no servidor da API.

## Alternativas consideradas

- Seguir coletando os dois acervos: descartado. O antigo parou, e a leitura sem cifra continuaria.
- Ler a ementa que falta no PDF do decreto: descartado aqui. Pede um leitor de PDF e verificação própria, para 37 decretos.
- Pesquisa do portal (`/wp-json/documentos/v1/busca`): descartado. Ela pede palavra ou período, e a lista por pasta já traz tudo.
