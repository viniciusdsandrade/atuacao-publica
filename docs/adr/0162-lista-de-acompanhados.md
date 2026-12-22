# ADR-0162: Lista de acompanhados, guardada no navegador

- **Status**: Aceita
- **Data**: 2026-12-22

## Contexto

Quem acompanha algumas pessoas tem de abrir perfil por perfil e lembrar o que já viu.
O site é estático. Não tem conta, não usa cookies nem rastreadores, e isso não deve mudar.

## Decisão

1. **O perfil ganha o botão "Acompanhar".** A lista fica no `localStorage`, com o identificador e o total de registros de cada bloco. Cabem 30 pessoas.
2. **A página `/acompanhados` mostra três coisas:** as pessoas em ordem alfabética, quantos registros entraram em cada bloco e os registros com data mais novos de todas.
3. **Novo é o que passou do total visto.** A conta não usa a data do registro: a fonte atrasada publica hoje um voto do mês passado, e ele também é novo no site. O total que diminuiu não conta.
4. **O ponto de partida só muda quando a pessoa usa "Marcar tudo como visto".** Recarregar a página não apaga a novidade.
5. **Um link leva a lista a outro aparelho.** Quem abre o link vê quantas pessoas ele traz e decide se acompanha.
6. **A página diz onde a lista fica** e que limpar o navegador a apaga.

## Consequências

- Os mesmos blocos e a mesma ordem para todos. Não há comparação nem conta entre pessoas.
- O servidor do site recebe só o pedido dos arquivos de perfil, como em qualquer visita.
- O link traz os identificadores das pessoas. Quem o compartilha mostra a lista.

## Verificação

- Testes unitários da leitura da lista, do link, da conta do que é novo e da ordem dos registros.
- Testes de ponta a ponta do botão, da novidade, da retirada e do link, e varredura de acessibilidade com a lista vazia e cheia.
- Telas com dados reais em 1280, 390 e 320 pixels, sem rolagem lateral.

## Alternativas consideradas

- Conta com e-mail: descartado. Pede servidor e guarda dado de visitante.
- Um arquivo RSS por pessoa: adiado. São mais de 3 mil arquivos por publicação, e o leitor de RSS pede cada um muitas vezes por dia.
- Trocar o ponto de partida a cada visita: descartado. Recarregar a página faria a novidade sumir.

## Limitações

- Alguns navegadores apagam o que o site guarda depois de dias sem visita. O link serve de cópia.
- Cada bloco traz só os 20 registros mais novos da pessoa. A lista completa está no perfil.
- Despesas e emendas entram na conta, e não na lista de registros: o arquivo do perfil não traz os lançamentos.
- Se a fonte tirar um registro e publicar outro, o total não muda, e nada aparece como novo.
