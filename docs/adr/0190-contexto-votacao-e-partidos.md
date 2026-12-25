# ADR-0190: página "Como funciona" e as regras de partidos antes de 1995

- Estado: aceito
- Data: 2026-12-24

## Contexto

As páginas de votação usam termos como PEC, urgência, destaque e Artigo 17. Quem consulta nem sempre os conhece.

A página de partidos começa na Lei 9.096/1995. Ela não diz o que houve antes.

## Decisão

1. **Uma página em Markdown**, `docs/COMO_FUNCIONA.md`, na rota `/como-funciona`, como as outras páginas de documento.
2. **Cada regra cita o artigo** da Constituição ou do Regimento Interno da Câmara. O texto oficial prevalece.
3. **Só o que o artigo diz.** Sem opinião sobre a regra e sem exemplo com pessoa ou partido.
4. **As regras antigas de partidos entram na página de partidos**, de 1937 a 1995, com o link de cada norma.
5. **Os nomes Arena e MDB** não estão no texto dos atos. A fonte é uma reportagem da Agência Câmara, citada na página.

## Verificação

- Os artigos foram lidos no texto oficial antes de resumir.
- Testes de ponta a ponta e de acessibilidade da rota nova.

## Alternativas consideradas

- **Explicação dentro de cada página de votação.** Repetiria o texto em milhares de páginas.
- **Lista dos partidos anteriores a 1965.** Falta fonte oficial conferida.

## Limitações

- O Senado, as assembleias e as câmaras municipais têm regimentos próprios, sem resumo.
- A página é manual. Mudança na Constituição ou no Regimento pede revisão do texto.
