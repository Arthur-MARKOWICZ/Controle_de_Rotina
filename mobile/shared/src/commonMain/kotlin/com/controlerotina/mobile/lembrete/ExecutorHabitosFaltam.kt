package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.dominio.diaDoDisparo
import com.controlerotina.mobile.dominio.montarFaltamHoje
import com.controlerotina.mobile.dominio.no
import com.controlerotina.mobile.dominio.proximoDisparo
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * Uma execução de um horário do lembrete de hábitos pendentes: mesma ordem e regras de
 * [ExecutorLembrete] (janela de 2 h, um disparo por dia, falha silenciosa), mas por horário.
 */
class ExecutorHabitosFaltam(
    private val api: RotinaApi,
    private val preferencias: PreferenciasHabitosFaltam,
    private val notificador: Notificador,
    private val agendador: AgendadorHabitosFaltam,
    private val clock: Clock = Clock.System,
    private val fuso: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    suspend fun executar(hora: LocalTime): ResultadoLembrete {
        val ativo = preferencias.ligado() && preferencias.horarios().any { it.hora == hora && it.ligado }
        if (!ativo) return ResultadoLembrete.Pulada(MotivoPulo.DESLIGADO)
        val agora = clock.now()
        val fusoAtual = fuso()
        val dia = diaDoDisparo(agora, hora, fusoAtual)

        val resultado = decidir(hora, dia)
        if (resultado != ResultadoLembrete.Pulada(MotivoPulo.SEM_SESSAO)) {
            val base = dia?.no(hora, fusoAtual)?.let { maxOf(it, agora) } ?: agora
            agendador.agendar(hora, proximoDisparo(base, hora, fusoAtual))
        }
        return resultado
    }

    private suspend fun decidir(hora: LocalTime, dia: LocalDate?): ResultadoLembrete {
        if (dia == null) return ResultadoLembrete.Pulada(MotivoPulo.FORA_DA_JANELA)
        if (preferencias.ultimoDia(hora) == dia.toString()) return ResultadoLembrete.Pulada(MotivoPulo.JA_DISPAROU)
        if (!notificador.permitido()) return ResultadoLembrete.Pulada(MotivoPulo.SEM_PERMISSAO)

        val notificacao = try {
            montarFaltamHoje(api.habitosDoDia(dia.toString()), hora)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiErro.SessaoExpirada) {
            return ResultadoLembrete.Pulada(MotivoPulo.SEM_SESSAO)
        } catch (_: Exception) {
            return ResultadoLembrete.Pulada(MotivoPulo.FALHA_API)
        } ?: return ResultadoLembrete.Pulada(MotivoPulo.NADA_A_AVISAR)

        notificador.exibir(notificacao)
        preferencias.marcarDisparo(hora, dia)
        return ResultadoLembrete.Exibida
    }
}
