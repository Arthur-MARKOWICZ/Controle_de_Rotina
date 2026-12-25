# ambiente-local Specification

## Purpose

Garantir que quem clona o repositório consiga subir, configurar e testar o sistema localmente seguindo apenas o README.

## Requirements

### Requirement: Clone limpo sobe seguindo o README
Os comandos de subida do README SHALL iniciar banco, API e web num clone sem `.env`, sem recursos Docker criados à mão e sem arquivos fora do repositório.

#### Scenario: Primeira subida
- **WHEN** alguém executa o comando de subida do README num clone limpo
- **THEN** a web responde em `http://localhost:5173`, a API reporta `UP` em `http://localhost:8080/actuator/health` e é possível criar uma conta e entrar

### Requirement: Integrações configuráveis pelo .env na stack local
A stack local SHALL entregar à API as variáveis de GitHub, Google, Slack, Notion e e-mail definidas no `.env`.

#### Scenario: Sem variáveis
- **WHEN** a stack sobe sem nenhuma variável de integração
- **THEN** a API sobe normalmente e as integrações aparecem como indisponíveis

#### Scenario: Google preenchido
- **WHEN** as quatro variáveis `APP_GOOGLE_*` estão no `.env` e a stack sobe
- **THEN** o Google Calendar aparece como disponível em Perfil → Integrações

#### Scenario: Google pela metade
- **WHEN** só parte das variáveis `APP_GOOGLE_*` está preenchida
- **THEN** a API não sobe e o log nomeia as variáveis que faltam, sem expor segredos

### Requirement: README cobre configuração e testes
O README SHALL listar as variáveis de ambiente com sua obrigatoriedade, explicar a configuração do GitHub App e do Google OAuth em ambiente local e dar o comando de teste de backend, web, MCP, mobile e E2E.

#### Scenario: Comandos de teste
- **WHEN** alguém com os pré-requisitos listados executa cada comando de teste do README
- **THEN** cada suíte inicia sem passo não documentado

#### Scenario: Variável sem documentação
- **WHEN** uma variável aparece em `.env.example`
- **THEN** ela também está descrita no README, diretamente ou por link para o README do módulo
