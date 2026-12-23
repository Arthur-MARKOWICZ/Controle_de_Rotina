# Proposal

## Why

O front vai inteiro num único JavaScript (901,51 kB; 245,97 kB gzip, medido em `origin/main` 10efbcb): quem abre o login baixa calendário, capacidade e hábitos junto. Issue #211 (P1, desempenho).

## What Changes

- Páginas e drawers de rota passam a ser carregados sob demanda; `LoginPage` e o shell continuam no carregamento inicial.
- Durante o carregamento de uma página aparece o `Skeleton` existente, com o menu do app no lugar.
- Falha ao baixar uma página (rede ou deploy que trocou os arquivos) mostra aviso com ação de recarregar, em vez de tela branca ou erro cru do roteador.
- O foco no título ao trocar de rota continua funcionando quando a página chega depois.
- O PR informa o tamanho do JavaScript inicial antes e depois.

## Capabilities

### New Capabilities
- `ui-carregamento-paginas`: o que o usuário vê enquanto uma tela é baixada, quando o download falha, e o que entra no carregamento inicial.

### Modified Capabilities

## Impact

- `frontend/frontend-web`: `src/App.tsx`, `src/layout/AppShell.tsx` (foco), um módulo novo para o carregamento sob demanda, `src/legal/legal.test.tsx` (passa a ser assíncrono).
- Sem mudança de API, contrato, proxy, nginx/CSP ou dependências.
