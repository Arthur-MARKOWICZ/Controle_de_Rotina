package com.controlerotina.mobile.atualizacao

import com.controlerotina.mobile.sessao.PreferenciasEmMemoria
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class VerificadorAtualizacaoTest {
    private var agora = Instant.fromEpochMilliseconds(1_700_000_000_000)
    private val relogio = object : Clock {
        override fun now() = agora
    }
    private val prefs = PreferenciasEmMemoria()
    private var chamadas = 0
    private var cabecalhoAccept: String? = null

    private fun verificador(
        instalada: String = "0.1.0",
        status: HttpStatusCode = HttpStatusCode.OK,
        corpo: String = """{"tag_name":"v0.2.0","name":"x"}""",
        falha: Exception? = null,
    ) = VerificadorAtualizacao(
        MockEngine { req ->
            chamadas++
            cabecalhoAccept = req.headers[HttpHeaders.Accept]
            if (falha != null) throw falha
            respond(corpo, status, headersOf(HttpHeaders.ContentType, "application/json"))
        },
        prefs,
        relogio,
        instalada,
    )

    @Test
    fun deveAvisarQuandoReleaseForMaisNovo() = runTest {
        val v = verificador()
        v.verificar()
        assertEquals("0.2.0", v.novaVersao.value?.versao)
        assertEquals(URL_DOWNLOAD_APK, v.novaVersao.value?.urlDownload)
        assertEquals("application/vnd.github+json", cabecalhoAccept)
        assertEquals(agora.toEpochMilliseconds().toString(), prefs.ler(CHAVE_ULTIMA_CHECAGEM))
    }

    @Test
    fun deveCompararNumericamenteEntreDezenasENove() = runTest {
        val v = verificador(instalada = "0.9.0", corpo = """{"tag_name":"v0.10.0"}""")
        v.verificar()
        assertNotNull(v.novaVersao.value)
    }

    @Test
    fun naoDeveAvisarComVersaoIgualOuMaisAntiga() = runTest {
        val igual = verificador(instalada = "0.2.0")
        igual.verificar()
        assertNull(igual.novaVersao.value)
        val antiga = verificador(instalada = "0.3.0")
        prefs.salvar(CHAVE_ULTIMA_CHECAGEM, null)
        antiga.verificar()
        assertNull(antiga.novaVersao.value)
    }

    @Test
    fun naoDeveConsultarDeNovoAntesDe24Horas() = runTest {
        val v = verificador()
        v.verificar()
        agora = Instant.fromEpochMilliseconds(agora.toEpochMilliseconds() + INTERVALO_CHECAGEM_MS - 1)
        v.verificar()
        assertEquals(1, chamadas)
    }

    @Test
    fun deveConsultarDeNovoApos24Horas() = runTest {
        val v = verificador()
        v.verificar()
        agora = Instant.fromEpochMilliseconds(agora.toEpochMilliseconds() + INTERVALO_CHECAGEM_MS)
        v.verificar()
        assertEquals(2, chamadas)
    }

    @Test
    fun naoDeveConsultarComVersaoInstaladaVazia() = runTest {
        val v = verificador(instalada = "")
        v.verificar()
        assertEquals(0, chamadas)
        assertNull(prefs.ler(CHAVE_ULTIMA_CHECAGEM))
    }

    @Test
    fun deveContarFalhaComoTentativaESilenciar() = runTest {
        val v = verificador(falha = RuntimeException("sem rede"))
        v.verificar()
        v.verificar()
        assertNull(v.novaVersao.value)
        assertEquals(1, chamadas)
        assertNotNull(prefs.ler(CHAVE_ULTIMA_CHECAGEM))
    }

    @Test
    fun deveSilenciarRateLimit403() = runTest {
        val v = verificador(status = HttpStatusCode.Forbidden, corpo = """{"tag_name":"v9.0.0"}""")
        v.verificar()
        assertNull(v.novaVersao.value)
        assertNotNull(prefs.ler(CHAVE_ULTIMA_CHECAGEM))
    }

    @Test
    fun deveSilenciar404() = runTest {
        val v = verificador(status = HttpStatusCode.NotFound)
        v.verificar()
        assertNull(v.novaVersao.value)
    }

    @Test
    fun deveSilenciarCorpoInvalido() = runTest {
        for (corpo in listOf("", "<html>oops</html>", "{malformado", "{}", """{"tag_name":null}""")) {
            prefs.salvar(CHAVE_ULTIMA_CHECAGEM, null)
            val v = verificador(corpo = corpo)
            v.verificar()
            assertNull(v.novaVersao.value, "corpo: $corpo")
        }
    }

    @Test
    fun deveIgnorarTagForaDoPadrao() = runTest {
        for (tag in listOf("nightly", "v1.2.x", "v1.0.0-beta")) {
            prefs.salvar(CHAVE_ULTIMA_CHECAGEM, null)
            val v = verificador(corpo = """{"tag_name":"$tag"}""")
            v.verificar()
            assertNull(v.novaVersao.value, "tag: $tag")
        }
    }

    @Test
    fun deveDispensarOAviso() = runTest {
        val v = verificador()
        v.verificar()
        v.dispensar()
        assertNull(v.novaVersao.value)
    }

    private fun avancar(ms: Long) {
        agora = Instant.fromEpochMilliseconds(agora.toEpochMilliseconds() + ms)
    }

    @Test
    fun deveReexibirAvisoGuardadoAoReabrirDentroDe24hSemConsultar() = runTest {
        verificador().verificar()
        avancar(60_000)
        val reaberto = verificador()
        reaberto.verificar()
        assertEquals("0.2.0", reaberto.novaVersao.value?.versao)
        assertEquals(1, chamadas)
    }

    @Test
    fun deveManterAvisoGuardadoQuandoNovaChecagemFalha() = runTest {
        verificador().verificar()
        avancar(INTERVALO_CHECAGEM_MS)
        val reaberto = verificador(falha = RuntimeException("sem rede"))
        reaberto.verificar()
        assertEquals("0.2.0", reaberto.novaVersao.value?.versao)
        assertEquals("0.2.0", prefs.ler(CHAVE_VERSAO_ENCONTRADA))
        assertEquals(agora.toEpochMilliseconds().toString(), prefs.ler(CHAVE_ULTIMA_CHECAGEM))
    }

    @Test
    fun deveManterAvisoGuardadoComRateLimit403() = runTest {
        verificador().verificar()
        avancar(INTERVALO_CHECAGEM_MS)
        val reaberto = verificador(status = HttpStatusCode.Forbidden)
        reaberto.verificar()
        assertEquals("0.2.0", reaberto.novaVersao.value?.versao)
    }

    @Test
    fun deveConsiderarJanelaVencidaQuandoRelogioVoltouNoTempo() = runTest {
        prefs.salvar(CHAVE_ULTIMA_CHECAGEM, (agora.toEpochMilliseconds() + 3_600_000).toString())
        val v = verificador()
        v.verificar()
        assertEquals(1, chamadas)
        assertEquals("0.2.0", v.novaVersao.value?.versao)
        assertEquals(agora.toEpochMilliseconds().toString(), prefs.ler(CHAVE_ULTIMA_CHECAGEM))
    }

    @Test
    fun deveDescartarAvisoGuardadoQuandoInstaladaJaAlcancouAVersao() = runTest {
        verificador().verificar()
        avancar(60_000)
        val atualizado = verificador(instalada = "0.2.0")
        atualizado.verificar()
        assertNull(atualizado.novaVersao.value)
        assertNull(prefs.ler(CHAVE_VERSAO_ENCONTRADA))
    }

    @Test
    fun deveLimparAvisoQuandoNovaChecagemNaoAcharVersaoMaisNova() = runTest {
        verificador().verificar()
        avancar(INTERVALO_CHECAGEM_MS)
        val v = verificador(corpo = """{"tag_name":"v0.1.0"}""")
        v.verificar()
        assertNull(v.novaVersao.value)
        assertNull(prefs.ler(CHAVE_VERSAO_ENCONTRADA))
    }

    @Test
    fun naoDeveReexibirAvisoDispensadoNasProximasAberturasNemNaChecagemDaMesmaVersao() = runTest {
        val v = verificador()
        v.verificar()
        v.dispensar()
        assertEquals("0.2.0", prefs.ler(CHAVE_VERSAO_DISPENSADA))
        avancar(60_000)
        val reaberto = verificador()
        reaberto.verificar()
        assertNull(reaberto.novaVersao.value)
        avancar(INTERVALO_CHECAGEM_MS)
        val depois = verificador()
        depois.verificar()
        assertNull(depois.novaVersao.value)
        assertEquals(2, chamadas)
    }

    @Test
    fun deveReexibirAvisoDispensadoQuandoSurgeVersaoAindaMaisNova() = runTest {
        val v = verificador()
        v.verificar()
        v.dispensar()
        avancar(INTERVALO_CHECAGEM_MS)
        val nova = verificador(corpo = """{"tag_name":"v0.3.0"}""")
        nova.verificar()
        assertEquals("0.3.0", nova.novaVersao.value?.versao)
    }

    @Test
    fun dispensarSemAvisoNaoDeveGravarNada() = runTest {
        val v = verificador()
        v.dispensar()
        assertNull(prefs.ler(CHAVE_VERSAO_DISPENSADA))
    }

    @Test
    fun deveCompararVersoesComPartesDeTamanhosDiferentes() {
        assertEquals(0, compararVersoes("v1.0", "1.0.0"))
        assertEquals(1, compararVersoes("1.0.1", "1.0"))
        assertEquals(-1, compararVersoes("0.9.9", "0.10.0"))
        assertNull(compararVersoes("nightly", "1.0.0"))
        assertNull(compararVersoes("1.0.0", ""))
    }
}
