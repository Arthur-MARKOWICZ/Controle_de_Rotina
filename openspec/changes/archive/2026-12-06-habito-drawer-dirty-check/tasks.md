# Tasks

## 1. Dirty-check

- [x] 1.1 Criar `formularioAlterado()` em `habitoForm.ts` (dias, tagIds, objetivoIds e lembretes por conjunto; demais campos por igualdade) e verificar com testes unitários (≥ 7 cenários): título mudado → true; Seg off/on → false; tags ordem inversa → false; adicionar e remover a mesma tag → false; objetivos em outra ordem → false; dia realmente removido → true; lembrete trocado → true.
- [x] 1.2 Usar `formularioAlterado()` em `HabitoDrawer.tsx` no lugar dos `JSON.stringify` e verificar que `HabitoDrawer.test.tsx` existente continua verde.

## 2. Rodapé do drawer

- [x] 2.1 Substituir o `confirm()` de descarte pelo estado `confirmandoSaida` com rodapé "Descartar?" / Descartar / Continuar editando; `pedirFechar` ignora chamadas com confirmação aberta, `enviando` ou hábito excluído. Verificar que Excluir segue usando `useConfirmDialog`.
- [x] 2.2 Indicador "Alterações não salvas" (`role="status"`) e Salvar `disabled` sem mudança só em editar, em `HabitoDrawer.tsx` e `habitos.css`; verificar no navegador embutido contra `.ui-opcoes/habito-dirty-check.html` (opção 2), em largura desktop e mobile.
- [x] 2.3 Testes de `HabitoDrawer.test.tsx` (≥ 7 novos): mudar título e fechar → rodapé de descarte; Seg off/on e fechar → fecha direto; Continuar editando mantém valores; Descartar fecha; fechar duas vezes → uma única confirmação; hábito excluído nunca confirma nem mostra indicador; fechar enquanto salva não abre confirmação; Salvar desabilitado sem mudança e habilitado com mudança; indicador some após salvar.

## 3. Fechamento

- [x] 3.1 Rodar `npm run test:coverage` e `npm run build` no frontend, elevar o piso de cobertura se o medido subir e confirmar que `tsc -b` passa nos testes (usar `vi.mocked`).
- [x] 3.2 Marcar a issue #125 e `plans/ui/ui-habitos-correcoes.md` (“dirty-check estável”) como atendidos.
