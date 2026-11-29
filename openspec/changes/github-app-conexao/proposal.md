# Proposal

## Why

A integração com o GitHub (issue #58) precisa saber **qual instalação do GitHub App pertence a qual usuário** antes de listar repositórios (#105), criar issues (#106) ou receber webhooks (#107). Esta fatia (issue #104) registra o App, deixa o usuário conectar e desconectar a conta e trata o vínculo no export e na exclusão de conta (LGPD).

## What Changes

- **Configuração por ambiente**, sem nada versionado: `APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG`, `APP_GITHUB_PRIVATE_KEY` (PEM em PKCS#8) e `APP_GITHUB_WEBHOOK_SECRET` (só declarado aqui; usado na #107). Sem configuração, a integração fica **indisponível**: a API sobe normalmente e os endpoints dizem que o GitHub não está configurado.
- **Cliente do GitHub** (`RestClient`) que assina o **JWT do App** (RS256, ~9 min). Ele é usado para consultar (`GET /app/installations/{id}`) e para desinstalar (`DELETE /app/installations/{id}`).
- **Banco (migration V31)**: tabela `github_instalacao` (`usuario_id`, `installation_id`, `conta`, `created_at`) com `UNIQUE(usuario_id)`, `UNIQUE(installation_id)` e `ON DELETE CASCADE` a partir de `usuario`.
- **Fluxo de conexão** com `state` assinado (HMAC, TTL de 10 min, `aud` por provedor):
  - `GET /integracoes/github/instalar` devolve a URL `https://github.com/apps/<slug>/installations/new?state=…`.
  - O GitHub volta para a rota do web `/perfil/integracoes/github/retorno?installation_id=…&setup_action=…&state=…`.
  - O web chama `POST /integracoes/github/instalacoes { installationId, state }`. O backend valida o `state` (mesmo usuário, dentro do prazo), confirma com o JWT do App que a instalação existe e grava o vínculo com o login da conta.
- **Status e desconexão**:
  - `GET /integracoes/github` devolve `{ disponivel, conectado, conta, conectadoEm }`.
  - `DELETE /integracoes/github` desinstala o App no GitHub e depois apaga o vínculo. Se o GitHub falhar, responde 502 e o vínculo fica como estava. Se o GitHub disser que a instalação já não existe (404), apaga o vínculo mesmo assim.
- **LGPD**:
  - O export (`GET /me/export`) inclui a conexão (sem nenhum segredo).
  - A exclusão de conta apaga o vínculo por cascata e, depois do commit, tenta desinstalar o App (best-effort, sem bloquear a exclusão).
- **Proxy**: prefixo `/integracoes` só para a API, em `vite.config.ts`, `nginx.conf` e `API_PROXY.md`.
- **Web**:
  - Botão "Integrações" no `/perfil` que leva à nova página `/perfil/integracoes`.
  - A página tem um card por provedor (por enquanto só o GitHub) com conectar e desconectar.
  - Rota de retorno `/perfil/integracoes/github/retorno`.
- **Android**: sem tela. A instalação acontece no navegador.
- **Contrato**: regenerar `contract/openapi.json` e os `schema.d.ts` do web e do MCP.

Fora de escopo:
- **Token de instalação** e cache dele. Fica para a #105, a primeira chamada que precisa dele (listar repos). Isso desvia do texto da #104, que pedia o token aqui.
- Webhook `installation.deleted` (fica com a #107, junto do HMAC e da idempotência).
- Provar a posse da instalação via OAuth do usuário. A decisão desta fatia é usar só o `state`; o risco está registrado no design e é revisto antes da #105.
- Mais de uma instalação por usuário (organizações e conta pessoal ao mesmo tempo).
- Google Calendar e Notion. A página já nasce com um card por provedor para recebê-los.

## Capabilities

### New Capabilities
- `integracao-github`: conexão entre o usuário e uma instalação do GitHub App na API. Cobre a configuração, o `state` assinado, a confirmação da instalação, a unicidade, o status, a desconexão (com desinstalação), o export LGPD e a exclusão de conta.
- `ui-integracoes`: página de integrações no web (`/perfil/integracoes`), o acesso a ela pelo perfil, o card do GitHub (conectar e desconectar) e a rota de retorno da instalação.

### Modified Capabilities
<!-- Nenhuma. O export e a exclusão de conta (`conta-titular`) ainda não estão em openspec/specs (a change lgpd-export-exclusao-conta não foi arquivada). Por isso os requisitos de LGPD desta fatia entram em `integracao-github`. -->

## Impact

- **Backend**:
  - Novo pacote `integracao/github` (properties, cliente, serviço de `state`, entidade, repositório, serviço e controller).
  - Migration `V31__github_instalacao.sql`.
  - `SecurityConfig` não muda (os endpoints novos exigem autenticação).
  - `ExportResponse` e `ExportService` ganham a conexão. `UsuarioService.excluirConta` passa a disparar a desinstalação depois do commit.
  - Novas exceções com ProblemDetail: 400, 409, 502 e 503.
- **Config e deploy**: `application.yml` (`app.github.*`), `.env.example`, `compose.yaml`, `deploy.yml` e `docs/deploy/https-producao.md` (variáveis e como converter a chave para PKCS#8).
- **Proxy**: `vite.config.ts`, `nginx.conf` (exige rebuild da imagem do frontend) e `API_PROXY.md`.
- **Contrato**: endpoints e DTOs novos, mais a conexão no export (mudança aditiva).
- **Web**: `PerfilPage` (botão), uma página nova, a página de retorno, o cliente `integracaoGithubApi` e rotas no `App.tsx`.
- **MCP e mobile**: só a regeneração dos tipos do MCP. O mobile não muda.
- **Dependências**: nenhuma nova. O `spring-boot-restclient` já estava no pom, mas só com escopo de teste; passa para o escopo de compilação, porque o cliente do GitHub usa o `RestClient.Builder` autoconfigurado.
- **Pré-requisito**: a #103 (V30), que está sem commit nesta branch, precisa entrar antes.
