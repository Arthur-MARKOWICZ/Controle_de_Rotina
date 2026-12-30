# Controle de Rotina

Assistente de **planejamento automático de rotina** com **gamificação leve por XP**.

Você informa o que precisa fazer, quanto tempo estima e até quando precisa estar pronto. O sistema gera um plano executável; você aprova ou ajusta e executa os blocos.

> **Diferencial:** o motor de planejamento — não é um Todoist com XP, nem um RPG de produtividade.

## Stack

| Camada | Tecnologia |
|--------|------------|
| Backend | Java 25, Spring Boot 4, Spring Security, JPA/Hibernate, Flyway |
| Web | React 19, Vite 8, TypeScript |
| Android | Kotlin Multiplatform, Compose Multiplatform (Android 8.0+) |
| MCP | Node.js, TypeScript, MCP SDK (stdio) |
| Banco | PostgreSQL 16 |
| Testes E2E | Playwright |
| Infra | Docker Compose, Nginx |

## Estrutura do repositório

```text
backend/                 API Spring Boot, organizada por domínio (usuario, tarefa, planner, ...)
frontend/frontend-web/   App web React (Vite)
mobile/                  App Android (Kotlin Multiplatform)
mcp/                     Servidor MCP (stdio), cliente da API
e2e/                     Testes ponta a ponta (Playwright)
contract/                openapi.json, fonte única dos formatos da API
infra/                   Deploy, Nginx, backup, benchmark e observabilidade
docs/                    Decisões (ADR) e guias de deploy
openspec/                Specs e mudanças (OpenSpec)
plans/, ordem_execucao/  Planos de features e ordem dos slices
```

## Pré-requisitos

| Para | Precisa de |
|------|------------|
| Subir a stack | Docker com Compose v2 |
| Backend fora do Docker e seus testes | JDK 25 e Maven (os testes também usam Docker, via Testcontainers) |
| Web, MCP e E2E | Node.js 24 (no MCP, pnpm 11: `corepack enable`) |
| Android | JDK 17+ para iniciar o Gradle e Android SDK com a plataforma 37; veja [`mobile/README.md`](mobile/README.md) |

## Como subir

```bash
docker compose -f docker-compose.yml up -d --build
```

> **Sempre passe `-f docker-compose.yml`.** Sem ele o Compose usa o `compose.yaml`, que é o de produção e não sobe num clone limpo.

As portas **5173**, **8080** e **5432** precisam estar livres. O `.env` é opcional.

| Serviço | URL |
|---------|-----|
| Web | http://localhost:5173 |
| API | http://localhost:8080 (health: http://localhost:8080/actuator/health) |
| PostgreSQL | localhost:5432 (`controle` / `controle`, DB `controle_rotina`) |

A API leva alguns segundos para responder `UP`; acompanhe com `docker compose -f docker-compose.yml logs -f backend`. Depois crie a conta em http://localhost:5173/cadastro. O cadastro envia um link de confirmação do e-mail (vale 24 h; sem `RESEND_API_KEY`, ele aparece no log do backend). Confirmar não é obrigatório para usar o app, só para ligar o resumo diário por e-mail. Para parar: `docker compose -f docker-compose.yml down` (com `-v`, apaga também o banco).

As senhas e o segredo JWT padrão são só para desenvolvimento, e a web e o banco escutam em todas as interfaces: use em rede confiável.

## Desenvolvimento local (sem Docker completo)

Suba só o banco:

```bash
docker compose -f docker-compose.yml up -d postgres
```

**Backend:**

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

O Spring não lê o `.env`: exporte no shell as variáveis que precisar. O perfil `local` carrega o segredo JWT de desenvolvimento (`application-local.yml`); fora dele, a API exige `APP_SECURITY_JWT_SECRET` (≥ 32 bytes) e o cookie de refresh usa `Secure`.

**Web:**

```bash
cd frontend/frontend-web
npm ci
npm run dev
```

Em dev, a API é acessada por paths relativos via proxy do Vite; no Docker, pelo Nginx. Prefixo novo de controller (`@RequestMapping("/…")`) precisa entrar nos dois: veja [`API_PROXY.md`](frontend/frontend-web/API_PROXY.md).

## Variáveis de ambiente

Na stack local, copie o modelo, edite e rode o `up` de novo:

```bash
cp .env.example .env
```

