package com.controlerotina.mobile.estado

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.CriarHabitoRequest
import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.Habito
import com.controlerotina.mobile.api.Objetivo
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.api.Tag
import com.controlerotina.mobile.api.TipoHabito
import com.controlerotina.mobile.dominio.CampoHabito
import com.controlerotina.mobile.dominio.HabitoFormValores
import com.controlerotina.mobile.dominio.ValidacaoHabito
import com.controlerotina.mobile.dominio.formularioAlterado
import com.controlerotina.mobile.dominio.valorDe
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.cancellation.CancellationException

const val AVISO_LEMBRETES_REMOVIDOS = "Os lembretes foram removidos porque o horário foi limpo."
/** Textos do seletor de metas do formulário de hábito. */
const val SELETOR_METAS_TITULO = "Metas"
const val SELETOR_METAS_BOTAO = "Escolher metas"
const val SELETOR_METAS_VAZIO = "Nenhuma meta ativa. Crie no site."
const val META_INDISPONIVEL = "Meta indisponível"

const val MSG_OPCOES_INDISPONIVEIS = "Não foi possível carregar tags e metas."

/** Pedido de foco: [seq] cresce a cada pedido, para repetir o mesmo campo ainda dispara a rolagem. */
data class FocoErro(val campo: CampoHabito, val seq: Int)

data class EstadoHabitoForm(
    /** `null` ao criar. */
    val id: String? = null,
    /** Já foi aberto para [id]: a tela não recarrega ao girar (perderia o que foi digitado). */
    val aberto: Boolean = false,
    val carregando: Boolean = false,
    val erroCarga: String? = null,
    val valores: HabitoFormValores = HabitoFormValores(),
    val inicial: HabitoFormValores = HabitoFormValores(),
    val erros: Map<CampoHabito, String> = emptyMap(),
    /** Falha de rede ou 4xx/5xx ao salvar: fora dos campos e do chip. */
    val erroServidor: String? = null,
    val enviando: Boolean = false,
    val confirmandoSaida: Boolean = false,
    val avisoLembretes: Boolean = false,
    val foco: FocoErro? = null,
    val tags: List<Tag> = emptyList(),
    val objetivos: List<Objetivo> = emptyList(),
    /** Nomes dos já vinculados (vêm do hábito), para mostrar mesmo o que sumiu das listas. */
    val nomesTags: Map<String, String> = emptyMap(),
    val titulosObjetivos: Map<String, String> = emptyMap(),
    val erroOpcoes: String? = null,
) {
    val alterado: Boolean get() = formularioAlterado(inicial, valores)
    val tipoEditavel: Boolean get() = id == null

    /** Erros na ordem do formulário. */
    val errosOrdenados: List<Pair<CampoHabito, String>> get() = CampoHabito.entries.mapNotNull { c -> erros[c]?.let { c to it } }
    val pendencias: Int get() = erros.size
    val lembretesAtivos: Boolean get() = valores.horario.isNotBlank()
}

/**
 * Formulário de criar/editar hábito (spec `mobile-habito-formulario`): erros por campo só ao salvar,
 * chip de pendências que percorre os erros, erro do servidor separado e trava de duplo toque.
 * [aoMudar] roda depois de salvar ou excluir (ex.: reagendar lembretes).
 */
