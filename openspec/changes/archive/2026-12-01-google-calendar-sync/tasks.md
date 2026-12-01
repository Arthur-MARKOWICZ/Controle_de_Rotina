# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3: um caminho feliz, três anomalias (verificando que o estado não mudou) e três erros (`status` + `$.title` no backend, tipo concreto da exceção em teste unitário, mensagem exibida no cliente).
- O Google é simulado com `MockRestServiceServer`, nunca chamado nos testes automáticos. O tempo vem de um `Clock` fixo, com casos perto da meia-noite BRT.
- Mocks do Vitest usam `vi.mocked(...)`.
- Nenhum token nem `client_secret` pode aparecer em log, mensagem de erro ou resposta; os testes de erro conferem isso.

## 1. Validar o comportamento do Google (spike)

- [ ] 1.1 No Google Cloud, criar o projeto, habilitar a Google Calendar API, criar o cliente OAuth "aplicativo da Web" com a URI `http://localhost:5173/perfil/integracoes/google/retorno` e anotar a tela de consentimento com o escopo `calendar.app.created`. **Verificação:** o fluxo de consentimento manual (navegador) devolve um `code` e a troca por tokens traz `refresh_token`.
- [ ] 1.2 Com o token do passo anterior, testar à mão (curl): criar calendário, criar evento de dia inteiro com `id` = UUID sem hífens, apagar o evento, recriar com o mesmo `id` (esperado 409) e `PUT` com `status: confirmed`. **Verificação:** registrar no `design.md` (D7) o que o Google fez. Se o `PUT` não ressuscitar o evento, trocar a decisão D7 pelo fallback de id com sufixo antes de seguir.
- [ ] 1.3 Registrar na tela de consentimento se o escopo `calendar.app.created` é classificado como sensível ou restrito, e atualizar o risco do `design.md`. **Verificação:** a nota no `design.md` diz o que o Google exige para publicar.

## 2. Configuração, cifra e banco

- [x] 2.1 Criar `GoogleCalendarProperties` (`app.google.*`, design D2) com `disponivel()` e registrar no `@EnableConfigurationProperties`. No `application.yml`, mapear `APP_GOOGLE_CLIENT_ID`, `APP_GOOGLE_CLIENT_SECRET`, `APP_GOOGLE_REDIRECT_URI` e `APP_GOOGLE_TOKEN_ENCRYPTION_KEY` com padrão vazio, mais os três URLs do Google. Falhar na partida com configuração pela metade ou chave inválida.

  Testes unitários:
  - **Feliz:** quatro valores preenchidos resultam em `disponivel()`.
  - **Anomalias:** tudo vazio resulta em indisponível sem erro; só espaços conta como vazio; URLs padrão presentes.
  - **Erros:** só o `client-id` preenchido, chave com tamanho errado e chave que não é base64 lançam exceção de configuração com mensagem que não revela segredo.
- [x] 2.2 Criar `TokenCifrador` (AES-256-GCM, IV aleatório, `iv || ciphertext` em base64).

  Testes unitários:
  - **Feliz:** `decifrar(cifrar(x)) == x`.
  - **Anomalias:** o mesmo texto cifrado duas vezes dá resultados diferentes; texto vazio e texto longo (4 KB) voltam intactos; o cifrado não contém o texto claro.
  - **Erros:** valor adulterado (um byte trocado), valor curto demais e chave diferente lançam a exceção de cifra com mensagem sem conteúdo do token.
- [x] 2.3 Criar a migration `V35__google_calendar.sql` com `google_calendar_conexao` e `google_calendar_evento` (design D5), `UNIQUE(usuario_id)`, PK por `tarefa_id` e `ON DELETE CASCADE`. Criar as entidades e os repositórios, incluindo o `UPDATE` condicional da trava (D8). **Verificação:** IT que sobe o banco, aplica a migration, confirma a unicidade por usuário e por tarefa e que apagar o usuário apaga conexão e vínculos.

## 3. Clientes do Google

- [x] 3.1 Criar `GoogleOAuthClient`: montar a URL de consentimento (escopo, `access_type=offline`, `prompt=consent`, `state`), trocar `code` por tokens, renovar o `access_token` e revogar o token. Traduzir erros (D10).

  Teste com `MockRestServiceServer`:
  - **Feliz:** a troca devolve `refresh_token` e `access_token`; a URL contém `scope`, `access_type=offline` e `state`.
  - **Anomalias:** resposta sem `refresh_token` na troca; `revoke` com 400 (já revogado) é tolerado; resposta JSON malformada.
  - **Erros:** `invalid_grant` lança `GoogleAcessoRevogadoException`, 500 e timeout lançam `GoogleIndisponivelException`, `invalid_grant` na troca do `code` lança `CodigoAutorizacaoInvalidoException`; nenhuma mensagem contém token ou `client_secret`.
