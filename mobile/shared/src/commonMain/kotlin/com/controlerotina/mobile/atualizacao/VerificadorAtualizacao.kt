package com.controlerotina.mobile.atualizacao

import com.controlerotina.mobile.sessao.PreferenciasLocais
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

const val URL_ULTIMO_RELEASE = "https://api.github.com/repos/Arthur-MARKOWICZ/Controle_de_Rotina/releases/latest"
const val URL_DOWNLOAD_APK = "https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina/releases/latest/download/rotina.apk"
internal const val CHAVE_ULTIMA_CHECAGEM = "ultima_checagem_atualizacao"
internal const val CHAVE_VERSAO_ENCONTRADA = "versao_atualizacao_encontrada"
internal const val CHAVE_VERSAO_DISPENSADA = "versao_atualizacao_dispensada"
internal const val INTERVALO_CHECAGEM_MS = 24L * 60 * 60 * 1000

data class NovaVersao(val versao: String, val urlDownload: String = URL_DOWNLOAD_APK)

@Serializable
private data class ReleaseGithub(@SerialName("tag_name") val tagName: String? = null)

private val VERSAO = Regex("^v?(\\d+(?:\\.\\d+)*)$")

private fun partes(versao: String): List<Int>? =
    VERSAO.find(versao.trim())?.groupValues?.get(1)?.split('.')?.map { it.toIntOrNull() ?: return null }

/** Compara por partes numéricas (`0.10.0 > 0.9.0`); `null` se algum lado não for numérico. */
fun compararVersoes(a: String, b: String): Int? {
    val pa = partes(a) ?: return null
    val pb = partes(b) ?: return null
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
        if (c != 0) return c
    }
    return 0
}

/**
 * Consulta o GitHub Releases no máximo 1x/24h. Cliente próprio, sem o token de sessão (nunca vai ao GitHub).
 * [versaoInstalada] vazia desliga tudo (debug e testes). Qualquer falha é silenciosa.
 */
class VerificadorAtualizacao(
    engine: HttpClientEngine,
    private val preferencias: PreferenciasLocais,
    private val clock: Clock,
    private val versaoInstalada: String,
) {
    private val http = HttpClient(engine) {
        install(HttpTimeout) { requestTimeoutMillis = 10_000 }
        expectSuccess = false
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val _novaVersao = MutableStateFlow<NovaVersao?>(null)
    val novaVersao: StateFlow<NovaVersao?> = _novaVersao.asStateFlow()

    /** "Agora não": some até aparecer uma versão ainda mais nova (persistido, vale entre aberturas). */
    suspend fun dispensar() {
        val atual = _novaVersao.value ?: return
        preferencias.salvar(CHAVE_VERSAO_DISPENSADA, atual.versao)
        _novaVersao.value = null
    }

    private suspend fun mostrar(versao: String) {
        val dispensada = preferencias.ler(CHAVE_VERSAO_DISPENSADA)
        if (dispensada == null || (compararVersoes(versao, dispensada) ?: 1) > 0) _novaVersao.value = NovaVersao(versao)
    }

    suspend fun verificar() {
        if (versaoInstalada.isBlank()) return
        // Reexibe o aviso guardado, para ele sobreviver a fechar o app dentro da janela de 24h.
        preferencias.ler(CHAVE_VERSAO_ENCONTRADA)?.let { guardada ->
            if ((compararVersoes(guardada, versaoInstalada) ?: 0) > 0) mostrar(guardada)
            else preferencias.salvar(CHAVE_VERSAO_ENCONTRADA, null)
        }
        val agora = clock.now().toEpochMilliseconds()
        val ultima = preferencias.ler(CHAVE_ULTIMA_CHECAGEM)?.toLongOrNull()
        // agora < ultima (relógio voltou): janela vencida, senão ficaria sem checar até alcançar o futuro.
        if (ultima != null && agora >= ultima && agora - ultima < INTERVALO_CHECAGEM_MS) return
        // Grava antes: falha também conta como tentativa (rate limit de 60/h por IP).
        preferencias.salvar(CHAVE_ULTIMA_CHECAGEM, agora.toString())
        val tag = try {
            val resposta = http.get(URL_ULTIMO_RELEASE) { accept(ContentType.parse("application/vnd.github+json")) }
            if (!resposta.status.isSuccess()) return
            json.decodeFromString<ReleaseGithub>(resposta.bodyAsText()).tagName
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return // falha de rede não apaga o aviso guardado
        } ?: return
        val c = compararVersoes(tag, versaoInstalada) ?: return
        if (c > 0) {
            val versao = tag.trim().removePrefix("v")
            preferencias.salvar(CHAVE_VERSAO_ENCONTRADA, versao)
            mostrar(versao)
        } else {
            preferencias.salvar(CHAVE_VERSAO_ENCONTRADA, null)
            _novaVersao.value = null
        }
    }
}
