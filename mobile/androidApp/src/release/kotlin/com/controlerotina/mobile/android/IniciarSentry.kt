package com.controlerotina.mobile.android

import android.app.Application
import com.controlerotina.mobile.atualizacao.deveIniciarSentry
import io.sentry.android.core.SentryAndroid

/** Crashes do APK release; sem DSN no build não faz nada e nada é enviado. */
fun iniciarSentry(app: Application) {
    if (!deveIniciarSentry(BuildConfig.DEBUG, BuildConfig.SENTRY_DSN)) return
    // Relatório de falha nunca pode ser a causa de uma falha (ex.: DSN inválido).
    try {
        SentryAndroid.init(app) { o ->
            o.dsn = BuildConfig.SENTRY_DSN
            o.release = BuildConfig.VERSION_NAME
            o.environment = BuildConfig.API_ENV
            o.isSendDefaultPii = false
        }
    } catch (_: Throwable) {
    }
}
