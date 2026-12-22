# ADR-0152: Votações de todas as casas numa lista só

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0143 e ADR-0148

## Contexto

A busca nas votações é de uma casa por vez.
Quem quer saber onde se votou sobre saneamento precisa escolher uma casa, buscar, trocar de casa e buscar de novo. São 16 casas.
O ADR-0148 deixou essa falta registrada nas limitações.

Os arquivos já existem: cada casa tem uma lista por ano, com a proposição, a descrição, a ementa e a contagem dos votos.

## Decisão

1. **"Todas as casas" é a primeira opção do seletor de casa**, em `/votacoes?casa=todas&ano={ano}`. A página segue abrindo na primeira casa, como antes.
2. **Nenhum arquivo novo.** O navegador baixa a lista de cada casa e junta. Se uma delas não vier, a página mostra o erro, e não uma lista incompleta.
3. **Ordem.** Da votação mais nova para a mais antiga. No mesmo dia, na ordem do seletor: Câmara, Senado, assembleias e câmara municipal, em ordem alfabética dentro de cada esfera.
4. **A lista ganha a coluna `Casa`**, com o órgão embaixo. O nome da casa também entra na busca.
5. **O filtro por órgão some.** Cada casa dá nomes diferentes aos órgãos.
6. **Os anos são os de todas as casas somadas**, e "Todos" junta tudo.
7. **A busca sem resultado oferece as outras casas.** Na página inicial, a busca que não acha ninguém oferece a mesma busca nas votações.
8. A busca só prepara o texto de cada votação quando alguém digita. Abrir a lista não espera por isso.

## Consequências

- A mesma sigla aparece em várias casas. `PL 2/2025` é um projeto em cada uma, e a coluna `Casa` diz de qual.
- Nenhuma conta soma votos de casas diferentes. A página só junta as listas.
- As casas publicam coisas diferentes. A falta de resultado numa casa não quer dizer que ela não votou o assunto: 16 casas publicam o voto de cada parlamentar, e só a votação nominal entra.

## Alternativas

- **Um arquivo por ano com todas as casas.** Pouparia pedidos, mas repetiria dados já publicados.
- **Abrir a página em todas as casas.** Baixaria mais dados de quem só quer ver a Câmara.

## Verificação

Em 2026-12-22, com os dados do ensaio do ADR-0151, que tem 12 casas e 18.105 votações:

- Um ano de todas as casas pede 12 listas e soma no máximo 315 KB. Todos os anos são 57 listas e 1,3 MB.
- Com o processador limitado a um quarto, a lista de todos os anos abre em 0,4 s. A primeira busca leva 0,6 s, e as seguintes, menos de 0,1 s.
- A lista de 2025 de todas as casas tem as mesmas 4.604 votações, na mesma ordem, que uma conta feita em outra linguagem. A busca por "saneamento" em tudo dá as mesmas 71.
- Testes de navegador: troca de uma casa para todas com a busca mantida, casa sem resultado que segue em todas, busca da página inicial que segue nas votações e lista de uma casa que não vem.

## Limitações

- Todos os anos de todas as casas são dezenas de arquivos. Num celular com rede lenta, a lista demora.
- Não há filtro por estado. O nome da casa na busca faz esse papel.