class HabitoFormViewModel(
    private val api: RotinaApi,
    private val sessaoAtiva: SessaoAtivaStore,
    private val aoMudar: suspend (Habito?) -> Unit = {},
) {
    private val _estado = MutableStateFlow(EstadoHabitoForm())
    val estado: StateFlow<EstadoHabitoForm> = _estado.asStateFlow()

    private var seqFoco = 0

    fun limpar() {
        _estado.value = EstadoHabitoForm()
    }

    /** `id` nulo abre vazio (tipo por tempo, 30 min, nenhum dia); com id carrega o hábito. */
    suspend fun abrir(id: String?) {
        _estado.value = EstadoHabitoForm(id = id, aberto = true, carregando = id != null)
        if (id != null) {
            try {
                val h = api.habito(id)
                val valores = HabitoFormValores.de(h)
                _estado.update {
                    it.copy(
                        carregando = false,
                        valores = valores,
                        inicial = valores,
                        nomesTags = h.tags.associate { t -> t.id to t.nome },
                        titulosObjetivos = h.objetivos.associate { o -> o.id to o.titulo },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estado.update { it.copy(carregando = false, erroCarga = mensagemDeErro(e)) }
                return
            }
        }
        carregarOpcoes()
    }

    /** Tags e objetivos ativos para os seletores; falha não impede salvar. */
    suspend fun carregarOpcoes() {
        try {
            val tags = api.listarTags()
            val objetivos = api.listarObjetivosAtivos()
            _estado.update { it.copy(tags = tags, objetivos = objetivos, erroOpcoes = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _estado.update { it.copy(erroOpcoes = MSG_OPCOES_INDISPONIVEIS) }
        }
    }

    /** Edita os valores e apaga só os erros dos campos que mudaram. */
    fun alterar(mudar: (HabitoFormValores) -> HabitoFormValores) = _estado.update { e ->
        val antes = e.valores
        var depois = mudar(antes)
        var aviso = e.avisoLembretes
        if (depois.horario.isBlank() && depois.lembretes.isNotEmpty()) {
            // Lembretes só valem com horário (spec): limpar o horário os remove e avisa.
            depois = depois.copy(lembretes = emptySet())
            aviso = true
        } else if (depois.horario.isNotBlank()) {
            aviso = false
        }
        val tipoMudou = depois.tipo != antes.tipo
        val limpos = CampoHabito.entries.filter { c ->
            depois.valorDe(c) != antes.valorDe(c) ||
                (tipoMudou && c in setOf(CampoHabito.UNIDADE, CampoHabito.META, CampoHabito.DURACAO))
        }
        e.copy(valores = depois, erros = e.erros - limpos.toSet(), avisoLembretes = aviso)
    }

    fun definirDias(dias: Set<DiaSemana>) = alterar { it.copy(dias = dias) }

    fun alternarTag(id: String) = alterar { it.copy(tagIds = it.tagIds.alternar(id)) }

    fun alternarObjetivo(id: String) = alterar { it.copy(objetivoIds = it.objetivoIds.alternar(id)) }

    /** Valida; com erro, marca os campos e foca o primeiro. Sem erro, envia uma vez só. */
    suspend fun salvar(): Boolean {
        var iniciou = false
        _estado.update { e ->
            iniciou = false
            if (e.enviando) return@update e
            val erros = ValidacaoHabito.validar(e.valores)
            if (erros.isNotEmpty()) {
                return@update e.copy(
                    erros = erros.associate { it.campo to it.mensagem },
                    erroServidor = null,
                    foco = FocoErro(erros.first().campo, ++seqFoco),
                )
            }
            iniciou = true
            e.copy(enviando = true, erros = emptyMap(), erroServidor = null)
        }
        if (!iniciou) return false
        val e = _estado.value
        return try {
            val salvo = if (e.id == null) api.criarHabito(pedidoCriar(e.valores)) else api.atualizarHabito(e.id, corpoAtualizar(e.valores))
            _estado.update { it.copy(enviando = false, inicial = it.valores) }
            sessaoAtiva.notificarMudanca()
            aoMudar(salvo)
            true
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            _estado.update { it.copy(enviando = false, erroServidor = mensagemDeErro(ex)) }
            false
        }
    }

    suspend fun excluir(): Boolean {
        val id = _estado.value.id ?: return false
        var iniciou = false
        _estado.update { e -> iniciou = !e.enviando; if (e.enviando) e else e.copy(enviando = true, erroServidor = null) }
        if (!iniciou) return false
        return try {
            api.excluirHabito(id)
            _estado.update { it.copy(enviando = false, inicial = it.valores) }
            sessaoAtiva.notificarMudanca()
            aoMudar(null)
            true
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            _estado.update { it.copy(enviando = false, erroServidor = mensagemDeErro(ex)) }
            false
        }
    }

    /** Toque no chip: foca o próximo campo com erro, em ciclo. */
    fun irParaProximoErro() = _estado.update { e ->
        val campos = e.errosOrdenados.map { it.first }
        if (campos.isEmpty()) return@update e
        val i = e.foco?.campo?.let(campos::indexOf) ?: -1
        e.copy(foco = FocoErro(campos[(i + 1) % campos.size], ++seqFoco))
    }

    /** Voltar: `true` se pode sair já; com alterações, abre a confirmação de descarte. */
    fun pedirSaida(): Boolean {
        val e = _estado.value
        if (!e.alterado || e.enviando) return true
        _estado.update { it.copy(confirmandoSaida = true) }
        return false
    }

    fun cancelarSaida() = _estado.update { it.copy(confirmandoSaida = false) }

    private fun Set<String>.alternar(id: String) = if (id in this) this - id else this + id

    private fun pedidoCriar(v: HabitoFormValores): CriarHabitoRequest {
        val metrica = v.tipo == TipoHabito.METRICA
        return CriarHabitoRequest(
            titulo = v.titulo.trim(),
            tipo = v.tipo,
            diasSemana = DiaSemana.entries.filter { it in v.dias },
            lembretesMinutosAntes = lembretesParaEnvio(v),
            tagIds = v.tagIds.toList(),
            objetivoIds = v.objetivoIds.toList(),
            descricao = v.descricao.trim().ifEmpty { null },
            duracaoMinutos = if (metrica) null else v.duracao.trim().toInt(),
            unidade = if (metrica) v.unidade.trim() else null,
            metaDiaria = if (metrica) v.meta.trim().toInt() else null,
            horarioPreferencial = v.horario.ifEmpty { null },
        )
    }

    /** Corpo completo como o web: `descricao` vazia e `horarioPreferencial: null` limpam o campo. */
    private fun corpoAtualizar(v: HabitoFormValores): JsonObject {
        val campos = mutableMapOf<String, JsonElement>(
            "titulo" to JsonPrimitive(v.titulo.trim()),
            "descricao" to JsonPrimitive(v.descricao.trim()),
            "diasSemana" to JsonArray(DiaSemana.entries.filter { it in v.dias }.map { JsonPrimitive(it.name) }),
            "horarioPreferencial" to (v.horario.ifEmpty { null }?.let(::JsonPrimitive) ?: JsonNull),
            "lembretesMinutosAntes" to JsonArray(lembretesParaEnvio(v).map(::JsonPrimitive)),
            "tagIds" to JsonArray(v.tagIds.map(::JsonPrimitive)),
            "objetivoIds" to JsonArray(v.objetivoIds.map(::JsonPrimitive)),
        )
        if (v.tipo == TipoHabito.METRICA) {
            campos["unidade"] = JsonPrimitive(v.unidade.trim())
            campos["metaDiaria"] = JsonPrimitive(v.meta.trim().toInt())
        } else {
            campos["duracaoMinutos"] = JsonPrimitive(v.duracao.trim().toInt())
        }
        return JsonObject(campos)
    }

    private fun lembretesParaEnvio(v: HabitoFormValores) = if (v.horario.isBlank()) emptyList() else v.lembretes.sorted()
}
