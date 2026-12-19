# Spec Delta

## ADDED Requirements

### Requirement: Issue aberta cria tarefa direto quando a opção do projeto está ligada
Com `githubCriarTarefaAuto` ligada no projeto do repositório da issue, `issues.opened` MUST criar a tarefa já vinculada à issue **somente** se `issue.author_association` for um de `OWNER`, `MEMBER` ou `COLLABORATOR` (valores do GitHub, case-sensitive), com os mesmos padrões da aceitação de sugestão, e MUST NOT criar sugestão. Associação ausente, em branco ou qualquer outro valor (incluindo `NONE`, `CONTRIBUTOR`, `FIRST_TIMER`) MUST seguir o caminho de sugestão — a issue não é ignorada. Cada issue MUST gerar no máximo uma tarefa, e a tarefa criada MUST NOT disparar a criação automática de issue. Com o projeto arquivado, MUST valer o comportamento de sugestão. PR e issue criada pelo próprio App continuam ignorados.

#### Scenario: Opção ligada e autor confiável
- **GIVEN** `githubCriarTarefaAuto` ligada no projeto do repo
- **AND** `author_association` é `OWNER`, `MEMBER` ou `COLLABORATOR`
- **WHEN** chega `issues.opened` válido
- **THEN** existe uma tarefa pendente com título, descrição e vínculo da issue, e nenhuma sugestão

#### Scenario: Opção ligada e autor não confiável
- **GIVEN** `githubCriarTarefaAuto` ligada no projeto do repo
- **AND** `author_association` é `NONE`, `CONTRIBUTOR`, `FIRST_TIMER`, está ausente ou é desconhecido
- **WHEN** chega `issues.opened` válido
- **THEN** nasce uma sugestão pendente e nenhuma tarefa

#### Scenario: Opção desligada
- **GIVEN** `githubCriarTarefaAuto` desligada
- **AND** `author_association` é `OWNER`
- **WHEN** chega `issues.opened` válido
- **THEN** nasce uma sugestão pendente e nenhuma tarefa

#### Scenario: Redelivery
- **GIVEN** a issue já virou tarefa
- **WHEN** o mesmo evento chega de novo, com o mesmo ou outro delivery id
- **THEN** a resposta é 2xx e continua existindo uma única tarefa

#### Scenario: Issue criada pelo App
- **WHEN** chega `issues.opened` com `performed_via_github_app.id` igual ao do App
- **THEN** nenhuma tarefa nem sugestão é criada

#### Scenario: Projeto arquivado
- **GIVEN** a opção ligada e o projeto arquivado
- **WHEN** chega `issues.opened`
- **THEN** nasce uma sugestão pendente e nenhuma tarefa
