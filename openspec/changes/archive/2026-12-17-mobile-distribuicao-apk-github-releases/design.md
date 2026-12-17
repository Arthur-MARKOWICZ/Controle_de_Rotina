# Design

## Context

- `androidApp/build.gradle.kts`: `release` com minify/shrink e `verifyReleaseApiBaseUrl`, sem `signingConfig`; `versionCode = 1`, `versionName = "0.1.0"` fixos. `AndroidManifest` já tem `INTERNET`.
- `mobile.yml` só roda testes/lint e `assembleDebug`. Não há workflow de release.
- `shared/commonMain` guarda lógica e UI (Ktor, `PreferenciasLocais` para chave/valor, `AppDependencias` como DI manual, `App.kt`/`Shell.kt`). Testes em `commonTest` rodam na JVM com `ktor-client-mock`.
- Não existe Sentry em nenhum lugar do repositório (a "PRD-005 web" da issue ainda não existe aqui).

## Decisões

**D1 — Assinatura por propriedades, falhando alto.** `signingConfigs.release` lê `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` por `-P`, variável de ambiente ou `.env`, nessa ordem (vazio conta como ausente), a mesma regra de todas as chaves do build; `RELEASE_STORE_FILE` é resolvido igual no `signingConfig` e no `check`. Um `check` encadeado às tarefas `assembleRelease*/bundleRelease*` (mesmo padrão de `verifyReleaseApiBaseUrl`) falha listando o que falta; sem ele o AGP geraria APK não assinado. Debug não é afetado.

**D2 — Versão por `-P`.** `VERSION_CODE` e `VERSION_NAME` via a mesma precedência (-P, env, `.env`), padrão `1`/`0.1.0`, validados com `require` (inteiro > 0; `versionName` casando `\d+(\.\d+)*`). O workflow passa `github.run_number` e a tag sem `v`.

**D3 — Workflow.** `android-release.yml` em `workflow_dispatch` (input `versao`) ou tag `v*`. Passos: checkout, Java 25 (igual ao `mobile.yml`), decodificar `ANDROID_KEYSTORE_BASE64` para `$RUNNER_TEMP`, `:shared:jvmTest` + `:androidApp:assembleRelease` com `API_ENV=prod` e `API_BASE_URL_PROD` (secret/variable, já que `mobile/.env` não existe no CI) passados só como variáveis de ambiente do passo de build (segredos fora do `env` do job; o Gradle lê -P, ambiente e `.env`, nessa ordem, para todas as chaves, inclusive `RELEASE_*` e `API_ENV`); falha cedo se o release `v<versão>` já existe, renomear para `rotina.apk`, `gh release create --generate-notes`. `permissions: contents: write` só neste workflow; actions fixadas por SHA como nos existentes. Em `workflow_dispatch` a tag é criada a partir do input.

**D4 — Verificação do APK no CI.** `apksigner verify` + conferir `versionCode` com `aapt2 dump badging` antes de publicar, para cobrir o critério "APK assinado com versionCode maior".

**D5 — Aviso de atualização em `shared/commonMain`.** `VerificadorAtualizacao(http engine, preferencias, clock, versaoInstalada)`: lê `ultima_checagem_atualizacao` (epoch ms) em `PreferenciasLocais`; se < 24 h (relógio no passado conta como janela vencida), não consulta; grava o instante **antes** da requisição (falha também conta); `GET` com timeout curto, `Accept: application/vnd.github+json`; parse com `Json { ignoreUnknownKeys }` dentro de try/catch (relança `CancellationException`); `comparar` de versões por partes inteiras, com `v` opcional, `null` para tag não numérica. A versão encontrada e a dispensada são persistidas em `PreferenciasLocais`: o aviso é reexibido nas aberturas dentro da janela de 24 h, falha de rede não o apaga, e "Agora não" grava a versão dispensada (só reaparece versão estritamente mais nova). Expõe `StateFlow<NovaVersao?>`; um `Banner` em `Shell.kt` com botão "Baixar" (abre a URL via `LocalUriHandler`) e "Agora não". Como é GitHub público e não a API do app, usa um `HttpClient` próprio sem token (nunca enviar o token de sessão ao GitHub). `AppDependencias` ganha parâmetros `versaoInstalada: String` (vazio desliga, usado em debug e testes) e inicia a checagem uma vez no primeiro `App`. O build passa `BuildConfig.VERSION_NAME` e `BuildConfig.DEBUG` decide.

**D6 — Sentry.** `io.sentry:sentry-android` só em `releaseImplementation`; init manual em `RotinaApplication.onCreate` (desliga o auto-init com `io.sentry.auto-init=false` no manifesto) quando `!DEBUG` e `BuildConfig.SENTRY_DSN` não vazio. DSN vem de `-P`, variável de ambiente ou `.env` (nessa ordem, como a URL da API) e do secret no CI, com formato `https://<chave>@<host>/<id>` validado no build; o init é envolvido em try/catch(Throwable) para um DSN inválido nunca derrubar o app; `environment` do Sentry é `BuildConfig.API_ENV` (`prod`/`local`); DSN é público por natureza, mas fica fora do repo para não misturar ambientes. Regras do R8 só se o build release quebrar. Escolhido Sentry (não Crashlytics) porque não exige conta Google/Firebase nem `google-services.json` e unifica com a web; **assunção** a confirmar com o dono antes do apply (alternativa: Crashlytics).

**D7 — Link no site.** `<a href=".../releases/latest/download/rotina.apk">Baixar app Android</a>` em `LoginPage.tsx`, junto dos links existentes; sem proxy (link externo). Política de privacidade ganha a seção "Relatórios de falha do app Android".

## Riscos

- **Perder a chave = ninguém atualiza.** Documentar backup em `docs/deploy/android-release.md`; gerar uma vez com `keytool` (RSA 4096, validade 10000 dias).
- **Verificação de desenvolvedor do Android** para apps fora da Play: confirmar a regra no Android Developer Console antes de distribuir; pode exigir cadastro. Não bloqueia o código, bloqueia o lançamento.
- **Rate limit da API do GitHub** (60/h por IP sem token): 1×/dia por aparelho é suficiente; 403 vira silêncio.
- **Cleartext/HTTPS:** a URL do GitHub é HTTPS; nada muda em `network_security_config`.
- **Play Store no futuro:** usar a mesma chave no Play App Signing ("usar minha própria chave").

## Testes (regra 1+3+3)

Verificador: feliz, nova versão, comparação `0.10 > 0.9`, igual/menor, 24 h (Clock fixo), falha também conta, 403, 404, timeout, HTML, JSON malformado, `{}`, tag `nightly`. Gradle: validação de versão testada por `./gradlew` manual no CI. Web: teste do link em `LoginPage.test.tsx` e do texto em `legal.test.tsx`.

## Dívidas conhecidas

- **Mapping do R8:** não há upload do `mapping.txt` ao Sentry; crashes do release saem ofuscados até configurar o plugin Gradle do Sentry (ou subir o mapping).
- **Checagem de atualização uma vez por processo:** roda na primeira composição do `App`; um processo longevo não rechecaria ao passar das 24 h.
