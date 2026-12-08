package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.api.ApiErro
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.dominio.HORARIO_PADRAO_HABITOS
import com.controlerotina.mobile.dominio.HorarioHabitos
import com.controlerotina.mobile.dominio.PaginaFaltantes
import com.controlerotina.mobile.dominio.ResultadoAdicao
import com.controlerotina.mobile.dominio.TipoLembrete
import com.controlerotina.mobile.dominio.adicionarHorario
import com.controlerotina.mobile.dominio.alternarHorario
import com.controlerotina.mobile.dominio.hojeIso
import com.controlerotina.mobile.dominio.paginarFaltantes
import com.controlerotina.mobile.dominio.pendentesDoDia
import com.controlerotina.mobile.dominio.removerHorario
import com.controlerotina.mobile.dominio.proximoDisparo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

data class EstadoLembrete(val ligado: Boolean, val horario: LocalTime)

data class EstadoHabitosFaltam(val ligado: Boolean = false, val horarios: List<HorarioHabitos> = emptyList())

/** Cartão "Faltam hoje": a lista vem de `/habitos/do-dia`. */
sealed interface FaltantesHoje {
    data object Carregando : FaltantesHoje
    data class Pronto(val pendentes: List<HabitoDoDia>) : FaltantesHoje
    data object Erro : FaltantesHoje
}

/** Linha "avisos de cada hábito" da tela (design H7), derivada da agenda local e da permissão. */
data class StatusHabitos(
    val agendadosHoje: Int = 0,
    val bloqueado: Boolean = false,
    /** Nenhum aviso de hábito previsto para hoje (nada com lembrete configurado). */
    val semHabitos: Boolean = true,
)

data class EstadoLembretes(
    val tipos: Map<TipoLembrete, EstadoLembrete> = TipoLembrete.entries.associateWith { EstadoLembrete(false, it.horarioPadrao) },
    /** Notificações bloqueadas pelo usuário: a tela mostra o atalho para as configurações. */
    val bloqueado: Boolean = false,
    val carregado: Boolean = false,
    val habitos: EstadoHabitosFaltam = EstadoHabitosFaltam(),
    val faltantes: FaltantesHoje = FaltantesHoje.Carregando,
    val expandido: Boolean = false,
    val pagina: Int = 0,
    val statusHabitos: StatusHabitos = StatusHabitos(),
) {
    operator fun get(tipo: TipoLembrete): EstadoLembrete = tipos.getValue(tipo)

    /** Itens e rodapé do cartão "Faltam hoje"; `null` enquanto carrega ou em erro. */
    val paginaFaltantes: PaginaFaltantes?
        get() = (faltantes as? FaltantesHoje.Pronto)?.let { paginarFaltantes(it.pendentes, expandido, pagina) }
}

