# Controle de Rotina

Assistente de **planejamento automático de rotina** com **gamificação leve por XP**.

Você informa o que precisa fazer, quanto tempo estima e até quando precisa estar pronto. O sistema gera um plano executável; você aprova ou ajusta e executa os blocos.

> **Diferencial:** o motor de planejamento — não é um Todoist com XP, nem um RPG de produtividade.

## Stack

| Camada | Tecnologia |
|--------|------------|
| Backend | Java 25, Spring Boot 4, Spring Security, JPA/Hibernate, Flyway |
| Frontend | React 19, Vite, TypeScript |
| Banco | PostgreSQL 16 |
| Infra | Docker Compose |

## Como subir

Com Docker (recomendado):

```bash
docker compose up --build
```

| Serviço | URL |
|---------|-----|
| Frontend | http://localhost:5173 |
| Backend API | http://localhost:8080 |
| PostgreSQL | localhost:5432 (`controle` / `controle`, DB `controle_rotina`) |

## Estrutura do repositório

```text
backend/                 API Spring Boot
frontend/frontend-web/   App React (Vite)
mcp/                     Servidor MCP (stdio) cliente da API
ordem_execucao/          Ordem dos slices do MVP
plans/                   Planos de features (quando existirem)
```

O backend organiza o código por domínio (`usuario`, `tarefa`, `planner`, `execucao`, `xp`, etc.), com controller, service e repository dentro de cada pasta.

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

## Documentação

- Visão do produto: [`assistente_planejamento_rotina_gamificado.md`](assistente_planejamento_rotina_gamificado.md)
- Decisões de arquitetura: [`Decisoes_arqutetura.md`](Decisoes_arqutetura.md)
- Ordem dos slices: [`ordem_execucao/docs.md`](ordem_execucao/docs.md)
- Proxy front → API: [`frontend/frontend-web/API_PROXY.md`](frontend/frontend-web/API_PROXY.md)
- MCP (agentes): [`mcp/README.md`](mcp/README.md) · [ADR-0001](docs/decisions/0001-mcp-cliente-rest-stdio.md)

## Slack (integração opcional)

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

Cada usuário cria uma conexão interna em [app.notion.com/developers/connections](https://app.notion.com/developers/connections) ("New connection", só leitura de conteúdo), compartilha a base com ela ("•••" → "Connections") e cola o token em **Perfil → Integrações → Notion**. Para apontar o backend local para um Notion simulado, use `APP_NOTION_API_URL` (padrão `https://api.notion.com/v1`).

## Desenvolvimento local (sem Docker completo)

**Backend** (com Postgres acessível):

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

O perfil `local` carrega o segredo JWT de desenvolvimento (`application-local.yml`). Fora dele, a API exige `APP_SECURITY_JWT_SECRET` (≥ 32 bytes) e cookie de refresh com `Secure`.

**Frontend:**

```bash
cd frontend/frontend-web
npm install
npm run dev
```

Em dev, a API é acessada por paths relativos via proxy do Vite. Em Docker, o proxy fica no Nginx. Qualquer prefixo novo de controller (`@RequestMapping("/…")`) precisa ser registrado nos dois — veja `API_PROXY.md`.
