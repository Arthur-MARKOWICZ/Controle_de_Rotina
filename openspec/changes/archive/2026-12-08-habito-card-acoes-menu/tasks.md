# Tasks

## 1. Dados do selo

- [x] 1.1 Em `HabitosPage`, buscar `listarHabitosDoDia()` com a lista, juntar por id e passar `feitoHoje` ao card; falha da consulta = sem selo e sem erro. Verificar: teste em `HabitosPage.test.tsx` (feliz, hábito fora do dia, falha 500/HTML do proxy/JSON inválido sem alterar a lista).

## 2. Card

- [x] 2.1 Em `HabitoCard.tsx`, trocar Concluir e Pausar sessão por botões só com ícone (nome acessível mantido) e mover Editar/Ver, Pausar/Reativar, Excluir/Restaurar para `Popover` + `.menu-acoes` (`Mais ações de <título>`). Verificar: `HabitoCard.test.tsx` cobre os 7 estados (ativo hoje, em andamento, não é dia, métrica, pausado, excluído, feito).
- [x] 2.2 Pausar desabilitado com a dica "Indisponível com sessão ativa" no menu. Verificar: teste com sessão ativa do hábito.
- [x] 2.3 Selo "✓ Feito hoje" no início da meta e borda verde; esconder Iniciar/✓ quando feito. Verificar: teste de renderização e de que Iniciar/Concluir não existem.
- [ ] 2.4 CSS em `styles/habitos.css`: ações em uma linha a 360 px, Excluir em perigo, selo e borda. Verificar: navegador embutido a 360 px (screenshot).

## 3. Testes (1 + 3 + 3)

- [x] 3.1 Menu: abrir e pausar chama `onPausar` (feliz); Esc fecha e devolve o foco; Excluir pede confirmação; falha ao pausar/excluir mostra erro e o card permanece; chamada dupla enquanto pendente não dispara duas vezes.
- [x] 3.2 Ajustar `HabitoCard.conclusao.test.tsx` e testes de `HabitosPage` que clicavam em Pausar/Excluir fora do menu. Verificar: `npm run test:coverage` e `npm run build` verdes.
- [x] 3.3 Confirmar que o arrastar para reordenar segue passando nos testes atuais (`reordena hábitos com seta no handle` e `reordena com o novo card (selo + menu) pela seta do handle` em `HabitosPage.test.tsx`).

## 4. Fechamento

- [x] 4.1 `openspec validate habito-card-acoes-menu --strict`; elevar o piso de cobertura do front se o piso medido subir (issue #132, plano da issue).
