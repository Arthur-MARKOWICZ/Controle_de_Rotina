# Tasks

Cada unidade com lógica segue o "1 + 3 + 3" do AGENTS.md (≥ 7 cenários).

## 1. Paleta: abrir, buscar e navegar

- [x] 1.1 Criar o carregamento e filtro das três listas (todas as páginas, falha parcial, acentos) com testes cobrindo sucesso, lista vazia, várias páginas, falha de uma e de todas, 401, HTML do proxy; `npx vitest run src/layout` passa
- [x] 1.2 Criar `PaletaComandos` (dialog, combobox/listbox agrupado, setas/Enter, região viva, ações de criar e "Ir para") com testes dos cenários de busca, teclado e leitor de tela da spec; vitest passa
- [x] 1.3 Ligar Ctrl/Cmd+K em `useAtalhosTeclado`, botão "Buscar" no `AppShell`, linha na ajuda de atalhos e CSS com os tokens existentes; testes de `useAtalhosTeclado` e `AppShell` cobrem campo editável, modal aberto e foco restaurado

## 2. Ações de plano e timer

- [x] 2.1 "Gerar plano de hoje" via `location.state` em `HomePage`, com testes: gera uma vez, plano aprovado, proposta pendente, falta de capacidade, erro da API, state limpo após recarregar
- [x] 2.2 Extrair de `TarefaCard` a elegibilidade e `blocoAbertoNoAprovado` para módulo compartilhado; testes atuais de `TarefaCard` passam sem mudança de comportamento e o módulo ganha os próprios cenários
- [x] 2.3 Modo "Iniciar timer" (tarefas e hábitos elegíveis, diálogo de duração, erro, Backspace volta) com testes dos cenários da spec

## 3. Verificação

- [x] 3.1 `npm run test:coverage`, `npm run build` e `npm run lint` passam; subir o limite de cobertura em `vite.config.ts` se o piso medido aumentar
- [x] 3.2 No navegador, só com teclado: abrir com Ctrl+K, achar tarefa, projeto e hábito, gerar plano e iniciar timer; conferir nomes e anúncios na árvore de acessibilidade, em desktop e 375px
