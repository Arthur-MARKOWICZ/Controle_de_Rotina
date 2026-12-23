# integracao-google-calendar Specification

## Purpose
Espelha no Google Calendar do usuário as tarefas que têm prazo, num calendário dedicado "Controle de Rotina". A sincronização é de uma via (app → Google) e o app só mexe no calendário que ele mesmo criou.

## Requirements

### Requirement: Integração indisponível sem configuração
Sem a configuração do Google (client id, client secret, URI de redirecionamento e chave de cifra), a API MUST subir normalmente. O status MUST indicar `disponivel: false`, e iniciar ou confirmar uma conexão MUST responder 503 com o título "Integração com Google Calendar indisponível".

#### Scenario: Status sem configuração
- **GIVEN** a API sem configuração do Google
- **WHEN** o usuário autenticado chama `GET /integracoes/google`
- **THEN** a resposta é 200 com `disponivel: false` e `conectado: false`

#### Scenario: Iniciar conexão sem configuração
- **GIVEN** a API sem configuração do Google
- **WHEN** o usuário chama `GET /integracoes/google/instalar`
- **THEN** a resposta é 503 com `$.title` "Integração com Google Calendar indisponível"

#### Scenario: Confirmar conexão sem configuração
- **GIVEN** a API sem configuração do Google
- **WHEN** o usuário chama `POST /integracoes/google/conexoes`
- **THEN** a resposta é 503 e nada é gravado

### Requirement: URL de consentimento com state assinado
`GET /integracoes/google/instalar` MUST devolver a URL de consentimento do Google com um `state` assinado pelo servidor, o escopo `calendar.app.created` e o pedido de acesso offline. Com `ocupacao=true`, ou quando o desconto já está configurado, a URL MUST pedir também `calendar.events.owned.readonly`. O `state` identifica o usuário, vale por 10 minutos e MUST NOT ser aceito por outro provedor de integração.

#### Scenario: Gera a URL
- **GIVEN** a integração configurada
- **WHEN** o usuário autenticado chama `GET /integracoes/google/instalar`
- **THEN** a resposta é 200 com uma `url` do Google que contém o `state`, o escopo `calendar.app.created` e `access_type=offline`

#### Scenario: State de outro provedor
- **GIVEN** um `state` emitido para o GitHub
- **WHEN** ele é enviado em `POST /integracoes/google/conexoes`
- **THEN** a resposta é 400 com `$.title` "State inválido" e nada é gravado

#### Scenario: Sem sessão
- **WHEN** alguém sem sessão chama `GET /integracoes/google/instalar`
- **THEN** a resposta é 401

#### Scenario: Pedir a leitura da agenda
- **WHEN** o usuário chama `GET /integracoes/google/instalar?ocupacao=true`
- **THEN** a `url` contém os escopos `calendar.app.created` e `calendar.events.owned.readonly`

### Requirement: Confirmar a conexão cria o calendário dedicado
`POST /integracoes/google/conexoes` com `code` e `state` MUST validar o `state` (mesmo usuário, dentro do prazo), trocar o `code` por tokens no Google, criar o calendário "Controle de Rotina" na conta do usuário e gravar a conexão. O refresh token MUST ser guardado cifrado e MUST NOT aparecer em nenhuma resposta, log ou export. Com conexão ativa sem a permissão de agenda, um consentimento que a concede MUST atualizar o token em vez de dar 409. A resposta é o status da conexão.

#### Scenario: Conexão confirmada
- **GIVEN** um `state` válido do usuário e um `code` aceito pelo Google
- **WHEN** o usuário chama `POST /integracoes/google/conexoes`
- **THEN** a resposta é 201 com `conectado: true`, o calendário "Controle de Rotina" existe na conta Google e a conexão fica ativa

#### Scenario: State expirado
- **GIVEN** um `state` emitido há mais de 10 minutos
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 400 com `$.title` "State inválido" e o Google não é chamado

#### Scenario: Code recusado pelo Google
- **GIVEN** um `code` já usado ou inválido
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 400 com `$.title` "Código de autorização inválido" e nenhum calendário é criado

#### Scenario: Google sem refresh token
- **GIVEN** que o Google respondeu sem refresh token
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 400 com `$.title` "Código de autorização inválido" e nada é gravado

