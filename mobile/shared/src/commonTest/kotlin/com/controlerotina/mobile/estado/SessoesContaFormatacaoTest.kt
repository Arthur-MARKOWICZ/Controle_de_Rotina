package com.controlerotina.mobile.estado

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessoesContaFormatacaoTest {
    @Test
    fun nomeAusenteViraDispositivoNaoIdentificado() {
        assertEquals("Dispositivo não identificado", nomeDispositivoSessao(null))
        assertEquals("App Android", nomeDispositivoSessao("App Android"))
    }

    @Test
    fun renovacaoRecenteUsaMenosDe15Min() {
        val agora = kotlin.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilliseconds()
        assertEquals(
            "Última renovação: há menos de 15 min",
            textoUltimaRenovacaoSessao("2026-12-30T11:54:00Z", agora),
        )
    }

    @Test
    fun renovacaoEmMinutosEHoras() {
        val agora = kotlin.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilliseconds()
        assertEquals("Última renovação: há 32 min", textoUltimaRenovacaoSessao("2026-12-30T11:28:00Z", agora))
        assertEquals("Última renovação: há 3 h", textoUltimaRenovacaoSessao("2026-12-30T09:00:00Z", agora))
    }

    @Test
    fun semRegistroEDataAntiga() {
        val agora = kotlin.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilliseconds()
        assertEquals("Última renovação: não registrada", textoUltimaRenovacaoSessao(null, agora))
        assertTrue(textoUltimaRenovacaoSessao("2026-12-28T12:00:00Z", agora).startsWith("Última renovação: "))
    }

    @Test
    fun mensagemDeTodasUsaSingular() {
        assertTrue(mensagemEncerrarTodasSessoes(1).startsWith("A outra sessão será encerrada."))
        assertTrue(mensagemEncerrarTodasSessoes(3).contains("As outras 3 sessões"))
    }

    @Test
    fun entrouEmTemPrefixo() {
        assertTrue(textoEntrouEmSessao("2026-12-12T11:14:00Z").startsWith("Entrou em "))
    }

    @Test
    fun isoInvalidoNaoQuebra() {
        assertEquals("Entrou em iso-ruim", textoEntrouEmSessao("iso-ruim"))
        val agora = 0L
        assertEquals("Última renovação: não registrada", textoUltimaRenovacaoSessao("iso-ruim", agora))
    }
}
