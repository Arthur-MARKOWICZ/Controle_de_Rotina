# Design

## Context

- `public/` tem só `favicon.svg` e `theme-init.js`; o `nginx.conf` já manda `no-cache` em `location /`.
- CSP: `default-src 'self'` e `script-src 'self'` cobrem manifest e service worker; nada de script inline.
- `GET /execucoes?data=` devolve itens só quando o plano corrente está APROVADO, cada um com `bloco.horaInicio` (só em dia com janela), título e status.

## Goals / Non-Goals

**Goals:** instalável; nunca servir versão antiga; aviso sem tocar no backend.

**Non-Goals:** Web Push, offline, agendamento com o app fechado.

## Decisions

1. **Manifest e `sw.js` escritos à mão em `public/`**, sem `vite-plugin-pwa`: o plugin existe para precache, que é justamente o que não queremos.
2. **`sw.js` sem handler de `fetch` e sem Cache API**: só `skipWaiting`, `clients.claim` e `notificationclick`. Cache preso vira impossível, e o Chrome atual não exige `fetch` para instalar.
3. **Notificar via `registration.showNotification`**, não `new Notification`: o construtor lança erro no Chrome Android e não existe no iOS. `tag = bloco.id` e `data` evitam duplicar entre abas.
4. **Checagem a cada 60 s** (e no `visibilitychange`), chamando `listarExecucoes(dataHojeIso())`. Alternativa descartada: um `setTimeout` por bloco, que fica velho quando o plano muda e atrasa em aba em segundo plano. Custo: uma requisição por minuto, só com o aviso ligado.
5. **Regra pura separada** (`blocosParaAvisar(itens, agora, jaAvisados)`): status, `horaInicio`, janela `[início, início+5 min)` em `America/Sao_Paulo`. É o que os testes com relógio fixo cobrem.
6. **`localStorage`**: uma chave para a preferência e uma para os ids avisados do dia (zera quando a data muda).
7. **Hook montado no `AppShell`** (só autenticado); o unmount no logout para o timer e fecha as notificações (`registration.getNotifications()`).
8. **Ícones PNG** (192, 512, maskable 512, apple-touch 180) gerados uma vez a partir do `favicon.svg` e commitados. Sem passo de build.

## Risks / Trade-offs

- Aba em segundo plano é desacelerada ou suspensa pelo navegador → tolerância de 5 min; no iPhone o limite é declarado na própria tela.
- Título da tarefa aparece na tela bloqueada → opt-in explícito e texto da opção avisa.
- Aviso com o app fechado não existe → se fizer falta, Web Push é uma change nova; o `sw.js` já é a base.
- `.webmanifest` pode sair com MIME genérico no `nginx:alpine` → conferir na tarefa de verificação.

## Migration Plan

Deploy normal do frontend (rebuild da imagem). Rollback: publicar `sw.js` que chama `registration.unregister()`; como não há cache, a versão anterior também funciona sem ele.
