# Tasks

## 1. Lógica dos conjuntos

- [x] 1.1 Em `habitoForm.ts`, adicionar os conjuntos (todos, úteis, fim de semana), um comparador sem ordem e o novo texto do erro de dias; verificar com testes unitários (conjunto exato, ordem diferente, vazio, 6 de 7 dias, mensagem).

## 2. UI dos atalhos

- [x] 2.1 Em `HabitoCampos.tsx`, renderizar os três cartões (nome + intervalo) e o Limpar acima dos chips, com `aria-pressed` derivado; estilos em `styles/habitos.css` (mín. 44px, quebra no mobile); verificar nos testes de `HabitoCampos` (todos → 7 dias; úteis após fins de semana substitui; desmarcar chip desativa; clique repetido mantém; Limpar zera).
- [x] 2.2 Verificar em `HabitoDrawer.test.tsx`: criar com "Todos os dias" envia 7 dias; Limpar + salvar mostra a mensagem e não chama a API; hábito excluído com atalhos desabilitados e dias intactos; editar funciona.

## 3. Fechamento

- [x] 3.1 Rodar `npm run test:coverage` e `npm run build` em `frontend/frontend-web`; conferir 1+3+3 cumprido e subir o limite de cobertura se o piso medido aumentou.
