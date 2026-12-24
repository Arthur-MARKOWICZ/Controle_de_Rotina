# Tasks

## 1. Instalação

- [x] 1.1 Gerar `public/icon-192.png`, `icon-512.png`, `icon-maskable-512.png` e `apple-touch-icon.png` a partir do `favicon.svg`; conferir as dimensões com `file public/*.png`
- [x] 1.2 Criar `public/manifest.webmanifest` e ligar manifest, apple-touch-icon e `theme-color` no `index.html`; `npm run build` leva tudo para `dist/`
- [x] 1.3 Criar `public/sw.js` (sem `fetch` nem cache) e registrá-lo no `main.tsx` quando houver `serviceWorker`; teste com ≥ 7 cenários carregando o `sw.js` (skipWaiting, claim, clique foca, clique abre, fecha a notificação, nenhum listener de `fetch`, nenhum uso de `caches`) e o registro (sem suporte, falha silenciosa)

## 2. Aviso de bloco

- [x] 2.1 Implementar a regra `blocosParaAvisar` com testes de `Clock` fixo: na hora, antes, 4 min e 5 min depois, meia-noite BRT, sem `horaInicio`, já iniciado, já avisado, lista vazia
- [x] 2.2 Implementar o hook de checagem (60 s + `visibilitychange`) e montá-lo no `AppShell`; testes: dispara uma vez, desligado não consulta, sem permissão, 401/500/HTML do proxy sem toast, duas abas (mesmo `localStorage`), unmount para o timer e fecha notificações
- [x] 2.3 Adicionar o controle em `PerfilContaPage`; testes: liga, permissão negada, bloqueada, sem suporte, persiste após recarregar, desliga, falha do `requestPermission`

## 3. Verificação

- [x] 3.1 `npm run test:coverage` e `npm run build` passam; subir o limite de cobertura se o piso medido subir
- [x] 3.2 Na imagem Docker: Chrome oferece instalar, `sw.js` e manifest saem com `Cache-Control: no-cache`, manifest com MIME aceito e console sem violação de CSP
- [x] 3.3 Na imagem Docker: com um bloco a 2 min, o aviso chega; após rebuild com mudança visível, um reload mostra a versão nova
- [x] 3.4 Documentar no `frontend/frontend-web/README.md` a instalação, o limite do aviso e a regra de não cachear no `sw.js`; conferir que o texto bate com o testado