#### Scenario: Já conectado
- **GIVEN** um usuário que já tem conexão ativa
- **WHEN** ele confirma outra conexão que não acrescenta a permissão de agenda
- **THEN** a resposta é 409 com `$.title` "Google Calendar já conectado", e nenhum segundo calendário é criado

#### Scenario: Google indisponível
- **GIVEN** que o Google responde 500 ou estoura o tempo
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 502 com `$.title` "Google indisponível" e nada é gravado

#### Scenario: Ampliar a permissão
- **GIVEN** uma conexão ativa sem a permissão de agenda
- **WHEN** o usuário confirma um consentimento com os dois escopos
- **THEN** a resposta é 201, o calendário dedicado é mantido e `permissaoAgenda` é `true`

#### Scenario: Leitura desmarcada no consentimento
- **GIVEN** uma conexão ativa sem a permissão de agenda
- **WHEN** o usuário desmarca a leitura no Google e confirma
- **THEN** a resposta é 409 e a conexão fica como estava

### Requirement: Status da conexão
`GET /integracoes/google` MUST devolver `{ disponivel, conectado, situacao, conectadoEm, permissaoAgenda, janelaOcupacao }`; `janelaOcupacao` é `{ inicio, fim }` ou nulo. `situacao` MUST ser `ATIVA` ou `REVOGADA` quando há conexão, e nulo quando não há. O status MUST NOT trazer token, `calendarId` nem e-mail da conta Google.

#### Scenario: Sem conexão
- **GIVEN** um usuário sem conexão
- **WHEN** ele chama `GET /integracoes/google`
- **THEN** a resposta é 200 com `conectado: false` e `situacao` nulo

#### Scenario: Conexão revogada
- **GIVEN** uma conexão marcada como `REVOGADA`
- **WHEN** o usuário chama `GET /integracoes/google`
- **THEN** a resposta é 200 com `conectado: true` e `situacao: "REVOGADA"`

#### Scenario: Conexão de outro usuário
- **GIVEN** que só outro usuário tem conexão
- **WHEN** o usuário chama `GET /integracoes/google`
- **THEN** a resposta mostra `conectado: false`

### Requirement: Quais tarefas viram evento
Uma tarefa MUST ter um evento no calendário dedicado se, e somente se, estiver `PENDENTE`, `EM_PROGRESSO` ou `ATRASADA`, não estiver excluída e tiver prazo. O evento MUST ser de dia inteiro, na data do prazo em BRT, com o título da tarefa. Nenhum outro dado da tarefa (descrição, projeto, tags, prioridade) MUST ser enviado ao Google.

#### Scenario: Tarefa com prazo vira evento
- **GIVEN** uma conexão ativa e uma tarefa `PENDENTE` com prazo em 2026-12-10 às 01:30 BRT
- **WHEN** a sincronização roda
- **THEN** existe um evento de dia inteiro em 2026-12-10 com o título da tarefa

#### Scenario: Prazo perto da meia-noite
- **GIVEN** uma tarefa com prazo em 2026-12-11T02:30:00Z (2026-12-10 23:30 BRT)
- **WHEN** a sincronização roda
- **THEN** o evento fica em 2026-12-10, não em 2026-12-11

#### Scenario: Tarefa sem prazo
- **GIVEN** uma tarefa ativa sem prazo
- **WHEN** a sincronização roda
- **THEN** nenhum evento é criado para ela

#### Scenario: Tarefa atrasada continua no calendário
- **GIVEN** uma tarefa `ATRASADA` com prazo no passado e um evento já criado
- **WHEN** a sincronização roda
- **THEN** o evento continua na data original do prazo

#### Scenario: Conteúdo enviado ao Google
- **GIVEN** uma tarefa com descrição, projeto e tags
- **WHEN** o evento é criado
- **THEN** a requisição ao Google leva só o título e a data, sem descrição

### Requirement: Mudanças na tarefa atualizam o calendário
Criar, editar o título ou o prazo, restaurar, concluir, cancelar, excluir ou remover o prazo de uma tarefa MUST refletir no Google: criar ou atualizar o evento enquanto a tarefa for elegível, e apagá-lo quando deixar de ser. Cada tarefa MUST ter no máximo um evento, mesmo se a sincronização rodar duas vezes ou em paralelo.

