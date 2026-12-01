package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.PreviaIssueGithub
import com.controlerotina.mobile.api.StatusProjeto
import com.controlerotina.mobile.api.Tarefa
import com.controlerotina.mobile.api.jsonApi
import com.controlerotina.mobile.estado.projeto
import com.controlerotina.mobile.estado.tarefa
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CriarIssueGithubTest {

    private val projetoComRepo = projeto("p1").copy(githubRepoId = 10, githubRepo = "dono/app")
    private val tarefaDoProjeto = tarefa("t1").copy(projetoId = "p1")

    @Test
    fun projetoAtivoComRepoETarefaSemIssuePodeCriar() {
        assertTrue(podeCriarIssueGithub(tarefaDoProjeto, projetoComRepo))
    }

    @Test
    fun tarefaJaVinculadaNaoPodeCriar() {
        val vinculada = tarefaDoProjeto.copy(githubRepo = "dono/app", githubIssueNumero = 12, githubIssueUrl = "https://github.com/dono/app/issues/12")
        assertFalse(podeCriarIssueGithub(vinculada, projetoComRepo))
    }

    @Test
    fun semProjetoOuProjetoSemRepoNaoPodeCriar() {
        assertFalse(podeCriarIssueGithub(tarefaDoProjeto, null))
        assertFalse(podeCriarIssueGithub(tarefaDoProjeto, projeto("p1")))
        assertFalse(podeCriarIssueGithub(tarefaDoProjeto, projetoComRepo.copy(githubRepo = " ")))
    }

    @Test
    fun tarefaApagadaOuProjetoArquivadoNaoPodeCriar() {
        assertFalse(podeCriarIssueGithub(tarefaDoProjeto.copy(deletada = true), projetoComRepo))
        assertFalse(podeCriarIssueGithub(tarefaDoProjeto, projetoComRepo.copy(status = StatusProjeto.ARQUIVADO)))
    }

    @Test
    fun projetoDeOutraTarefaNaoLiberaOBotao() {
        assertFalse(podeCriarIssueGithub(tarefaDoProjeto.copy(projetoId = "p2"), projetoComRepo))
    }

    @Test
    fun mensagensDeErroPorStatusETitulo() {
        assertEquals("Esta tarefa já tem uma issue.", mensagemErroIssueGithub(409, "Tarefa já ligada a uma issue"))
        assertEquals("O projeto desta tarefa não tem repositório do GitHub.", mensagemErroIssueGithub(422, null))
        assertTrue(mensagemErroIssueGithub(502, TITULO_PERMISSAO_GITHUB).contains("permissão Issues"))
        assertEquals("Não foi possível falar com o GitHub. Tente novamente.", mensagemErroIssueGithub(502, "GitHub indisponível"))
        assertEquals("Não foi possível falar com o GitHub. Tente novamente.", mensagemErroIssueGithub(null, null))
        assertTrue(mensagemErroIssueGithub(503, null).contains("não está disponível"))
    }

    @Test
    fun respostaDaCriacaoDecodificaATarefaComOVinculo() {
        val json = """{"id":"t1","titulo":"T","status":"PENDENTE","githubRepo":"dono/app","githubIssueNumero":42,""" +
            """"githubIssueUrl":"https://github.com/dono/app/issues/42","githubIssueId":999,"campoNovo":1}"""
        val tarefa = jsonApi.decodeFromString(Tarefa.serializer(), json)
        assertEquals(42, tarefa.githubIssueNumero)
        assertEquals(999L, tarefa.githubIssueId)
        assertEquals("Issue #42", linkIssueGithub(tarefa)?.rotulo)
    }

    @Test
    fun respostaAntigaSemGithubIssueIdDecodificaComNull() {
        val json = """{"id":"t1","titulo":"T","status":"PENDENTE","githubRepo":"dono/app","githubIssueNumero":7,""" +
            """"githubIssueUrl":"https://github.com/dono/app/issues/7"}"""
        val tarefa = jsonApi.decodeFromString(Tarefa.serializer(), json)
        assertNull(tarefa.githubIssueId)
        assertEquals(7, tarefa.githubIssueNumero)
    }

    @Test
    fun previaSemCorpoDecodificaComCorpoVazio() {
        val previa = jsonApi.decodeFromString(PreviaIssueGithub.serializer(), """{"repo":"dono/app","privado":true,"titulo":"T"}""")
        assertEquals("", previa.corpo)
    }
}
