package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.TipoHabito
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class RegrasMetricaTest {
    @Test
    fun xpEZeroSemValorESobeAteOTeto() {
        assertEquals(0, xpMetricaDia(0, 20))
        assertEquals(5, xpMetricaDia(10, 20))
        assertEquals(10, xpMetricaDia(20, 20))
        assertEquals(10, xpMetricaDia(25, 20))
    }

    @Test
    fun xpTemMinimoDeUmEArredondaMeioParaCima() {
        assertEquals(1, xpMetricaDia(1, 100))
        assertEquals(1, xpMetricaDia(1, 20)) // 0,5 -> 1
        assertEquals(10, xpMetricaDia(1, 1))
    }

    @Test
    fun xpDeMetaOuValorInvalidoEZero() {
        assertEquals(0, xpMetricaDia(5, 0))
        assertEquals(0, xpMetricaDia(-3, 20))
    }

    @Test
    fun estadoERotuloDistinguemParcialMetaBatidaESuperou() {
        assertEquals(EstadoMetrica.VAZIO, estadoMetrica(0, 20))
        assertEquals("", rotuloEstadoMetrica(0, 20))
        assertEquals("Parcial", rotuloEstadoMetrica(12, 20))
        assertEquals("Meta batida", rotuloEstadoMetrica(20, 20))
        assertEquals("Superou +5", rotuloEstadoMetrica(25, 20))
    }

    @Test
    fun barraLimitadaDeZeroACem() {
        assertEquals(0.6f, fracaoMetrica(12, 20))
        assertEquals(1f, fracaoMetrica(25, 20))
        assertEquals(0f, fracaoMetrica(-1, 20))
        assertEquals(0f, fracaoMetrica(5, 0))
    }

    @Test
    fun valorExatoAceitaSoInteiroAPartirDeZero() {
        assertEquals(25, interpretarValorExato("25"))
        assertEquals(0, interpretarValorExato(" 0 "))
        assertNull(interpretarValorExato(""))
        assertNull(interpretarValorExato("-1"))
        assertNull(interpretarValorExato("2,5"))
        assertNull(interpretarValorExato("abc"))
        assertNull(interpretarValorExato("99999999999"))
    }

    @Test
    fun habitoDeMetricaNuncaOfereceIniciarNemConcluir() {
        val metrica = HabitoDoDia(id = "h", titulo = "Ler", tipo = TipoHabito.METRICA, metaDiaria = 20, valor = 0)
        assertFalse(podeAgirNoHabito(metrica))
        assertFalse(podeAgirNoHabito(metrica.copy(cumprido = true)))
    }
}
