# Design

## Context

Não há endpoint de busca: `GET /tarefas`, `/projetos` e `/habitos` são paginados (máx. 100) e não aceitam texto. Os atalhos globais (`useAtalhosTeclado`) ignoram Ctrl/Meta. `feedback/Combobox` já implementa o padrão ARIA combobox, mas é um seletor em popover, sem grupos.

## Goals / Non-Goals

**Goals:** só front-end, sem dependência nova, reaproveitando os fluxos existentes de criar, gerar plano e iniciar sessão.

**Non-Goals:** busca no servidor, busca aproximada (fuzzy), histórico de recentes, registro extensível de comandos.

## Decisions

1. **Filtro no cliente.** Ao abrir, carregar todas as páginas das três listas (tarefas com `status` em aberto; projetos `ATIVO`; hábitos), com `Promise.allSettled` para que a falha de uma não derrube as outras. Comparação: `normalize('NFD')` sem diacríticos, minúsculas, `includes`. Alternativa descartada: `GET /busca?q=` (DTO, contrato, proxy, índice e IT para um volume de um único usuário).
2. **Componente próprio `layout/PaletaComandos.tsx`** sobre `<dialog>` nativo com `showModal()` (foco preso e Esc de graça; devolver o foco como o `Drawer` faz), com `role="combobox"` + `aria-activedescendant`, `listbox` com `role="group"` por tipo e uma região `role="status"` para a contagem. Alternativa descartada: estender `Combobox` com grupos, modos e modo sempre aberto. A paleta entra em `paginaSobDemanda`/import dinâmico para não engordar o bundle inicial.
3. **Ctrl+K em `useAtalhosTeclado`**, tratado antes do descarte de modificadores e do `focoEmCampoEditavel`, sempre com `preventDefault`. Não abre se já houver `dialog[open]` modal na página, para não empilhar modais.
4. **Gerar plano via `location.state`.** A paleta navega para `/plano` com `{ gerar: true }`; `HomePage`, depois de carregar, limpa o state (`replace`) e chama `home.handleGerar()` se `podeGerar`, senão mostra um toast. Assim capacidade inicial, proposta e erros com "tentar de novo" continuam num lugar só.
5. **Iniciar timer como segundo modo da paleta.** Elegibilidade: a de `TarefaCard` (status, `restanteMinutos`, `temFilhos`, `bloqueada`) e `podeSessaoHabito`. Extrair de `TarefaCard` para um módulo compartilhado `blocoAbertoNoAprovado` e a condição de elegibilidade; o início usa `iniciarTarefaSessao`/`iniciarHabitoAvulso` + `registrarInicio` + `refrescarDoDia`, e `SessaoDuracaoDialog` quando não há bloco. A paleta fecha antes de abrir o diálogo de duração.
6. **Listas já abertas na tela** não são atualizadas pela paleta, exceto o bloco ativo (contexto de sessão). Disparar o mesmo evento `sessao-ativa:atualizada` se a tela precisar recarregar após o início.

## Risks / Trade-offs

- [Conta com milhares de tarefas em aberto: várias requisições ao abrir] → aceitável hoje; se passar de poucas páginas, trocar por `?q=` no servidor sem mudar a UI.
- [Ctrl+K é o atalho da barra de busca em alguns navegadores] → `preventDefault` só dentro do app autenticado.
- [Dados mudam com a paleta aberta] → recarrega a cada abertura; item sumido cai no tratamento de 404 da própria tela.
