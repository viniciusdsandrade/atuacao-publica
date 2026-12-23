# ADR-0174: Angular 22 no site

- **Status**: Aceita
- **Data**: 2026-12-23
- **Altera**: ADR-0004 (versão do Angular e do TypeScript)

## Contexto

Em 2026-12-23, o Dependabot tinha 25 alertas abertos, todos em pacote de ferramenta de build: 18 de severidade alta e 7 média.
Nenhum desses pacotes chega ao site publicado. Eles rodam na máquina que monta o site.
Parte da correção pede versões que o Angular 21 não aceita: o `@angular/cli` 21 exige o `glob` 13, e a correção está no 14.
Oito PRs do Dependabot tentavam trocar esses pacotes um a um. Três deles falhavam no CI.

## Decisão

1. **O site passa ao Angular 22.3 e ao TypeScript 6.0**, pela migração oficial (`ng update`).
2. **Os componentes ficam com a detecção de mudança `Eager`, declarada em cada um.** No Angular 22 o padrão passou a ser `OnPush`. A migração escreve o valor antigo para o comportamento não mudar.
3. **Três remendos da migração saem.** O invólucro `$safeNavigationMigration` não faz falta: `data` e `moeda` já tratam valor ausente. Os dois diagnósticos que ela desliga ficam ligados, e o projeto compila sem aviso deles.
4. **O aviso de tamanho do pacote inicial sobe de 500 kB para 520 kB.** Com o Angular 21 eram 498 kB, e com o 22 são 510 kB. O que o visitante baixa, comprimido, caiu de 130 kB para 126 kB. O limite que derruba o build segue em 1 MB.
5. **Vale o prazo de sete dias do ADR-0168.** Entraram a 22.3.3 e a 22.3.1, e não a versão publicada na semana.
6. **Os oito PRs do Dependabot que esta troca substitui são fechados.**

## Consequências

- `npm audit` não acusa vulnerabilidade.
- A árvore de dependências tem 414 pacotes, todos do registro oficial e com hash. Nenhum pacote novo pede script de instalação.
- Os alertas voltam a servir de sinal: o próximo que abrir é novo.

## Verificação

- 110 testes unitários.
- 375 testes de navegador e de acessibilidade no Chromium, no computador e no celular.
- 563 testes no Firefox, no WebKit e no iPhone simulado, que ficam fora do CI.
- Os testes cobrem a política de conteúdo com Trusted Types (ADR-0172).

## Alternativas consideradas

- Forçar as versões corrigidas com `overrides` no Angular 21: descartado. O `@angular/cli` 21 não foi testado com elas.
- Trocar os componentes para `OnPush` na mesma mudança: descartado. É mudança de comportamento e pede verificação própria, tela por tela.
