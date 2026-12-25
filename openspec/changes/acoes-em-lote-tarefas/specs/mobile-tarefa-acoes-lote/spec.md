# Spec Delta

## Purpose

Permite selecionar várias tarefas na lista Android e aplicar as ações em lote do endpoint compartilhado, com resultado e falhas visíveis.

## ADDED Requirements

### Requirement: Seleção múltipla na lista Android
A lista de tarefas do app SHALL permitir entrar em modo de seleção, marcar tarefas e subtarefas carregadas e selecionar todas as visíveis. A área de toque MUST ter no mínimo 48dp e os controles MUST ter `contentDescription`.

#### Scenario: Entrar em seleção
- **WHEN** a pessoa inicia a seleção e marca uma tarefa
- **THEN** a barra de ações em lote aparece com a contagem

#### Scenario: Marcar subtarefa
- **WHEN** o pai está expandido e a pessoa marca só a subtarefa
- **THEN** só a subtarefa entra na seleção

#### Scenario: Sair da seleção
- **WHEN** a pessoa cancela o modo de seleção
- **THEN** as marcas somem e a lista volta ao uso normal

### Requirement: Ações em lote no Android
O app SHALL enviar as ações ao endpoint de lote: prazo ou sem prazo, projeto ou sem projeto, adicionar tags, remover tags, concluir e excluir. Excluir MUST pedir confirmação com a contagem da prévia do servidor, inclusive em "Todas do filtro", e oferecer desfazer o lote. O resultado MUST mostrar aplicadas e falhas parciais. Restaurar em lote MUST NOT aparecer enquanto o app não tiver a visão Excluídas.

#### Scenario: Concluir selecionadas
- **WHEN** a pessoa conclui as tarefas selecionadas
- **THEN** o app mostra o resultado e recarrega a lista

#### Scenario: Excluir com contagem
- **WHEN** a pessoa pede para excluir as selecionadas
- **THEN** o diálogo mostra a contagem antes de confirmar

#### Scenario: Desfazer exclusão
- **WHEN** a exclusão em lote termina e a pessoa desfaz
- **THEN** o app restaura os ids excluídos daquele lote

#### Scenario: Falha parcial
- **WHEN** o lote aplica algumas tarefas e outras falham
- **THEN** o app mostra quais falharam e o motivo mesmo depois de limpar a seleção, com opção de dispensar

#### Scenario: Desfazer visível após exclusão
- **WHEN** a exclusão em lote termina e a seleção é limpa
- **THEN** o botão Desfazer exclusão permanece visível até desfazer ou dispensar

#### Scenario: Sem visão Excluídas
- **WHEN** a lista Android está no uso atual de tarefas abertas
- **THEN** não há ação de restaurar em lote
