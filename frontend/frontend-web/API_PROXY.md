# Proxy da API (Vite + Nginx)

O front chama a API em paths relativos (`/tarefas`, `/planos`, …).  
No **dev** (Vite) e no **Docker** (Nginx) esses paths precisam ser **encaminhados ao backend**.  
Se faltarem, o servidor devolve o `index.html` da SPA e o browser quebra com:

`Unexpected token '<', "<!doctype "... is not valid JSON`

## Checklist obrigatório ao criar endpoint novo

Sempre que o backend ganhar um **prefixo de rota novo** (ex.: `/execucoes`, `/xp`):

1. Adicionar o prefixo em `vite.config.ts` → `server.proxy`
2. Adicionar o mesmo `location` em `nginx.conf`
3. Manter a lista abaixo sincronizada
4. **Rebuild** (não basta restart):
   - Dev Vite: parar e subir de novo `npm run dev`
   - Docker: `docker compose -f docker-compose.yml up -d --build frontend`  
     (`restart` / `up -d` **sem** `--build` mantém a imagem antiga e o problema continua)

> Neste projeto a porta **5173** costuma ser o **container Docker** (nginx), não o Vite.  
> Reiniciar o PC ou o container sem `--build` **não** aplica `nginx.conf` novo.

## Health / readiness (Actuator — não proxyar)

Probe operacional do backend: **`GET /actuator/health`** (e `/actuator/health/liveness`, `/actuator/health/readiness`).

- Consome **direto no backend** (`http://localhost:8080/actuator/health` ou rede interna do Compose/K8s).
- **Não** entra no proxy Vite/Nginx: orquestração e healthcheck não passam pelo front.
- Só `health` é exposto; demais endpoints Actuator (`/actuator/env`, etc.) exigem autenticação.
- Resposta inclui componente `db` (UP/DOWN) via `show-components=always` em `application.properties`; `show-details` fica `never` (sem URL JDBC / paths).
- Indicadores extras (disk, ssl, …) desligados; ficam `db` + estados de liveness/readiness.
- No Compose, o serviço `backend` tem `healthcheck` nesse path (imagem runtime com `curl`).

```bash
# Direto no backend — esperado: 200 e "status":"UP" com Postgres ok
curl -s "http://localhost:8080/actuator/health"
# Compose: status do serviço
docker compose -f docker-compose.yml ps backend
```

## Rate limiting (cadastro, login, recuperação de senha e confirmação de e-mail)

Proteção contra abuso em **`POST /usuarios`**, **`POST /auth/login`**, **`POST /auth/senha/esqueci`**, **`POST /auth/senha/redefinir`** e **`POST /auth/email/confirmar`** (5 req/min por IP, burst 10, mesma zona `auth_abuse`).  
`POST /auth/refresh` **não** é limitado.

| Camada | Onde | Como |
|--------|------|------|
| Nginx (edge) | `nginx.conf` | `limit_req_zone` `auth_abuse` + `limit_req` em `/usuarios`, `= /auth/login`, `= /auth/senha/esqueci`, `= /auth/senha/redefinir` e `= /auth/email/confirmar`; status `429` |
| Spring (API) | `app.rate-limit` em `application.yml` | Filtro por IP; cobre acesso direto à porta `8080` |

Propriedades do backend:

```yaml
app:
  rate-limit:
    enabled: true
    requests-per-minute: 20      # limite real em application.yml (> 16 do Nginx: 11 de rajada + 5 de reposição)
    trusted-proxies:             # CIDRs cujo X-Real-IP é aceito; manter igual ao set_real_ip_from do nginx.conf
      - 172.16.0.0/12            # (vazio/ausente = esse padrão; loopback é sempre confiável; X-Forwarded-For é ignorado)
```

Em testes automatizados o filtro fica `enabled: false` (`src/test/resources/application.yml`) para não quebrar ITs que compartilham `localhost`.

Após alterar `nginx.conf`: `docker compose -f docker-compose.yml up -d --build frontend`.

## Login do MCP por código (`/auth/dispositivo/*`)

Sem prefixo novo: tudo vive sob `/auth`, que já está no Vite e no Nginx. A tela do app é `/mcp/autorizar` (rota da SPA; `/mcp` **não** é prefixo de API, de propósito, para o Nginx e o Vite não mandarem a navegação à API).  
Só o Nginx ganhou regras de limite: `= /auth/dispositivo/codigo` usa a zona `auth_abuse` (como o login) e `= /auth/dispositivo/token` usa a zona própria `auth_dispositivo_token` (30 r/m, burst 10), porque o polling de 5 s (12/min; 24/min com dois agentes no mesmo NAT) estouraria os 5 r/m do login. O backend tem três baldes por IP: login e `/codigo` (20/min), `/token` (30/min) e consulta/aprovar/negar (30/min).

## Prefixos atuais (manter iguais nos dois arquivos)

