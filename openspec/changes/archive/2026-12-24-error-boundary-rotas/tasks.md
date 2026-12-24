# Tasks

## 1. Limite compartilhado

- [x] 1.1 Criar `feedback/LimiteDeErro.test.tsx` com o mínimo 1+3+3 do AGENTS.md (tela ok; erro mantém o menu; troca de rota limpa; destino também quebra; sem remontar telas saudáveis; registro sem query string; não recarrega sozinho) e verificar que falham
- [x] 1.2 Criar `feedback/LimiteDeErro.tsx` (mensagem, "Recarregar", limpeza por caminho, `componentDidCatch`) e verificar os testes de 1.1 passando
- [x] 1.3 Trocar `FalhaAoCarregar` por `LimiteDeErro` em `lazy/paginaSobDemanda.tsx`; verificar `paginaSobDemanda.test.tsx` passando sem alterar as asserções existentes e um caso novo de `/perfil/integracoes/github` → `google` sem o alerta

## 2. Raiz do app

- [x] 2.1 Envolver `<Rotas />` (dentro do router) e os providers em `App.tsx` com `LimiteDeErro`; verificar com testes que erro no `AppShell`, no login e num provider mostra o alerta, e não "Unexpected Application Error!"

## 3. Verificação

- [x] 3.1 Rodar `npm run test:coverage`, `npm run build` e `npm run lint` em `frontend/frontend-web` sem falhas, elevando os thresholds do `vite.config.ts` se o piso medido subir
- [x] 3.2 No navegador, provocar um erro de renderização (resposta de API adulterada no console) e confirmar menu utilizável e erro limpo ao trocar de rota
