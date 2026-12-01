# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3.
- Testes que dependem de horário usam `Clock` fixo.
- Sem endpoint novo → não regenerar OpenAPI / proxy nesta fatia.
- Planejamento e implementação nesta branch `github` (sem branch nova).

## 1. Lookup de tarefa vinculada

- [x] 1.1 Adicionar em `TarefaRepository` os finders `findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull` e `findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull` (design D3). Verificar em teste de repositório/IT mínimo: encontra tarefa ativa pelo id; encontra pelo fallback repo+número; soft-deleted não retorna.

## 2. Handler `issues.closed`

- [x] 2.1 Injetar `TarefaService` (ou método interno de conclusão por status) em `GithubWebhookService`; no `despachar`, rotear `issues` + `closed` para `processarIssueFechada` (design D2). Verificar que o teste antigo que tratava `closed` como no-op puro é atualizado/substituído.
- [x] 2.2 Implementar `processarIssueFechada`: PR / instalação / payload / lookup / já FINALIZADA → no-op; caso contrário concluir via `TarefaService` com `FINALIZADA` (cascata); engolir bloqueio por espera e conflitos de domínio previsíveis (D1, D4, D5). Verificar em unitário do webhook service:
  - **Feliz:** tarefa vinculada aberta → status `FINALIZADA`; sem HTTP ao GitHub; sem criar tarefa.
  - **Anomalias:** PR; instalação desconhecida; sem vínculo; já FINALIZADA; soft-deleted; redelivery (delivery já consumido).
  - **Erros/recusas como no-op:** tarefa bloqueada por espera; payload incompleto; fallback repo+número conclui quando id não acha.
- [x] 2.3 Cobrir cascata: pai vinculado com filhos abertos → mesma regra de `TarefaService.atualizar` para `FINALIZADA`. Verificar com teste unitário ou IT que os filhos seguem a cascata do domínio.

## 3. Integração e docs

- [x] 3.1 Estender `GithubWebhookIT` (ou IT equivalente): `issues.closed` assinado conclui tarefa seed vinculada (2xx + `FINALIZADA`); redelivery do mesmo delivery não altera de novo; closed sem vínculo → 2xx sem mudança. Verificar os três cenários verdes.
- [x] 3.2 Atualizar docs de deploy do webhook (`docs/deploy/https-producao.md` ou equivalente) para deixar explícito que o evento Issues inclui `closed` → conclusão de tarefa vinculada (D6). Verificar lendo o arquivo.
- [x] 3.3 Rodar `cd backend && mvn test` (foco nos testes do webhook/tarefa tocados) dentro do gate JaCoCo; elevar `jacoco.minimo.*` só se o piso medido subir. Verificar build verde.

## Workflow follow-up

- Arquivar a change após merge/review; sync do delta em `openspec/specs/github-sugestao`.
- Fatia futura opcional: descartar sugestão `PENDENTE` quando `closed` chega sem tarefa vinculada (open question do design).
