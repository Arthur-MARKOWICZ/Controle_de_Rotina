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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun MockRequestHandleScope.json(corpo: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(corpo, status, headersOf(HttpHeaders.ContentType, "application/json"))

private fun HttpRequestData.corpo(): String = (body as? TextContent)?.text.orEmpty()

private const val METRICA_JSON = """{"habitoId":"h1","data":"2026-11-12","valor":17,"metaDia":20,"estado":"PARCIAL","superou":false,"xpDoDia":9,"xpAnterior":6,"streakAtual":2,"melhorStreak":4,"progresso":{"xpTotal":100,"nivel":2,"xpNoNivel":10,"xpParaProximoNivel":90}}"""

/** Rotas de lançamento do hábito por quantidade contra o formato real do backend. */
class MetricaApiTest {
    private val requisicoes = mutableListOf<HttpRequestData>()
    private var refreshes = 0

    private suspend fun api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorRotinaApi {
        val http = ApiHttp(
            MockEngine { req ->
                requisicoes += req
                when (req.url.encodedPath) {
                    "/auth/login" -> json("""{"accessToken":"a1"}""")
                    "/auth/refresh" -> { refreshes += 1; json("""{"accessToken":"a2"}""") }
                    else -> handler(req)
                }
            },
            "http://api.test",
            SecureTokenStoreEmMemoria("refresh_token=r1"),
        )
        http.login("a@b.c", "x")
        return KtorRotinaApi(http)
    }

    @Test
    fun lancarEnviaDeltaEDesserializaOProgresso() = runTest {
        val api = api { json(METRICA_JSON) }
        val r = api.lancarMetrica("h1", 5)
        val req = requisicoes.last()
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("/habitos/h1/metrica/lancamentos", req.url.encodedPath)
        assertEquals("""{"delta":5}""", req.corpo())
        assertEquals(17, r.valor)
        assertEquals(EstadoMetrica.PARCIAL, r.estado)
        assertEquals(9, r.xpDoDia)
        assertEquals(2, r.progresso?.nivel)
    }

    @Test
    fun definirValorUsaPutComValorExato() = runTest {
        val api = api { json(METRICA_JSON.replace("\"valor\":17", "\"valor\":25")) }
        val r = api.definirValorMetrica("h1", 25)
        val req = requisicoes.last()
        assertEquals(HttpMethod.Put, req.method)
        assertEquals("/habitos/h1/metrica/dia", req.url.encodedPath)
        assertEquals("""{"valor":25}""", req.corpo())
        assertEquals(25, r.valor)
    }

    @Test
    fun erro400PropagaTitleDoServidor() = runTest {
        val api = api { json("""{"status":400,"title":"Delta inválido"}""", HttpStatusCode.BadRequest) }
        val erro = assertFailsWith<ApiErro.Http> { api.lancarMetrica("h1", 0) }
        assertEquals(400, erro.status)
        assertEquals("Delta inválido", erro.problema?.title)
    }

    @Test
    fun access401RenovaERepeteOLancamentoUmaVez() = runTest {
        var chamadas = 0
        val api = api {
            chamadas += 1
            if (chamadas == 1) json("""{"status":401,"title":"Não autorizado"}""", HttpStatusCode.Unauthorized) else json(METRICA_JSON)
        }
        assertEquals(17, api.lancarMetrica("h1", 5).valor)
        assertEquals(1, refreshes)
        assertEquals(2, chamadas)
    }

    @Test
    fun erro404DeHabitoDeOutroUsuario() = runTest {
        val api = api { json("""{"status":404,"title":"Hábito não encontrado"}""", HttpStatusCode.NotFound) }
        val erro = assertFailsWith<ApiErro.Http> { api.definirValorMetrica("x", 3) }
        assertEquals(404, erro.status)
        assertEquals("Hábito não encontrado", erro.problema?.title)
    }

    @Test
    fun erro409HabitoNaoEDeMetrica() = runTest {
        val api = api { json("""{"status":409,"title":"Hábito não é de métrica"}""", HttpStatusCode.Conflict) }
        val erro = assertFailsWith<ApiErro.Http> { api.lancarMetrica("h1", 1) }
        assertEquals(409, erro.status)
        assertEquals("Hábito não é de métrica", erro.problema?.title)
    }

    @Test
    fun erro500PropagaStatus() = runTest {
        val api = api { json("""{"status":500,"title":"Erro interno"}""", HttpStatusCode.InternalServerError) }
        assertEquals(500, assertFailsWith<ApiErro.Http> { api.lancarMetrica("h1", 1) }.status)
    }

    @Test
    fun timeoutViraErroDeRede() = runTest {
        val api = api { throw IOException("timeout") }
        assertFailsWith<ApiErro.Rede> { api.lancarMetrica("h1", 1) }
    }

    @Test
    fun htmlDoProxyEmDoisXxNaoViraMetrica() = runTest {
        val api = api { respond("<!doctype html><html></html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html")) }
        assertFailsWith<kotlinx.serialization.SerializationException> { api.lancarMetrica("h1", 1) }
    }

    @Test
    fun jsonInvalidoEmDoisXxFalha() = runTest {
        val api = api { json("{nao-e-json") }
        assertFailsWith<kotlinx.serialization.SerializationException> { api.definirValorMetrica("h1", 1) }
    }

    @Test
    fun habitoTempoSemCamposDeMetricaContinuaDesserializando() = runTest {
        val api = api {
            json("""[{"id":"h1","titulo":"Correr","duracaoMinutos":30,"streakAtual":1,"cumprido":false,"noPlanoAprovado":false}]""")
        }
        val h = api.habitosDoDia("2026-11-12").single()
        assertEquals(TipoHabito.TEMPO, h.tipo)
        assertEquals(30, h.duracaoMinutos)
        assertNull(h.valor)
        assertTrue(!h.ehMetrica)
    }

    @Test
    fun habitoMetricaComDuracaoNulaDesserializa() = runTest {
        val api = api {
            json("""[{"id":"h2","titulo":"Ler","tipo":"METRICA","duracaoMinutos":null,"unidade":"págs","metaDiaria":20,"valor":12,"estado":"PARCIAL","superou":false,"xpDoDia":6,"streakAtual":1,"cumprido":true,"noPlanoAprovado":false}]""")
        }
        val h = api.habitosDoDia("2026-11-12").single()
        assertTrue(h.ehMetrica)
        assertEquals(0, h.duracaoMinutos)
        assertEquals(12, h.valor)
        assertEquals("págs", h.unidade)
    }
}
