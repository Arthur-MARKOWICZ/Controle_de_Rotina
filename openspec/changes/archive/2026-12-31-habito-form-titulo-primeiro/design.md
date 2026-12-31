# Design

## Context

`HabitoCampos.tsx` renderiza todos os campos numa sequência plana (Tags, Objetivos, Título, Descrição, tipo, duração/meta, dias, horário, lembretes). `HabitoDrawer.tsx` valida com `errosEmOrdem()` e foca o primeiro inválido por `id` via `focarControle`. O rodapé do drawer já é fixo fora da área rolável; o ganho vem de subir os obrigatórios. Escolha visual: opção 1 do comparativo `.ui-opcoes/habito-form-h07.html`.

## Goals / Non-Goals

**Goals:** nova ordem, Organização recolhível, foco no Título ao criar, erro abre a seção.

**Non-Goals:** mudar contrato, validações ou textos; atalhos de duração (H-08); abas ou passos; mobile.

## Decisions

- **`<details>`/`<summary>` nativo para Organização**, com `open` controlado por estado em `HabitoCampos`. Teclado e leitor de tela vêm de graça. Alternativa: botão com `aria-expanded`, mais código sem ganho.
- **Estado inicial de `open`** calculado uma vez na montagem: aberta se `tagIds`, `objetivoIds` ou `descricao` tiverem valor. Não reabrir nem fechar sozinho depois, para não surpreender quem digita.
- **Conteúdo sempre montado** dentro do `<details>` fechado. O navegador esconde, o estado e os valores permanecem, e o envio continua igual. Não desmontar os pickers.
- **Erro em campo escondido**: ao receber `erros.descricao`, `HabitoCampos` abre a seção; o foco existente em `HabitoDrawer` precisa rodar após a abertura (campo focável só com a seção aberta). Hoje `descricao` é o único campo de Organização com validação.
- **Foco inicial** com `autoFocus` no Título só quando `!tipoFixo` e o drawer está em modo criar (prop já distinguível por `tipoFixo`).
- **Ordem do DOM = ordem visual**, sem `tabindex` nem CSS `order`, para a ordem de tab sair certa.

## Risks / Trade-offs

- [`autoFocus` e animação do drawer] → focar após o `open` do `<dialog>`; verificar no navegador e no teste.
- [Conflito com H-06 em `HabitoCampos.tsx`/`HabitoDrawer.tsx`] → aplicar depois de concluir `habito-validacao-por-campo`.
- [Pickers fechados ainda carregam dados] → aceitável: já carregam hoje.
