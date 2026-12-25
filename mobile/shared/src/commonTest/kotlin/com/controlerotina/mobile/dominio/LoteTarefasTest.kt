package com.controlerotina.mobile.dominio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoteTarefasTest {
    @Test
    fun rotuloUmaSelecionada() {
        assertEquals("1 selecionada", rotuloSelecaoLote(1, false))
    }

    @Test
    fun rotuloVariasSelecionadas() {
        assertEquals("3 selecionadas", rotuloSelecaoLote(3, false))
    }

    @Test
    fun rotuloFiltro() {
        assertEquals("Todas do filtro", rotuloSelecaoLote(0, true))
    }

    @Test
    fun quantidadeUsaVisiveisNoFiltro() {
        assertEquals(8, quantidadeSelecaoLote(2, 8, true))
        assertEquals(2, quantidadeSelecaoLote(2, 8, false))
    }

    @Test
    fun podeAplicarComSelecao() {
        assertTrue(podeAplicarLote(1, false, false))
    }

    @Test
    fun naoPodeAplicarSemSelecao() {
        assertFalse(podeAplicarLote(0, false, false))
    }

    @Test
    fun naoPodeAplicarQuandoOcupado() {
        assertFalse(podeAplicarLote(2, false, true))
    }

    @Test
    fun filtroPermiteAplicarSemIds() {
        assertTrue(podeAplicarLote(0, true, false))
    }

    @Test
    fun desfazerSoNaExclusao() {
        assertEquals(listOf("a"), idsParaDesfazer(true, listOf("a")))
        assertEquals(emptyList(), idsParaDesfazer(false, listOf("a")))
    }

    @Test
    fun mensagemUsaTituloOuId() {
        assertEquals("A: bloqueada", mensagemFalhaLote("A", "1", "bloqueada"))
        assertEquals("1: bloqueada", mensagemFalhaLote(null, "1", "bloqueada"))
    }

    @Test
    fun rotuloZeroSemFiltro() {
        assertEquals("0 selecionadas", rotuloSelecaoLote(0, false))
    }

    @Test
    fun filtroMarcaQualquerTarefa() {
        assertTrue(tarefaSelecionadaNoLote("2", setOf("1"), true))
        assertTrue(tarefaSelecionadaNoLote("1", setOf("1"), false))
        assertFalse(tarefaSelecionadaNoLote("2", setOf("1"), false))
    }

    @Test
    fun barraSoComSelecao() {
        assertTrue(mostrarBarraLote(true, 1, false))
        assertTrue(mostrarBarraLote(true, 0, true))
        assertFalse(mostrarBarraLote(true, 0, false))
        assertFalse(mostrarBarraLote(false, 2, false))
    }

    @Test
    fun resultadoLoteApareceSemSelecao() {
        assertTrue(mostrarResultadoLote(1, 0))
        assertTrue(mostrarResultadoLote(0, 2))
        assertFalse(mostrarResultadoLote(0, 0))
    }

    @Test
    fun confirmacaoExclusaoUsaContagemOuFiltro() {
        assertEquals("2 tarefa(s) serão excluídas.", textoConfirmacaoExclusao(2, false))
        assertEquals("Todas as tarefas do filtro serão excluídas.", textoConfirmacaoExclusao(0, true))
    }

    @Test
    fun pedidoPrazoIgnoraVazio() {
        assertEquals(null, pedidoPrazoLote("  "))
        assertEquals("2030-01-01T00:00:00Z", pedidoPrazoLote("2030-01-01T00:00:00Z")?.prazo)
    }

    @Test
    fun idsVisiveisIncluemFilhosExpandidos() {
        val pai = tarefaDominio("p", temFilhos = true)
        val filho = tarefaDominio("f")
        assertEquals(listOf("p"), idsVisiveisLote(listOf(pai), mapOf("p" to listOf(filho)), emptySet()))
        assertEquals(
            listOf("p", "f"),
            idsVisiveisLote(listOf(pai), mapOf("p" to listOf(filho)), setOf("p")),
        )
    }

    @Test
    fun exclusaoContaFilhosNaoSelecionados() {
        val pai = tarefaDominio("p", temFilhos = true)
        val filho = tarefaDominio("f")
        assertEquals(2, contarAfetadasExclusaoLote(listOf(pai), mapOf("p" to listOf(filho))))
        assertEquals(2, contarAfetadasExclusaoLote(listOf(pai, filho), mapOf("p" to listOf(filho))))
    }

    @Test
    fun pedidoPrazoNuloEhIgnorado() {
        assertEquals(null, pedidoPrazoLote(null))
    }

    @Test
    fun idsVisiveisSemFilhosCarregados() {
        val pai = tarefaDominio("p", temFilhos = true)
        assertEquals(listOf("p"), idsVisiveisLote(listOf(pai), emptyMap(), setOf("p")))
    }

    @Test
    fun exclusaoSemFilhosCarregadosContaSoOPai() {
        val pai = tarefaDominio("p", temFilhos = true)
        assertEquals(1, contarAfetadasExclusaoLote(listOf(pai), emptyMap()))
        assertEquals(1, contarAfetadasExclusaoLote(listOf(tarefaDominio("s")), emptyMap()))
    }

    @Test
    fun rotuloBotaoSelecaoAlterna() {
        assertEquals("Selecionar", rotuloBotaoSelecao(false))
        assertEquals("Cancelar", rotuloBotaoSelecao(true))
    }

    @Test
    fun paddingMaiorNoModoSelecao() {
        assertEquals(96, paddingFundoLista(false))
        assertEquals(220, paddingFundoLista(true))
        assertEquals(220, paddingFundoLista(true))
    }

    @Test
    fun expandidoSoQuandoTemFilhos() {
        assertEquals(null, expandidoDoCard(false, true))
        assertEquals(true, expandidoDoCard(true, true))
        assertEquals(false, expandidoDoCard(true, false))
    }

    @Test
    fun quantidadeExclusaoUsaFiltroOuCascata() {
        val pai = tarefaDominio("p", temFilhos = true)
        val filho = tarefaDominio("f")
        assertEquals(8, quantidadeExclusaoLote(true, 8, listOf(pai), mapOf("p" to listOf(filho))))
        assertEquals(2, quantidadeExclusaoLote(false, 8, listOf(pai), mapOf("p" to listOf(filho))))
    }

    @Test
    fun tituloDialogoTagsAlterna() {
        assertEquals("Adicionar tag", tituloDialogoTags(true))
        assertEquals("Remover tag", tituloDialogoTags(false))
    }
}

private fun tarefaDominio(id: String, temFilhos: Boolean = false) =
    com.controlerotina.mobile.api.Tarefa(
        id = id,
        titulo = "T$id",
        status = com.controlerotina.mobile.api.StatusTarefa.PENDENTE,
        duracaoMinutos = 30,
        restanteMinutos = 30,
        temFilhos = temFilhos,
    )
