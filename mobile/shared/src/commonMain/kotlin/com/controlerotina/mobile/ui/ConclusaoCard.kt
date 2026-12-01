package com.controlerotina.mobile.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.dominio.DURACAO_CONCLUSAO_MS
import com.controlerotina.mobile.dominio.ResultadoConclusaoHabito
import com.controlerotina.mobile.dominio.StatusConclusaoHabito
import com.controlerotina.mobile.dominio.pontosDoCheck
import com.controlerotina.mobile.dominio.quadroDaConclusao
import com.controlerotina.mobile.dominio.resultadoConclusaoHabito
import com.controlerotina.mobile.dominio.semMovimento
import kotlin.coroutines.coroutineContext

/** Selo exibido durante a animação de um hábito concluído direto (a duração inteira da meta, sem diálogo de minutos). */
internal fun seloDaConclusao(duracaoMinutos: Int): ResultadoConclusaoHabito? =
    if (duracaoMinutos > 0) resultadoConclusaoHabito(duracaoMinutos, duracaoMinutos) else null

/** Cores da conclusão, todas da paleta do tema: verde na meta, âmbar no parcial. */
internal data class CoresConclusao(val traco: Color, val faixa: Color, val xpFundo: Color, val xpTexto: Color)

internal fun coresDaConclusao(parcial: Boolean, p: PaletaRotina) = CoresConclusao(
    traco = if (parcial) p.aviso else p.sucesso,
    faixa = if (parcial) p.avisoFundo else p.sucessoFundo,
    xpFundo = p.xpSoft,
    xpTexto = p.xp,
)

/** Pontos do traço do check no canvas: centro [centro] e [dp] pixels por dp. */
internal fun tracoDoCheck(progresso: Float, centro: Offset, dp: Float): List<Offset> =
    pontosDoCheck(progresso).map { (x, y) -> Offset(centro.x + x * dp, centro.y + y * dp) }

/** O háptico dispara só quando o contador de sinais subiu desde o último valor visto na tela. */
internal fun deveVibrar(sinais: Int, visto: Int): Boolean = sinais > visto

/** O "+N XP" flutuante só existe durante a subida, e só quando houve ganho. */
internal fun xpFlutuanteVisivel(ativo: Boolean, ganhoXp: Int?, subida: Float): Boolean =
    ativo && ganhoXp != null && subida > 0f && subida < 1f

/** Deslocamento vertical (px, para cima) e opacidade do "+N XP" em [subida] (0..1). */
internal fun deslocamentoDoXp(subida: Float, alturaPx: Float): Int = (-alturaPx * subida).toInt()

/** O anel só aparece no meio do caminho: antes de começar e depois de sumir não há o que desenhar. */
internal fun anelVisivel(anel: Float): Boolean = anel in 0.001f..0.999f

/** Etiqueta do selo, nas cores do tema: verde na meta, âmbar no parcial. */
@Composable
internal fun SeloConclusao(selo: ResultadoConclusaoHabito) {
    val c = coresDaConclusao(selo.status == StatusConclusaoHabito.PARCIAL, Rotina.cores)
    Etiqueta(selo.rotulo, c.faixa, c.traco)
}

/**
 * Cartão com a animação de conclusão (mock animacoes-111-v2): faixa de sucesso que varre o card, check
 * que se desenha, pop com anel e "+N XP" subindo. [ativo] liga depois do 2xx; ao fim (ou se a tela sair
 * da composição) chama [onFim] uma vez por ativação para o ViewModel recarregar. Com a escala de animação
 * do sistema em zero vai direto ao estado final e chama [onFim] na hora. Cores só de [Rotina.cores].
 */
@Composable
internal fun ConclusaoCard(
    ativo: Boolean,
    ganhoXp: Int?,
    parcial: Boolean,
    onFim: () -> Unit,
    modifier: Modifier = Modifier,
    /** `false` no lançamento comum de quantidade: só o "+N XP" sobe, sem varredura, check, pop nem anel. */
    celebrar: Boolean = true,
    /** Muda a cada novo efeito no mesmo card (lançamentos seguidos) para reiniciar a animação. */
    chave: Any = Unit,
    conteudo: @Composable () -> Unit,
) {
    val tempo = remember { Animatable(0f) }

    LaunchedEffect(ativo, chave) {
        if (!ativo) return@LaunchedEffect tempo.snapTo(0f)
        tempo.snapTo(0f)
        try {
            if (!semMovimento(coroutineContext[MotionDurationScale]?.scaleFactor)) {
                tempo.animateTo(DURACAO_CONCLUSAO_MS.toFloat(), tween(DURACAO_CONCLUSAO_MS, easing = LinearEasing))
            }
        } finally {
            // Idempotente no ViewModel: roda também se a composição sair no meio da animação.
            onFim()
        }
    }

    val cores = coresDaConclusao(parcial, Rotina.cores)
    val comGanho = ganhoXp != null

    Box(
        modifier
            .graphicsLayer {
                scaleX = if (celebrar) quadroDaConclusao(tempo.value, parcial, comGanho).pop else 1f
                scaleY = scaleX
            }
            .drawWithContent {
                drawContent()
                if (!ativo || !celebrar || tempo.value <= 0f) return@drawWithContent
                val q = quadroDaConclusao(tempo.value, parcial, comGanho)
                val raio = CornerRadius(12.dp.toPx())
                if (q.varredura < 1f) {
                    clipRect(right = size.width * q.varredura) {
                        drawRoundRect(cores.faixa, size = size, cornerRadius = raio, alpha = 0.6f)
                    }
                }
                if (anelVisivel(q.anel)) {
                    drawRoundRect(cores.traco, size = size, cornerRadius = raio, style = Stroke(2.dp.toPx()), alpha = 1f - q.anel)
                }
                val pontos = tracoDoCheck(q.check, Offset(size.width - 28.dp.toPx(), size.height / 2), 1.dp.toPx())
                if (pontos.size >= 2) {
                    val caminho = Path().apply {
                        moveTo(pontos.first().x, pontos.first().y)
                        pontos.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(caminho, cores.traco, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            },
    ) {
        conteudo()
        val subida = quadroDaConclusao(tempo.value, parcial, comGanho).subida
        if (xpFlutuanteVisivel(ativo, ganhoXp, subida)) {
            // Decorativo: o aviso acessível é o snackbar "Concluído! +N XP".
            Surface(
                color = cores.xpFundo,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 12.dp)
                    .offset { IntOffset(0, deslocamentoDoXp(subida, 28.dp.toPx())) }
                    .graphicsLayer { alpha = 1f - subida }
                    .clearAndSetSemantics {},
            ) {
                Text("+$ganhoXp XP", Modifier.padding(horizontal = 8.dp, vertical = 2.dp), cores.xpTexto, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/**
 * Háptico curto, uma vez por conclusão aceita pela API: [sinais] (de `Conclusoes.sinais`) sobe só no
 * sucesso. O valor já existente ao entrar na tela não vibra de novo.
 */
@Composable
internal fun HapticoDeConclusao(sinais: Int) {
    val haptico = LocalHapticFeedback.current
    var visto by remember { mutableIntStateOf(sinais) }
    LaunchedEffect(sinais) {
        if (deveVibrar(sinais, visto)) vibrarConclusao(haptico)
        visto = sinais
    }
}

private fun vibrarConclusao(haptico: HapticFeedback) {
    runCatching { haptico.performHapticFeedback(HapticFeedbackType.Confirm) }
        .onFailure { haptico.performHapticFeedback(HapticFeedbackType.LongPress) }
}
