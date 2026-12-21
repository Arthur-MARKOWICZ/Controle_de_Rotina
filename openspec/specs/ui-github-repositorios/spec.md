# ui-github-repositorios Specification

## Purpose
Mostrar, em Integrações e no projeto, quais repositórios do GitHub estão liberados e ligados, e levar o usuário ao GitHub quando falta um repositório.

## Requirements

### Requirement: Tabela de repositórios em Integrações
Com o GitHub conectado, o card em `/perfil/integracoes` MUST mostrar a conta, `conectadoEm` e uma tabela dos repositórios liberados com nome, badge de visibilidade (Privado/Público) e o projeto ligado (link) ou "Sem projeto" com a ação "Criar projeto". O carregamento MUST usar Skeleton e o botão de conectar MUST se chamar "Conectar GitHub".

#### Scenario: Lista com repositórios ligados e livres
- **GIVEN** 4 repositórios liberados, 2 ligados a projetos
- **WHEN** a página abre
- **THEN** a tabela mostra 4 linhas, 2 com o link do projeto e 2 com "Criar projeto"

#### Scenario: Nenhum repositório liberado
- **WHEN** a lista vem vazia
- **THEN** a tabela é substituída por um aviso explicando que nenhum repositório foi liberado, com o botão "Liberar no GitHub"

#### Scenario: Falha ao carregar repositórios
- **WHEN** a leitura da lista falha
- **THEN** o card mostra a mensagem de erro e "Tentar de novo", sem esconder o status da conta

### Requirement: Liberar mais repositórios
O cabeçalho da tabela MUST ter "Liberar mais no GitHub" (abre em nova aba a URL de `GET /integracoes/github/gerenciar`) e "Atualizar" (relê a lista). O aviso "GitHub conectado." MUST poder ser fechado.

#### Scenario: Liberar mais
- **WHEN** o usuário aciona "Liberar mais no GitHub"
- **THEN** a URL de gerenciamento é pedida ao backend e aberta em nova aba com `noopener`

#### Scenario: Atualizar após liberar
- **WHEN** o usuário volta do GitHub e aciona "Atualizar"
- **THEN** a lista é recarregada e o repositório novo aparece

#### Scenario: Aviso fechável
- **WHEN** o usuário fecha o aviso "GitHub conectado."
- **THEN** o aviso some

### Requirement: Linha do repositório no projeto
Na página do projeto, com repositório ligado, a seção MUST ocupar a largura da página e mostrar uma linha com ícone, `dono/repo`, badge de visibilidade, link externo e menu ⋯ com "Trocar repositório", "Abrir no GitHub" e "Desligar". Sem repositório, MUST mostrar um estado vazio que explica o que ligar faz e oferece "Escolher repositório" e "Liberar outro no GitHub".

#### Scenario: Repositório ligado
- **GIVEN** um projeto com repo privado ligado
- **WHEN** a página abre
- **THEN** a linha mostra `dono/repo` com badge "Privado" e o menu ⋯ com as três ações

#### Scenario: Estado vazio
- **GIVEN** um projeto sem repo
- **WHEN** a página abre
- **THEN** aparece a explicação e os botões "Escolher repositório" e "Liberar outro no GitHub"

#### Scenario: Status do GitHub falha
- **WHEN** a leitura do status falha (não é "indisponível no servidor")
- **THEN** a seção mostra a mensagem de erro e "Tentar de novo"

#### Scenario: Indisponível no servidor
- **WHEN** o status diz que a integração não está disponível
- **THEN** a seção não aparece

### Requirement: Escolha de repositório com busca
A escolha de repositório MUST ser um combobox com busca. Repositórios já ligados a outro projeto MUST aparecer desabilitados com o nome do projeto, e o rodapé da lista MUST oferecer "Liberar no GitHub" e "Atualizar".

#### Scenario: Busca no combobox
- **WHEN** o usuário digita parte do nome
- **THEN** só os repositórios que combinam são listados

#### Scenario: Repositório usado por outro projeto
- **WHEN** a lista abre
- **THEN** o repo já ligado a outro projeto aparece desabilitado com o nome desse projeto

#### Scenario: Lista sem resultado
- **WHEN** a busca não encontra nada
- **THEN** a lista mostra "Nenhum repositório encontrado" e o rodapé continua visível

### Requirement: Switches de sincronização com ajuda e feedback
A dica de cada switch MUST estar associada ao controle por `aria-describedby`, e "Criar issue ao criar tarefa" MUST ter dica sobre a publicação do título e da descrição. Alternar um switch MUST dar feedback de sucesso.

#### Scenario: Feedback ao alternar
- **WHEN** o usuário liga ou desliga "Criar tarefa ao abrir issue" e o salvamento dá certo
- **THEN** um toast confirma e o switch fica no novo estado

#### Scenario: Erro ao alternar
- **WHEN** o salvamento falha
- **THEN** o switch volta ao estado salvo e a mensagem de erro aparece

#### Scenario: Dica ligada ao controle
- **WHEN** um leitor de tela foca o switch de issue automática
- **THEN** a dica sobre publicação é lida como descrição do controle
