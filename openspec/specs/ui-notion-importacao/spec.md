# ui-notion-importacao Specification

## Purpose
Define o card do Notion em Integrações, onde o usuário conecta, escolhe a base, confere a prévia e importa.

## Requirements

### Requirement: Card do Notion
A interface SHALL oferecer um card "Notion" em /perfil/integracoes e em /perfil/integracoes/notion, com item no menu lateral indicando o estado da conexão.

#### Scenario: Desconectado
- **WHEN** o usuário não conectou
- **THEN** o card mostra o campo de token mascarado, como obtê-lo e compartilhar a base, e o botão Conectar

#### Scenario: Indisponível
- **WHEN** o servidor não tem a integração configurada
- **THEN** o card informa a indisponibilidade, sem campo de token

#### Scenario: Erro ao carregar
- **WHEN** o status não pode ser carregado
- **THEN** o card mostra o erro e "Tentar de novo"

#### Scenario: Desconectar
- **WHEN** o usuário pede para desconectar e confirma
- **THEN** o card volta ao estado desconectado

### Requirement: Mapeamento e prévia no card
Conectado, o card SHALL mostrar o seletor de base, os seletores de colunas com pré-seleção da primeira coluna compatível e unidade minutos, e a prévia com avisos e contagens, atualizada a cada mudança.

#### Scenario: Sem bases
- **WHEN** nenhuma base é acessível
- **THEN** o card explica como compartilhar uma base no Notion

#### Scenario: Troca de base ou coluna
- **WHEN** o usuário muda uma escolha
- **THEN** a prévia anterior é descartada e a resposta atrasada de uma escolha antiga não a substitui

#### Scenario: Tela estreita
- **WHEN** a largura é de 375 px
- **THEN** o card não causa rolagem horizontal da página

#### Scenario: Tentar de novo
- **WHEN** o usuário tenta de novo depois de um erro
- **THEN** a base e as colunas escolhidas que ainda existem são mantidas

#### Scenario: Prévia anterior ainda em andamento
- **WHEN** a prévia é recusada porque outra ainda corre no servidor
- **THEN** o card espera e repete, sem mostrar erro

### Requirement: Importar
O botão SHALL informar quantas tarefas serão criadas, ficar desabilitado sem tarefas novas ou durante o envio, e ao terminar mostrar quantas foram criadas e ignoradas.

#### Scenario: Sucesso
- **WHEN** a importação termina
- **THEN** o card mostra o resultado com link para Tarefas

#### Scenario: Falha
- **WHEN** a importação responde erro
- **THEN** o card mostra a mensagem e mantém as escolhas

#### Scenario: Acesso revogado
- **WHEN** qualquer chamada responde "Acesso ao Notion revogado"
- **THEN** o card pede um token novo
