# Tasks

## 1. Web: chips de duração

- [x] 1.1 `HabitoCampos.tsx`: trocar o `input number` por grupo de chips 15/30/45/60/90 + "Outro" com campo numérico e total legível (design, decisões 1-6); estilos em `habitos.css`; verificar com `HabitoCampos.duracao.test.tsx` (≥ 7): chip 60 define 60 e mostra "1h", editar 75 abre "Outro" com 75, clicar chip fecha "Outro", "Outro" = 20 mostra o erro de múltiplo, vazio mostra "Informe a duração em minutos.", METRICA não mostra duração, Enter/Espaço no chip aciona e `aria-pressed` muda.
- [x] 1.2 `HabitoDrawer.test.tsx`: chip 60 → submit chama `criarHabito` com `duracaoMinutos: 60`; "Outro" = 20 não chama a API; editar hábito de 75 envia 75; confirmar que os testes existentes de duração (`HabitoCampos.erros.test.tsx`, `HabitoDrawer.erros.test.tsx`) seguem verdes após ajustar os seletores.
- [ ] 1.3 Conferir no navegador embutido contra `.ui-opcoes/h08-duracao-atalhos.html` (opção 1), em largura desktop e mobile, e com Tab/Enter.

## 2. Fechamento

- [x] 2.1 Rodar `npm run test:coverage` e `npm run build` no frontend; elevar o piso de cobertura se subir (nunca baixar); usar `vi.mocked` em mocks.
- [ ] 2.2 Marcar a issue #128 e `plans/ui/ui-habitos-correcoes.md` como atendidas; abrir o PR só depois da `habito-validacao-por-campo`.
