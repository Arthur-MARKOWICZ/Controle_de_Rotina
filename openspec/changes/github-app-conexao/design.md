# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/integracao-github` e `specs/ui-integracoes`.

Estado atual:
- O `JwtService` (nimbus, HS256) assina os access tokens com `app.security.jwt.secret`, `iss = controle-rotina` e `aud = controle-rotina-api`. O `Clock` é um bean (`SecurityConfig`), então os testes conseguem fixar o horário.
- Erros de domínio são subclasses de `ErrorResponseException` em `shared/exception`, com `title` e propriedades no ProblemDetail. O `ApiExceptionHandler` mapeia `DataIntegrityViolationException`.
- A V29 deixou as FKs para `usuario` com `ON DELETE CASCADE`. `UsuarioService.excluirConta` confere a senha e chama `usuarioRepository.excluirPorId`, numa transação.
- O `ExportService` faz uma consulta por tabela via `EntityManager` e monta `ExportResponse` (formato próprio, `VERSAO_ATUAL = 1`).
- O `spring-boot-restclient` e o `nimbus-jose-jwt` já estão no pom. Não há WireMock. O `MockRestServiceServer` (spring-test) serve para os testes.
- No proxy, os prefixos só de API ficam em `API_PROXY_PREFIXES` (Vite) e num `location ^~` próprio (nginx). `/perfil` é uma rota da SPA atendida pelo fallback.
- Pré-requisito: a #103 (V30, vínculo tarefa↔issue) está sem commit na branch `github`. Esta change usa a V31.

## Goals / Non-Goals

**Goals:**
- Um único ponto de verdade para "qual instalação é deste usuário", que a #105, a #106 e a #107 só consultam.
- A API sobe sem nenhuma configuração do GitHub (dev, CI e testes que não tocam a integração).
- Toda chamada ao GitHub passa por um cliente só, com timeout e tradução uniforme de erro (502).

**Non-Goals:**
- Token de instalação (`POST /app/installations/{id}/access_tokens`) e o cache dele. Ficam para a #105.
- Verificar o HMAC de webhooks. A propriedade `webhook-secret` só é declarada aqui.
- Uma abstração genérica de "provedor de integração" no backend. Só o `state` é preparado para vários provedores; o resto espera o segundo provedor existir.

## Decisions

### D1. Pacote `integracao/github`, fluxo controller → service → entity
`GithubAppProperties` (`app.github.*`), `GithubAppClient`, `IntegracaoStateService` (em `integracao/`, genérico), `GithubInstalacao` (entidade), `GithubInstalacaoRepository`, `IntegracaoGithubService` e `IntegracaoGithubController` (`@RequestMapping("/integracoes/github")`). O pacote `integracao/` é a raiz que vai receber `google`/`notion` depois.

### D2. Configuração opcional, com "disponível" calculado
`app.github.app-id`, `app.github.slug`, `app.github.private-key`, `app.github.webhook-secret` e `app.github.api-url` (padrão `https://api.github.com`, sobrescrito nos testes). As três primeiras vêm de `APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG` e `APP_GITHUB_PRIVATE_KEY`, com padrão vazio.

