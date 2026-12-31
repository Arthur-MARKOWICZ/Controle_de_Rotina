package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.SessaoConta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessoesContaViewModelTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)
    private val atual = SessaoConta("a", "2026-12-12T11:14:00Z", "2026-12-30T12:00:00Z", "App Android", true)
    private val outra = SessaoConta("b", "2026-12-20T22:02:00Z", "2026-12-30T11:00:00Z", "Chrome no Windows", false)

    @Test
    fun carregaListaComAtualPrimeiro() = runTest {
        api.sessoes = listOf(outra, atual)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        assertEquals(listOf("a", "b"), vm.estado.value.itens.map { it.id })
        assertFalse(vm.estado.value.carregando)
    }

    @Test
    fun listaVaziaNaoEErro() = runTest {
        api.sessoes = emptyList()
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        assertTrue(vm.estado.value.itens.isEmpty())
        assertNull(vm.estado.value.erro)
    }

    @Test
    fun falhaNaCargaMostraErro() = runTest {
        api.falhaSessoes = ApiErro.Rede(RuntimeException("timeout"))
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        assertEquals("Não foi possível carregar as sessões.", vm.estado.value.erro)
    }

    @Test
    fun encerrarRemoveItemEAvisa() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        assertTrue(vm.encerrar("b"))
        assertEquals(listOf("a"), vm.estado.value.itens.map { it.id })
        assertEquals("Sessão encerrada.", aviso.await())
    }

    @Test
    fun encerrarSessaoJaAusenteAvisaJaEstavaEncerrada() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        api.sessoes = listOf(atual)
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        assertTrue(vm.encerrar("b"))
        assertEquals("Essa sessão já estava encerrada.", aviso.await())
    }

    @Test
    fun encerrarOutrasMantemAtual() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        assertTrue(vm.encerrarOutras())
        assertEquals(listOf("a"), vm.estado.value.itens.map { it.id })
        assertEquals("As outras sessões foram encerradas.", aviso.await())
    }

    @Test
    fun limparZeraEstado() = runTest {
        api.sessoes = listOf(atual)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        vm.limpar()
        assertTrue(vm.estado.value.itens.isEmpty())
        assertTrue(vm.estado.value.carregando)
        assertTrue(vm.agoraMs() > 0)
    }

    @Test
    fun falhaAoEncerrarOutrasRecarregaLista() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        api.falhaSessoes = ApiErro.Http(500, null)
        assertFalse(vm.encerrarOutras())
        assertEquals("Não foi possível encerrar as outras sessões. Tente novamente.", vm.estado.value.erroAcao)
    }

    @Test
    fun falhaAoEncerrarMantemItem() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        api.falhaSessoes = ApiErro.Http(500, null)
        assertFalse(vm.encerrar("b"))
        assertEquals("Não foi possível encerrar a sessão. Tente novamente.", vm.estado.value.erroAcao)
        assertEquals(listOf("a", "b"), vm.estado.value.itens.map { it.id })
    }

    @Test
    fun semRenovacaoDesempataPelaEntradaMaisRecente() = runTest {
        val antiga = SessaoConta("c", "2026-12-01T10:00:00Z", null, "Firefox", false)
        val nova = SessaoConta("d", "2026-12-20T10:00:00Z", null, "Safari", false)
        api.sessoes = listOf(antiga, outra, nova, atual)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        assertEquals(listOf("a", "b", "d", "c"), vm.estado.value.itens.map { it.id })
    }

    @Test
    fun respostaAtrasadaDepoisDeLimparNaoRepoeListaAnterior() = runTest {
        val espera = CompletableDeferred<Unit>()
        api.antesDeListarSessoes = { espera.await() }
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        val carga = async(start = CoroutineStart.UNDISPATCHED) { vm.carregar() }
        vm.limpar()
        espera.complete(Unit)
        carga.await()
        assertTrue(vm.estado.value.itens.isEmpty())
        assertTrue(vm.estado.value.carregando)
    }

    @Test
    fun erroAtrasadoDepoisDeLimparNaoRepoeErroDaContaAnterior() = runTest {
        val espera = CompletableDeferred<Unit>()
        api.antesDeListarSessoes = { espera.await() }
        api.falhaSessoes = ApiErro.Rede(RuntimeException("timeout"))
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        val carga = async(start = CoroutineStart.UNDISPATCHED) { vm.carregar() }
        vm.limpar()
        espera.complete(Unit)
        carga.await()
        assertNull(vm.estado.value.erro)
        assertTrue(vm.estado.value.carregando)
        assertTrue(vm.estado.value.itens.isEmpty())
    }

    @Test
    fun encerrarAtrasadoDepoisDeLimparNaoRepoeListaAnterior() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        val espera = CompletableDeferred<Unit>()
        api.antesDeListarSessoes = { espera.await() }
        val acao = async(start = CoroutineStart.UNDISPATCHED) { vm.encerrar("b") }
        vm.limpar()
        espera.complete(Unit)
        acao.await()
        assertTrue(vm.estado.value.itens.isEmpty())
        assertTrue(vm.estado.value.carregando)
        assertNull(vm.estado.value.encerrandoId)
        assertNull(vm.estado.value.erroAcao)
        assertFalse(api.chamadas.any { it.startsWith("encerrarSessao:") })
    }

    @Test
    fun encerrarOutrasAtrasadoDepoisDeLimparNaoRepoeListaAnterior() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        val espera = CompletableDeferred<Unit>()
        api.antesDeListarSessoes = { espera.await() }
        val acao = async(start = CoroutineStart.UNDISPATCHED) { vm.encerrarOutras() }
        vm.limpar()
        espera.complete(Unit)
        acao.await()
        assertTrue(vm.estado.value.itens.isEmpty())
        assertTrue(vm.estado.value.carregando)
        assertFalse(vm.estado.value.encerrandoTodas)
        assertNull(vm.estado.value.erroAcao)
    }

    @Test
    fun erroDeEncerrarAtrasadoDepoisDeLimparNaoRepoeErro() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        val espera = CompletableDeferred<Unit>()
        api.antesDeListarSessoes = { espera.await() }
        api.falhaSessoes = ApiErro.Http(500, null)
        val acao = async(start = CoroutineStart.UNDISPATCHED) { vm.encerrar("b") }
        vm.limpar()
        espera.complete(Unit)
        assertFalse(acao.await())
        assertNull(vm.estado.value.erroAcao)
        assertTrue(vm.estado.value.itens.isEmpty())
        assertTrue(vm.estado.value.carregando)
    }

    @Test
    fun erroDeEncerrarOutrasAtrasadoDepoisDeLimparNaoRepoeErro() = runTest {
        api.sessoes = listOf(atual, outra)
        val vm = SessoesContaViewModel(api, sessao, backgroundScope)
        vm.carregar()
        api.falhaEncerrarOutras = ApiErro.Http(500, null)
        val espera = CompletableDeferred<Unit>()
        api.antesDeListarSessoes = { espera.await() }
        val acao = async(start = CoroutineStart.UNDISPATCHED) { vm.encerrarOutras() }
        vm.limpar()
        espera.complete(Unit)
        assertFalse(acao.await())
        assertNull(vm.estado.value.erroAcao)
        assertTrue(vm.estado.value.itens.isEmpty())
        assertTrue(vm.estado.value.carregando)
        assertFalse(vm.estado.value.encerrandoTodas)
    }
}
