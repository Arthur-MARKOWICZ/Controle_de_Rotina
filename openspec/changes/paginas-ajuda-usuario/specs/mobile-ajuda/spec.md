# Spec Delta

## Purpose

Leva a central de ajuda web e uma ajuda contextual nativa ao app Android, para o usuário consultar o guia sem sair do fluxo das telas.

## ADDED Requirements

### Requirement: Links para a central de ajuda web
O app MUST montar a URL da ajuda a partir da mesma origem já usada em "Esqueci a senha". Sem seção, a URL MUST ser `<base>/ajuda`; com seção, `<base>/ajuda#<secao>`. O login MUST mostrar o link Ajuda junto de Esqueci a senha. O perfil MUST mostrar o botão Central de ajuda junto de Lembretes e Sugestões do GitHub.

#### Scenario: URL sem seção
- **WHEN** o app monta o link da central de ajuda
- **THEN** a URL termina em `/ajuda`

#### Scenario: URL com seção
- **WHEN** o app monta o link da ajuda de tarefas
- **THEN** a URL termina em `/ajuda#tarefas`

#### Scenario: Login abre a ajuda
- **WHEN** o usuário toca em Ajuda na tela de login
- **THEN** o app abre a central de ajuda no navegador

#### Scenario: Perfil abre a ajuda
- **WHEN** o usuário toca em Central de ajuda no perfil
- **THEN** o app abre `/ajuda` no navegador

### Requirement: Ajuda contextual nativa
As cinco abas MUST mostrar um botão de ajuda na barra superior, à esquerda do perfil. Cada tela empilhada MUST mostrar o mesmo botão no slot de ações. O botão MUST ter descrição "Ajuda sobre" seguida do nome da tela e área mínima de 48dp. O painel MUST ser um bottom sheet com título, resumo, dicas e a ação "Abrir guia completo no navegador" para `/ajuda#<secao>`.

#### Scenario: Ajuda na aba Tarefas
- **WHEN** o usuário toca no ícone de ajuda da aba Tarefas
- **THEN** o sheet mostra o resumo de Tarefas e a ação para abrir o guia completo

#### Scenario: Ajuda numa tela empilhada
- **WHEN** o usuário abre o detalhe de uma tarefa e toca em ajuda
- **THEN** o sheet explica a tela de tarefa e oferece o guia completo da seção tarefas

#### Scenario: Fechar o sheet
- **WHEN** o sheet de ajuda está aberto e o usuário o dispensa
- **THEN** a tela de origem permanece igual
