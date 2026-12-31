# Checklist do mantenedor

## Proteções de privacidade

| Ferramenta | Quando roda | O que faz |
|---|---|---|
| `scripts/privacy-check.sh --staged` | pre-commit | bloqueia o commit se o conteúdo preparado casar com algum padrão |
| `scripts/privacy-check.sh` | CI | verifica todos os arquivos versionados |
| gitleaks | pre-commit (se instalado) e CI | procura segredos no histórico |
| `scripts/audit-history.sh` | antes de abrir o repositório | varre todas as versões, nomes de arquivo, autor, committer, mensagens e fuso das datas |

### Arquivo de padrões

1. Crie `.privacy-patterns` na raiz. O git ignora esse arquivo.
2. Escreva uma regex estendida por linha: nome civil, e-mails, login, nome de usuário do sistema, hostname, cidade, caminhos de pasta pessoal.
3. Escape caracteres especiais de regex (`.`, `+`, `(`).
4. Os scripts nunca imprimem o trecho encontrado. Eles imprimem só arquivo e linha.
5. Padrões genéricos já embutidos: caminho absoluto de pasta pessoal no macOS, no Linux e no Windows.

### Padrões no CI

1. Crie o segredo `PRIVACY_PATTERNS` em **Settings > Secrets and variables > Actions**.
2. Cole o conteúdo de `.privacy-patterns`, ou rode `gh secret set PRIVACY_PATTERNS < .privacy-patterns` na raiz do clone. Escreva a barra sem escape: o grep do CI é o do GNU e avisa a cada arquivo em `\/`.
3. Sem o segredo, o CI usa só os padrões genéricos.

### Ativar o hook local

```bash
git config core.hooksPath .githooks
```

### Autoria dos commits

Decisão do mantenedor: a autoria dos commits é dele.
O e-mail de autor é o `noreply` do GitHub (`<id>+<login>@users.noreply.github.com`).
Esse e-mail vincula o commit à conta sem expor e-mail pessoal.
A identidade fica na configuração local do clone (`git config user.name` e `git config user.email`).
A auditoria não confere autoria por padrão. Use `scripts/audit-history.sh --autoria` para conferir.

### Commits sem fuso local

Faça commit com `TZ=UTC git commit ...`. A auditoria acusa commit com fuso diferente de `+0000`.
O rebase, o amend e o cherry-pick gravam de novo a data do commit, no fuso da máquina. Rode os três com `TZ=UTC`.
Antes do push, `git log --format='%h %ad %cd' --date=format:%z origin/main..HEAD` só pode mostrar `+0000`.

## Ativar a publicação (Pages e pipeline agendado)

O pipeline de dados não roda e não publica nada até o mantenedor ativar:

1. Em **Settings > Pages**, escolha a origem **GitHub Actions**. No GitHub gratuito, o Pages exige repositório público.
2. Em **Settings > Secrets and variables > Actions > Variables**, crie `ETL_AGENDADO = true` para ligar a execução diária.
3. Crie `PUBLICAR_PAGES = true` para ligar o deploy.
4. Dispare **Actions > dados > Run workflow** para a primeira carga.
5. Mantenha as issues ligadas no repositório: o pipeline abre uma issue com o rótulo `coleta` quando uma fonte passa de 3 dias sem coleta válida, quando parte da coleta falha por mais de 10 dias, quando o dado de um bloco para de andar, quando o `publish` é bloqueado pela trava do ADR-0006 ou quando o site passa de 3 dias sem nova publicação (ADR-0138).
6. Na issue de dado parado, confira a fonte oficial. Se ela publicou registro mais novo, o adaptador precisa de correção. Se ela parou, inclua o bloco em `scripts/dado-parado-conhecido.txt` (ADR-0117).

## Entrar na busca (ADR-0165)

O site publica uma página HTML por endereço, o mapa do site (`sitemap.xml`), `robots.txt` e `llms.txt`.
O buscador só os lê depois destes passos, que pedem a conta do mantenedor.

