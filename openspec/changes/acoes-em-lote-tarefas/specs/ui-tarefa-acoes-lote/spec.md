# Spec Delta

## Purpose

Permite selecionar várias tarefas na lista web e aplicar ações em lote com confirmação, Desfazer, teclado e layout utilizável no celular.

## ADDED Requirements

### Requirement: Seleção múltipla na lista
A lista de tarefas SHALL permitir selecionar tarefas e subtarefas aninhadas. A pessoa MUST poder selecionar a página atual e, quando o filtro tiver mais tarefas do que a página, escolher selecionar todas as N do filtro. Shift+clique MUST selecionar o intervalo. A seleção MUST ser limpa ao mudar filtro, visão ou página, salvo quando a seleção for de todo o filtro.

#### Scenario: Marcar uma tarefa
- **WHEN** a pessoa marca a caixa de uma tarefa
- **THEN** a barra de ações em lote aparece com a contagem 1

#### Scenario: Selecionar todas do filtro
- **WHEN** o filtro tem mais tarefas do que a página e a pessoa escolhe selecionar todas as N do filtro
- **THEN** a barra indica N selecionadas e a ação usa o filtro, não só os ids da página

#### Scenario: Shift+clique
- **WHEN** a pessoa marca uma tarefa e faz Shift+clique em outra da lista visível
- **THEN** o intervalo entre as duas fica selecionado

#### Scenario: Subtarefa aninhada
- **WHEN** a pessoa expande um pai e marca só a subtarefa
- **THEN** só a subtarefa entra na seleção

### Requirement: Barra com as ações em lote
A barra SHALL oferecer mudar prazo (incluindo sem prazo), mudar projeto (incluindo sem projeto), adicionar tags, remover tags, concluir e excluir. Na visão Excluídas a barra SHALL oferecer restaurar em lote. Sucesso e falha parcial MUST ser mostrados, com quais tarefas falharam e o motivo.

#### Scenario: Mudar prazo em lote
- **WHEN** a pessoa aplica um prazo novo às selecionadas
- **THEN** a lista recarrega e o sucesso é informado

#### Scenario: Sem prazo
- **WHEN** a pessoa escolhe sem prazo
- **THEN** as selecionadas ficam sem prazo

#### Scenario: Falha parcial visível
- **WHEN** o lote conclui algumas tarefas e outras falham
- **THEN** a tela lista as que falharam com título e motivo, oculta as ações enquanto a seleção estiver vazia e oferece dispensar o resumo

#### Scenario: Restaurar na visão Excluídas
- **WHEN** a visão é Excluídas e há seleção
- **THEN** a barra oferece restaurar em lote e não oferece excluir

### Requirement: Exclusão com contagem e Desfazer
Excluir em lote SHALL pedir confirmação com a contagem de tarefas afetadas devolvida pela prévia do servidor, incluindo subtarefas em cascata quando o pai está selecionado e o escopo "Todas do filtro". Depois de excluir, um toast MUST oferecer Desfazer, que restaura todas as tarefas daquele lote.

#### Scenario: Confirmação com contagem
- **WHEN** a pessoa pede para excluir 3 tarefas
- **THEN** o diálogo mostra a contagem 3 antes de confirmar

#### Scenario: Cancelar exclusão
- **WHEN** a pessoa cancela o diálogo de exclusão
- **THEN** nenhuma tarefa é excluída

#### Scenario: Desfazer o lote
- **WHEN** a exclusão em lote termina e a pessoa aciona Desfazer
- **THEN** todas as tarefas excluídas naquele lote voltam à lista

### Requirement: Teclado e acessibilidade
A seleção e a barra SHALL funcionar por teclado: Tab, Espaço para marcar, Enter nos botões e diálogos, Esc para limpar a seleção sem fechar um diálogo aberto. O atalho de selecionar todas MUST NOT conflitar com N, G, Ctrl+K e ?. Contraste MUST atender WCAG AA nos temas claro e escuro. No viewport abaixo de 640px a barra MUST NOT cobrir o fim da página nem cortar em tela estreita.

#### Scenario: Espaço marca a tarefa
- **WHEN** o foco está na caixa de seleção e a pessoa pressiona Espaço
- **THEN** a tarefa é marcada ou desmarcada

#### Scenario: Esc limpa a seleção
- **WHEN** há seleção, nenhum diálogo aberto e a pessoa pressiona Esc
- **THEN** a seleção é limpa

#### Scenario: Esc com diálogo aberto
- **WHEN** o diálogo de exclusão está aberto e a pessoa pressiona Esc
- **THEN** o diálogo fecha e a seleção permanece

#### Scenario: Atalho selecionar todas
- **WHEN** a pessoa usa o atalho documentado de selecionar todas na lista de tarefas
- **THEN** as tarefas visíveis da página ficam selecionadas
