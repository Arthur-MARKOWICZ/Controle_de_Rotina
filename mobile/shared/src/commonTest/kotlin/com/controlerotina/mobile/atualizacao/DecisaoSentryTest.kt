package com.controlerotina.mobile.atualizacao

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DecisaoSentryTest {
    private val dsn = "https://chave@o1.ingest.sentry.io/1"

    @Test
    fun deveIniciarEmReleaseComDsn() = assertTrue(deveIniciarSentry(debug = false, dsn = dsn))

    @Test
    fun deveIniciarComDsnComEspacosAoRedor() = assertTrue(deveIniciarSentry(debug = false, dsn = "  $dsn  "))

    @Test
    fun naoDeveIniciarEmDebugMesmoComDsn() = assertFalse(deveIniciarSentry(debug = true, dsn = dsn))

    @Test
    fun naoDeveIniciarComDsnNulo() = assertFalse(deveIniciarSentry(debug = false, dsn = null))

    @Test
    fun naoDeveIniciarComDsnVazio() = assertFalse(deveIniciarSentry(debug = false, dsn = ""))

    @Test
    fun naoDeveIniciarComDsnSoComEspacos() = assertFalse(deveIniciarSentry(debug = false, dsn = "   \t\n"))

    @Test
    fun naoDeveIniciarEmDebugSemDsn() = assertFalse(deveIniciarSentry(debug = true, dsn = ""))
}
