# ui-github-sync-automatica Specification

## Purpose
Controles na interface web para ligar e desligar a criação automática de tarefa e de issue por projeto, e aviso quando a criação automática de issue falhou.

## Requirements

### Requirement: Switches de sincronização no projeto
Na seção do repositório do GitHub do formulário do projeto, quando houver repo ligado, a UI MUST mostrar dois switches independentes ("Criar tarefa ao abrir issue" e "Criar issue ao criar tarefa"), refletindo o estado salvo e desligados em projeto novo. Sob "Criar tarefa ao abrir issue" a UI MUST exibir texto de ajuda curto: issues do dono/colaboradores viram tarefa; as demais ficam como sugestão. Sem repo ligado os switches MUST NOT aparecer. Erro ao salvar (permissão ausente, confirmação de repositório público ausente, GitHub indisponível) MUST ser exibido e o switch MUST voltar ao estado salvo.

#### Scenario: Projeto com repo
- **GIVEN** um projeto com repo ligado
- **WHEN** o formulário abre
- **THEN** os dois switches aparecem, cada um no estado salvo
- **AND** sob "Criar tarefa ao abrir issue" aparece o texto de que só issues suas ou de colaboradores viram tarefa

#### Scenario: Projeto sem repo
- **WHEN** o formulário abre num projeto sem repo
- **THEN** nenhum switch aparece

#### Scenario: Permissão ausente
- **WHEN** o usuário liga "Criar issue ao criar tarefa" e o backend responde 422 de permissão
- **THEN** a mensagem de permissão é exibida e o switch permanece desligado

### Requirement: Aviso ao publicar em repo público
Ao ligar "Criar issue ao criar tarefa" num repo público, a UI MUST pedir confirmação explícita avisando que o título e a descrição de toda tarefa nova ficarão públicos; sem confirmar, a opção MUST NOT ser salva. Em repo privado, a opção liga sem confirmação.

#### Scenario: Repo público, confirma
- **WHEN** o usuário liga a opção e confirma o aviso
- **THEN** o PATCH envia `{ githubCriarIssueAuto: true, githubCriarIssueAutoAckPublico: true }`
- **AND** a opção é salva como ligada

#### Scenario: Repo privado
- **WHEN** o usuário liga a opção num repo privado
- **THEN** o PATCH envia só `{ githubCriarIssueAuto: true }`, sem o campo de ack

#### Scenario: Repo público, cancela
- **WHEN** o usuário liga a opção e cancela
- **THEN** nada é salvo e o switch permanece desligado

### Requirement: Aviso de falha da criação automática
Na tarefa com falha registrada de criação automática e sem issue vinculada, a UI MUST exibir um aviso informando que a issue não foi criada e MUST manter o botão manual de criar issue.

#### Scenario: Tarefa com falha
- **GIVEN** uma tarefa sem vínculo e com falha de criação automática
- **WHEN** o usuário abre a tarefa
- **THEN** o aviso aparece junto do botão "Criar issue no GitHub"
