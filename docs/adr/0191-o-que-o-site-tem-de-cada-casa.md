# ADR-0191: o que o site tem de cada casa

- Estado: aceito
- Data: 2026-12-24

## Contexto

A cobertura muda de casa para casa. Há assembleias com votos nominais e outras só com proposições. Quem consulta só descobre abrindo perfil por perfil.

## Decisão

1. **O publish gera `casas.json`** com os registros publicados: casa, bloco, primeiro e último ano.
2. **A casa é o órgão da fonte** de cada registro, pelo catálogo. Perfil que passou por duas casas conta cada registro na casa certa.
3. **Entra toda casa do catálogo**, também a que não tem registro.
4. **Seis colunas**: votos nominais, despesas, proposições, discursos, presença e eventos, comissões e frentes.
5. **Sem contagem de registros.** Número por casa convidaria à comparação, e as casas publicam de formas diferentes.
6. **"Sem registro" não acusa a casa.** A página diz que o motivo pode ser da fonte ou do site e leva a Fontes.
7. **Federais, estaduais e municipais**, cada grupo em ordem alfabética.

## Verificação

- Testes do ETL: anos, data fora de propósito, casa sem registro e órgão que não é casa.
- Testes do site: o texto de cada período e a tabela na página.

## Alternativas consideradas

- **Tabela escrita à mão.** Ficaria desatualizada a cada coleta.
- **Motivo de cada falta na tabela.** Exigiria manter à mão o que os ADRs já contam.

## Limitações

- Um só registro num ano marca o ano.
- A tabela descreve o site, e não tudo o que a casa publica.
