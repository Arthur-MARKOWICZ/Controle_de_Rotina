package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.TipoHabito
import com.controlerotina.mobile.dominio.MENSAGEM_VALOR_INVALIDO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HabitosMetricaViewModelTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)

    private fun vm(scope: kotlinx.coroutines.CoroutineScope) = HabitosViewModel(api, sessao, { HOJE }, scope)

    private val ler = HabitoDoDia(
        id = "m1", titulo = "Ler", tipo = TipoHabito.METRICA, unidade = "págs",
        metaDiaria = 20, valor = 12, estado = EstadoMetrica.PARCIAL, superou = false, xpDoDia = 6, cumprido = true,
    )
    private val correr = HabitoDoDia(id = "t1", titulo = "Correr", duracaoMinutos = 30)

    private fun HabitosViewModel.lerAtual() = estado.value.habitos.first { it.id == "m1" }
    private fun HabitosViewModel.valorDoLer() = lerAtual().valor

    @Test
    fun deveSomarOLancamentoEAdotarOValorDoServidor() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.lancar(ler, 5)
        val depois = vm.estado.value.habitos.single()
        assertEquals(17, depois.valor)
        assertEquals(EstadoMetrica.PARCIAL, depois.estado)
        assertEquals(9, depois.xpDoDia)
        assertTrue("lancarMetrica:m1:5" in api.chamadas)
    }

    @Test
    fun deveMostrarMetaBatidaESuperouNoLimite() = runTest {
        api.habitos = listOf(ler.copy(valor = 18))
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.lancar(ler, 2)
        assertEquals(EstadoMetrica.COMPLETO, vm.lerAtual().estado)
        assertEquals(false, vm.lerAtual().superou)
        vm.lancar(ler, 5)
        assertEquals(true, vm.lerAtual().superou)
        assertEquals(10, vm.lerAtual().xpDoDia)
    }

    @Test
    fun deveReverterEAvisarQuandoALancamentoFalha() = runTest {
        api.habitos = listOf(ler)
        api.falhaEm = mapOf("lancarMetrica" to erroHttp(500, "Falha interna"))
        val vm = vm(backgroundScope)
        vm.carregar()
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        vm.lancar(ler, 1)
        assertEquals(12, vm.valorDoLer())
        assertEquals(6, vm.lerAtual().xpDoDia)
        assertEquals("Não foi possível registrar. Falha interna", aviso.await())
    }

    @Test
    fun deveAvisarQueNaoFoiPossivelRegistrarSemRede() = runTest {
        api.habitos = listOf(ler)
        api.falhaEm = mapOf("lancarMetrica" to ApiErro.Rede(RuntimeException("sem rede")))
        val vm = vm(backgroundScope)
        vm.carregar()
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        vm.lancar(ler, 5)
        assertEquals(12, vm.valorDoLer())
        assertTrue(aviso.await().startsWith("Não foi possível registrar."))
    }

    @Test
    fun naoDeveChamarApiAoDesfazerNoZero() = runTest {
        api.habitos = listOf(ler.copy(valor = 0, xpDoDia = 0, estado = EstadoMetrica.VAZIO, cumprido = false))
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.lancar(ler, -1)
        assertEquals(0, vm.valorDoLer())
        assertTrue(api.chamadas.none { it.startsWith("lancarMetrica") })
    }

    @Test
    fun deveDefinirValorExatoEMarcarSuperou() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        assertNull(vm.definirValor(ler, "25"))
        assertEquals(25, vm.valorDoLer())
        assertEquals(true, vm.lerAtual().superou)
        assertTrue("definirValorMetrica:m1:25" in api.chamadas)
    }

    @Test
    fun deveRecusarValorExatoInvalidoSemChamarApi() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        for (texto in listOf("", "-3", "abc", "2,5")) {
            assertEquals(MENSAGEM_VALOR_INVALIDO, vm.definirValor(ler, texto))
        }
        assertEquals(12, vm.valorDoLer())
        assertTrue(api.chamadas.none { it.startsWith("definirValorMetrica") })
    }

    @Test
    fun deveEnfileirarToquesRapidosUmPorVezETerminarNoValorDoServidor() = runTest {
        api.habitos = listOf(ler)
        val liberar = CompletableDeferred<Unit>()
        api.gateMetrica = { liberar.await() }
        val vm = vm(backgroundScope)
        vm.carregar()
        val toques = List(3) { async(start = CoroutineStart.UNDISPATCHED) { vm.lancar(ler, 1) } }
        runCurrent()
        assertEquals(15, vm.valorDoLer(), "valor otimista antes de qualquer resposta")
        liberar.complete(Unit)
        toques.awaitAll()
        assertEquals(15, vm.valorDoLer())
        assertEquals(1, api.maximoConcorrenteMetrica, "uma chamada por vez")
        assertEquals(3, api.chamadas.count { it.startsWith("lancarMetrica") })
    }

    @Test
    fun deveAdotarOValorDoServidorQuandoDivergeDoOtimista() = runTest {
        api.habitos = listOf(ler)
        api.metricaPorHabito["m1"] = 14 // outro aparelho já lançou +2
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.lancar(ler, 1)
        assertEquals(15, vm.valorDoLer())
    }

    @Test
    fun habitoTempoContinuaSemMetricaECumpridoPeloFluxoAntigo() = runTest {
        api.habitos = listOf(correr)
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.lancar(correr, 1)
        assertTrue(vm.podeAgir(correr))
        assertTrue(api.chamadas.none { it.startsWith("lancarMetrica") })
        assertNull(vm.estado.value.habitos.single().valor)
    }

    @Test
    fun habitoDeMetricaNaoPodeIniciarNemConcluir() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope)
        vm.carregar()
        vm.iniciar(ler)
        vm.concluir(ler)
        assertTrue(api.chamadas.none { it.startsWith("iniciarHabito") || it.startsWith("concluirHabito") })
    }
}
