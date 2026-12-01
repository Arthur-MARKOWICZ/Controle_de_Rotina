package com.controlerotina.mobile.estado

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConclusoesTest {
    private val c = Conclusoes()

    @Test
    fun deveRegistrarIdComGanhoESinalAoConfirmar() {
        assertTrue(c.registrar("a", 25))
        assertEquals(setOf("a"), c.estado.value.ids)
        assertEquals(mapOf("a" to 25), c.estado.value.ganhos)
        assertEquals(1, c.estado.value.sinais)
    }

    @Test
    fun deveEncerrarERemoverIdEGanhoQuandoAnimacaoTermina() {
        c.registrar("a", 25)
        assertTrue(c.encerrar("a"))
        assertTrue(c.estado.value.ids.isEmpty())
        assertTrue(c.estado.value.ganhos.isEmpty())
    }

    @Test
    fun naoDeveRegistrarNemEmitirSinalDuasVezesParaMesmoId() {
        c.registrar("a", 10)
        assertFalse(c.registrar("a", 99))
        assertEquals(1, c.estado.value.sinais)
        assertEquals(mapOf("a" to 10), c.estado.value.ganhos)
    }

    @Test
    fun naoDeveGuardarGanhoQuandoXpZeroOuNulo() {
        c.registrar("a", 0)
        c.registrar("b", null)
        assertEquals(setOf("a", "b"), c.estado.value.ids)
        assertTrue(c.estado.value.ganhos.isEmpty())
    }

    @Test
    fun naoDeveAlterarEstadoAoEncerrarIdQueNaoEstavaConcluindo() {
        c.registrar("a", 5)
        assertFalse(c.encerrar("x"))
        assertEquals(setOf("a"), c.estado.value.ids)
        assertEquals(1, c.estado.value.sinais)
    }

    @Test
    fun naoDeveEncerrarDuasVezesOMesmoId() {
        c.registrar("a", 5)
        assertTrue(c.encerrar("a"))
        assertFalse(c.encerrar("a"))
    }

    @Test
    fun deveLimparTudoMasPreservarContagemDeSinais() {
        c.registrar("a", 5)
        c.limpar()
        assertTrue(c.estado.value.ids.isEmpty())
        assertTrue(c.estado.value.ganhos.isEmpty())
        assertFalse(c.concluindo("a"))
        // O sinal é monotônico: a tela compara com o valor que já viu.
        assertEquals(1, c.estado.value.sinais)
    }

    @Test
    fun deveRegistrarDeNovoDepoisDeEncerrar() {
        c.registrar("a", 5)
        c.encerrar("a")
        assertTrue(c.registrar("a", 7))
        assertEquals(2, c.estado.value.sinais)
    }
}