- `disponivel()` só é verdadeiro com as três preenchidas.
- A chave é lida **uma vez, na partida**. Se estiver preenchida e for inválida (não é PEM PKCS#8 RSA), a API **falha ao subir**, como o `JwtSecretValidator` faz com o segredo do JWT. Uma configuração quebrada não deve virar 503 silencioso.
- Sem configuração, os endpoints que precisam do App lançam `IntegracaoGithubIndisponivelException` (503).

Alternativa descartada: exigir a configuração sempre. Isso quebraria dev, CI e todos os ITs atuais.

### D3. Chave privada em PKCS#8, sem BouncyCastle
O GitHub entrega a chave em PKCS#1 (`BEGIN RSA PRIVATE KEY`). A documentação de deploy manda converter com `openssl pkcs8 -topk8 -nocrypt -in app.pem -out app-pkcs8.pem`. O código lê `BEGIN PRIVATE KEY` com `KeyFactory.getInstance("RSA")` e `PKCS8EncodedKeySpec`.

Como variável de ambiente costuma vir numa linha só, o leitor aceita tanto quebras de linha reais quanto `\n` literais. Uma chave em PKCS#1 gera um erro de partida claro, que manda converter.

Alternativa descartada: `bcpkix`. É uma dependência só para não rodar um comando uma vez.

### D4. JWT do App gerado a cada chamada
RS256 com `iss = app-id`, `iat = agora − 60s` (folga de relógio, como o GitHub recomenda) e `exp = agora + 9min`, usando o `Clock` do bean. Gerar o JWT custa uma assinatura RSA, e só há chamadas em conectar e desconectar. Não precisa de cache.

### D5. `GithubAppClient`: duas operações e erro uniforme
- `buscarInstalacao(id)` → `GET /app/installations/{id}` devolve `Optional<InstalacaoGithub(id, contaLogin)>`. O 404 vira `Optional.empty()`.
- `desinstalar(id)` → `DELETE /app/installations/{id}` devolve `boolean` (`false` quando o GitHub responde 404).
- Cabeçalhos `Accept: application/vnd.github+json`, `X-GitHub-Api-Version: 2022-11-28` e `User-Agent` com o slug.
- Timeouts de 3s para conectar e 10s para ler.
- Exceção de rede, timeout, 5xx, 401 ou 403 (JWT recusado, App mal configurado) viram `GithubIndisponivelException` (502). O 401 e o 403 também vão para o log em `WARN`, porque indicam configuração errada e não falha passageira.

O `RestClient` é construído a partir de `RestClient.Builder` injetado, para os testes acoplarem o `MockRestServiceServer`.

### D6. `state` genérico por provedor, assinado com o segredo do JWT
`IntegracaoStateService.emitir(provedor, usuarioId)` e `validar(provedor, usuarioId, state)` geram e conferem um JWT HS256 com:
- o **mesmo** `app.security.jwt.secret`;
- `iss = controle-rotina`, `aud = integracao-<provedor>`, `sub = usuarioId`;
- `jti` aleatório e `exp = agora + 10min`.

`validar` confere assinatura, `aud`, `sub` e `exp` com o `Clock`. Qualquer falha lança `StateIntegracaoInvalidoException` (400).

O `aud` próprio impede que um `state` passe como access token, e vice-versa. **A implementação precisa confirmar que o `JwtService` rejeita `aud` diferente de `controle-rotina-api`** e ganhar um teste para isso se ainda não houver.

Não há controle de uso único: reaproveitar o `state` dentro do prazo, pelo mesmo usuário, só repete uma confirmação idempotente.

Alternativas descartadas:
- Segredo separado: mais uma variável de ambiente sem ganho real, já que o `aud` separa os usos.
- `state` guardado no banco: tabela e limpeza a mais, sem necessidade.

### D7. Confirmação: state → GitHub → banco, unicidade no banco
`confirmar(usuarioId, installationId, state)`:
1. Integração indisponível → 503.
2. `validar` o `state` → 400, sem chamar o GitHub.
3. Se o usuário já tem vínculo: mesma instalação → devolve o status (idempotente, cobre `setup_action=update`); outra instalação → `ContaGithubJaConectadaException` (409).
4. Se a instalação já pertence a outro usuário → `InstalacaoGithubJaConectadaException` (409).
5. `buscarInstalacao` → vazio vira `InstalacaoGithubNaoEncontradaException` (400, com `installationId`). Falha do GitHub vira 502.
6. `saveAndFlush`. Se duas confirmações correrem ao mesmo tempo, os passos 3 e 4 deixam as duas passar e o banco decide: `DataIntegrityViolationException` em `uk_github_instalacao_installation` ou `uk_github_instalacao_usuario` é traduzida para o 409 correspondente pelo nome da constraint.

A chamada HTTP (passo 5) fica **fora** da transação de escrita: o service não é `@Transactional` no método todo, só no `saveAndFlush`. Assim, a conexão do banco não fica presa enquanto o GitHub responde.

### D8. Tabela `github_instalacao` (V31)
```
id uuid PK,
usuario_id uuid NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
installation_id bigint NOT NULL,
conta varchar(100) NOT NULL,
created_at timestamptz NOT NULL,
CONSTRAINT uk_github_instalacao_usuario UNIQUE (usuario_id),
CONSTRAINT uk_github_instalacao_installation UNIQUE (installation_id)
```
`installation_id` é `bigint` porque os ids do GitHub são inteiros de 64 bits. Sem soft delete: desconectar apaga a linha. `conta` é o `account.login` (usuário ou organização) no momento da confirmação.

### D9. Desconectar: GitHub primeiro, banco depois
`desconectar(usuarioId)`: sem vínculo → `ContaGithubNaoConectadaException` (404, sem chamar o GitHub). Depois `desinstalar(installationId)`: sucesso ou 404 → apaga a linha e responde 204; falha → 502 e a linha fica.

Na ordem inversa (banco primeiro), uma falha do GitHub deixaria o App instalado e invisível para o usuário, sem como desfazer pela interface.

Se a integração ficar indisponível depois de conectar (configuração removida), `DELETE` responde 503 e o vínculo fica, porque não há como desinstalar.

### D10. Exclusão de conta: desinstalação best-effort depois do commit
`UsuarioService.excluirConta` publica `ContaExcluindoEvent(usuarioId)` depois de conferir a senha e **antes** do `excluirPorId` (a cascata apaga a linha). O `usuario` não conhece o GitHub. O listener síncrono `DesinstalacaoNaExclusaoDeConta`, em `integracao/github`, lê o `installationId` ainda dentro da transação e registra uma `TransactionSynchronization.afterCommit` que chama `desinstalar`. Qualquer exceção vai para o log `WARN`, sem o login da conta (é dado pessoal). Com a integração indisponível, o listener não faz nada.

A desinstalação roda de forma síncrona, ainda dentro da requisição. Os timeouts do D5 limitam a espera a cerca de 13s no pior caso, um custo aceitável para uma operação rara.

Alternativas descartadas:
- `UsuarioService` ler a instalação e publicar o `installationId`: acoplaria `usuario` a `integracao/github`.
- Desinstalar antes de apagar: se o banco falhar, o usuário mantém a conta e perde a instalação.
- `@Async`: exigiria ligar o `@EnableAsync` e configurar um executor só para isso.

### D11. Export
`ExportResponse` ganha `@Nullable GithubInstalacaoExport githubInstalacao` (`installationId`, `conta`, `conectadoEm`). Como é um campo novo e anulável (mudança aditiva), `VERSAO_ATUAL` continua 1.

### D12. Endpoints e DTOs
| Método | Path | Corpo | Resposta |
|---|---|---|---|
| GET | `/integracoes/github` | — | `StatusIntegracaoGithubResponse { disponivel, conectado, @Nullable conta, @Nullable conectadoEm }` |
| GET | `/integracoes/github/instalar` | — | `UrlInstalacaoGithubResponse { url }` |
| POST | `/integracoes/github/instalacoes` | `ConfirmarInstalacaoGithubRequest { @NotNull @Positive installationId, @NotBlank state }` | `StatusIntegracaoGithubResponse` |
| DELETE | `/integracoes/github` | — | 204 |

Todos exigem autenticação: o `SecurityConfig` não muda, porque o `anyRequest().authenticated()` já cobre.

`/instalar` é `GET` porque não altera estado, apenas emite um token de curta duração.

Exceções novas em `shared/exception`:

| Exceção | Status | Título |
|---|---|---|
| `IntegracaoGithubIndisponivelException` | 503 | "Integração com GitHub indisponível" |
| `StateIntegracaoInvalidoException` | 400 | "State inválido" |
| `InstalacaoGithubNaoEncontradaException` | 400 | "Instalação do GitHub não encontrada" (`installationId`) |
| `InstalacaoGithubJaConectadaException` | 409 | "Instalação já conectada" |
| `ContaGithubJaConectadaException` | 409 | "Conta GitHub já conectada" |
| `ContaGithubNaoConectadaException` | 404 | "Conta GitHub não conectada" |
| `GithubIndisponivelException` | 502 | "GitHub indisponível" |

### D13. Web: página `/perfil/integracoes`, card por provedor
- `src/integracao/`: `integracaoGithubApi.ts` (cliente nos moldes de `meApi`, usando `lerErroApi`), `IntegracoesPage.tsx`, `GithubIntegracaoCard.tsx` e `GithubRetornoPage.tsx`.
- Rotas no `App.tsx`, dentro do bloco autenticado: `/perfil/integracoes` e `/perfil/integracoes/github/retorno`.
- `PerfilPage` ganha um botão ou link "Integrações".
- **Conectar**: `window.location.assign(url)`. Um `ref` com flag barra o clique duplo, como o `exportandoRef` do perfil.
- **Retorno**: lê `installation_id` e `state` com `useSearchParams`. Um `ref` garante uma única chamada no StrictMode. Em sucesso, `navigate('/perfil/integracoes', { replace: true, state: { conectado: true } })`, com `replace` para que o "voltar" do navegador não repita a confirmação.
- **Desconectar**: diálogo de confirmação nos moldes do da exclusão de conta, com o texto "o App será desinstalado da sua conta do GitHub".
- O card do GitHub fica autocontido. O Google e o Notion entram depois como cards irmãos. Não é preciso criar agora um `IntegracaoCard` genérico; ele é extraído quando o segundo card existir.

### D14. Proxy
`/integracoes` entra em `API_PROXY_PREFIXES` (Vite), num `location ^~ /integracoes` (nginx, copiando o bloco padrão de API, sem `limit_req`) e na lista do `API_PROXY.md`. A página fica em `/perfil/...`, então não há prefixo compartilhado entre SPA e API.

### D15. Configurar o App no GitHub (documentação, não código)
Em `docs/deploy/https-producao.md`:
- **Setup URL**: `https://<host>/perfil/integracoes/github/retorno`, com "Redirect on update" marcado.
- **Webhook**: desligado até a #107.
- **Permissões mínimas** desta fatia: nenhuma de repositório. As permissões de Issues e Metadata entram na #105 e na #106.
- Como converter a chave para PKCS#8.

Para dev, um App separado apontando para `http://localhost:5173/perfil/integracoes/github/retorno`.

## Risks / Trade-offs

- **[Posse da instalação não é provada]** O `state` prova apenas quem iniciou o fluxo, não quem instalou. Um usuário pode confirmar o `installation_id` de outra pessoa que ainda não conectou. Nesta fatia o impacto é pequeno: o atacante só vê o login da conta e pode desinstalar o App dela. A partir da #105 ele poderia listar repositórios e criar issues. → Risco aceito por decisão do usuário. `UNIQUE(installation_id)` protege quem conecta primeiro. **Precisa ser revisto antes de a #105 expor repositórios.** O caminho aditivo é ligar "Request user authorization (OAuth) during installation" e conferir `GET /user/installations` com o token do usuário.
- **[Desinstalação na exclusão pode falhar]** → O App continua instalado na conta GitHub e os webhooks chegam para uma instalação sem vínculo. A #107 precisa tratar instalação desconhecida como no-op. Isso vale também para o `installation.deleted` que a nossa própria desinstalação dispara.
- **[Configuração removida com usuários conectados]** → Os vínculos ficam, `DELETE` responde 503 e o status mostra `disponivel: false` com `conectado: true`. É aceitável: religar a configuração volta tudo ao normal.
- **[Exclusão de conta mais lenta com GitHub lento]** → Limitada pelos timeouts (cerca de 13s no pior caso). Aceito pela raridade da operação.
- **[Conta GitHub renomeada]** → `conta` fica com o login antigo. Só é usada para exibição. Reconectar atualiza o valor.

## Migration Plan

1. Fazer o merge da #103 (V30) antes desta change (V31).
2. Deploy sem as variáveis do GitHub: a integração aparece como indisponível e nada mais muda.
3. Criar o GitHub App, converter a chave, cadastrar os secrets (`APP_GITHUB_APP_ID`, `APP_GITHUB_APP_SLUG`, `APP_GITHUB_PRIVATE_KEY`) e redeployar. **Rebuild da imagem do frontend**, porque o `nginx.conf` mudou.
4. Rollback: remover as variáveis desliga a integração. A V31 é aditiva e não precisa ser revertida.
