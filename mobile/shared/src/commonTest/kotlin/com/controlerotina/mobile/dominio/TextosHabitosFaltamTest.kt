package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.HabitoDoDia
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextosHabitosFaltamTest {
    private fun pagina(n: Int, expandido: Boolean, p: Int) = paginarFaltantes(
        List(n) { HabitoDoDia(id = "$it", titulo = "H$it", cumprido = false) },
        expandido,
        p,
    )

    @Test
    fun deveMontarVerTodosComOResto() {
        assertEquals("Ver todos (20 a mais)", textoVerTodos(23))
        assertEquals("Ver todos (1 a mais)", textoVerTodos(4))
    }

    @Test
    fun verTodosNuncaFicaNegativo() {
        assertEquals("Ver todos (0 a mais)", textoVerTodos(3))
        assertEquals("Ver todos (0 a mais)", textoVerTodos(0))
    }

    @Test
    fun deveMontarIntervaloDaUltimaPaginaIncompleta() {
        assertEquals("21–23 de 23", textoIntervalo(pagina(23, true, 2)))
        assertEquals("1–10 de 23", textoIntervalo(pagina(23, true, 0)))
    }

    @Test
    fun deveMontarIntervaloVazioSemPendentes() {
        assertEquals("0–0 de 0", textoIntervalo(pagina(0, true, 0)))
    }

    @Test
    fun deveMontarContadorSemAvisoAbaixoDoLimite() {
        assertEquals("0 de 6 horários", textoContadorHorarios(0))
        assertEquals("5 de 6 horários", textoContadorHorarios(5))
    }

    @Test
    fun deveAcrescentarAvisoDeLimiteNoSextoHorario() {
        assertEquals("6 de 6 horários. Limite de 6 horários por dia", textoContadorHorarios(6))
    }

    @Test
    fun deveTraduzirResultadoDaAdicaoEmAviso() {
        assertEquals("Esse horário já existe", avisoDaAdicao(ResultadoAdicao.Duplicado))
        assertEquals("Limite de 6 horários por dia", avisoDaAdicao(ResultadoAdicao.LimiteAtingido))
        assertNull(avisoDaAdicao(ResultadoAdicao.Adicionado(listOf(HorarioHabitos(LocalTime(9, 0))))))
    }

    @Test
    fun deveExporMensagensFixasDoCartao() {
        assertEquals("Não foi possível carregar os hábitos", ERRO_CARREGAR_HABITOS)
        assertEquals("Recolher", ROTULO_RECOLHER)
    }
}
