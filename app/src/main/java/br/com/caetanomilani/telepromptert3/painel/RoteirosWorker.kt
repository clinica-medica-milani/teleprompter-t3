package br.com.caetanomilani.telepromptert3.painel

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import br.com.caetanomilani.telepromptert3.MainActivity
import br.com.caetanomilani.telepromptert3.PainelActivity
import br.com.caetanomilani.telepromptert3.R
import java.util.concurrent.TimeUnit

/**
 * Consulta automática em segundo plano (WorkManager, a cada 15 min — o mínimo que o Android permite — e só com
 * internet) da lista de roteiros do Painel, mesmo com o app fechado. Só GET. Sem chave: não faz nada.
 * É também a garantia do aviso imediato (push): se o push não chegar, esta consulta pega a novidade.
 */
class RoteirosWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        if (!KeyVault(applicationContext).hasKey()) return Result.success()
        val r = Painel.consultarENotificar(applicationContext)
        val e = r.erro
        // Sem internet / painel fora: tenta de novo mais tarde. Chave inválida (401/403): não insiste.
        return if (e != null && (e.offline || e.code == 0 || e.code >= 500 || e.code == 429)) Result.retry() else Result.success()
    }

    companion object {
        const val NOME = "t3_roteiros_painel"
        const val NOME_AGORA = "t3_roteiros_agora"

        private fun comInternet() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Agenda (sem duplicar) quando há chave salva. UPDATE troca o agendamento antigo de 1 h pelo de 15 min. */
        fun agendar(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<RoteirosWorker>(Sincronia.WORKER_MINUTOS, TimeUnit.MINUTES)
                .setConstraints(comInternet())
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        /** Uma consulta assim que houver internet (push que chegou sem conexão para consultar na hora). */
        fun agora(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<RoteirosWorker>().setConstraints(comInternet()).build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(NOME_AGORA, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancelar(ctx: Context) {
            val wm = WorkManager.getInstance(ctx.applicationContext)
            wm.cancelUniqueWork(NOME); wm.cancelUniqueWork(NOME_AGORA)
        }
    }
}

/** Notificações "Roteiro atualizado: <título> · <equipe>" e "Roteiro novo: …". */
object RoteiroNotifier {
    const val CANAL = "roteiros_painel"

    fun podeNotificar(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun criarCanal(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CANAL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Roteiros do Painel", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisa quando um roteiro baixado foi atualizado no Painel ou quando chega um roteiro novo."
            }
        )
    }

    fun show(ctx: Context, a: BibliotecaLogic.Aviso) {
        if (!podeNotificar(ctx)) return
        criarCanal(ctx)
        val inicio = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // Roteiro novo: abre direto a tela do Painel (por cima da tela inicial), onde ele está para baixar.
        val open = if (a.tipo == BibliotecaLogic.Tipo.NOVO)
            PendingIntent.getActivities(ctx, 1, arrayOf(inicio, Intent(ctx, PainelActivity::class.java)), flags)
        else PendingIntent.getActivity(ctx, 0, inicio, flags)
        val corpo = if (a.tipo == BibliotecaLogic.Tipo.ATUALIZADO) "A cópia do celular está velha. Abra o app e baixe a nova versão."
        else "Toque aqui (ou na nuvem ☁ piscando na tela inicial) para baixar."
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_stat_roteiro)
            .setContentTitle(a.texto)
            .setContentText(corpo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(corpo))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(CANAL + ":" + a.id, 1, n)
        } catch (_: SecurityException) { /* permissão revogada no meio do caminho */ }
    }

    /** Tira a notificação de um roteiro (baixado ou que saiu do Painel). */
    fun cancelar(ctx: Context, id: String) { NotificationManagerCompat.from(ctx).cancel(CANAL + ":" + id, 1) }
}