- [x] 3.2 Criar `GoogleCalendarClient`: criar e apagar calendário; criar, atualizar e apagar evento de dia inteiro (com `id` determinístico e propriedade privada com o `tarefaId`); listar os eventos do calendário. Tratar 409, 404 e 410 como no design (D7, D10).

  Teste com `MockRestServiceServer`:
  - **Feliz:** criar evento de dia inteiro monta `start.date`, `end.date` (dia seguinte) e só o título, sem descrição.
  - **Anomalias:** 409 na criação resulta em "já existia"; 404/410 ao apagar conta como apagado; lista vazia e lista paginada (`nextPageToken`).
  - **Erros:** 404 no calendário lança `GoogleCalendarNaoEncontradoException`, 429/503/timeout lançam `GoogleIndisponivelException`, 401 lança `GoogleAcessoRevogadoException`.

## 4. Conexão, status e desconexão

- [x] 4.1 Criar `IntegracaoGoogleService` e `IntegracaoGoogleController` (`/integracoes/google`): `GET /instalar`, `POST /conexoes`, `GET` (status) e `DELETE`. `state` com provedor `google`, calendário criado na confirmação, refresh token cifrado, 409 se já conectado, reconexão que reativa uma conexão `REVOGADA` (D11). Novas exceções com ProblemDetail (400, 404, 409, 502, 503).

  Testes (unitário + IT com `MockRestServiceServer`):
  - **Feliz:** conectar cria o calendário e grava a conexão `ATIVA`; o status mostra `conectado: true`.
  - **Anomalias:** `state` de outro provedor e `state` de outro usuário não gravam nada; segunda conexão não cria segundo calendário; reconectar uma `REVOGADA` reativa; status de usuário sem conexão; conexão de outro usuário não aparece.
  - **Erros:** 503 sem configuração (`$.title` "Integração com Google Calendar indisponível"), 400 "State inválido", 400 "Código de autorização inválido", 409 "Google Calendar já conectado", 502 "Google indisponível", 404 "Conexão com Google Calendar não encontrada", 401 sem sessão.
- [x] 4.2 Implementar a desconexão: apagar o calendário, revogar o token, remover a conexão; 502 sem alterar nada se o Google falhar; 404/410 do calendário conclui o local; conexão `REVOGADA` remove só o local. **Verificação:** ITs para os quatro caminhos (204, 502 com conexão intacta, 404 do Google, `REVOGADA`) e a checagem de que nenhuma resposta traz token.
- [x] 4.3 Criar `DesconexaoNaExclusaoDeConta` (escuta `ContaExcluindoEvent`, age depois do commit, best-effort). **Verificação:** IT de exclusão de conta com conexão (calendário apagado e token revogado após o commit), com falha do Google (exclusão conclui e o log não contém token) e sem conexão (nenhuma chamada ao Google).
- [x] 4.4 Incluir a conexão (situação e data, sem segredo) em `ExportResponse` e `ExportService`. **Verificação:** IT do export com e sem conexão, conferindo que o JSON não tem token nem `calendarId`.

## 5. Sincronização

- [x] 5.1 Criar a consulta das tarefas elegíveis (`deletedAt` nulo, prazo não nulo, status `PENDENTE`/`EM_PROGRESSO`/`ATRASADA`) e a função pura que calcula a diferença (criar, atualizar, apagar) entre o desejado e os vínculos, com `data_dia` em BRT.

  Testes unitários (`Clock` fixo):
  - **Feliz:** tarefa nova resulta em "criar"; vínculo igual resulta em nada.
  - **Anomalias:** prazo 23:30 BRT fica no dia certo; virada de ano; tarefa sem prazo e tarefa excluída não entram; `ATRASADA` entra e mantém a data; título igual com data diferente resulta em "atualizar".
  - **Erros:** vínculo cuja tarefa foi finalizada, cancelada ou perdeu o prazo resulta em "apagar"; tarefa de outro usuário nunca entra no resultado.
- [x] 5.2 Criar `GoogleCalendarSyncService.sincronizar(usuarioId)`: trava por lease (D8), obter `access_token`, aplicar a diferença chamando o Google fora de transação e gravando cada vínculo logo depois, reconciliar o que mudou direto no Google (D9), recriar o calendário em 404, marcar `REVOGADA` em acesso revogado, parar a rodada em 429/5xx (D10).

  Testes (unitário + IT com `MockRestServiceServer`):
  - **Feliz:** tarefa elegível vira evento e vínculo; mudar o prazo atualiza o mesmo evento; concluir apaga evento e vínculo.
  - **Anomalias:** segunda rodada sem mudança não faz chamada de escrita; rodada concorrente do mesmo usuário termina sem agir (lease); evento apagado no Google é recriado; evento movido no Google volta ao dia certo; evento alheio no calendário não é tocado; crash entre o Google e o banco não duplica (409 tratado).
  - **Erros:** `invalid_grant` marca `REVOGADA` e a rodada seguinte não chama o Google; 429 mantém `ATIVA` e deixa as demais tarefas para depois; 404 do calendário recria calendário e eventos; falha em uma tarefa não impede as seguintes quando o erro é só dela.
