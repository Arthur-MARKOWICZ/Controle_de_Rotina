# mobile-distribuicao-apk Specification

## Purpose

Distribuir o app Android fora da Play Store por APK assinado com chave fixa, publicado no GitHub Releases, de modo que cada versão nova instale por cima da anterior sem perder dados.

## ADDED Requirements

### Requirement: Release assinado com chave fixa
O build `release` MUST ser assinado com a chave de release do projeto, informada por variáveis de ambiente ou propriedades Gradle. A chave e as senhas MUST NOT estar no repositório. Se a assinatura de release for pedida sem a chave configurada, o build MUST falhar com mensagem clara, e MUST NOT cair para a chave de debug. O build `debug` MUST continuar funcionando sem a chave.

#### Scenario: Release com chave configurada
- **GIVEN** keystore, alias e senhas informados
- **WHEN** `assembleRelease` roda com `API_ENV=prod`
- **THEN** o APK sai assinado com essa chave

#### Scenario: Release sem chave
- **GIVEN** nenhuma variável de assinatura
- **WHEN** `assembleRelease` roda
- **THEN** o build falha dizendo quais variáveis faltam e nenhum APK é gerado

#### Scenario: Debug sem chave
- **GIVEN** nenhuma variável de assinatura
- **WHEN** `assembleDebug` roda
- **THEN** o build conclui normalmente

### Requirement: Versão injetada pelo CI
`versionCode` e `versionName` MUST poder ser definidos por `-P` no Gradle. Sem eles, MUST valer os padrões locais (`1` e `0.1.0`). Um `versionCode` ou `versionName` inválido (não numérico, ≤ 0, vazio) MUST falhar o build.

#### Scenario: Versão vinda do workflow
- **GIVEN** `-PVERSION_CODE=42 -PVERSION_NAME=0.2.0`
- **WHEN** o APK é gerado
- **THEN** o manifesto tem `versionCode 42` e `versionName 0.2.0`

#### Scenario: versionCode inválido
- **GIVEN** `-PVERSION_CODE=abc`
- **WHEN** o Gradle configura o projeto
- **THEN** o build falha com mensagem sobre `VERSION_CODE`

### Requirement: Workflow de release no GitHub
O workflow `android-release.yml` MUST rodar por `workflow_dispatch` ou push de tag `v*`; usar `versionCode = github.run_number` e `versionName` = tag sem o `v`; MUST publicar um GitHub Release com o arquivo `rotina.apk` e changelog. Sem os secrets de assinatura, MUST falhar antes de publicar. O APK MUST NOT ser publicado se testes ou build falharem.

#### Scenario: Tag publicada
- **GIVEN** a tag `v0.2.0` e os secrets configurados
- **WHEN** o workflow roda
- **THEN** existe o release `v0.2.0` com `rotina.apk` assinado e `versionCode` maior que o do release anterior

#### Scenario: Secrets ausentes
- **GIVEN** o secret do keystore vazio
- **WHEN** o workflow roda
- **THEN** ele falha no passo de assinatura e nenhum release é criado

### Requirement: Link de download no site
O site MUST oferecer na tela de login o link "Baixar app Android" para `https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina/releases/latest/download/rotina.apk`.

#### Scenario: Link visível
- **GIVEN** a tela de login do site
- **WHEN** ela é renderizada
- **THEN** há um link "Baixar app Android" com esse endereço
