package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.MetricaDia
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.dominio.MENSAGEM_VALOR_INVALIDO
import com.controlerotina.mobile.dominio.efeitoDoLancamento
import com.controlerotina.mobile.dominio.estadoMetrica
import com.controlerotina.mobile.dominio.interpretarValorExato
import com.controlerotina.mobile.dominio.podeAgirNoHabito
import com.controlerotina.mobile.dominio.subiuDeNivel
import com.controlerotina.mobile.dominio.xpMetricaDia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

data class EstadoHabitos(
    val habitos: List<HabitoDoDia> = emptyList(),
    val carregando: Boolean = true,
    val atualizando: Boolean = false,
    val erro: String? = null,
    val ocupado: String? = null,
)

/** Tela Hábitos: hábitos do dia com iniciar e concluir direto (spec mobile-habitos). */
class HabitosViewModel(
    private val api: RotinaApi,
    private val sessaoAtiva: SessaoAtivaStore,
    private val hoje: () -> String,
    val escopo: CoroutineScope,
    /** Avisos por hábito: recebe a lista de hoje após cada carga com sucesso. */
    private val aoCarregar: suspend (List<HabitoDoDia>) -> Unit = {},
    /** Recebe o hábito logo após a conclusão confirmada. */
    private val aoConcluir: suspend (HabitoDoDia) -> Unit = {},
) {
    private val _estado = MutableStateFlow(EstadoHabitos())
    val estado: StateFlow<EstadoHabitos> = _estado.asStateFlow()

    /** Conclusões já confirmadas cuja animação ainda roda; o refetch espera [finalizarConclusao]. */
    val conclusoes = Conclusoes()

    fun podeAgir(habito: HabitoDoDia) = podeAgirNoHabito(habito)

    // Hábito por quantidade: toques otimistas, uma chamada por vez por hábito (fila).
    private val filas = mutableMapOf<String, Mutex>()
    private val pendentes = mutableMapOf<String, Int>()

    /** Último valor e XP confirmados pelo servidor, para onde o card volta quando a chamada falha. */
    private val confirmados = mutableMapOf<String, Pair<Int, Int>>()

    /** Estado (da API) do último lançamento confirmado: base para saber se este lançamento cruzou a meta. */
    private val estadosConfirmados = mutableMapOf<String, EstadoMetrica>()

    /** Último nível visto numa resposta de lançamento ou conclusão; só serve para avisar "Nível N!" na subida. */
    private var nivelConhecido: Int? = null

    /** Volta ao estado inicial, sem nada do usuário anterior na memória. */
    fun limpar() {
        _estado.value = EstadoHabitos()
        conclusoes.limpar()
        filas.clear()
        pendentes.clear()
        confirmados.clear()
        estadosConfirmados.clear()
        nivelConhecido = null
    }

    suspend fun carregar(puxando: Boolean = false) {
        _estado.update {
            if (it.habitos.isEmpty() && !puxando) it.copy(carregando = true, erro = null)
            else it.copy(atualizando = true, erro = null)
        }
        try {
            val lista = api.habitosDoDia(hoje())
            lista.filter { it.ehMetrica }.forEach {
                confirmados[it.id] = (it.valor ?: 0) to (it.xpDoDia ?: 0)
                estadosConfirmados[it.id] = it.estado ?: estadoMetrica(it.valor ?: 0, it.metaDiaria ?: 1)
            }
            _estado.update { atual ->
                // Toque em voo: mantém o valor otimista; o fim da fila adota o do servidor.
                val mesclada = lista.map { novo ->
                    if ((pendentes[novo.id] ?: 0) > 0) atual.habitos.firstOrNull { it.id == novo.id } ?: novo else novo
                }
                atual.copy(habitos = mesclada, carregando = false, atualizando = false)
            }
            semFalhar { aoCarregar(lista) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro) {
            _estado.update { it.copy(carregando = false, atualizando = false, erro = mensagemDeErro(e)) }
        }
    }

    suspend fun iniciar(habito: HabitoDoDia) = acao(habito) {
        val execucao = api.iniciarHabito(habito.id, hoje())
        sessaoAtiva.registrarInicio(habito.titulo, habito.duracaoMinutos, execucao)
        false
    }

    /** Só depois do 2xx o card anima; o refetch e o aviso de mudança esperam [finalizarConclusao]. */
    suspend fun concluir(habito: HabitoDoDia) {
        if (conclusoes.concluindo(habito.id)) return
        acao(habito) {
            val execucao = api.concluirHabitoDireto(habito.id, hoje())
            sessaoAtiva.avisar(mensagemConclusao(execucao.xp))
            execucao.xp?.progresso?.nivel?.let { nivelConhecido = maxOf(it, nivelConhecido ?: it) }
            semFalhar { aoConcluir(habito) }
            conclusoes.registrar(habito.id, execucao.xp?.ganhoNesteRequest)
        }
    }

    /** Os avisos são acessório: falha local deles não pode derrubar a tela. */
    private suspend fun semFalhar(bloco: suspend () -> Unit) {
        try {
            bloco()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** A animação do card terminou: recarrega a lista. Chamada repetida não faz nada. */
    suspend fun finalizarConclusao(id: String) {
        if (!conclusoes.encerrar(id)) return
        sessaoAtiva.notificarMudanca()
        carregar()
    }

    /** `+delta` (ou desfazer, se negativo) no valor de hoje; no zero, `-1` não faz nada nem chama a API. */
    suspend fun lancar(habito: HabitoDoDia, delta: Int) {
        val atual = _estado.value.habitos.firstOrNull { it.id == habito.id } ?: return
        if (!atual.ehMetrica || delta == 0) return
        val proximo = ((atual.valor ?: 0) + delta).coerceAtLeast(0)
        if (proximo == (atual.valor ?: 0)) return
        registrarMetrica(atual, proximo) { api.lancarMetrica(habito.id, delta) }
    }

    /** Valor exato do dia. Devolve a mensagem de erro de validação, ou `null` quando foi aceito. */
    suspend fun definirValor(habito: HabitoDoDia, texto: String): String? {
        val valor = interpretarValorExato(texto) ?: return MENSAGEM_VALOR_INVALIDO
        val atual = _estado.value.habitos.firstOrNull { it.id == habito.id } ?: return null
        if (!atual.ehMetrica) return null
        registrarMetrica(atual, valor) { api.definirValorMetrica(habito.id, valor) }
        return null
    }

    private suspend fun registrarMetrica(habito: HabitoDoDia, proximo: Int, chamada: suspend () -> MetricaDia) {
        val id = habito.id
        val meta = habito.metaDiaria ?: 1
        confirmados.getOrPut(id) { (habito.valor ?: 0) to (habito.xpDoDia ?: 0) }
        estadosConfirmados.getOrPut(id) { habito.estado ?: estadoMetrica(habito.valor ?: 0, meta) }
        aplicarMetrica(id, proximo, xpMetricaDia(proximo, meta))
        pendentes[id] = (pendentes[id] ?: 0) + 1
        var confirmou = false
        try {
            filas.getOrPut(id) { Mutex() }.withLock {
                try {
                    val r = chamada()
                    // Chip, celebração e háptico só aqui, depois do 2xx (em falha o contador reverte e nada disso ocorre).
                    val efeito = efeitoDoLancamento(estadosConfirmados[id], r)
                    confirmados[id] = r.valor to r.xpDoDia
                    estadosConfirmados[id] = r.estado
                    confirmou = true
                    conclusoes.registrarMetrica(id, efeito)
                    avisarNivel(r.progresso?.nivel)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // ApiErro, mas também JSON inválido/HTML do proxy (SerializationException) em 2xx.
                    sessaoAtiva.avisar("Não foi possível registrar. ${mensagemDeErro(e)}")
                }
            }
        } finally {
            val restantes = (pendentes[id] ?: 1) - 1
            pendentes[id] = restantes
            if (restantes == 0) {
                // Fila vazia: vale o que o servidor confirmou (em falha, o último valor bom).
                confirmados[id]?.let { (valor, xp) -> aplicarMetrica(id, valor, xp) }
                if (confirmou) sessaoAtiva.notificarMudanca()
            }
        }
    }

    /** Toast "Nível N!" na subida; sem nível conhecido antes, a resposta só vira a base. */
    private fun avisarNivel(nivel: Int?) {
        if (nivel == null) return
        if (subiuDeNivel(nivelConhecido, nivel)) sessaoAtiva.avisar("Nível $nivel!")
        nivelConhecido = maxOf(nivel, nivelConhecido ?: nivel)
    }

    /** A animação do efeito [seq] do card de quantidade terminou. */
    fun finalizarEfeitoMetrica(id: String, seq: Int) = conclusoes.encerrarMetrica(id, seq)

    private fun aplicarMetrica(id: String, valor: Int, xp: Int) {
        _estado.update { e ->
            e.copy(
                habitos = e.habitos.map { h ->
                    if (h.id != id) h else {
                        val meta = h.metaDiaria ?: 1
                        h.copy(
                            valor = valor,
                            xpDoDia = xp,
                            estado = estadoMetrica(valor, meta),
                            superou = valor > meta,
                            cumprido = valor > 0,
                        )
                    }
                },
            )
        }
    }

    /** [bloco] devolve `true` quando a conclusão foi aceita e o refetch deve esperar a animação. */
    private suspend fun acao(habito: HabitoDoDia, bloco: suspend () -> Boolean) {
        if (!podeAgirNoHabito(habito) || _estado.value.ocupado != null) return
        _estado.update { it.copy(ocupado = habito.id) }
        var adiarRecarga = false
        try {
            adiarRecarga = bloco()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro) {
            sessaoAtiva.avisar(mensagemDeErro(e))
        } finally {
            _estado.update { it.copy(ocupado = null) }
            if (!adiarRecarga) carregar()
        }
    }
}
