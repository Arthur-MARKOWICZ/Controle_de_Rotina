# Release do app Android (APK no GitHub Releases)

O APK é assinado com **uma chave fixa**: o Android só instala a versão N+1 por cima da N (sem perder dados) se a assinatura for a mesma. **Perdeu a chave, ninguém atualiza** (só reinstalando). Faça backup antes do primeiro release.

## 1. Gerar a chave (uma vez)

```bash
keytool -genkeypair -v -keystore rotina-release.jks -alias rotina \
  -keyalg RSA -keysize 4096 -validity 10000
```

Guarde o `.jks` e as senhas em um gerenciador de senhas e em um segundo lugar (backup offline). Nunca commite o arquivo.

## 2. Secrets do repositório (Settings > Secrets and variables > Actions)

| Nome | Conteúdo |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 rotina-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | senha do keystore |
| `ANDROID_KEY_ALIAS` | `rotina` |
| `ANDROID_KEY_PASSWORD` | senha da chave |
| `API_BASE_URL_PROD` (variable ou secret) | origem HTTPS da API, ex.: `https://rotina.exemplo.com` |
| `SENTRY_DSN` (opcional) | DSN do projeto Sentry; vazio = sem relatório de falhas |

## 3. Publicar

- Tag: `git tag v0.2.0 && git push origin v0.2.0`, ou
- Actions > "Android — release do APK" > Run workflow, informando a versão (`0.2.0`).

O workflow roda os testes, gera o APK com `versionCode = run_number` e `versionName` = versão, confere assinatura (`apksigner verify`) e `versionCode`, e cria o release `v<versão>` com `rotina.apk`. Sem os secrets, ou se o release `v<versão>` já existir, ele falha antes de publicar. O link `releases/latest/download/rotina.apk` sempre aponta para o último.

## 4. Build local assinado

```bash
cd mobile
RELEASE_STORE_FILE=/caminho/rotina-release.jks RELEASE_STORE_PASSWORD=... \
RELEASE_KEY_ALIAS=rotina RELEASE_KEY_PASSWORD=... \
API_ENV=prod API_BASE_URL_PROD=https://rotina.exemplo.com VERSION_CODE=2 VERSION_NAME=0.2.0 \
./gradlew :androidApp:assembleRelease --no-configuration-cache
```

Todas as chaves (`API_ENV`, `API_BASE_URL_PROD`, `SENTRY_DSN`, `VERSION_*`, `RELEASE_*`) aceitam `-P`, variável de ambiente ou `mobile/.env`, nessa ordem (vazio conta como ausente). O workflow usa só variáveis de ambiente.

O `SENTRY_DSN` deve ter o formato `https://<chave>@<host>/<id>`. Sem as quatro variáveis `RELEASE_*`, `assembleRelease` falha dizendo quais faltam (nunca cai para a chave de debug). O debug não precisa delas.

## 5. Avisos

- **Verificação de desenvolvedor do Android:** para apps instalados fora da Play Store, confirme no Android Developer Console se é preciso cadastrar o app/chave antes de distribuir. Isso bloqueia o lançamento, não o build.
- **Play Store no futuro:** use esta mesma chave no Play App Signing ("usar minha própria chave"), para os APKs já instalados continuarem atualizando.
- **Crash reporting:** crie o projeto no Sentry (Android) e coloque o DSN em `SENTRY_DSN`. O app só envia relatórios no release com DSN (environment `prod` quando `API_ENV=prod`, senão `local`), sem dados pessoais (`sendDefaultPii=false`).
- **Aviso de atualização:** o app consulta a API pública do GitHub no máximo 1x/24 h e mostra "Nova versão disponível". O aviso fica guardado e volta nas aberturas seguintes até o app ser atualizado; "Agora não" o oculta, e ele só reaparece quando sair uma versão estritamente mais nova (a dispensa persiste entre aberturas). Isso expõe ao GitHub o IP e a versão instalada; a política de privacidade cita isso.
