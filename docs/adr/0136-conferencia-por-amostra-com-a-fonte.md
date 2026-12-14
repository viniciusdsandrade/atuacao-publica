# ADR-0136: Conferência por amostra com a fonte oficial

- **Status**: Aceita
- **Data**: 2026-12-14

## Contexto

As conferências do ETL olham o próprio dado: o schema, a guarda de CPF e telefone, o frescor por bloco (ADR-0117) e o campo que esvaziou (ADR-0129).
Nenhuma compara o registro publicado com o registro oficial.
Um adaptador que lê a coluna errada passa por todas elas, se o valor lido tiver o formato certo.

Vários registros publicados guardam a URL do registro oficial na fonte (`url_origem`), e a fonte responde a essa URL com os mesmos campos.

## Decisão

1. Um comando `conferir`, depois do `publish`. Ele sorteia perfis publicados e, em cada um, um registro com URL de origem de um tipo conhecido. Pede de novo o registro oficial e compara os campos que a fonte também traz.
2. Tipos conferidos:
   - `camara-proposicao`: tipo, número, ano e ementa, em `/api/v2/proposicoes/{id}`;
   - `camara-voto`: o voto do deputado, na lista de votos da votação;
   - `senado-proposicao`: sigla, número, ano e ementa, em `/dadosabertos/processo/{id}`;
   - `sapl-materia`: número, ano e ementa, na API da matéria, nas casas em SAPL.
3. Oito amostras por tipo, por padrão (`ETL_CONFERENCIA_AMOSTRAS`). A semente do sorteio é o dia: a execução repetida no mesmo dia confere os mesmos registros.
4. A comparação ignora diferença de espaço e de quebra de linha. O texto da fonte limpo de CPF, telefone e e-mail (ADR-0005) também conta como igual.
5. O resultado vai para `_meta/conferencia.json`, publicado com o site, e para o resumo da execução.
6. O alerta abre uma issue por tipo com divergência, com o registro, o campo e os dois valores. Ela não fecha sozinha: a amostra muda a cada execução, e a ausência de divergência na amostra seguinte não prova que o defeito sumiu.
7. Fonte que não responde não abre issue aqui: o registro sai como "indisponível", e a falta de coleta já tem o seu alerta.
8. O passo não derruba o job nem segura o deploy.

## Consequências

- Até 32 pedidos a mais por execução, um por amostra.
- O leitor do site e quem audita o projeto veem, em `_meta/conferencia.json`, que registros foram conferidos contra a fonte e com que resultado.
- A divergência pode vir da fonte, que mudou o registro depois da captura. A issue pede para conferir os dois casos.

## Verificação

- Ensaio local em 2026-12-14, com o site publicado na máquina: 24 de 24 amostras iguais à fonte, 6 de cada tipo.
- Testes com respostas sintéticas: espaço e quebra de linha não divergem; o texto limpo de CPF confere; a ementa trocada diverge; o voto vem do deputado certo na lista da votação.

## Limitações

- Despesas, eventos e discursos ficam fora. As despesas vêm de arquivos anuais, sem URL por registro. Os outros dois ficam para depois.
- A amostra encontra o defeito sistemático, não o raro: com oito amostras, um erro em 1% dos registros dificilmente aparece.
