# Design

## Context

`SessaoAtivaProvider` detém a sessão e as ações (concluir, pausar, retomar) e renderiza `BlocoAtivo`, que tem o relógio de 1 s. A sessão em memória não guarda o id da tarefa (`registrarInicio` recebe só a execução). `DocumentTitle` define o título só na troca de rota. Ver proposal.md.

## Goals / Non-Goals

**Goals:** só front-end; nenhum segundo timer nem segunda fonte de estado.

**Non-Goals:** os listados em proposal.md; refatorar o provider.

## Decisions

### D1. `<dialog>` com `showModal()`
`ModoFoco.tsx` é renderizado pelo provider e ocupa a viewport. Dá foco preso, fundo inerte e Esc sem código. Os atalhos globais são barrados com `stopPropagation` num listener de `keydown` no `document`, ativo enquanto o diálogo está aberto: um listener no próprio diálogo não bastaria, porque um botão desabilitado joga o foco no `body` e a tecla chegaria a `window`.
*Alternativas:* rota `/foco` (perde o contexto da página e exige tratar acesso sem sessão); Fullscreen API (falha no iPhone e Esc fica com o navegador).

### D2. Concluir fecha o diálogo antes de concluir
Toasts e a animação de conclusão ficariam atrás da camada do `<dialog>`. Fechar e chamar `handleConcluir` reaproveita os dois. Pausar/retomar mantêm o diálogo: os handlers passam a devolver a mensagem de erro, exibida em `role="alert"` dentro dele.

### D3. Pausa reaproveita os endpoints do Pomodoro
Ao pausar, o cliente anota no `localStorage` se o ciclo estava completo, ligado ao `pausaIniciadaEm`, e `handleRetomarFoco` usa essa anotação (o relógio do navegador pode divergir do servidor). Sem anotação (pausa feita em outro aparelho), só soma se `segundosFocoNoCiclo >= focoMin * 60`. Os rótulos neutros com Pomodoro desligado ficam em `PomodoroControles` e `BlocoAtivo`.

### D4. Subtarefas buscadas ao abrir
`buscarSessaoAtiva()` → `tarefaResumo.id` → `buscarTarefa` → `parentId` → `buscarTarefa(parentId)` e `listarTarefas({ parentId, size: 100, sort: 'ordem' })`. Sem mudar chamadores de `registrarInicio`.
Marcar usa `atualizarTarefa(id, { status: 'FINALIZADA' })`.
*Alternativa:* `concluirTarefaDireto`, usado pelo card da lista, credita o restante da estimativa como sessão: contaria tempo e XP em dobro com o timer rodando.

### D5. Título no `BlocoAtivo`
Um efeito usa o relógio que já existe e `useLocation`, para reaplicar depois do `DocumentTitle` a cada troca de rota; na limpeza restaura `tituloPorRota(pathname)`. O tempo usa `formatarTempoRestante`.

### D6. Ressincronização com o servidor
A sessão é relida (`refrescarDoDia`) quando pausar ou retomar falha, quando a aba volta a ficar visível sem ação em curso e quando o modo foco encontra outra execução em `GET /execucoes/ativa`. Se a sessão acabou, o modo foco fecha e a mensagem vai para o toast, como toda falha que chega depois de fechado. Marcar uma irmã dispara `sessao-ativa:atualizada`, que a Home e a `TarefasPage` ouvem para recarregar.

## Risks / Trade-offs

- [Aba em segundo plano desacelera intervalos] → o tempo vem do relógio de parede; a granularidade é de minutos.
- [Ordem dos efeitos de título] → teste com `DocumentTitle` e a barra juntos, trocando de rota.
- [`BlocoAtivo` passa a exigir Router] → ajustar os testes que o renderizam solto.
- [A última irmã pendente] → a tarefa em execução segue aberta, então marcar irmãs nunca finaliza a mãe.
- [Retomada feita em outro aparelho não soma o ciclo] → a pausa pode ser oferecida de novo; aceito.
- [Releitura atrasada da Home pode desfazer uma pausa na tela] → novo clique recebe 409 e a releitura corrige; aceito.
