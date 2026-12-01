# Proposal

## Why

Hoje o prazo de uma tarefa só aparece dentro do app. Quem vive no Google Calendar não vê nada disso na agenda do dia a dia (issue #100). Esta change espelha as tarefas com prazo num calendário do Google, de forma automática e só de ida, sem mexer no motor de planejamento.

## What Changes

- **Conexão por usuário** com a conta Google (OAuth2, fluxo de código no servidor), com o mesmo desenho da conexão do GitHub:
  - `GET /integracoes/google/instalar` devolve a URL de consentimento, com `state` assinado (provedor `google`).
  - O Google volta para a rota do web `/perfil/integracoes/google/retorno`, que chama `POST /integracoes/google/conexoes { code, state }`.
  - O backend troca o `code`, cria o calendário dedicado **"Controle de Rotina"** na conta do usuário e grava a conexão.
  - `GET /integracoes/google` devolve o status; `DELETE /integracoes/google` desconecta.
- **Escopo mínimo no Google:** só `calendar.app.created`, que permite criar calendários próprios do app e mexer apenas neles. O app nunca lê nem altera a agenda principal.
- **Sincronização de uma via (app → Google):**
  - Tarefa **ativa** (`PENDENTE`, `EM_PROGRESSO`, `ATRASADA`), **não excluída** e **com prazo** vira um evento de **dia inteiro** no dia do prazo (em BRT).
  - Mudou título ou prazo: o evento é atualizado.
  - Ficou `FINALIZADA` ou `CANCELADA`, foi excluída ou perdeu o prazo: o evento é **apagado**.
  - Ao conectar, as tarefas que já existem entram no calendário (carga inicial).
- **Reconciliação:** um job compara, por usuário, o que deveria existir com o que existe e corrige a diferença. Ele cobre todos os caminhos que mudam uma tarefa (inclusive a conclusão por issue do GitHub) e as falhas temporárias do Google. Salvar a tarefa também dispara uma sincronização logo após o commit, para o evento aparecer rápido.
- **Falhas:** acesso revogado no Google marca a conexão como `REVOGADA` e pede reconexão; erro temporário (5xx, 429, rede) é repetido no próximo ciclo.
- **Desconectar e excluir a conta:** apagam o calendário dedicado inteiro no Google e revogam o token. O export LGPD inclui a conexão, sem nenhum segredo.
- **Segredos:** o refresh token fica **cifrado** no banco (AES-GCM, chave de ambiente). Sem configuração, a integração fica **indisponível** e a API sobe normalmente.
- **Banco (migration V35):** `google_calendar_conexao` e `google_calendar_evento`, ambas com `ON DELETE CASCADE` a partir de `usuario`/`tarefa`.
- **Web:** card "Google Calendar" na página `/perfil/integracoes` (conectar, desconectar, estado, aviso de que o **título** da tarefa vai para o Google) e a rota de retorno.
- **Contrato:** regenerar `contract/openapi.json` e os `schema.d.ts` do web e do MCP.
- **Proxy:** nenhum prefixo novo. Os endpoints ficam sob `/integracoes`, que já está no proxy (`vite.config.ts`, `nginx.conf`, `API_PROXY.md`).

Fora de escopo:
- Sentido inverso (eventos do Google reduzindo a capacidade do dia ou alterando tarefas).
- Blocos do plano, hábitos, sessões e metas no Google. Só tarefas com prazo.
- Evento com horário. O prazo vira sempre dia inteiro.
- Calendário principal do usuário, convites, lembretes, cores por prioridade.
- Mais de uma conta Google por usuário.
- Tela no Android (a conexão acontece no navegador, como no GitHub).
- Verificação do app no Google para produção (tarefa operacional; ver riscos no design).

## Capabilities

### New Capabilities
- `integracao-google-calendar`: conexão do usuário com o Google, calendário dedicado, regras de quais tarefas viram evento, criação, atualização e remoção, reconciliação, falhas, desconexão, export LGPD e exclusão de conta.
- `ui-google-calendar`: card de Google Calendar na página de integrações do web e a rota de retorno do consentimento.

### Modified Capabilities
<!-- Nenhuma. A conexão do GitHub (change github-app-conexao) ainda não está arquivada em openspec/specs; esta change só reutiliza o `state` e a página de integrações já existentes no código. -->

## Impact

- **Backend:**
  - Novo pacote `integracao/google` (properties, cliente OAuth e Calendar, cifra do token, entidades, repositórios, serviços de conexão e de sincronização, job, controller).
  - `TarefaService` publica um evento "tarefa mudou" depois do commit em criar, atualizar, excluir e restaurar.
  - `ExportService` e `ExportResponse` ganham a conexão.
  - Novas exceções com ProblemDetail (400, 409, 502, 503).
- **Banco:** migration `V35__google_calendar.sql`.
- **Config e deploy:** `application.yml` (`app.google.*`), `.env.example`, `compose.yaml`, `deploy.yml` e `docs/deploy/https-producao.md` (variáveis, URI de redirecionamento, como gerar a chave de cifra).
- **Contrato:** endpoints e DTOs novos e a conexão no export (mudança aditiva).
- **Web:** página de integrações (card novo), página de retorno, cliente `integracaoGoogleApi` e rota em `App.tsx`.
- **MCP e mobile:** só a regeneração dos tipos do MCP. O mobile não muda.
- **Dependências:** nenhuma nova. O cliente usa o `RestClient` já presente, contra a API REST do Google, sem o SDK.
- **Privacidade:** o título da tarefa passa a existir no Google. Nenhum outro campo (descrição, projeto, tags) é enviado.