| Prefixo         | Controllers / uso                          |
|-----------------|--------------------------------------------|
| `/usuarios`     | cadastro                                   |
| `/auth`         | login, refresh, logout, `senha/esqueci`, `senha/redefinir`, `email/confirmar`, `dispositivo/*` (login do MCP por código), `sessoes` (listar e encerrar sessões web) |
| `/me`           | perfil                                     |
| `/tarefas`      | CRUD tarefas (SPA e API no mesmo path; ver nota abaixo) |
| `/capacidades`  | semanal, overrides, resolvida              |
| `/planos`       | planner (consulta, gerar, ajuste, aprovar) |
| `/execucoes`    | execução de blocos (listar, iniciar, concluir, abortar) |
| `/historico/dia`, `/historico/semana`, `/historico/semana/dias`, `/historico/calibracao`, `/historico/marcos`, `/historico/semanas-cumpridas` | resumo de progresso, série diária da semana, calibração de estimativas, marcos e semanas cumpridas (a tela SPA é `/historico` exato) |
| `/calendario`   | visão agregada do plano/prazos (SPA e API no mesmo path; ver nota abaixo) |
| `/calendario/feed` | feed iCal (`/calendario/feed` autenticado e `/calendario/feed.ics?token=` público). Só API. `location` próprio no Nginx (sem access log, 30 r/m por IP); no Vite, coberto por `/calendario`. O Nginx da VPS (`infra/nginx/controle-rotina.https.conf.template`) tem o mesmo `location` sem logs; reaplicar com `install-https.sh` |
| `/projetos`     | CRUD de projetos (SPA e API no mesmo path; ver nota abaixo) |
| `/habitos`      | CRUD de hábitos (SPA e API no mesmo path; ver nota abaixo) |
| `/tags`         | CRUD de tags (SPA e API no mesmo path; ver nota abaixo) |
| `/decidir`      | fila Decidir (SPA e API no mesmo path; ver nota abaixo) |
| `/objetivos`    | CRUD e ciclo de vida de metas: só a API. A tela é `/metas`; a navegação HTML em `/objetivos` redireciona (ver notas abaixo) |
| `/integracoes`  | conexão com serviços externos (GitHub App, Google Calendar e Slack). Só API: as telas ficam em `/perfil/integracoes`. No Nginx, sem `proxy_intercept_errors`, para os 502/503 da API chegarem com o ProblemDetail |

**Nota `/metas`:** existe só na tela e não entra no proxy (nginx e Vite já devolvem o `index.html`). `/objetivos` continua no proxy, porque é o caminho da API. Por isso o `/me` do proxy vale só para o segmento inteiro (`/me`, `/me/…`): como prefixo simples ele engolia `/metas`.

**Nota `/calendario`, `/projetos`, `/habitos`, `/tags`, `/decidir`, `/tarefas` e `/objetivos`:** a tela React e a API compartilham o path.  
No Vite, o proxy usa `bypass` quando `Accept` contém `text/html` (navegação → SPA).  
No Nginx, `map $http_accept` + `error_page 418` encaminha só pedidos com `application/json` ao backend.  
O `apiFetch` já envia `Accept: application/json`.

`/habitos/panorama` (usado pela página `/habitos/historico`) usa o prefixo `/habitos` que já existe: nenhum `location` novo.

Arquivos:

- Dev: `vite.config.ts`
- Docker: `nginx.conf` (copiado no `Dockerfile` para `/etc/nginx/conf.d/default.conf`)

## Como validar rápido

```bash
# Deve responder do backend (ex.: 401 sem token), NÃO HTML
curl -sI "http://localhost:5173/capacidades/resolvida?dataDe=2026-10-20&dataAte=2026-10-20" | head -5
curl -s "http://localhost:5173/capacidades/resolvida?dataDe=2026-10-20&dataAte=2026-10-20"
curl -sI "http://localhost:5173/planos?data=2026-10-20" | head -5
```

- `Server: nginx` + status `401`/`404`/`200` do Spring → proxy ok  
- Corpo `{"detail":"Não autenticado."}` sem token → esperado (precisa JWT da app)  
- Corpo começando com `<!doctype` → prefixo faltando ou front sem rebuild

## Não abra esses URLs como “página” no browser

`/capacidades/...`, `/planos`, etc. são **API**, não telas.  
Abrir no browser sem header `Authorization` → **401** (antes podia parecer página em branco).  
Use a UI logada (`/tarefas`, `/capacidade`, `/plano`) ou o DevTools → Network com a sessão ativa.

| Path | O que é |
|------|---------|
| `/capacidade` | Tela React (SPA) |
| `/capacidades/...` | API (proxy → backend) |
| `/historico` | Tela React (SPA) |
| `/historico/dia`, `/historico/semana`, `/historico/semana/dias`, `/historico/calibracao`, `/historico/marcos`, `/historico/semanas-cumpridas` | API (proxy → backend) |
| `/calendario` (navegação HTML) | Tela React (SPA) |
| `/calendario?dataDe&dataAte` (Accept JSON) | API (proxy → backend) |
| `/projetos` (navegação HTML) | Tela React (SPA) |
| `/projetos`, `/projetos/{id}`, … (Accept JSON) | API (proxy → backend) |
| `/habitos` (navegação HTML) | Tela React (SPA) |
| `/habitos`, `/habitos/{id}`, … (Accept JSON) | API (proxy → backend) |
| `/decidir` (navegação HTML) | Tela React (SPA) |
| `/decidir`, `/decidir/{id}`, … (Accept JSON) | API (proxy → backend) |
| `/tarefas` (navegação HTML) | Tela React (SPA) |
| `/tarefas`, `/tarefas/{id}`, … (Accept JSON) | API (proxy → backend) |
| `/objetivos` (navegação HTML) | Tela React (SPA), que redireciona para `/metas` |
| `/objetivos`, `/objetivos/{id}`, `/objetivos/{id}/itens`, … (Accept JSON) | API (proxy → backend) |

## Erro “API devolveu a página do front (SPA)”

Causas comuns:

1. **Cache do browser** de uma resposta HTML antiga (quando o proxy ainda faltava) — use **Ctrl+Shift+R** ou aba anônima.
2. Prefixo ausente no nginx/vite — rebuild: `docker compose -f docker-compose.yml up -d --build frontend`.
3. Backend fora do ar (antes era HTML 502; agora deve ser JSON).
