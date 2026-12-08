package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.HabitoDoDia
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HabitosFaltamTest {
    private fun h(i: Int, cumprido: Boolean = false, valor: Int? = null) =
        HabitoDoDia(id = "h$i", titulo = nomes.getOrElse(i) { "Hábito $i" }, cumprido = cumprido, valor = valor)

    private val nomes = listOf("Ler", "Treinar", "Meditar", "Água")
    private val doze = LocalTime(12, 0)

    private fun lista(vararg horas: Int) = horas.map { HorarioHabitos(LocalTime(it, 0)) }

    // ---- horários ----

    @Test
    fun deveAdicionarEOrdenarHorario() {
        val r = adicionarHorario(lista(12, 21), LocalTime(18, 0)) as ResultadoAdicao.Adicionado
        assertEquals(listOf(12, 18, 21), r.lista.map { it.hora.hour })
        assertTrue(r.lista.all { it.ligado })
    }

    @Test
    fun deveAdicionarEmListaVazia() {
        val r = adicionarHorario(emptyList(), LocalTime(8, 0)) as ResultadoAdicao.Adicionado
        assertEquals(1, r.lista.size)
    }

    @Test
    fun naoDeveAdicionarHorarioDuplicado() {
        assertEquals(ResultadoAdicao.Duplicado, adicionarHorario(lista(12), doze))
    }

    @Test
    fun naoDeveAdicionarOSetimoHorario() {
        assertEquals(ResultadoAdicao.LimiteAtingido, adicionarHorario(lista(8, 9, 10, 11, 12, 13), LocalTime(14, 0)))
    }

    @Test
    fun duplicadoNoLimiteDeveSerDuplicado() {
        assertEquals(ResultadoAdicao.Duplicado, adicionarHorario(lista(8, 9, 10, 11, 12, 13), LocalTime(8, 0)))
    }

    @Test
    fun removerInexistenteNaoDeveMudarALista() {
        val l = lista(12, 18)
        assertEquals(l, removerHorario(l, LocalTime(9, 0)))
        assertEquals(lista(18), removerHorario(l, doze))
    }

    @Test
    fun alternarDeveMudarSoOHorarioPedido() {
        val r = alternarHorario(lista(12, 18), LocalTime(18, 0), false)
        assertTrue(r[0].ligado)
        assertFalse(r[1].ligado)
    }

    // ---- texto ----

    @Test
    fun deveMontarTextoComTresPendentes() {
        val n = montarFaltamHoje(listOf(h(0), h(1), h(2)), doze)!!
        assertEquals("Faltam 3 hábitos hoje: Ler, Treinar e mais 1", n.texto)
        assertEquals("Hábitos de hoje", n.titulo)
        assertEquals(DestinoLembrete.HABITOS, n.destino)
        assertNull(n.tipo)
        assertEquals(10720, n.id)
    }

    @Test
    fun deveMontarTextoComDoisEUmPendente() {
        assertEquals("Faltam 2 hábitos hoje: Ler e Treinar", montarFaltamHoje(listOf(h(0), h(1)), doze)!!.texto)
        assertEquals("Falta 1 hábito hoje: Ler", montarFaltamHoje(listOf(h(0)), doze)!!.texto)
    }

    @Test
    fun naoDeveAvisarComTudoCumpridoOuListaVazia() {
        assertNull(montarFaltamHoje(listOf(h(0, cumprido = true), h(1, cumprido = true)), doze))
        assertNull(montarFaltamHoje(emptyList(), doze))
    }

    @Test
    fun metricaParcialDeveContarComoPendente() {
        assertEquals("Falta 1 hábito hoje: Ler", montarFaltamHoje(listOf(h(0, valor = 3), h(1, cumprido = true)), doze)!!.texto)
    }

    @Test
    fun deveContarDezPendentesComMaisOito() {
        assertEquals("Faltam 10 hábitos hoje: Ler, Treinar e mais 8", montarFaltamHoje((0 until 10).map { h(it) }, doze)!!.texto)
    }

    // ---- paginação ----

    private fun pend(n: Int) = (0 until n).map { h(it) }

    @Test
    fun recolhidoDeveMostrarTres() {
        val p = paginarFaltantes(pend(23), expandido = false, pagina = 5)
        assertEquals(3, p.itens.size)
        assertEquals(23, p.total)
        assertFalse(p.temProxima)
    }

    @Test
    fun expandidoDevePaginarDeDezEmDez() {
        val l = pend(23)
        val p0 = paginarFaltantes(l, true, 0)
        assertEquals(Triple(1, 10, 10), Triple(p0.inicio, p0.fim, p0.itens.size))
        assertFalse(p0.temAnterior)
        assertTrue(p0.temProxima)
        val p1 = paginarFaltantes(l, true, 1)
        assertEquals(Triple(11, 20, 10), Triple(p1.inicio, p1.fim, p1.itens.size))
        val p2 = paginarFaltantes(l, true, 2)
        assertEquals(Triple(21, 23, 3), Triple(p2.inicio, p2.fim, p2.itens.size))
        assertTrue(p2.temAnterior)
        assertFalse(p2.temProxima)
    }

    @Test
    fun exatamenteDezDeveSerUmaPagina() {
        val p = paginarFaltantes(pend(10), true, 0)
        assertEquals(10, p.fim)
        assertFalse(p.temAnterior)
        assertFalse(p.temProxima)
    }

    @Test
    fun listaVaziaDeveDevolverPaginaVazia() {
        val p = paginarFaltantes(emptyList(), true, 0)
        assertTrue(p.itens.isEmpty())
        assertEquals(0, p.inicio)
        assertEquals(0, p.total)
        assertTrue(paginarFaltantes(emptyList(), false, 0).itens.isEmpty())
    }

    @Test
    fun paginaForaDoIntervaloDeveSerAjustada() {
        assertEquals(0, paginarFaltantes(pend(23), true, -4).pagina)
        assertEquals(2, paginarFaltantes(pend(23), true, 9).pagina)
        assertEquals(1, paginarFaltantes(pend(19), true, 2).pagina)
    }
}
