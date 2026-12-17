package com.controlerotina.mobile.atualizacao

/** Sentry só inicia em build não-debug e com DSN preenchido (vazio/em branco = desligado). */
fun deveIniciarSentry(debug: Boolean, dsn: String?): Boolean = !debug && !dsn.isNullOrBlank()
