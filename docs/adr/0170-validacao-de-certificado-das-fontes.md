# ADR-0170: Validação de certificado das fontes

- **Status**: Aceita
- **Data**: 2026-12-22

## Contexto

O cliente HTTP do ETL (`Http.java`) tinha um gerenciador de confiança que engolia a falha de validação do certificado de todo servidor.
O motivo era real: alguns portais oficiais não enviam o certificado intermediário no handshake TLS.

Medido em 2026-12-22 contra servidores públicos de teste: o ETL aceitava certificado autoassinado, de autoridade desconhecida e vencido.
Só recusava o nome de host errado.
Quem estivesse no caminho da rede trocava o dado de uma fonte oficial, e o site o publicaria com o selo da fonte.

## Decisão

1. Quem valida o certificado é a JDK: raízes do `cacerts`, nome do host, prazo e algoritmos. O projeto não tem código de validação próprio.
2. O projeto só acrescenta os certificados intermediários públicos que alguns portais deixam de enviar. Eles ficam em `etl/src/main/resources/tls/`, um arquivo PEM por autoridade.
3. O intermediário não é âncora de confiança. Ele só completa um caminho que termina numa raiz da JDK. Arquivo errado ou trocado nessa pasta não amplia a confiança.
4. O índice `intermediarios.txt` traz, de cada um, o SHA-256, o emissor, o vencimento, o endereço de origem e os hosts que precisam dele. O ETL confere o hash ao carregar e para se ele não confere.
5. Não há exceção: nem por host, nem por impressão digital, nem por variável de ambiente.
6. O certificado recusado não gera nova tentativa. A recusa conta para o limite de três conexões falhas por host, e a fonte segue com a cópia do cache, com status `parcial`.
7. Cada host recusado sai uma vez no log, numa linha que começa com `tls:`. A recusa entra na contagem de tentativas com falha, com o nome `certificado recusado`.
8. A revogação não é consultada. É o padrão da JDK no TLS: ligada, toda fonte dependeria da resposta da autoridade certificadora.

### Como acrescentar ou renovar um intermediário

1. Confirme que a falha é de cadeia incompleta: o log traz `tls: certificado recusado em {host}`, e `openssl s_client -connect {host}:443 -showcerts` mostra só o certificado do servidor.
2. Baixe o intermediário do endereço que o próprio certificado do servidor indica, no campo "CA Issuers". É o repositório público da autoridade.
3. Grave em PEM na pasta e calcule o hash: `openssl x509 -in {arquivo}.pem -outform der | openssl dgst -sha256`.
4. Acrescente a linha em `intermediarios.txt`, com o comentário de emissor, vencimento, origem e hosts.
5. Rode `ConfiancaTlsTest`. O teste recusa o arquivo que não é de autoridade ou que não foi assinado por uma raiz da JDK.

## Verificação

- `ConfiancaTlsTest`, com uma autoridade criada na hora pelo `keytool` e um servidor HTTPS local que envia só o certificado dele.
  - Com o intermediário embarcado, a cadeia incompleta passa. Sem ele, é recusada.
  - São recusados: o autoassinado, mesmo embarcado, a cadeia que não chega a uma raiz conhecida, o vencido e o de outro nome.
  - Três recusas seguidas tiram o host do processo. Falha que não é de certificado não conta como recusa.
- Com o intermediário tratado como âncora, dois testes falham.
- Os 174 hosts que o código e o cache da coleta citam, medidos com as raízes do Temurin 25, que é a JDK do CI: 158 passam sem ajuda, e 8 só passam com os intermediários embarcados. Nenhum é recusado só pelo ETL.
- Com as raízes da JDK local, o resultado é o mesmo, fora um host que respondeu numa medição e não resolveu o nome na outra.
- Os 8 são `alerjln1.alerj.rj.gov.br`, `dados.ba.gov.br`, `dool.egba.ba.gov.br`, `legis.ac.gov.br`, `www.legis.ac.gov.br`, `www.ce.gov.br`, `www.jornalminasgerais.mg.gov.br` e `www.transparencia.ap.gov.br`.
- Os outros 8 não completam o handshake com nenhuma das duas confianças: tempo esgotado, nome que não resolve, protocolo recusado ou, num caso, certificado fora da cadeia pública. Esse caso é o da ALEP, que a coleta lê por HTTP.
- Com o cliente real do ETL: os 8 hosts respondem, e os cinco casos de `badssl.com` são recusados (vencido, autoassinado, outro nome, raiz desconhecida e cadeia incompleta).

## Limitações

- Duas fontes são lidas por HTTP, sem TLS: a API de proposições da ALEP (`webservices.assembleia.pr.leg.br`, cujo HTTPS tem certificado fora da cadeia pública) e o acervo de decretos do Rio Grande do Norte (`adcon.rn.gov.br`). Nelas, quem está no caminho da rede ainda troca o dado.
- O intermediário vence. O primeiro é o GeoTrust TLS RSA CA G1, em 2027-11-02. Vencido, ele deixa de completar a cadeia, e a fonte fica parcial até a troca.
- O portal que troca de autoridade certificadora é recusado até o intermediário novo entrar. O certificado de `dool.egba.ba.gov.br` vence em 2027-01-05.
- O Legisla Bahia só negocia TLS com troca de chave RSA (ADR-0090). A exceção é de protocolo, e o certificado dele é validado.
- A medição dos 174 hosts saiu de uma rede só. No runner, a primeira coleta completa não recusou nenhum certificado, mas parte das fontes ficou sem conexão (`docs/ROADMAP.md`). O host recusado aparece no log.
- Sem consulta de revogação, o certificado revogado antes do prazo ainda passa.

## Alternativas consideradas

- **Manter a tolerância e só registrar a falha**: descartada. É o achado.
- **Exceção por impressão digital do certificado**: descartada. Nenhum host que a coleta lê por HTTPS precisa, e toda exceção vira dívida.
- **Raiz própria por fonte, como a ICP-Brasil**: descartada. Nenhum host que a coleta lê por HTTPS usa raiz fora da lista da JDK.
- **Busca automática do intermediário (`com.sun.security.enableAIAcaIssuers`)**: descartada. Não resolveu no servidor de teste, e faria o ETL baixar certificado de um endereço escrito pelo próprio servidor.
