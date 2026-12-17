# Proposal

## Why

O app Android ainda não vai para a Play Store (sem conta nem testadores), então precisa ser distribuído por APK. Hoje o build `release` não tem `signingConfig` e o CI só gera `assembleDebug`: a chave de debug muda a cada máquina/runner, e uma versão nova não instala por cima da anterior sem desinstalar (perde os dados locais). Sem aviso de atualização e sem crash reporting, não há como saber de crashes nem levar as pessoas à versão nova. Origem: issue #156 (auditoria de produção `ca2d0f1`, PRD-012).

## What Changes

- Build `release` assinado com uma **chave própria e fixa**, lida de variáveis/propriedades Gradle (nunca commitada); `versionCode`/`versionName` passam a ser injetáveis pelo CI.
- Novo workflow `.github/workflows/android-release.yml` (manual ou tag `v*`): `assembleRelease` com `API_ENV=prod`, `versionCode = github.run_number`, `versionName` = tag, publica `rotina.apk` no GitHub Releases com changelog.
- Link "Baixar app Android" no site (`/releases/latest/download/rotina.apk`; o arquivo não passa pela VPS).
- Aviso de atualização no app: ao abrir, no máximo 1×/dia, consulta `releases/latest` da API do GitHub, compara `tag_name` com o `versionName` e mostra "Nova versão disponível" com botão que abre o download. Falha de rede ou JSON inválido: silêncio.
- Crash reporting com **Sentry** (assumido; ver design) só no release, e atualização da política de privacidade citando o terceiro.
- Documentação: `docs/deploy/android-release.md` (gerar/guardar/fazer backup da chave, verificação de desenvolvedor do Android, usar a mesma chave no Play App Signing no futuro).

Fora de escopo: publicar na Play Store, iOS, atualização automática/instalação in-app do APK, backend.

## Capabilities

### New Capabilities
- `mobile-distribuicao-apk`: APK release assinado com chave fixa, versionamento por CI, publicação no GitHub Releases e link de download no site.
- `mobile-aviso-atualizacao`: checagem diária da última release e aviso "Nova versão disponível" com link de download, tolerante a falhas.
- `mobile-crash-reporting`: envio de crashes do app release ao Sentry, desligado em debug/sem DSN, e divulgado na política de privacidade.

### Modified Capabilities
<!-- nenhuma: o texto da política de privacidade não tem spec própria -->

## Impact

- `mobile/androidApp/build.gradle.kts`, `proguard-rules.pro`, `libs.versions.toml`, `RotinaApplication.kt`, `MainActivity.kt`/`AndroidManifest.xml`.
- `mobile/shared` (`commonMain`: novo verificador de atualização, `AppDependencias`, `ui/App.kt`/`Shell.kt`; `commonTest`).
- `.github/workflows/android-release.yml` (novo); secrets do GitHub: keystore em base64, senhas, alias, `SENTRY_DSN`.
- `frontend/frontend-web`: `LoginPage.tsx` (link) e `legal/PrivacidadePage.tsx`; `docs/deploy/android-release.md`; `mobile/README.md`.
- Nova dependência: `io.sentry:sentry-android`. Sem mudança de API/contrato OpenAPI nem de proxy (GitHub API é chamada direto pelo app).
