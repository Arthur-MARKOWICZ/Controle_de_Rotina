package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.MetricaDia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EfeitoLancamentoTest {
    private fun r(estado: EstadoMetrica, xp: Int, anterior: Int) =
        MetricaDia(habitoId = "m", data = "2026-01-01", estado = estado, xpDoDia = xp, xpAnterior = anterior)

    @Test
    fun deveMostrarChipComAVariacaoQuandoOXpSobe() {
        val e = efeitoDoLancamento(EstadoMetrica.PARCIAL, r(EstadoMetrica.PARCIAL, 8, 5))
        assertEquals(3, e.chipXp)
        assertFalse(e.celebrar)
    }

    @Test
    fun deveCelebrarAoCruzarAMetaVindoDeParcialOuVazio() {
        assertTrue(efeitoDoLancamento(EstadoMetrica.PARCIAL, r(EstadoMetrica.COMPLETO, 10, 9)).celebrar)
        assertTrue(efeitoDoLancamento(EstadoMetrica.VAZIO, r(EstadoMetrica.COMPLETO, 10, 0)).celebrar)
        assertTrue(efeitoDoLancamento(null, r(EstadoMetrica.COMPLETO, 10, 0)).celebrar)
    }

    @Test
    fun naoDeveCelebrarNemMostrarChipQuandoContinuaAcimaDaMetaSemMudarOXp() {
        val e = efeitoDoLancamento(EstadoMetrica.COMPLETO, r(EstadoMetrica.COMPLETO, 10, 10))
        assertNull(e.chipXp)
        assertFalse(e.celebrar)
        assertTrue(e.vazio)
    }

    @Test
    fun naoDeveMostrarChipAoDesfazerComXpCaindo() {
        val e = efeitoDoLancamento(EstadoMetrica.COMPLETO, r(EstadoMetrica.PARCIAL, 9, 10))
        assertTrue(e.vazio)
    }

    @Test
    fun naoDeveCelebrarAoVoltarParaEstadoMenor() {
        assertFalse(efeitoDoLancamento(EstadoMetrica.COMPLETO, r(EstadoMetrica.PARCIAL, 9, 10)).celebrar)
        assertFalse(efeitoDoLancamento(EstadoMetrica.PARCIAL, r(EstadoMetrica.VAZIO, 0, 5)).celebrar)
    }

    @Test
    fun naoDeveCelebrarQuandoRespostaNaoECompleto() {
        assertFalse(efeitoDoLancamento(EstadoMetrica.VAZIO, r(EstadoMetrica.PARCIAL, 3, 0)).celebrar)
    }

    @Test
    fun deveMostrarChipEcelebrarJuntosAoCruzarComGanhoDeXp() {
        val e = efeitoDoLancamento(EstadoMetrica.PARCIAL, r(EstadoMetrica.COMPLETO, 10, 6))
        assertEquals(4, e.chipXp)
        assertTrue(e.celebrar)
    }

    @Test
    fun deveDetectarSubidaDeNivelSoComNivelAnteriorConhecido() {
        assertTrue(subiuDeNivel(2, 3))
        assertFalse(subiuDeNivel(3, 3))
        assertFalse(subiuDeNivel(3, 2))
        assertFalse(subiuDeNivel(null, 3))
        assertFalse(subiuDeNivel(2, null))
    }
}