#### Scenario: Mudou o prazo
- **GIVEN** uma tarefa com evento em 2026-12-10
- **WHEN** o prazo muda para 2026-12-15 e a sincronização roda
- **THEN** o mesmo evento passa para 2026-12-15, sem criar um segundo

#### Scenario: Tarefa concluída
- **GIVEN** uma tarefa com evento
- **WHEN** ela é finalizada e a sincronização roda
- **THEN** o evento é apagado do Google e o vínculo é removido

#### Scenario: Tarefa excluída e restaurada
- **GIVEN** uma tarefa excluída cujo evento foi apagado
- **WHEN** ela é restaurada e a sincronização roda
- **THEN** um evento volta a existir na data do prazo

#### Scenario: Sincronização repetida
- **GIVEN** uma tarefa já sincronizada e sem mudanças
- **WHEN** a sincronização roda de novo
- **THEN** nenhuma chamada de escrita é feita ao Google

#### Scenario: Duas sincronizações ao mesmo tempo
- **GIVEN** uma tarefa nova com conexão ativa
- **WHEN** duas sincronizações do mesmo usuário rodam em paralelo
- **THEN** existe um único evento e um único vínculo para a tarefa

#### Scenario: Tarefa de outro usuário
- **GIVEN** uma tarefa de outro usuário, também conectado
- **WHEN** a sincronização do primeiro usuário roda
- **THEN** o calendário do primeiro não ganha nenhum evento dela

### Requirement: Carga inicial ao conectar
Depois de confirmar a conexão, as tarefas elegíveis que já existem MUST entrar no calendário dedicado, sem bloquear a resposta da confirmação.

#### Scenario: Tarefas existentes entram
- **GIVEN** um usuário com três tarefas elegíveis e uma finalizada
- **WHEN** ele conecta e a sincronização inicial termina
- **THEN** o calendário tem três eventos

#### Scenario: Conexão sem tarefas
- **GIVEN** um usuário sem tarefas elegíveis
- **WHEN** ele conecta
- **THEN** o calendário é criado vazio e nenhuma chamada de evento é feita

### Requirement: Edição feita direto no Google é corrigida
O app é a fonte da verdade. A reconciliação MUST recriar um evento que o usuário apagou no Google e MUST restaurar o título e a data de um evento que ele alterou lá, enquanto a tarefa for elegível. Eventos que o usuário criou no calendário dedicado e que não pertencem a nenhuma tarefa MUST NOT ser tocados.

#### Scenario: Evento apagado no Google
- **GIVEN** uma tarefa elegível cujo evento foi apagado no Google
- **WHEN** a reconciliação roda
- **THEN** o evento é recriado na data do prazo

#### Scenario: Evento movido no Google
- **GIVEN** um evento movido de dia no Google
- **WHEN** a reconciliação roda
- **THEN** o evento volta à data do prazo da tarefa

#### Scenario: Evento alheio no calendário dedicado
- **GIVEN** um evento criado à mão no calendário "Controle de Rotina"
- **WHEN** a reconciliação roda
- **THEN** esse evento continua como estava

### Requirement: Falhas do Google não perdem a sincronização
Falha temporária do Google (rede, 5xx, 429) MUST NOT desfazer a gravação da tarefa e MUST ser repetida no próximo ciclo da reconciliação. Acesso revogado (`invalid_grant` ou 401 na renovação do token) MUST marcar a conexão como `REVOGADA` e interromper as chamadas ao Google para ela. Calendário apagado no Google (404) MUST ser recriado, com os eventos refeitos.

#### Scenario: Google fora do ar ao salvar a tarefa
- **GIVEN** uma conexão ativa e o Google respondendo 503
- **WHEN** o usuário cria uma tarefa com prazo
- **THEN** a tarefa é criada normalmente (201) e o evento aparece quando o Google voltar e a reconciliação rodar

#### Scenario: Limite de requisições
- **GIVEN** que o Google responde 429
- **WHEN** a sincronização roda
- **THEN** a conexão continua `ATIVA` e a tarefa fica para o próximo ciclo

#### Scenario: Acesso revogado pelo usuário no Google
- **GIVEN** que o Google responde `invalid_grant` ao renovar o token
- **WHEN** a sincronização roda
- **THEN** a conexão passa a `REVOGADA` e a reconciliação seguinte não chama o Google para esse usuário

