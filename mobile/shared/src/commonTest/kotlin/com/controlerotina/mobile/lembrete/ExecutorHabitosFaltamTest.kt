package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.dominio.DestinoLembrete
import com.controlerotina.mobile.dominio.HorarioHabitos
import com.controlerotina.mobile.estado.FakeRotinaApi
import com.controlerotina.mobile.estado.erroHttp
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExecutorHabitosFaltamTest {
    private val api = FakeRotinaApi()
    private val prefs = PreferenciasHabitosFaltam(PreferenciasEmMemoria())
    private val notificador = FakeNotificador()
    private val agendador = FakeAgendadorHabitos()

    // 13/11/2026 12:02 BRT
    private val relogio = RelogioFixo(Instant.parse("2026-11-13T15:02:00Z"))
    private val executor = ExecutorHabitosFaltam(api, prefs, notificador, agendador, relogio) { BRT }

    private val doze = LocalTime(12, 0)
    private val dezoito = LocalTime(18, 0)
    private val amanhaAoMeioDia = Instant.parse("2026-11-14T15:00:00Z")

    private fun h(i: Int, cumprido: Boolean = false) = HabitoDoDia(id = "h$i", titulo = listOf("Ler", "Treinar", "Meditar", "Água")[i], cumprido = cumprido)

    private suspend fun ligar(vararg horas: LocalTime) {
        prefs.salvarLigado(true)
        prefs.salvarHorarios(horas.map { HorarioHabitos(it) })
    }

    private suspend fun assertSemEfeito(hora: LocalTime = doze) {
        assertTrue(notificador.exibidas.isEmpty())
        assertNull(prefs.ultimoDia(hora))
    }

    @Test
    fun deveExibirDuasNotificacoesParaDoisHorariosComTresPendentes() = runTest {
        ligar(doze, dezoito)
        api.habitos = listOf(h(0), h(1), h(2))
        assertEquals(ResultadoLembrete.Exibida, executor.executar(doze))
        relogio.agora = Instant.parse("2026-11-13T21:03:00Z")
        assertEquals(ResultadoLembrete.Exibida, executor.executar(dezoito))

        assertEquals(2, notificador.exibidas.size)
        assertTrue(notificador.exibidas.all { it.texto == "Faltam 3 hábitos hoje: Ler, Treinar e mais 1" && it.destino == DestinoLembrete.HABITOS })
        assertEquals(setOf(10720, 11080), notificador.exibidas.map { it.id }.toSet())
        assertEquals("2026-11-13", prefs.ultimoDia(doze))
        assertEquals(amanhaAoMeioDia, agendador.agendados[doze])
    }

    @Test
    fun deveUsarContagemAtualEmCadaHorario() = runTest {
        ligar(doze, dezoito)
        api.habitos = listOf(h(0), h(1), h(2))
        executor.executar(doze)
        api.habitos = listOf(h(0, true), h(1, true), h(2))
        relogio.agora = Instant.parse("2026-11-13T21:03:00Z")
        executor.executar(dezoito)
        assertEquals("Falta 1 hábito hoje: Meditar", notificador.exibidas.last().texto)
    }

    @Test
    fun naoDeveAvisarComTudoCumprido() = runTest {
        ligar(doze)
        api.habitos = listOf(h(0, true))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(doze))
        assertSemEfeito()
        assertEquals(amanhaAoMeioDia, agendador.agendados[doze])
    }

    @Test
    fun naoDeveAvisarComDoDiaVazio() = runTest {
        ligar(doze)
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(doze))
        assertSemEfeito()
    }

    @Test
    fun naoDeveRepetirNoMesmoDiaNemConsultarApi() = runTest {
        ligar(doze)
        api.habitos = listOf(h(0))
        executor.executar(doze)
        api.chamadas.clear()
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.JA_DISPAROU), executor.executar(doze))
        assertTrue(api.chamadas.isEmpty())
        assertEquals(1, notificador.exibidas.size)
    }

    @Test
    fun horarioRemovidoOuDesligadoDeveSerPuladoSemReagendar() = runTest {
        ligar(dezoito)
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.DESLIGADO), executor.executar(doze))
        prefs.salvarHorarios(listOf(HorarioHabitos(doze, ligado = false)))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.DESLIGADO), executor.executar(doze))
        prefs.salvarLigado(false)
        prefs.salvarHorarios(listOf(HorarioHabitos(doze)))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.DESLIGADO), executor.executar(doze))
        assertTrue(api.chamadas.isEmpty())
        assertTrue(agendador.agendados.isEmpty())
    }

    @Test
    fun devePularEm500EReagendarParaAmanha() = runTest {
        ligar(doze)
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.FALHA_API), executor.executar(doze))
        assertSemEfeito()
        assertEquals(amanhaAoMeioDia, agendador.agendados[doze])
    }

    @Test
    fun devePularComRespostaHtmlDoProxy() = runTest {
        ligar(doze)
        api.falhaEm = mapOf("habitos" to SerializationException("Unexpected '<'"))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.FALHA_API), executor.executar(doze))
        assertSemEfeito()
        assertEquals(amanhaAoMeioDia, agendador.agendados[doze])
    }

    @Test
    fun sessaoExpiradaNaoDeveReagendar() = runTest {
        ligar(doze)
        api.falhaEm = mapOf("habitos" to ApiErro.SessaoExpirada())
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.SEM_SESSAO), executor.executar(doze))
        assertSemEfeito()
        assertTrue(agendador.agendados.isEmpty())
    }

    @Test
    fun semPermissaoDevePularSemAlterarPreferencias() = runTest {
        ligar(doze)
        notificador.permite = false
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.SEM_PERMISSAO), executor.executar(doze))
        assertTrue(api.chamadas.isEmpty())
        assertEquals(listOf(HorarioHabitos(doze)), prefs.horarios())
        assertTrue(prefs.ligado())
        assertSemEfeito()
    }

    @Test
    fun foraDaToleranciaDeDuasHorasDeveDescartar() = runTest {
        ligar(doze)
        api.habitos = listOf(h(0))
        relogio.agora = Instant.parse("2026-11-13T17:30:00Z") // 14:30 BRT
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.FORA_DA_JANELA), executor.executar(doze))
        assertTrue(api.chamadas.isEmpty())
        assertSemEfeito()
    }

    @Test
    fun viradaDeDiaAs2330DeveResetarOJaDisparou() = runTest {
        val tarde = LocalTime(23, 30)
        ligar(tarde)
        api.habitos = listOf(h(0))
        relogio.agora = Instant.parse("2026-11-14T02:31:00Z") // 13/11 23:31 BRT
        assertEquals(ResultadoLembrete.Exibida, executor.executar(tarde))
        // 00:40 BRT de 14/11 ainda pertence ao disparo de ontem: já disparou.
        relogio.agora = Instant.parse("2026-11-14T03:40:00Z")
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.JA_DISPAROU), executor.executar(tarde))
        // 23:31 de 14/11: dia novo, avalia de novo.
        relogio.agora = Instant.parse("2026-11-15T02:31:00Z")
        assertEquals(ResultadoLembrete.Exibida, executor.executar(tarde))
        assertEquals("2026-11-14", prefs.ultimoDia(tarde))
    }

    @Test
    fun consultaDeveUsarODiaLocalDoDisparo() = runTest {
        ligar(doze)
        executor.executar(doze)
        assertEquals(listOf("habitos:2026-11-13"), api.chamadas)
    }
}
