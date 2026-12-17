package com.controlerotina.mobile.android

import android.app.Application

/** Debug nunca inicia o Sentry (a dependência só existe no release). */
@Suppress("UNUSED_PARAMETER")
fun iniciarSentry(app: Application) = Unit
