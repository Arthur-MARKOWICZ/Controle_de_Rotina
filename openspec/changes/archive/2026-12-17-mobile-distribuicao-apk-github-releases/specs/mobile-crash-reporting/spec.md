# mobile-crash-reporting Specification

## Purpose

Saber de crashes do app distribuído por APK, sem enviar o conteúdo do usuário e sem afetar builds de desenvolvimento.

## ADDED Requirements

### Requirement: Crash do release vai para o Sentry
No build release com `SENTRY_DSN` informado no build, o app MUST iniciar o Sentry no `Application` e enviar exceções não tratadas, com `release` = `versionName` e `environment` = `prod` quando `API_ENV=prod` (senão `local`). O DSN MUST seguir o formato `https://<chave>@<host>/<id>`, validado no build. O envio MUST NOT incluir dados pessoais por padrão (`sendDefaultPii` falso) nem tokens de sessão.

#### Scenario: DSN inválido não derruba o app
- **GIVEN** um release gerado com um DSN que o Sentry rejeita ao iniciar
- **WHEN** o app abre
- **THEN** o app funciona normalmente e nada é enviado

#### Scenario: Crash forçado
- **GIVEN** um APK release com DSN válido
- **WHEN** uma exceção não tratada derruba o app
- **THEN** o evento aparece no painel do Sentry com o `release` correto

### Requirement: Desligado sem DSN ou em debug
Sem DSN, ou em build debug, o app MUST NOT iniciar o Sentry nem fazer requisições a ele, e MUST seguir normalmente.

#### Scenario: Build debug
- **GIVEN** um build debug
- **WHEN** o app abre
- **THEN** o Sentry não é inicializado

#### Scenario: DSN vazio no release
- **GIVEN** um release gerado sem `SENTRY_DSN`
- **WHEN** o app abre
- **THEN** o app funciona e nada é enviado

### Requirement: Política de privacidade cita o terceiro
A política de privacidade do site MUST informar que o app Android envia relatórios de falha ao Sentry (dados técnicos do aparelho e da falha, sem o conteúdo das tarefas/hábitos), e que o app consulta a API do GitHub (api.github.com, no máximo 1x/dia) para verificar atualização, o que expõe ao GitHub o IP e a versão instalada.

#### Scenario: Texto na política
- **GIVEN** a página `/privacidade`
- **WHEN** ela é renderizada
- **THEN** ela menciona o Sentry e o envio de relatórios de falha do app Android
