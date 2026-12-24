# Deploy com HTTPS em VPS compartilhada

Publica o **Controle de Rotina** em um subdomínio próprio, sem alterar o
`controle-gastos` já em produção.

Isolamento na VPS:

| Recurso | controle-gastos | controle-rotina |
| --- | --- | --- |
| Pasta | `/srv/controle-gastos` | `/srv/controle-rotina` |
| Compose project | `controle-gastos` | `controle-rotina` |
| Postgres host | `127.0.0.1:5432` | `127.0.0.1:5433` |
| Backend host | `127.0.0.1:8080` | `127.0.0.1:8081` |
| Frontend host | `127.0.0.1:3000` | `127.0.0.1:9080` |
| Nginx site | `controle-gastos.conf` | `controle-rotina.conf` |

Substitua `<DOMINIO>` (ex.: `rotina.arthurmlopes.systems`) e `<EMAIL>`.

## 1. DNS e firewall

Crie um registro DNS `A` de `<DOMINIO>` apontando para `103.199.187.185`.
Confirme:

```bash
dig +short A <DOMINIO>
```

Firewall Hostinger (já usado pelo gastos): TCP `22`, `80`, `443`.
Não abra `5433`, `8081` nem `9080` para a internet.

## 2. GitHub Environment `production`

Em **Settings → Environments → production**:

| Nome | Tipo | Valor |
| --- | --- | --- |
| `PUBLIC_APP_URL` | Variable | `https://<DOMINIO>` |
| `DEPLOY_HOST` | Secret | `103.199.187.185` |
| `DEPLOY_PORT` | Secret | `22` |
| `DEPLOY_USER` | Secret | `deploy` |
| `DEPLOY_SSH_PRIVATE_KEY` | Secret | chave privada exclusiva da Action |
| `DEPLOY_KNOWN_HOSTS` | Secret | saída de `ssh-keyscan -p 22 103.199.187.185` |
| `POSTGRES_DB` | Secret | `controle_rotina` |
| `POSTGRES_USER` | Secret | `controle` |
| `POSTGRES_PASSWORD` | Secret | senha aleatória |
| `APP_SECURITY_JWT_SECRET` | Secret | ≥ 32 bytes aleatórios |
| `APP_GITHUB_APP_ID` | Secret | opcional; id do GitHub App (ver "GitHub App" abaixo) |
| `APP_GITHUB_APP_SLUG` | Secret | opcional; slug do App (`github.com/apps/<slug>`) |
| `APP_GITHUB_PRIVATE_KEY` | Secret | opcional; chave PKCS#8 numa linha, com `\n` literal |
| `APP_GITHUB_WEBHOOK_SECRET` | Secret | opcional; secret do webhook do GitHub App (`X-Hub-Signature-256`); obrigatório para processar eventos (#107) |
| `APP_GOOGLE_CLIENT_ID` | Secret | opcional; id do cliente OAuth do Google (ver "Google Calendar" abaixo) |
| `APP_GOOGLE_CLIENT_SECRET` | Secret | opcional; segredo do cliente OAuth |
| `APP_GOOGLE_REDIRECT_URI` | Secret | opcional; `https://<DOMINIO>/perfil/integracoes/google/retorno` |
| `APP_GOOGLE_TOKEN_ENCRYPTION_KEY` | Secret | opcional; chave AES de 32 bytes em base64 (`openssl rand -base64 32`) que cifra os tokens no banco |
| `APP_SLACK_CLIENT_ID`, `APP_SLACK_CLIENT_SECRET`, `APP_SLACK_REDIRECT_URI`, `APP_SLACK_TOKEN_ENCRYPTION_KEY` | Secret | opcionais, os quatro juntos; ver "Slack" no [`README.md`](../../README.md) |
| `APP_NOTION_TOKEN_ENCRYPTION_KEY` | Secret | opcional; `openssl rand -base64 32`; ver "Notion" no [`README.md`](../../README.md) |
| `RESEND_API_KEY` | Secret | opcional; chave do Resend para o e-mail de recuperação de senha. Vazio: o backend só loga o link. Exige domínio verificado no Resend (SPF/DKIM) |
| `MAIL_FROM` | Secret | obrigatório com `RESEND_API_KEY`; remetente no domínio verificado (ex.: `Rotina <no-reply@<DOMINIO>>`) |

Gere segredos:

```bash
openssl rand -base64 48   # POSTGRES_PASSWORD
openssl rand -base64 48   # APP_SECURITY_JWT_SECRET
```

Pode reutilizar `DEPLOY_HOST`, `DEPLOY_PORT`, `DEPLOY_USER`,
`DEPLOY_SSH_PRIVATE_KEY` e `DEPLOY_KNOWN_HOSTS` do repositório
`controle_gastos`, se o mesmo usuário `deploy` já tem acesso à VPS.
Ainda assim é preciso cadastrá-los neste repositório.

Na VPS, o usuário `deploy` precisa de sudo NOPASSWD para criar
`/srv/controle-rotina` (mesmo padrão do gastos).

## 3. Deploy dos containers

Push em `main` ou **Actions → Validar e implantar aplicação**: o CI constrói e publica as imagens no GHCR e o puxador da VPS (timer de 60 s) implanta; ver [publicacao-ghcr.md](publicacao-ghcr.md). O `deploy.yml` não usa SSH nem os secrets abaixo; os `DEPLOY_*` e os da aplicação só são lidos pelos workflows manuais `sincronizar-env` e `instalar-backup`.

```bash
docker compose --project-name controle-rotina -f /srv/controle-rotina/compose.yaml ps
curl --fail http://127.0.0.1:8081/actuator/health/readiness
curl --fail http://127.0.0.1:9080/
```

As imagens são versionadas pelo SHA do commit. Para voltar à versão anterior, veja [rollback.md](rollback.md).

## 4. Nginx + Let's Encrypt (uma vez)

Copie `infra/nginx/` para a VPS e execute:

```bash
sudo ./install-https.sh <DOMINIO> <EMAIL>
```

O script só cria/atualiza `controle-rotina.conf`. O site do gastos permanece intacto.

## 5. Verificação

```bash
curl -fsS -o /dev/null -w "%{http_code}\n" https://<DOMINIO>/
curl -fsS -o /dev/null -w "%{http_code}\n" https://gastos.arthurmlopes.systems/
```

Os dois devem responder `200`.

## Google Calendar (integração opcional)

Sem as variáveis `APP_GOOGLE_*` a API sobe normalmente e a página `/perfil/integracoes` mostra o Google Calendar como indisponível. Para ligar:

1. No Google Cloud Console, crie um projeto e habilite a **Google Calendar API** (APIs e serviços → Biblioteca).
2. Configure a tela de consentimento OAuth e adicione o escopo `https://www.googleapis.com/auth/calendar.app.created` (só acessa calendários criados pelo próprio app). Para o opt-in "descontar compromissos", adicione também `https://www.googleapis.com/auth/calendar.events.owned.readonly` (lê os horários da agenda principal); o Google pode exigir verificação do app para esse escopo, então confira no console antes do deploy.
   Na tela de consentimento, informe a página inicial `https://<DOMINIO>`, a política de privacidade `https://<DOMINIO>/privacidade` e os termos `https://<DOMINIO>/termos` (páginas públicas do próprio app) e autorize o domínio.
3. Em Credenciais, crie um **ID do cliente OAuth** do tipo **Aplicativo da Web** com a URI de redirecionamento autorizada `https://<DOMINIO>/perfil/integracoes/google/retorno`.
4. Gere a chave de cifra dos tokens:

   ```bash
   openssl rand -base64 32   # valor de APP_GOOGLE_TOKEN_ENCRYPTION_KEY
   ```

5. Cadastre `APP_GOOGLE_CLIENT_ID`, `APP_GOOGLE_CLIENT_SECRET`, `APP_GOOGLE_REDIRECT_URI` e `APP_GOOGLE_TOKEN_ENCRYPTION_KEY` como secrets e rode o deploy. Nenhum prefixo novo de proxy é necessário: `/integracoes` já está no `vite.config.ts`, no `nginx.conf` e no `API_PROXY.md`.

Aviso: com o app em modo **Testing** na tela de consentimento, o refresh token expira em 7 dias e a pessoa precisa reconectar. Para uso real, **publique o app** (status "In production"). Rollback: remover as variáveis desativa a integração; para apagar o calendário no Google, desconecte pelo app antes.

## GitHub App (integração opcional)

Sem as variáveis `APP_GITHUB_*` a API sobe normalmente e a página `/perfil/integracoes` mostra o GitHub como indisponível. Para ligar:

1. Em GitHub → Settings → Developer settings → GitHub Apps → **New GitHub App**:
   - **Setup URL**: `https://<DOMINIO>/perfil/integracoes/github/retorno`, com **Redirect on update** marcado.
   - **Webhook**: Active; **Webhook URL** `https://<DOMINIO>/integracoes/github/webhook`; **Webhook secret** = o mesmo valor de `APP_GITHUB_WEBHOOK_SECRET`; content type `application/json`.
   - **Subscribe to events**: Issues, Installation, Installation repositories (actions usadas: `issues.opened`, `issues.closed` → conclui a tarefa vinculada à issue, `installation.deleted`, `installation_repositories.removed`). A mesma inscrição **Issues** no App já cobre `closed`; não há evento separado a assinar.
   - **Permissões → Repository permissions → Metadata: Read-only** (necessária para listar os repositórios da instalação e ligar um repo a um projeto, #105).
   - **Permissões → Repository permissions → Issues: Read and write** (necessária para criar a issue a partir da tarefa, #106).
   - **Where can this GitHub App be installed?**: "Any account", se outras pessoas forem conectar.
2. Anote o **App ID** e o **slug** (o final de `https://github.com/apps/<slug>`).
3. Gere uma chave privada (`.pem`). O GitHub entrega em PKCS#1, e a API só aceita PKCS#8. Converta e deixe numa linha só (o deploy recusa quebra de linha):

   ```bash
   openssl pkcs8 -topk8 -nocrypt -in app.pem -out app-pkcs8.pem
   awk '{printf "%s\\n", $0}' app-pkcs8.pem   # valor de APP_GITHUB_PRIVATE_KEY
   ```

   Uma chave em PKCS#1 (ou corrompida) impede a API de subir, com uma mensagem mandando converter.
4. Cadastre `APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG`, `APP_GITHUB_PRIVATE_KEY` e `APP_GITHUB_WEBHOOK_SECRET` como secrets e rode o deploy. O frontend precisa de rebuild (o `nginx.conf` ganhou `/integracoes`); o workflow já reconstrói as imagens.
   Sem `APP_GITHUB_WEBHOOK_SECRET` (ou com secret vazio) o endpoint do webhook rejeita todos os pedidos com 401.

Para desenvolvimento, crie um App separado com Setup URL `http://localhost:5173/perfil/integracoes/github/retorno` e coloque as variáveis no `.env`.

Desconectar no app (ou excluir a conta) desinstala o App da conta do GitHub. Desconectar também desliga o repositório de todos os projetos do usuário.

**Repositórios no seletor do projeto**: ao instalar o App, a pessoa escolhe **All repositories** ou **Only select repositories**. Só os repositórios liberados aparecem no hub do projeto (seção "Repositório do GitHub"). Para liberar outro repo depois, ajuste a instalação em GitHub → Settings → Applications → Installed GitHub Apps → Configure. Se o App ganhar uma permissão nova (como Metadata), quem já instalou precisa aceitar a atualização no GitHub.

**Criar issue a partir da tarefa (#106)**: no detalhe da tarefa (web e Android), o botão "Criar issue no GitHub" aparece quando o projeto da tarefa tem repositório ligado e a tarefa ainda não tem issue. Antes de criar, o app mostra uma prévia editável e avisa quando o repositório é público. Quem instalou o App antes da permissão **Issues** precisa aceitar a atualização em GitHub → Settings → Applications → Installed GitHub Apps → Configure. Até aceitar, a criação responde 502 "Permissão do GitHub ausente" e a tarefa não muda.