1. **Decida o endereço antes de divulgar.** Link publicado não se troca sem perda.
   - Sem domínio próprio, não faça nada: o workflow usa o endereço do GitHub Pages do repositório.
   - Com domínio próprio, configure-o em **Settings > Pages** e crie a variável `URL_DO_SITE` com o endereço completo, terminado em barra. O caminho do endereço vira o `--base-href` do build.
2. **Google Search Console:** crie uma propriedade do tipo **Prefixo do URL** com o endereço do site. Escolha a verificação por **Tag HTML**. Copie só o valor de `content`.
3. Em **Settings > Secrets and variables > Actions > Variables**, crie `VERIFICACAO_GOOGLE` com esse valor.
4. Dispare **Actions > dados > Run workflow** com `fonte=contrib`. Depois do deploy, clique em **Verificar** no Search Console.
5. No Search Console, em **Sitemaps**, envie `sitemap.xml`. No endereço do GitHub Pages do repositório, o `robots.txt` não é lido: sem este envio, o buscador não recebe o mapa.
6. **Bing Webmaster Tools:** importe o site do Search Console. Se preferir a tag, crie a variável `VERIFICACAO_BING` com o valor de `content` e rode o workflow de novo.
7. Use a **Inspeção de URL** do Search Console com a página inicial e com um perfil. Confira o HTML que o Google leu e peça a indexação.
8. Confira os dados estruturados de um perfil no teste de resultados avançados do Google.

Os dois códigos de verificação são públicos: aparecem no HTML da página inicial. Por isso ficam em variável, e não em segredo.

Para refazer a imagem de prévia e os ícones, rode `cd web && node paginas/imagens.mjs`. Só é preciso quando o logotipo, as cores ou a frase mudam.

## Segurança da conta e do deploy (ADR-0168 e ADR-0169)

### Conta

O repositório não alcança a conta. Estes passos são só do mantenedor.

1. Nas configurações da conta, em **Password and authentication**, use chave física ou passkey como segundo fator. Guarde os códigos de recuperação fora do computador.
2. Em **Developer settings**, revise os tokens pessoais. Apague o que não usa e dê prazo ao que fica.
3. Revise as chaves SSH, os aplicativos autorizados e as sessões abertas.
4. Instale o gitleaks na máquina de trabalho. Sem ele, o hook de commit só roda o `privacy-check`.

### O que já está ligado no repositório

Aplicado em 2026-12-22. Para conferir, abra a página de segurança do repositório, em **Settings**, e **Settings > Actions > General**.

- Relato privado de vulnerabilidade.
- Varredura de segredos e bloqueio de push com segredo.
- Alertas e correções de segurança do Dependabot.
- Análise de código do GitHub (CodeQL, configuração padrão).
- Ações: só as do GitHub, fixadas pelo SHA completo.

O Dependabot abre um PR por semana e por ecossistema. Cada PR passa pelos três checks antes da fusão.

### Alertas do site

O workflow `dados` abre issue com o rótulo `site` em quatro casos. Cada uma fecha sozinha quando a execução seguinte passa naquele ponto.

| Issue | O que fazer |
|---|---|
| Deploy bloqueado | O CI não passou no commit. Corrija o commit ou rode o `ci` de novo. O site anterior continua no ar. |
| Site não publicado | Abra a execução e rode de novo só os jobs que falharam (**Re-run failed jobs**). A coleta não repete. |
| Site no ar não confere | Abra o job da conferência e veja qual item falhou. Se o site está com defeito, reverta. |
| Site perto do limite | O GitHub Pages aceita até 1 GB. O resumo do job `site` traz o tamanho por pasta. |

### Segunda tentativa da coleta

Todo dia, às 14:23 UTC, o workflow `segunda-coleta` vê se alguma fonte ficou sem conexão na coleta do dia e pede ao `dados` uma coleta só dela (ADR-0175). Sem fonte nesse estado, ele termina sem pedir nada.

- Para rodar na hora: `gh workflow run segunda-coleta`.
- Para coletar à mão uma lista de fontes: `gh workflow run dados -f fontes="camara senado"`.
- `ETL_AGENDADO = false` desliga também este agendamento.
- A ALEP entra também quando a lista de proposições do ano vem vazia (ADR-0131).

### Máquina que não alcança os portais

