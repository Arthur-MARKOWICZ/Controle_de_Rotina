package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.Objetivo
import com.controlerotina.mobile.api.ObjetivoResumo
import com.controlerotina.mobile.api.StatusObjetivo
import com.controlerotina.mobile.api.Tag
import com.controlerotina.mobile.api.TagResumo
import com.controlerotina.mobile.api.Habito
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Seletores de tag e objetivo e o reagendamento de lembretes ao salvar (tarefa 3.5). */
class HabitoFormOpcoesTest {
    private val api = FakeRotinaApi()
    private val mudancas = mutableListOf<Habito?>()
    private val vm = HabitoFormViewModel(api, sessaoStore(api)) { mudancas += it }

    private suspend fun abrirValido() {
        vm.abrir(null)
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
    }

    @Test
    fun listasVaziasFicamVaziasESalvarContinuaPossivel() = runTest {
        abrirValido()
        assertTrue(vm.estado.value.tags.isEmpty())
        assertTrue(vm.estado.value.objetivos.isEmpty())
        assertTrue(vm.salvar())
    }

    @Test
    fun carregaTagsEObjetivosAtivosAoAbrir() = runTest {
        api.tagsDisponiveis = listOf(Tag("t1", "Saúde", "#fff"))
        api.objetivosDisponiveis = listOf(Objetivo("o1", "Correr", StatusObjetivo.ATIVO))
        vm.abrir(null)
        assertEquals(listOf("t1"), vm.estado.value.tags.map { it.id })
        assertEquals(listOf("o1"), vm.estado.value.objetivos.map { it.id })
        assertNull(vm.estado.value.erroOpcoes)
    }

    @Test
    fun selecaoMultiplaEAlternarDeselecionaEEnviaOsIds() = runTest {
        api.tagsDisponiveis = listOf(Tag("t1", "Saúde", "#fff"), Tag("t2", "Casa", "#000"))
        api.objetivosDisponiveis = listOf(Objetivo("o1", "Correr", StatusObjetivo.ATIVO))
        abrirValido()
        vm.alternarTag("t1"); vm.alternarTag("t2"); vm.alternarTag("t1"); vm.alternarObjetivo("o1")
        assertEquals(setOf("t2"), vm.estado.value.valores.tagIds)
        assertTrue(vm.estado.value.alterado)
        vm.salvar()
        val p = api.habitosCriados.single()
        assertEquals(listOf("t2"), p.tagIds)
        assertEquals(listOf("o1"), p.objetivoIds)
    }

    @Test
    fun falhaAoCarregarOpcoesAvisaMasNaoBloqueiaOFormulario() = runTest {
        api.falhaEm = mapOf("tags" to erroDeRede())
        abrirValido()
        assertEquals(MSG_OPCOES_INDISPONIVEIS, vm.estado.value.erroOpcoes)
        api.falhaEm = emptyMap()
        assertTrue(vm.salvar())
    }

    @Test
    fun tagRemovidaNoServidorContinuaSelecionadaPeloNomeDoHabitoEPodeSerDesmarcada() = runTest {
        api.habitoPorId = { habitoForm(it).copy(tags = listOf(TagResumo("velha", "Antiga", "#111"))) }
        api.tagsDisponiveis = listOf(Tag("t1", "Saúde", "#fff"))
        vm.abrir("h1")
        assertEquals(setOf("velha"), vm.estado.value.valores.tagIds)
        assertEquals("Antiga", vm.estado.value.nomesTags["velha"])
        vm.alternarTag("velha")
        assertTrue(vm.estado.value.valores.tagIds.isEmpty())
        assertTrue(vm.estado.value.alterado)
    }

    @Test
    fun servidorRecusaTagInexistenteNoSalvarMantendoAEscolha() = runTest {
        api.tagsDisponiveis = listOf(Tag("t1", "Saúde", "#fff"))
        abrirValido()
        vm.alternarTag("t1")
        api.falhaEm = mapOf("criarHabito" to erroHttp(404, "Tag não encontrada"))
        assertFalse(vm.salvar())
        assertEquals("Tag não encontrada", vm.estado.value.erroServidor)
        assertEquals(setOf("t1"), vm.estado.value.valores.tagIds)
    }

    @Test
    fun objetivoJaVinculadoMasConcluidoApareceNoResumoDoHabito() = runTest {
        api.habitoPorId = { habitoForm(it).copy(objetivos = listOf(ObjetivoResumo("o9", "Maratona", StatusObjetivo.CONCLUIDO))) }
        vm.abrir("h1")
        assertEquals("Maratona", vm.estado.value.titulosObjetivos["o9"])
        assertTrue(vm.estado.value.objetivos.isEmpty())
    }

    @Test
    fun salvarComSucessoAvisaParaReagendarOsLembretesUmaVez() = runTest {
        abrirValido()
        vm.alterar { it.copy(horario = "07:00", lembretes = setOf(0)) }
        assertTrue(vm.salvar())
        assertEquals(1, mudancas.size)
        assertEquals(listOf(0), api.habitosCriados.single().lembretesMinutosAntes)
    }

    @Test
    fun validacaoOuFalhaNaoReagendamLembretes() = runTest {
        vm.abrir(null)
        vm.salvar()
        api.falhaEm = mapOf("criarHabito" to erroHttp(500))
        vm.alterar { it.copy(titulo = "A") }
        vm.definirDias(setOf(DiaSemana.SEGUNDA))
        vm.salvar()
        assertTrue(mudancas.isEmpty())
    }

    private fun erroDeRede() = com.controlerotina.mobile.api.ApiErro.Rede(RuntimeException("x"))
}
