# Spec Delta

## Purpose

Liga o usuário a uma instalação do GitHub App da aplicação. As fatias seguintes da integração (repositórios, criação de issues, webhooks) dependem desse vínculo para agir na conta GitHub certa.

## ADDED Requirements

### Requirement: Integração indisponível sem configuração
Sem a configuração do GitHub App (id, slug e chave privada), a API MUST subir normalmente. O status MUST indicar `disponivel: false`, e iniciar ou confirmar uma instalação MUST responder 503 com o título "Integração com GitHub indisponível".

#### Scenario: Status sem configuração
- **GIVEN** a API sem configuração do GitHub App
- **WHEN** o usuário autenticado chama `GET /integracoes/github`
- **THEN** a resposta é 200 com `disponivel: false` e `conectado: false`

#### Scenario: Iniciar instalação sem configuração
- **GIVEN** a API sem configuração do GitHub App
- **WHEN** o usuário chama `GET /integracoes/github/instalar`
- **THEN** a resposta é 503 com `$.title` "Integração com GitHub indisponível"

#### Scenario: Confirmar instalação sem configuração
- **GIVEN** a API sem configuração do GitHub App
- **WHEN** o usuário chama `POST /integracoes/github/instalacoes`
- **THEN** a resposta é 503 e nenhum vínculo é gravado

### Requirement: URL de instalação com state assinado
`GET /integracoes/github/instalar` MUST devolver a URL de instalação do App no GitHub com um `state` assinado pelo servidor. O `state` identifica o usuário que pediu, vale por 10 minutos e MUST NOT ser aceito por outro provedor de integração.

#### Scenario: Gera URL de instalação
- **GIVEN** a integração configurada com o slug `controle-rotina`
- **WHEN** o usuário autenticado chama `GET /integracoes/github/instalar`
- **THEN** a resposta é 200 com `url` começando por `https://github.com/apps/controle-rotina/installations/new?state=`

#### Scenario: Sem autenticação
- **WHEN** alguém chama `GET /integracoes/github/instalar` sem token
- **THEN** a resposta é 401

### Requirement: Confirmar a instalação liga a conta ao usuário
`POST /integracoes/github/instalacoes` com `installationId` e `state` MUST gravar o vínculo do usuário com a instalação e com o login da conta GitHub dela, depois de validar o `state` e confirmar com o GitHub que a instalação existe para este App. A resposta MUST ser o status atualizado.

#### Scenario: Instalação confirmada
- **GIVEN** um `state` válido emitido para o usuário há 2 minutos
- **AND** o GitHub confirma que a instalação 123 existe, na conta `fulano`
- **WHEN** o usuário envia `POST /integracoes/github/instalacoes` com `installationId` 123 e esse `state`
- **THEN** a resposta é 200 com `conectado: true` e `conta` "fulano"
- **AND** `GET /integracoes/github` devolve o mesmo vínculo

#### Scenario: Reconfirmar a mesma instalação é idempotente
- **GIVEN** o usuário já ligado à instalação 123
- **WHEN** ele confirma de novo a instalação 123 com um `state` válido (retorno com `setup_action=update`)
- **THEN** a resposta é 200 e continua existindo um único vínculo

### Requirement: State inválido ou expirado é rejeitado
A confirmação MUST responder 400 com o título "State inválido" quando o `state` estiver adulterado, expirado, emitido para outro usuário ou para outro provedor. Nesse caso nenhum vínculo é gravado e o GitHub não é consultado.

#### Scenario: State expirado
- **GIVEN** um `state` emitido para o usuário há 11 minutos
- **WHEN** ele confirma a instalação com esse `state`
- **THEN** a resposta é 400 com `$.title` "State inválido"
- **AND** nenhum vínculo é gravado

#### Scenario: State de outro usuário
- **GIVEN** um `state` válido emitido para o usuário A
- **WHEN** o usuário B confirma uma instalação com esse `state`
- **THEN** a resposta é 400 com `$.title` "State inválido"
- **AND** B continua sem vínculo

#### Scenario: State adulterado
- **WHEN** o usuário confirma com um `state` cuja assinatura não confere
- **THEN** a resposta é 400 com `$.title` "State inválido"

### Requirement: Instalação desconhecida é rejeitada
Se o GitHub responder que a instalação não existe para este App, a confirmação MUST responder 400 com o título "Instalação do GitHub não encontrada" e MUST NOT gravar o vínculo.

#### Scenario: installationId que não é do App
- **GIVEN** um `state` válido
- **AND** o GitHub responde 404 para a instalação 999
- **WHEN** o usuário confirma a instalação 999
- **THEN** a resposta é 400 com `$.title` "Instalação do GitHub não encontrada" e `$.installationId` 999
- **AND** nenhum vínculo é gravado

### Requirement: Instalação e usuário ligados um a um
Cada instalação MUST estar ligada a no máximo um usuário, e cada usuário a no máximo uma instalação. Confirmar uma instalação já ligada a outro usuário MUST responder 409 "Instalação já conectada". Confirmar uma instalação diferente quando o usuário já tem outra MUST responder 409 "Conta GitHub já conectada".

#### Scenario: Instalação de outro usuário
- **GIVEN** a instalação 123 ligada ao usuário A
- **WHEN** o usuário B confirma a instalação 123 com um `state` válido
- **THEN** a resposta é 409 com `$.title` "Instalação já conectada"
- **AND** o vínculo de A continua igual e B continua sem vínculo

