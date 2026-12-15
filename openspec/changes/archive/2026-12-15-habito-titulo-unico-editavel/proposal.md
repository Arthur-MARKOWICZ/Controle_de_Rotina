# Proposal

## Why

Issue #143: o usuário quer poder trocar o título de um hábito livremente, mas dois hábitos não podem ficar com o mesmo título. Hoje o backend não valida duplicidade (nem na criação nem na edição), e o pedido de "não consigo alterar o título" precisa ser reproduzido e coberto por teste para garantir que a edição de título funciona de ponta a ponta.

## What Changes

- Título de hábito passa a ser único por usuário (sem diferenciar maiúsculas/minúsculas, ignorando espaços nas pontas), considerando hábitos ativos e pausados; hábitos excluídos (soft delete) não contam.
- Criar e editar hábito com título já usado por outro hábito do usuário responde **409** com ProblemDetail (`title` "Hábito já existe", propriedade `titulo`).
- Editar mantendo o próprio título (ou só mudando maiúsculas/minúsculas do próprio hábito) continua permitido.
- Página `/habitos/:id` (seção "Como medir") e drawer de criação mostram a mensagem do 409 e preservam o que o usuário digitou.
- Testes cobrindo a troca livre de título e os casos de duplicidade (backend e front).
- Sem migração: dados existentes com títulos repetidos continuam válidos; a regra só barra novas colisões.

## Capabilities

### New Capabilities
- `habito-titulo`: título editável de hábito e regra de unicidade por usuário (criar/editar, 409, exceções).

### Modified Capabilities

## Impact

- Backend: `HabitoRepository` (2 `existsBy`), `HabitoService.criar/atualizar`, nova `HabitoTituloDuplicadoException` em `shared/exception`; `HabitoServiceTest` e `HabitoIT`.
- Contrato OpenAPI: nenhum DTO/endpoint novo; só novo status 409 documentado se já houver anotação de respostas (checar `ContratoOpenApiIT`).
- Frontend: `HabitoPaginaPage` e `HabitoDrawer` (exibição do erro) + testes.
- Mobile: fora do escopo (só consome o erro genérico da API).