| Variável | Obrigatoriedade |
|----------|-----------------|
| `SPRING_PROFILES_ACTIVE` | Opcional; padrão `local` |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Opcionais; se mudar, ajuste também as `SPRING_DATASOURCE_*`. Só valem na criação do volume do banco |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Opcionais; o padrão aponta para o Postgres do Compose |
| `APP_SECURITY_JWT_SECRET` | Opcional no local; obrigatória (≥ 32 bytes) nos demais perfis |
| `BACKEND_BIND_ADDRESS` | Opcional; padrão `127.0.0.1` (só a porta 8080) |
| `APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG`, `APP_GITHUB_PRIVATE_KEY` | Opcionais; sem as três o GitHub fica indisponível |
| `APP_GITHUB_WEBHOOK_SECRET` | Opcional; necessária para receber o webhook |
| `APP_GOOGLE_CLIENT_ID`, `APP_GOOGLE_CLIENT_SECRET`, `APP_GOOGLE_REDIRECT_URI`, `APP_GOOGLE_TOKEN_ENCRYPTION_KEY` | Opcionais; as quatro ou nenhuma (pela metade, a API não sobe) |
| `APP_SLACK_CLIENT_ID`, `APP_SLACK_CLIENT_SECRET`, `APP_SLACK_REDIRECT_URI`, `APP_SLACK_TOKEN_ENCRYPTION_KEY` | Opcionais; as quatro ou nenhuma |
| `APP_NOTION_TOKEN_ENCRYPTION_KEY` | Opcional; liga a importação do Notion |
| `RESEND_API_KEY` | Opcional; sem ela os links de redefinição de senha e de confirmação de e-mail só aparecem no log do backend |
| `MAIL_FROM`, `APP_BASE_URL` | Obrigatórias com `RESEND_API_KEY` |

As do app Android (`mobile/.env`) estão em [`mobile/README.md`](mobile/README.md). O MCP não lê arquivo `.env`: passe as variáveis pelo ambiente ou pelo bloco `env` do host MCP; veja [`mcp/README.md`](mcp/README.md).

## GitHub App (opcional, local)

1. Em GitHub → Settings → Developer settings → GitHub Apps → **New GitHub App** (um App só para desenvolvimento):
   - **Homepage URL**: `http://localhost:5173`
   - **Setup URL**: `http://localhost:5173/perfil/integracoes/github/retorno`, com **Redirect on update** marcado.
   - **Webhook**: desmarque **Active**. O GitHub não alcança `localhost`, então os eventos de issue só funcionam com uma URL pública.
   - **Repository permissions**: **Metadata** (read-only) e **Issues** (read and write).
2. Anote o **App ID** e o **slug** (final de `https://github.com/apps/<slug>`).
3. Gere a chave privada e converta para PKCS#8 numa linha só:

   ```bash
   openssl pkcs8 -topk8 -nocrypt -in app.pem -out app-pkcs8.pem
   awk '{printf "%s\\n", $0}' app-pkcs8.pem   # valor de APP_GITHUB_PRIVATE_KEY
   ```

4. Preencha `APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG` e `APP_GITHUB_PRIVATE_KEY` no `.env`, suba de novo e conecte em **Perfil → Integrações → GitHub**.

