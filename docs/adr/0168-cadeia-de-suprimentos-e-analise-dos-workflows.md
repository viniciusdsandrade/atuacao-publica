# ADR-0168: Cadeia de suprimentos, análise dos workflows e configurações do repositório

- **Status**: Aceita
- **Data**: 2026-12-22

## Contexto

O site é estático: não tem servidor de aplicação, banco de dados, login nem cookie (ADR-0001).
O que pode ser atacado é o caminho até ele: a conta, o repositório, a pipeline e as dependências.
O diagnóstico de 2026-12-22 mediu esse caminho.

- O `SECURITY.md` manda relatar vulnerabilidade pela aba Security, e o relato privado estava desligado.
- A varredura de segredos e o bloqueio de push com segredo estavam desligados. O gitleaks do CI roda depois do push, quando o segredo já é público.
- Os alertas de dependência estavam desligados. Não havia `dependabot.yml` nem análise de código.
- A política do repositório aceitava ação de qualquer autor, por tag. A fixação por SHA era prática, e não regra.
- O npm instalava com os scripts de instalação ligados e aceitava versão publicada há minutos.
- O wrapper do Maven baixava a distribuição sem conferir hash.
- Os três jobs do `ci.yml` não tinham limite de tempo. Em 2026-12-22, o job `web` ficou 16 minutos parado na instalação do navegador de teste.

## Decisão

1. No repositório, ficam ligados: o relato privado de vulnerabilidade, a varredura de segredos com bloqueio de push, os alertas e as correções de segurança do Dependabot, e a análise de código do GitHub (CodeQL, configuração padrão) para workflows, Java e TypeScript.
2. A política de ações só aceita ação do próprio GitHub, fixada pelo SHA completo.
3. `.github/dependabot.yml` abre um PR por semana e por ecossistema: ações, npm (`web`) e Maven (`etl`). A versão nova espera sete dias. A correção de segurança não espera.
4. `web/.npmrc` desliga os scripts de instalação dos pacotes (`ignore-scripts=true`) e só resolve versão publicada há sete dias ou mais (`min-release-age=7`).
5. Com os scripts desligados, o npm também deixa de rodar `prebuild` e `prestart`. A cópia dos documentos passa para dentro de `build` e de `start`.
6. O `package.json` lista, em `allowScripts`, os cinco pacotes que trazem script de instalação, todos com `false`.
7. O wrapper do Maven confere o SHA-256 da distribuição (`distributionSha256Sum`).
8. O job `segredos e privacidade` roda o actionlint e o zizmor, baixados com hash conferido, como o gitleaks. O zizmor roda no modo `pedantic`, mais rigoroso que o padrão.
9. Cada permissão de workflow leva o motivo na mesma linha. O zizmor exige isso nesse modo.
10. Os três jobs do `ci.yml` ganham limite de tempo: 10, 20 e 30 minutos. A instalação do navegador de teste ganha 12.
11. O `package-lock.json` foi atualizado dentro das faixas do `package.json`.
12. A análise de código abriu dois alertas, corrigidos aqui: uma soma de `long` guardada em `int`, em `Cgu.java`, e uma remoção de marcas HTML por expressão regular, em `web/paginas/documento.ts`.

## Verificação

- Configurações relidas pela API do GitHub em 2026-12-22: as cinco proteções ligadas, a política de ações restrita ao GitHub com SHA obrigatório, e o token padrão dos workflows só de leitura.
- actionlint 1.7.12 e zizmor 1.33.1 nos três workflows: nenhum achado.
- Wrapper do Maven: com o hash certo, roda. Com o hash trocado, para com erro.
- Com as duas opções do npm: `npm ci`, o build, os 110 testes unitários e os 375 testes E2E do perfil do CI passam.
- Ensaio do `min-release-age` no npm 12.2.3, com um pacote publicado na véspera. O `npm ci` instala o que o `package-lock.json` fixa, mesmo com menos de sete dias. O `npm install` de uma faixa escolhe a versão mais nova com sete dias ou mais. O da versão exata mais nova falha.
- `npm audit` em 2026-12-22: nenhuma vulnerabilidade conhecida nas dependências de produção. Nas ferramentas de build, 18: 13 moderadas e 5 altas.

## Limitações

- As 18 vulnerabilidades das ferramentas de build pedem o Angular 22, que é troca de versão maior. Nenhuma chega ao site publicado.
- O actionlint roda sem o shellcheck. O script dentro de `run` não é analisado.
- No modo de auditoria (`auditor`), que fica fora do CI, o zizmor aponta dez usos de segredo fora de um ambiente. Os segredos são do repositório, e não de um ambiente restrito à `main`. Mudar é passo do mantenedor.
- A idade mínima vale quando o `package-lock.json` é escrito. Quem escreve o arquivo sem ela leva a versão nova para o CI.
- A varredura do GitHub cobre os formatos de segredo dos provedores. Os padrões genéricos estão desligados: essa parte fica com o gitleaks e com o `privacy-check`.
- O gitleaks do hook local só roda se estiver instalado na máquina.
- A conta do mantenedor fica fora do alcance do repositório. Segundo fator por chave ou passkey, códigos de recuperação e revisão de tokens são passos de `docs/MAINTAINER_CHECKLIST.md`.

## Alternativas consideradas

- **Aceitar ação de autor verificado**: descartada. O projeto só usa ações de `actions/*`, e a lista menor é a que se consegue conferir.
- **Análise de código por workflow próprio**: descartada. A configuração padrão do GitHub cobre as três linguagens sem arquivo para manter.
- **Liberar o script de instalação do `esbuild`**: descartada. O build passa sem rodar nenhum script de pacote.
- **Rodar o shellcheck pelo actionlint**: não entrou. A versão do runner muda com a imagem, e os scripts dos workflows não foram conferidos com ele nesta frente.
