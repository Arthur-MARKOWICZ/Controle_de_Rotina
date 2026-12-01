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
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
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

private fun HttpRequestData.corpo(): String = (body as? TextContent)?.text.orEmpty()

private val SUGESTAO_JSON = """
[{
  "id":"s1","projetoId":"p1","projetoNome":"App",
  "githubRepo":"dono/app","githubIssueNumero":12,"githubIssueId":99,
  "titulo":"Corrigir login","corpo":"detalhe","url":"https://github.com/dono/app/issues/12",
  "status":"PENDENTE","createdAt":"2026-11-12T10:00:00Z","updatedAt":"2026-11-12T10:00:00Z"
}]
""".trimIndent()

private val TAREFA_CRIADA = """
{"id":"t1","titulo":"Corrigir login","status":"PENDENTE","duracaoMinutos":30,"restanteMinutos":30}
""".trimIndent()

/** Matriz de cliente + decode para a caixa de sugestões GitHub (task 3.1). */
class SugestoesGithubApiTest {
    private val requisicoes = mutableListOf<HttpRequestData>()
    private val store = SecureTokenStoreEmMemoria()

    private suspend fun api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorRotinaApi {
        val http = ApiHttp(
            MockEngine { req ->
                requisicoes += req
                when (req.url.encodedPath) {
                    "/auth/login" -> json("""{"accessToken":"a1"}""", setCookie = "refresh_token=r1; Path=/auth")
                    "/auth/refresh" -> json("""{"accessToken":"a2"}""", setCookie = "refresh_token=r2; Path=/auth")
                    else -> handler(req)
                }
            },
            "http://api.test",
            store,
        )
        http.login("a@b.c", "x")
        return KtorRotinaApi(http)
    }

    @Test
    fun listarDecodificaComProjetoNomeEIgnoraCampoExtra() = runTest {
        val comExtra = SUGESTAO_JSON.replace("}]", ""","campoNovo":1}]""")
        val lista = api { json(comExtra) }.listarSugestoesGithub()
        assertEquals(1, lista.size)
        assertEquals("App", lista.single().projetoNome)
        assertEquals(StatusGithubSugestao.PENDENTE, lista.single().status)
        assertEquals("/integracoes/github/sugestoes", requisicoes.last().url.encodedPath)
        assertNull(requisicoes.last().url.parameters["projetoId"])
    }

    @Test
    fun listarEnviaFiltroDeProjetoQuandoInformado() = runTest {
        api { json("[]") }.listarSugestoesGithub("p1")
        assertEquals("p1", requisicoes.last().url.parameters["projetoId"])
    }

    @Test
    fun aceitarEnviaCorpoEDecodificaTarefa201() = runTest {
        val api = api { json(TAREFA_CRIADA, HttpStatusCode.Created) }
        val tarefa = api.aceitarSugestaoGithub("s1", duracaoMinutos = 45, prioridade = Prioridade.ALTA)
        val req = requisicoes.last()
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("/integracoes/github/sugestoes/s1/aceitar", req.url.encodedPath)
        assertEquals("""{"duracaoMinutos":45,"prioridade":"ALTA"}""", req.corpo())
        assertEquals("t1", tarefa.id)
    }

    @Test
    fun aceitarComNulosEnviaObjetoVazio() = runTest {
        val api = api { json(TAREFA_CRIADA, HttpStatusCode.Created) }
        api.aceitarSugestaoGithub("s1")
        assertEquals("{}", requisicoes.last().corpo())
    }

    @Test
    fun descartarAceita204SemCorpo() = runTest {
        val api = api { respond("", HttpStatusCode.NoContent) }
        api.descartarSugestaoGithub("s1")
        assertEquals(HttpMethod.Post, requisicoes.last().method)
        assertEquals("/integracoes/github/sugestoes/s1/descartar", requisicoes.last().url.encodedPath)
    }

    @Test
    fun erro404PropagaTitle() = runTest {
        val api = api {
            json("""{"status":404,"title":"Sugestão GitHub não encontrada"}""", HttpStatusCode.NotFound)
        }
        val erro = assertFailsWith<ApiErro.Http> { api.descartarSugestaoGithub("x") }
        assertEquals(404, erro.status)
        assertEquals("Sugestão GitHub não encontrada", erro.problema?.title)
    }

    @Test
    fun erro409PropagaTitleSemAlterarSessao() = runTest {
        val api = api {
            json(
                """{"status":409,"title":"Sugestão GitHub já processada","detail":"Já aceita ou descartada"}""",
                HttpStatusCode.Conflict,
            )
        }
        val erro = assertFailsWith<ApiErro.Http> { api.aceitarSugestaoGithub("s1") }
        assertEquals(409, erro.status)
        assertEquals("Sugestão GitHub já processada", erro.problema?.title)
        assertEquals("refresh_token=r1", store.ler())
    }

    @Test
    fun jsonInvalidoEm2xxFalhaNaLeitura() = runTest {
        val api = api { json("{nao-json") }
        assertFailsWith<SerializationException> { api.listarSugestoesGithub() }
    }

    @Test
    fun htmlDoProxyEm2xxFalhaNaLeituraSemAlterarSessao() = runTest {
        val api = api {
            respond("<!doctype html><html></html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
        }
        assertFailsWith<SerializationException> { api.listarSugestoesGithub() }
        assertEquals("refresh_token=r1", store.ler())
    }

    @Test
    fun respostaSemProjetoNomeFalhaNaDecodificacao() = runTest {
        val semNome = """
[{"id":"s1","projetoId":"p1","githubRepo":"dono/app","githubIssueNumero":1,"githubIssueId":1,
  "titulo":"X","corpo":"","url":"https://github.com/dono/app/issues/1","status":"PENDENTE",
  "createdAt":"2026-11-12T10:00:00Z","updatedAt":"2026-11-12T10:00:00Z"}]
""".trimIndent()
        val api = api { json(semNome) }
        val falhou = runCatching { api.listarSugestoesGithub() }.exceptionOrNull()
        assertTrue(falhou is SerializationException || falhou is IllegalArgumentException)
    }
}
