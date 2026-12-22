# ADR-0156: Página do fornecedor

- **Status**: Aceita
- **Data**: 2026-12-22
- **Amplia**: ADR-0148 e ADR-0153

## Contexto

O perfil mostra com que empresa cada parlamentar registrou despesa. Não mostra quem mais registrou despesa com ela.
Para saber isso, é preciso abrir os perfis um por um.

Os dados já estão no site. No ensaio, são 2.097.613 registros com CNPJ de empresa, em nove casas. 33.223 das 78.143 empresas aparecem nas despesas de duas pessoas ou mais.

A fonte escreve o nome de muitos jeitos. A mesma companhia aérea aparece como "TAM", "Cia Aérea - TAM" e "LATAM Airlines Brasil". Uma rede tem até 272 CNPJs, um por endereço.

## Decisão

1. **Cada fornecedor tem uma página**, com quem registrou despesa com ele, quantos registros e a soma, por casa e por ano. O texto não diz que a pessoa pagou: em parte das casas, quem paga é a própria casa.
2. **O fornecedor é a empresa, pela raiz do CNPJ**: os oito primeiros dígitos, iguais na matriz e nas filiais. A página lista os CNPJs que aparecem.
3. **O nome é o mais frequente na fonte.** O site não consulta outra base para achar o nome oficial. A página abre o cadastro da Receita Federal com o CNPJ preenchido.
4. **As outras grafias aparecem na página e entram na busca**, até três. Cada uma precisa trazer palavra nova, vir de duas pessoas ou mais e passar de um registro a cada 500. Na conta de telefone, a fonte às vezes traz o titular da linha no lugar da empresa, e a grafia de uma pessoa só poderia ser o nome dela.
5. **As pessoas vão em ordem alfabética.** O site não ordena por valor nem por quantidade, e não lista os maiores fornecedores nem quem mais gastou. O arquivo da busca também vai em ordem alfabética.
6. **Cada linha leva aos registros da pessoa com aquele fornecedor**, que já trazem a data, o documento e a fonte de cada um. O filtro do perfil aceita o CNPJ com ou sem pontuação.
7. **A busca é por nome ou por CNPJ**, em `/fornecedores`. A lista só aparece depois que alguém digita.
8. **No perfil, o CNPJ de cada despesa leva à página do fornecedor.**
9. **Só entra CNPJ com os dígitos verificadores certos, e a raiz `00000000` fica fora.** A Câmara a usa em códigos de ramal, celular funcional e correio. A ALESP a usa para empresa estrangeira sem CNPJ, e juntaria Adobe, Slack e Twitter numa página só. Esses registros continuam no perfil, sem ligação.
10. **Nada novo é coletado.** A publicação soma os registros que já publica. Quem não tem perfil publicado não entra.
11. **Os arquivos são agrupados pelos três primeiros dígitos da raiz.** Um arquivo por fornecedor mais que dobraria o número de arquivos do site.

## Consequências

- 78.143 empresas de nove casas têm página: Câmara, Senado, ALEGO, ALMG, ALEPE, ALESP, ALAP, ALECE e ALERJ. São 982 arquivos novos, com cerca de 10 MB.
- O índice da busca tem 1,4 MB compactado. Só é baixado por quem abre a página de fornecedores.
- A publicação leva de 260 a 305 s na máquina de ensaio, com pico de 2,5 GB de memória. O limite do workflow é de 4 GB.
- 4.383 empresas têm outras grafias na página, 5.107 ao todo.
- 88.157 dos 88.200 CNPJs das despesas levam a uma página. Os outros 43 têm dígito errado ou a raiz `00000000`.

## Verificação

- **Conta à parte.** Um programa separado refez a soma a partir dos registros publicados: 2.097.613 registros com CNPJ de empresa, 423.709 linhas. Sem diferença em registros, soma, proveniência, CNPJs, nomes, pessoas e casas.
- **Ligações.** Todo CNPJ com ligação no perfil tem página, e nenhuma página fica sem ligação.
- **Navegador, com os dados do ensaio.** O CSV soma o mesmo que a tela. A primeira letra da busca leva 0,3 s com o processador seis vezes mais lento, e as seguintes, menos de 0,1 s.
- **Receita Federal.** O endereço abre a consulta com o CNPJ preenchido.
- **Testes.** `FornecedoresTest` e `SchemasTest` no ETL. No site, sete testes unitários e oito de ponta a ponta, com a acessibilidade das páginas novas, no Chromium, no Firefox, no Safari e no iPhone emulado.
- O ensaio usou os arquivos da cota da Câmara de 2026-12-21, com a correção do ADR-0157.

## Alternativas consideradas

- Uma página por CNPJ de 14 dígitos: descartado. A mesma rede apareceria em dezenas de páginas, e a pergunta "quem mais registrou despesa com esta empresa" ficaria sem resposta.
- Juntar fornecedores pelo nome: descartado. Há empresas diferentes de mesmo nome, e a mesma empresa com dezenas de grafias.
- Usar o cadastro de empresas da Receita Federal para o nome: descartado por ora. São dezenas de milhões de empresas em arquivos de vários gigabytes, para trocar a grafia de 78 mil.
- Mostrar os fornecedores com mais despesas: descartado. É uma lista de classificação, e a política editorial não as publica.
- Pôr o partido ao lado de cada pessoa: descartado. O gasto é da pessoa, e o partido de hoje pode não ser o da época.

## Limitações

- Só há CNPJ em nove casas. Nas outras, a fonte não o publica ou só dá o total por categoria.
- Despesa com pessoa física não entra: o CPF nunca é publicado.
- Empresas do mesmo grupo com raízes diferentes têm páginas separadas.
- CNPJ digitado errado na fonte, mas com os dígitos certos, leva à empresa errada.
- O nome pode ser o da despesa, e não o da empresa. O auxílio-moradia dos deputados federais traz o CNPJ da própria Câmara, e a página dela se chama "COMPLEMENTAÇÃO DO AUXÍLIO-MORADIA".
- O CNPJ com letras, emitido desde julho de 2026, não apareceu em 3.480 arquivos brutos conferidos, e a coleta não o lê.
