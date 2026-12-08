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
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private fun MockRequestHandleScope.json(corpo: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(corpo, status, headersOf(HttpHeaders.ContentType, "application/json"))

private fun HttpRequestData.corpo(): String = (body as? TextContent)?.text.orEmpty()

private const val HABITO = """{"id":"h1","titulo":"Alongar","descricao":null,"tipo":"TEMPO","status":"ATIVO",
"diasSemana":["SEGUNDA","QUARTA"],"duracaoMinutos":30,"unidade":null,"metaDiaria":null,
"horarioPreferencial":"07:00:00","lembretesMinutosAntes":[0,10],
"tags":[{"id":"t1","nome":"Saúde","cor":"#fff"}],"objetivos":[{"id":"o1","titulo":"Correr","status":"ATIVO"}],
"streakAtual":2,"melhorStreak":5,"ordem":0,"deletada":false}"""

/** Matriz padrão de cliente de API para as rotas do formulário de hábito (H-06). */
class RotinaApiHabitoTest {
    private val requisicoes = mutableListOf<HttpRequestData>()
    private val store = SecureTokenStoreEmMemoria()

    private suspend fun api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorRotinaApi {
        val http = ApiHttp(
            MockEngine { req ->
                requisicoes += req
                when (req.url.encodedPath) {
                    "/auth/login" -> respond(
                        """{"accessToken":"a1"}""", HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.SetCookie to listOf("refresh_token=r1; Path=/auth")),
                    )
                    "/auth/refresh" -> respond(
                        """{"accessToken":"a2"}""", HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.SetCookie to listOf("refresh_token=r2; Path=/auth")),
                    )
                    else -> handler(req)
                }
            },
            "http://api.test",
            store,
        )
        http.login("a@b.c", "x")
        return KtorRotinaApi(http)
    }

    private val pedido = CriarHabitoRequest(
        titulo = "Alongar", tipo = TipoHabito.TEMPO, diasSemana = listOf(DiaSemana.SEGUNDA), lembretesMinutosAntes = emptyList(),
        tagIds = emptyList(), objetivoIds = emptyList(), duracaoMinutos = 30,
    )

    @Test
    fun buscarLeHabitoCompletoDoContrato() = runTest {
        val h = api { json(HABITO) }.habito("h1")
        assertEquals("/habitos/h1", requisicoes.last().url.encodedPath)
        assertEquals(listOf(DiaSemana.SEGUNDA, DiaSemana.QUARTA), h.diasSemana)
        assertEquals("07:00:00", h.horarioPreferencial)
        assertEquals(listOf(0, 10), h.lembretesMinutosAntes)
        assertEquals("Saúde", h.tags.single().nome)
        assertEquals(StatusObjetivo.ATIVO, h.objetivos.single().status)
        assertNull(h.descricao)
    }

    @Test
    fun criarEnviaPostComOsCamposObrigatoriosMesmoQuandoVazios() = runTest {
        api { json(HABITO, HttpStatusCode.Created) }.criarHabito(pedido)
        val req = requisicoes.last()
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("/habitos", req.url.encodedPath)
        assertEquals(
            """{"titulo":"Alongar","tipo":"TEMPO","diasSemana":["SEGUNDA"],"lembretesMinutosAntes":[],"tagIds":[],"objetivoIds":[],"duracaoMinutos":30}""",
            req.corpo(),
        )
    }

    @Test
    fun atualizarEnviaPatchEPreservaNuloExplicitoParaLimparHorario() = runTest {
        val campos = JsonObject(mapOf("horarioPreferencial" to JsonNull, "titulo" to JsonPrimitive("Novo")))
        api { json(HABITO) }.atualizarHabito("h1", campos)
        val req = requisicoes.last()
        assertEquals(HttpMethod.Patch, req.method)
        assertEquals("/habitos/h1", req.url.encodedPath)
        assertEquals("""{"horarioPreferencial":null,"titulo":"Novo"}""", req.corpo())
    }

    @Test
    fun excluirEnviaDeleteEAceita204() = runTest {
        api { respond("", HttpStatusCode.NoContent) }.excluirHabito("h1")
        assertEquals(HttpMethod.Delete, requisicoes.last().method)
        assertEquals("/habitos/h1", requisicoes.last().url.encodedPath)
    }

    @Test
    fun listarTagsLeListaSimples() = runTest {
        val tags = api { json("""[{"id":"t1","nome":"Saúde","cor":"#fff","createdAt":"x","updatedAt":"y"}]""") }.listarTags()
        assertEquals(listOf(Tag("t1", "Saúde", "#fff")), tags)
        assertEquals("/tags", requisicoes.last().url.encodedPath)
    }

    @Test
    fun listarObjetivosPedeSoAtivosNumaPagina() = runTest {
        val corpo = """{"content":[{"id":"o1","titulo":"Correr","status":"ATIVO","progresso":null}],"page":{"size":100,"number":0,"totalElements":1,"totalPages":1}}"""
        val objetivos = api { json(corpo) }.listarObjetivosAtivos()
        assertEquals(listOf(Objetivo("o1", "Correr", StatusObjetivo.ATIVO)), objetivos)
        val url = requisicoes.last().url
        assertEquals(listOf("ATIVO"), url.parameters.getAll("status"))
        assertEquals("100", url.parameters["size"])
    }

    @Test
    fun erro400TrazErrosDeCampoDoServidor() = runTest {
        val api = api {
            json(
                """{"status":400,"title":"Dados inválidos","errors":[{"property":"titulo","message":"tamanho"}]}""",
                HttpStatusCode.BadRequest,
            )
        }
        val erro = assertFailsWith<ApiErro.Http> { api.criarHabito(pedido) }
        assertEquals(400, erro.status)
        assertEquals("titulo", erro.problema?.errors?.single()?.property)
    }

    @Test
    fun erro401RenovaERepeteUmaVez() = runTest {
        var tentativas = 0
        val api = api { tentativas++; if (tentativas == 1) json("{}", HttpStatusCode.Unauthorized) else json(HABITO) }
        assertEquals("h1", api.habito("h1").id)
        assertEquals(2, tentativas)
        assertEquals(1, requisicoes.count { it.url.encodedPath == "/auth/refresh" })
    }

    @Test
    fun erro404TrazTitleDoProblema() = runTest {
        val api = api { json("""{"status":404,"title":"Hábito não encontrado"}""", HttpStatusCode.NotFound) }
        val erro = assertFailsWith<ApiErro.Http> { api.habito("x") }
        assertEquals(404, erro.status)
        assertEquals("Hábito não encontrado", erro.problema?.title)
    }

    @Test
    fun erro409PropagaTitleSemAlterarSessao() = runTest {
        val api = api { json("""{"status":409,"title":"Conflito","detail":"Hábito já existe"}""", HttpStatusCode.Conflict) }
        val erro = assertFailsWith<ApiErro.Http> { api.criarHabito(pedido) }
        assertEquals(409, erro.status)
        assertEquals("Hábito já existe", erro.message)
        assertEquals("refresh_token=r1", store.ler())
    }

    @Test
    fun erro500SemCorpoViraHttpComStatus() = runTest {
        val api = api { respond("", HttpStatusCode.InternalServerError) }
        assertEquals(500, assertFailsWith<ApiErro.Http> { api.excluirHabito("h1") }.status)
    }

    @Test
    fun timeoutViraErroDeRede() = runTest {
        val api = api { throw IOException("timeout") }
        assertFailsWith<ApiErro.Rede> { api.listarTags() }
    }

    @Test
    fun htmlDoProxyEm2xxFalhaNaLeituraSemAlterarSessao() = runTest {
        val api = api { respond("<!doctype html><html></html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html")) }
        assertFailsWith<SerializationException> { api.habito("h1") }
        assertEquals("refresh_token=r1", store.ler())
    }
}
