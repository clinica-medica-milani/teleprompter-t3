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
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import br.com.caetanomilani.telepromptert3.MainActivity
import br.com.caetanomilani.telepromptert3.R
import java.util.concurrent.TimeUnit

/**
 * Consulta periódica (WorkManager, a cada 1 h — o mínimo permitido é 15 min — e só com internet) da lista de
 * roteiros do Painel. Só GET. Sem Firebase. Sem chave: não faz nada.
 */
class RoteirosWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        if (Painel.client(applicationContext) == null) return Result.success()
        val r = Painel.consultarENotificar(applicationContext)
        val e = r.erro
        // Sem internet / painel fora: tenta de novo mais tarde. Chave inválida (401/403): não insiste.
        return if (e != null && (e.offline || e.code == 0 || e.code >= 500 || e.code == 429)) Result.retry() else Result.success()
    }

    companion object {
        const val NOME = "t3_roteiros_painel"
        const val HORAS = 1L

        /** Agenda (sem duplicar) quando há chave salva. */
        fun agendar(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<RoteirosWorker>(HORAS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancelar(ctx: Context) { WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(NOME) }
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
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val corpo = if (a.tipo == BibliotecaLogic.Tipo.ATUALIZADO) "A cópia do celular está velha. Abra o app e baixe a nova versão."
        else "Disponível para baixar em \"Roteiros do Painel\"."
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
}
