# Tasks

Partir de `origin/main` (a change depende do Pomodoro, já em `main`). Comandos em `frontend/frontend-web`. Cada unidade com lógica segue a regra 1 + 3 + 3 do AGENTS.md.

## 1. Título da aba

- [x] 1.1 Mostrar tempo e título do bloco no `document.title` a partir de `home/BlocoAtivo.tsx` e restaurar o da rota ao encerrar; verificar com testes em relógio falso (contando, excedido, pausado, troca de rota com `DocumentTitle`, concluir, abortar, falha ao concluir mantém o tempo)

## 2. Modo foco

- [x] 2.1 Criar `ModoFoco.tsx` (dialog, título, tempo, Sair) e o botão "Modo foco" na barra; verificar com testes que sair por botão e Esc não chama a API nem muda a sessão, devolve o foco, barra os atalhos globais e fecha quando a sessão acaba
- [x] 2.2 Ligar Concluir e Pausar/Retomar, com erro dentro do diálogo; verificar com testes de sucesso, clique duplo, 409, 500 e HTML do proxy
- [x] 2.3 Só somar ciclo quando o foco terminou e usar rótulos neutros com Pomodoro desligado; verificar com testes em `SessaoAtivaContext.pomodoro.test.tsx` e `PomodoroControles.test.tsx`
- [x] 2.4 Carregar e marcar subtarefas irmãs; verificar com testes de hábito, tarefa sem mãe, sem irmãs, bloqueada, cancelada, falha na carga, falha ao marcar e garantia de que `concluirTarefaDireto` não é chamado
- [x] 2.5 Estilizar em claro e escuro, com alvo de toque e transição só em `prefers-reduced-motion: no-preference`; verificar com teste de CSS no padrão de `design-system.css.test.ts`

## 3. Integração

- [x] 3.1 Acrescentar o modo foco à ajuda do timer em `ajuda/conteudoAjuda.ts`; verificar com os testes de `ajuda/`
- [x] 3.2 Rodar `npm run test:coverage` e `npm run build`; verificar que passam e que os limites de cobertura não caíram
- [x] 3.3 Testar no navegador em desktop e 375 px: iniciar, abrir foco, pausar, marcar subtarefa, sair, concluir; verificar título da aba e movimento reduzido
