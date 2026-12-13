package br.com.caetanomilani.telepromptert3.painel

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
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

/** Espaços vistos no último "Testar conexão" e apelidos locais (a API não devolve o nome do espaço). */
class PainelPrefs(context: Context) {
    private val sp = context.getSharedPreferences("t3_painel", Context.MODE_PRIVATE)

    fun spaces(): List<String> = sp.getString("spaces", "")!!.split(',').filter { it.isNotBlank() }
    fun saveSpaces(l: List<String>) { sp.edit().putString("spaces", l.joinToString(",")).apply() }
    fun agentName(): String = sp.getString("agentName", "")!!
    fun saveAgentName(n: String) { sp.edit().putString("agentName", n).apply() }
    fun nickname(space: String): String = sp.getString("nick_" + space, "")!!
    fun saveNickname(space: String, nick: String) { sp.edit().putString("nick_" + space, nick.trim()).apply() }
    fun clearAll() { sp.edit().clear().apply() }

    /** "Espaço 1 · apelido" ou "Espaço 1 · 0AbC…xyz". */
    /** Nomes reais dos parceiros vindos de GET eu (espacos[].nome), guardados para uso sem internet. */
    fun realName(space: String): String = sp.getString("name_" + space, "")!!
    fun saveRealNames(m: Map<String, String>) {
        val e = sp.edit()
        sp.all.keys.filter { it.startsWith("name_") }.forEach { e.remove(it) }
        m.forEach { (id, n) -> e.putString("name_" + id, n) }
        e.apply()
    }

    /** Apelido do usuário > nome real do painel > "Espaço N · id curto". */
    fun label(space: String): String = EspacoNome.label(space, spaces().indexOf(space), nickname(space), realName(space))

    companion object {
        fun shortId(id: String): String = EspacoNome.shortId(id)
    }
}

object Painel {
    fun cacheStore(ctx: Context) = PainelCacheStore(File(ctx.filesDir, "painel"))
    fun client(ctx: Context): PainelClient? = KeyVault(ctx).load()?.let { PainelClient(it, UrlTransport()) }
}
