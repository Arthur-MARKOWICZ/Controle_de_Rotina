package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.lembrete.AgendaHabitos
import com.controlerotina.mobile.lembrete.AgendarHabitos
import com.controlerotina.mobile.lembrete.BRT
import com.controlerotina.mobile.lembrete.FakeAgendadorAvisos
import com.controlerotina.mobile.lembrete.RelogioFixo
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Hábitos ligados aos avisos locais (spec mobile-habito-lembrete): carregar e concluir mexem nos alarmes. */
class HabitosAvisosViewModelTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)
    private val agenda = AgendaHabitos(PreferenciasEmMemoria())
    private val alarmes = FakeAgendadorAvisos()

    // 12/11/2026 06:30 BRT (HOJE = 2026-11-12)
    private val relogio = RelogioFixo(Instant.parse("2026-11-12T09:30:00Z"))
    private val avisos = AgendarHabitos(api, agenda, alarmes, relogio) { BRT }

    private val ler = HabitoDoDia(id = "h1", titulo = "Ler", horarioPreferencial = "07:00", lembretesMinutosAntes = listOf(10, 0))

    private fun vm(scope: kotlinx.coroutines.CoroutineScope) = HabitosViewModel(
        api,
        sessao,
        { HOJE },
        scope,
        aoCarregar = { avisos.executar(hojeConhecido = it) },
        aoConcluir = { avisos.reconciliar(listOf(it.copy(cumprido = true))) },
    )

    @Test
    fun deveAgendarOsAvisosAoCarregarComSucesso() = runTest {
        api.habitos = listOf(ler)
        vm(backgroundScope).carregar()
        assertEquals(setOf("h1|2026-11-12|10", "h1|2026-11-12|0"), alarmes.alarmes.keys)
    }

    @Test
    fun deveCancelarOsAvisosRestantesAoConcluirAs0640() = runTest {
        relogio.agora = Instant.parse("2026-11-12T09:40:00Z")
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.concluir(ler)
        assertTrue(alarmes.alarmes.isEmpty())
        assertTrue(agenda.listar().all { it.cumprido })
    }

    @Test
    fun naoDeveMexerNosAlarmesQuandoRecarregaSemMudanca() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        val antes = alarmes.alarmes.toMap()
        vm.carregar()
        assertEquals(antes, alarmes.alarmes)
        assertEquals(2, agenda.listar().size)
    }

    @Test
    fun naoDeveAgendarNemCancelarQuandoACargaFalha() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        vm.carregar()
        assertEquals(2, alarmes.alarmes.size)
        assertEquals(2, agenda.listar().size)
    }

    @Test
    fun naoDeveDerrubarACargaQuandoOsAvisosFalham() = runTest {
        api.habitos = listOf(ler)
        val vm = HabitosViewModel(api, sessao, { HOJE }, backgroundScope, aoCarregar = { error("agenda quebrada") })
        vm.carregar()
        assertEquals(listOf("Ler"), vm.estado.value.habitos.map { it.titulo })
        assertNull(vm.estado.value.erro)
    }

    @Test
    fun naoDeveConcluirNemMexerNosAlarmesComHabitoJaCumprido() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.concluir(ler.copy(cumprido = true))
        assertEquals(2, alarmes.alarmes.size)
    }
}
