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

/** Leitura de `lembretesMinutosAntes` em `/habitos/do-dia`. */
class LembretesHabitoApiTest {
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


    private fun item(extra: String, id: String = "h1") =
        """{"id":"$id","titulo":"Alongar","duracaoMinutos":30,"horarioPreferencial":"07:00:00","streakAtual":0,"cumprido":false,"noPlanoAprovado":false$extra}"""

    private suspend fun ler(corpo: String) = api { json(corpo) }.habitosDoDia("2026-12-07")

    @Test
    fun leOsLembretesDoDia() = runTest {
        val h = ler("[" + item(""","lembretesMinutosAntes":[0,10]""") + "]").single()
        assertEquals(listOf(0, 10), h.lembretesMinutosAntes)
        assertEquals("/habitos/do-dia", requisicoes.last().url.encodedPath)
    }

    @Test
    fun campoAusenteDeServidorAntigoViraListaVazia() = runTest {
        assertEquals(emptyList(), ler("[" + item("") + "]").single().lembretesMinutosAntes)
    }

    @Test
    fun listaVaziaContinuaVazia() = runTest {
        assertEquals(emptyList(), ler("[" + item(""","lembretesMinutosAntes":[]""") + "]").single().lembretesMinutosAntes)
    }

    @Test
    fun preservaAOrdemRecebida() = runTest {
        assertEquals(listOf(10, 5, 0), ler("[" + item(""","lembretesMinutosAntes":[10,5,0]""") + "]").single().lembretesMinutosAntes)
    }

    @Test
    fun valorDesconhecidoNaoDerrubaOParse() = runTest {
        assertEquals(listOf(15, 5), ler("[" + item(""","lembretesMinutosAntes":[15,5]""") + "]").single().lembretesMinutosAntes)
    }

    @Test
    fun habitoMetricaTambemTrazLembretes() = runTest {
        val corpo = """[{"id":"m1","titulo":"Água","tipo":"METRICA","unidade":"copos","metaDiaria":8,"valor":2,"horarioPreferencial":"08:00:00","lembretesMinutosAntes":[5],"streakAtual":0,"cumprido":true,"noPlanoAprovado":false}]"""
        val h = ler(corpo).single()
        assertEquals(TipoHabito.METRICA, h.tipo)
        assertEquals(listOf(5), h.lembretesMinutosAntes)
    }

    @Test
    fun jsonMalformadoFalhaComSerializationException() = runTest {
        assertFailsWith<kotlinx.serialization.SerializationException> { ler("[{nao-e-json") }
    }

    @Test
    fun htmlDoProxyEmDoisXxFalha() = runTest {
        val api = api { respond("<!doctype html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html")) }
        assertFailsWith<kotlinx.serialization.SerializationException> { api.habitosDoDia("2026-12-07") }
    }

    @Test
    fun erro500PropagaStatus() = runTest {
        val api = api { json("""{"status":500,"title":"Erro interno"}""", HttpStatusCode.InternalServerError) }
        assertEquals(500, assertFailsWith<ApiErro.Http> { api.habitosDoDia("2026-12-07") }.status)
    }
}
