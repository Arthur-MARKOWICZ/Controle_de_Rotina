# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3: um caminho feliz, três anomalias (verificando que o estado não mudou) e três erros (`status` + `$.title` no backend, tipo concreto da exceção em teste unitário, mensagem exibida no cliente).
- O GitHub é simulado com `MockRestServiceServer`, nunca chamado de verdade. O tempo vem de um `Clock` fixo.
- Mocks do Vitest usam `vi.mocked(...)`.
- Pré-requisito: a #103 (V30) já com commit na branch.

## 1. Configuração e cliente do GitHub

- [x] 1.1 Criar `GithubAppProperties` (`app.github.app-id`, `slug`, `private-key`, `webhook-secret`, `api-url`) com `disponivel()`, e registrar no `@EnableConfigurationProperties`. No `application.yml`, mapear `APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG`, `APP_GITHUB_PRIVATE_KEY` e `APP_GITHUB_WEBHOOK_SECRET` com padrão vazio, e `api-url` com padrão `https://api.github.com`.
- [x] 1.2 Criar o leitor da chave privada (design D3): PEM PKCS#8, aceitando `\n` literal. Chave preenchida e inválida, ou em PKCS#1, falha na partida com uma mensagem que manda rodar `openssl pkcs8 -topk8 -nocrypt`. A chave de teste é gerada no próprio teste (`KeyPairGenerator`), nunca versionada.

  Testes unitários:
  - **Feliz:** lê uma chave PKCS#8 válida.
  - **Anomalias:** `\n` literal; espaços e linha em branco nas pontas; configuração vazia resulta em indisponível, sem erro.
  - **Erros:** PKCS#1 (`BEGIN RSA PRIVATE KEY`), base64 corrompido e chave EC lançam exceção de configuração com a mensagem esperada.
- [x] 1.3 Criar `GithubAppClient` (design D4 e D5): JWT RS256 com `iss`, `iat − 60s` e `exp + 9min` vindos do `Clock`; `buscarInstalacao(id)` e `desinstalar(id)`; cabeçalhos e timeouts; tradução de erros para `GithubIndisponivelException`.

  Teste `GithubAppClientTest` (`MockRestServiceServer`):
  - **Feliz:** `buscarInstalacao` devolve id e login, e o `Authorization: Bearer` traz um JWT verificável com a chave pública e os claims certos.
  - **Anomalias:** 404 resulta em `Optional.empty()`; `desinstalar` com 404 devolve `false`; resposta sem `account.login` é tratada como malformada.
  - **Erros:** 500, 401 e timeout lançam `GithubIndisponivelException`.

## 2. State assinado

- [x] 2.1 Criar `integracao/IntegracaoStateService` (design D6): `emitir(provedor, usuarioId)` e `validar(provedor, usuarioId, state)` com HS256, `aud = integracao-<provedor>` e TTL de 10 min pelo `Clock`. Criar `StateIntegracaoInvalidoException` (400, "State inválido").

  Teste unitário:
  - **Feliz:** emitir e validar com o mesmo usuário e provedor passa.
  - **Anomalias:** aos 9min59s ainda vale; usado duas vezes dentro do prazo, passa nas duas; dois `state` do mesmo usuário são diferentes (`jti`).
  - **Erros:** expirado (10min01s), outro usuário, outro provedor e assinatura adulterada lançam `StateIntegracaoInvalidoException`.
- [x] 2.2 Confirmar que o `JwtService` rejeita um token com `aud = integracao-github` como access token. Se não houver, adicionar o teste em `JwtServiceTest`. O inverso (um access token recusado como `state`) já é coberto no 2.1.

## 3. Banco e conexão

- [x] 3.1 Criar `V31__github_instalacao.sql` (design D8), a entidade `GithubInstalacao` e o `GithubInstalacaoRepository` (`findByUsuarioId`, `findByInstallationId`).

  Teste de migration (Testcontainers, SQL direto):
  - **Feliz:** insere um vínculo.
  - **Anomalias:** dois usuários com instalações diferentes convivem; apagar o usuário apaga o vínculo (cascade); usuário sem vínculo não é afetado.
  - **Erros:** `installation_id` repetido viola `uk_github_instalacao_installation`; segundo vínculo do mesmo usuário viola `uk_github_instalacao_usuario`; `conta` nula viola `NOT NULL`.
