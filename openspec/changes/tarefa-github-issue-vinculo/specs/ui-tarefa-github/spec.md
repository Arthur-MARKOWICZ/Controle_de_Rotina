# Spec Delta

## Purpose

Mostra no web e no Android que uma tarefa está ligada a uma issue do GitHub e deixa o usuário abrir a issue com segurança, sem editar o vínculo pela interface.

## ADDED Requirements

### Requirement: Web mostra o link da issue vinculada
No web, o detalhe da tarefa e o card da lista MUST mostrar um link "Issue #N" (N = `githubIssueNumero`) quando a tarefa tiver vínculo. O link MUST abrir `githubIssueUrl` em nova aba com `target="_blank"` e `rel="noopener noreferrer"`, e MUST ter nome acessível que identifique repo e número.

#### Scenario: Card com tarefa vinculada
- **GIVEN** uma tarefa ligada à issue 12 de `dono/repo`
- **WHEN** o card da tarefa é exibido na lista
- **THEN** há um link "Issue #12" apontando para `githubIssueUrl`
- **AND** o link tem `target="_blank"` e `rel="noopener noreferrer"`

#### Scenario: Detalhe com tarefa vinculada
- **GIVEN** uma tarefa ligada à issue 12 de `dono/repo`
- **WHEN** o usuário abre o detalhe da tarefa
- **THEN** o link "Issue #12" aparece com nome acessível contendo "dono/repo" e "12"

#### Scenario: Tarefa sem vínculo
- **GIVEN** uma tarefa com os campos de vínculo `null`
- **WHEN** o card e o detalhe são exibidos
- **THEN** nenhum link de issue aparece

#### Scenario: Tarefa apagada vinculada
- **GIVEN** uma tarefa vinculada e apagada, aberta no detalhe
- **WHEN** o detalhe é exibido em modo somente leitura
- **THEN** o link da issue continua visível e clicável

### Requirement: Clientes só abrem URLs do GitHub em HTTPS
Web e Android MUST exibir o link apenas quando `githubIssueUrl` começar com `https://github.com/`. Com URL ausente, vazia ou fora desse formato (outro host, `http:`, `javascript:`), o cliente MUST NOT exibir o link e MUST continuar mostrando o restante da tarefa normalmente.

#### Scenario: URL com esquema perigoso
- **GIVEN** uma resposta com `githubIssueUrl` "javascript:alert(1)" e `githubIssueNumero` 12
- **WHEN** a tarefa é exibida
- **THEN** nenhum link de issue aparece
- **AND** o título e os demais dados da tarefa aparecem normalmente

#### Scenario: Host diferente do GitHub
- **GIVEN** `githubIssueUrl` "https://evil.example/dono/repo/issues/12"
- **WHEN** a tarefa é exibida
- **THEN** nenhum link de issue aparece

#### Scenario: HTTP sem TLS
- **GIVEN** `githubIssueUrl` "http://github.com/dono/repo/issues/12"
- **WHEN** a tarefa é exibida
- **THEN** nenhum link de issue aparece

#### Scenario: Número ausente com URL presente
- **GIVEN** `githubIssueUrl` válida e `githubIssueNumero` `null`
- **WHEN** a tarefa é exibida
- **THEN** nenhum link de issue aparece

### Requirement: Android mostra o link da issue vinculada
No Android, a tela de detalhe da tarefa MUST mostrar "Issue #N" quando houver vínculo válido e, ao tocar, MUST abrir `githubIssueUrl` no navegador do sistema. Sem vínculo válido, nada aparece.

#### Scenario: Tocar no link abre o navegador
- **GIVEN** uma tarefa ligada à issue 12 de `dono/repo`
- **WHEN** o usuário toca em "Issue #12" no detalhe
- **THEN** o sistema abre `githubIssueUrl` no navegador

#### Scenario: Resposta antiga sem os campos
- **GIVEN** uma resposta da API sem as chaves `githubRepo`, `githubIssueNumero` e `githubIssueUrl`
- **WHEN** o app decodifica e exibe a tarefa
- **THEN** a decodificação não falha
- **AND** nenhum link de issue aparece

### Requirement: Interface não edita o vínculo
Web e Android MUST NOT oferecer campo, botão ou ação para criar, alterar ou remover o vínculo com a issue nesta versão.

#### Scenario: Formulário sem campo de issue
- **GIVEN** o formulário de edição de uma tarefa vinculada
- **WHEN** o usuário o abre
- **THEN** não há campo para editar repo, número ou URL da issue
