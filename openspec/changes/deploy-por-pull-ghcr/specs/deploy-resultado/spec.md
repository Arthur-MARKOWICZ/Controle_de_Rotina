## Purpose
Tornar visível, no GitHub e no alerta da VPS, se cada deploy por pull funcionou, já que o resultado deixa de aparecer na aba Actions.

## ADDED Requirements

### Requirement: Resultado informado ao GitHub
Ao terminar cada implantação, o puxador MUST registrar no GitHub um status de Deployment do ambiente `production`, no commit implantado, como `success` ou `failure`, com um resumo curto e sem segredos. O token do GitHub usado MUST ser fino, com `Deployments: write` e `Contents: read` (este último necessário para a checagem de downgrade em modo `agir`).

#### Scenario: Deploy bem-sucedido
- **WHEN** a versão `abc123def456` é implantada com sucesso
- **THEN** o Deployment desse commit mostra `success`

#### Scenario: Deploy com rollback
- **WHEN** a versão falha no health check e a anterior é restaurada
- **THEN** o Deployment mostra `failure` e o resumo diz que houve rollback

#### Scenario: GitHub inacessível ao informar
- **WHEN** a chamada ao GitHub falha
- **THEN** o deploy não é desfeito por isso e a falha de informação fica registrada no log

### Requirement: Alerta de deploy com falha
O puxador MUST expor ao Prometheus da VPS, por arquivo de texto do node exporter, o horário da última falha e o SHA da última versão implantada por projeto, e a VPS MUST ter uma regra de alerta que dispare quando houver falha de deploy sem sucesso posterior.

#### Scenario: Falha sem correção
- **WHEN** um deploy falha e nenhum deploy posterior do projeto tem sucesso
- **THEN** a regra de alerta dispara para esse projeto

#### Scenario: Sucesso depois da falha
- **WHEN** um deploy posterior do projeto tem sucesso
- **THEN** o alerta volta ao normal

#### Scenario: Projeto nunca falhou
- **WHEN** não há registro de falha
- **THEN** nenhuma série de falha é emitida e o alerta não dispara

### Requirement: Heartbeat e alertas do próprio puxador
O puxador MUST publicar, no mesmo arquivo de texto do node exporter, um heartbeat (horário da última execução concluída) e MUST expor como alerta as recusas que exigem ação humana (marcador `.deploy-ssh-ativo` presente em modo `agir`, `runtime.env` inválido, downgrade recusado, SHA marcado como falho). A VPS MUST ter regra que dispare quando o heartbeat ficar velho.

#### Scenario: Timer parado
- **WHEN** o heartbeat não é atualizado por mais que o limite configurado
- **THEN** a regra de alerta dispara para o puxador

#### Scenario: Recusa por runtime.env inválido
- **WHEN** o puxador recusa um deploy porque o `runtime.env` não é válido
- **THEN** a recusa fica visível como alerta e no log, sem valores de variáveis

#### Scenario: Puxador saudável
- **WHEN** o heartbeat é recente e não há recusa pendente
- **THEN** nenhum alerta do puxador dispara

### Requirement: Falha de publicação visível no CI
Como o CI não implanta mais, uma falha de publicação no GHCR MUST aparecer como job vermelho do `deploy.yml` (a versão nunca chega ao puxador, então não há Deployment para ela) e MUST NOT ser mascarada por `continue-on-error`.

#### Scenario: Publicação falha
- **WHEN** o GHCR recusa o push
- **THEN** o job `deploy` falha e nenhum Deployment novo é criado para o commit
