package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.Projeto
import com.controlerotina.mobile.api.jsonApi
import com.controlerotina.mobile.estado.projeto
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RepoGithubTest {

    @Test
    fun deveMostrarRepoLigado() {
        assertEquals("dono/app", rotuloRepoGithub(projeto("1").copy(githubRepoId = 10, githubRepo = "dono/app")))
    }

    @Test
    fun naoDeveMostrarSemRepo() {
        assertNull(rotuloRepoGithub(projeto("1")))
    }

    @Test
    fun naoDeveMostrarRepoVazio() {
        assertNull(rotuloRepoGithub(projeto("1").copy(githubRepoId = 10, githubRepo = "")))
    }

    @Test
    fun deveDecodificarRespostaAntigaSemOsCampos() {
        val antigo = jsonApi.decodeFromString(Projeto.serializer(), """{"id":"p1","nome":"Antigo"}""")

        assertNull(antigo.githubRepoId)
        assertNull(rotuloRepoGithub(antigo))
    }

    @Test
    fun deveDecodificarRepoLigado() {
        val ligado = jsonApi.decodeFromString(
            Projeto.serializer(),
            """{"id":"p1","nome":"Site","githubRepoId":1234567890123,"githubRepo":"dono/app"}""",
        )

        assertEquals(1234567890123L, ligado.githubRepoId)
        assertEquals("dono/app", rotuloRepoGithub(ligado))
    }

    @Test
    fun githubRepoIdComoTextoDeveFalharNaDecodificacao() {
        assertFailsWith<SerializationException> {
            jsonApi.decodeFromString(Projeto.serializer(), """{"id":"p1","nome":"X","githubRepoId":"dono/app"}""")
        }
    }

    @Test
    fun nomeSoComEspacosNaoDeveAparecer() {
        assertNull(rotuloRepoGithub(projeto("1").copy(githubRepoId = 10, githubRepo = "   ")))
    }

    @Test
    fun nomeSemIdDeveContinuarAparecendo() {
        assertEquals("dono/app", rotuloRepoGithub(projeto("1").copy(githubRepoId = null, githubRepo = "dono/app")))
    }
}
