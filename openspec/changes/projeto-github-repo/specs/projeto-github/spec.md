# Spec Delta

## Purpose

Liga cada projeto a no máximo um repositório do GitHub acessível pela instalação do usuário, para que a criação de issues e o roteamento das issues recebidas saibam em qual projeto agir.

## ADDED Requirements

### Requirement: Listar repositórios da instalação
`GET /integracoes/github/repositorios` MUST devolver 200 com todos os repositórios acessíveis pela instalação do usuário autenticado, cada um como `{ id, nome, privado }`. `nome` é `dono/repo` em minúsculas. A lista MUST vir completa, mesmo quando o GitHub a divide em várias páginas.

#### Scenario: Instalação com repositórios
- **GIVEN** o usuário conectado a uma instalação que acessa `Dono/App` (id 10, privado) e `dono/site` (id 11, público)
- **WHEN** ele chama `GET /integracoes/github/repositorios`
- **THEN** a resposta é 200 com `[{ id: 10, nome: "dono/app", privado: true }, { id: 11, nome: "dono/site", privado: false }]`

#### Scenario: Mais de uma página no GitHub
- **GIVEN** uma instalação com 150 repositórios
- **WHEN** o usuário lista os repositórios
- **THEN** a resposta traz os 150

#### Scenario: Instalação sem repositórios
- **GIVEN** uma instalação sem nenhum repositório selecionado
- **WHEN** o usuário lista os repositórios
- **THEN** a resposta é 200 com lista vazia

### Requirement: Listagem exige conta conectada e integração disponível
Sem vínculo com uma instalação, a listagem MUST responder 409 com o título "GitHub não conectado". Com a integração sem configuração, MUST responder 503 "Integração com GitHub indisponível". Com falha do GitHub (rede, timeout, 5xx, token recusado), MUST responder 502 "GitHub indisponível".

#### Scenario: Usuário sem conta conectada
- **GIVEN** um usuário sem conta GitHub conectada
- **WHEN** ele lista os repositórios
- **THEN** a resposta é 409 com `$.title` "GitHub não conectado"

#### Scenario: Integração sem configuração
- **GIVEN** a API sem configuração do GitHub App
- **WHEN** o usuário lista os repositórios
- **THEN** a resposta é 503 com `$.title` "Integração com GitHub indisponível"

#### Scenario: GitHub fora do ar
- **GIVEN** o usuário conectado e o GitHub respondendo 500
- **WHEN** ele lista os repositórios
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível"

#### Scenario: Sem autenticação
- **WHEN** alguém chama `GET /integracoes/github/repositorios` sem token
- **THEN** a resposta é 401

### Requirement: Ligar um repositório ao projeto
`PATCH /projetos/{id}` com `githubRepoId` numérico MUST ligar o projeto ao repo depois de confirmar com o GitHub que a instalação do usuário acessa esse repo. O nome gravado MUST ser o `dono/repo` devolvido pelo GitHub, em minúsculas. A resposta MUST trazer `githubRepoId` e `githubRepo`.

#### Scenario: Repo da instalação
- **GIVEN** um projeto sem repo e uma instalação que acessa o repo 10, `Dono/App`
- **WHEN** o usuário envia `PATCH /projetos/{id}` com `{ "githubRepoId": 10 }`
- **THEN** a resposta é 200 com `githubRepoId` 10 e `githubRepo` "dono/app"
- **AND** `GET /projetos/{id}` devolve os mesmos valores

#### Scenario: Trocar de repo
- **GIVEN** um projeto ligado ao repo 10 e a instalação acessando também o repo 11
- **WHEN** o usuário envia `{ "githubRepoId": 11 }`
- **THEN** o projeto passa a estar ligado ao repo 11 e o repo 10 fica livre

#### Scenario: Mesmo repo de novo
- **GIVEN** um projeto já ligado ao repo 10
- **WHEN** o usuário envia `{ "githubRepoId": 10 }`
- **THEN** a resposta é 200 com o mesmo vínculo e o GitHub não é consultado

#### Scenario: Campo ausente não mexe no vínculo
- **GIVEN** um projeto ligado ao repo 10
- **WHEN** o usuário envia `PATCH` só com `nome`
- **THEN** o nome muda, o vínculo continua igual e o GitHub não é consultado

### Requirement: Desligar o repositório do projeto
`PATCH /projetos/{id}` com `"githubRepoId": null` MUST remover o vínculo e deixar `githubRepoId` e `githubRepo` nulos. Desligar MUST NOT consultar o GitHub e MUST funcionar mesmo sem conta conectada ou com a integração indisponível.

#### Scenario: Desligar repo
- **GIVEN** um projeto ligado ao repo 10
- **WHEN** o usuário envia `{ "githubRepoId": null }`
- **THEN** a resposta é 200 com `githubRepoId` e `githubRepo` nulos

#### Scenario: Desligar com a integração indisponível
- **GIVEN** um projeto ligado ao repo 10 e a API sem configuração do GitHub App
- **WHEN** o usuário envia `{ "githubRepoId": null }`
- **THEN** a resposta é 200 e o projeto fica sem repo

### Requirement: Repo fora da instalação é rejeitado
Quando o GitHub não confirmar que a instalação acessa o repo, o `PATCH` MUST responder 403 com o título "Repositório fora da instalação" e a propriedade `githubRepoId`. O projeto MUST NOT ser alterado, inclusive nos outros campos do mesmo `PATCH`.

