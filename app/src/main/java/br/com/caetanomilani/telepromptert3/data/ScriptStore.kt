package br.com.caetanomilani.telepromptert3.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Script(val id: String, val title: String, val body: String, val updatedAt: Long)

/** Textos avulsos guardados só no celular (arquivo JSON privado do app, sem backup em nuvem). */
class ScriptStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "scripts.json"))

    fun load(): List<Script> = try {
        val txt = String(file.readFully(), Charsets.UTF_8)
        val arr = JSONArray(txt)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Script(o.getString("id"), o.optString("title"), o.optString("body"), o.optLong("updatedAt"))
        }.sortedByDescending { it.updatedAt }
    } catch (_: Exception) { emptyList() }

    private fun saveAll(list: List<Script>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().put("id", s.id).put("title", s.title).put("body", s.body).put("updatedAt", s.updatedAt))
        }
        val out = file.startWrite()
        try {
            out.write(arr.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out); throw e
        }
    }

    fun get(id: String): Script? = load().firstOrNull { it.id == id }

    fun upsert(id: String?, title: String, body: String): Script {
        val list = load().toMutableList()
        val s = Script(id ?: UUID.randomUUID().toString(), title.ifBlank { "Sem título" }, body, System.currentTimeMillis())
        list.removeAll { it.id == s.id }
        list.add(s)
        saveAll(list)
        return s
    }

    fun delete(id: String) = saveAll(load().filterNot { it.id == id })

    /** No primeiro uso (lista vazia e nunca semeada), cria um roteiro de exemplo. */
    fun ensureSample(context: Context): List<Script> {
        val sp = context.getSharedPreferences("t3_prefs", Context.MODE_PRIVATE)
        val list = load()
        if (list.isEmpty() && !sp.getBoolean("sampleCreated", false)) {
            upsert(null, SAMPLE_TITLE, SAMPLE_BODY)
            sp.edit().putBoolean("sampleCreated", true).apply()
            return load()
        }
        return list
    }

    companion object {
        const val SAMPLE_TITLE = "Teste Desview T3 — Exemplo"
        val SAMPLE_BODY = """
TAKE 1
Olá! Eu sou o Dr. Caetano Milani.
Este é um texto de teste do novo teleprompter, feito sob medida para o vidro do Desview T3.
Aperte o gatilho OK do controle para pausar ou continuar.

TAKE 2
Joystick para cima acelera, joystick para baixo desacelera.
Joystick para a direita avança um pouco o texto; para a esquerda, volta.
O botão B volta ao início e o botão Select mostra ou esconde os ajustes.

TAKE 3
Ajuste o tamanho da letra, as margens e a linha guia até a leitura ficar confortável.
Quando estiver tudo certo, é só gravar. Obrigado!
""".trim()
    }
}
