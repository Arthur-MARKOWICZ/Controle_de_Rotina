package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.estado.FakeRotinaApi
import com.controlerotina.mobile.estado.erroHttp
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class AgendarHabitosTest {
    private val api = FakeRotinaApi()
    private val agenda = AgendaHabitos(PreferenciasEmMemoria())
    private val alarmes = FakeAgendadorAvisos()

    // 13/11/2026 06:30 BRT
    private val relogio = RelogioFixo(Instant.parse("2026-11-13T09:30:00Z"))
    private var fusoAtual = BRT
    private val agendar = AgendarHabitos(api, agenda, alarmes, relogio) { fusoAtual }

    private fun h(id: String = "h1", horario: String? = "07:00", vararg antes: Int, cumprido: Boolean = false) =
        HabitoDoDia(id = id, titulo = "Ler", horarioPreferencial = horario, lembretesMinutosAntes = antes.toList(), cumprido = cumprido)

    private val seis50 = Instant.parse("2026-11-13T09:50:00Z")
    private val sete = Instant.parse("2026-11-13T10:00:00Z")

    @Test
    fun deveAgendarOsDoisAvisosDoHabitoDeHoje() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        assertEquals(ResultadoAgendamento.OK, agendar.executar())
        assertEquals(mapOf("h1|2026-11-13|10" to seis50, "h1|2026-11-13|0" to sete), alarmes.alarmes)
        assertEquals(2, agenda.listar().size)
    }

    @Test
    fun deveSubstituirSemDuplicarAoReagendar() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10)))
        agendar.executar()
        agendar.executar()
        assertEquals(1, alarmes.alarmes.size)
        assertEquals(1, agenda.listar().size)
    }

    @Test
    fun deveCancelarOsAlarmesAntigosQuandoAListaFicaVazia() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        agendar.executar()
        api.habitos = emptyList()
        agendar.executar()
        assertTrue(alarmes.alarmes.isEmpty())
        assertTrue(agenda.listar().isEmpty())
    }

    @Test
    fun deveCancelarHabitoQueSaiuDoDoDia() = runTest {
        api.habitos = listOf(h("h1", antes = intArrayOf(0)), h("h2", "08:00", 0))
        agendar.executar()
        api.habitos = listOf(h("h2", "08:00", 0))
        agendar.executar()
        assertEquals(setOf("h2|2026-11-13|0"), alarmes.alarmes.keys)
    }

    @Test
    fun deveReagendarQuandoOHorarioMudaNaWeb() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0)))
        agendar.executar()
        api.habitos = listOf(h(horario = "07:30", antes = intArrayOf(0)))
        agendar.executar()
        assertEquals(Instant.parse("2026-11-13T10:30:00Z"), alarmes.alarmes["h1|2026-11-13|0"])
        assertEquals(1, agenda.listar().size)
    }

    @Test
    fun naoDeveAgendarAlarmeParaHabitoJaCumpridoMasGuardarNoCache() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0), cumprido = true))
        agendar.executar()
        assertTrue(alarmes.alarmes.isEmpty())
        assertTrue(agenda.listar().single().cumprido)
    }

    @Test
    fun deveManterAAgendaQuandoAApiFalha() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0)))
        agendar.executar()
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        assertEquals(ResultadoAgendamento.FALHA_API, agendar.executar())
        assertEquals(setOf("h1|2026-11-13|0"), alarmes.alarmes.keys)
        assertEquals(1, agenda.listar().size)
    }

    @Test
    fun deveManterAAgendaQuandoAApiDevolveHtmlDoProxy() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0)))
        agendar.executar()
        api.falhaEm = mapOf("habitos" to kotlinx.serialization.SerializationException("<html>"))
        assertEquals(ResultadoAgendamento.FALHA_API, agendar.executar())
        assertEquals(1, alarmes.alarmes.size)
    }

    @Test
    fun naoDeveLancarComSessaoExpirada() = runTest {
        api.falhaEm = mapOf("habitos" to com.controlerotina.mobile.api.ApiErro.SessaoExpirada())
        assertEquals(ResultadoAgendamento.SEM_SESSAO, agendar.executar())
        assertTrue(alarmes.alarmes.isEmpty())
    }

    @Test
    fun naoDeveDuplicarComChamadasConcorrentes() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        List(5) { async { agendar.executar() } }.awaitAll()
        assertEquals(2, alarmes.alarmes.size)
        assertEquals(2, agenda.listar().size)
    }

    @Test
    fun deveAgendarAvisoDeAmanhaAsZeroZeroDeHojeAsDuasTresCinquentaECinco() = runTest {
        relogio.agora = Instant.parse("2026-11-14T02:30:00Z") // 23:30 BRT de 13/11
        api.habitosPorData = mapOf("2026-11-14" to listOf(h(horario = "00:05", antes = intArrayOf(10))))
        agendar.executar()
        assertEquals(mapOf("h1|2026-11-14|10" to Instant.parse("2026-11-14T02:55:00Z")), alarmes.alarmes)
    }

    @Test
    fun deveBuscarHojeEAmanha() = runTest {
        agendar.executar()
        assertEquals(listOf("habitos:2026-11-13", "habitos:2026-11-14"), api.chamadas)
    }

    @Test
    fun deveUsarAListaConhecidaDeHojeSemNovaChamada() = runTest {
        agendar.executar(hojeConhecido = listOf(h(antes = intArrayOf(0))))
        assertEquals(listOf("habitos:2026-11-14"), api.chamadas)
        assertEquals(1, alarmes.alarmes.size)
    }

    // ---- reconciliar ----

    @Test
    fun deveCancelarOsAvisosRestantesAoConcluirAs0640() = runTest {
        relogio.agora = Instant.parse("2026-11-13T09:40:00Z")
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        agendar.executar()
        assertEquals(2, alarmes.alarmes.size)
        agendar.reconciliar(listOf(h(antes = intArrayOf(10, 0), cumprido = true)))
        assertTrue(alarmes.alarmes.isEmpty())
        assertTrue(agenda.listar().all { it.cumprido })
    }

    @Test
    fun naoDeveMexerQuandoNadaMudou() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0)))
        agendar.executar()
        agendar.reconciliar(listOf(h(antes = intArrayOf(0))))
        assertEquals(setOf("h1|2026-11-13|0"), alarmes.alarmes.keys)
    }

    @Test
    fun naoDeveMexerEmOutroHabitoNemEmOutroDia() = runTest {
        api.habitos = listOf(h("h1", antes = intArrayOf(0)), h("h2", "08:00", 0))
        agendar.executar()
        agendar.reconciliar(listOf(h("h2", "08:00", 0, cumprido = true)))
        assertEquals(setOf("h1|2026-11-13|0"), alarmes.alarmes.keys)
    }

    // ---- diário, boot e logout ----

    @Test
    fun deveReencadearODiarioMesmoQuandoAApiFalha() = runTest {
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        assertEquals(ResultadoAgendamento.FALHA_API, agendar.executarDiario())
        assertEquals(Instant.parse("2026-11-14T03:05:00Z"), alarmes.diario)
    }

    @Test
    fun naoDeveReencadearODiarioSemSessao() = runTest {
        api.falhaEm = mapOf("habitos" to com.controlerotina.mobile.api.ApiErro.SessaoExpirada())
        assertEquals(ResultadoAgendamento.SEM_SESSAO, agendar.executarDiario())
        assertNull(alarmes.diario)
    }

    @Test
    fun deveAgendarOsAlarmesDeHojeNoDiario() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        agendar.executarDiario()
        assertEquals(2, alarmes.alarmes.size)
        assertEquals(Instant.parse("2026-11-14T03:05:00Z"), alarmes.diario)
    }

    @Test
    fun deveRecriarSoOsAlarmesFuturosNoBootSemRede() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        agendar.executar()
        alarmes.alarmes.clear()
        api.chamadas.clear()
        relogio.agora = Instant.parse("2026-11-13T09:55:00Z") // 06:55: o das 06:50 já passou
        agendar.restaurar()
        assertEquals(mapOf("h1|2026-11-13|0" to sete), alarmes.alarmes)
        assertEquals(listOf("h1|2026-11-13|0"), agenda.listar().map { it.chave })
        assertTrue(api.chamadas.isEmpty())
    }

    @Test
    fun naoDeveRecriarAlarmeDeAvisoCumpridoNoBoot() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0), cumprido = true))
        agendar.executar()
        agendar.restaurar()
        assertTrue(alarmes.alarmes.isEmpty())
    }

    @Test
    fun deveCancelarTudoELimparAAgendaAoEncerrar() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(10, 0)))
        agendar.executarDiario()
        agendar.encerrar()
        assertTrue(alarmes.alarmes.isEmpty())
        assertTrue(agenda.listar().isEmpty())
        assertNull(alarmes.diario)
    }

    // ---- troca de fuso ----

    @Test
    fun deveRecalcularOAlarmeNoFusoNovoSemDuplicar() = runTest {
        api.habitos = listOf(h(antes = intArrayOf(0)))
        agendar.executar()
        assertEquals(sete, alarmes.alarmes["h1|2026-11-13|0"]) // 07:00 BRT

        fusoAtual = kotlinx.datetime.TimeZone.of("America/Manaus") // 05:30 local, UTC-4
        agendar.executar()

        assertEquals(mapOf("h1|2026-11-13|0" to Instant.parse("2026-11-13T11:00:00Z")), alarmes.alarmes)
        assertEquals(1, agenda.listar().size)
    }

    @Test
    fun deveCancelarOAlarmeQueNoFusoNovoCaiuNoPassado() = runTest {
        relogio.agora = Instant.parse("2026-11-14T02:30:00Z") // 23:30 BRT de 13/11
        api.habitosPorData = mapOf("2026-11-14" to listOf(h(horario = "00:05", antes = intArrayOf(10))))
        agendar.executar()
        assertEquals(setOf("h1|2026-11-14|10"), alarmes.alarmes.keys)

        fusoAtual = kotlinx.datetime.TimeZone.of("Asia/Tokyo") // já são 11:30 de 14/11: 00:05 passou
        agendar.executar()

        assertTrue(alarmes.alarmes.isEmpty())
    }

    @Test
    fun deveReencadearODiarioNoFusoNovo() = runTest {
        agendar.executarDiario()
        assertEquals(Instant.parse("2026-11-14T03:05:00Z"), alarmes.diario)
        fusoAtual = kotlinx.datetime.TimeZone.of("America/Manaus")
        agendar.executarDiario()
        assertEquals(Instant.parse("2026-11-14T04:05:00Z"), alarmes.diario)
    }
}
