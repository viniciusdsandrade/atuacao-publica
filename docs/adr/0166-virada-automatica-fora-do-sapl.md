# ADR-0166: Virada automática nas casas fora do SAPL

- **Status**: Aceita
- **Data**: 2026-12-22
- **Revisa**: ADR-0071, decisões 2 e 4, e ADR-0134, que valia só para as casas em SAPL

## Contexto

As oito casas em SAPL já passam sozinhas para a legislatura nova no dia da posse (ADR-0134).
Nas outras 19 (17 que usam o histórico do ADR-0059, mais ALESP e ALMG), a virada dependia de mudar o código depois da posse, casa por casa.
Até lá, o reeleito e o estreante ficariam sem registro de exercício.

O que cada fonte informa:

- A CLDF escreve o número da legislatura na página da lista. A busca pela 10ª já responde, sem ninguém (2026-12-22).
- A API da ALMG aceita a pesquisa pela 21ª legislatura, que responde vazia (2026-12-22).
- A API da ALESP dá, em cada mandato, o número da legislatura e as datas.
- As demais listam quem está em exercício. Nem todas dizem de que legislatura.

Sem o número, a lista ainda diz algo: na legislatura nova entram vários nomes de uma vez.
Dos eleitos em 2026 para cada casa, entre 25% (MT) e 59% (MA) não estão nela hoje.
Fora da virada, a mudança é de um suplente ou outro.

## Decisão

1. A legislatura seguinte começa na posse que `contrib/mandatos.yaml` dá para a UF, com a fonte do ADR-0070. O número é o seguinte ao que o adaptador fixa. Ela acaba na véspera da posse de 2031.
2. Nas 17 casas do histórico, a lista é reconhecida como a da legislatura nova quando, da posse em diante, ao menos 15% dela, e nunca menos de três pessoas, nunca tinham sido vistas antes da posse.
3. Quem está na lista reconhecida ganha a marca `na_seguinte` no arquivo acumulado. A marca não sai: quem deixa o cargo depois segue com o mandato novo, fora de exercício.
4. O reeleito fica com os dois mandatos, e o anterior sai "Encerrado". O estreante fica só com o novo. Quem não voltou fica só com o anterior.
5. Se ninguém do arquivo acumulado foi visto antes da posse, a lista não é reconhecida: o arquivo foi refeito, e não dá para saber quem é estreante.
6. A CLDF só aceita a lista da 9ª e, da posse em diante, a da 10ª. A regra dos estreantes vale por cima.
7. Na ALMG, a 21ª é a atual desde que a pesquisa dela traga alguém, da posse em diante. A pesquisa vale mais que a ficha, que renova por semana.
8. Na ALESP, o mandato da 21ª conta da posse em diante, com as datas da fonte.
9. Da posse até a lista nova aparecer, a listagem renova a cada execução, em vez de uma vez por semana. O cursor da fonte mostra a legislatura que falta (ADR-0132).
   Se ela não aparece em sete dias, o `alerta-coleta.sh` abre a issue "posse sem lista nova: {fonte}", que fecha sozinha. A ALESP não tem esse aviso.
10. A ALEPA passa da 60ª para a 61ª legislatura, de 2023 a 2027. É o número da página de deputados e do regimento interno, segundo a notícia da própria casa sobre a aprovação dele.

## Verificação

- Normalização com os dados de hoje, no código anterior e no novo: iguais em todas as fontes, fora o número da ALEPA (41 deputados) e a fonte do mandato de 24 ex-deputados da ALMG, que passa a citar a pesquisa da legislatura deles.
- Ensaio em 2027-01-06, com `normalize` e `publish`: a página real da CLDF, com o número trocado para a 10ª e os sete eleitos que não estão na casa no lugar de sete que não voltam. Saem 24 distritais em exercício, os sete estreantes no perfil que já tinham como eleitos, e nenhuma posse sobrando.
- Ensaio em 2027-02-02: as listas reais das 17 casas, com um terço das pessoas tirado do arquivo acumulado, para fazer papel de estreante. As 17 passam para a legislatura nova.
- Aviso conferido em simulação, com um cursor de posse há 8 dias e outro de 3.
- Testes: a lista antiga no dia da posse com um suplente a mais não muda a legislatura; as duas listas no mesmo dia; quem sai meses depois; o arquivo refeito.

## Limitações

- O reconhecimento é uma dedução da lista, e não uma informação da fonte, nas casas que não escrevem o número. O mandato cita a lista em que a pessoa está.
- Quem assume no meio da legislatura sai com o mandato desde a posse geral, como já era na legislatura coberta (ADR-0059).
- A lista nova que entrar aos poucos no portal só é reconhecida quando os estreantes chegarem a 15%. Até lá, o eleito segue sem registro de exercício.
- Uma casa que mude o identificador do reeleito faz dele um estreante. O perfil segue um só, pelo vínculo com o TSE.
- Seguem à mão, por falta de fonte para conferir: a verba e as proposições da ALERJ (`legislature_id` e a base `scpro2327.nsf`) e a Mesa da ALMT. Na ALEMA, a Mesa pede a 21ª na posse, e a resposta não foi validada.
- A resposta da ALMG e da ALESP com a 21ª preenchida ainda não existe. O formato esperado é o da 20ª.
- O adaptador cobre uma legislatura além da fixada. A de 2031 pede constantes novas.

## Alternativas consideradas

- **Trocar a legislatura na data da posse, sem olhar a lista**: descartada. Portal que demora a atualizar daria mandato novo a quem não se reelegeu.
- **Comparar a lista com os eleitos do TSE**: descartada como regra. O nome da casa nem sempre é o da urna, e o eleito que vira secretário não aparece na lista.
- **Usar a data em que cada pessoa foi vista pela última vez**: descartada. A lista antiga e a nova podem ser lidas no mesmo dia, e quem saiu ganharia o mandato novo. A marca no arquivo resolve.
