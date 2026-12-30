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
    private var geracao = 0

    fun agoraMs(): Long = clock.now().toEpochMilliseconds()

    fun limpar() {
        geracao += 1
        _estado.value = EstadoSessoesConta()
    }

    suspend fun carregar() {
        val minha = geracao
        _estado.update { it.copy(carregando = it.itens.isEmpty(), erro = null) }
        try {
            val itens = ordenarSessoesConta(api.listarSessoes())
            if (minha != geracao) return
            _estado.update { it.copy(itens = itens, carregando = false, erro = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiErro) {
            if (minha != geracao) return
            _estado.update { it.copy(carregando = false, erro = "Não foi possível carregar as sessões.") }
        }
    }

    suspend fun encerrar(id: String): Boolean {
        if (_estado.value.encerrandoId != null || _estado.value.encerrandoTodas) return false
        val minha = geracao
        val aindaAtiva = _estado.value.itens.any { it.id == id }
        _estado.update { it.copy(encerrandoId = id, erroAcao = null) }
        var ok = false
        try {
            val atuais = api.listarSessoes()
            ok = encerrarSeGeracaoAtual(id, minha, atuais, aindaAtiva)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiErro) {
            if (minha == geracao) {
                _estado.update {
                    it.copy(encerrandoId = null, erroAcao = "Não foi possível encerrar a sessão. Tente novamente.")
                }
            }
        }
        return ok
    }

    private suspend fun encerrarSeGeracaoAtual(
        id: String,
        minha: Int,
        atuais: List<SessaoConta>,
        aindaAtiva: Boolean,
    ): Boolean {
        var ok = false
        if (minha == geracao) {
            val presente = atuais.any { it.id == id }
            api.encerrarSessao(id)
            ok = concluirEncerrar(minha, presente, aindaAtiva)
        }
        return ok
    }

    private suspend fun concluirEncerrar(minha: Int, presente: Boolean, aindaAtiva: Boolean): Boolean {
        var ok = false
        if (minha == geracao) {
            val depois = ordenarSessoesConta(api.listarSessoes())
            if (minha == geracao) {
                _estado.update { it.copy(itens = depois, encerrandoId = null) }
                val aviso = if (presente && aindaAtiva) "Sessão encerrada." else "Essa sessão já estava encerrada."
                sessaoAtiva.avisar(aviso)
                ok = true
            }
        }
        return ok
    }

    suspend fun encerrarOutras(): Boolean {
        if (_estado.value.encerrandoId != null || _estado.value.encerrandoTodas) return false
        val minha = geracao
        _estado.update { it.copy(encerrandoTodas = true, erroAcao = null) }
        var ok = false
        try {
            api.encerrarOutrasSessoes()
            val depois = ordenarSessoesConta(api.listarSessoes())
            if (minha == geracao) {
                _estado.update { it.copy(itens = depois, encerrandoTodas = false) }
                sessaoAtiva.avisar("As outras sessões foram encerradas.")
                ok = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiErro) {
            val lista = runCatching { ordenarSessoesConta(api.listarSessoes()) }.getOrNull()
            if (minha == geracao) {
                if (lista != null) {
                    _estado.update { it.copy(itens = lista) }
                }
                _estado.update {
                    it.copy(
                        encerrandoTodas = false,
                        erroAcao = "Não foi possível encerrar as outras sessões. Tente novamente.",
                    )
                }
            }
        }
        return ok
    }
}
