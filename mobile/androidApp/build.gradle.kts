import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

fun propertiesOf(file: File): Properties = Properties().apply {
    if (file.isFile) file.inputStream().use(::load)
}

val localProperties = propertiesOf(rootProject.file("local.properties"))
val dotEnv = propertiesOf(rootProject.file(".env"))

// Configuração do build: -P, depois variável de ambiente (CI), depois .env. Valor vazio conta como ausente.
fun config(nome: String): String? =
    providers.gradleProperty(nome).orNull?.takeIf { it.isNotBlank() }
        ?: System.getenv(nome)?.takeIf { it.isNotBlank() }
        ?: dotEnv.getProperty(nome)?.takeIf { it.isNotBlank() }

// Ambiente da API; sem nada definido, desenvolvimento local.
val apiEnv = (config("API_ENV") ?: "local")
    .trim()
    .lowercase()
    .also { require(it == "local" || it == "prod") { "API_ENV deve ser 'local' ou 'prod', mas era '$it'" } }

// local.properties é só para o caminho do SDK: a URL em dois arquivos confunde.
require(localProperties.getProperty("API_BASE_URL") == null) {
    "API_BASE_URL não é lida de local.properties. Defina API_ENV e API_BASE_URL_LOCAL/_PROD " +
        "em mobile/.env (copie mobile/.env.example)."
}

// Precedência: -PAPI_BASE_URL, API_BASE_URL_PROD/_LOCAL (-P, env ou .env), emulador.
val apiBaseUrl = (
    config("API_BASE_URL")
        ?: config(if (apiEnv == "prod") "API_BASE_URL_PROD" else "API_BASE_URL_LOCAL")
        ?: "http://10.0.2.2:8080"
    ).trim()

// Origem do site, só para o link "Esqueci a senha". Opcional: sem ela o app usa a origem da API.
val webBaseUrl = (
    config("WEB_BASE_URL")
        ?: config(if (apiEnv == "prod") "WEB_BASE_URL_PROD" else "WEB_BASE_URL_LOCAL")
        ?: ""
    ).trim()

require(webBaseUrl.isEmpty() || webBaseUrl.matches(Regex("https?://[^\\s\"\\\\]+"))) {
    "WEB_BASE_URL deve ser uma URL HTTP(S) válida, mas era '$webBaseUrl'"
}

require(apiBaseUrl.matches(Regex("https?://[^\\s\"\\\\]+"))) {
    "API_BASE_URL deve ser uma URL HTTP(S) válida, mas era '$apiBaseUrl'"
}

if (apiEnv == "prod") {
    // Em produção a API sai pelo Nginx em 443 (docs/deploy/https-producao.md): só a origem HTTPS.
    val uri = runCatching { URI(apiBaseUrl) }.getOrNull()
    requireNotNull(uri) { "API_BASE_URL de produção não é uma URI válida: '$apiBaseUrl'" }
    require(uri.scheme == "https") { "API_BASE_URL de produção deve usar https://, mas era '$apiBaseUrl'" }
    require(uri.port == -1) { "API_BASE_URL de produção não pode ter porta: '$apiBaseUrl'" }
    require(uri.path.isNullOrEmpty()) {
        "API_BASE_URL de produção deve conter só a origem, sem caminho nem barra final: '$apiBaseUrl'"
    }
    require(uri.query == null && uri.fragment == null) {
        "API_BASE_URL de produção não pode ter query nem fragmento: '$apiBaseUrl'"
    }
}

// Release nunca sai com HTTP: cleartext só existe no debug.
val verifyReleaseApiBaseUrl = tasks.register("verifyReleaseApiBaseUrl") {
    val url = apiBaseUrl
    doLast {
        check(url.startsWith("https://")) {
            "O build release exige API_BASE_URL HTTPS, mas era '$url'. Use API_ENV=prod."
        }
    }
}
tasks.matching { it.name.startsWith("assembleRelease") || it.name.startsWith("bundleRelease") || it.name == "preReleaseBuild" }
    .configureEach { dependsOn(verifyReleaseApiBaseUrl) }

// Versão injetada pelo workflow de release (VERSION_CODE/VERSION_NAME, env ou -P); local usa 1 / 0.1.0.
val versionCodeApp = (config("VERSION_CODE") ?: "1").trim().let {
    requireNotNull(it.toIntOrNull()?.takeIf { n -> n > 0 }) { "VERSION_CODE deve ser um inteiro maior que 0, mas era '$it'" }
}
val versionNameApp = (config("VERSION_NAME") ?: "0.1.0").trim().also {
    require(it.matches(Regex("\\d+(\\.\\d+)*"))) { "VERSION_NAME deve casar com 1.2.3 (só números e pontos), mas era '$it'" }
}

// DSN do Sentry: vazio desliga o envio de crashes. Público por natureza, mas fora do repo.
val sentryDsn = (config("SENTRY_DSN") ?: "").trim()
require(sentryDsn.isEmpty() || sentryDsn.matches(Regex("https://[^\\s\"\\\\/@]+@[^\\s\"\\\\/@]+/\\d+"))) {
    "SENTRY_DSN deve ter o formato https://<chave>@<host>/<id>, mas era '$sentryDsn'"
}

// Assinatura de release: mesma precedência de config() (-P, env, .env). Nada disso entra no repositório.
val variaveisAssinatura = listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")
fun assinatura(nome: String): String? = config(nome)
val assinaturaConfigurada = variaveisAssinatura.all { assinatura(it) != null }
// Mesma resolução do signingConfig (caminho relativo é relativo a este módulo).
val arquivoKeystore = assinatura("RELEASE_STORE_FILE")?.let { file(it) }

// Sem isto o AGP geraria um APK não assinado (e instalável só como "corrompido") em silêncio.
val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    val ausentes = variaveisAssinatura.filter { assinatura(it) == null }
    val arquivo = arquivoKeystore
    doLast {
        check(ausentes.isEmpty()) {
            "Assinatura de release incompleta. Defina (-P, env ou .env): ${ausentes.joinToString()}. " +
                "Veja docs/deploy/android-release.md."
        }
        check(arquivo!!.isFile) { "RELEASE_STORE_FILE não existe: '$arquivo'" }
    }
}
tasks.matching { it.name.startsWith("assembleRelease") || it.name.startsWith("bundleRelease") || it.name == "preReleaseBuild" }
    .configureEach { dependsOn(verifyReleaseSigning) }

android {
    namespace = "com.controlerotina.mobile.android"
    compileSdk {
        // 37.1: o Compose 1.13 exige (checkReleaseAarMetadata); o debug não checa.
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.controlerotina.mobile"
        minSdk = 26
        targetSdk = 37
        versionCode = versionCodeApp
        versionName = versionNameApp
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "WEB_BASE_URL", "\"$webBaseUrl\"")
        buildConfigField("String", "SENTRY_DSN", "\"$sentryDsn\"")
        buildConfigField("String", "API_ENV", "\"$apiEnv\"")
    }

    signingConfigs {
        if (assinaturaConfigurada) {
            create("release") {
                storeFile = arquivoKeystore
                storePassword = assinatura("RELEASE_STORE_PASSWORD")
                keyAlias = assinatura("RELEASE_KEY_ALIAS")
                keyPassword = assinatura("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            if (assinaturaConfigurada) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    releaseImplementation(libs.sentry.android)
    debugImplementation(libs.compose.ui.tooling)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.core)
}
