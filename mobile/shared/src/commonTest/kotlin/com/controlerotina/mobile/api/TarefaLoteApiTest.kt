package com.controlerotina.mobile.api

import com.controlerotina.mobile.sessao.SecureTokenStoreEmMemoria
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TarefaLoteApiTest {
    private val requisicoes = mutableListOf<HttpRequestData>()
    private val store = SecureTokenStoreEmMemoria("refresh_token=r1")

    private fun api(status: HttpStatusCode, corpo: String) = KtorRotinaApi(
        ApiHttp(
            MockEngine { req ->
                requisicoes += req
                if (req.url.encodedPath == "/auth/refresh") {
                    respond(
                        """{"accessToken":"a2"}""",
                        HttpStatusCode.OK,
                        headersOf(
                            HttpHeaders.ContentType to listOf("application/json"),
                            HttpHeaders.SetCookie to listOf("refresh_token=r2; Path=/auth"),
                        ),
                    )
                } else {
                    respond(
                        corpo,
                        status,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            },
            "http://api.test",
            store,
        ),
    )

    @Test
    fun enviaPostLoteELeAplicadas() = runTest {
        val resposta = api(
            HttpStatusCode.OK,
            """{"aplicadas":[{"id":"t1","titulo":"A"}],"falhas":[],"idsExcluidos":[],"xpTotal":4}""",
        ).acoesTarefasLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR, ids = listOf("t1")))

        assertEquals("/tarefas/lote", requisicoes.last().url.encodedPath)
        assertEquals("t1", resposta.aplicadas.single().id)
        assertEquals(4, resposta.xpTotal)
    }

    @Test
    fun enviaFiltroQuandoSelecaoEhDoFiltro() = runTest {
        api(
            HttpStatusCode.OK,
            """{"aplicadas":[],"falhas":[],"idsExcluidos":[],"xpTotal":null}""",
        ).acoesTarefasLote(
            AcoesTarefasLoteRequest(
                AcaoTarefaLote.EXCLUIR,
                filtro = TarefaLoteFiltroRequest(somenteRaizes = true),
            ),
        )
        assertTrue(requisicoes.last().url.encodedPath.endsWith("/tarefas/lote"))
    }

    @Test
    fun falhaParcialVemNaResposta() = runTest {
        val resposta = api(
            HttpStatusCode.OK,
            """{"aplicadas":[],"falhas":[{"id":"t1","titulo":"A","motivo":"Tarefa bloqueada"}],
              |"idsExcluidos":[],"xpTotal":0}""".trimMargin(),
        ).acoesTarefasLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR, ids = listOf("t1")))
        assertEquals("Tarefa bloqueada", resposta.falhas.single().motivo)
    }

    @Test
    fun erro400ViraApiErro() = runTest {
        val cliente = api(HttpStatusCode.BadRequest, """{"title":"Lote inválido","status":400}""")
        assertFailsWith<ApiErro.Http> {
            cliente.acoesTarefasLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR, ids = listOf("t1")))
        }
    }

    @Test
    fun erro401SemRefreshExpiraSessao() = runTest {
        val cliente = KtorRotinaApi(
            ApiHttp(
                MockEngine {
                    respond("{}", HttpStatusCode.Unauthorized, headersOf(HttpHeaders.ContentType, "application/json"))
                },
                "http://api.test",
                store,
            ),
        )
        assertFailsWith<ApiErro.SessaoExpirada> {
            cliente.acoesTarefasLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR, ids = listOf("t1")))
        }
    }

    @Test
    fun erro404DeOutroUsuario() = runTest {
        val cliente = api(HttpStatusCode.NotFound, """{"title":"Tarefa não encontrada","status":404}""")
        val erro = assertFailsWith<ApiErro.Http> {
            cliente.acoesTarefasLote(AcoesTarefasLoteRequest(AcaoTarefaLote.EXCLUIR, ids = listOf("t1")))
        }
        assertEquals(404, erro.status)
    }

    @Test
    fun enviaPostPreviaExclusaoELeTotal() = runTest {
        val resposta = api(HttpStatusCode.OK, """{"totalAfetadas":4}""")
            .previaExclusaoLote(PreviaExclusaoLoteRequest(ids = listOf("t1")))
        assertEquals("/tarefas/lote/previa-exclusao", requisicoes.last().url.encodedPath)
        assertEquals(4, resposta.totalAfetadas)
    }

    @Test
    fun previaErro400ViraApiErro() = runTest {
        val cliente = api(HttpStatusCode.BadRequest, """{"title":"Lote inválido","status":400}""")
        assertFailsWith<ApiErro.Http> {
            cliente.previaExclusaoLote(PreviaExclusaoLoteRequest(ids = listOf("t1")))
        }
    }

    @Test
    fun previaErro403ViraApiErro() = runTest {
        val cliente = api(HttpStatusCode.Forbidden, """{"title":"Agente sem permissão","status":403}""")
        val erro = assertFailsWith<ApiErro.Http> {
            cliente.previaExclusaoLote(PreviaExclusaoLoteRequest(ids = listOf("t1")))
        }
        assertEquals(403, erro.status)
    }

    @Test
    fun erro500() = runTest {
        val cliente = api(HttpStatusCode.InternalServerError, """{"title":"Erro","status":500}""")
        assertFailsWith<ApiErro.Http> {
            cliente.acoesTarefasLote(AcoesTarefasLoteRequest(AcaoTarefaLote.CONCLUIR, ids = listOf("t1")))
        }
    }
}
