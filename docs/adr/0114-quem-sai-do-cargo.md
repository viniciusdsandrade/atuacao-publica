# ADR-0114: Dado de quem sai do cargo

- **Status**: Aceita
- **Data**: 2026-12-03

## Contexto

O ADR-0059 mantém o perfil de quem sai da listagem da casa.
Ele não tratou do que a fonte faz com os dados dessa pessoa.
Na virada de 2027, muita gente sai ao mesmo tempo: no RS em 2027-01-31, no ES, no RJ e em SE em 2027-02-01.

Auditoria em 2026-12-03, com pedidos reais por quem já saiu, nas casas em que a coleta pede por pessoa:

| Casa e dado | O que a fonte faz | O que o código fazia |
|---|---|---|
| ALRS, gastos e votos | Responde 200 com "Não foram encontradas ocorrências", até nos meses do mandato: 12 páginas de gastos, de 10 ex-deputados, e uma de votos | Por até sete dias depois da saída, trocava a cópia pela página sem dado |
| ALES, cotas | O seletor só traz os gabinetes de hoje. A página do gabinete de quem saiu responde com o dado, sem o nome civil | Lia só os gabinetes do seletor e ligava pelo nome civil. As despesas de quem sai sumiriam do site |
| ALES, perfil | O endereço leva a outra página, com 200, sem partido, foto nem nome civil | Por até sete dias, trocava a cópia por essa página |
| ALERJ, verba de gabinete | A lista de meses continua. A fonte publica o mês depois do fim dele: em 2.552 meses, a mediana é de 63 dias, e o maior atraso, de 421 | A lista de quem saiu não renovava. Os últimos meses ficariam fora |
| ALESE, produção | Responde por seis autores fora da lista | A produção de quem saiu não renovava |
| CMSP, autoria | Responde por quatro ex-vereadores | As listas de quem saiu não renovavam |

- No RS, 5.365 lançamentos e 6.734 votos são de 2026. A perda seria a parte de quem não se reelegeu.
- No ES, com 15 dos 30 gabinetes fora do seletor e as páginas de 2026 sem o nome, restariam 1.317 dos 3.108 lançamentos.
- Nas demais assembleias, a coleta é por ano, legislatura, sessão ou mês, ou a fonte segue respondendo por quem saiu. Onde o perfil passa a dar 404, a cópia com conteúdo já ficava.

## Decisão

1. A resposta sem dado não troca a cópia que tem dado (`Coleta.obterSemPerder`). Cada adaptador diz o que é página sem dado. Vale a cópia, com a data dela, e a fonte fica parcial. Não conta como falha do servidor: as outras páginas seguem sendo pedidas.
2. A regra vale nos gastos e nos votos da ALRS e no perfil da ALES.
3. Na ALES, `cotas/ocupantes.json` guarda o nome civil e o deputado do último ocupante de cada gabinete que já esteve no seletor. A lista só cresce.
   - A normalização lê os gabinetes do seletor e os da lista.
   - A página com o nome de um deputado conhecido fica com ele. A página sem nome fica com o último ocupante. A página com o nome de outra pessoa não fica com ele.
   - A coleta renova os meses já coletados do gabinete que saiu do seletor e não pede mês novo.
   - A restauração da semente junta a lista do CI e a da semente, como faz com o histórico de deputados (ADR-0096).
4. Na ALES e na ALRS, a listagem da casa renova todo dia. O seletor das cotas da ALES também.
5. Quem saiu segue acompanhado por um ano, contado do último dia na listagem: a verba de gabinete da ALERJ e a produção da ALESE continuam renovando. Em um ano, o DOCIGP publicou 2.549 dos 2.552 meses.
6. Na CMSP, as três listas de autoria renovam toda semana, também as de quem saiu. O projeto segue tramitando sem o autor no cargo.

## Consequências

- Na simulação da virada do ES, os 3.108 lançamentos dos 30 deputados ficam.
- Pela coleta real de 2026-12-03 sobre o cache da semente, as duas casas saem com status `ok` e com os mesmos totais. Na ALRS entram seis votos do dia.
- Pedidos a mais: dois por dia na ALES e um na ALRS. Na ALERJ, as listas de meses de quem saiu, uma vez por semana.

## Limitações

- ALRS: o que o portal publicar depois da saída não entra. Fica o que foi coletado até lá, com até sete dias de atraso por página. A lista de gabinetes do mês traz o ex-deputado, com o mesmo id, e a página de gastos não responde por ele.
- ALES: a página sem nome civil foi vista num só gabinete, o 352. É o único id que falta entre os da legislatura.
- O que cada portal fará em 2027 é inferência, a partir de quem já saiu.
- Quem saiu antes da primeira coleta segue sem perfil (ADR-0059).
- O script da semente não foi ensaiado inteiro com a lista nova. A junção foi testada à parte.

## Alternativas consideradas

- **Só renovar a listagem todo dia**: descartada como proteção única. Depende de a listagem mudar antes do resto do portal, e de ela responder no dia.
- **Não renovar nada de quem saiu**: descartada. Perde os últimos meses da ALERJ e a situação das proposições.
- **Acompanhar sem prazo**: descartada. A lista de cada ex-deputado seria pedida para sempre, por três meses em 2.552.
- **Ligar o gabinete do ES pelo nome do seletor**: descartada. É o nome do gabinete, e não o civil, e some do seletor com a pessoa.
- **Listagem diária nas demais assembleias**: não feita. Nelas, a saída não apaga dado.