- [x] 3.2 Criar as exceções do design D12 em `shared/exception` e mapear `DataIntegrityViolationException` das duas constraints para os 409 correspondentes (design D7, passo 6).
- [x] 3.3 Criar `IntegracaoGithubService` com `status`, `urlInstalacao`, `confirmar` e `desconectar` (design D7 e D9), com a chamada HTTP fora da transação de escrita.
- [x] 3.4 Criar `IntegracaoGithubController` (`/integracoes/github`) com os DTOs do design D12. Respostas anuláveis com `@Nullable`.

  Teste `IntegracaoGithubIT` (MockMvc + Testcontainers + `MockRestServiceServer`):
  - **Feliz:** fluxo instalar → confirmar → status → desconectar.
  - **Anomalias** (conferindo o banco em cada uma): reconfirmar a mesma instalação é idempotente; o status não mostra o vínculo de outro usuário; desconectar com 404 do GitHub apaga o vínculo; confirmações concorrentes da mesma instalação resultam em um 200 e um 409 (duas threads).
  - **Erros:**
    - `state` expirado: 400 "State inválido", e o GitHub não é chamado;
    - instalação de outro usuário: 409 "Instalação já conectada";
    - usuário já conectado a outra instalação: 409 "Conta GitHub já conectada";
    - GitHub 404 na confirmação: 400 "Instalação do GitHub não encontrada" com `$.installationId`;
    - GitHub 500 na confirmação ou na desconexão: 502 "GitHub indisponível", com o vínculo intacto;
    - desconectar sem conexão: 404 "Conta GitHub não conectada";
    - sem configuração: 503 em `instalar` e em `confirmar`, e `disponivel: false` no status;
    - sem token: 401;
    - `installationId` ausente ou ≤ 0: 400.

## 4. LGPD

- [x] 4.1 Adicionar `@Nullable GithubInstalacaoExport githubInstalacao` ao `ExportResponse` e preencher no `ExportService` (design D11).

  Estender o `ExportIT`:
  - com conexão: os campos aparecem;
  - sem conexão: `null`;
  - a conexão de outro usuário não aparece;
  - o JSON não contém `state` nem chave.
- [x] 4.2 Em `UsuarioService.excluirConta`, ler o `installationId` antes de apagar e publicar o evento. Criar o listener `AFTER_COMMIT` que chama `desinstalar` e engole qualquer erro, com log `WARN` sem o login (design D10).

  Teste IT:
  - **Feliz:** excluir a conta faz o GitHub receber o `DELETE`.
  - **Anomalias:** GitHub com 500 não impede a exclusão (conta e vínculo somem); conta sem conexão não chama o GitHub; integração desconfigurada não chama o GitHub.
  - **Erros:** senha errada não apaga nem chama o GitHub.

## 5. Contrato, proxy, config e documentação

- [x] 5.1 Regenerar o contrato: `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, depois `npm run gerar:contrato` (web) e `pnpm gerar:contrato` (MCP).
- [x] 5.2 Adicionar o prefixo `/integracoes` em `frontend/frontend-web/vite.config.ts` (`API_PROXY_PREFIXES`), em `nginx.conf` (`location ^~ /integracoes`, bloco padrão de API) e em `API_PROXY.md`.
- [x] 5.3 Adicionar as variáveis `APP_GITHUB_*` em `.env.example`, `compose.yaml` e `.github/workflows/deploy.yml` (opcionais, sem quebrar o deploy quando vazias). Em `docs/deploy/https-producao.md`, documentar a criação do App, o Setup URL, as permissões, a conversão para PKCS#8 e o App de dev (design D15).

## 6. Web

- [x] 6.1 Criar `src/integracao/integracaoGithubApi.ts` com `buscarStatus`, `pedirUrlInstalacao`, `confirmarInstalacao` e `desconectar`.

  Teste `integracaoGithubApi.test.ts` com a matriz padrão: 2xx, 400, 401 → refresh, 404, 409, 500/timeout, HTML do proxy ou JSON inválido.
- [x] 6.2 Criar `IntegracoesPage` e `GithubIntegracaoCard` (estados carregando, indisponível, desconectado, conectado e erro; conectar com trava contra clique duplo; desconectar com confirmação). Adicionar o botão "Integrações" na `PerfilPage` e a rota `/perfil/integracoes` no `App.tsx`.

  Testes:
  - **Feliz:** conectado mostra a conta e "Desconectar".
  - **Anomalias:** clique duplo em conectar gera uma única chamada; desconectar cancelado não chama a API; indisponível não mostra botões.
  - **Erros:** falha no status mostra erro com "tentar de novo"; 503 ao conectar mostra a mensagem; 502 ao desconectar mantém a conta e mostra "GitHub indisponível".
- [x] 6.3 Criar `GithubRetornoPage` em `/perfil/integracoes/github/retorno` (design D13: uma única chamada no StrictMode e `navigate` com `replace` em sucesso).

  Testes:
  - **Feliz:** sucesso navega para `/perfil/integracoes`.
  - **Anomalias:** sem `installation_id` ou sem `state` não chama a API; renderizar duas vezes faz uma única chamada; `installation_id` não numérico não chama a API.
  - **Erros:** 400 "State inválido" mostra "link expirado" e oferece tentar de novo; 409 mostra "já ligada a outro usuário"; 502 mostra "GitHub indisponível".

## 7. Verificação

- [x] 7.1 Rodar `cd backend && mvn test`, `cd frontend/frontend-web && npm run test:coverage && npm run build`, e `cd mcp && pnpm test:coverage`. Se a cobertura subir, elevar os limites (catraca).
- [ ] 7.2 Verificação manual com um GitHub App de dev: conectar, conferir o status, desconectar (o App some de "Installed GitHub Apps"), exportar dados e excluir a conta com conexão.

## Workflow follow-up

- Antes da #105: rever o risco de posse da instalação (design, Risks) e decidir se entra o OAuth na instalação.
- Registrar na #107 que instalação desconhecida (inclusive o `installation.deleted` que nós mesmos provocamos) é no-op.
