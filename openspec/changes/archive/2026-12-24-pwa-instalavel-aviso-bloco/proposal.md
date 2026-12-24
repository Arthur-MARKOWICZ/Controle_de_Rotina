# Proposal

## Why

No computador e no iPhone o app web não tem ícone, instalação nem aviso de que um bloco vai começar ([issue #228](https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina/issues/228), OPP-025).

## What Changes

- App web instalável: manifest, ícones PNG (inclusive o do iOS) e service worker mínimo.
- O service worker não guarda nada em cache, então um deploy novo chega como hoje.
- Aviso opcional, desligado por padrão, quando um bloco do plano aprovado de hoje chega ao horário. Liga-se em **Perfil > Conta**, por aparelho.
- O aviso só funciona com o app aberto (aba ou janela instalada). No iPhone, na prática, só com o app em primeiro plano.

Fora de escopo: Web Push (aviso com o app fechado), offline, aviso para bloco sem horário (dia sem janela), antecedência configurável, lembretes de hábito fora do plano.

## Capabilities

### New Capabilities

- `ui-pwa-instalavel`: instalação do app web e garantia de que a instalação não prende versão antiga.
- `ui-aviso-bloco`: aviso opcional de início de bloco no navegador (opt-in, permissão, quando dispara, limites).

### Modified Capabilities

(nenhuma. `entrega-frontend-http` já manda `no-cache` para o que não é asset com hash.)

## Impact

- **Código**: só `frontend/frontend-web` (`public/`, `index.html`, um módulo de aviso, `AppShell`, `PerfilContaPage`).
- **Backend / contrato / proxy**: sem mudança; o aviso usa o `GET /execucoes` existente.
- **Dependências**: nenhuma nova.
- **Ordem**: `PerfilContaPage.tsx` também muda em `feat/resumo-diario-email`; quem entrar depois resolve o conflito.
