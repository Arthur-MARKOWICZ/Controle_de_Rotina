package com.controlerotina.mobile.android

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.controlerotina.mobile.lembrete.AgendadorHabitos
import com.controlerotina.mobile.lembrete.atrasoAte
import com.controlerotina.mobile.lembrete.uriDoAlarmeHabito
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Instant

// Casca Android dos avisos por hábito (change mobile-lembretes-habitos, design H1/H8). A regra fica em `shared`.

private const val EXTRA_CHAVE = "com.controlerotina.mobile.CHAVE_AVISO"
private const val TRABALHO_DIARIO = "lembrete-habitos-diario"
private const val CANAL_EXECUCAO = "avisos_execucao"
private const val ID_EXECUCAO = 3001

/**
 * Um alarme inexato por chave (`setAndAllowWhileIdle`, sem permissão especial) e o trabalho diário
 * do WorkManager. O `data` único do PendingIntent separa os alarmes; `FLAG_UPDATE_CURRENT` substitui.
 */
class AgendadorAlarmeHabitos(contexto: Context, private val clock: Clock = Clock.System) : AgendadorHabitos {
    private val contexto = contexto.applicationContext
    private val alarmManager = this.contexto.getSystemService(AlarmManager::class.java)
    private val workManager = WorkManager.getInstance(this.contexto)

    private fun intencao(chave: String) = PendingIntent.getBroadcast(
        contexto,
        0,
        Intent(contexto, ReceptorAlarmeHabito::class.java)
            .setData(Uri.parse(uriDoAlarmeHabito(chave)))
            .putExtra(EXTRA_CHAVE, chave),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun agendar(chave: String, em: Instant) {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, em.toEpochMilliseconds(), intencao(chave))
    }

    override fun cancelar(chave: String) {
        alarmManager.cancel(intencao(chave))
    }

    override fun agendarDiario(em: Instant) {
        val pedido = OneTimeWorkRequestBuilder<AvisosDiarioWorker>()
            .setInitialDelay(atrasoAte(em, clock.now()).inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(TRABALHO_DIARIO, ExistingWorkPolicy.REPLACE, pedido)
    }

    override fun cancelarDiario() {
        workManager.cancelUniqueWork(TRABALHO_DIARIO)
    }
}

/** O receiver não faz rede (limite do broadcast): só enfileira o trabalho curto que chama o executor. */
class ReceptorAlarmeHabito : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chave = intent.getStringExtra(EXTRA_CHAVE) ?: return
        val pedido = OneTimeWorkRequestBuilder<AvisoHabitoWorker>()
            .setInputData(workDataOf(EXTRA_CHAVE to chave))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork("aviso-habito-$chave", ExistingWorkPolicy.KEEP, pedido)
    }
}

/** Reinício do aparelho: os alarmes somem, então recria os futuros a partir da agenda local (sem rede). */
class ReceptorBoot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendente = goAsync()
        val deps = (context.applicationContext as RotinaApplication).deps
        CoroutineScope(Dispatchers.Default).launch {
            try {
                deps.agendarHabitos.restaurar()
            } finally {
                pendente.finish()
            }
        }
    }
}

/** Dispara um aviso: usa o grafo do processo (mesmo `ApiHttp` e Mutex de refresh, design L2). Sempre `success`. */
class AvisoHabitoWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val chave = inputData.getString(EXTRA_CHAVE) ?: return Result.success()
        (applicationContext as RotinaApplication).deps.executorAvisoHabito.executar(chave)
        return Result.success()
    }

    // Antes do Android 12, trabalho expedido roda como serviço em primeiro plano e exige uma notificação.
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val gerenciador = applicationContext.getSystemService(NotificationManager::class.java)
        gerenciador.createNotificationChannel(
            NotificationChannel(CANAL_EXECUCAO, "Verificação de avisos", NotificationManager.IMPORTANCE_MIN),
        )
        val notificacao = NotificationCompat.Builder(applicationContext, CANAL_EXECUCAO)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Rotina")
            .setContentText("Verificando lembretes")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        return ForegroundInfo(ID_EXECUCAO, notificacao)
    }
}

/** ~00:05: agenda os avisos de hoje e de amanhã sem abrir o app e reencadeia o próximo dia. */
class AvisosDiarioWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        (applicationContext as RotinaApplication).deps.agendarHabitos.executarDiario()
        return Result.success()
    }
}
