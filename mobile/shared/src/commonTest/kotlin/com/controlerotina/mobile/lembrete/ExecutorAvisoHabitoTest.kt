package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.dominio.EntradaAgenda
import com.controlerotina.mobile.dominio.DestinoLembrete
import com.controlerotina.mobile.estado.FakeRotinaApi
import com.controlerotina.mobile.estado.erroHttp
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExecutorAvisoHabitoTest {
    private val api = FakeRotinaApi()
    private val agenda = AgendaHabitos(PreferenciasEmMemoria())
    private val notificador = FakeNotificador()

    // 13/11/2026 07:00 BRT
    private val relogio = RelogioFixo(Instant.parse("2026-11-13T10:00:00Z"))
    private val executor = ExecutorAvisoHabito(api, agenda, notificador, relogio)

    private val chave = "h1|2026-11-13|0"
    private val entrada = EntradaAgenda(chave, "h1", "Ler", "2026-11-13", 0, "2026-11-13T10:00:00Z")

    private fun h(cumprido: Boolean = false, vararg antes: Int = intArrayOf(0)) =
        HabitoDoDia(id = "h1", titulo = "Ler", horarioPreferencial = "07:00", lembretesMinutosAntes = antes.toList(), cumprido = cumprido)

    private suspend fun comEntrada(e: EntradaAgenda = entrada) = agenda.atualizar(relogio.agora) { listOf(e) }

    @Test
    fun deveNotificarHabitoPendenteEMarcarComoExibido() = runTest {
        comEntrada()
        api.habitos = listOf(h())
        assertEquals(ResultadoLembrete.Exibida, executor.executar(chave))
        val n = notificador.exibidas.single()
        assertEquals("Ler — agora", n.texto)
        assertEquals(DestinoLembrete.HABITOS, n.destino)
        assertTrue(agenda.obter(chave)!!.exibido)
        assertEquals("habitos:2026-11-13", api.chamadas.single())
    }

    @Test
    fun naoDeveNotificarHabitoCumpridoNaApi() = runTest {
        comEntrada()
        api.habitos = listOf(h(cumprido = true))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(chave))
        assertTrue(notificador.exibidas.isEmpty())
    }

    @Test
    fun naoDeveNotificarHabitoAusenteDoDoDia() = runTest {
        comEntrada()
        api.habitos = emptyList()
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(chave))
        assertTrue(notificador.exibidas.isEmpty())
    }

    @Test
    fun naoDeveNotificarQuandoOLembreteFoiRemovidoNaWeb() = runTest {
        comEntrada()
        api.habitos = listOf(h(false, 10))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(chave))
    }

    @Test
    fun deveNotificarPeloCacheQuandoAApiDa500() = runTest {
        comEntrada()
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        assertEquals(ResultadoLembrete.Exibida, executor.executar(chave))
        assertEquals(1, notificador.exibidas.size)
    }

    @Test
    fun deveNotificarPeloCacheQuandoOProxyDevolveHtml() = runTest {
        comEntrada()
        api.falhaEm = mapOf("habitos" to SerializationException("<!doctype"))
        assertEquals(ResultadoLembrete.Exibida, executor.executar(chave))
    }

    @Test
    fun naoDeveNotificarPeloCacheQuandoCacheDizCumprido() = runTest {
        comEntrada(entrada.copy(cumprido = true))
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(chave))
        assertTrue(notificador.exibidas.isEmpty())
    }

    @Test
    fun naoDeveNotificarSemRedeESemCache() = runTest {
        api.falhaEm = mapOf("habitos" to erroHttp(500))
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR), executor.executar(chave))
        assertTrue(notificador.exibidas.isEmpty())
        assertTrue(api.chamadas.isEmpty())
    }

    @Test
    fun naoDeveNotificarComSessaoExpirada() = runTest {
        comEntrada()
        api.falhaEm = mapOf("habitos" to ApiErro.SessaoExpirada())
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.SEM_SESSAO), executor.executar(chave))
        assertTrue(notificador.exibidas.isEmpty())
    }

    @Test
    fun naoDeveRepetirAvisoNaSegundaExecucao() = runTest {
        comEntrada()
        api.habitos = listOf(h())
        executor.executar(chave)
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.JA_DISPAROU), executor.executar(chave))
        assertEquals(1, notificador.exibidas.size)
    }

    @Test
    fun devePularSemPermissaoSemAlterarAAgendaNemChamarAApi() = runTest {
        comEntrada()
        notificador.permite = false
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.SEM_PERMISSAO), executor.executar(chave))
        assertEquals(entrada, agenda.obter(chave))
        assertTrue(api.chamadas.isEmpty())
    }

    @Test
    fun deveDescartarAvisoExecutadoDepoisDaTolerancia() = runTest {
        comEntrada()
        relogio.agora = Instant.parse("2026-11-13T10:11:00Z")
        api.habitos = listOf(h())
        assertEquals(ResultadoLembrete.Pulada(MotivoPulo.FORA_DA_JANELA), executor.executar(chave))
        assertTrue(notificador.exibidas.isEmpty())
        assertTrue(api.chamadas.isEmpty())
    }

    @Test
    fun deveManterAvisosDeDoisHabitosNoMesmoHorarioComIdsDistintos() = runTest {
        val outra = entrada.copy(chave = "h2|2026-11-13|0", habitoId = "h2", titulo = "Treinar")
        agenda.atualizar(relogio.agora) { listOf(entrada, outra) }
        api.habitos = listOf(h(), h().copy(id = "h2", titulo = "Treinar"))
        executor.executar(chave)
        executor.executar(outra.chave)
        assertEquals(2, notificador.exibidas.map { it.id }.toSet().size)
    }
}
