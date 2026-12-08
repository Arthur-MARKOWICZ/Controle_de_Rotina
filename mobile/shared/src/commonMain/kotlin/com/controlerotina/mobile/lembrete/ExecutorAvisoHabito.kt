package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.dominio.EntradaAgenda
import com.controlerotina.mobile.dominio.EstadoApiHabito
import com.controlerotina.mobile.dominio.decidirAviso
import com.controlerotina.mobile.dominio.montarAvisoHabito
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * Disparo de um aviso de hábito (design H4): rechecia o hábito na API, cai no cache da agenda se
 * ela falhar e nunca lança erro de API nem exibe notificação de erro.
 */
class ExecutorAvisoHabito(
    private val api: RotinaApi,
    private val agenda: AgendaHabitos,
    private val notificador: Notificador,
    private val clock: Clock = Clock.System,
) {
    suspend fun executar(chave: String): ResultadoLembrete {
        val entrada = agenda.obter(chave) ?: return pulada(MotivoPulo.NADA_A_AVISAR)
        val agora = clock.now()
        val permitido = notificador.permitido()
        // Janela, repetição e permissão não dependem da API: evita a ida à rede quando já é silêncio.
        decidirAviso(entrada, agora, EstadoApiHabito.PENDENTE, permitido)?.let { return pulada(it) }

        val motivo = decidirAviso(entrada, agora, consultar(entrada), permitido)
        if (motivo != null) return pulada(motivo)
        notificador.exibir(montarAvisoHabito(entrada))
        agenda.atualizar(agora) { l -> l.map { if (it.chave == chave) it.copy(exibido = true) else it } }
        return ResultadoLembrete.Exibida
    }

    private suspend fun consultar(entrada: EntradaAgenda): EstadoApiHabito = try {
        val habito = api.habitosDoDia(entrada.dia).firstOrNull { it.id == entrada.habitoId }
        when {
            habito == null || entrada.antecedencia !in habito.lembretesMinutosAntes -> EstadoApiHabito.AUSENTE
            habito.cumprido -> EstadoApiHabito.CUMPRIDO
            else -> EstadoApiHabito.PENDENTE
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: ApiErro.SessaoExpirada) {
        EstadoApiHabito.SESSAO_EXPIRADA
    } catch (_: Exception) {
        EstadoApiHabito.FALHA // rede, HTTP, JSON inválido (HTML do proxy)
    }

    private fun pulada(motivo: MotivoPulo): ResultadoLembrete = ResultadoLembrete.Pulada(motivo)
}
