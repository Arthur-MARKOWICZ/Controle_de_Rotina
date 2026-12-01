# Spec Delta

## ADDED Requirements

### Requirement: Issue fechada conclui tarefa vinculada
Em `issues.closed` de uma instalação conhecida, o sistema MUST localizar a tarefa não apagada do usuário da instalação vinculada à issue (`github_issue_id`; se ausente no vínculo, repo normalizado + número) e concluí-la no mesmo sentido de marcar a tarefa como `FINALIZADA` no produto (cascata de status aplicável). MUST NOT criar tarefa. MUST NOT chamar a API do GitHub. HMAC e idempotência por delivery MUST permanecer iguais aos demais eventos do webhook.

#### Scenario: Issue fechada com tarefa vinculada
- **GIVEN** o usuário A tem instalação ativa e uma tarefa não apagada ligada ao `githubIssueId` 999 (status aberto)
- **WHEN** chega `issues.closed` dessa issue na instalação de A
- **THEN** a resposta é 2xx
- **AND** a tarefa passa a `FINALIZADA`
- **AND** nenhuma tarefa nova é criada
- **AND** nenhuma chamada é feita ao GitHub

#### Scenario: Fallback por repo e número
- **GIVEN** tarefa não apagada de A vinculada ao repo `dono/app` número 42, e nenhuma tarefa ativa de A com o `githubIssueId` do payload
- **WHEN** chega `issues.closed` da issue 42 em `dono/app`
- **THEN** a tarefa encontrada por `(repo, número)` é concluída (`FINALIZADA`)

#### Scenario: Cascata de status igual ao produto
- **GIVEN** uma tarefa pai com filhos abertos, vinculada à issue, e o produto já cascateia `FINALIZADA` nos filhos ao marcar o pai
- **WHEN** chega `issues.closed` dessa issue
- **THEN** o status resultante da tarefa e dos filhos segue a mesma regra de conclusão por status do domínio

### Requirement: Issue fechada sem efeito quando não há o que concluir
O sistema MUST responder 2xx sem alterar tarefas nem criar recursos quando `issues.closed` for pull request; instalação desconhecida; não houver tarefa vinculada não apagada; a tarefa já estiver `FINALIZADA`; a tarefa estiver bloqueada por espera; ou o payload de issue/repo for insuficiente para resolver o vínculo.

#### Scenario: Sem tarefa vinculada
- **GIVEN** `issues.closed` de uma issue que nenhuma tarefa ativa do usuário liga
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx
- **AND** nenhuma tarefa muda de status
- **AND** nenhuma tarefa é criada

#### Scenario: Tarefa já finalizada
- **GIVEN** tarefa vinculada já `FINALIZADA`
- **WHEN** chega `issues.closed` dessa issue
- **THEN** a resposta é 2xx
- **AND** o estado da tarefa permanece `FINALIZADA` sem efeitos adicionais de conclusão

#### Scenario: Tarefa apagada
- **GIVEN** só existe vínculo em tarefa soft-deleted
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx e nenhuma tarefa é reativada nem concluída

#### Scenario: Pull request
- **GIVEN** `issues.closed` com `issue.pull_request` presente
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx e nenhuma tarefa muda

#### Scenario: Instalação desconhecida
- **GIVEN** `issues.closed` de uma instalação sem vínculo local
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx e o estado local não muda

#### Scenario: Tarefa bloqueada por espera
- **GIVEN** tarefa vinculada bloqueada por espera ainda não resolvida
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** a tarefa permanece no status anterior (não conclui)

#### Scenario: Redelivery do mesmo closed
- **GIVEN** um `issues.closed` já processado com delivery `xyz`
- **WHEN** o GitHub reenvia o mesmo evento com `X-GitHub-Delivery: xyz`
- **THEN** a resposta é 2xx
- **AND** a conclusão não é aplicada de novo
