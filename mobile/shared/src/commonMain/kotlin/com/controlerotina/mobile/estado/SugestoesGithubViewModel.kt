package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.GithubSugestao
import com.controlerotina.mobile.api.Prioridade
import com.controlerotina.mobile.api.RotinaApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.coroutines.cancellation.CancellationException

data class EstadoSugestoesGithub(
    val itens: List<GithubSugestao> = emptyList(),
    val carregando: Boolean = true,
    val atualizando: Boolean = false,
    val erro: String? = null,
    val ocupadoId: String? = null,
)

/** Sheet de aceitar: defaults MEDIA / 30 alinhados à API (design D4). */
data class FormAceitarSugestao(
    val sugestaoId: String? = null,
    val duracao: String = "30",
    val prioridade: Prioridade = Prioridade.MEDIA,
    val enviando: Boolean = false,
    val erro: String? = null,
)

/** Caixa de entrada de issues do GitHub (spec `ui-github-sugestao` / D6). */
class SugestoesGithubViewModel(
    private val api: RotinaApi,
    private val sessaoAtiva: SessaoAtivaStore,
    val escopo: CoroutineScope,
) {
    private val _estado = MutableStateFlow(EstadoSugestoesGithub())
    val estado: StateFlow<EstadoSugestoesGithub> = _estado.asStateFlow()

    private val _aceitar = MutableStateFlow(FormAceitarSugestao())
    val aceitar: StateFlow<FormAceitarSugestao> = _aceitar.asStateFlow()

    fun limpar() {
        _estado.value = EstadoSugestoesGithub()
        _aceitar.value = FormAceitarSugestao()
    }

    suspend fun recarregar(puxando: Boolean = false) {
        _estado.update { it.copy(carregando = it.itens.isEmpty(), atualizando = puxando, erro = null) }
        try {
            val itens = api.listarSugestoesGithub()
            _estado.update { it.copy(itens = itens, carregando = false, atualizando = false, erro = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro) {
            _estado.update { it.copy(carregando = false, atualizando = false, erro = mensagemDeErro(e)) }
        }
    }

    fun abrirAceitar(id: String) {
        _aceitar.value = FormAceitarSugestao(sugestaoId = id)
    }

    fun fecharAceitar() {
        _aceitar.value = FormAceitarSugestao()
    }

    fun alterarAceitar(mudar: (FormAceitarSugestao) -> FormAceitarSugestao) = _aceitar.update {
        val novo = mudar(it)
        novo.copy(duracao = novo.duracao.filter(Char::isDigit).take(4), erro = null)
    }

    /** `true` se criou a tarefa; remove o item da lista e permanece na caixa. */
    suspend fun confirmarAceitar(): Boolean {
        val form = _aceitar.value
        val id = form.sugestaoId ?: return false
        if (form.enviando || _estado.value.ocupadoId != null) return false
        val duracao = form.duracao.toIntOrNull()
        if (duracao == null || duracao < 1) {
            _aceitar.update { it.copy(erro = "Informe a duração em minutos") }
            return false
        }
        _aceitar.update { it.copy(enviando = true, erro = null) }
        _estado.update { it.copy(ocupadoId = id) }
        return try {
            api.aceitarSugestaoGithub(id, duracao, form.prioridade)
            _estado.update { it.copy(itens = it.itens.filter { s -> s.id != id }, ocupadoId = null) }
            _aceitar.value = FormAceitarSugestao()
            sessaoAtiva.avisar("Sugestão aceita — tarefa criada")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro.Http) {
            _aceitar.update { it.copy(enviando = false, erro = mensagemDeErro(e)) }
            _estado.update { it.copy(ocupadoId = null) }
            if (e.status == 404 || e.status == 409) recarregar()
            false
        } catch (e: ApiErro) {
            _aceitar.update { it.copy(enviando = false, erro = mensagemDeErro(e)) }
            _estado.update { it.copy(ocupadoId = null) }
            false
        }
    }

    /** `true` se descartou; remove o item. Chamado só após confirmação na UI. */
    suspend fun descartar(id: String): Boolean {
        if (_estado.value.ocupadoId != null) return false
        _estado.update { it.copy(ocupadoId = id) }
        return try {
            api.descartarSugestaoGithub(id)
            _estado.update { it.copy(itens = it.itens.filter { s -> s.id != id }, ocupadoId = null) }
            sessaoAtiva.avisar("Sugestão descartada")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiErro.Http) {
            _estado.update { it.copy(ocupadoId = null) }
            sessaoAtiva.avisar(mensagemDeErro(e))
            if (e.status == 404 || e.status == 409) recarregar()
            false
        } catch (e: ApiErro) {
            _estado.update { it.copy(ocupadoId = null) }
            sessaoAtiva.avisar(mensagemDeErro(e))
            false
        }
    }
}
