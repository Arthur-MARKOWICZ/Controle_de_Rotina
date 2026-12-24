package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.BlocoPlano
import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.StatusExecucao
import com.controlerotina.mobile.api.StatusPlano
import com.controlerotina.mobile.api.StatusTarefa
import com.controlerotina.mobile.api.Tarefa

// Regras puras de "o que o usuário pode fazer agora" (design D6). Espelham ui-tarefa-sessao
// da web; a API continua sendo a autoridade e recusa o que escapar.

private val STATUS_COM_PROGRESSO = setOf(StatusTarefa.PENDENTE, StatusTarefa.EM_PROGRESSO, StatusTarefa.ATRASADA)

/** Iniciar/Concluir de sessão avulsa num card da lista de tarefas. */
fun podeSessaoAvulsa(tarefa: Tarefa): Boolean =
    !tarefa.deletada &&
        !tarefa.bloqueada &&
        !tarefa.temFilhos &&
        tarefa.restanteMinutos > 0 &&
        tarefa.status in STATUS_COM_PROGRESSO

enum class AcaoBloco { INICIAR, CONCLUIR, ABORTAR }

/** Ações de um bloco na tela Hoje: só em plano aprovado, conforme o estado da execução. */
fun acoesDoBloco(statusPlano: StatusPlano, statusExecucao: StatusExecucao?): Set<AcaoBloco> {
    if (statusPlano != StatusPlano.APROVADO) return emptySet()
    return when (statusExecucao ?: StatusExecucao.NAO_INICIADO) {
        StatusExecucao.NAO_INICIADO, StatusExecucao.ABORTADO -> setOf(AcaoBloco.INICIAR)
        StatusExecucao.EM_ANDAMENTO -> setOf(AcaoBloco.CONCLUIR, AcaoBloco.ABORTAR)
        StatusExecucao.CONCLUIDO -> emptySet()
    }
}

/** Iniciar/Concluir direto de hábito: não cumprido e sem sessão em andamento. */
fun podeAgirNoHabito(habito: HabitoDoDia): Boolean =
    !habito.ehMetrica && !habito.cumprido && habito.emAndamento == null

/** Horário de início do bloco, ou o aviso de que não coube; `null` em dia sem janela. */
fun rotuloHorario(bloco: BlocoPlano): String? =
    bloco.horaInicio ?: if (bloco.foraDaJanela) "Não coube na janela" else null

// ---- Picker de duração ----

val PRESETS_DURACAO = listOf(15, 25, 30, 45, 60)

fun presetHabilitado(preset: Int, restanteMinutos: Int): Boolean = preset in 1..restanteMinutos

/** Duração aceita pela sessão avulsa: entre 1 e o restante; fora disso, `null`. */
fun duracaoValida(minutos: Int?, restanteMinutos: Int): Int? =
    minutos?.takeIf { restanteMinutos >= 1 && it in 1..restanteMinutos }

// ---- Hábito por quantidade (espelha `HabitoMetricaDiaCalculo` e `XpMotor.xpMetricaDia` do backend) ----

const val XP_CHEIO_METRICA = 10
const val MENSAGEM_VALOR_INVALIDO = "Informe um número a partir de 0."

/** `0` com valor 0; senão `max(1, round(10 × min(valor, meta) / meta))`. */
fun xpMetricaDia(valor: Int, meta: Int): Int {
    if (valor <= 0 || meta <= 0) return 0
    val bruto = XP_CHEIO_METRICA * minOf(valor, meta).toDouble() / meta
    return maxOf(1, kotlin.math.floor(bruto + 0.5).toInt())
}

fun estadoMetrica(valor: Int, meta: Int): EstadoMetrica = when {
    valor <= 0 -> EstadoMetrica.VAZIO
    valor >= meta -> EstadoMetrica.COMPLETO
    else -> EstadoMetrica.PARCIAL
}

/** Texto do marcador (além da cor): vazio quando não há marcador. */
fun rotuloEstadoMetrica(valor: Int, meta: Int): String = when (estadoMetrica(valor, meta)) {
    EstadoMetrica.VAZIO -> ""
    EstadoMetrica.PARCIAL -> "Parcial"
    EstadoMetrica.COMPLETO -> if (valor > meta) "Superou +${valor - meta}" else "Meta batida"
}

/** Barra de progresso de 0 a 1, limitada a 100%. */
fun fracaoMetrica(valor: Int, meta: Int): Float =
    if (meta <= 0) 0f else (valor.toFloat() / meta).coerceIn(0f, 1f)

/** Valor exato digitado: inteiro a partir de 0; vazio, negativo, decimal ou enorme viram `null`. */
fun interpretarValorExato(texto: String): Int? {
    val limpo = texto.trim()
    if (limpo.isEmpty() || !limpo.all { it in '0'..'9' }) return null
    return limpo.toLongOrNull()?.takeIf { it <= 2_000_000_000L }?.toInt()
}
