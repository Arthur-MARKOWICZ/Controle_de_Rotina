package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.HorarioHabitos
import com.controlerotina.mobile.dominio.MAX_HORARIOS_HABITOS
import com.controlerotina.mobile.dominio.Notificacao
import com.controlerotina.mobile.dominio.TipoLembrete
import com.controlerotina.mobile.dominio.lerHorario
import com.controlerotina.mobile.dominio.formatarHorario
import com.controlerotina.mobile.sessao.PreferenciasLocais
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.time.Instant

// Fronteira com a plataforma (design L4). O Android implementa; os testes usam fakes.

/** Exibe e remove notificações de lembrete. */
interface Notificador {
    /** `false` se o usuário bloqueou as notificações do app (ou não concedeu no Android 13+). */
    fun permitido(): Boolean
    fun exibir(notificacao: Notificacao)
    fun limparTodas()
}

/** Agenda a próxima execução de cada tipo. Agendar de novo substitui a anterior. */
interface AgendadorLembretes {
    fun agendar(tipo: TipoLembrete, em: Instant)
    fun cancelar(tipo: TipoLembrete)
    fun cancelarTodos()
}

/** Um agendamento por horário do lembrete de hábitos pendentes. Agendar de novo o mesmo horário substitui. */
interface AgendadorHabitosFaltam {
    fun agendar(hora: LocalTime, em: Instant)
    fun cancelar(hora: LocalTime)
    fun cancelarTodos()
}

/** Alarmes dos avisos por hábito (design H8) e o agendamento diário. Agendar a mesma chave substitui. */
interface AgendadorHabitos {
    fun agendar(chave: String, em: Instant)
    fun cancelar(chave: String)
    fun agendarDiario(em: Instant)
    fun cancelarDiario()
}

/** Pedido de permissão de notificação, com o diálogo do sistema quando ele existe. */
interface PermissaoNotificacao {
    fun concedida(): Boolean

    /** Pede ao usuário (Android 13+); devolve se ficou concedida. */
    suspend fun solicitar(): Boolean

    /** Abre as configurações de notificação do app no sistema (quando o usuário bloqueou). */
    fun abrirConfiguracoes()
}

/** Implementações vazias: plataformas sem lembrete (iOS, testes que não ligam para isso). */
object SemNotificacao : Notificador, AgendadorLembretes, AgendadorHabitosFaltam, AgendadorHabitos, PermissaoNotificacao {
    override fun permitido() = false
    override fun exibir(notificacao: Notificacao) = Unit
    override fun limparTodas() = Unit
    override fun agendar(tipo: TipoLembrete, em: Instant) = Unit
    override fun cancelar(tipo: TipoLembrete) = Unit
    override fun cancelarTodos() = Unit
    override fun agendar(hora: LocalTime, em: Instant) = Unit
    override fun cancelar(hora: LocalTime) = Unit
    override fun agendar(chave: String, em: Instant) = Unit
    override fun cancelar(chave: String) = Unit
    override fun agendarDiario(em: Instant) = Unit
    override fun cancelarDiario() = Unit
    override fun concedida() = false
    override suspend fun solicitar() = false
    override fun abrirConfiguracoes() = Unit
}

/** Preferências de lembrete no aparelho: `lembrete.<tipo>.ligado|horario|ultimoDia`. */
class PreferenciasLembretes(private val preferencias: PreferenciasLocais) {
    private fun chave(tipo: TipoLembrete, campo: String) = "lembrete.${tipo.chave}.$campo"

    suspend fun ligado(tipo: TipoLembrete): Boolean = preferencias.ler(chave(tipo, "ligado")) == "true"

    suspend fun salvarLigado(tipo: TipoLembrete, ligado: Boolean) =
        preferencias.salvar(chave(tipo, "ligado"), ligado.toString())

    /** Horário salvo; inválido ou ausente cai no padrão do tipo. */
    suspend fun horario(tipo: TipoLembrete): LocalTime =
        lerHorario(preferencias.ler(chave(tipo, "horario"))) ?: tipo.horarioPadrao

    suspend fun salvarHorario(tipo: TipoLembrete, horario: LocalTime) =
        preferencias.salvar(chave(tipo, "horario"), formatarHorario(horario))

    suspend fun ultimoDia(tipo: TipoLembrete): String? = preferencias.ler(chave(tipo, "ultimoDia"))

    suspend fun marcarDisparo(tipo: TipoLembrete, dia: LocalDate) =
        preferencias.salvar(chave(tipo, "ultimoDia"), dia.toString())
}

/**
 * Preferências do lembrete de hábitos pendentes: `lembrete.habitos.ligado`,
 * `lembrete.habitos.horarios` (`HH:mm|1` ou `HH:mm|0`, separados por vírgula) e
 * `lembrete.habitos.ultimoDia.<HHmm>` (um por horário).
 */
class PreferenciasHabitosFaltam(private val preferencias: PreferenciasLocais) {
    suspend fun ligado(): Boolean = preferencias.ler(CHAVE_LIGADO) == "true"

    suspend fun salvarLigado(ligado: Boolean) = preferencias.salvar(CHAVE_LIGADO, ligado.toString())

    /** Lê validando cada item: inválidos e duplicados caem, ordena e corta em [MAX_HORARIOS_HABITOS]. */
    suspend fun horarios(): List<HorarioHabitos> =
        (preferencias.ler(CHAVE_HORARIOS) ?: "").split(",").mapNotNull { item ->
            val (texto, flag) = item.split("|").let { it.getOrNull(0) to it.getOrNull(1) }
            val hora = lerHorario(texto) ?: return@mapNotNull null
            if (flag != "1" && flag != "0") return@mapNotNull null
            HorarioHabitos(hora, flag == "1")
        }.distinctBy { it.hora }.sortedBy { it.hora }.take(MAX_HORARIOS_HABITOS)

    suspend fun salvarHorarios(lista: List<HorarioHabitos>) =
        preferencias.salvar(CHAVE_HORARIOS, lista.joinToString(",") { "${formatarHorario(it.hora)}|${if (it.ligado) 1 else 0}" })

    suspend fun ultimoDia(hora: LocalTime): String? = preferencias.ler(chaveDia(hora))

    suspend fun marcarDisparo(hora: LocalTime, dia: LocalDate) = preferencias.salvar(chaveDia(hora), dia.toString())

    suspend fun esquecerDisparo(hora: LocalTime) = preferencias.salvar(chaveDia(hora), null)

    private fun chaveDia(hora: LocalTime) = "lembrete.habitos.ultimoDia.${formatarHorario(hora).replace(":", "")}"

    private companion object {
        const val CHAVE_LIGADO = "lembrete.habitos.ligado"
        const val CHAVE_HORARIOS = "lembrete.habitos.horarios"
    }
}
