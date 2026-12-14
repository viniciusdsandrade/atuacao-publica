# ADR-0135: Cobertura federal desde 2019

- **Status**: Aceita
- **Data**: 2026-12-14
- **Amplia**: ADR-0009, na esfera federal

## Contexto

O ADR-0009 começou a cobertura em 2022-01-01. A 56ª legislatura (2019 a 2023) e o mandato presidencial de 2019 entravam pela metade.
Quem saiu da Câmara ou do Senado antes de 2022 ficava fora do site.

As fontes federais publicam 2019 a 2021 no mesmo formato de 2022, conferido em 2026-12-13:

- Câmara: arquivos anuais de votações, votos, proposições, autores, temas, eventos e presenças, e a cota parlamentar (`Ano-2019` a `Ano-2021`);
- Senado: CEAPS de 2019 a 2021 e a lista da 56ª legislatura;
- Senado: `/legislacao/lista` de 2019, para os atos da Presidência;
- Portal da Transparência: cartão de pagamento (`cpgf/201902`) e viagens (`viagens/2019`), e as emendas, que já vêm num arquivo único com todo o histórico.

A agenda da Presidência de 2019 não tem fonte: a página arquivada de 2019 no gov.br não responde (302).

Medida do tamanho: o site publicado tinha 486 MB sem compressão, e o artefato do Pages, 262 MB compactado. O limite do Pages é 1 GB.
Voltar até 2010 exigiria dividir o site. Fica fora deste ADR.

## Decisão

1. A cobertura federal começa em 2019-01-01 (`Camara.INICIO_DA_COBERTURA_FEDERAL`): a 56ª legislatura entra inteira, desde 2019-02-01.
2. O mandato presidencial de 2019 a 2023 entra com atos, cartão de pagamento e viagens desde 2019.
3. As emendas individuais entram dos orçamentos de 2019 em diante.
4. Ficam em 2022-01-01 (`Camara.INICIO_DA_COBERTURA`): os municípios, a agenda da Presidência e, como antes, as assembleias e os governos estaduais.
5. A regra "a cobertura só cresce" (ADR-0006) segue valendo.

## Consequências

- Entram 34 deputados e 12 senadores que só exerceram mandato antes de 2022. Exemplos: Roberto Pessoa (renúncia em 2020), Boca Aberta (perda do mandato em 2021) e Arolde de Oliveira (falecimento em 2020).
- Quem já estava no site ganha 2019 a 2021: votos, despesas, proposições, eventos, discursos e órgãos.
- O site publicado sobe de 486 MB para 630 MB sem compressão.
- A primeira carga da Câmara passa do orçamento de 40 minutos do passo. O detalhe por deputado entra ao longo de algumas execuções, e a fonte sai parcial enquanto isso. O alerta de coleta parcial só abre issue depois de 10 dias.

## Verificação

Ensaio local em 2026-12-14, com a coleta nova e o restante do cache da máquina:

- Câmara: 930 deputados normalizados, contra 896. O normalizado vai de 1,2 GB para 2,1 GB.
- Senado: 158 senadores, contra 146.
- Presidência: 6.420 atos, 2.172 deles de 2019 a 2021. O cartão de pagamento começa em 2019-01.
- CGU: 51.640 emendas individuais de 1.205 autores, desde o orçamento de 2019.
- O publish removeu 44 registros a mais por CPF ou e-mail no texto, quase todos títulos de eventos da Câmara de 2019 a 2021. É a guarda do ADR-0005.

## Limitações

- Agenda da Presidência de 2019 a 2021: sem fonte.
- A coleta local da Câmara parou com parte do detalhe por deputado: os números finais saem depois da primeira carga no CI.
- Assembleias, governos estaduais e municípios seguem em 2022.
