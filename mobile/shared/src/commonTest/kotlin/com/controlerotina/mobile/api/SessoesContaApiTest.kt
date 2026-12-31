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
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private fun MockRequestHandleScope.json(
    corpo: String,
    status: HttpStatusCode = HttpStatusCode.OK,
    setCookie: String? = null,
): HttpResponseData {
    val pares = buildList {
        add(HttpHeaders.ContentType to listOf("application/json"))
        if (setCookie != null) add(HttpHeaders.SetCookie to listOf(setCookie))
    }
    return respond(corpo, status, headersOf(*pares.toTypedArray()))
}

class SessoesContaApiTest {
    private val requisicoes = mutableListOf<HttpRequestData>()

    private suspend fun api(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): KtorRotinaApi {
        val http = ApiHttp(
            MockEngine { req ->
                requisicoes += req
                when (req.url.encodedPath) {
                    "/auth/login" -> json(
                        """{"accessToken":"a1"}""",
                        setCookie = "refresh_token=r1; Path=/auth",
                    )
                    "/auth/refresh" -> json(
                        """{"accessToken":"a2"}""",
                        setCookie = "refresh_token=r2; Path=/auth",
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

    @Test
    fun listaSessoesEmGetAuthSessoes() = runTest {
        val api = api {
            json(
                """[{"id":"s1","iniciadaEm":"2026-12-12T11:14:00Z",""" +
                    """"ultimoUsoEm":null,"dispositivo":"App Android","atual":true}]""",
            )
        }
        val lista = api.listarSessoes()
        assertEquals(1, lista.size)
        assertEquals("App Android", lista[0].dispositivo)
        assertTrue(lista[0].atual)
        val req = requisicoes.last { it.url.encodedPath == "/auth/sessoes" }
        assertEquals(HttpMethod.Get, req.method)
        assertEquals("Bearer a1", req.headers[HttpHeaders.Authorization])
        assertEquals("refresh_token=r1", req.headers[HttpHeaders.Cookie])
    }

    @Test
    fun encerrarSessaoFazDelete() = runTest {
        val api = api { respond("", HttpStatusCode.NoContent) }
        api.encerrarSessao("s1")
        val req = requisicoes.last { it.url.encodedPath == "/auth/sessoes/s1" }
        assertEquals(HttpMethod.Delete, req.method)
    }

    @Test
    fun encerrarSessaoCodificaSegmentoDoPath() = runTest {
        val api = api { respond("", HttpStatusCode.NoContent) }
        api.encerrarSessao("a/b c")
        val req = requisicoes.last { it.method == HttpMethod.Delete && it.url.encodedPath.startsWith("/auth/sessoes/") }
        assertEquals("/auth/sessoes/a%2Fb%20c", req.url.encodedPath)
    }

    @Test
    fun encerrarOutrasFazPost() = runTest {
        val api = api { respond("", HttpStatusCode.NoContent) }
        api.encerrarOutrasSessoes()
        val req = requisicoes.last { it.url.encodedPath == "/auth/sessoes/revogar-outras" }
        assertEquals(HttpMethod.Post, req.method)
    }

    @Test
    fun listaVaziaDecodifica() = runTest {
        val api = api { json("[]") }
        assertTrue(api.listarSessoes().isEmpty())
    }

    @Test
    fun erroHttpNaListaViraApiErro() = runTest {
        val api = api {
            json("""{"title":"Não autorizado","status":401}""", HttpStatusCode.Unauthorized)
        }
        assertFailsWith<ApiErro> { api.listarSessoes() }
    }

    @Test
    fun erro404AoEncerrarViraApiErroHttp() = runTest {
        val api = api {
            json("""{"title":"Sessão não encontrada","status":404}""", HttpStatusCode.NotFound)
        }
        val erro = assertFailsWith<ApiErro.Http> { api.encerrarSessao("x") }
        assertEquals(404, erro.status)
    }

    @Test
    fun jsonInvalidoNaListaFalha() = runTest {
        val api = api { json("não-json") }
        assertFailsWith<Exception> { api.listarSessoes() }
    }
}
