# Design

## Contexto

`handleSubmit` em `HabitoDrawer.tsx` chama `criarHabito`, `toast.success`, `aoCriar` e depois `navigate('/habitos/<id>', { replace, state: { daLista: true } })`. Fechar já usa `voltarParaLista` (`navigate(-1)` se `daLista`, senão `navigate({ pathname: '/habitos', search })`). `TarefaDrawer` já fecha após criar com toast "Abrir".

## Decisões

- **Fechar via `setAberto(false)`**, como em `handleExcluir`: o `onExited` do `Drawer` chama `voltarParaLista`, que já preserva o `search`. Não se chama `pedirFechar`, que abriria a confirmação de descarte porque o formulário está alterado.
- **Remover o `navigate` para `/habitos/<id>`** do fluxo de criar: é ele que perde o `search`.
- **Toast com ação "Abrir"**: `toast.success('Hábito criado', { action: { label: 'Abrir', onClick } })`, copiando `TarefaDrawer.tsx`. `onClick` navega para `{ pathname: '/habitos/<id>', search }` com o `search` capturado na criação (o drawer já está desmontado quando o usuário clica). Limite aceito: se o usuário mudar o filtro antes de clicar, "Abrir" usa o filtro de antes.
- **Estado já coberto**: duplo clique é barrado por `enviando`; erro do `POST` cai no `catch` existente.

## Riscos

- `navigate(-1)` (aberto da lista) e `navigate({ pathname, search })` (aberto direto na URL) precisam de teste, ambos devem terminar com o mesmo `search`.
