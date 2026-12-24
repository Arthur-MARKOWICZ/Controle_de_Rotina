# feed-ical Specification

## Purpose
Permite assinar, em qualquer app de calendário, o plano aprovado e os prazos do usuário por uma URL secreta, revogável e somente leitura.

## Requirements

### Requirement: Gerar e regenerar a URL do feed
`POST /calendario/feed` autenticado MUST criar um token aleatório e devolver a URL do feed. Só o hash do token MUST ser guardado, e a URL MUST aparecer apenas nessa resposta. Cada usuário tem no máximo um token válido; gerar de novo MUST invalidar o anterior e manter o horário configurado.

#### Scenario: Primeira geração
- **GIVEN** um usuário sem feed
- **WHEN** ele chama `POST /calendario/feed`
- **THEN** recebe a URL com o token, e essa URL responde 200

#### Scenario: Regenerar invalida a anterior
- **GIVEN** um feed já gerado
- **WHEN** o usuário chama `POST /calendario/feed` de novo
- **THEN** a URL antiga responde 404 e a nova responde 200

#### Scenario: Sem sessão
- **WHEN** alguém sem sessão chama `POST /calendario/feed`
- **THEN** a resposta é 401 e nada é gravado

### Requirement: Consultar, configurar e desativar o feed
`GET /calendario/feed` MUST devolver se o feed está ativo, o horário de início e a data de geração, sem token nem URL. `PUT /calendario/feed` MUST gravar ou limpar `inicioDia` (HH:mm). `DELETE /calendario/feed` MUST desativar o feed. As três operações atuam só no feed do próprio usuário.

#### Scenario: Status não expõe o segredo
- **GIVEN** um feed ativo
- **WHEN** o usuário chama `GET /calendario/feed`
- **THEN** a resposta é 200 com `ativo: true` e não contém o token

#### Scenario: Desativar
- **GIVEN** um feed ativo
- **WHEN** o usuário chama `DELETE /calendario/feed`
- **THEN** a resposta é 204 e a URL passa a responder 404

#### Scenario: Configurar sem feed
- **GIVEN** um usuário sem feed
- **WHEN** ele chama `PUT /calendario/feed`
- **THEN** a resposta é 404 com `$.title` "Feed não encontrado"

#### Scenario: Horário inválido
- **GIVEN** um feed ativo
- **WHEN** o usuário envia `inicioDia` fora do formato HH:mm
- **THEN** a resposta é 400 e o horário anterior é mantido

### Requirement: Troca de senha desativa o feed
Trocar a senha (`PUT /me` com `novaSenha`) ou redefini-la (`POST /auth/senha/redefinir`) MUST apagar o feed do próprio usuário, na mesma transação que revoga as sessões. O usuário precisa gerar uma URL nova.

#### Scenario: Trocar a senha
- **GIVEN** um feed ativo
- **WHEN** o usuário troca a senha
- **THEN** a URL passa a responder 404, o status é inativo e o feed de outros usuários continua valendo

#### Scenario: Redefinir a senha
- **GIVEN** um feed ativo
- **WHEN** o usuário redefine a senha com um token válido
- **THEN** a URL passa a responder 404

#### Scenario: Troca recusada ou sem senha nova
- **GIVEN** um feed ativo
- **WHEN** a senha atual está errada ou só o nome é alterado
- **THEN** a URL continua respondendo 200

### Requirement: Operações concorrentes no feed
Gravar o horário MUST NOT alterar o token. Operações simultâneas sobre o feed MUST NOT responder 5xx.

#### Scenario: Horário durante a regeneração
- **WHEN** o horário é gravado enquanto uma nova URL é gerada
- **THEN** a URL antiga continua respondendo 404

#### Scenario: Horário durante a desativação
- **WHEN** `PUT` chega junto com `DELETE`
- **THEN** o `PUT` responde 404 se o feed já foi apagado

#### Scenario: Duas desativações
- **WHEN** dois `DELETE` chegam juntos
- **THEN** ambos respondem 204

### Requirement: Acesso ao feed apenas pelo token
`GET /calendario/feed.ics?token=…` MUST responder sem sessão com `text/calendar; charset=utf-8`. Token ausente, desconhecido, revogado ou de conta excluída MUST responder 404. A resposta MUST conter só dados do dono do token e MUST NOT ser guardada por cache compartilhado.