Detalhes das permissões e do webhook: [`docs/deploy/https-producao.md`](docs/deploy/https-producao.md#github-app-integração-opcional).

## Google OAuth (opcional, local)

1. No Google Cloud Console, crie um projeto e habilite a **Google Calendar API**.
2. Na tela de consentimento OAuth, adicione o escopo `https://www.googleapis.com/auth/calendar.app.created` (e, para "descontar compromissos", `https://www.googleapis.com/auth/calendar.events.owned.readonly`). Em modo **Testing**, inclua sua conta como usuário de teste; o acesso expira em 7 dias.
3. Crie um **ID do cliente OAuth** do tipo **Aplicativo da Web** com a URI de redirecionamento `http://localhost:5173/perfil/integracoes/google/retorno`.
4. No `.env`, preencha as quatro:

   | Variável | Valor |
   |----------|-------|
   | `APP_GOOGLE_CLIENT_ID` | ID do cliente |
   | `APP_GOOGLE_CLIENT_SECRET` | Segredo do cliente |
   | `APP_GOOGLE_REDIRECT_URI` | a mesma URI do passo 3 |
   | `APP_GOOGLE_TOKEN_ENCRYPTION_KEY` | `openssl rand -base64 32` |

5. Suba de novo e conecte em **Perfil → Integrações → Google Calendar**.

Produção: [`docs/deploy/https-producao.md`](docs/deploy/https-producao.md#google-calendar-integração-opcional).

## Testes

Cada bloco parte da raiz do repositório.

**Backend** (Docker rodando):

```bash
cd backend
mvn test
```

**Web** (o `build` também checa os tipos dos testes):

```bash
cd frontend/frontend-web
npm ci
npm run test:coverage
npm run build
```

**MCP:**

```bash
cd mcp
pnpm install --frozen-lockfile
pnpm test
```

**Android** (testes na JVM, sem emulador; precisa de `ANDROID_HOME` ou `sdk.dir` em `mobile/local.properties`):

```bash
cd mobile
./gradlew :shared:jvmTest
```

**E2E**, com a stack local no ar (o `--with-deps` pede `sudo` no Linux):

```bash
cd e2e
npm ci
npx playwright install --with-deps chromium
E2E_BASE_URL=http://localhost:5173 npm test
```

## Fluxo principal

```text
Cadastrar tarefas
       ↓
Informar duração, prazo e prioridade
       ↓
Sistema analisa capacidade + prazos + prioridades
       ↓
Gera um plano → usuário aprova ou ajusta
       ↓
Executa blocos → conclui e ganha XP
       ↓
Histórico de progresso
```

## Slack (integração opcional)

Não funciona só com `localhost`: o redirect exige HTTPS.

Envia o resumo do plano do dia às 07:00 (America/Sao_Paulo). Sem as variáveis `APP_SLACK_*` a API sobe normalmente e o card do Slack aparece como indisponível. Para ligar:

1. Em [api.slack.com/apps](https://api.slack.com/apps), **Create New App** → **From scratch**. Use o nome `Rotina` (a tela ensina `/invite @Rotina`) e escolha o workspace.
2. Em **OAuth & Permissions**:
   - **Redirect URLs**: `https://<DOMINIO>/perfil/integracoes/slack/retorno` (o Slack só aceita HTTPS).
   - **Bot Token Scopes**: só `chat:write`. Não ative a rotação de tokens.
3. Em **App Home**, ative o bot e a **Messages Tab** (é onde a mensagem direta chega).
4. Em **Basic Information** → **App Credentials**, copie o Client ID e o Client Secret.
5. Defina as quatro variáveis (todas ou nenhuma; em produção, como secrets do GitHub, e rode o `sincronizar-env`):

   | Variável | Valor |
   |----------|-------|
   | `APP_SLACK_CLIENT_ID` | Client ID do app |
   | `APP_SLACK_CLIENT_SECRET` | Client Secret do app |
   | `APP_SLACK_REDIRECT_URI` | a mesma URL do passo 2 |
   | `APP_SLACK_TOKEN_ENCRYPTION_KEY` | `openssl rand -base64 32` (cifra o token do bot no banco) |

6. No app, em **Perfil → Integrações**, conecte o Slack. O destino inicial é a mensagem direta; para um canal, convide o bot antes (`/invite @Rotina`) e salve: uma mensagem de teste confirma o acesso.

Convidar o bot para um canal permite que qualquer usuário do Rotina do mesmo workspace do Slack envie o próprio resumo para lá (risco aceito).

Para usuários de outros workspaces, ative a distribuição pública em **Manage Distribution**. Desconectar pelo Rotina apaga a credencial, mas o app continua instalado no workspace (pode ser removido no Slack). Rollback: remover as variáveis desliga a integração.

## Notion (opcional)

Importa uma base do Notion como tarefas, por ação manual (sem sincronização). Sem `APP_NOTION_TOKEN_ENCRYPTION_KEY` (`openssl rand -base64 32`, cifra o token no banco) a API sobe normalmente e o card aparece como indisponível. Em produção, defina o secret no GitHub e rode o `sincronizar-env`.

Cada usuário cria uma conexão interna em [app.notion.com/developers/connections](https://app.notion.com/developers/connections) ("New connection", só leitura de conteúdo), compartilha a base com ela ("•••" → "Connections") e cola o token em **Perfil → Integrações → Notion**. Para apontar o backend rodando no host para um Notion simulado, use `APP_NOTION_API_URL` (padrão `https://api.notion.com/v1`).

## Documentação

- Visão do produto: [`assistente_planejamento_rotina_gamificado.md`](assistente_planejamento_rotina_gamificado.md)
- Decisões de arquitetura: [`Decisoes_arqutetura.md`](Decisoes_arqutetura.md)
- Ordem dos slices: [`ordem_execucao/docs.md`](ordem_execucao/docs.md)
- Proxy front → API: [`frontend/frontend-web/API_PROXY.md`](frontend/frontend-web/API_PROXY.md)
- MCP (agentes): [`mcp/README.md`](mcp/README.md) · [ADR-0001](docs/decisions/0001-mcp-cliente-rest-stdio.md)
- App Android: [`mobile/README.md`](mobile/README.md)
