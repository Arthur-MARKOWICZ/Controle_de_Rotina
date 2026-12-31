# Tasks

Um bloco por issue, na ordem. Cada bloco pode virar um PR. Toda unidade com lógica segue a regra 1 + 3 + 3 (≥ 7 cenários) do `AGENTS.md`.

## 1. Período e filtro por ano (#315)

- [x] 1.1 Criar a migration de `objetivo.inicio` com o `CHECK` de período e mapear na entidade; verificar em teste de migração que metas existentes ficam com `inicio` nulo e que o banco recusa início depois do prazo
- [x] 1.2 Aceitar `inicio` em criar e editar (`inicioPresente` no desserializador) e lançar `PeriodoInvalidoException` (400 "Período inválido") sobre o estado resultante; verificar em `ObjetivoServiceTest` e `ObjetivoIT` os cenários "Início e prazo coerentes", com o banco inalterado nos erros
- [x] 1.3 Limitar a janela do hábito pelo `inicio` e zerar progresso e evolução de meta não iniciada; verificar com `Clock` fixo às 23:30 e 00:00 BRT, e que o último acumulado continua igual ao progresso e os testes de marcos passam
- [x] 1.4 Implementar os filtros `ano` e `semPeriodo` em `ObjetivoSpecs`, `ObjetivoService` e `ObjetivoController`; verificar em `ObjetivoIT` todos os cenários dos dois filtros, combinados com status, paginação e outro usuário
- [x] 1.5 Incluir `inicio` no export; verificar em `ExportIT`
- [x] 1.6 Regenerar o contrato (`openapi.json` e os dois `schema.d.ts`); verificar com `ContratoOpenApiIT` e `npm run build`
- [x] 1.7 Adicionar início ao formulário, ao card e ao detalhe, com "Começa em"; verificar pelos testes de `objetivoForm`, `ObjetivoDrawer`, `ObjetivoCard` e `ObjetivoDetalhePage`
- [x] 1.8 Adicionar o filtro por ano à lista, com estado na URL e vazio próprio; verificar em `ObjetivosPage.test.tsx` os cenários de "Filtro por ano na lista"
- [x] 1.9 Atualizar a seção Metas da ajuda com início e filtro; verificar pelo teste de `AjudaPage`

## 2. Alvo e lançamentos (#316)

- [x] 2.1 Criar a migration das colunas do alvo manual e de `objetivo_lancamento` (design, decisão 1), com entidade e repositório; verificar que `ExclusaoContaIT` passa com lançamentos no `DadosUsuarioSeeder`
- [x] 2.2 Aceitar `alvo` em criar e editar, com `AlvoInvalidoException`; verificar os cenários "Alvo opcional da meta" e "Editar e remover o alvo"
- [x] 2.3 Criar `periodoAlvo` e `ObjetivoAlvoService` para a fonte manual, com avanço e percentual em lote; verificar em teste unitário limites do período, soma acima de `int`, 199/200 = 99 e avanço acima do alvo, e em `ListagemConsultasIT` que 2 e 10 metas usam o mesmo número de consultas
- [x] 2.4 Criar os endpoints de lançamentos (`GET`, `POST`, `PATCH`, `DELETE`) com trava na meta e `persist`; verificar em `ObjetivoLancamentoIT` repetição, duas requisições simultâneas, id de outra meta e de outra conta sem sobrescrever, meta encerrada, data futura às 23:30 BRT e remoção repetida
- [x] 2.5 Incluir alvo e lançamentos no export; verificar em `ExportIT` que os de metas arquivadas entram e os de outro usuário não
- [x] 2.6 Regenerar o contrato; verificar com `ContratoOpenApiIT` e `npm run build`
- [x] 2.7 Adicionar o cliente de lançamentos em `objetivoApi.ts`; verificar com a matriz padrão (2xx, 400, 401 com refresh, 404, 409, 500/timeout, HTML do proxy)
- [x] 2.8 Adicionar o alvo ao formulário e criar `ObjetivoAvanco` para card e detalhe; verificar os cenários de "Alvo no formulário da meta" (fonte manual) e "Avanço no lugar dos minutos"
- [x] 2.9 Criar a seção de lançamentos no detalhe, com lançar, corrigir e remover; verificar clique duplo, nova tentativa com o mesmo id, data fora do período e meta encerrada em outra aba
- [x] 2.10 Explicar alvo e lançamentos na ajuda; verificar pelo teste de `AjudaPage`

## 3. Alvo somado de um hábito (#317)

