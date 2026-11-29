# Spec Delta

## Purpose

No hub do projeto no web, deixa o usuário escolher, trocar ou desligar o repositório do GitHub; no Android, mostra o repositório ligado em cada projeto.

## ADDED Requirements

### Requirement: Seção do repositório no hub do projeto
O hub do projeto no web (`/projetos/:id`) MUST ter uma seção "Repositório do GitHub". O que ela mostra depende do status da integração: sem configuração, a seção não aparece; sem conta conectada, mostra um texto e um link para `/perfil/integracoes`; com conta conectada, mostra o repo atual (ou "Nenhum") e os controles para trocar.

#### Scenario: Integração indisponível
- **GIVEN** o status da integração com `disponivel: false`
- **WHEN** o usuário abre o hub de um projeto
- **THEN** a seção "Repositório do GitHub" não aparece e o restante da página funciona normalmente

#### Scenario: Conta não conectada
- **GIVEN** o status com `disponivel: true` e `conectado: false`
- **WHEN** o usuário abre o hub de um projeto
- **THEN** a seção mostra que a conta do GitHub não está conectada e um link para `/perfil/integracoes`
- **AND** o seletor de repositórios não aparece

#### Scenario: Projeto já ligado
- **GIVEN** a conta conectada e um projeto com `githubRepo` "dono/app"
- **WHEN** o usuário abre o hub
- **THEN** a seção mostra "dono/app" como link para `https://github.com/dono/app` em nova aba, com `rel="noopener noreferrer"`

### Requirement: Escolher ou trocar o repositório
Com a conta conectada, o usuário MUST poder abrir um seletor com os repositórios da instalação, marcando os privados, e salvar a escolha. Salvar MUST enviar só `githubRepoId` no `PATCH`, sem mexer nos demais campos do formulário, e MUST atualizar a seção com o repo devolvido pela API.

#### Scenario: Escolher um repo
- **GIVEN** a conta conectada e a instalação com `dono/app` (privado) e `dono/site`
- **WHEN** o usuário escolhe `dono/site` e salva
- **THEN** o cliente envia `PATCH /projetos/{id}` com `{ "githubRepoId": <id de dono/site> }`
- **AND** a seção passa a mostrar "dono/site" e aparece a confirmação "Repositório ligado"

#### Scenario: Instalação sem repositórios
- **GIVEN** a listagem de repositórios vazia
- **WHEN** o usuário abre o seletor
- **THEN** aparece uma mensagem dizendo que nenhum repositório foi liberado para o App, com link para `/perfil/integracoes`
- **AND** o botão de salvar fica desabilitado

#### Scenario: Clique duplo em salvar
- **GIVEN** o usuário escolheu um repo
- **WHEN** ele clica duas vezes seguidas em salvar
- **THEN** só um `PATCH` é enviado

### Requirement: Desligar o repositório
Com um repo ligado, o usuário MUST poder desligá-lo depois de confirmar num diálogo. O cliente MUST enviar `{ "githubRepoId": null }` e mostrar a seção sem repo.

#### Scenario: Desligar confirmado
- **GIVEN** um projeto ligado a "dono/app"
- **WHEN** o usuário clica em desligar e confirma
- **THEN** o cliente envia `{ "githubRepoId": null }` e a seção mostra "Nenhum"

#### Scenario: Desligar cancelado
- **GIVEN** um projeto ligado a "dono/app"
- **WHEN** o usuário clica em desligar e cancela o diálogo
- **THEN** nenhuma requisição é enviada e a seção continua mostrando "dono/app"

### Requirement: Erros ao ligar mostram mensagem e mantêm o estado
Quando ligar falhar, a seção MUST continuar mostrando o repo anterior e MUST exibir uma mensagem para cada erro: 409 "Repositório já ligado a outro projeto" (com link para o projeto do `projetoId`), 403 (o repo não está mais acessível pelo App), 409 "GitHub não conectado" (conta desconectada, com link para integrações), 502/503 (GitHub indisponível, tente de novo) e falha ao listar os repos.

#### Scenario: Repo já ligado a outro projeto
- **GIVEN** a API responde 409 com `title` "Repositório já ligado a outro projeto" e `projetoId` P
- **WHEN** o usuário salva a escolha
- **THEN** aparece a mensagem de repositório já ligado, com link para `/projetos/P`
- **AND** a seção continua mostrando o repo anterior

#### Scenario: Repo fora da instalação
- **GIVEN** a API responde 403 "Repositório fora da instalação"
- **WHEN** o usuário salva a escolha
- **THEN** aparece a mensagem de que o App não acessa mais esse repositório e o repo anterior é mantido

#### Scenario: GitHub indisponível
- **GIVEN** a API responde 502
- **WHEN** o usuário salva a escolha
- **THEN** aparece a mensagem de que o GitHub está indisponível e o seletor continua aberto com a escolha feita

#### Scenario: Falha ao listar repositórios
- **GIVEN** `GET /integracoes/github/repositorios` responde 502
- **WHEN** o usuário abre o seletor
- **THEN** aparece uma mensagem de erro com a opção de tentar de novo, e o salvar fica desabilitado

### Requirement: Android mostra o repositório ligado
Na lista de projetos do Android, cada projeto com `githubRepo` MUST mostrar o nome do repo abaixo do nome do projeto, só para leitura. Projetos sem repo, ou com `githubRepo` vazio, MUST NOT mostrar essa linha.

#### Scenario: Projeto com repo
- **GIVEN** um projeto com `githubRepo` "dono/app"
- **WHEN** a lista de projetos é exibida
- **THEN** o card do projeto mostra "dono/app"

#### Scenario: Projeto sem repo
- **GIVEN** um projeto com `githubRepo` nulo
- **WHEN** a lista é exibida
- **THEN** nenhuma linha de repo aparece no card

#### Scenario: Resposta antiga sem o campo
- **GIVEN** uma resposta de projeto sem os campos `githubRepoId` e `githubRepo`
- **WHEN** o app desserializa a resposta
- **THEN** o projeto é carregado sem repo e sem erro
