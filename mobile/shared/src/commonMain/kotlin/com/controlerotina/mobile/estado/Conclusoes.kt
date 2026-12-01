package com.controlerotina.mobile.estado

import com.controlerotina.mobile.dominio.EfeitoLancamento
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** O que a tela precisa para animar: ids concluindo, XP de cada um e o contador de sinais de háptico. */
data class EstadoConclusoes(
    val ids: Set<String> = emptySet(),
    /** XP ganho por id (só ganhos positivos), para o "+N XP" que sobe no card. */
    val ganhos: Map<String, Int> = emptyMap(),
    /** Sobe uma vez por conclusão aceita; monotônico, a tela compara com o último valor visto. */
    val sinais: Int = 0,
    /** Efeito do último lançamento confirmado de cada hábito por quantidade (chip e/ou celebração). */
    val metricas: Map<String, EfeitoMetrica> = emptyMap(),
)

/** Efeito de um lançamento confirmado; [seq] distingue lançamentos seguidos no mesmo card. */
data class EfeitoMetrica(val chipXp: Int?, val celebrar: Boolean, val seq: Int)

/**
 * Conclusões confirmadas pela API cuja animação ainda está rodando (change animacao-conclusao, D5).
 *
 * O id entra só depois do 2xx ([registrar]) e sai quando a animação termina ([encerrar]); até lá o
 * ViewModel adia o refetch para o card continuar montado. [EstadoConclusoes.sinais] dispara o háptico
 * na tela: erro, 409 e repetição nunca chegam aqui.
 */
class Conclusoes {
    private val _estado = MutableStateFlow(EstadoConclusoes())
    val estado: StateFlow<EstadoConclusoes> = _estado.asStateFlow()

    fun concluindo(id: String): Boolean = id in _estado.value.ids

    /** `false` se o id já está concluindo (nada muda e não há sinal de háptico). */
    fun registrar(id: String, ganhoXp: Int?): Boolean {
        if (concluindo(id)) return false
        _estado.update {
            it.copy(
                ids = it.ids + id,
                ganhos = if (ganhoXp != null && ganhoXp > 0) it.ganhos + (id to ganhoXp) else it.ganhos,
                sinais = it.sinais + 1,
            )
        }
        return true
    }

    /** `false` se o id não estava concluindo (chamada repetida ou tardia). */
    fun encerrar(id: String): Boolean {
        if (!concluindo(id)) return false
        _estado.update { it.copy(ids = it.ids - id, ganhos = it.ganhos - id) }
        return true
    }

    /**
     * Lançamento de quantidade confirmado: guarda o efeito do card (sem recolhê-lo) e só sobe o sinal de
     * háptico quando [EfeitoLancamento.celebrar]. Efeito vazio (desfazer, XP igual) não muda nada.
     */
    fun registrarMetrica(id: String, efeito: EfeitoLancamento) {
        if (efeito.vazio) return
        _estado.update {
            val seq = (it.metricas[id]?.seq ?: 0) + 1
            it.copy(
                metricas = it.metricas + (id to EfeitoMetrica(efeito.chipXp, efeito.celebrar, seq)),
                sinais = if (efeito.celebrar) it.sinais + 1 else it.sinais,
            )
        }
    }

    /** Fim da animação do efeito [seq]; um efeito mais novo no mesmo card não é apagado. */
    fun encerrarMetrica(id: String, seq: Int) {
        _estado.update { if (it.metricas[id]?.seq == seq) it.copy(metricas = it.metricas - id) else it }
    }

    fun limpar() {
        _estado.update { it.copy(ids = emptySet(), ganhos = emptyMap(), metricas = emptyMap()) }
    }
}