#### Scenario: Acesso sem sessão
- **GIVEN** um token válido
- **WHEN** um app de calendário pede a URL sem cabeçalho de autorização
- **THEN** recebe 200 com um `VCALENDAR` válido

#### Scenario: Token inválido
- **WHEN** a URL é pedida sem token ou com token desconhecido
- **THEN** a resposta é 404

#### Scenario: Isolamento entre usuários
- **GIVEN** dois usuários com planos
- **WHEN** o feed do primeiro é pedido
- **THEN** nenhum evento do segundo aparece

#### Scenario: Conta excluída
- **GIVEN** um feed ativo de uma conta que foi excluída
- **WHEN** a URL é pedida
- **THEN** a resposta é 404

### Requirement: Blocos do plano aprovado
O feed MUST incluir os blocos (tarefa e hábito) do plano aprovado vigente de cada dia, de hoje em BRT em diante. Bloco com horário atribuído MUST sair nesse horário BRT, ignorando `inicioDia`; bloco que não coube na janela MUST ficar fora do feed. Para os demais, sem `inicioDia`, cada bloco MUST ser um evento de dia inteiro com a duração no título. Com `inicioDia`, os blocos MUST ser empilhados na ordem do plano a partir desse horário BRT, cada um com a sua duração.

#### Scenario: Dia inteiro
- **GIVEN** um bloco "Estudar" de 45 min e nenhum horário configurado
- **WHEN** o feed é pedido
- **THEN** há um evento de data (sem hora) no dia do plano com título "Estudar (45 min)"

#### Scenario: Horários empilhados em BRT
- **GIVEN** `inicioDia` 09:00 e blocos de 45 e 30 min
- **WHEN** o feed é pedido
- **THEN** os eventos vão de 09:00 a 09:45 e de 09:45 a 10:15 em BRT (12:00Z a 13:15Z)

#### Scenario: Só o plano aprovado vigente
- **GIVEN** um dia com rascunho e versões aprovadas antigas
- **WHEN** o feed é pedido
- **THEN** só os blocos da maior versão aprovada aparecem

#### Scenario: Virada do dia
- **GIVEN** um plano de ontem e um de hoje, às 23:30 BRT
- **WHEN** o feed é pedido
- **THEN** o de hoje aparece e o de ontem não

#### Scenario: Bloco com horário
- **GIVEN** um bloco de 60 min às 19:00 e `inicioDia` 09:00
- **THEN** o evento vai de 19:00 a 20:00 em BRT

#### Scenario: Bloco fora da janela
- **GIVEN** um bloco que não coube na janela
- **THEN** ele não aparece no feed

### Requirement: Prazos das tarefas
O feed MUST incluir um evento de 15 minutos, começando no instante exato do prazo, para cada tarefa não finalizada e não excluída com prazo a partir do início de hoje em BRT.

#### Scenario: Prazo perto da meia-noite
- **GIVEN** uma tarefa com prazo às 23:30 BRT de hoje
- **WHEN** o feed é pedido
- **THEN** o evento começa às 02:30Z do dia seguinte

#### Scenario: Tarefa finalizada ou excluída
- **GIVEN** uma tarefa com prazo futuro finalizada ou excluída
- **WHEN** o feed é pedido
- **THEN** o prazo dela não aparece

### Requirement: Formato compatível com os clientes de calendário
O feed MUST seguir a RFC 5545: linhas com CRLF dobradas em até 75 octetos, texto escapado e um `UID` estável por evento. Sem eventos, MUST devolver um `VCALENDAR` vazio válido.

#### Scenario: Título com caracteres especiais
- **GIVEN** uma tarefa cujo título tem vírgula, ponto e vírgula, barra invertida, quebra de linha e acentos
- **WHEN** o feed é pedido
- **THEN** o texto sai escapado, sem criar propriedades novas, e as linhas não passam de 75 octetos

#### Scenario: Nada para mostrar
- **GIVEN** um usuário sem planos aprovados nem prazos futuros
- **WHEN** o feed é pedido
- **THEN** a resposta é 200 com um `VCALENDAR` sem `VEVENT`
