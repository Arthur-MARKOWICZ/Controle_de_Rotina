# Tasks

## 1. Helper de carregamento sob demanda

- [x] 1.1 Criar o helper (lazy + Suspense + error boundary) com teste próprio de ≥ 7 cenários (regra 1+3+3): sucesso, Skeleton enquanto pendente, fallback nulo, import rejeitado mostra a mensagem e "Recarregar", clique recarrega, navegação limpa o erro, import chamado só uma vez; verificar com `npm test`

## 2. Aplicar nas rotas e manter o foco

- [x] 2.1 Trocar em `App.tsx` os imports de páginas (menos `LoginPage`) e dos drawers pelo helper; ajustar `legal.test.tsx` para `findBy`; verificar com `npm test`
- [x] 2.2 Fazer `ConteudoRota` focar o `h1` depois que a tela lazy montar, com testes em `AppShell.test.tsx` para tela atrasada, navegação antes de carregar e drawer que não move o foco; verificar com `npm test`
- [x] 2.3 Testar que abrir o drawer pela primeira vez não desmonta a lista nem perde o filtro; verificar com `npm test`

## 3. Verificação

- [x] 3.1 `npm run lint`, `npm run build` e `npm run test:coverage` passam; elevar o limite de cobertura se o piso medido subir
- [x] 3.2 Registrar para o PR o JavaScript inicial (entrada + modulepreload do `dist/index.html`) antes (901,51 kB; 245,97 kB gzip) e depois, e confirmar que telas como calendário saíram em arquivos separados. Medido: 479,87 kB (144,30 kB gzip -9), 8 modulepreload + entrada; CalendarioPage em chunk próprio (11,27 kB)
- [x] 3.3 No navegador, com o build de produção e rede lenta: Skeleton na troca de rota, drawer sobre a lista, foco no título e aviso ao bloquear um arquivo de tela; rodar o E2E (`e2e/`) sem violação de CSP
