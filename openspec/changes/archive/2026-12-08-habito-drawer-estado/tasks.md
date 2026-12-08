# Tasks

## 1. Pré-requisito

- [x] 1.1 Confirmar o estado de `habito-validacao-por-campo` (task 1.4) e resolver a ordem de aplicação; verificar com `openspec list` e `npm test` verde.

## 2. Drawer: cabeçalho e Estado

- [x] 2.1 `Drawer.tsx`: prop `headerEnd` entre título e fechar; verificar com teste do `Drawer` (≥ 7: renderiza, ausente por padrão, foco inicial intacto, Esc fecha, `aria-labelledby` segue o título, `busy`, rodapé).
- [x] 2.2 `HabitoDrawer.tsx`: badge de status no cabeçalho (Ativo/Pausado/Excluído; nenhum em criar) e bloco Estado com sequência atual e melhor no lugar da linha `habito-streak-detalhe`; verificar com `HabitoDrawer.estado.test.tsx` (≥ 7: ativo, pausado, excluído, criar sem badge, sequência 5/12, sequência 0, linha antiga removida).

## 3. Pausar e Reativar

- [x] 3.1 `handlePausar`/`handleReativar` com `pausarHabito`/`reativarHabito`, toast, `aoAtualizar`, `aria-busy` e trava de duplo clique, sem tocar nos valores do form; verificar com testes (≥ 7: pausar → PAUSADO e toast, reativar, 409 mostra mensagem e mantém estado, falha de rede mantém estado, alterações não salvas preservadas e aviso mantido, duplo clique chama uma vez, hábito excluído sem os botões).
- [x] 3.2 Pausar desabilitado com dica "Finalize a sessão para pausar" quando `useSessaoAtiva()` é deste hábito; verificar com testes (≥ 7: mesma sessão desabilita, outro hábito habilita, sem sessão, Reativar não é bloqueado, sessão encerrada reabilita, dica ligada por `aria-describedby`, nenhuma chamada à API quando desabilitado).

## 4. Zona de risco

- [x] 4.1 Mover Excluir para `.habito-zona-risco` em estilo de perigo (`habitos.css`, tokens `--danger*`), mantendo `handleExcluir` e o diálogo; verificar com testes (≥ 7: só na zona de risco, confirma exclui e fecha, cancela não exclui, erro de exclusão mostra alerta, excluído sem a zona, criar sem a zona, rótulo acessível).

## 5. Fechamento

- [ ] 5.1 Conferir no navegador embutido contra a opção 5 do comparativo, em largura desktop e mobile, nos estados Ativo e Pausado.
- [ ] 5.2 Rodar `npm run test:coverage` e `npm run build` no frontend (mocks via `vi.mocked`); elevar o piso de cobertura se subir, nunca baixar; marcar a issue #130 e `plans/ui/ui-habitos-correcoes.md` como atendidos.
