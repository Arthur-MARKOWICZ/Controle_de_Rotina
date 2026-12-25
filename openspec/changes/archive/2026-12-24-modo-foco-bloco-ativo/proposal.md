# Proposal

## Why

Durante o timer, a tela inteira continua competindo por atenção (issue #230). Falta uma visão só com o que importa no bloco em execução, e um jeito de ver o tempo quando a aba está em segundo plano.

## What Changes

- Modo foco em tela cheia na web, aberto pela barra de sessão ativa: tarefa (ou hábito), tempo, subtarefas e os botões **Concluir** e **Pausar/Retomar**.
- "Subtarefas" são as irmãs da tarefa em execução: quando o timer é de uma subtarefa, aparecem o nome da tarefa mãe e as outras subtarefas, que podem ser marcadas como feitas. Tarefa sem mãe e hábito não têm lista (tarefa com filhas não ganha bloco).
- O título da aba mostra o tempo do timer em toda sessão ativa, dentro ou fora do modo foco.
- Sair do modo foco não altera a sessão.
- Pausa feita sem ciclo de foco concluído não conta como ciclo do Pomodoro; com o Pomodoro desligado, a pausa aparece sem a palavra "Pomodoro".

Fora do escopo: back-end, contrato OpenAPI, proxy, mobile, MCP; tela cheia do navegador (Fullscreen API); abortar e configurar Pomodoro dentro do modo foco; criar, editar ou desmarcar subtarefa ali.

## Capabilities

### New Capabilities
- `ui-modo-foco`: visão de foco do bloco em execução e tempo do timer no título da aba.

### Modified Capabilities

Nenhuma. A pausa reaproveita a da change `modo-pomodoro-timer`, ainda não arquivada; `ui-pomodoro` não existe em `openspec/specs/`, então os ajustes de pausa entram como requisitos de `ui-modo-foco`.

## Impact

- Web: `home/BlocoAtivo.tsx`, `home/PomodoroControles.tsx`, `execucao/SessaoAtivaContext.tsx`, novo componente do modo foco e seu CSS.
- APIs usadas, todas existentes: `GET /execucoes/ativa`, `GET /tarefas/{id}`, `GET /tarefas?parentId=`, `PATCH /tarefas/{id}`, `POST /execucoes/{id}/pausar|retomar|concluir`.
