package com.controlerotina.mobile.dominio

import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.MetricaDia

// Regras puras do feedback visual de conclusão (change animacao-conclusao). Espelham
// frontend-web/src/habito/resultadoConclusaoHabito.ts: o servidor continua sendo a fonte da verdade
// (`suficiente` só com 100% da meta); aqui só se escolhe o selo exibido durante a animação.

enum class StatusConclusaoHabito { META, PARCIAL }

data class ResultadoConclusaoHabito(val status: StatusConclusaoHabito, val rotulo: String)

/**
 * "Meta batida" quando [minutos] alcança [duracao]; "Parcial X/Y min" abaixo disso.
 * Minutos acima da meta continuam sendo meta batida (o rótulo não mostra o excedente).
 */
fun resultadoConclusaoHabito(minutos: Int, duracao: Int): ResultadoConclusaoHabito {
    require(duracao > 0) { "A duração do hábito deve ser positiva: $duracao" }
    require(minutos > 0) { "Os minutos informados devem ser positivos: $minutos" }
    return if (minutos < duracao) {
        ResultadoConclusaoHabito(StatusConclusaoHabito.PARCIAL, "Parcial $minutos/$duracao min")
    } else {
        ResultadoConclusaoHabito(StatusConclusaoHabito.META, "Meta batida")
    }
}

/**
 * `true` quando a escala de animação do sistema é zero (Android: "Remover animações"): a conclusão
 * vai direto ao estado final. [escala] nulo (sem informação) mantém o movimento.
 */
fun semMovimento(escala: Float?): Boolean {
    if (escala == null) return false
    require(escala.isFinite() && escala >= 0f) { "Escala de animação inválida: $escala" }
    return escala == 0f
}

// ---- Linha do tempo da animação (mock animacoes-111-v2) ----

/** Duração total: varredura, check, pop/anel e "+N XP" cabem em ~1,1 s (design: ≤ ~1,3 s). */
const val DURACAO_CONCLUSAO_MS = 1100

/** Progresso de cada parte da animação, cada um em 0..1 (o pop é a escala do card, 1..1,03). */
data class QuadroConclusao(
    val varredura: Float,
    val check: Float,
    val pop: Float,
    val anel: Float,
    val subida: Float,
)

private fun suave(ms: Float, inicio: Float, duracao: Float): Float {
    val x = ((ms - inicio) / duracao).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/**
 * Estado de cada parte em [ms] desde o início da animação. O anel é só do sucesso (parcial não tem anel)
 * e o "+N XP" só sobe quando houve ganho.
 */
fun quadroDaConclusao(ms: Float, parcial: Boolean, comGanho: Boolean): QuadroConclusao {
    require(ms.isFinite() && ms >= 0f) { "Tempo de animação inválido: $ms" }
    val pop = when {
        ms < 250f -> 1f
        ms < 370f -> 1f + 0.03f * suave(ms, 250f, 120f)
        else -> 1.03f - 0.03f * suave(ms, 370f, 180f)
    }
    return QuadroConclusao(
        varredura = suave(ms, 0f, 450f),
        check = suave(ms, 150f, 300f),
        pop = pop,
        anel = if (parcial) 0f else suave(ms, 250f, 500f),
        subida = if (comGanho) suave(ms, 300f, 800f) else 0f,
    )
}

/** Vértices (em dp, relativos ao centro) do traço do check já desenhado até [progresso] (0..1). */
fun pontosDoCheck(progresso: Float): List<Pair<Float, Float>> {
    require(progresso in 0f..1f) { "Progresso do check fora de 0..1: $progresso" }
    val a = -7f to 0f
    val b = -2f to 5f
    val d = 8f to -6f
    if (progresso == 0f) return emptyList()
    if (progresso < 0.4f) {
        val f = progresso / 0.4f
        return listOf(a, (a.first + (b.first - a.first) * f) to (a.second + (b.second - a.second) * f))
    }
    val f = (progresso - 0.4f) / 0.6f
    return listOf(a, b, (b.first + (d.first - b.first) * f) to (b.second + (d.second - b.second) * f))
}

// ---- Hábito por quantidade (METRICA): o que mostrar depois que a API confirma um lançamento ----

/** Efeito visual de um lançamento confirmado: chip "+N XP" (só se subiu) e celebração (só ao cruzar a meta). */
data class EfeitoLancamento(val chipXp: Int?, val celebrar: Boolean) {
    val vazio: Boolean get() = chipXp == null && !celebrar
}

/**
 * Decide o efeito a partir do estado confirmado ANTERIOR e da resposta da API. O chip é o `xpDoDia`
 * menos o `xpAnterior` devolvido pelo servidor (só positivo); celebra só quando o estado anterior
 * não era COMPLETO e a resposta é COMPLETO (manter COMPLETO ou voltar a um estado menor não celebra).
 */
fun efeitoDoLancamento(anterior: EstadoMetrica?, resposta: MetricaDia): EfeitoLancamento {
    val variacao = resposta.xpDoDia - resposta.xpAnterior
    return EfeitoLancamento(
        chipXp = variacao.takeIf { it > 0 },
        celebrar = anterior != EstadoMetrica.COMPLETO && resposta.estado == EstadoMetrica.COMPLETO,
    )
}

/** Subiu de nível: precisa de nível conhecido antes (sem base, a primeira resposta só serve de base). */
fun subiuDeNivel(anterior: Int?, atual: Int?): Boolean = anterior != null && atual != null && atual > anterior
