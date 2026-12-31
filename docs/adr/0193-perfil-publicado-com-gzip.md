# ADR-0193: perfil publicado com gzip

- **Status**: Aceita
- **Data**: 2026-12-31
- **Altera**: ADR-0002 (endereço do arquivo do perfil)
- **Amplia**: ADR-0169

## Contexto

O GitHub Pages aceita até 1 GB por site. O alerta do ADR-0169 dispara acima de 900 MB.

O site montado passou do alerta em 2026-12-25, com 902 MB em 126.948 arquivos. Acima do limite, o deploy pode ser recusado.

Medição do site publicado em 2026-12-31, pela lista de arquivos do pacote enviado ao GitHub Pages:

| Parte | Arquivos | MB |
|---|---|---|
| Perfil de cada pessoa, `politicos/{id}.json`, sem compactar | 3.095 | 247,9 |
| Detalhe de cada perfil, por ano, já com gzip | 43.574 | 354,1 |
| Páginas HTML (ADR-0165 e ADR-0188) | 44.650 | 153,2 |
| Votações | 27.042 | 68,3 |
| `_meta`, com o cursor de cada fonte | 60 | 29,7 |
| Emendas | 7.460 | 28,5 |
| Fornecedores | 983 | 10,5 |
| O resto: site, mapa do site, índice e listas | 84 | 10,3 |
| Total | 126.948 | 902,6 |

O perfil era o único arquivo grande sem compactar. Detalhes, votações, emendas e fornecedores já saem com gzip.

## Decisão

1. **O perfil sai em `politicos/{id}.json.gz`.** O conteúdo é o mesmo. O arquivo sem compactar deixa de existir.
2. **As regras do schema não mudam.** Ele valida o conteúdo descompactado, como no detalhe.
3. **O site lê o perfil como lê o detalhe.** Recebe os bytes e descompacta com a função nativa do navegador.
4. **O pedido adiantado do perfil entrega os bytes.** O `arranque.js` não descompacta: quem lê é o site, num lugar só.
5. **As páginas apontam para o arquivo novo.** O HTML do perfil anuncia o arquivo como `application/gzip`. O `llms.txt` e a página de dados abertos dizem que ele é compactado.
6. **O relatório da execução cita o caminho novo** nos registros rejeitados.
7. **A conferência por amostra (ADR-0136) lê o perfil pelo caminho que o `publish` grava.** O caminho fica num lugar só do ETL.
8. **O índice, `fontes.json`, `casas.json` e `_meta` seguem sem compactar.** A segunda coleta, a conferência do site e os scripts do cache leem esses arquivos direto.

## Consequências

- Os 3.095 perfis publicados em 2026-12-31 caem de 247,9 MB para 33,2 MB. O site vai a cerca de 688 MB.
- A issue do alerta de tamanho fecha sozinha na publicação seguinte.
- Para quem navega, o tamanho baixado não muda. O GitHub Pages já entregava o JSON compactado: medido num perfil de 173 KB, a resposta tinha 25 KB. O ganho é no tamanho guardado.
- O endereço `dados/politicos/{id}.json` passa a responder 404. Quem lê por programa troca o endereço e descompacta.
- Na publicação da troca, quem está com o site aberto segue com o código antigo, que pede o arquivo antigo. O perfil aparece como "Perfil não encontrado" até a página ser recarregada. O GitHub Pages guarda cada página por dez minutos.
- Quem abre o endereço do arquivo no navegador recebe um download, e não o texto. O link do perfil avisa: "JSON do perfil (compactado)".
- O navegador sem `DecompressionStream` já não abria detalhe, votação, emenda nem fornecedor. Passa a não abrir o perfil. Chrome 80, Firefox 113 e Safari 16.4 têm a função, e o build do site só atende versões mais novas que essas.
- A página HTML de cada perfil segue com o resumo, sem depender do arquivo.

## Verificação

- Testes do site: o gerador lê o perfil compactado do disco, e o `link` da página declara `application/gzip`.
- Ponta a ponta: o perfil abre pelo pedido adiantado, com um pedido só; a falha de rede oferece tentar de novo; o perfil que não existe responde "Perfil não encontrado".
- Ensaio do `publish` numa cópia dos dados reais, com o código de antes e com o de depois, e do gerador de páginas sobre o resultado. Os números estão em `docs/ROADMAP.md`.
- A conferência por amostra, no mesmo ensaio, acha os registros no perfil compactado. Com o código anterior, não achava nenhum.
- Publicação de 2026-12-31: o site passou de 902,6 MB para 688,0 MB, nos mesmos 126.948 arquivos. No ar, o perfil compactado responde 200, e o endereço antigo, 404.

## Alternativas consideradas

- **Mudar a hospedagem.** É o caminho para passar de 1 GB. Depende de domínio e de custo, que são decisão do mantenedor (`docs/planos/SEGURANCA_DO_DEPLOY.md`, fases 1 e 2).
- **Tirar listas do perfil**, como `recentes` e `fontes`. Muda o schema e as telas, e rende menos.
- **Um segundo site só para os dados**, em outro repositório. Seriam duas publicações para manter iguais, com credencial entre repositórios.
- **Publicar os dois arquivos**, o simples e o compactado. O site cresceria.
- **Compactar o `_meta`.** Renderia 25 MB, mas a segunda coleta lê esses arquivos com `curl`, e os scripts do cache, com `jq`.

## Limitações

- O ganho é de uma vez. O site segue crescendo com os dados, e a virada de legislatura traz perfis novos.
- O limite do GitHub Pages continua o mesmo.
