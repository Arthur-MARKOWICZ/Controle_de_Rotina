# ui-paleta-comandos Specification

## Purpose
Uma caixa única na aplicação web para achar tarefas, projetos e hábitos e disparar as ações mais comuns sem sair do teclado.

## Requirements

### Requirement: Abrir e fechar a paleta
A aplicação autenticada SHALL abrir a paleta com Ctrl+K ou Cmd+K, inclusive com o foco em campo editável, e pelo botão "Buscar" da barra superior. O foco SHALL ir para o campo de busca; Esc SHALL fechar e devolver o foco ao elemento de origem.

#### Scenario: Atalho com foco em campo de texto
- **WHEN** o usuário pressiona Ctrl+K enquanto digita em um campo
- **THEN** a paleta abre com o foco na busca, sem acionar o atalho do navegador e sem alterar o texto do campo

#### Scenario: Fechar com Esc
- **WHEN** a paleta está aberta e o usuário pressiona Esc
- **THEN** ela fecha e o foco volta ao elemento que o tinha antes

#### Scenario: Outro diálogo modal aberto
- **WHEN** há outro diálogo modal aberto e o usuário pressiona Ctrl+K
- **THEN** a paleta não abre

#### Scenario: Reabrir
- **WHEN** o usuário fecha a paleta e abre de novo
- **THEN** a busca está vazia e os dados são recarregados

### Requirement: Busca global
A paleta SHALL filtrar por título, ignorando maiúsculas e acentos, as tarefas em aberto (pendente, em progresso, atrasada; inclui subtarefas), os projetos ativos e os hábitos não excluídos do usuário, agrupados por tipo. Sem texto, SHALL mostrar apenas as ações.

#### Scenario: Abrir um resultado
- **WHEN** o usuário digita "relatorio" e escolhe a tarefa "Relatório mensal"
- **THEN** a paleta fecha e a ficha dessa tarefa abre

#### Scenario: Nenhum resultado
- **WHEN** nada corresponde ao texto
- **THEN** a paleta mostra "Nenhum resultado" e Enter não faz nada

#### Scenario: Itens fora do escopo
- **WHEN** o texto corresponde só a uma tarefa finalizada, cancelada ou excluída, ou a um projeto arquivado
- **THEN** o item não aparece

#### Scenario: Carregando
- **WHEN** os dados ainda não chegaram
- **THEN** a paleta indica "Carregando…", as ações continuam utilizáveis e "Nenhum resultado" não aparece

#### Scenario: Falha em uma das listas
- **WHEN** a listagem de um tipo falha
- **THEN** os outros tipos e as ações continuam disponíveis e a paleta informa que a busca está incompleta

### Requirement: Uso só com teclado
Setas para cima e para baixo SHALL mover a opção ativa (dando a volta nas pontas) e Enter SHALL executá-la, sem que o foco saia do campo de busca.

#### Scenario: Navegar e executar
- **WHEN** o usuário está na última opção e pressiona seta para baixo, depois Enter
- **THEN** a primeira opção fica ativa e é executada

#### Scenario: Texto muda
- **WHEN** o usuário altera o texto da busca
- **THEN** a primeira opção do novo resultado fica ativa

### Requirement: Anúncio para leitor de tela
A paleta SHALL expor o campo como combobox ligado a uma lista de opções agrupadas, identificar a opção ativa e anunciar a quantidade de resultados em uma região viva.

#### Scenario: Resultados filtrados
- **WHEN** a busca passa a ter 3 resultados
- **THEN** a região viva anuncia "3 resultados"

#### Scenario: Sem resultados
- **WHEN** a busca não encontra nada
- **THEN** a região viva anuncia "Nenhum resultado"

### Requirement: Ações de criação e navegação
A paleta SHALL oferecer "Nova tarefa", "Novo projeto", "Novo hábito" e "Ir para" cada tela do menu principal, filtráveis pelo mesmo texto.

#### Scenario: Nova tarefa
- **WHEN** o usuário escolhe "Nova tarefa"
- **THEN** a paleta fecha e o mesmo fluxo de nova tarefa do atalho N é acionado

#### Scenario: Ir para uma tela
- **WHEN** o usuário escolhe "Ir para Calendário"
- **THEN** a paleta fecha e o calendário abre

### Requirement: Gerar plano de hoje
A ação "Gerar plano de hoje" SHALL levar à tela Plano e executar a mesma geração do botão da tela, com as mesmas verificações.

#### Scenario: Sem plano aprovado
- **WHEN** o usuário escolhe a ação e a geração é permitida
- **THEN** a tela Plano abre e o plano de hoje é gerado uma única vez

#### Scenario: Geração não permitida
- **WHEN** já existe plano aprovado ou proposta pendente
- **THEN** a tela Plano abre, nada é gerado e uma mensagem explica o motivo

#### Scenario: Recarregar a página depois
- **WHEN** o usuário recarrega ou volta para a tela Plano
- **THEN** a geração não se repete

#### Scenario: Sem capacidade configurada
- **WHEN** falta capacidade para hoje
- **THEN** o diálogo de capacidade inicial abre, como no botão da tela

### Requirement: Iniciar timer
A ação "Iniciar timer" SHALL listar na própria paleta as tarefas e hábitos que hoje aceitam sessão, com as mesmas regras e o mesmo fluxo de início dos cartões.

#### Scenario: Hábito elegível
- **WHEN** o usuário escolhe um hábito ativo previsto para hoje
- **THEN** a sessão inicia e o bloco ativo aparece

#### Scenario: Tarefa sem bloco no plano aprovado
- **WHEN** o usuário escolhe uma tarefa elegível sem bloco aberto hoje
- **THEN** o diálogo de duração abre e a sessão só inicia após a confirmação

#### Scenario: Tarefa não elegível
- **WHEN** a tarefa está bloqueada, tem subtarefas ou não tem minutos restantes
- **THEN** ela não aparece na lista de "Iniciar timer"

#### Scenario: Início recusado
- **WHEN** a API recusa ou falha ao iniciar
- **THEN** a mensagem de erro é mostrada e nenhuma sessão aparece

#### Scenario: Voltar do modo timer
- **WHEN** no modo "Iniciar timer" o usuário pressiona Backspace com a busca vazia
- **THEN** a paleta volta à lista principal
