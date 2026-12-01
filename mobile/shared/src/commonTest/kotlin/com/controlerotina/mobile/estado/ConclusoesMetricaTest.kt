package com.controlerotina.mobile.estado

import com.controlerotina.mobile.dominio.EfeitoLancamento
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConclusoesMetricaTest {
    private val c = Conclusoes()

    @Test
    fun deveGuardarEfeitoESubirSinalSoQuandoCelebra() {
        c.registrarMetrica("a", EfeitoLancamento(3, false))
        assertEquals(0, c.estado.value.sinais)
        c.registrarMetrica("a", EfeitoLancamento(2, true))
        assertEquals(1, c.estado.value.sinais)
        assertEquals(2, c.estado.value.metricas["a"]?.seq)
    }

    @Test
    fun naoDeveRegistrarEfeitoVazio() {
        c.registrarMetrica("a", EfeitoLancamento(null, false))
        assertTrue(c.estado.value.metricas.isEmpty())
        assertEquals(0, c.estado.value.sinais)
    }

    @Test
    fun limparRemoveEfeitosPendentes() {
        c.registrarMetrica("a", EfeitoLancamento(1, false))
        c.limpar()
        assertTrue(c.estado.value.metricas.isEmpty())
    }

    @Test
    fun encerrarComSeqDesconhecidoNaoMudaNada() {
        c.registrarMetrica("a", EfeitoLancamento(1, false))
        c.encerrarMetrica("a", 99)
        c.encerrarMetrica("b", 1)
        assertEquals(1, c.estado.value.metricas.size)
    }
}