- [x] 3.1 Criar a migration de `alvo_habito_id` com a FK adiável e o `CHECK` de fonte única; verificar que `ExclusaoContaIT` passa com meta de fonte em hábito
- [x] 3.2 Aceitar `alvo.habitoId`, com `vincularHabito` aditivo; verificar hábito de tempo, de outro usuário, excluído, já vinculado e não vinculado em meta encerrada, sem alterar outros vínculos
- [x] 3.3 Somar os valores do hábito em lote com `periodoAlvo`; verificar valores antes do vínculo, sem início, correção do dia, prazo vencido, encerrada, pausado e excluído, e o número de consultas constante
- [x] 3.4 Recusar lançamento manual com fonte em hábito e o desvínculo da fonte (`HabitoFonteDoAlvoException`); verificar em `HabitoIT` que o 409 não altera título nem vínculos
- [x] 3.5 Regenerar o contrato; verificar com `ContratoOpenApiIT` e `npm run build`
- [x] 3.6 Adicionar "Somar de um hábito" ao formulário e "Somado do hábito" ao detalhe; verificar sem hábito de métrica, hábito excluído e ausência do lançamento manual
- [x] 3.7 Conferir no Android que tirar a meta de um hábito fonte mostra a mensagem da API e mantém o formulário; verificar com teste de `HabitoFormViewModel` para o 409

## 4. Avanço e ritmo (#318)

- [x] 4.1 Calcular `ritmo` (`esperado`, `situacao`); verificar com `Clock` fixo o primeiro dia, 30/06 e 02/07, último dia, prazo vencido, ano bissexto, encerrada, um único dia e datas ausentes
- [x] 4.2 Incluir `alvo` na evolução; verificar que o último acumulado é igual ao avanço nas duas fontes e que os campos em minutos não mudam
- [x] 4.3 Regenerar o contrato; verificar com `ContratoOpenApiIT` e `npm run build`
- [x] 4.4 Mostrar esperado e situação no card e no detalhe, e trocar o texto sem alvo para "cumprido até hoje"; verificar que "Atrasada" aparece em texto e que meta encerrada não mostra ritmo
- [x] 4.5 Generalizar `montarSerie` e `ObjetivoEvolucao` para a unidade do alvo; verificar gráfico, total e tabela em livros e em minutos
- [x] 4.6 Atualizar a ajuda com ritmo e "até hoje"; verificar pelo teste de `AjudaPage`

## 5. Planejar o ano (#319)

- [x] 5.1 Criar `POST /objetivos/lote` com `ObjetivoPlanejamentoService` (design, decisões 6 e 8); verificar em `ObjetivoLoteIT` todos os cenários de `objetivo-planejamento`, contando metas, hábitos e vínculos no banco depois de cada erro
- [x] 5.2 Confirmar que o agente MCP recebe 403 em `/objetivos/lote`; verificar em `JwtAuthenticationFilterTest`
- [x] 5.3 Regenerar o contrato e criar o cliente do lote; verificar com `ContratoOpenApiIT`, `npm run build` e a matriz padrão de cliente
- [x] 5.4 Criar o reducer do planejamento, com id estável por meta e montagem do request; verificar remover linha, renomear, trocar o ano, 21ª linha, unidades iguais e diferentes, e ano padrão em outubro, novembro e janeiro
- [x] 5.5 Criar a rota `/metas/planejar`, a entrada na lista e o passo 1; verificar os cenários do passo 1 e de "Criar a partir de qualquer passo"
- [x] 5.6 Criar a linha do ano do passo 2; verificar por teste setas, Enter e Espaço, mês final passado, ordem invertida e fevereiro bissexto, e no navegador 360 px sem rolagem horizontal
- [x] 5.7 Criar o passo 3 com hábito existente ou novo, reusando a validação de `habitoForm`; verificar falha ao carregar hábitos e "Somar do hábito"
- [x] 5.8 Tratar erro por meta, nova tentativa e saída com dados (`useAlteracoesNaoSalvas`); verificar os cenários de "Nada se perde no caminho"
- [x] 5.9 Explicar o planejamento na ajuda e adicionar o título da aba; verificar pelos testes de `AjudaPage` e `documentTitle`

## 6. Integração

- [x] 6.1 Percorrer no navegador, em 1280×720 e 375 px, nos dois temas: planejar três metas, lançar, corrigir, somar de um hábito, atrasar, concluir e filtrar por ano
- [x] 6.2 Rodar as suítes de backend, web, MCP e Android com cobertura; verificar tudo verde e elevar os limites para o novo piso
- [x] 6.3 Rodar `infra/benchmark/benchmark.sh`; verificar saída 0. Em regressão, parar e mostrar o relatório; nunca usar `--atualizar-baseline`

## Workflow follow-up

- Implementar e arquivar `renomear-objetivos-para-metas` antes desta.
- Arquivar só depois das cinco issues entregues.
- Desbloqueia `mcp-metas-completo`.
