package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.lembrete.MotivoPulo
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// Avisos locais por hábito (change mobile-lembretes-habitos): regras puras de instante, decisão e texto.

/** Antecedências aceitas (minutos); qualquer outro valor vindo da API é ignorado. */
val ANTECEDENCIAS_HABITO = setOf(0, 5, 10)

/** Atraso máximo aceito depois do horário-alvo do aviso (próprio de hábito; os lembretes antigos usam 2 h). */
val TOLERANCIA_HABITO = 10.minutes

private val ADIANTAMENTO_HABITO = 5.minutes

/** Do dia seguinte só entram avisos até este horário; o resto é agendado pela execução de amanhã. */
private val LIMITE_AMANHA = LocalTime(0, 9)

/** Faixa de ids de notificação dos avisos de hábito, acima da dos horários de "faltam hoje" (10000..11439). */
const val ID_AVISO_HABITO_MIN = 20000

/** Um aviso agendado ou já tratado. Persistido na agenda local (design H2). */
@Serializable
data class EntradaAgenda(
    val chave: String,
    val habitoId: String,
    val titulo: String,
    val dia: String,
    val antecedencia: Int,
    /** Instante do aviso em ISO-8601 UTC. */
    val alvo: String,
    val cumprido: Boolean = false,
    val exibido: Boolean = false,
) {
    val alvoInstante: Instant get() = Instant.parse(alvo)
}

fun chaveAviso(habitoId: String, dia: LocalDate, antecedencia: Int) = "$habitoId|$dia|$antecedencia"

/** Id Android estável por chave (`String.hashCode` é definido pela especificação nas plataformas). */
fun idNotificacaoAviso(chave: String): Int = ID_AVISO_HABITO_MIN + (chave.hashCode() and 0x3FFFFFFF)

fun ehIdAvisoHabito(id: Int): Boolean = id >= ID_AVISO_HABITO_MIN

/** Avisos do [habito] no [dia]: um por antecedência válida e sem repetição, em ordem de instante. */
fun avisosDoHabito(habito: HabitoDoDia, dia: LocalDate, fuso: TimeZone): List<EntradaAgenda> {
    val horario = lerHorario(habito.horarioPreferencial?.take(5)) ?: return emptyList()
    val base = dia.no(horario, fuso)
    return habito.lembretesMinutosAntes
        .filter { it in ANTECEDENCIAS_HABITO }
        .distinct()
        .map { min ->
            EntradaAgenda(
                chave = chaveAviso(habito.id, dia, min),
                habitoId = habito.id,
                titulo = habito.titulo,
                dia = dia.toString(),
                antecedencia = min,
                alvo = (base - min.minutes).toString(),
                cumprido = habito.cumprido,
            )
        }
        .sortedBy { it.alvoInstante }
}

fun instantesDosAvisos(habito: HabitoDoDia, dia: LocalDate, fuso: TimeZone): List<Instant> =
    avisosDoHabito(habito, dia, fuso).map { it.alvoInstante }

/**
 * Tudo que deve ficar agendado em [agora]: hoje inteiro e, de amanhã, só o que cai até 00:09.
 * Instantes que já passaram ficam de fora.
 */
fun selecionarAvisosParaAgendar(
    hoje: List<HabitoDoDia>,
    amanha: List<HabitoDoDia>,
    agora: Instant,
    fuso: TimeZone,
): List<EntradaAgenda> {
    val diaHoje = agora.toLocalDateTime(fuso).date
    val diaAmanha = diaHoje.plus(1, DateTimeUnit.DAY)
    val limite = diaAmanha.no(LIMITE_AMANHA, fuso)
    val deHoje = hoje.flatMap { avisosDoHabito(it, diaHoje, fuso) }
    val deAmanha = amanha.flatMap { avisosDoHabito(it, diaAmanha, fuso) }.filter { it.alvoInstante <= limite }
    return (deHoje + deAmanha).filter { it.alvoInstante > agora }.distinctBy { it.chave }
}

/** Próximo agendamento diário: 00:05 no fuso do aparelho. */
fun proximoAgendamentoDiario(agora: Instant, fuso: TimeZone): Instant = proximoDisparo(agora, LocalTime(0, 5), fuso)

/** O que a API disse sobre o hábito no momento do disparo. */
enum class EstadoApiHabito { PENDENTE, CUMPRIDO, AUSENTE, FALHA, SESSAO_EXPIRADA }

/** `null` = notificar; senão o motivo do silêncio. Ordem: janela, repetição, permissão, API/cache. */
fun decidirAviso(entrada: EntradaAgenda?, agora: Instant, estadoApi: EstadoApiHabito, permitido: Boolean): MotivoPulo? {
    if (entrada == null) return MotivoPulo.NADA_A_AVISAR
    val alvo = entrada.alvoInstante
    if (agora < alvo - ADIANTAMENTO_HABITO || agora > alvo + TOLERANCIA_HABITO) return MotivoPulo.FORA_DA_JANELA
    if (entrada.exibido) return MotivoPulo.JA_DISPAROU
    if (!permitido) return MotivoPulo.SEM_PERMISSAO
    return when (estadoApi) {
        EstadoApiHabito.PENDENTE -> null
        EstadoApiHabito.CUMPRIDO, EstadoApiHabito.AUSENTE -> MotivoPulo.NADA_A_AVISAR
        EstadoApiHabito.FALHA -> if (entrada.cumprido) MotivoPulo.NADA_A_AVISAR else null
        EstadoApiHabito.SESSAO_EXPIRADA -> MotivoPulo.SEM_SESSAO
    }
}

fun montarAvisoHabito(entrada: EntradaAgenda): Notificacao {
    val titulo = entrada.titulo.ifBlank { "Hábito" }
    val texto = if (entrada.antecedencia == 0) "$titulo — agora" else "$titulo — começa em ${entrada.antecedencia} min"
    return Notificacao(null, titulo, texto, DestinoLembrete.HABITOS, idNotificacaoAviso(entrada.chave))
}
