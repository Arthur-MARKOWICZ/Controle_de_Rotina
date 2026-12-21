# github-gerenciar-instalacao Specification

## Purpose
Permitir que o usuário chegue direto à página do GitHub onde se liberam ou retiram repositórios da instalação do App, já que o app não consegue alterar essa lista sozinho.

## Requirements

### Requirement: URL de gerenciamento da instalação
`GET /integracoes/github/gerenciar` MUST devolver `{ url }` apontando para a página de configuração da instalação do usuário autenticado no GitHub: `https://github.com/settings/installations/{id}` para conta pessoal e `https://github.com/organizations/{login}/settings/installations/{id}` para organização. A resposta MUST NOT expor outros dados da instalação além da URL.

#### Scenario: Conta pessoal
- **GIVEN** um usuário conectado cuja instalação pertence a uma conta pessoal
- **WHEN** chama `GET /integracoes/github/gerenciar`
- **THEN** responde 200 com a URL `https://github.com/settings/installations/{id}`

#### Scenario: Organização
- **GIVEN** um usuário conectado cuja instalação pertence a uma organização
- **WHEN** chama o endpoint
- **THEN** responde 200 com a URL de `organizations/{login}/settings/installations/{id}`

#### Scenario: Usuário não conectado
- **WHEN** um usuário sem instalação chama o endpoint
- **THEN** responde 409 com `title` "GitHub não conectado"

#### Scenario: Integração indisponível
- **WHEN** a integração não está configurada no servidor
- **THEN** responde 503 com o identificador de integração indisponível

#### Scenario: GitHub fora do ar
- **WHEN** o GitHub falha ao consultar a instalação
- **THEN** responde 502 e nada é alterado no banco

#### Scenario: Instalação removida no GitHub
- **WHEN** o GitHub responde 404 para a instalação
- **THEN** responde 409 com `title` "GitHub não conectado"

#### Scenario: Sem autenticação
- **WHEN** a chamada não traz token válido
- **THEN** responde 401
