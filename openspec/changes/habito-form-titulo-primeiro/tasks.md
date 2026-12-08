# Tasks

## 1. Pré-requisito

- [x] 1.1 Confirmar que `habito-validacao-por-campo` (H-06) está concluída e mesclada nesta branch; verificar com `openspec list` (change completa ou arquivada) e `npm test` verde.

## 2. Reordenar e recolher

- [x] 2.1 `HabitoCampos.tsx`: reordenar para Título → Como medir → Duração/Unidade+Meta → Dias → Horário e lembretes; verificar com `HabitoCampos.test.tsx` (≥ 7: ordem no DOM, tipo quantidade mantém a ordem, ordem de tab, erros por campo seguem funcionando, atalhos de dias, lembretes, tipo fixo na edição).
- [x] 2.2 Seção Organização (`<details>`) com Tags, Objetivos e Descrição, recolhida ao criar e aberta ao editar se houver valores; verificar com testes (≥ 7: criar recolhida, editar com tags abre, com objetivos abre, com descrição abre, sem valores recolhida, recolher/abrir não perde a descrição, valores recolhidos vão no envio).
- [x] 2.3 Erro de `descricao` abre a seção e foca o campo em `HabitoDrawer.tsx`/`HabitoCampos.tsx`; verificar com `HabitoDrawer.erros.test.tsx` (descrição inválida recolhida: abre, mostra mensagem, foca, `criarHabito` não chamado).
- [x] 2.4 Foco no Título ao abrir em modo criar e não em editar; verificar com `HabitoDrawer.test.tsx` (foco no criar, sem foco forçado no editar, criar só com Título + dias + duração).

## 3. Estilo e conferência

- [x] 3.1 CSS da seção Organização em `styles/habitos.css` com tokens existentes; conferir no navegador embutido em 1280×720 que Título, Como medir, Duração, Dias e "Criar hábito" cabem sem rolar, e em largura mobile.

## 4. Fechamento

- [x] 4.1 `npm run test:coverage` e `npm run build` no frontend (`tsc -b` com `vi.mocked`); elevar o piso de cobertura se subir, nunca baixar.
- [x] 4.2 Atualizar `plans/ui/ui-habitos-correcoes.md` marcando a H-07 e referenciar a issue #127.
