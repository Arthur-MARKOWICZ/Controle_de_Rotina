package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.Prioridade
import com.controlerotina.mobile.dominio.linkIssueGithub
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 1+3+3 da caixa de sugestões GitHub (task 3.2). */
class SugestoesGithubViewModelTest {
    private val api = FakeRotinaApi()
    private val sessao = sessaoStore(api)

    // ---- Feliz ----

    @Test
    fun carregaListaComProjetoNome() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1", projetoNome = "Rotina"), sugestaoGithub("s2", projetoId = "p2"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        assertEquals(listOf("s1", "s2"), vm.estado.value.itens.map { it.id })
        assertEquals("Rotina", vm.estado.value.itens.first().projetoNome)
        assertFalse(vm.estado.value.carregando)
        assertEquals(listOf("listarSugestoes:-"), api.chamadas)
    }

    @Test
    fun aceitarComDefaultsRemoveDaListaEAvisa() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1"), sugestaoGithub("s2"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        vm.abrirAceitar("s1")
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        assertTrue(vm.confirmarAceitar())
        assertEquals(listOf("s2"), vm.estado.value.itens.map { it.id })
        assertNull(vm.aceitar.value.sugestaoId)
        assertEquals(Triple("s1", 30, Prioridade.MEDIA), api.aceitesSugestao.single())
        assertEquals("Sugestão aceita — tarefa criada", aviso.await())
    }

    @Test
    fun descartarRemoveDaLista() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1"), sugestaoGithub("s2"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        assertTrue(vm.descartar("s1"))
        assertEquals(listOf("s2"), vm.estado.value.itens.map { it.id })
        assertEquals(listOf("s1"), api.descartesSugestao)
    }

    // ---- Anomalias ----

    @Test
    fun listaVaziaNaoFicaCarregando() = runTest {
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        assertTrue(vm.estado.value.itens.isEmpty())
        assertFalse(vm.estado.value.carregando)
        assertNull(vm.estado.value.erro)
    }

    @Test
    fun cancelarDescarteNaoChamaApiNemMudaLista() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        // UI cancela o Confirmar sem chamar descartar — a lista permanece.
        assertEquals(listOf("s1"), vm.estado.value.itens.map { it.id })
        assertTrue(api.descartesSugestao.isEmpty())
        assertTrue(api.chamadas.none { it.startsWith("descartarSugestao") })
    }

    @Test
    fun linkRejeitadoQuandoHostInvalido() {
        val ruim = sugestaoGithub("s1", url = "https://evil.example/dono/repo/issues/7")
        assertNull(linkIssueGithub(ruim.url, ruim.githubIssueNumero, ruim.githubRepo))
        val ok = sugestaoGithub("s2")
        assertEquals("https://github.com/dono/repo/issues/7", linkIssueGithub(ok.url, ok.githubIssueNumero, ok.githubRepo)?.url)
    }

    // ---- Erros ----

    @Test
    fun aceitar409AtualizaListaSemSumirIndevidoAntesDoRefresh() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1"), sugestaoGithub("s2"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        api.falhaEm = mapOf("aceitarSugestao" to erroHttp(409, "Já processada", "Sugestão GitHub já processada"))
        // Após o 409 o Fake ainda tem a lista; o recarregar traz de volta ambos.
        vm.abrirAceitar("s1")
        assertFalse(vm.confirmarAceitar())
        assertEquals("Já processada", vm.aceitar.value.erro)
        assertEquals(listOf("s1", "s2"), vm.estado.value.itens.map { it.id })
        assertTrue(api.chamadas.count { it.startsWith("listarSugestoes") } >= 2)
    }

    @Test
    fun descartar404AvisaEAtualizaLista() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        api.falhaEm = mapOf("descartarSugestao" to erroHttp(404, "Sumiu", "Sugestão GitHub não encontrada"))
        val aviso = async(start = CoroutineStart.UNDISPATCHED) { sessao.avisos.first() }
        assertFalse(vm.descartar("s1"))
        assertEquals("Sumiu", aviso.await())
        // Fake não removeu (falhou antes); refresh mantém o item.
        assertEquals(listOf("s1"), vm.estado.value.itens.map { it.id })
    }

    @Test
    fun falhaDeRedeNaCargaNaoApagaItensJaCarregados() = runTest {
        api.sugestoes = listOf(sugestaoGithub("s1"))
        val vm = SugestoesGithubViewModel(api, sessao, backgroundScope)
        vm.recarregar()
        api.falhaEm = mapOf("listarSugestoes" to ApiErro.Rede(RuntimeException("timeout")))
        vm.recarregar()
        assertEquals(listOf("s1"), vm.estado.value.itens.map { it.id })
        assertEquals(MSG_SEM_CONEXAO, vm.estado.value.erro)
    }
}
