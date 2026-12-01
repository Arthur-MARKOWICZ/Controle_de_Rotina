package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.Tarefa
import com.controlerotina.mobile.api.jsonApi
import com.controlerotina.mobile.estado.tarefa
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IssueGithubTest {

    private val url = "https://github.com/dono/repo/issues/12"
    private fun vinculada(urlIssue: String? = url, numero: Int? = 12, repo: String? = "dono/repo") =
        tarefa("1").copy(githubRepo = repo, githubIssueNumero = numero, githubIssueUrl = urlIssue)

    @Test
    fun deveMontarLinkParaVinculoValido() {
        assertEquals(
            LinkIssue(url = url, rotulo = "Issue #12", descricao = "Abrir issue dono/repo#12 no GitHub"),
            linkIssueGithub(vinculada()),
        )
    }

    @Test
    fun naoDeveMontarLinkSemVinculo() {
        assertNull(linkIssueGithub(tarefa("1")))
    }

    @Test
    fun naoDeveMontarLinkQuandoNumeroFalta() {
        assertNull(linkIssueGithub(vinculada(numero = null)))
    }

    @Test
    fun naoDeveMontarLinkComUrlVazia() {
        assertNull(linkIssueGithub(vinculada(urlIssue = "")))
    }

    @Test
    fun deveDecodificarRespostaAntigaSemOsCamposDeVinculo() {
        val json = """{"id":"t1","titulo":"Antiga","status":"PENDENTE"}"""

        val decodificada = jsonApi.decodeFromString(Tarefa.serializer(), json)

        assertNull(decodificada.githubIssueUrl)
        assertNull(decodificada.githubIssueId)
        assertNull(linkIssueGithub(decodificada))
    }

    @Test
    fun deveRecusarEsquemaJavascript() {
        assertNull(linkIssueGithub(vinculada(urlIssue = "javascript:alert(1)")))
    }

    @Test
    fun deveRecusarHttpSemTls() {
        assertNull(linkIssueGithub(vinculada(urlIssue = "http://github.com/dono/repo/issues/12")))
    }

    @Test
    fun deveRecusarOutroHostInclusivePrefixoEnganoso() {
        assertNull(linkIssueGithub(vinculada(urlIssue = "https://evil.example/dono/repo/issues/12")))
        assertNull(linkIssueGithub(vinculada(urlIssue = "https://github.com.evil.example/x")))
    }

    @Test
    fun deveMontarLinkDiretoParaSugestaoComUrlSegura() {
        assertEquals(
            LinkIssue(url = url, rotulo = "Issue #12", descricao = "Abrir issue dono/repo#12 no GitHub"),
            linkIssueGithub(url, 12, "dono/repo"),
        )
        assertNull(linkIssueGithub("https://evil.example/x", 12, "dono/repo"))
    }
}
