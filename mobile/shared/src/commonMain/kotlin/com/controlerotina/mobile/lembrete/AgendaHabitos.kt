package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.EntradaAgenda
import com.controlerotina.mobile.sessao.PreferenciasLocais
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Agenda local dos avisos de hábito (design H2), numa única chave JSON. Serve para cancelar o que
 * sobrou, reagendar no boot e como cache quando a API falha. Contém títulos: apagada no logout.
 */
class AgendaHabitos(private val preferencias: PreferenciasLocais) {
    private val mutex = Mutex()

    suspend fun listar(): List<EntradaAgenda> = mutex.withLock { ler() }

    suspend fun obter(chave: String): EntradaAgenda? = listar().firstOrNull { it.chave == chave }

    /** Leitura, mudança e gravação atômicas; entradas com mais de 1 dia são podadas. */
    suspend fun atualizar(agora: Instant, mudar: (List<EntradaAgenda>) -> List<EntradaAgenda>): List<EntradaAgenda> =
        mutex.withLock {
            val nova = mudar(ler()).filter { it.alvoInstante >= agora - 1.days }
            preferencias.salvar(CHAVE, if (nova.isEmpty()) null else json.encodeToString(serializador, nova))
            nova
        }

    suspend fun limpar() = mutex.withLock { preferencias.salvar(CHAVE, null) }

    private suspend fun ler(): List<EntradaAgenda> {
        val texto = preferencias.ler(CHAVE)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return try {
            json.decodeFromString(serializador, texto)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList() // JSON corrompido: recomeça vazio, o próximo agendamento recria
        }
    }

    private companion object {
        const val CHAVE = "lembrete.avisosHabito"
        val json = Json { ignoreUnknownKeys = true }
        val serializador = ListSerializer(EntradaAgenda.serializer())
    }
}
