package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.api.SessaoConta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

data class EstadoSessoesConta(
    val itens: List<SessaoConta> = emptyList(),
    val carregando: Boolean = true,
    val erro: String? = null,
    val erroAcao: String? = null,
    val encerrandoId: String? = null,
    val encerrandoTodas: Boolean = false,
)

class SessoesContaViewModel(
    private val api: RotinaApi,
    private val sessaoAtiva: SessaoAtivaStore,
    val escopo: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    private val _estado = MutableStateFlow(EstadoSessoesConta())
    val estado: StateFlow<EstadoSessoesConta> = _estado.asStateFlow()

    fun agoraMs(): Long = clock.now().toEpochMilliseconds()

    fun limpar() {
        _estado.value = EstadoSessoesConta()
    }

    suspend fun carregar() {
        _estado.update { it.copy(carregando = it.itens.isEmpty(), erro = null) }
        try {
            val itens = api.listarSessoes().sortedWith(ordemSessoes())
            _estado.update { it.copy(itens = itens, carregando = false, erro = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro) {
            mensagemDeErro(e)
            _estado.update { it.copy(carregando = false, erro = "Não foi possível carregar as sessões") }
        }
    }

    suspend fun encerrar(id: String): Boolean {
        if (_estado.value.encerrandoId != null || _estado.value.encerrandoTodas) return false
        val aindaAtiva = _estado.value.itens.any { it.id == id }
        _estado.update { it.copy(encerrandoId = id, erroAcao = null) }
        return try {
            val atuais = api.listarSessoes()
            val presente = atuais.any { it.id == id }
            api.encerrarSessao(id)
            val depois = api.listarSessoes().sortedWith(ordemSessoes())
            _estado.update { it.copy(itens = depois, encerrandoId = null) }
            sessaoAtiva.avisar(if (presente && aindaAtiva) "Sessão encerrada." else "Essa sessão já estava encerrada.")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro) {
            mensagemDeErro(e)
            _estado.update {
                it.copy(encerrandoId = null, erroAcao = "Não foi possível encerrar a sessão. Tente novamente.")
            }
            false
        }
    }

    suspend fun encerrarOutras(): Boolean {
        if (_estado.value.encerrandoId != null || _estado.value.encerrandoTodas) return false
        _estado.update { it.copy(encerrandoTodas = true, erroAcao = null) }
        return try {
            api.encerrarOutrasSessoes()
            val depois = api.listarSessoes().sortedWith(ordemSessoes())
            _estado.update { it.copy(itens = depois, encerrandoTodas = false) }
            sessaoAtiva.avisar("As outras sessões foram encerradas.")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro) {
            mensagemDeErro(e)
            runCatching { api.listarSessoes().sortedWith(ordemSessoes()) }
                .onSuccess { lista -> _estado.update { it.copy(itens = lista) } }
            _estado.update {
                it.copy(
                    encerrandoTodas = false,
                    erroAcao = "Não foi possível encerrar as outras sessões. Tente novamente.",
                )
            }
            false
        }
    }

    private fun ordemSessoes() = compareBy<SessaoConta> { if (it.atual) 0 else 1 }
        .thenByDescending { it.ultimoUsoEm ?: "" }
}