#### Scenario: Calendário apagado no Google
- **GIVEN** que o calendário dedicado foi apagado no Google
- **WHEN** a sincronização recebe 404 do calendário
- **THEN** um novo calendário é criado, o vínculo antigo é descartado e os eventos elegíveis são refeitos

#### Scenario: Reconectar depois de revogar
- **GIVEN** uma conexão `REVOGADA`
- **WHEN** o usuário conclui um novo consentimento
- **THEN** a conexão volta a `ATIVA`, um calendário válido é garantido e a carga inicial roda de novo

### Requirement: Desconectar apaga o calendário
`DELETE /integracoes/google` MUST apagar o calendário dedicado no Google, revogar o token e remover a conexão e os vínculos. Se o Google falhar, MUST responder 502 e manter tudo como estava. Se o Google disser que o calendário já não existe, MUST concluir a remoção local.

#### Scenario: Desconectar
- **GIVEN** uma conexão ativa com eventos
- **WHEN** o usuário chama `DELETE /integracoes/google`
- **THEN** a resposta é 204, o calendário é apagado no Google e `GET /integracoes/google` mostra `conectado: false`

#### Scenario: Google falha ao desconectar
- **GIVEN** que o Google responde 500 ao apagar o calendário
- **WHEN** o usuário chama `DELETE /integracoes/google`
- **THEN** a resposta é 502 com `$.title` "Google indisponível" e a conexão continua ativa

#### Scenario: Calendário já apagado
- **GIVEN** que o Google responde 404 ao apagar o calendário
- **WHEN** o usuário chama `DELETE /integracoes/google`
- **THEN** a resposta é 204 e a conexão é removida

#### Scenario: Desconectar sem conexão
- **GIVEN** um usuário sem conexão
- **WHEN** ele chama `DELETE /integracoes/google`
- **THEN** a resposta é 404 com `$.title` "Conexão com Google Calendar não encontrada"

#### Scenario: Desconectar conexão revogada
- **GIVEN** uma conexão `REVOGADA`
- **WHEN** o usuário chama `DELETE /integracoes/google`
- **THEN** a resposta é 204 e a conexão é removida localmente, sem erro por causa do token inválido

### Requirement: Dados do usuário e exclusão de conta
O export LGPD (`GET /me/export`) MUST incluir a conexão (situação e data), sem token, `calendarId` ou qualquer segredo. A exclusão de conta MUST remover a conexão e os vínculos e, depois do commit, tentar apagar o calendário no Google e revogar o token. Falha nessa limpeza MUST ir para o log e MUST NOT bloquear a exclusão.

#### Scenario: Export com conexão
- **GIVEN** um usuário conectado
- **WHEN** ele chama `GET /me/export`
- **THEN** o JSON traz a conexão com a situação e a data, e nenhum token

#### Scenario: Export sem conexão
- **GIVEN** um usuário sem conexão
- **WHEN** ele chama `GET /me/export`
- **THEN** o JSON traz a conexão como nula

#### Scenario: Excluir conta conectada
- **GIVEN** um usuário conectado
- **WHEN** ele exclui a conta
- **THEN** a conexão e os vínculos somem do banco e o calendário é apagado no Google depois do commit

#### Scenario: Google falha ao excluir a conta
- **GIVEN** que o Google responde 500 na limpeza
- **WHEN** o usuário exclui a conta
- **THEN** a exclusão conclui normalmente e o erro vai para o log sem token

### Requirement: Segredos protegidos
O refresh token MUST ser guardado cifrado e MUST NOT aparecer em log, mensagem de erro, resposta ou export. Com a chave de cifra ausente ou inválida, a API MUST falhar ao subir se o restante da configuração do Google estiver preenchido.

#### Scenario: Token cifrado no banco
- **GIVEN** uma conexão gravada
- **WHEN** a linha é lida direto do banco
- **THEN** o valor do token não é o refresh token em texto claro, e decifrado com a chave volta ao original

#### Scenario: Chave inválida
- **GIVEN** a configuração do Google preenchida e a chave de cifra com tamanho errado
- **WHEN** a API sobe
- **THEN** a partida falha com uma mensagem de configuração que não revela segredos

#### Scenario: Erro do Google não vaza o token
- **GIVEN** uma falha na renovação do token
- **WHEN** o erro é registrado
- **THEN** o log não contém o refresh token nem o client secret
