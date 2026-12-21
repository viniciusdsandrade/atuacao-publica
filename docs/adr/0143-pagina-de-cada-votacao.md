# ADR-0143: Uma página para cada votação nominal

- **Status**: Aceita
- **Data**: 2026-12-21

## Contexto

O site publica 1,6 milhão de votos, mas só pelo lado da pessoa: cada perfil lista os votos dela.
Quem pergunta "como cada um votou nesta matéria?" não tinha resposta, embora o dado já estivesse publicado, espalhado em milhares de arquivos.

## Decisão

1. **O `publish` junta os votos por votação.** A entrada são os votos dos perfis que acabaram de passar pelo schema, pela guarda de dado pessoal e pela trava do ADR-0006. Não há coleta nova nem fonte nova.
2. **Três tipos de arquivo**, cada um com schema:
   - `votacoes/index.json`: casas, anos e totais;
   - `votacoes/{casa}-{ano}.json.gz`: as votações de uma casa em um ano, sem os votos;
   - `votacoes/{casa}/{votação}.json.gz`: uma votação, com o voto de cada pessoa.
3. **A chave é a casa mais o `votacao_id`.** A casa é o começo do `fonte_id`. O nome do arquivo sai do id: maiúscula vira `~` e minúscula, e outro caractere vira `~~` e o código. Assim `5QgL2` e `5qgL2` não colidem em disco que ignora a caixa, e o site chega à votação só com o que está no voto do perfil.
4. **Duas páginas no site.** `/votacoes` lista por casa, ano e órgão, com filtro por texto. `/votacao/{casa}/{id}` mostra a contagem, a tabela por partido na data, a orientação e o voto de cada pessoa. O voto no perfil liga para a votação.
5. **Sem juízo.** Partidos e pessoas saem em ordem alfabética. Não há percentual, ranking nem marca de quem seguiu ou contrariou a orientação. As duas informações ficam lado a lado.
6. **A conta é do site, e a página diz isso.** Só entra quem tem perfil. O placar oficial é o da casa.
7. **O voto sai como a fonte escreve.** No Senado, a sigla vem com o nome que a própria fonte dá. A UF só aparece na Câmara e no Senado, pelo mandato que cobre a data.

## Consequências

- O `publish` passa a gravar mais um arquivo por votação. No ensaio local, com dez das dezesseis casas: 17.903 votações, 17.955 arquivos e 85 MB. O tempo foi de 4min03s para 4min12s, dentro do mesmo limite de memória.
- Documento fora do schema vira rejeição, como nos perfis. A votação some da lista, e o voto continua no perfil.
- Na tabela de votos do perfil, a votação sem proposição na fonte passa a mostrar o começo da descrição. Na ALEGO, a coluna inteira dizia "sem registro na fonte".
- Com proposição, a descrição aparece abaixo dela. Sem isso, cinco votações da mesma PEC no mesmo dia saem com a mesma data e o mesmo nome.
- A Câmara vota a proposição apensada dentro da matéria principal, e o número da apensada só aparece por extenso na descrição. O filtro da lista de votações traduz esse trecho para a sigla: `PEC 26/2026` acha votações que saem com o nome `PEC 287/2016`. O destaque cuja descrição não cita matéria continua fora dessa busca.
- A página expôs um defeito antigo na proposição das votações da Câmara, corrigido no ADR-0144.

## Verificação

- Testes em `VotacoesTest`, `SchemasTest` e `votacoes.test.ts`. O nome do arquivo tem os mesmos casos nos dois lados.
- Testes de navegador nas duas páginas, com axe nos temas claro e escuro, no desktop e no celular.
- Ensaio local em pasta isolada, com os dados da coleta:
  - os 43.306 arquivos de perfil são iguais aos do `publish` anterior, fora a data de geração;
  - os 1.599.057 votos das votações são os mesmos dos perfis, um a um;
  - na Câmara, 3.915 das 3.916 votações do arquivo oficial estão no site e são iguais em todas as contagens. A que falta é de janeiro de 2019, da legislatura anterior.

## Limitações

- Onde a cobertura de perfis é parcial, a conta é menor que o placar. É o caso de 2022 na ALEPA e na ALRS, em que só há perfil de quem continuou na legislatura seguinte.
- A ALESC, a ALRS e as comissões da ALESP não informam o partido na data. Nelas não há tabela por partido.
- Em votação secreta, a fonte diz quem votou e não como. A Câmara deixa o voto vazio, o Senado escreve `Votou`, e a ALEGO, `Secreto`.
- Em algumas votações da Câmara, o placar escrito na descrição não é o dos votos do arquivo. O site mostra os dois como vieram.
