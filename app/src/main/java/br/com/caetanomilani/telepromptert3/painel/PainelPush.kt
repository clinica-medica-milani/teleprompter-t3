package br.com.caetanomilani.telepromptert3.painel

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.concurrent.TimeUnit

/**
 * v0.4.3 — Aviso imediato (push) do Painel, lado Android. A configuração chega pela lista do Painel ([PushConfig]);
 * enquanto o Painel não a mandar, nada aqui roda (nem o Firebase é iniciado) e vale só a consulta automática.
 * O celular só ENTRA em tópicos no Google; não envia nada ao Painel (o app continua somente GET no Painel).
 */
object PainelPush {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("t3_push", Context.MODE_PRIVATE)
    private const val ESPERA_S = 30L

    private fun guardada(ctx: Context): PushConfig? = try {
        sp(ctx).getString("config", null)?.let { PushConfig.fromMap(MiniJson.asObject(MiniJson.parse(it))) }
    } catch (_: Exception) { null }

    /** Aviso imediato ligado neste celular (já entrou nos tópicos do Painel)? */
    fun ligado(ctx: Context): Boolean = !sp(ctx).getStringSet("inscritos", null).isNullOrEmpty()

    /** Ao iniciar o app (Application): prepara o Firebase com a configuração guardada, para o push chegar com o app fechado. */
    fun iniciar(ctx: Context) {
        val cfg = guardada(ctx) ?: return
        try { firebase(ctx, cfg) } catch (_: Exception) { }
    }

    private fun firebase(ctx: Context, cfg: PushConfig) {
        FirebaseApp.getApps(ctx).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }?.let { atual ->
            if (atual.options.applicationId == cfg.appId) return
            atual.delete() // o Painel trocou de configuração
        }
        FirebaseApp.initializeApp(ctx, FirebaseOptions.Builder()
            .setApplicationId(cfg.appId).setApiKey(cfg.apiKey).setProjectId(cfg.projectId).setGcmSenderId(cfg.senderId).build())
    }

    /**
     * Depois de cada consulta COM SUCESSO (fora da thread principal): entra nos tópicos novos e sai dos que não valem
     * mais. [cfg] null = o Painel não manda push (ainda não publicado): sai de tudo o que houver.
     * Falha (sem Google Play, sem internet) não atrapalha nada: tenta de novo na próxima consulta.
     */
    fun aplicar(ctx: Context, cfg: PushConfig?) {
        val s = sp(ctx)
        val inscritos = s.getStringSet("inscritos", null)?.toSet() ?: emptySet()
        if (cfg == null && inscritos.isEmpty()) return
        val agora = System.currentTimeMillis()
        val plano = PushLogic.plano(inscritos, cfg?.topicos?.toSet() ?: emptySet(), s.getLong("ultima", 0L), agora)
        if (plano.vazio) return
        try {
            val usar = cfg ?: guardada(ctx)
            if (usar != null) {
                firebase(ctx, usar)
                val fm = FirebaseMessaging.getInstance()
                if (cfg != null) fm.isAutoInitEnabled = true
                plano.cancelar.forEach { Tasks.await(fm.unsubscribeFromTopic(it), ESPERA_S, TimeUnit.SECONDS) }
                plano.assinar.forEach { Tasks.await(fm.subscribeToTopic(it), ESPERA_S, TimeUnit.SECONDS) }
                if (cfg == null) { fm.isAutoInitEnabled = false; Tasks.await(fm.deleteToken(), ESPERA_S, TimeUnit.SECONDS) }
            }
            val e = s.edit()
            if (cfg == null) e.clear()
            else e.putString("config", MiniJson.stringify(cfg.toMap())).putStringSet("inscritos", cfg.topicos.toSet())
                .putLong("ultima", if (plano.assinar.size == cfg.topicos.size) agora else s.getLong("ultima", agora))
            e.commit()
        } catch (_: Exception) { /* segue só com a consulta automática; tenta de novo na próxima */ }
    }

    /** Chave apagada: sai de todos os tópicos (em segundo plano). */
    fun desligar(ctx: Context) {
        val app = ctx.applicationContext
        if (!ligado(app)) return
        Thread { aplicar(app, null) }.start()
    }

    /** O Google trocou o token deste celular: refaz as inscrições na próxima consulta. */
    fun tokenNovo(ctx: Context) { sp(ctx).edit().putLong("ultima", 0L).apply() }
}

/** Recebe o push do Painel ("tem roteiro novo/mudado/que saiu") e consulta a lista na hora. */
class T3PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["tipo"] != "teleprompter") return
        val r = try { Painel.consultarSeFaz(applicationContext, minimo = 5_000L) } catch (_: Exception) { null }
        // Sem internet agora (ou consulta acabou de acontecer): garante uma consulta assim que der.
        if (r == null || r.erro?.offline == true) RoteirosWorker.agora(applicationContext)
    }

    override fun onNewToken(token: String) { PainelPush.tokenNovo(applicationContext) }
}
