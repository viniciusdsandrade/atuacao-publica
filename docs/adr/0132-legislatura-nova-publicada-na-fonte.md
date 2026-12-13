# ADR-0132: Legislatura nova publicada na fonte

- **Status**: Aceita
- **Data**: 2026-12-13

## Contexto

Os adaptadores das assembleias fixam no código a legislatura que cobrem (ADR-0071).
A cobertura da legislatura nova é trabalho de cada adaptador, depois da posse e com a fonte validada.

Até aqui, saber quando a fonte publica a legislatura nova dependia de conferir à mão, nas datas de posse.
O checklist da virada, em `docs/ROADMAP.md`, dava `/api/parlamentares/legislatura/` como lugar provável nas casas em SAPL, sem validação.

Em 2026-12-13, a consulta respondeu nas oito casas em SAPL: ALEAC, ALEAL, ALEAM, ALEPI, ALERO, ALERR, ALETO e ALPB.

- A ALEAL já publica a 21ª legislatura: id 36, de 2027-02-01 a 2031-01-31, ainda sem mandatos.
- As outras sete publicam só a legislatura em curso.

## Decisão

1. Nas oito casas em SAPL, a coleta lê a lista de legislaturas da fonte a cada execução.
2. A primeira legislatura que começa depois do fim da coberta é a legislatura nova.
   Com ela, a coleta conta os mandatos da nova na fonte.
3. O cursor da fonte (`_meta/{fonte}.json`) grava a legislatura nova: número, id, início, fim e mandatos.
   Mandatos nulos quando a consulta deles falhou.
4. O `alerta-coleta.sh` abre a issue "legislatura nova com mandatos: {fonte}" quando a fonte tem mandatos da legislatura nova.
   Sem mandatos, ela só fica no cursor: não há o que o adaptador possa cobrir.
5. A issue fecha sozinha quando o cursor perde a legislatura nova.
   É o que acontece quando o adaptador passa a cobri-la, e a fonte não tem outra depois dela.
6. O adaptador não muda de legislatura sozinho.
   O id, o número e as datas da nova são validados na fonte por quem atualiza o adaptador (ADR-0071).

## Consequências

- A fonte avisa quando registra os mandatos novos, em vez de a conferência esperar a data da posse.
- São duas consultas pequenas a mais por casa e por execução, e só uma enquanto a fonte não publica a legislatura nova.
- A falha da consulta deixa a fonte parcial, como todo dado complementar.

## Limitações

- Vale só para as casas em SAPL. Nas demais, a legislatura nova aparece em lugar diferente em cada portal, e segue no checklist da virada.
- O mandato registrado antes da posse abre a issue antes de haver o que cobrir. O texto da issue lembra que a cobertura vem a partir da posse.
- A legislatura publicada com início errado na fonte, antes do fim da coberta, não é vista.

## Alternativas consideradas

- **Trocar a legislatura no adaptador sozinho**: descartada. Os ids da legislatura no SAPL nem sempre seguem o número (ALEAC, ALEAL e ALETO), e a política editorial pede fonte validada antes de publicar mandato.
- **Abrir a issue já com a legislatura publicada sem mandatos**: descartada. Na ALEAL, ela ficaria aberta por semanas sem trabalho possível.