/** Perfil > Lembretes (design L5): liga/desliga e horário por tipo, sempre reagendando. */
class LembretesViewModel(
    private val preferencias: PreferenciasLembretes,
    private val agendador: AgendadorLembretes,
    private val permissao: PermissaoNotificacao,
    private val api: RotinaApi,
    private val habitosPrefs: PreferenciasHabitosFaltam,
    private val agendadorHabitos: AgendadorHabitosFaltam,
    private val clock: Clock = Clock.System,
    private val fuso: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val agendaAvisos: AgendaHabitos? = null,
) {
    private val _estado = MutableStateFlow(EstadoLembretes())
    val estado: StateFlow<EstadoLembretes> = _estado.asStateFlow()

    /**
     * O usuário recusou a permissão nesta sessão. Sobrevive ao [carregar] que o `onResume` faz
     * quando o diálogo do sistema fecha; sem isso o aviso de bloqueio sumiria logo após a recusa.
     */
    private var recusada = false

    /** Lê as preferências e o estado da permissão (que pode ter mudado nas configurações). */
    suspend fun carregar() {
        val tipos = TipoLembrete.entries.associateWith {
            EstadoLembrete(preferencias.ligado(it), preferencias.horario(it))
        }
        val habitos = EstadoHabitosFaltam(habitosPrefs.ligado(), habitosPrefs.horarios())
        val algumLigado = tipos.values.any { it.ligado } || habitos.ligado
        val bloqueado = (algumLigado || recusada) && !permissao.concedida()
        _estado.update { it.copy(tipos = tipos, habitos = habitos, bloqueado = bloqueado, carregado = true) }
        carregarStatusHabitos()
        carregarFaltantes()
    }

    /** Só lê a agenda e a permissão: nunca pede permissão nem agenda nada. */
    private suspend fun carregarStatusHabitos() {
        val agora = clock.now()
        val hoje = hojeIso(clock, fuso())
        val deHoje = agendaAvisos?.listar().orEmpty().filter { it.dia == hoje }
        val status = StatusHabitos(
            agendadosHoje = deHoje.count { it.pendenteEm(agora) },
            bloqueado = deHoje.isNotEmpty() && !permissao.concedida(),
            semHabitos = deHoje.isEmpty(),
        )
        _estado.update { it.copy(statusHabitos = status) }
    }

    /** Busca os pendentes de hoje; falha vira [FaltantesHoje.Erro] sem mexer nos horários. */
    private suspend fun carregarFaltantes() {
        val lista = try {
            pendentesDoDia(api.habitosDoDia(hojeIso(clock, fuso())))
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiErro.SessaoExpirada) {
            return // o fluxo global de sessão cuida; não é erro do cartão
        } catch (_: Exception) {
            _estado.update { it.copy(faltantes = FaltantesHoje.Erro) }
            return
        }
        _estado.update { it.copy(faltantes = FaltantesHoje.Pronto(lista), pagina = paginarFaltantes(lista, it.expandido, it.pagina).pagina) }
    }

    fun expandir() = _estado.update { it.copy(expandido = true, pagina = 0) }

    fun recolher() = _estado.update { it.copy(expandido = false, pagina = 0) }

    fun proxima() = _estado.update { e -> e.paginaFaltantes?.takeIf { it.temProxima }?.let { e.copy(pagina = it.pagina + 1) } ?: e }

    fun anterior() = _estado.update { e -> e.paginaFaltantes?.takeIf { it.temAnterior }?.let { e.copy(pagina = it.pagina - 1) } ?: e }

    // ---- Hábitos pendentes ----

    /** Liga o geral pedindo a permissão; sem horários salvos entra o padrão 18:00. */
    suspend fun ligarHabitos() {
        if (!permissao.concedida() && !permissao.solicitar()) {
            recusada = true
            _estado.update { it.copy(bloqueado = true) }
            return
        }
        recusada = false
        val lista = habitosPrefs.horarios().ifEmpty { listOf(HorarioHabitos(HORARIO_PADRAO_HABITOS)) }
        habitosPrefs.salvarHorarios(lista)
        habitosPrefs.salvarLigado(true)
        lista.filter { it.ligado }.forEach { agendarHabitos(it.hora) }
        _estado.update { it.copy(habitos = EstadoHabitosFaltam(true, lista), bloqueado = false) }
    }

    /** Desliga o geral e cancela todos os agendamentos, preservando a lista e os estados. */
    suspend fun desligarHabitos() {
        habitosPrefs.salvarLigado(false)
        _estado.value.habitos.horarios.forEach { agendadorHabitos.cancelar(it.hora) }
        _estado.update { it.copy(habitos = it.habitos.copy(ligado = false)) }
    }

    suspend fun adicionarHorarioHabitos(hora: LocalTime): ResultadoAdicao {
        val atual = _estado.value.habitos
        val r = adicionarHorario(atual.horarios, hora)
        if (r is ResultadoAdicao.Adicionado) {
            habitosPrefs.salvarHorarios(r.lista)
            if (atual.ligado) agendarHabitos(hora)
            _estado.update { it.copy(habitos = atual.copy(horarios = r.lista)) }
        }
        return r
    }

    suspend fun removerHorarioHabitos(hora: LocalTime) {
        val atual = _estado.value.habitos
        val lista = removerHorario(atual.horarios, hora)
        if (lista == atual.horarios) return
        habitosPrefs.salvarHorarios(lista)
        habitosPrefs.esquecerDisparo(hora)
        agendadorHabitos.cancelar(hora)
        _estado.update { it.copy(habitos = atual.copy(horarios = lista)) }
    }

    suspend fun alternarHorarioHabitos(hora: LocalTime, ligado: Boolean) {
        val atual = _estado.value.habitos
        if (atual.horarios.none { it.hora == hora }) return
        val lista = alternarHorario(atual.horarios, hora, ligado)
        habitosPrefs.salvarHorarios(lista)
        if (ligado && atual.ligado) agendarHabitos(hora) else agendadorHabitos.cancelar(hora)
        _estado.update { it.copy(habitos = atual.copy(horarios = lista)) }
    }

    private fun agendarHabitos(hora: LocalTime) = agendadorHabitos.agendar(hora, proximoDisparo(clock.now(), hora, fuso()))

    /** `true` se ligar ainda vai abrir o diálogo do sistema: a tela explica o motivo antes. */
    fun precisaPedirPermissao(): Boolean = !permissao.concedida()

    fun abrirConfiguracoes() = permissao.abrirConfiguracoes()

    /** Liga pedindo a permissão antes; recusada, fica desligado e [EstadoLembretes.bloqueado]. */
    suspend fun ligar(tipo: TipoLembrete) {
        if (!permissao.concedida() && !permissao.solicitar()) {
            recusada = true
            _estado.update { it.copy(bloqueado = true) }
            return
        }
        recusada = false
        preferencias.salvarLigado(tipo, true)
        agendar(tipo, preferencias.horario(tipo))
        atualizar(tipo) { it.copy(ligado = true) }
        _estado.update { it.copy(bloqueado = false) }
    }

    suspend fun desligar(tipo: TipoLembrete) {
        preferencias.salvarLigado(tipo, false)
        agendador.cancelar(tipo)
        atualizar(tipo) { it.copy(ligado = false) }
    }

    suspend fun mudarHorario(tipo: TipoLembrete, horario: LocalTime) {
        preferencias.salvarHorario(tipo, horario)
        if (preferencias.ligado(tipo)) agendar(tipo, horario)
        atualizar(tipo) { it.copy(horario = horario) }
    }

    /** Depois do login/restauração: volta a agendar só os tipos ligados. */
    suspend fun reagendarLigados() {
        TipoLembrete.entries.forEach { tipo ->
            if (preferencias.ligado(tipo)) agendar(tipo, preferencias.horario(tipo))
        }
        if (habitosPrefs.ligado()) habitosPrefs.horarios().filter { it.ligado }.forEach { agendarHabitos(it.hora) }
    }

    private fun agendar(tipo: TipoLembrete, horario: LocalTime) =
        agendador.agendar(tipo, proximoDisparo(clock.now(), horario, fuso()))

    private fun atualizar(tipo: TipoLembrete, mudar: (EstadoLembrete) -> EstadoLembrete) =
        _estado.update { it.copy(tipos = it.tipos + (tipo to mudar(it[tipo]))) }
}

fun textoStatusHabitos(status: StatusHabitos): String = when {
    status.bloqueado -> "Bloqueados: o Android está bloqueando as notificações do Rotina. Libere nas configurações."
    status.semHabitos -> "Nenhum hábito pede aviso hoje. Configure os lembretes na versão web."
    status.agendadosHoje == 0 -> "Nenhum aviso de hábito restante hoje."
    status.agendadosHoje == 1 -> "1 aviso de hábito agendado hoje."
    else -> "${status.agendadosHoje} avisos de hábito agendados hoje."
}
