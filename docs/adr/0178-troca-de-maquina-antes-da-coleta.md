# ADR-0178: Troca de máquina antes da coleta

- **Status**: Aceita
- **Data**: 2026-12-23
- **Amplia**: ADR-0169 e ADR-0175

## Contexto

Em sete das 14 coletas completas de 2026-12-14 a 2026-12-23, o runner do GitHub não completou conexão com um grupo de portais oficiais. O ADR-0175 deixou a causa como hipótese: a máquina que o GitHub sorteia para cada execução.

Medida de 2026-12-23, às 23:39 UTC: 16 máquinas, no mesmo minuto, abriram a conexão TLS com 18 portais, duas vezes cada.

| Máquinas | Portais sem conexão |
|---|---|
| 11 | nenhum, fora o da ALMT |
| 3 | 13 ou 14: Senado, Câmara, gov.br, TCE-SP, Goiás, Acre e os cinco SAPL |
| 1 | 11: os mesmos, sem a Câmara e o gov.br, e com a ALERJ |
| 1 | 4: Câmara, TCE-SP e Mato Grosso do Sul |

- **A causa é a máquina.** Em `centralus` e em `southcentralus`, uma máquina falhou e outra, na mesma região e no mesmo minuto, alcançou tudo.
- Quem falhou na primeira volta falhou na segunda. A conexão mais lenta que se completou levou 4 segundos.
- O portal da ALMT (`www.al.mt.gov.br`) não abriu em nenhuma das 16.
- Os registros das coletas mostram o mesmo: a fonte falha desde a primeira conexão, com zero arquivos baixados.

Que o bloqueio seja pelo IP da máquina é o mais provável, mas não foi provado: o registro não traz o IP.

## Decisão

1. **O job da coleta testa a conexão antes de tudo.** `scripts/sonda-conexao.sh` abre a conexão TLS com os portais das fontes pedidas, sem pedir página. Leva poucos segundos na máquina boa e cerca de 20 na ruim.
2. **A lista tem só os portais que falham por máquina** (`scripts/portais-da-sonda.txt`): 15 hosts de 14 fontes. Portal que nenhuma máquina alcança fica fora, e o da coleta local também.
3. **Dois portais sem conexão, ou o único testado, trocam a máquina.** Um só, entre vários, é portal fora do ar: trocar não resolve.
4. **São até três máquinas.** Cada uma é um job: `coleta`, `coleta-2` e `coleta-3`, com os mesmos passos, por âncora YAML. O job seguinte só roda se o anterior pediu a troca.
5. **A terceira coleta de qualquer jeito.** A fonte sem conexão fica com a cópia anterior, e a segunda coleta do dia (ADR-0175) tenta de novo, também com até três máquinas.
6. **A máquina que não coleta não toca em nada.** Sem a variável `FONTES`, nenhum passo depois do teste roda, nem os que levam `always()`. Ela não restaura nem grava o cache, não publica e não abre alerta.
7. **Falha não é troca.** Se a coleta ou a publicação falha numa máquina, a execução para, como antes.

## Consequências

- Cada troca custa menos de um minuto. Antes, a coleta gastava mais de uma hora e saía sem o Senado e a Câmara.
- Os jobs depois da coleta passam a conferir cada resultado de forma explícita. Sem isso, o GitHub pula tudo o que vem depois de um job pulado.
- Passo novo no job `coleta` precisa de `env.FONTES` no `if`. A regra está no `AGENTS.md`.
- O registro de cada execução passa a dizer quantos portais a máquina alcançou.

## Verificação

- `scripts/sonda-conexao.sh` com um `openssl` simulado, em 13 casos: máquina boa, máquina ruim, última máquina, só a Câmara, um portal fora do ar, fonte única, certificado recusado, `nenhuma`, fonte fora da lista e nome inválido, entre outros.
- Sete ensaios no GitHub, num ramo à parte, com os `if`, os `needs` e as âncoras do `dados.yml` e passos que só escrevem o nome: primeira máquina boa, segunda, terceira, falha na primeira, falha na segunda, CI vermelho e o teste real.
- No ensaio com o teste real, a primeira máquina alcançou 5 de 15 portais e parou em 29 segundos. A segunda alcançou os 15 e seguiu.
- actionlint e zizmor sem achado, também na versão com as âncoras expandidas.
- A execução real está no `docs/ROADMAP.md`.

## Limitações

- As três máquinas podem ser ruins. Com a proporção medida, 5 em 16, isso daria cerca de 3 execuções em 100. Com a das coletas completas, 7 em 14, cerca de 12 em 100.
- O teste vale para o começo da execução. Portal que cai no meio da coleta segue com a regra de antes.
- A medida é de um dia só.

## Atualização em 2026-12-24: o TSE recusa parte das máquinas

O TSE aceita a conexão e responde HTTP 403 a parte das máquinas. O teste de conexão não via isso.

Medida às 00:48 UTC, em outras 16 máquinas, com o agente identificado do projeto:

- Quatro receberam 403 nas duas voltas, nos arquivos de 2022 e de 2026. As outras 12 receberam 200.
- As quatro também não alcançavam os outros portais: de 1 a 2, dos 15. Duas máquinas alcançavam poucos portais e eram aceitas pelo TSE.
- Nas coletas de 2026-12-17 a 2026-12-23, a recusa apareceu em seis, uma delas sem outra falha de conexão.

O que muda:

1. A lista do teste aceita um caminho por portal. Com ele, o teste pede o cabeçalho do arquivo, e o 403 conta como portal sem acesso. Só o TSE usa.
2. A segunda coleta do dia (ADR-0175) pede também o TSE quando ele recusou a máquina.
3. O agente continua identificado, e o limite de três máquinas vale também aqui. Se as três forem recusadas, fica a cópia anterior.

## Alternativas consideradas

- Testar num job à parte: descartado. O job seguinte sairia de outra máquina, e o teste não valeria para ela.
- Matriz com três máquinas em fila: descartado. Uma máquina não lê a saída da anterior sem consultar a API, e as três sempre rodariam.
- Mover a coleta para um workflow reutilizável: descartado. A lista de segredos se repetiria três vezes.
- Escolher a região do runner: não existe no runner gratuito, e a região não separa os casos.
- Só a segunda coleta: ela segue, mas corrige horas depois e podia cair em outra máquina ruim.
