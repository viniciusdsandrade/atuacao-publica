# ADR-0115: Agenda e despesas do Governo de São Paulo saem do ar

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ADR-0014 pôs no perfil do governador de São Paulo a agenda da SP-Agendas e as despesas do Portal da Transparência.
Uma auditoria do site, em 2026-12-03, achou dois defeitos.

**A agenda era de outras pessoas.**

- O perfil tinha 102 compromissos, capturados em 2026-11-03.
- A exportação da SP-Agendas traz os compromissos de todas as autoridades. O filtro aceitava a linha do órgão "Gabinete do Governador" e a linha com a palavra "governador" no assunto.
- Na cópia de 2026-11-28, o filtro aceita 105 compromissos distintos: 23 do Gabinete do Governador e 82 pelo assunto. São de 26 autoridades, a maior parte de secretarias. Nenhuma é o governador.
- Os 23 do Gabinete do Governador são de uma só pessoa, que não é o governador.
- A plataforma tem o cargo "GOVERNADOR" na lista de cargos do órgão. A consulta de agentes com esse cargo devolve uma lista vazia.
- A exportação ignora o período pedido em parte dos anos: os arquivos de 2023, 2024 e 2025 têm o mesmo conteúdo, com compromissos de 2025 em diante.
- O código punha "09:00" no compromisso sem hora, uma hora que a fonte não informou. Na exportação de 2026-11-28, toda linha tem hora.

**As despesas nunca foram coletadas.**

- O adaptador lia um arquivo `despesas.json` que nenhuma coleta baixava. O bloco sempre saiu vazio.
- O endereço que a documentação citava, `/Despesas/ExportarCsv`, responde HTTP 405 ao GET.
- A documentação e a nota do bloco diziam que o dado existia.

Outras fontes conferidas para a agenda do governador, em 2026-12-03:

| Endereço | Resultado |
|---|---|
| `www.saopaulo.sp.gov.br` | `robots.txt` com `Disallow: /`; redireciona para `www.sp.gov.br` |
| `www.sp.gov.br` | `robots.txt` aberto; as páginas devolvem o desafio do Incapsula no lugar do conteúdo |
| `www.agenciasp.sp.gov.br` | `robots.txt` aberto; `/agenda/` e `/agenda-do-governador/` respondem 404, e a busca não acha agenda do governador |

## Decisão

1. O adaptador `executivosp` deixa de coletar a SP-Agendas. A agenda do governador de São Paulo sai vazia.
2. O adaptador não lê mais despesas. Ele fica só com os atos normativos (ADR-0094).
3. O site diz, no bloco vazio da agenda, o que a SP-Agendas não traz. Nas despesas, diz que não há fonte validada.
4. A SP-Agendas e o Portal da Transparência seguem no catálogo, com o status "validado com limitação" e a limitação escrita.
5. A nota da agenda do Planalto deixa de aparecer no perfil de governador sem fonte de agenda.

## Consequências

- O perfil do governador de São Paulo perde os 102 compromissos, que eram de outras autoridades.
- A agenda volta quando houver fonte oficial que a publique e aceite leitura automática.
- As despesas de São Paulo seguem em aberto. A fonte nova passa por validação própria.

## Limitações

- A conferência da SP-Agendas é de 2026-12-03. Se a plataforma passar a listar o governador, o projeto não percebe sozinho.
- Os arquivos da exportação ficam no cache da coleta, sem uso.

## Alternativas consideradas

- **Manter a coleta com filtro pelo nome do governador**: descartada. A exportação tem o nome da autoridade, sem o cargo, e nenhuma linha é do governador. Seria coletar 7 mil linhas por dia para publicar zero.
- **Publicar os compromissos com a autoridade que a fonte informa**: descartada. São agendas de quem não tem perfil no site.
- **Ler `www.sp.gov.br` por trás do desafio**: descartada. O projeto não contorna desafio do servidor (ADR-0113, decisão 2).
