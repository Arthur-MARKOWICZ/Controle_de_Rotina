# Tasks

## 1. Fluxo de criar

- [x] 1.1 `HabitoDrawer.tsx`: no ramo `criar`, trocar o `navigate('/habitos/<id>')` por `toast.success('Hábito criado', { action: 'Abrir' })` + `aoCriar` + `setAberto(false)`; "Abrir" navega para `/habitos/<id>` com o `search` capturado. Verificar com `HabitoDrawer.test.tsx` (ver 1.2).
- [x] 1.2 Testes novos em `HabitoDrawer.poscriacao.test.tsx` (≥ 7): criar fecha e chama `aoCriar` e o toast; URL final com `?tags=` preservada quando aberto da lista (`navigate(-1)`); idem quando aberto direto na URL; "Abrir" leva a `/habitos/<id>?tags=`; duplo clique envia 1 `POST`; 409 mantém drawer, valores e mensagem; 500/rede mantém drawer e não mostra toast; criar não abre a confirmação de descarte.
- [x] 1.3 Ajustar testes existentes que esperam o drawer virar edição após criar (`HabitoDrawer.test.tsx`, `HabitosPage.test.tsx`).

## 2. Fechamento

- [x] 2.1 `npm run test:coverage` e `npm run build` no frontend (`vi.mocked`, sem `.mock` direto); elevar o piso de cobertura se subir, nunca baixar.
- [x] 2.2 Atualizar `plans/ui/ui-habitos-correcoes.md` marcando a H-09 e referenciando a issue #129; reescrever os critérios da issue (sem "Criar e adicionar outro") ou abrir follow-up para ele.
