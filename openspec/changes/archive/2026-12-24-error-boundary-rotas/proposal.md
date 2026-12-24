# Proposal

## Why

Um erro de renderização fora das telas baixadas sob demanda (login, menu, barra superior, providers) derruba o app inteiro. E o limite que já existe nas telas só foi pensado para falha de download: não registra o erro e não se limpa quando a troca de rota mantém o mesmo componente (issue 234).

## What Changes

- O limite de erro hoje interno a `paginaSobDemanda` vira um componente compartilhado, que registra o erro e se limpa ao trocar de rota.
- Novo limite na raiz do app para erros fora de uma tela: mensagem e "Recarregar" no lugar da tela branca.
- Fora de escopo: enviar erros a um servidor ou serviço externo; erros de eventos e de código assíncrono; app mobile.

## Capabilities

### New Capabilities
- `ui-erro-de-tela`: o que o usuário vê, o que continua utilizável e o que é registrado quando a interface quebra ao renderizar.

### Modified Capabilities

Nenhuma. `ui-carregamento-paginas` (falha ao baixar uma tela) continua valendo como está.

## Impact

Só `frontend/frontend-web`: `src/feedback/` (componente novo), `src/lazy/paginaSobDemanda.tsx`, `src/App.tsx` e testes. Sem mudança de API, contrato ou dependências.