Parte das máquinas do GitHub não conecta com o Senado, a Câmara e outros portais. O `dados` testa a conexão antes de coletar e troca de máquina, até três vezes (ADR-0178). Não há nada a fazer.

- O resumo da execução diz quantos portais cada máquina alcançou. Job da máquina 2 ou 3 pulado é o normal.
- Portal que mudou de endereço: corrija `scripts/portais-da-sonda.txt`.

### Voltar o site para uma publicação anterior

1. Em **Actions > dados**, abra a última execução boa e copie o número no fim do endereço.
2. Em **Actions > reverter > Run workflow**, informe o número. Só vale execução dos últimos sete dias, na `main`, com sucesso.
3. Para a execução seguinte do `dados` não publicar por cima, ponha `PUBLICAR_PAGES = false` até a correção entrar.
4. Depois da correção, volte `PUBLICAR_PAGES = true` e dispare o `dados`.

### Decisões em aberto

- **Mudança só por PR.** Hoje o push direto na `main` continua, e o `dados` só publica o commit que passou no CI. Para fechar também o push: em **Settings > Branches**, faça a regra valer para administradores, tire a exigência de aprovação, porque o projeto tem um mantenedor só, e ligue a fusão automática.
- **Segredos num ambiente.** Os segredos do cache, da semente e do túnel são do repositório. Num ambiente restrito à `main`, o workflow de outro ramo não os lê. Pede criar o ambiente, mover os segredos e declarar o ambiente no job `coleta`.

## Atualizar a semente da coleta local (ADR-0034)

ALMG, ALRS, ALES, ALEPE, CLDF, ALEMA e ALAP recusam conexão de fora do Brasil; na ALBA e na ALERR, as APIs respondem 403 ao runner do GitHub. Na ALESE, o sistema legislativo (`aleselegis.al.se.leg.br`) não aceita conexão do runner. Na Câmara Municipal de Caraguatatuba, o sistema legislativo (`sistema.camaracaragua.sp.gov.br`) também não. Na ALEGO, o portal e a API de transparência não completam a conexão com o runner desde 2026-11-09 (ADR-0096). Enquanto o túnel não estiver ativo, os dados dessas doze casas vêm da sua rede. Com elas vêm os decretos de Minas Gerais e de Pernambuco, publicados pela ALMG e pela Alepe, os de Sergipe e do Rio Grande do Norte, cujos portais também recusam conexão de fora do país (ADR-0109 e ADR-0110), o Executivo da Bahia, cujo portal de dados abertos (`dados.ba.gov.br`) deixou de aceitar conexão do runner em 2026-12-04 (ADR-0083), e os decretos de Rondônia e do Tocantins, cujos portais respondem de forma instável a redes de fora do país (ADR-0125 e ADR-0126).

1. Na raiz do repositório, compile o ETL: `cd etl && ./mvnw -q package -DskipTests && cd ..`.
2. Com o `gh` autenticado, rode `scripts/semente-enviar.sh`. Ele coleta as doze casas e os sete executivos estaduais, cifra o cache com uma chave nova e envia o pacote à release `semente-coleta-local`, trocando o segredo `SEMENTE_CHAVE`.
3. A execução seguinte do `dados` restaura a semente e publica as doze casas. O relatório mostra a data da coleta local.
4. Repita quando o alerta de fonte sem coleta válida abrir issue para uma delas, ou quando quiser dados mais novos. O alerta abre issue quando a última coleta local de uma casa passa de 3 dias.
5. Com o túnel ativo, apague a release (`gh release delete semente-coleta-local --cleanup-tag`) e o segredo.

O mesmo envio leva a reserva do Senado, da ALERO, da ALEAC, da ALEAM e da ALEPI (ADR-0161). O CI segue coletando essas cinco, e a cópia daqui só vale quando é mais nova.

## Agendar a coleta local no macOS (ADR-0034)

O envio à mão acima vira uma coleta diária, feita pelo launchd num clone separado do de trabalho.

