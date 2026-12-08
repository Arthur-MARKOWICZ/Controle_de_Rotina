package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.HabitoDoDia
import kotlinx.datetime.LocalTime

// Lembrete "o que falta hoje" dos hábitos (change mobile-lembrete-habitos-faltam): regras puras.

/** Limite fixo de horários (decisão da issue #124). */
const val MAX_HORARIOS_HABITOS = 6

val HORARIO_PADRAO_HABITOS = LocalTime(18, 0)

/** Itens do cartão "Faltam hoje" recolhido. */
const val ITENS_FALTANTES_RECOLHIDO = 3

const val TAMANHO_PAGINA_FALTANTES = 10

/** Máximo de títulos no texto do aviso. */
private const val TITULOS_NO_AVISO = 2

data class HorarioHabitos(val hora: LocalTime, val ligado: Boolean = true)

sealed interface ResultadoAdicao {
    data class Adicionado(val lista: List<HorarioHabitos>) : ResultadoAdicao
    data object Duplicado : ResultadoAdicao
    data object LimiteAtingido : ResultadoAdicao
}

fun adicionarHorario(lista: List<HorarioHabitos>, hora: LocalTime): ResultadoAdicao = when {
    lista.any { it.hora == hora } -> ResultadoAdicao.Duplicado
    lista.size >= MAX_HORARIOS_HABITOS -> ResultadoAdicao.LimiteAtingido
    else -> ResultadoAdicao.Adicionado((lista + HorarioHabitos(hora)).sortedBy { it.hora })
}

fun removerHorario(lista: List<HorarioHabitos>, hora: LocalTime): List<HorarioHabitos> = lista.filter { it.hora != hora }

fun alternarHorario(lista: List<HorarioHabitos>, hora: LocalTime, ligado: Boolean): List<HorarioHabitos> =
    lista.map { if (it.hora == hora) it.copy(ligado = ligado) else it }

/** Faixa de ids das notificações de hábitos: 10000 + minuto do dia (0..1439), sem colidir com 1001/1002. */
const val ID_HABITOS_MIN = 10000
const val ID_HABITOS_MAX = ID_HABITOS_MIN + 24 * 60 - 1

fun idNotificacaoHabitos(hora: LocalTime): Int = ID_HABITOS_MIN + hora.hour * 60 + hora.minute

/** O id é de uma notificação de hábitos? Intervalo fechado, não `>=`, para não pegar ids futuros acima da faixa. */
fun ehIdNotificacaoHabitos(id: Int): Boolean = id in ID_HABITOS_MIN..ID_HABITOS_MAX

/** Hábitos que ainda faltam, na ordem da API. Métrica parcial (`cumprido=false`) conta. */
fun pendentesDoDia(habitos: List<HabitoDoDia>): List<HabitoDoDia> = habitos.filter { !it.cumprido }

fun montarFaltamHoje(habitos: List<HabitoDoDia>, hora: LocalTime): Notificacao? {
    val pendentes = pendentesDoDia(habitos)
    if (pendentes.isEmpty()) return null
    val titulos = pendentes.map { it.titulo.ifBlank { "Hábito" } }
    val n = titulos.size
    val texto = when (n) {
        1 -> "Falta 1 hábito hoje: ${titulos[0]}"
        2 -> "Faltam 2 hábitos hoje: ${titulos[0]} e ${titulos[1]}"
        else -> {
            val resto = n - TITULOS_NO_AVISO
            "Faltam $n hábitos hoje: ${titulos.take(TITULOS_NO_AVISO).joinToString(", ")} e mais $resto"
        }
    }
    return Notificacao(null, "Hábitos de hoje", texto, DestinoLembrete.HABITOS, idNotificacaoHabitos(hora))
}

/** Itens visíveis do cartão e dados do rodapé. [inicio]/[fim] são 1-based (0 se vazio). */
data class PaginaFaltantes(
    val itens: List<HabitoDoDia>,
    val inicio: Int,
    val fim: Int,
    val total: Int,
    val pagina: Int,
    val temAnterior: Boolean,
    val temProxima: Boolean,
)

fun paginarFaltantes(pendentes: List<HabitoDoDia>, expandido: Boolean, pagina: Int): PaginaFaltantes {
    val total = pendentes.size
    if (!expandido) {
        val itens = pendentes.take(ITENS_FALTANTES_RECOLHIDO)
        return PaginaFaltantes(itens, if (itens.isEmpty()) 0 else 1, itens.size, total, 0, false, false)
    }
    val ultima = if (total == 0) 0 else (total - 1) / TAMANHO_PAGINA_FALTANTES
    val p = pagina.coerceIn(0, ultima)
    val itens = pendentes.drop(p * TAMANHO_PAGINA_FALTANTES).take(TAMANHO_PAGINA_FALTANTES)
    val inicio = if (itens.isEmpty()) 0 else p * TAMANHO_PAGINA_FALTANTES + 1
    return PaginaFaltantes(itens, inicio, if (itens.isEmpty()) 0 else inicio + itens.size - 1, total, p, p > 0, p < ultima)
}
