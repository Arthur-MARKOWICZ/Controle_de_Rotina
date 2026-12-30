package com.controlerotina.mobile.estado

import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

private const val MINUTO_MS = 60_000L
private const val MINUTOS_RECENTES = 15
private const val MINUTOS_HORA = 60
private const val HORAS_DIA = 24

fun nomeDispositivoSessao(dispositivo: String?): String =
    dispositivo?.trim()?.takeIf { it.isNotEmpty() } ?: "Dispositivo não identificado"

fun textoEntrouEmSessao(iso: String): String = "Entrou em ${formatarDataHoraSessao(iso)}"

fun textoUltimaRenovacaoSessao(iso: String?, agoraMs: Long): String {
    if (iso.isNullOrBlank()) return "Última renovação: não registrada"
    val instante = runCatching { kotlin.time.Instant.parse(iso).toEpochMilliseconds() }.getOrNull()
    return if (instante == null) {
        "Última renovação: não registrada"
    } else {
        textoRenovacaoPorMinutos(((agoraMs - instante).coerceAtLeast(0) / MINUTO_MS).toInt(), iso)
    }
}

private fun textoRenovacaoPorMinutos(minutos: Int, iso: String): String = when {
    minutos < MINUTOS_RECENTES -> "Última renovação: há menos de 15 min"
    minutos < MINUTOS_HORA -> "Última renovação: há $minutos min"
    minutos < HORAS_DIA * MINUTOS_HORA -> "Última renovação: há ${minutos / MINUTOS_HORA} h"
    else -> "Última renovação: ${formatarDataHoraSessao(iso)}"
}

fun mensagemEncerrarTodasSessoes(quantidade: Int): String {
    val inicio =
        if (quantidade == 1) {
            "A outra sessão será encerrada."
        } else {
            "As outras $quantidade sessões serão encerradas."
        }
    return "$inicio Este dispositivo continua conectado. " +
        "O acesso nos outros dispositivos termina em até 15 minutos. " +
        "Os agentes MCP conectados não são afetados."
}

internal fun formatarDataHoraSessao(iso: String): String {
    val instant = runCatching { kotlin.time.Instant.parse(iso) }.getOrNull() ?: return iso
    val local = instant.toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    val dd = local.day.toString().padStart(2, '0')
    val mm = local.month.number.toString().padStart(2, '0')
    val hh = local.hour.toString().padStart(2, '0')
    val mi = local.minute.toString().padStart(2, '0')
    return "$dd/$mm/${local.year}, $hh:$mi"
}
