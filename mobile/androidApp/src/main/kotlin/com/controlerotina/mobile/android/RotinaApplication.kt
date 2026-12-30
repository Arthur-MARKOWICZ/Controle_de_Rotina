package com.controlerotina.mobile.android

import android.app.Application
import com.controlerotina.mobile.AppDependencias
import io.ktor.client.engine.okhttp.OkHttp

class RotinaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        iniciarSentry(this)
    }

    /** Preenchida pela [MainActivity] enquanto ela existe (diálogo de permissão). */
    val permissaoNotificacao: PermissaoAndroid by lazy { PermissaoAndroid(this) }

    /** Preenchido pela [MainActivity] (seletor de arquivo do export LGPD). */
    val salvadorArquivo: SalvadorArquivoAndroid by lazy { SalvadorArquivoAndroid(this) }

    /** Grafo único do processo: view-models sobrevivem à rotação de tela e o worker de lembrete reusa a sessão. */
    val deps: AppDependencias by lazy {
        AppDependencias(
            engine = OkHttp.create(),
            baseUrl = BuildConfig.API_BASE_URL,
            webBaseUrl = BuildConfig.WEB_BASE_URL,
            versaoInstalada = if (BuildConfig.DEBUG) "" else BuildConfig.VERSION_NAME,
            versaoCliente = BuildConfig.VERSION_NAME.ifBlank { "debug" },
            tokenStore = KeystoreTokenStore(this),
            preferencias = DataStorePreferencias(this),
            notificador = NotificadorAndroid(this),
            agendador = AgendadorWorkManager(this),
            agendadorHabitos = AgendadorHabitosWorkManager(this),
            agendadorAvisos = AgendadorAlarmeHabitos(this),
            permissao = permissaoNotificacao,
            salvadorArquivo = salvadorArquivo,
        )
    }
}
