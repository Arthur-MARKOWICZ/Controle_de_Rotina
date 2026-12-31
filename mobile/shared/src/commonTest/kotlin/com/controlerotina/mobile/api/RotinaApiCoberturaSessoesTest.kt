package com.controlerotina.mobile.api

import com.controlerotina.mobile.sessao.SecureTokenStoreEmMemoria
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RotinaApiCoberturaSessoesTest {
    @Test
    fun cobreRotasDoClienteSemTesteDedicado() = runTest {
        val http = ApiHttp(
            MockEngine { req ->
                val path = req.url.encodedPath
                val body = when (path) {
                    "/auth/login" -> """{"accessToken":"a1"}"""
                    "/planos/gerar" ->
                        """{"id":"p1","data":"2026-11-12","versao":1,"status":"RASCUNHO","blocos":[]}"""
                    "/execucoes" -> """{"itens":[]}"""
                    "/tarefas/t1" -> """{"id":"t1","titulo":"T","status":"PENDENTE"}"""
                    "/projetos/p1" -> """{"id":"p1","nome":"App","status":"ATIVO"}"""
                    "/projetos" -> """{"id":"p2","nome":"Novo","status":"ATIVO"}"""
                    "/tags" -> """[{"id":"tg1","nome":"Casa","cor":"#fff"}]"""
                    else -> """{"id":"e1","status":"EM_ANDAMENTO"}"""
                }
                val headers = if (path == "/auth/login") {
                    headersOf(
                        HttpHeaders.ContentType to listOf("application/json"),
                        HttpHeaders.SetCookie to listOf("refresh_token=r1; Path=/auth"),
                    )
                } else {
                    headersOf(HttpHeaders.ContentType, "application/json")
                }
                respond(body, HttpStatusCode.OK, headers)
            },
            "http://api.test",
            SecureTokenStoreEmMemoria(),
        )
        http.login("a@b.c", "x")
        val api = KtorRotinaApi(http)
        assertEquals("p1", api.gerarPlano("2026-11-12").id)
        assertTrue(api.execucoes("2026-11-12").itens.isEmpty())
        api.iniciarBloco("b1")
        api.abortarExecucao("e1")
        assertEquals("t1", api.tarefa("t1").id)
        assertEquals("App", api.projeto("p1").nome)
        assertEquals("Novo", api.criarProjeto(CriarProjetoRequest("Novo")).nome)
        assertEquals("Casa", api.listarTags().single().nome)
    }
}
