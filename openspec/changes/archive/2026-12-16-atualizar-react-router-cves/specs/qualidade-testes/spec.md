# Spec Delta

## ADDED Requirements

### Requirement: Dependências de produção do frontend sem vulnerabilidade high ou critical
O CI MUST executar `npm audit --omit=dev --audit-level=high` em `frontend/frontend-web` e MUST falhar quando houver vulnerabilidade de severidade high ou critical em dependência de produção.

#### Scenario: Dependências de produção limpas
- **WHEN** o CI roda o audit com as dependências de produção sem CVE high/critical
- **THEN** o passo termina com sucesso

#### Scenario: Dependência de produção vulnerável
- **WHEN** uma dependência de produção do frontend tem CVE de severidade high ou critical
- **THEN** o passo falha e o CI não segue para a publicação

#### Scenario: Vulnerabilidade apenas em dependência de desenvolvimento
- **WHEN** a única vulnerabilidade high está em dependência de desenvolvimento
- **THEN** o passo não falha, pois `--omit=dev` a ignora
