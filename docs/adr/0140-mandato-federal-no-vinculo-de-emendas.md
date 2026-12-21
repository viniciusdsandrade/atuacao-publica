# ADR-0140: Exigir mandato federal em ao menos um ano no vínculo de emendas

- **Status**: Aceita
- **Data**: 2026-12-20
- **Altera**: ADR-0030 e ADR-0052

## Contexto

Com a ampliação da cobertura federal para 2019 (ADR-0135), entraram as emendas individuais dos orçamentos a partir de 2019.
As emendas do orçamento de 2019 foram indicadas no fim de 2018 por parlamentares da 55ª legislatura (mandato encerrado em 2019-01-31), que fica fora da cobertura do site.

O vínculo de emendas em `Vinculo.java` ligava o código de autor da CGU por nome (parlamentar, de urna, civil ou sem título) e só conferia se o perfil tinha mandato federal nos anos das emendas quando mais de um perfil empatava no nome (ADR-0052).
Quando o ex-parlamentar da 55ª legislatura não tem perfil no site e um parlamentar posterior ou um eleito para 2027 tem o mesmo nome, o código ficava com um único candidato e era ligado à pessoa errada.

Na publicação de 2026-12-14, a auditoria dos perfis com emendas de 2019 fora de seus mandatos federais encontrou três atribuições erradas a outra pessoa:

- `tse-240002539371` (deputado federal eleito em 2026 por SC, posse prevista em 2027-02-01, nome de urna igual ao do ex-deputado do RJ): recebeu 20 emendas do orçamento de 2019 (código `1773`, R$ 14,34 milhões, destinadas a RJ e MG);
- `cam-220612` (deputado federal do RJ desde 2023-02-01, código `4312` em 2024–2026): recebeu 12 emendas de 2019 do código `3028`, destinadas à Bahia (homônimo da 55ª legislatura);
- `sen-6366` (1º suplente de senador da PB, mandato a partir de 2023-02-01): recebeu 7 emendas de 2019 do código `3847` (deputado federal homônimo da 55ª legislatura).

Outros 25 códigos de autor trazem emendas em 2019 e também em anos de mandato coberto (2021 a 2026) sob o mesmo código da CGU: neles o mandato coberto confirma a identidade do código.
Outros 20 códigos aparecem só em 2019, sem mandato coberto no perfil em 2019, e não permitem distinguir pela fonte da CGU quem voltou depois de quem é homônimo.

## Decisão

1. O vínculo de emendas só aceita um perfil federal para um código de autor da CGU quando o perfil tem mandato federal (`deputado_federal` ou `senador`) que toca pelo menos um dos anos de orçamento das emendas daquele código.
2. A conferência vale em cada nível da busca (nome parlamentar, nome de urna, nome civil e nome sem título), inclusive quando há apenas um perfil com o nome. Assim, um perfil sem mandato no período (como um eleito que só toma posse em 2027) nem recebe emendas de outra pessoa nem bloqueia a busca nos níveis seguintes.
3. Quando mais de um perfil continua possível depois desse filtro, permanece a regra do ADR-0052: desempata quem teve mandato federal cobrindo todos os anos das emendas do código; se não restar apenas um, o código fica fora.

## Consequências

- Elimina as três atribuições erradas encontradas em 2019 (`tse-240002539371`, `cam-220612` e `sen-6366`).
- Perfis eleitos em 2026 que ainda aguardam posse em 2027 não podem receber emendas de orçamentos anteriores à posse.
- Os 25 códigos de autor que têm emendas em 2019 e em anos do mandato coberto (2020 a 2026) continuam ligados por inteiro.
- Os 20 códigos que aparecem exclusivamente no orçamento de 2019 para parlamentares que só têm mandato coberto a partir de 2020 ou 2023 ficam fora do vínculo, por não haver mandato em 2019 na cobertura que confirme a pessoa.

## Verificação

- Testes unitários em `VinculoTest`: código exclusivo de 2019 não liga a deputado de 2023–2027 nem a eleito para 2027; código que tem emendas em 2019 e 2024 segue ligado ao deputado com mandato em 2024.
- Ensaio local isolado (`ETL_DADOS`) sobre os dados reais da máquina em 2026-12-20:
  - 47.753 emendas de 941 autores ligadas a perfis federais (264 autores e 3.887 emendas fora do vínculo, 0 ambíguos);
  - `tse-240002539371` passou de 20 para 0 emendas; `cam-220612` passou de 40 para 22 (apenas 2024 a 2026); `sen-6366` passou de 7 para 0;
  - `cam-73579` (mesmo código de autor em 2019 e 2024–2026) manteve todas as 44 emendas.
- Não validado: nova publicação no CI.

## Limitações

- Parlamentar que exerceu mandato na 55ª legislatura (até 2019-01-31) e voltou em legislatura posterior com outro código de autor na CGU (por exemplo, ao trocar de casa entre Câmara e Senado) fica sem as emendas do código exclusivo de 2019, enquanto a cobertura começar na 56ª legislatura.
- O arquivo da CGU não traz CPF nem identificador da Câmara ou do Senado; sem cobertura da 55ª legislatura, o projeto prefere omitir a atribuir emenda a outra pessoa.
