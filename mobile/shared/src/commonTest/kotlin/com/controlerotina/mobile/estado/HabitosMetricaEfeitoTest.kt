package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.TipoHabito
import com.controlerotina.mobile.api.XpProgresso
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HabitosMetricaEfeitoTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)

    private fun vm(scope: kotlinx.coroutines.CoroutineScope) = HabitosViewModel(api, sessao, { HOJE }, scope)

    private val ler = HabitoDoDia(
        id = "m1", titulo = "Ler", tipo = TipoHabito.METRICA, unidade = "págs",
        metaDiaria = 20, valor = 10, estado = EstadoMetrica.PARCIAL, superou = false, xpDoDia = 5, cumprido = true,
    )

    private fun HabitosViewModel.efeito() = conclusoes.estado.value.metricas["m1"]
    private fun HabitosViewModel.valor() = estado.value.habitos.first { it.id == "m1" }.valor
    private fun HabitosViewModel.sinais() = conclusoes.estado.value.sinais

    @Test
    fun deveMostrarChipComAVariacaoDoXpSemCelebrarNemVibrar() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, 5) // 10 -> 15: xp 5 -> 8
        assertEquals(3, vm.efeito()?.chipXp)
        assertEquals(false, vm.efeito()?.celebrar)
        assertEquals(0, vm.sinais())
        assertEquals(15, vm.valor())
    }

    @Test
    fun deveCelebrarUmaVezEVibrarUmaVezAoCruzarAMeta() = runTest {
        api.habitos = listOf(ler.copy(valor = 18, xpDoDia = 9))
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, 5)
        assertEquals(true, vm.efeito()?.celebrar)
        assertEquals(1, vm.sinais())
        assertEquals(23, vm.valor())
        assertTrue(vm.estado.value.habitos.any { it.id == "m1" }, "o card permanece na lista")
        assertTrue(vm.conclusoes.estado.value.ids.isEmpty(), "metrica nao entra no fluxo de conclusao que adia o refetch")
    }

    @Test
    fun naoDeveCelebrarNemVibrarAoContinuarAcimaDaMeta() = runTest {
        api.habitos = listOf(ler.copy(valor = 23, estado = EstadoMetrica.COMPLETO, superou = true, xpDoDia = 10))
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, 1)
        assertNull(vm.efeito(), "xp sem mudanca (10 -> 10) nao mostra chip")
        assertEquals(0, vm.sinais())
        assertEquals(24, vm.valor())
    }

    @Test
    fun naoDeveMostrarChipNemCelebrarAoDesfazer() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, -1)
        assertNull(vm.efeito())
        assertEquals(0, vm.sinais())
        assertEquals(9, vm.valor())
    }

    @Test
    fun deveCelebrarDeNovoAoCruzarDepoisDeDesfazer() = runTest {
        api.habitos = listOf(ler.copy(valor = 19, xpDoDia = 10))
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, 1) // 19 -> 20 cruza
        assertEquals(1, vm.sinais())
        vm.lancar(ler, -1) // 20 -> 19 desfaz: nao celebra
        assertEquals(1, vm.sinais())
        vm.lancar(ler, 1) // cruza de novo
        assertEquals(2, vm.sinais())
        assertEquals(true, vm.efeito()?.celebrar)
    }

    @Test
    fun deveAvancarOSeqELimparSoOEfeitoVigenteAoTerminarAAnimacao() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, 5)
        val primeiro = vm.efeito()!!.seq
        vm.lancar(ler, 5)
        val segundo = vm.efeito()!!.seq
        assertTrue(segundo > primeiro)
        vm.finalizarEfeitoMetrica("m1", primeiro)
        assertEquals(segundo, vm.efeito()?.seq, "fim tardio do efeito antigo nao apaga o novo")
        vm.finalizarEfeitoMetrica("m1", segundo)
        assertNull(vm.efeito())
    }

    @Test
    fun naoDeveMostrarChipCelebrarNemVibrarEDeveReverterQuandoApiRetorna500() = runTest {
        api.habitos = listOf(ler.copy(valor = 18, xpDoDia = 9))
        api.falhaEm = mapOf("lancarMetrica" to erroHttp(500, "Falha interna"))
        val vm = vm(backgroundScope).also { it.carregar() }
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        vm.lancar(ler, 5)
        assertNull(vm.efeito())
        assertEquals(0, vm.sinais())
        assertEquals(18, vm.valor())
        assertEquals("Não foi possível registrar. Falha interna", aviso.await())
    }

    @Test
    fun naoDeveMostrarEfeitoQuandoSemRede() = runTest {
        api.habitos = listOf(ler.copy(valor = 18, xpDoDia = 9))
        api.falhaEm = mapOf("lancarMetrica" to ApiErro.Rede(RuntimeException("sem rede")))
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.lancar(ler, 5)
        assertNull(vm.efeito())
        assertEquals(0, vm.sinais())
        assertEquals(18, vm.valor())
    }

    @Test
    fun naoDeveMostrarEfeitoQuandoRespostaEhHtmlDoProxy() = runTest {
        api.habitos = listOf(ler.copy(valor = 18, xpDoDia = 9))
        api.falhaEm = mapOf("definirValorMetrica" to SerializationException("Unexpected token '<'"))
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.definirValor(ler, "25")
        assertNull(vm.efeito())
        assertEquals(0, vm.sinais())
        assertEquals(18, vm.valor())
    }

    @Test
    fun deveCelebrarAoDefinirValorExatoQueCruzaAMeta() = runTest {
        api.habitos = listOf(ler)
        val vm = vm(backgroundScope).also { it.carregar() }
        vm.definirValor(ler, "20")
        assertEquals(true, vm.efeito()?.celebrar)
        assertEquals(1, vm.sinais())
    }

    @Test
    fun deveAvisarNivelSoNaSubidaENuncaToastDeXpPorToque() = runTest {
        api.habitos = listOf(ler)
        api.progressoMetrica = XpProgresso(nivel = 2)
        val vm = vm(backgroundScope).also { it.carregar() }
        val avisos = mutableListOf<String>()
        val coleta = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.collect { avisos += it } }
        vm.lancar(ler, 1) // primeira resposta so vira base
        api.progressoMetrica = XpProgresso(nivel = 2)
        vm.lancar(ler, 1) // mesmo nivel
        api.progressoMetrica = XpProgresso(nivel = 3)
        vm.lancar(ler, 1) // subiu
        runCurrent()
        coleta.cancel()
        assertEquals(listOf("Nível 3!"), avisos)
    }
}
