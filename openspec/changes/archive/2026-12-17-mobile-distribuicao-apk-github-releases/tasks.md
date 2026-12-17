# Tasks

## 1. Assinatura e versão (Gradle)
- [x] 1.1 `signingConfigs.release` por env/`-P` e tarefa `verifyReleaseSigning` que falha listando variáveis ausentes, ligada ao `assembleRelease*/bundleRelease*` (`androidApp/build.gradle.kts`)
- [x] 1.2 `VERSION_CODE`/`VERSION_NAME` por `-P` com validação e padrões `1`/`0.1.0`
- [x] 1.3 Expor `SENTRY_DSN` em `BuildConfig` (vazio por padrão) e `-PSENTRY_DSN`/`.env`

## 2. Workflow de release
- [x] 2.1 Criar `.github/workflows/android-release.yml` (dispatch + tag `v*`, keystore base64, testes, `assembleRelease` prod, `rotina.apk`, `gh release create`)
- [x] 2.4 Passos em `mobile.yml` provando que `assembleRelease` sem assinatura falha citando `RELEASE_STORE_FILE` e que `-PVERSION_CODE=abc` falha citando `VERSION_CODE`
- [x] 2.2 Passo `apksigner verify` e conferência de `versionCode` antes de publicar
- [x] 2.3 `docs/deploy/android-release.md`: gerar a chave, secrets, backup, verificação de desenvolvedor, Play App Signing; atualizar `mobile/README.md` e `.env.example`

## 3. Aviso de atualização
- [x] 3.1 `VerificadorAtualizacao` + comparador de versões em `shared/commonMain` com testes (≥ 7 cenários, `Clock` fixo, `ktor-client-mock`)
- [x] 3.2 Ligar em `AppDependencias` (`versaoInstalada`) e `RotinaApplication` (`BuildConfig.VERSION_NAME`, vazio em debug)
- [x] 3.4 Aviso persistido (versão encontrada/dispensada em `PreferenciasLocais`), reexibido dentro da janela de 24h; falha de rede não o apaga
- [x] 3.3 Banner "Nova versão disponível" com "Baixar"/"Agora não" no `Shell` + teste do estado/ViewModel

## 4. Crash reporting
- [x] 4.1 `sentry-android` em `releaseImplementation`, `auto-init=false`, init em `RotinaApplication` só em release com DSN, `sendDefaultPii=false`
- [x] 4.1b Decisão "iniciar Sentry?" em função pura `deveIniciarSentry` (commonMain) com 7 testes, usada em `IniciarSentry` release
- [ ] 4.2 Validar que `assembleRelease` com R8 funciona e que um crash de teste chega ao painel

## 5. Site e privacidade
- [x] 5.1 Link "Baixar app Android" em `LoginPage.tsx` + teste
- [x] 5.2 Seção de relatórios de falha em `PrivacidadePage.tsx` + teste em `legal.test.tsx`

## 6. Verificação
- [x] 6.1 `mvn`/`npm run test:coverage`/`./gradlew :shared:jvmTest :shared:koverVerifyJvm :androidApp:lint`; subir o piso do Kover se aumentar
- [ ] 6.2 Rodar o workflow, instalar a versão N e depois N+1 por cima (dados preservados) e ver o aviso na N
