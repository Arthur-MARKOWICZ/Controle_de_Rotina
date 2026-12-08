package com.controlerotina.mobile.lembrete

import com.controlerotina.mobile.dominio.DestinoLembrete
import com.controlerotina.mobile.dominio.TipoLembrete
import com.controlerotina.mobile.dominio.formatarHorario
import com.controlerotina.mobile.dominio.lerHorario
import com.controlerotina.mobile.estado.Aba
import kotlinx.datetime.LocalTime
import kotlin.time.Duration
import kotlin.time.Instant

// Decisões da casca Android dos lembretes, puras para testar na JVM (design L5, L6).
// O androidApp só lê o estado do sistema e chama estas funções.

/** Android 13 (TIRAMISU): a partir daqui notificação exige permissão em tempo de execução. */
const val API_PERMISSAO_NOTIFICACAO = 33

/** Pode mostrar notificação: o usuário não bloqueou o app e, no 13+, concedeu a permissão. */
fun notificacaoPermitida(sdk: Int, permissaoConcedida: Boolean, notificacoesAtivas: Boolean): Boolean =
    notificacoesAtivas && (sdk < API_PERMISSAO_NOTIFICACAO || permissaoConcedida)

/** Ligar um lembrete abre o diálogo do sistema? Só no 13+ e só se a permissão ainda não existe. */
fun precisaDialogoDePermissao(sdk: Int, permissaoConcedida: Boolean): Boolean =
    sdk >= API_PERMISSAO_NOTIFICACAO && !permissaoConcedida

/** Atraso até [em] para o agendador; nunca negativo (horário já passou = executa já). */
fun atrasoAte(em: Instant, agora: Instant): Duration =
    (em - agora).coerceAtLeast(Duration.ZERO)

/** Extra da notificação → destino; `null` se ausente ou desconhecido (intent de outra versão). */
fun destinoDoExtra(extra: String?): DestinoLembrete? =
    DestinoLembrete.entries.firstOrNull { it.name == extra }

/** Aba aberta pelo toque na notificação (spec "Abrir o app pela notificação"). */
fun abaDoDestino(destino: DestinoLembrete): Aba = when (destino) {
    DestinoLembrete.PLANO -> Aba.PLANO
    DestinoLembrete.TAREFAS -> Aba.TAREFAS
    DestinoLembrete.HABITOS -> Aba.HABITOS
}

/** Nome do trabalho único de um horário de hábitos pendentes: `lembrete-habitos-HHmm`. */
fun nomeTrabalhoHabitos(hora: LocalTime): String = "lembrete-habitos-${formatarHorario(hora).replace(":", "")}"

/** Entrada do worker (`HHmm`) → horário; `null` se ausente ou inválida. */
fun horaDoTrabalho(texto: String?): LocalTime? =
    texto?.takeIf { it.length == 4 }?.let { lerHorario("${it.substring(0, 2)}:${it.substring(2)}") }

/** Valor do `inputData` para [hora]. */
fun entradaTrabalhoHabitos(hora: LocalTime): String = formatarHorario(hora).replace(":", "")

/** Para onde o worker manda a execução, conforme os extras do `inputData`. */
sealed interface RotaTrabalho {
    data class Habitos(val hora: LocalTime) : RotaTrabalho
    data class Lembrete(val tipo: TipoLembrete) : RotaTrabalho
    data object Ignorar : RotaTrabalho
}

/** Hora válida → hábitos; senão tipo conhecido → lembrete; senão ignora (extra de outra versão). */
fun rotaDoTrabalho(horaHabitos: String?, tipo: String?): RotaTrabalho =
    horaDoTrabalho(horaHabitos)?.let { RotaTrabalho.Habitos(it) }
        ?: TipoLembrete.entries.firstOrNull { it.name == tipo }?.let { RotaTrabalho.Lembrete(it) }
        ?: RotaTrabalho.Ignorar

/** `data` do PendingIntent do alarme: única e estável por chave (`id|dia|min` → `rotina://habito/id/dia/min`). */
fun uriDoAlarmeHabito(chave: String): String = "rotina://habito/" + chave.replace('|', '/')
