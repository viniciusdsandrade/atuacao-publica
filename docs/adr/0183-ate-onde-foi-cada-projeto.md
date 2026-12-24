# ADR-0183: Até onde foi cada projeto

- **Status**: Aceita
- **Data**: 2026-12-24
- **Amplia**: ADR-0155

## Contexto

O perfil de um deputado federal lista centenas de proposições. Projeto de lei, requerimento, emenda e parecer aparecem juntos.
A situação sai como a casa escreve: "Tramitando em Conjunto", "Aguardando Designação - Aguardando Devolução de Relator(a) que deixou de ser Membro". Quem quer saber o que virou lei precisa conhecer as 38 situações que os projetos têm na Câmara e as 46 que têm no Senado.
No Senado, a situação às vezes para no meio do caminho. A PEC 17/2019 consta como "remetida à Câmara dos Deputados", e o campo da norma gerada diz que ela é a Emenda Constitucional nº 115.

## Decisão

1. **O projeto da Câmara e do Senado ganha o campo `destino`**, com um de seis valores: `norma`, `outra_casa`, `vetado`, `tramitacao`, `apensado` e `encerrado`. Na tela: virou lei ou outra norma, enviado à outra casa, vetado, em tramitação, apensado a outro projeto e arquivado, rejeitado ou retirado.
2. **Só entra o que pode virar norma**: PL, PLP, PEC, PDL e projeto de resolução. Requerimento, emenda e parecer ficam sem destino.
3. **A classificação é do site e lê só campos da casa.** A situação oficial continua na tela, ao lado. Situação que a regra não conhece deixa o projeto sem destino.
4. **No Senado, a norma gerada vale mais que a situação.** Ela vem num campo próprio.
5. **O nome da norma só aparece quando a fonte diz qual é**, no campo `norma`. Na Câmara, ele sai do despacho "Transformado na Lei Ordinária 15134/2025". Se o despacho mais novo já fala de outra coisa, o site diz que virou norma e não diz qual.
6. **O projeto apensado tem classe própria.** Ele não está parado nem foi aprovado: anda junto com outro.
7. **A volta da Câmara não repete a lei.** O Senado lista "PL 1/2020" e "PL 1/2020 (Substitutivo-CD)" como dois processos. Quando os dois estão na lista da pessoa e o primeiro já traz a norma, o segundo fica sem destino.
8. **A linha diz quantos são os autores**, no campo `autores_total`, quando passam de um. Quem só assinou em apoio na Câmara aparece assim.
9. **Nada é contado por autor.** Continua valendo o item 12 do ADR-0155. O seletor "Até onde foi" não mostra número ao lado das opções, e nem o perfil nem o lado a lado têm total de projetos aprovados.
10. **A escolha fica no endereço**, `?destino=norma`, e entra no CSV. O perfil tem o link para os projetos que viraram norma.

## Consequências

- A regra fica no ETL, em `DestinoDoProjeto`, na normalização. Não há coleta nova.
- Situação nova da fonte cai em "sem destino", e não numa classe errada.

## Verificação

- Testes com as situações, os despachos e os resultados que as duas casas publicam, e com os casos que ficam sem destino.
- Conta à parte, em Python, a partir dos arquivos brutos: 718.606 registros da Câmara, sem diferença. No Senado, 62.647 registros, com diferença só na contagem de autores da PEC 1/2026. A fonte escreve um senador sem o partido, e o ETL conta certo.
- Fora os campos novos, só mudam 41 ementas da Câmara, que perdem um caractere invisível. A limpeza é do ADR-0171, posterior à cópia usada na comparação.
- 22 projetos sorteados foram conferidos nas APIs das casas, e 20 batem. O PL 1334/2019 foi arquivado no Senado depois da captura. No PL 387/2019, o arquivo da Câmara diz "Arquivada", e a API, "Aguardando Encaminhamento", com o mesmo despacho, que o declara prejudicado. O site lê o arquivo.

| Destino | Câmara | Senado |
|---|---|---|
| Virou lei ou outra norma | 661 | 436 |
| Enviado à outra casa | 1.041 | 723 |
| Vetado | 6 | 8 |
| Em tramitação | 19.034 | 5.247 |
| Apensado a outro projeto | 15.124 | não informado |
| Arquivado, rejeitado ou retirado | 6.355 | 1.377 |
| Sem destino | 354 | 102 |

São projetos apresentados de 2019 em diante, com autor que tem perfil no site.

## Alternativas consideradas

- Contar no perfil quantos projetos de cada pessoa viraram lei: descartado. O número vira ranking, e um projeto pode ter dezenas de autores.
- Percentual de aprovação: descartado, pelo mesmo motivo.
- Ligar o projeto da Câmara ao do Senado para seguir o caminho inteiro: descartado por ora. O número nem sempre é o mesmo, e a ligação precisa vir da fonte.
- Completar o número da lei da Câmara com a base de normas do Senado: descartado por ora. A lista de normas não traz o projeto de origem.
- Chamar a classe de "encerrado sem virar norma": descartado. O texto de um projeto arquivado pode ter entrado em outro que virou lei, e a fonte não diz.

## Limitações

- Na Câmara, só 93 dos 661 projetos trazem o nome da norma.
- O destino é o da última coleta. A casa pode demorar a registrar o que aconteceu na outra.
- O Senado não informa o apensamento nesta lista. O projeto que anda junto com outro sai como "em tramitação".
- As assembleias e as câmaras municipais ficam sem o campo.
