# Proposal

## Why

No drawer de edição do hábito, o status não aparece, Pausar/Reativar só existem no card da lista e "Excluir hábito" é um botão ghost colado ao formulário, com o mesmo peso de um link. Para pausar, o usuário precisa fechar o drawer. Issue #130 (H-10), sub-issue de #120.

## What Changes

- Badge de status (Ativo/Pausado) no cabeçalho do drawer, em modo editar.
- Bloco "Estado" ao fim do formulário, antes do histórico: sequência atual e melhor, e botão Pausar/Reativar. Sem confirmação; não altera nem descarta o que foi digitado.
- Pausar desabilitado, com dica, quando há sessão ativa daquele hábito (mesma regra do card).
- "Zona de risco" separada por linha, com Excluir em estilo de perigo; a confirmação atual é mantida. Substitui a linha de streak e o botão ghost atuais.
- Pausar/Reativar no drawer atualiza lista e badge sem fechar; erro (409, rede) aparece no alerta do drawer e o status não muda.
- Sem mudança de contrato, API, backend, proxy ou mobile (opção 5 do comparativo `.ui-opcoes/h10-drawer-status-zona-risco.html`).

## Capabilities

### New Capabilities
- `ui-habito-drawer-estado`: status, sequência, Pausar/Reativar e Zona de risco no drawer de edição do hábito web.

### Modified Capabilities

## Impact

- `frontend/frontend-web/src/feedback/Drawer.tsx` (slot no cabeçalho), `habito/HabitoDrawer.tsx`, `styles/habitos.css`; testes `HabitoDrawer*.test.tsx` e `Drawer` .
- Reaproveita `pausarHabito`/`reativarHabito` de `habito/api/habitoApi.ts` e `useSessaoAtiva()`.
- Toca o mesmo arquivo da change `habito-validacao-por-campo` (H-06, task 1.4 aberta): concluir antes ou resolver conflito.
- Fora de escopo: mudanças no card da lista, confirmação ao pausar, microcopy (H-11).
