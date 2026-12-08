package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.EntradaAgenda
import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class AgendaHabitosTest {
    private val memoria = PreferenciasEmMemoria()
    private val agenda = AgendaHabitos(memoria)
    private val agora = Instant.parse("2026-11-13T10:00:00Z")

    private fun e(chave: String, alvo: String = "2026-11-13T12:00:00Z") =
        EntradaAgenda(chave, "h1", "Ler", "2026-11-13", 0, alvo)

    @Test
    fun deveGravarELerDeVolta() = runTest {
        val a = e("h1|2026-11-13|0", "2026-11-13T12:00:00Z").copy(cumprido = true)
        agenda.atualizar(agora) { listOf(a) }
        assertEquals(listOf(a), AgendaHabitos(memoria).listar())
        assertEquals(a, agenda.obter(a.chave))
    }

    @Test
    fun deveDevolverAgendaVaziaQuandoNaoHaNadaGravado() = runTest {
        assertTrue(agenda.listar().isEmpty())
        assertNull(agenda.obter("x"))
    }

    @Test
    fun deveDevolverVazioSemExcecaoQuandoJsonInvalidoOuEmBranco() = runTest {
        memoria.salvar("lembrete.avisosHabito", "<html>proxy</html>")
        assertTrue(agenda.listar().isEmpty())
        memoria.salvar("lembrete.avisosHabito", "  ")
        assertTrue(agenda.listar().isEmpty())
        memoria.salvar("lembrete.avisosHabito", """{"nao":"lista"}""")
        assertTrue(agenda.listar().isEmpty())
    }

    @Test
    fun deveIgnorarCamposDesconhecidosDeOutraVersao() = runTest {
        memoria.salvar(
            "lembrete.avisosHabito",
            """[{"chave":"k","habitoId":"h","titulo":"T","dia":"2026-11-13","antecedencia":0,"alvo":"2026-11-13T12:00:00Z","novo":1}]""",
        )
        assertEquals("k", agenda.listar().single().chave)
    }

    @Test
    fun devePodarEntradasComMaisDeUmDia() = runTest {
        val velha = e("velha", "2026-11-12T09:59:00Z")
        val recente = e("recente", "2026-11-12T10:01:00Z")
        val resultado = agenda.atualizar(agora) { listOf(velha, recente) }
        assertEquals(listOf("recente"), resultado.map { it.chave })
        assertEquals(listOf("recente"), agenda.listar().map { it.chave })
    }

    @Test
    fun deveLimparTudoEManterIsolamentoParaOProximoUsuario() = runTest {
        agenda.atualizar(agora) { listOf(e("a")) }
        agenda.limpar()
        assertTrue(agenda.listar().isEmpty())
        assertNull(memoria.ler("lembrete.avisosHabito"))
        assertTrue(AgendaHabitos(memoria).listar().isEmpty())
    }

    @Test
    fun deveRemoverAChaveQuandoAListaFicaVazia() = runTest {
        agenda.atualizar(agora) { listOf(e("a")) }
        agenda.atualizar(agora) { emptyList() }
        assertNull(memoria.ler("lembrete.avisosHabito"))
    }
}