#### Scenario: Usuário já conectado a outra instalação
- **GIVEN** o usuário ligado à instalação 123
- **WHEN** ele confirma a instalação 456 com um `state` válido
- **THEN** a resposta é 409 com `$.title` "Conta GitHub já conectada"
- **AND** o vínculo continua sendo a instalação 123

#### Scenario: Confirmações concorrentes da mesma instalação
- **GIVEN** os usuários A e B com `state` válidos
- **WHEN** os dois confirmam a instalação 123 ao mesmo tempo
- **THEN** exatamente um recebe 200 e o outro recebe 409
- **AND** existe um único vínculo para a instalação 123

### Requirement: GitHub indisponível vira 502
Falha de rede, timeout ou resposta 5xx do GitHub em qualquer chamada desta capability MUST responder 502 com o título "GitHub indisponível". O vínculo MUST continuar no estado em que estava.

#### Scenario: GitHub fora do ar na confirmação
- **GIVEN** um `state` válido
- **AND** o GitHub responde 503
- **WHEN** o usuário confirma a instalação
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível"
- **AND** nenhum vínculo é gravado

### Requirement: Status da conexão
`GET /integracoes/github` MUST devolver `disponivel`, `conectado`, `conta` e `conectadoEm` do usuário autenticado. Sem vínculo, `conta` e `conectadoEm` MUST ser `null`. O status MUST NOT consultar o GitHub nem expor o `installationId`.

#### Scenario: Usuário sem conexão
- **GIVEN** a integração configurada e o usuário sem vínculo
- **WHEN** ele chama `GET /integracoes/github`
- **THEN** a resposta é 200 com `disponivel: true`, `conectado: false`, `conta: null` e `conectadoEm: null`

#### Scenario: Status não vaza vínculo de outro usuário
- **GIVEN** o usuário A conectado à conta `fulano`
- **WHEN** o usuário B chama `GET /integracoes/github`
- **THEN** B recebe `conectado: false`

### Requirement: Desconectar desinstala o App
`DELETE /integracoes/github` MUST pedir ao GitHub a desinstalação do App e depois apagar o vínculo, respondendo 204. Se o GitHub já não conhecer a instalação (404), o vínculo MUST ser apagado mesmo assim. Se o GitHub falhar, MUST responder 502 e manter o vínculo.

#### Scenario: Desconexão bem-sucedida
- **GIVEN** o usuário ligado à instalação 123
- **WHEN** ele chama `DELETE /integracoes/github`
- **THEN** o GitHub recebe a desinstalação da instalação 123
- **AND** a resposta é 204 e o status passa a `conectado: false`

#### Scenario: Instalação já removida no GitHub
- **GIVEN** o usuário ligado à instalação 123, que já foi desinstalada no GitHub
- **WHEN** ele chama `DELETE /integracoes/github`
- **THEN** a resposta é 204 e o vínculo é apagado

#### Scenario: GitHub falha ao desinstalar
- **GIVEN** o usuário ligado à instalação 123
- **AND** o GitHub responde 500 na desinstalação
- **WHEN** ele chama `DELETE /integracoes/github`
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível"
- **AND** o vínculo continua existindo

#### Scenario: Desconectar sem conexão
- **GIVEN** o usuário sem vínculo
- **WHEN** ele chama `DELETE /integracoes/github`
- **THEN** a resposta é 404 com `$.title` "Conta GitHub não conectada"
- **AND** o GitHub não é chamado

### Requirement: Conexão no export LGPD
O export do titular (`GET /me/export`) MUST incluir a conexão com o GitHub (`installationId`, `conta`, `conectadoEm`), ou `null` quando não houver. O export MUST NOT incluir chave, token ou `state`.

#### Scenario: Export com conexão
- **GIVEN** o usuário ligado à instalação 123 da conta `fulano`
- **WHEN** ele chama `GET /me/export`
- **THEN** o JSON traz `githubInstalacao.installationId` 123 e `githubInstalacao.conta` "fulano"

#### Scenario: Export sem conexão
- **GIVEN** o usuário sem vínculo
- **WHEN** ele chama `GET /me/export`
- **THEN** `githubInstalacao` é `null`

### Requirement: Exclusão de conta remove a conexão
Excluir a conta MUST apagar o vínculo junto com os demais dados. Depois de a exclusão ser confirmada no banco, o sistema MUST tentar desinstalar o App no GitHub. Uma falha nessa tentativa MUST NOT impedir nem desfazer a exclusão.

#### Scenario: Exclusão com conexão
- **GIVEN** o usuário ligado à instalação 123
- **WHEN** ele exclui a conta com a senha correta
- **THEN** a conta e o vínculo deixam de existir
- **AND** o GitHub recebe a desinstalação da instalação 123

#### Scenario: GitHub falha durante a exclusão
- **GIVEN** o usuário ligado à instalação 123
- **AND** o GitHub está indisponível
- **WHEN** ele exclui a conta com a senha correta
- **THEN** a exclusão responde com sucesso e a conta e o vínculo deixam de existir

#### Scenario: Exclusão com senha errada não desinstala
- **GIVEN** o usuário ligado à instalação 123
- **WHEN** ele tenta excluir a conta com a senha errada
- **THEN** a conta e o vínculo continuam existindo
- **AND** o GitHub não é chamado