#### Scenario: Repo que a instalação não acessa
- **GIVEN** uma instalação que não acessa o repo 99
- **WHEN** o usuário envia `{ "nome": "Novo", "githubRepoId": 99 }`
- **THEN** a resposta é 403 com `$.title` "Repositório fora da instalação" e `$.githubRepoId` 99
- **AND** o projeto mantém o nome e o vínculo anteriores

### Requirement: Ligar exige conta conectada e GitHub disponível
Ligar um repo sem conta conectada MUST responder 409 "GitHub não conectado". Com a integração sem configuração, MUST responder 503, e com falha do GitHub, 502. Em todos esses casos o projeto MUST NOT ser alterado.

#### Scenario: Ligar sem conta conectada
- **GIVEN** um usuário sem conta GitHub conectada
- **WHEN** ele envia `{ "githubRepoId": 10 }` para um projeto seu
- **THEN** a resposta é 409 com `$.title` "GitHub não conectado" e o projeto continua sem repo

#### Scenario: GitHub fora do ar ao ligar
- **GIVEN** o usuário conectado e o GitHub sem responder
- **WHEN** ele envia `{ "githubRepoId": 10 }`
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível" e o projeto não muda

### Requirement: Um repositório por projeto do usuário
Um repo MUST estar ligado a no máximo um projeto do mesmo usuário, arquivado ou não. Ligar um repo que já está em outro projeto MUST responder 409 com o título "Repositório já ligado a outro projeto" e a propriedade `projetoId` do projeto que já o tem. Nada é alterado.

#### Scenario: Repo já ligado a outro projeto
- **GIVEN** o projeto A ligado ao repo 10
- **WHEN** o usuário tenta ligar o repo 10 ao projeto B
- **THEN** a resposta é 409 com `$.title` "Repositório já ligado a outro projeto" e `$.projetoId` igual ao id de A
- **AND** B continua sem repo

#### Scenario: Repo preso em projeto arquivado
- **GIVEN** o projeto A, arquivado, ligado ao repo 10
- **WHEN** o usuário tenta ligar o repo 10 ao projeto B
- **THEN** a resposta é 409 com `$.projetoId` igual ao id de A

#### Scenario: Duas ligações simultâneas
- **GIVEN** dois `PATCH` simultâneos ligando o repo 10 aos projetos A e B
- **WHEN** os dois terminam
- **THEN** um responde 200 e o outro 409 "Repositório já ligado a outro projeto"
- **AND** apenas um projeto fica com o repo 10

### Requirement: Projeto de outro usuário
O `PATCH` com `githubRepoId` em projeto de outro usuário MUST responder 404 com o mesmo título das demais rotas de projeto e MUST NOT consultar o GitHub.

#### Scenario: Projeto alheio
- **GIVEN** o projeto P do usuário A
- **WHEN** o usuário B envia `{ "githubRepoId": 10 }` para P
- **THEN** a resposta é 404 e P não muda

### Requirement: Projeto expõe o repositório ligado
`ProjetoResponse` MUST trazer `githubRepoId` e `githubRepo`, ambos nulos quando não há vínculo, em todas as rotas que devolvem projeto.

#### Scenario: Listagem com e sem repo
- **GIVEN** o projeto A ligado ao repo 10 (`dono/app`) e o projeto B sem repo
- **WHEN** o usuário lista os projetos
- **THEN** A traz `githubRepoId` 10 e `githubRepo` "dono/app", e B traz os dois nulos

### Requirement: Desconectar a conta desliga os repositórios
Ao desconectar a conta do GitHub com sucesso, todos os projetos do usuário MUST ficar sem repo, de forma atômica com a remoção do vínculo. Se a desconexão falhar, os projetos MUST continuar com seus repos. Projetos de outros usuários MUST NOT ser afetados.

#### Scenario: Desconectar com projetos ligados
- **GIVEN** o usuário com os projetos A (repo 10) e B (repo 11, arquivado)
- **WHEN** ele chama `DELETE /integracoes/github` e o GitHub confirma a desinstalação
- **THEN** a resposta é 204 e A e B ficam com `githubRepoId` e `githubRepo` nulos

#### Scenario: Desconexão falha no GitHub
- **GIVEN** o usuário com o projeto A ligado ao repo 10
- **WHEN** ele chama `DELETE /integracoes/github` e o GitHub responde 500
- **THEN** a resposta é 502 e A continua ligado ao repo 10

#### Scenario: Outro usuário não é afetado
- **GIVEN** o usuário B com um projeto ligado a um repo
- **WHEN** o usuário A desconecta a conta dele
- **THEN** o projeto de B continua ligado

### Requirement: Export inclui o repositório do projeto
O export de dados (`GET /me/export`) MUST incluir `githubRepoId` e `githubRepo` em cada projeto, nulos quando não há vínculo, sem nenhum token do GitHub.

#### Scenario: Export com projeto ligado
- **GIVEN** o projeto A ligado ao repo 10 (`dono/app`)
- **WHEN** o usuário exporta os dados
- **THEN** o projeto A no export traz `githubRepoId` 10 e `githubRepo` "dono/app"
