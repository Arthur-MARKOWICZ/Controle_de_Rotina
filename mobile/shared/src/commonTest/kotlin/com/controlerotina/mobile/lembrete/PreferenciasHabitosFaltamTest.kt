package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.HorarioHabitos
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PreferenciasHabitosFaltamTest {
    private val memoria = PreferenciasEmMemoria()
    private val prefs = PreferenciasHabitosFaltam(memoria)

    @Test
    fun deveFazerRoundTripDeHorariosEGeral() = runTest {
        val lista = listOf(HorarioHabitos(LocalTime(12, 0)), HorarioHabitos(LocalTime(21, 30), false))
        prefs.salvarHorarios(lista)
        prefs.salvarLigado(true)
        assertEquals(lista, prefs.horarios())
        assertTrue(prefs.ligado())
    }

    @Test
    fun deveComecarDesligadoESemHorarios() = runTest {
        assertFalse(prefs.ligado())
        assertTrue(prefs.horarios().isEmpty())
    }

    @Test
    fun deveDescartarItensInvalidosEManterOsDemais() = runTest {
        memoria.salvar("lembrete.habitos.horarios", "25:00|1,12:00|1,abc,18:00|x,09:5|1,21:00|0")
        assertEquals(listOf(LocalTime(12, 0), LocalTime(21, 0)), prefs.horarios().map { it.hora })
    }

    @Test
    fun listaCorrompidaDeveVirarVaziaSemExcecao() = runTest {
        memoria.salvar("lembrete.habitos.horarios", "|||,,,{lixo}")
        assertTrue(prefs.horarios().isEmpty())
    }

    @Test
    fun deveDescartarDuplicadosOrdenarECortarEmSeis() = runTest {
        memoria.salvar("lembrete.habitos.horarios", "12:00|1,12:00|0,23:00|1,01:00|1,02:00|1,03:00|1,04:00|1,05:00|1")
        val r = prefs.horarios()
        assertEquals(6, r.size)
        assertEquals(LocalTime(1, 0), r.first().hora)
        assertTrue(r.single { it.hora == LocalTime(12, 0) }.ligado)
    }

    @Test
    fun ultimoDiaDeveSerIndependenteEntreHorarios() = runTest {
        prefs.marcarDisparo(LocalTime(12, 0), LocalDate(2026, 11, 13))
        assertEquals("2026-11-13", prefs.ultimoDia(LocalTime(12, 0)))
        assertNull(prefs.ultimoDia(LocalTime(18, 0)))
    }

    @Test
    fun esquecerDisparoDeveApagarSoOHorarioPedido() = runTest {
        prefs.marcarDisparo(LocalTime(12, 0), LocalDate(2026, 11, 13))
        prefs.marcarDisparo(LocalTime(18, 0), LocalDate(2026, 11, 13))
        prefs.esquecerDisparo(LocalTime(12, 0))
        assertNull(memoria.ler("lembrete.habitos.ultimoDia.1200"))
        assertEquals("2026-11-13", prefs.ultimoDia(LocalTime(18, 0)))
    }
}
