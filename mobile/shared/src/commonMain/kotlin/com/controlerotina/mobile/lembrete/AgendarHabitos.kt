package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.dominio.EntradaAgenda
import com.controlerotina.mobile.dominio.proximoAgendamentoDiario
import com.controlerotina.mobile.dominio.selecionarAvisosParaAgendar
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

enum class ResultadoAgendamento { OK, FALHA_API, SEM_SESSAO }

/**
 * Mantém os alarmes de aviso por hábito em dia com `/habitos/do-dia` de hoje e de amanhã
 * (design H3). Nunca lança erro de API: falha mantém a agenda como está.
 */
class AgendarHabitos(
    private val api: RotinaApi,
    private val agenda: AgendaHabitos,
    private val agendador: AgendadorHabitos,
    private val clock: Clock = Clock.System,
    private val fuso: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val mutex = Mutex()

    /** [hojeConhecido]: lista de hoje que o chamador acabou de buscar (evita uma ida à API). */
    suspend fun executar(
        agora: Instant = clock.now(),
        hojeConhecido: List<HabitoDoDia>? = null,
    ): ResultadoAgendamento = mutex.withLock {
        val fusoAtual = fuso()
        val dia = agora.toLocalDateTime(fusoAtual).date
        val (hoje, amanha) = try {
            (hojeConhecido ?: api.habitosDoDia(dia.toString())) to api.habitosDoDia(dia.plus(1, DateTimeUnit.DAY).toString())
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiErro.SessaoExpirada) {
            return@withLock ResultadoAgendamento.SEM_SESSAO
        } catch (_: Exception) {
            return@withLock ResultadoAgendamento.FALHA_API
        }
        val desejados = selecionarAvisosParaAgendar(hoje, amanha, agora, fusoAtual)
        val chaves = desejados.map { it.chave }.toSet()
        agenda.atualizar(agora) { atuais ->
            // Só some o que ainda não chegou ao horário: um aviso em execução precisa do cache.
            val saiu = atuais.filter { it.chave !in chaves && it.alvoInstante > agora }
            saiu.forEach { agendador.cancelar(it.chave) }
            val mantidos = atuais.filter { it !in saiu && it.chave !in chaves }
            val novos = desejados.map { novo ->
                val antigo = atuais.firstOrNull { it.chave == novo.chave }
                val entrada = novo.copy(exibido = antigo?.exibido ?: false)
                if (entrada.cumprido || entrada.exibido) agendador.cancelar(entrada.chave)
                else agendador.agendar(entrada.chave, entrada.alvoInstante)
                entrada
            }
            mantidos + novos
        }
        ResultadoAgendamento.OK
    }

    /** Worker diário: agenda e reencadeia o próximo 00:05 mesmo se a API falhar; sem sessão, não reencadeia. */
    suspend fun executarDiario(): ResultadoAgendamento {
        val resultado = executar()
        if (resultado != ResultadoAgendamento.SEM_SESSAO) agendarProximoDiario()
        return resultado
    }

    fun agendarProximoDiario() = agendador.agendarDiario(proximoAgendamentoDiario(clock.now(), fuso()))

    /** Concluir (ou carregar mostrando cumprido) silencia os avisos restantes de hoje daquele hábito. */
    suspend fun reconciliar(habitos: List<HabitoDoDia>) {
        val agora = clock.now()
        val hoje = agora.toLocalDateTime(fuso()).date.toString()
        val porId = habitos.associateBy { it.id }
        agenda.atualizar(agora) { atuais ->
            atuais.map { e ->
                val h = porId[e.habitoId]
                if (h == null || e.dia != hoje || e.cumprido == h.cumprido) e
                else {
                    if (h.cumprido) agendador.cancelar(e.chave)
                    e.copy(cumprido = h.cumprido)
                }
            }
        }
    }

    /** Reinício do aparelho: recria os alarmes futuros da agenda, sem rede, e descarta os passados (o WorkManager já guarda o diário). */
    suspend fun restaurar() = mutex.withLock {
        val agora = clock.now()
        agenda.atualizar(agora) { atuais ->
            atuais.filter { it.alvoInstante > agora }.also { futuros ->
                futuros.filter { !it.cumprido && !it.exibido }.forEach { agendador.agendar(it.chave, it.alvoInstante) }
            }
        }
    }

    /** Logout: cancela cada alarme conhecido e apaga a agenda (títulos de hábito). */
    suspend fun encerrar() = mutex.withLock {
        agenda.listar().forEach { agendador.cancelar(it.chave) }
        agenda.limpar()
        agendador.cancelarDiario()
    }
}

/** Entrada da agenda ainda por vir hoje e não tratada: conta no status da tela de lembretes. */
fun EntradaAgenda.pendenteEm(agora: Instant): Boolean = alvoInstante > agora && !cumprido && !exibido