- [x] 5.3 Publicar `TarefaAlteradaEvent` em `TarefaService` (criar, atualizar, excluir, restaurar) e criar o listener `AFTER_COMMIT` que agenda `sincronizar` no executor assíncrono de uma thread, capturando e logando qualquer exceção (D9). Disparar a carga inicial pelo mesmo caminho ao confirmar a conexão (D12).

  Testes:
  - **Feliz:** criar tarefa com prazo, com conexão ativa, resulta em evento depois do commit.
  - **Anomalias:** sem conexão, nenhuma chamada ao Google; rollback da transação não dispara nada; criar tarefa com o Google fora do ar ainda devolve 201 e a tarefa existe.
  - **Erros:** Google 503 no gatilho é logado e não afeta a resposta; conexão `REVOGADA` não chama o Google; a carga inicial não bloqueia a resposta de `POST /integracoes/google/conexoes`.
- [x] 5.4 Criar `GoogleCalendarSyncJob` (`@Scheduled(fixedDelay = 5 min)`, uma conexão `ATIVA` por vez, pausa curta entre elas, ignora `REVOGADA`). **Verificação:** teste unitário com duas conexões (uma falha e a outra sincroniza), uma `REVOGADA` ignorada e job sem configuração que não faz nada.

## 6. Config, deploy e contrato

- [x] 6.1 Documentar e propagar as variáveis: `.env.example`, `compose.yaml`, `deploy.yml` e `docs/deploy/https-producao.md` (criação do cliente OAuth, URI de redirecionamento de produção, `openssl rand -base64 32` para a chave de cifra, publicação do app no Google). **Verificação:** `docker compose config` mostra as variáveis e a doc cita o passo a passo.
- [x] 6.2 Confirmar que `/integracoes` já está no proxy (`vite.config.ts`, `nginx.conf`, `API_PROXY.md`) e registrar na doc que nenhum prefixo novo foi preciso. **Verificação:** `grep` nos três arquivos.
- [x] 6.3 Regenerar o contrato: `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, depois `npm run gerar:contrato` no web e `pnpm gerar:contrato` no `mcp`. Anotar com `@Nullable` os campos de resposta que podem ser nulos (`situacao`, `conectadoEm`, conexão do export). **Verificação:** `ContratoOpenApiIT` verde e `git diff` só com `openapi.json` e `schema.d.ts`.

## 7. Web

- [x] 7.1 Criar o cliente `integracaoGoogleApi` (status, URL de consentimento, confirmar, desconectar). **Verificação:** `integracaoGoogleApi.test.ts` com a matriz padrão (2xx, 400, 401→refresh, 404, 409, 500/timeout, HTML do proxy/JSON inválido).
- [x] 7.2 Criar o card "Google Calendar" na página de integrações (status, conectar/reconectar, desconectar com confirmação, indisponível, aviso de privacidade), independente do card do GitHub.

  Testes de componente:
  - **Feliz:** conectado mostra "Desconectar"; sem conexão mostra "Conectar" e o aviso do título.
  - **Anomalias:** `REVOGADA` mostra "Reconectar"; clique duplo em "Conectar" faz uma só chamada; cancelar a confirmação não chama a API; falha do Google não esconde o card do GitHub.
  - **Erros:** status 500/HTML mostra erro com "tentar de novo"; 503 ao conectar mostra a mensagem; 502 ao desconectar mostra "Google indisponível" e mantém o estado conectado.
- [x] 7.3 Criar `GoogleRetornoPage` e a rota `/perfil/integracoes/google/retorno` em `App.tsx`, com proteção contra dupla execução.

  Testes de componente:
  - **Feliz:** `code` e `state` chamam a API uma vez e redirecionam com aviso.
  - **Anomalias:** `error=access_denied` não chama a API; sem `code` não chama a API; montagem dupla faz uma só chamada.
  - **Erros:** 400 "State inválido", 409 e 502 mostram a mensagem certa e o link para voltar.
- [x] 7.4 Rodar `npm run build` e `npm run test:coverage` no web. **Verificação:** sem erro de tipo (`vi.mocked`) e o limite de cobertura atendido; subir o limite da stack se o piso medido aumentar.

## 8. Verificação final

- [x] 8.1 Rodar `cd backend && mvn test` e conferir o gate do JaCoCo; subir `jacoco.minimo.*` se o piso medido aumentou. **Verificação:** build verde.
- [ ] 8.2 Teste manual de ponta a ponta no ambiente local com o cliente OAuth de teste: conectar, criar tarefa com prazo (evento aparece), mudar o prazo, concluir (evento some), apagar o evento no Google (volta na próxima rodada), revogar o acesso em `myaccount.google.com` (card pede reconexão), desconectar (calendário some). **Verificação:** cada passo conferido na agenda do Google, com notas no PR.
- [ ] 8.3 Confirmar o item operacional: o app foi publicado, ou o modo de teste e a expiração de 7 dias do refresh token estão documentados em `docs/deploy/https-producao.md`. **Verificação:** a doc cita a decisão.
