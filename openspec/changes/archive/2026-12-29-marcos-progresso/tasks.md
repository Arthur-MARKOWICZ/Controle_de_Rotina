# Tasks

## 1. Semana cumprida (backend)

- [x] 1.1 Classe pura da regra (agrupa dias em semanas, 80%, mínimo de 3 dias, só semanas encerradas); unitário com ≥ 7 cenários: 80% exato, logo abaixo (239 de 300), 2 dias, lista vazia, semana corrente, domingo 23:30 e segunda 00:00 BRT, virada de ano
- [x] 1.2 Consulta de minutos planejados e concluídos por data do plano aprovado vigente; IT confere dia replanejado com bloco concluído copiado, rascunho mais novo, descartado, avulsos, execução abortada e plano de outro usuário

## 2. Concessão (backend)

- [x] 2.1 `V50__create_marco.sql`, entidade e repositório com inserção sem conflito; IT de migração confere a unicidade com e sem objetivo, o `CHECK` e a exclusão em cascata da conta
- [x] 2.2 Serviço de verificação por usuário (semanas e horas); testes com `Clock` fixo cobrem limites exatos e um a menos, vários marcos de uma vez, data pela evolução, minutos sem data, item em dois objetivos, objetivo arquivado, repetição, queda e retorno das horas, duas verificações concorrentes e XP inalterado, conferindo o banco
- [x] 2.3 `MarcoJob` às 04:00 BRT; testes: histórico anterior, lock ocupado, falha isolada de um usuário, sem usuários, rodada repetida, usuário sem atividade e log sem título de objetivo

## 3. API e dados do titular (backend)

- [x] 3.1 `GET /historico/marcos`; IT com ≥ 7 cenários: ordem, vazio, outro usuário, título renomeado, objetivo arquivado, 401 sem token, 401 com token inválido, 405 em `POST`, conferindo status e `$.title` nos erros que devolvem ProblemDetail
- [x] 3.2 `GET /historico/semanas-cumpridas`; IT com ≥ 7 cenários: 26 itens, total fora da janela, conta nova, domingo 23:30 BRT, outro usuário, 401 sem token, 401 com token inválido, 405 em `POST`
- [x] 3.3 Incluir os dois endpoints em `ListagemConsultasIT`; o número de consultas não cresce com marcos, objetivos ou semanas
- [x] 3.4 Marcos em `ExportResponse` e `ExportService`; `ExportIT` confere os marcos do titular e a ausência dos de outro; `ExclusaoContaIT` confere que somem
- [x] 3.5 Regenerar `contract/openapi.json` e os `schema.d.ts` do front e do MCP (`objetivoId` e título anuláveis); `ContratoOpenApiIT` e `./gradlew :shared:jvmTest` passam

## 4. Frontend

- [x] 4.1 Funções de API dos dois endpoints com tipos do contrato; testes com a matriz 2xx, 400, 401 com refresh, 404, 409, 500/timeout e HTML do proxy
- [x] 4.2 `PeriodoNav` com passos opcionais; testes atuais do componente e do Calendário passam, mais o caso sem passos
- [x] 4.3 Linha do marco no `ResumoCard`; testes: dentro e fora do período, domingo e segunda, dois marcos, sem marco, período vazio com marco, visões Dia e Semana
- [x] 4.4 Seção Marcos em Dia e Semana; testes: 0, 1, 5 e 6 marcos, **Ver todos**, troca de período sem nova carga, erro isolado e tentar de novo
- [x] 4.5 Visão Marcos com total, faixa, lista e explicação inicial; testes cobrem os cenários de `ui-marco` e o de `ui-historico`, incluindo falha só das semanas, volta ao mesmo período e tabela equivalente da faixa
- [x] 4.6 Atualizar a seção Histórico em `ajuda/conteudoAjuda` (o que é semana cumprida) e citar marcos em `PrivacidadePage`; testes dessas páginas passam

## 5. Verificação

- [x] 5.1 Suítes com cobertura de backend, front e MCP e `npm run build`; subir os limites da catraca para o novo piso
- [x] 5.2 Conferir no navegador Dia, Semana e Marcos em desktop e em 360px, nos temas claro e escuro, com 0, 1 e 6 marcos
- [x] 5.3 Rodar `infra/benchmark/benchmark.sh`; em violação, parar e mostrar o relatório, sem atualizar o baseline
