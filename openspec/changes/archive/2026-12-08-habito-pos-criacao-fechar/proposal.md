# Proposal

## Why

Depois de "Criar hábito" o drawer continua aberto como "Editar hábito", com histórico vazio, e parece que nada terminou. Além disso `HabitoDrawer.tsx` navega para `/habitos/<id>` sem `location.search`, então o filtro de tag e a visão da lista se perdem. Issue #129 (H-09, sub-issue de #120).

## What Changes

- Ao criar com sucesso, o drawer mostra o toast "Hábito criado" com a ação "Abrir", fecha e volta à lista com a mesma URL de antes (filtro de tag, visão e página), em vez de virar edição.
- A ação "Abrir" do toast abre `/habitos/<id>` preservando o `search` da lista.
- Falha do `POST` mantém o comportamento atual: drawer aberto, valores e mensagem de erro preservados.
- Fora de escopo: "Criar e adicionar outro" (opção descartada na exploração; a issue precisa ser reescrita ou ganhar follow-up).

## Capabilities

### New Capabilities
- `ui-habito-pos-criacao`: o que acontece no drawer web de hábito depois de criar (fechar, toast, preservar a URL da lista).

### Modified Capabilities

## Impact

- `frontend/frontend-web/src/habito/HabitoDrawer.tsx` (fluxo de criar) e seus testes.
- Sem mudança de API, DTO, contrato OpenAPI, proxy ou mobile.
- `plans/ui/ui-habitos-correcoes.md`: marcar H-09 e referenciar a issue #129.
