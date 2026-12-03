# ADR-0105: O arquivo do período corrente pode faltar

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O projeto começou em novembro de 2026 e nunca passou por uma virada de ano.
O ensaio da virada rodou `normalize` com `ETL_AGORA=2027-01-01` sobre os dados coletados até 2026-12-03:

- a Câmara, o Senado e o Executivo federal falharam, com "arquivo bruto ausente" de 2027;
- sem a Câmara e o Senado, a trava do ADR-0006 bloqueia o `publish`, e o site inteiro para no dado da véspera.

Conferido nas fontes em 2026-12-03, para o ano de 2027:

| Arquivo | Resposta |
|---|---|
| Câmara, arquivos anuais (votações, proposições, eventos) | 404 |
| Câmara, cota (`Ano-2027.json.zip`) | 404 |
| Senado, CEAPS (`despesa_ceaps_2027.csv`) | 404 |
| Congresso, vetos do ano (`/materia/vetos/2027`) | redireciona para um arquivo que não existe (404) |
| Senado, votações e discursos; legislação federal | 200, com a lista vazia |
| Agenda de SP, agenda e decretos de MG, decretos de GO | 200, com a lista vazia |
| Câmara, `orgaosDeputados-L58.json` e `/legislaturas/58` | 200 |
| Câmara, `/legislaturas?data=2027-02-01` | 200, com a lista vazia |

Os quatro arquivos com 404 eram obrigatórios na coleta. Não há garantia de que existam em 1º de janeiro.
A cota da Câmara e o CEAPS só têm conteúdo depois dos primeiros lançamentos do ano.

A API da Câmara também não devolve, pela data, a legislatura que começa em 2027-02-01. A resposta vazia seria gravada por cima da anterior e derrubaria a normalização e o vínculo dos eleitos.

A segunda coleta do mesmo arquivo inexistente contava como falha: a cópia vazia da véspera valia como cópia anterior, e a fonte ficava `parcial`.

Dois adaptadores tinham o ano de 2026 fixo: a ALESC (despesas) e a ALMG (verba indenizatória e proposições). As duas legislaturas vão até 2027-01-31, e janeiro de 2027 ficaria fora.

## Decisão

1. O arquivo do ano corrente que a fonte ainda não publicou é aceito como vazio, na Câmara, no Senado (CEAPS) e nos vetos. O mesmo vale para os órgãos da legislatura corrente da Câmara e para a lista da legislatura corrente do Senado.
2. O arquivo de ano fechado segue obrigatório: a falta dele é perda de dado.
3. Na normalização, o arquivo do período corrente pode faltar no cache. O bloco sai sem os registros do período, e o resto da fonte é publicado.
4. O recurso que segue inexistente não conta como falha. A cópia vazia é renovada.
5. A resposta sem legislatura não substitui a anterior. A fonte fica `parcial`, com o motivo no cursor, e vale a legislatura anterior.
6. A ALESC e a ALMG passam a cobrir até o ano corrente, no limite da legislatura.

## Consequências

- Com `ETL_AGORA=2027-01-01` e os dados de dezembro, nenhuma fonte falha na normalização. Com `ETL_AGORA=2027-02-01`, faltava só a lista da 58ª legislatura do Senado, e a falta dela derrubava a casa inteira.
- Se a Câmara demorar a publicar os arquivos de 2027, o site segue atualizado, só sem a atuação do ano novo.
- A agenda do Executivo e os demais usos de `obterOuVazio` deixam de ficar `parcial` por um dia que segue sem página.

## Limitações

- Não validado: o dia em que cada arquivo de 2027 aparece.
- O TSE pede os arquivos do ano eleitoral corrente. Em janeiro de 2028, `consulta_cand_2028.zip` pode não existir, e a coleta do TSE falharia até ele aparecer. Fica registrado no checklist.
- A coleta com data futura não pode ser ensaiada: `ETL_AGORA` não vale para o `fetch`, para não pedir às fontes uma data simulada. A resposta das fontes para 2027 foi conferida uma a uma.

## Alternativas consideradas

- **Tornar opcional todo arquivo da Câmara e do Senado**: descartada. A perda de um ano fechado passaria sem erro.
- **Pular a Câmara e o Senado no `publish` quando faltarem**: descartada. O site perderia os perfis, que é o que a trava do ADR-0006 impede.
- **Calcular a legislatura pela data, sem a API**: descartada. A legislatura e as datas dela vêm da fonte.
