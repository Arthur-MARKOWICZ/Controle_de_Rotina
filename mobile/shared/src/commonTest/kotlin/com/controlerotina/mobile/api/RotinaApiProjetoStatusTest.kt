package com.controlerotina.mobile.api

import com.controlerotina.mobile.sessao.SecureTokenStoreEmMemoria
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val PROJETO = """{"id":"p1","nome":"Casa","status":"ARQUIVADO"}"""

/** Matriz padrão de cliente de API para arquivar e reativar projeto. */
class RotinaApiProjetoStatusTest {
    private val requisicoes = mutableListOf<HttpRequestData>()

    private suspend fun api(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): KtorRotinaApi {
        val http = ApiHttp(
            MockEngine { req ->
                requisicoes += req
                when (req.url.encodedPath) {
                    "/auth/login", "/auth/refresh" -> respond(
                        """{"accessToken":"a1"}""", HttpStatusCode.OK,
                        headersOf(
                            HttpHeaders.ContentType to listOf("application/json"),
                            HttpHeaders.SetCookie to listOf("refresh_token=r1; Path=/auth"),
                        ),
                    )
                    else -> handler(req)
                }
            },
            "http://api.test",
            SecureTokenStoreEmMemoria(),
        )
        http.login("a@b.c", "x")
        return KtorRotinaApi(http)
    }

    private fun MockRequestHandleScope.json(corpo: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(corpo, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.problema(status: HttpStatusCode, titulo: String) =
        json("""{"title":"$titulo","status":${status.value}}""", status)

    @Test
    fun arquivarPostaELeOProjeto() = runTest {
        val projeto = api { json(PROJETO) }.arquivarProjeto("p1")

        assertEquals(HttpMethod.Post, requisicoes.last().method)
        assertEquals("/projetos/p1/arquivar", requisicoes.last().url.encodedPath)
        assertEquals(StatusProjeto.ARQUIVADO, projeto.status)
    }

    @Test
    fun reativarPostaNaRotaDeReativacao() = runTest {
        api { json(PROJETO) }.reativarProjeto("p1")

        assertEquals("/projetos/p1/reativar", requisicoes.last().url.encodedPath)
    }

    @Test
    fun projetoDeOutraContaFalhaCom404() = runTest {
        val api = api { problema(HttpStatusCode.NotFound, "Projeto não encontrado") }

        val erro = assertFailsWith<ApiErro.Http> { api.arquivarProjeto("x") }

        assertEquals(404, erro.status)
        assertEquals("Projeto não encontrado", erro.problema?.title)
    }

    @Test
    fun arquivarDuasVezesFalhaCom409() = runTest {
        val api = api { problema(HttpStatusCode.Conflict, "Projeto já arquivado") }

        assertEquals(409, assertFailsWith<ApiErro.Http> { api.arquivarProjeto("p1") }.status)
    }

    @Test
    fun erroDoServidorAoReativarPropagaOStatus() = runTest {
        val api = api { problema(HttpStatusCode.InternalServerError, "Erro interno") }

        assertEquals(500, assertFailsWith<ApiErro.Http> { api.reativarProjeto("p1") }.status)
    }

    @Test
    fun semRedeFalhaComoRede() = runTest {
        val api = api { throw IOException("sem rede") }

        assertFailsWith<ApiErro.Rede> { api.arquivarProjeto("p1") }
    }

    @Test
    fun htmlDoProxyNaoViraProjeto() = runTest {
        val html = headersOf(HttpHeaders.ContentType, "text/html")
        val api = api { respond("<!doctype html>", HttpStatusCode.OK, html) }

        val erro = assertFailsWith<Exception> { api.arquivarProjeto("p1") }

        assertEquals(true, erro is SerializationException || erro is ApiErro)
    }
}
