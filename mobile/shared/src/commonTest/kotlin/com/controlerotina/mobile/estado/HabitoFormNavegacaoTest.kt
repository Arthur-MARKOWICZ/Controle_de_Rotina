package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.DiaSemana
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HabitoFormNavegacaoTest {
    private val api = FakeRotinaApi()
    private val vm = HabitoFormViewModel(api, sessaoStore(api))

    @Test
    fun abrirCriarEEditarEmpilhamDestinosDiferentes() {
        val nav = Navegacao()
        nav.selecionar(Aba.HABITOS)
        nav.abrir(Destino.HabitoForm(null))
        assertEquals(Destino.HabitoForm(null), nav.pilha.value.last())
        nav.voltar()
        nav.abrir(Destino.HabitoForm("h1"))
        assertEquals(Destino.HabitoForm("h1"), nav.pilha.value.last())
    }

    @Test
    fun voltarFechaOFormularioEMantemAAbaHabitos() {
        val nav = Navegacao()
        nav.selecionar(Aba.HABITOS)
        nav.abrir(Destino.HabitoForm(null))
        assertTrue(nav.voltar())
        assertTrue(nav.pilha.value.isEmpty())
        assertEquals(Aba.HABITOS, nav.aba.value)
    }

    @Test
    fun abrirDuasVezesOMesmoFormularioNaoEmpilhaDuplicado() {
        val nav = Navegacao()
        nav.abrir(Destino.HabitoForm("h1"))
        nav.abrir(Destino.HabitoForm("h1"))
        assertEquals(1, nav.pilha.value.size)
    }

    @Test
    fun voltarSemAlteracoesSaiDireto() = runTest {
        vm.abrir(null)
        assertTrue(vm.pedirSaida())
        assertFalse(vm.estado.value.confirmandoSaida)
    }

    @Test
    fun voltarComAlteracaoPedeConfirmacaoDeDescarte() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        assertFalse(vm.pedirSaida())
        assertTrue(vm.estado.value.confirmandoSaida)
    }

    @Test
    fun cancelarODescarteMantemOFormularioComOsDados() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.pedirSaida()
        vm.cancelarSaida()
        assertFalse(vm.estado.value.confirmandoSaida)
        assertEquals("A", vm.estado.value.valores.titulo)
    }

    @Test
    fun mudarSoAOrdemDosDiasNaoPedeConfirmacao() = runTest {
        api.habitoPorId = { habitoForm(it).copy(diasSemana = listOf(DiaSemana.SEGUNDA, DiaSemana.QUARTA)) }
        vm.abrir("h1")
        vm.definirDias(linkedSetOf(DiaSemana.QUARTA, DiaSemana.SEGUNDA))
        assertTrue(vm.pedirSaida())
    }

    @Test
    fun aposSalvarComSucessoVoltarNaoPedeConfirmacao() = runTest {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        vm.salvar()
        assertTrue(vm.pedirSaida())
    }

    @Test
    fun limparEsquecaOEstadoParaAProximaAbertura() = runTest {
        vm.abrir("h1")
        vm.limpar()
        assertFalse(vm.estado.value.aberto)
        assertEquals(null, vm.estado.value.id)
    }
}
