package br.com.caetanomilani.telepromptert3.painel

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import br.com.caetanomilani.telepromptert3.data.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

/** Transporte real: HttpsURLConnection, só GET, só a base do painel, sem seguir redirecionamentos. */
class UrlTransport : HttpTransport {
    override fun execute(method: String, url: String, headers: Map<String, String>): HttpResponse {
        if (method != "GET") throw PainelException("O app só lê do painel (somente GET).")
        if (!url.startsWith(PainelContract.BASE)) throw PainelException("Endereço fora do painel.")
        val c = try {
            URL(url).openConnection() as? HttpsURLConnection ?: throw PainelException("Conexão sem HTTPS recusada.")
        } catch (e: IOException) {
            throw PainelException("Sem internet ou o painel não respondeu.", offline = true)
        }
        try {
            c.requestMethod = "GET"
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = PainelContract.CONNECT_TIMEOUT_MS
            c.readTimeout = PainelContract.READ_TIMEOUT_MS
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            val stream = if (code >= 400) c.errorStream else c.inputStream
            val body = stream?.use { it.readBytes() } ?: ByteArray(0)
            val h = HashMap<String, String>()
            c.headerFields.forEach { (k, v) -> if (k != null && v != null) h[k] = v.joinToString(",") }
            return HttpResponse(code, h, body)
        } catch (e: IOException) {
            throw PainelException("Sem internet ou o painel não respondeu. Confira a conexão e tente de novo (os roteiros já baixados continuam no celular).", offline = true)
        } finally {
            c.disconnect()
        }
    }
}

/**
 * Chave do painel guardada CIFRADA: AES-256-GCM com chave gerada dentro do Android Keystore (não exportável).
 * Em SharedPreferences privadas ficam só IV + cifrado (Base64). A chave nunca é logada.
 */
class KeyVault(context: Context) {
    private val sp = context.getSharedPreferences("t3_painel_secure", Context.MODE_PRIVATE)

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KS).apply { load(null) }

    private fun secretKey(): SecretKey {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KS)
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return g.generateKey()
    }

    fun hasKey(): Boolean = sp.contains("ct") && sp.contains("iv")

    fun save(apiKey: String) {
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.ENCRYPT_MODE, secretKey())
        val ct = c.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        val b64 = Base64.getEncoder()
        sp.edit().putString("iv", b64.encodeToString(c.iv)).putString("ct", b64.encodeToString(ct)).commit()
    }

    fun load(): String? = try {
        val iv = Base64.getDecoder().decode(sp.getString("iv", null) ?: return null)
        val ct = Base64.getDecoder().decode(sp.getString("ct", null) ?: return null)
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(c.doFinal(ct), Charsets.UTF_8)
    } catch (_: Exception) { null }

    fun clear() {
        sp.edit().clear().commit()
        try { keyStore().deleteEntry(ALIAS) } catch (_: Exception) {}
    }

    companion object {
        private const val ANDROID_KS = "AndroidKeyStore"
        private const val ALIAS = "t3_painel_api_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * Preferências do painel (v0.4.0). Não há mais espaços/apelidos: o nome da equipe vem da própria lista do Painel.
 * Limpa as chaves antigas da v0.3.x (spaces, agentName, nick_*, name_*) na primeira vez.
 */
class PainelPrefs(context: Context) {
    private val sp = context.getSharedPreferences("t3_painel", Context.MODE_PRIVATE)

    init {
        if (sp.getInt("schema", 0) < 2) {
            val e = sp.edit()
            sp.all.keys.filter { it == "spaces" || it == "agentName" || it.startsWith("nick_") || it.startsWith("name_") }.forEach { e.remove(it) }
            e.putInt("schema", 2).apply()
        }
    }

    /** Já explicamos e pedimos a permissão de notificações (Android 13+)? Não insiste a cada abertura. */
    fun notifAsked(): Boolean = sp.getBoolean("notifAsked", false)
    fun setNotifAsked() { sp.edit().putBoolean("notifAsked", true).apply() }

    /** Hora da última consulta automática ao abrir o app (evita consultar a cada volta para a tela inicial). */
    fun lastCheck(): Long = sp.getLong("lastCheck", 0L)
    fun setLastCheck(t: Long) { sp.edit().putLong("lastCheck", t).apply() }

    fun clearAll() { sp.edit().clear().putInt("schema", 2).apply() }
}

object Painel {
    fun cacheStore(ctx: Context) = PainelCacheStore(File(ctx.filesDir, "painel"))
    fun client(ctx: Context): PainelClient? = KeyVault(ctx).load()?.let { PainelClient(it, UrlTransport()) }

    /** Muda a cada consulta/baixa (automática, pelo push ou à mão): as telas abertas recarregam sozinhas. */
    val mudou = MutableStateFlow(0L)
    /** Uma consulta/baixa por vez (tela, worker de 15 min e push podem chegar juntos). */
    private val trava = Any()

    /**
     * Consulta a lista do Painel (rede: chamar FORA da thread principal), atualiza as cópias, apaga as que saíram do
     * Painel (com a configuração e a marca de Gravado delas), mostra as notificações de roteiro atualizado / novo e
     * liga/ajusta o aviso imediato (push). Usado pelo worker, pelo push e pelas telas.
     */
    fun consultarENotificar(ctx: Context): PainelSync.Consulta = synchronized(trava) {
        val app = ctx.applicationContext
        PainelPrefs(app).setLastCheck(System.currentTimeMillis())
        val r = PainelSync(client(app), cacheStore(app)).consultar()
        if (r.removidos.isNotEmpty()) esquecerRemovidos(app, r.removidos)
        r.avisos.forEach { RoteiroNotifier.show(app, it) }
        if (r.remotos != null) PainelPush.aplicar(app, r.push)
        mudou.update { it + 1 }
        r
    }

    /** Consulta automática: só com chave e se a última foi há mais de [minimo] ms. null = não consultou agora. */
    fun consultarSeFaz(ctx: Context, minimo: Long = Sincronia.MINIMO_MS): PainelSync.Consulta? {
        val app = ctx.applicationContext
        if (!KeyVault(app).hasKey()) return null
        if (!Sincronia.deveConsultar(System.currentTimeMillis(), PainelPrefs(app).lastCheck(), minimo)) return null
        return consultarENotificar(app)
    }

    /** Baixa (ou baixa de novo) um roteiro; some a notificação de "roteiro novo/atualizado" dele. */
    fun baixar(ctx: Context, id: String, resumo: RoteiroResumo?): CachedScript = synchronized(trava) {
        val app = ctx.applicationContext
        val c = PainelSync(client(app), cacheStore(app)).download(id, resumo)
        RoteiroNotifier.cancelar(app, id)
        mudou.update { it + 1 }
        c
    }

    /** Roteiro que saiu do Painel: além da cópia (já apagada), esquece a configuração própria e a marca de Gravado. */
    private fun esquecerRemovidos(app: Context, removidos: List<CachedScript>) {
        val p = Prefs(app)
        val ids = removidos.map { it.scriptId }.toSet()
        ids.forEach { p.configs().esquecer(it) }
        val g = p.loadGravados()
        if (g.keys.any { it in ids }) p.saveGravados(g.filterKeys { it !in ids })
        removidos.forEach { RoteiroNotifier.cancelar(app, it.id) }
    }
}