1. Na raiz do clone de trabalho, com o `gh` autenticado: `scripts/semente-agendar.sh --copiar-cache`. Ele cria o clone em `~/.atuacao-publica/semente/repo`, leva para lá o cache das doze casas e agenda a coleta para as 01:30, no horário da máquina, e para a entrada na sessão. `--hora HH:MM` muda o horário, e `--destino PASTA` muda a pasta.
2. A cada execução, o clone vai para a `main` remota, o ETL é compilado e `scripts/semente-enviar.sh` roda. O registro fica em `~/.atuacao-publica/semente/logs/semente.log`. Cada envio grava a hora UTC em `~/.atuacao-publica/semente/ultimo-envio`. O envio que chega depois da execução diária do CI pede uma publicação sem coleta (ADR-0173). Depois de um envio à mão, `scripts/semente-publicar.sh` faz o mesmo pedido.
3. Para rodar na hora: `launchctl kickstart gui/$(id -u)/atuacao-publica.semente`. A coleta só acontece se o último envio não cobre o horário diário. Para forçar, apague antes `~/.atuacao-publica/semente/ultimo-envio`.
4. Para ensaiar sem coletar e sem enviar: `launchctl setenv SEMENTE_SIMULAR 1`, rode como no passo 3 e depois `launchctl unsetenv SEMENTE_SIMULAR`. A simulação ignora o registro de envio.
5. Para tirar o agendamento: `scripts/semente-agendar.sh --remover`. O clone e o cache ficam na pasta.
6. O token do `gh` não vai para o agendamento. A coleta usa a autenticação que o `gh` já guarda na máquina.
7. A máquina precisa estar ligada. Dormindo no horário, a coleta roda quando ela acordar: `scripts/semente-agendada.sh` aguarda até 60 s pela rede (`SEMENTE_ESPERA_REDE_S`) antes do `git fetch` para evitar erro imediato enquanto o DNS restabelece. Desligada no horário, a coleta roda na entrada seguinte da sessão. Durante a coleta, o `caffeinate -is` impede o repouso por inatividade. O fim da sessão e o desligamento encerram a coleta, que recomeça na entrada seguinte, com o cache. Falhas transitórias de rede nos portais estaduais tentam novamente na execução seguinte.
8. Depois de mudar `scripts/semente-agendar.sh`, rode-o de novo para regravar o agente. Ele leva o clone para a `main` remota antes de carregar o agente.

## Cache cifrado no GitHub Actions (ADR-0061)

Por padrão, o cache de `data/raw`, `data/publicado/_meta` e `data/publicado/index.json` funciona sem configuração extra. Para cifrar esse cache no repositório de trabalho do Actions:

1. Gere uma chave forte (`openssl rand -base64 48`) e cadastre como segredo `CACHE_CHAVE` em **Settings > Secrets and variables > Actions > Secrets**. O comando `openssl rand -base64 48 | gh secret set CACHE_CHAVE` faz as duas coisas sem mostrar a chave.
2. Na primeira execução com `CACHE_CHAVE`, o workflow ainda reaproveita o cache legado sem cifra, se existir, e passa a gravar apenas `.cache-cifrado/dados.tar.gz.enc` (`dados-cifrado-*`) ao final.
3. A chave fica só no segredo: o GitHub não mostra o valor, e ninguém precisa guardá-lo.
4. Para trocar a chave, sem precisar da antiga:
   1. gere a nova e cadastre como `CACHE_CHAVE_NOVA`: `chave=$(openssl rand -base64 48); printf '%s' "$chave" | gh secret set CACHE_CHAVE_NOVA`;
   2. rode `gh workflow run dados -f fonte=nenhuma` e espere terminar: a execução abre o pacote com a atual e grava com a nova;
   3. no mesmo terminal, conclua: `printf '%s' "$chave" | gh secret set CACHE_CHAVE; gh secret delete CACHE_CHAVE_NOVA; unset chave`.
5. O pacote que nenhuma chave abre para a execução antes da coleta (ADR-0069), para não recomeçar do zero por cima do cache bom. Para recomeçar do zero de propósito, apague os caches `dados-cifrado-*`.

## Ativar o túnel pelo Brasil (ADR-0029)

ALMG, ALRS, ALES, CLDF, ALEMA, ALEAC, ALERR, ALAP e ALESE recusam conexão ou respondem 403 ao runner nos EUA. O túnel faz essas coletas saírem por uma máquina no Brasil.

