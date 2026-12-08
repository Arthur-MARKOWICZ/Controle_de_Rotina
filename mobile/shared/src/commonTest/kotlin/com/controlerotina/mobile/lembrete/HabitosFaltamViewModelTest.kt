package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.dominio.HorarioHabitos
import com.controlerotina.mobile.dominio.ResultadoAdicao
import com.controlerotina.mobile.estado.FakeRotinaApi
import com.controlerotina.mobile.estado.erroHttp
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class HabitosFaltamViewModelTest {
    private val memoria = PreferenciasEmMemoria()
    private val habitosPrefs = PreferenciasHabitosFaltam(memoria)
    private val api = FakeRotinaApi()
    private val agendadorHabitos = FakeAgendadorHabitos()
    private val permissao = FakePermissao(concedida = true)

    // 13/11/2026 07:00 BRT
    private val relogio = RelogioFixo(Instant.parse("2026-11-13T10:00:00Z"))
    private val vm = LembretesViewModel(
        PreferenciasLembretes(memoria), FakeAgendador(), permissao, api, habitosPrefs, agendadorHabitos, relogio, fuso = { BRT },
    )

    private fun h(i: Int, cumprido: Boolean = false) = HabitoDoDia(id = "h$i", titulo = "H$i", cumprido = cumprido)
    private fun hora(h: Int) = LocalTime(h, 0)
    private suspend fun comHorarios(vararg horas: Int) {
        habitosPrefs.salvarHorarios(horas.map { HorarioHabitos(hora(it)) })
        vm.carregar()
    }

    // ---- horários ----

    @Test
    fun ligarSemHorariosSalvosDeveUsarOPadraoDas18() = runTest {
        vm.ligarHabitos()
        assertEquals(listOf(HorarioHabitos(LocalTime(18, 0))), vm.estado.value.habitos.horarios)
        assertTrue(habitosPrefs.ligado())
        assertEquals(setOf(LocalTime(18, 0)), agendadorHabitos.agendados.keys)
        assertEquals(Instant.parse("2026-11-13T21:00:00Z"), agendadorHabitos.agendados[LocalTime(18, 0)])
    }

    @Test
    fun ligarSemPermissaoRecusadaDeveManterDesligadoEBloqueado() = runTest {
        permissao.concedida = false
        permissao.respostaDoUsuario = false
        vm.ligarHabitos()
        assertTrue(vm.estado.value.bloqueado)
        assertFalse(vm.estado.value.habitos.ligado)
        assertFalse(habitosPrefs.ligado())
        assertTrue(agendadorHabitos.agendados.isEmpty())
    }

    @Test
    fun adicionarDuplicadoOuSetimoNaoDeveAgendarNemMudarALista() = runTest {
        comHorarios(8, 9, 10, 11, 12)
        vm.ligarHabitos()
        agendadorHabitos.agendados.clear()
        assertEquals(ResultadoAdicao.Duplicado, vm.adicionarHorarioHabitos(hora(8)))
        assertIs<ResultadoAdicao.Adicionado>(vm.adicionarHorarioHabitos(hora(13)))
        agendadorHabitos.agendados.clear()
        assertEquals(ResultadoAdicao.LimiteAtingido, vm.adicionarHorarioHabitos(hora(14)))
        assertTrue(agendadorHabitos.agendados.isEmpty())
        assertEquals(6, vm.estado.value.habitos.horarios.size)
        assertEquals(6, habitosPrefs.horarios().size)
    }

    @Test
    fun adicionarComGeralLigadoDeveAgendarSoOPedido() = runTest {
        comHorarios(12)
        vm.ligarHabitos()
        agendadorHabitos.agendados.clear()
        vm.adicionarHorarioHabitos(hora(21))
        assertEquals(setOf(hora(21)), agendadorHabitos.agendados.keys)
    }

    @Test
    fun removerDeveCancelarSoOAgendamentoEEsquecerODisparo() = runTest {
        comHorarios(12, 18)
        vm.ligarHabitos()
        habitosPrefs.marcarDisparo(hora(12), kotlinx.datetime.LocalDate(2026, 11, 13))
        vm.removerHorarioHabitos(hora(12))
        assertEquals(setOf(hora(18)), agendadorHabitos.agendados.keys)
        assertEquals(listOf(hora(18)), habitosPrefs.horarios().map { it.hora })
        assertEquals(null, habitosPrefs.ultimoDia(hora(12)))
    }

    @Test
    fun removerInexistenteNaoDeveMudarNada() = runTest {
        comHorarios(12)
        vm.ligarHabitos()
        vm.removerHorarioHabitos(hora(3))
        assertEquals(setOf(hora(12)), agendadorHabitos.agendados.keys)
    }

    @Test
    fun desligarUmHorarioDeveCancelarSoEle() = runTest {
        comHorarios(12, 18, 21)
        vm.ligarHabitos()
        vm.alternarHorarioHabitos(hora(18), false)
        assertEquals(setOf(hora(12), hora(21)), agendadorHabitos.agendados.keys)
        assertFalse(habitosPrefs.horarios().single { it.hora == hora(18) }.ligado)
    }

    @Test
    fun desligarOGeralDeveCancelarTodosPreservandoAListaEReligarSoOsLigados() = runTest {
        comHorarios(12, 18, 21)
        vm.ligarHabitos()
        vm.alternarHorarioHabitos(hora(18), false)
        vm.desligarHabitos()
        assertTrue(agendadorHabitos.agendados.isEmpty())
        assertEquals(3, habitosPrefs.horarios().size)
        vm.ligarHabitos()
        assertEquals(setOf(hora(12), hora(21)), agendadorHabitos.agendados.keys)
        assertFalse(vm.estado.value.habitos.horarios.single { it.hora == hora(18) }.ligado)
    }

    @Test
    fun reagendarLigadosDeveIgnorarGeralDesligado() = runTest {
        habitosPrefs.salvarHorarios(listOf(HorarioHabitos(hora(12))))
        vm.reagendarLigados()
        assertTrue(agendadorHabitos.agendados.isEmpty())
    }

    @Test
    fun bloqueadoDeveConsiderarOLembreteDeHabitos() = runTest {
        habitosPrefs.salvarLigado(true)
        permissao.concedida = false
        vm.carregar()
        assertTrue(vm.estado.value.bloqueado)
    }

    // ---- Faltam hoje ----

    @Test
    fun recolhidoDeveMostrarTresDe23() = runTest {
        api.habitos = (0 until 23).map { h(it) } + h(99, cumprido = true)
        vm.carregar()
        assertEquals(listOf("habitos:2026-11-13"), api.chamadas)
        assertEquals(23, vm.estado.value.paginaFaltantes!!.total)
        assertEquals(3, vm.estado.value.paginaFaltantes!!.itens.size)
    }

    @Test
    fun expandirEAvancarAteAUltimaPagina() = runTest {
        api.habitos = (0 until 23).map { h(it) }
        vm.carregar()
        vm.expandir()
        assertEquals("1–10 de 23", vm.estado.value.paginaFaltantes!!.let { "${it.inicio}–${it.fim} de ${it.total}" })
        vm.proxima(); vm.proxima(); vm.proxima()
        val p = vm.estado.value.paginaFaltantes!!
        assertEquals("21–23", "${p.inicio}–${p.fim}")
        assertFalse(p.temProxima)
    }

    @Test
    fun anteriorNaPrimeiraPaginaNaoDeveFazerNada() = runTest {
        api.habitos = (0 until 23).map { h(it) }
        vm.carregar()
        vm.expandir()
        vm.anterior()
        assertEquals(0, vm.estado.value.pagina)
    }

    @Test
    fun recolherDeveZerarAPagina() = runTest {
        api.habitos = (0 until 35).map { h(it) }
        vm.carregar()
        vm.expandir(); vm.proxima(); vm.proxima()
        vm.recolher()
        assertEquals(0, vm.estado.value.pagina)
        vm.expandir()
        assertEquals(1, vm.estado.value.paginaFaltantes!!.inicio)
    }

    @Test
    fun recargaQueEncolheDeveAjustarAPagina() = runTest {
        api.habitos = (0 until 21).map { h(it) }
        vm.carregar()
        vm.expandir(); vm.proxima(); vm.proxima()
        assertEquals(2, vm.estado.value.pagina)
        api.habitos = (0 until 19).map { h(it) }
        vm.carregar()
        val p = vm.estado.value.paginaFaltantes!!
        assertEquals(1, vm.estado.value.pagina)
        assertEquals("11–19 de 19", "${p.inicio}–${p.fim} de ${p.total}")
    }

    @Test
    fun api500DeveVirarErroSemLancarENemMexerNosHorarios() = runTest {
        comHorarios(12)
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        vm.carregar()
        assertEquals(FaltantesHoje.Erro, vm.estado.value.faltantes)
        assertEquals(1, vm.estado.value.habitos.horarios.size)
        assertEquals(1, habitosPrefs.horarios().size)
    }

    @Test
    fun htmlDoProxyDeveVirarErro() = runTest {
        api.falhaEm = mapOf("habitos" to SerializationException("Unexpected '<'"))
        vm.carregar()
        assertEquals(FaltantesHoje.Erro, vm.estado.value.faltantes)
    }

    @Test
    fun nadaPendenteDeveVirarEstadoVazio() = runTest {
        api.habitos = listOf(h(0, true))
        vm.carregar()
        assertEquals(FaltantesHoje.Pronto(emptyList()), vm.estado.value.faltantes)
        assertTrue(vm.estado.value.paginaFaltantes!!.itens.isEmpty())
    }

    @Test
    fun sessaoExpiradaNaoDeveVirarErroDeCartao() = runTest {
        api.falhaEm = mapOf("habitos" to ApiErro.SessaoExpirada())
        vm.carregar()
        assertEquals(FaltantesHoje.Carregando, vm.estado.value.faltantes)
    }
}