1. Crie uma máquina pequena no Google Cloud, na região `southamerica-east1` (São Paulo), com Debian. Reserve um IP externo fixo: sem ele, o segredo muda quando o IP muda. Na rede padrão, a porta 22 já fica aberta, e o login por senha já vem desligado.
2. Numa máquina de confiança, gere a chave do túnel: `ssh-keygen -t ed25519 -N "" -C tunel-ci -f tunel-ci`.
3. Na máquina do Google Cloud, crie o usuário do túnel, sem shell:

   ```
   sudo useradd --create-home --shell /usr/sbin/nologin tunel
   sudo install -d -m 700 -o tunel -g tunel ~tunel/.ssh
   ```

4. Grave em `~tunel/.ssh/authorized_keys`, com dono `tunel` e modo 600, uma linha só, com o conteúdo de `tunel-ci.pub` no fim:

   ```
   restrict,port-forwarding,permitopen="dadosabertos.almg.gov.br:443",permitopen="ww4.al.rs.gov.br:443",permitopen="ww4.al.rs.gov.br:5000",permitopen="www.al.es.gov.br:443",permitopen="www.cl.df.gov.br:443",permitopen="transparencia.al.rs.gov.br:443",permitopen="www3.al.es.gov.br:443",permitopen="ple.cl.df.gov.br:443",permitopen="sapl.al.ac.leg.br:443",permitopen="sapl.al.rr.leg.br:443",permitopen="www.al.ma.leg.br:443",permitopen="www.al.ap.leg.br:443",permitopen="aleselegis.al.se.leg.br:443" ssh-ed25519 AAAA... tunel-ci
   ```

   A chave só encaminha para esses treze destinos e não abre shell.
5. Fixe a chave do servidor: rode `ssh-keyscan -t ed25519 <IP>` e confira a impressão digital (`ssh-keygen -lf`) com a mostrada no console serial da máquina.
6. Em **Settings > Secrets and variables > Actions > Secrets**, crie:
   - `TUNEL_SSH_DESTINO`: `tunel@<IP>`;
   - `TUNEL_SSH_CHAVE`: o conteúdo de `tunel-ci`, a chave privada;
   - `TUNEL_SSH_KNOWN_HOSTS`: a linha do `ssh-keyscan` conferida no passo 5.
7. Apague a chave privada da máquina de confiança.
8. Dispare **Actions > dados > Run workflow** com `fonte=almg`. O passo `túnel pelo Brasil` mostra o código HTTP de cada site, e o relatório da execução deve trazer `almg` com status `ok`.

## Checklist de abertura do repositório

1. Rode `scripts/audit-history.sh` com o `.privacy-patterns` completo.
2. Resolva cada achado:
   - conteúdo: remova o dado e reescreva o histórico, ou publique uma cópia limpa como repositório novo;
   - fuso: reescreva as datas para UTC ou publique uma cópia limpa.
3. Confira que todo commit usa o e-mail `noreply` do GitHub (`git log --format=%ae | sort -u`).
4. Rotacione toda chave que já passou pelo ambiente de desenvolvimento (por exemplo, a chave do Portal da Transparência).
5. Revise `LICENSE` e `LICENSE-DADOS.md`. Troque "os contribuidores do projeto" pelo titular definitivo, se houver.
6. Revise nomes e metadados: `etl/pom.xml`, `web/package.json`, descrição do repositório, tópicos.
7. Confirme que `main` não contém dados publicados (`data/` está no `.gitignore`).
8. Ative manualmente na interface do GitHub a proteção de branch em `main` (revisão obrigatória e checks de status obrigatórios). Use exatamente os nomes dos jobs em `.github/workflows/ci.yml`: `segredos e privacidade`, `etl (build e testes)` e `web (build, testes, E2E e acessibilidade)`. Não use o nome antigo `web (build)`, pois impede o merge por check inexistente.
9. Ative manualmente **Private vulnerability reporting** em **Settings > Code security** na interface web do GitHub (vem desabilitado por padrão e exige confirmação manual com privilégio de administração).
10. Torne o repositório público.
