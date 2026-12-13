package br.com.caetanomilani.telepromptert3.painel

import java.io.File

/** Metadados de um roteiro do painel guardado no celular (cache offline). */
data class CachedScript(
    val space: String,
    val projeto: String,
    val fileId: String,
    val nome: String,
    val md5: String,
    val alterado: String,
    val baixadoEm: Long,
    /** md5 novo encontrado no painel em "Verificar atualizações" ("" = nada novo). */
    val novoMd5: String = "",
) {
    val updateAvailable: Boolean get() = novoMd5.isNotBlank() && !novoMd5.equals(md5, ignoreCase = true)
    /** Id usado para abrir no teleprompter (separado dos textos avulsos). */
    val scriptId: String get() = PainelCacheStore.ID_PREFIX + fileId
    val title: String get() = projeto + " · " + nome

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "space" to space, "projeto" to projeto, "fileId" to fileId, "nome" to nome, "md5" to md5,
        "alterado" to alterado, "baixadoEm" to baixadoEm, "novoMd5" to novoMd5,
    )

    companion object {
        fun fromMap(m: Map<String, Any?>): CachedScript? {
            val id = MiniJson.str(m, "fileId"); if (id.isBlank()) return null
            return CachedScript(
                MiniJson.str(m, "space"), MiniJson.str(m, "projeto"), id, MiniJson.str(m, "nome"), MiniJson.str(m, "md5"),
                MiniJson.str(m, "alterado"), MiniJson.long(m, "baixadoEm"), MiniJson.str(m, "novoMd5"),
            )
        }
    }
}

/** Resultado de comparar o cache com o painel. */
enum class UpdateState { NEW, SAME, CHANGED, OFFLINE, MISSING }

object CacheLogic {
    /**
     * @param cachedMd5 md5 do que está no celular (null = ainda não baixado)
     * @param remoteMd5 md5 da listagem do painel (null = arquivo não aparece mais no projeto)
     * @param online false = sem internet / painel fora: usa o cache
     */
    fun compare(cachedMd5: String?, remoteMd5: String?, online: Boolean): UpdateState = when {
        !online -> if (cachedMd5 == null) UpdateState.NEW else UpdateState.OFFLINE
        cachedMd5 == null -> UpdateState.NEW
        remoteMd5 == null -> UpdateState.MISSING
        remoteMd5.isBlank() || remoteMd5.equals(cachedMd5, ignoreCase = true) -> UpdateState.SAME
        else -> UpdateState.CHANGED
    }
}

/**
 * Cache offline em arquivos privados do app: <dir>/index.json (metadados) + <dir>/<fileId>.txt (texto).
 * Separado dos textos avulsos (scripts.json), que não são tocados.
 */
class PainelCacheStore(private val dir: File, private val now: () -> Long = { System.currentTimeMillis() }) {

    private val index = File(dir, "index.json")

    private fun bodyFile(fileId: String) = File(dir, safe(fileId) + ".txt")
    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    @Synchronized
    fun list(): List<CachedScript> = try {
        if (!index.exists()) emptyList()
        else MiniJson.asList(MiniJson.parse(index.readText(Charsets.UTF_8)))
            .mapNotNull { MiniJson.asObject(it)?.let(CachedScript::fromMap) }
            .sortedByDescending { it.baixadoEm }
    } catch (_: Exception) { emptyList() }

    fun get(fileId: String): CachedScript? = list().firstOrNull { it.fileId == fileId }

    fun readText(fileId: String): String? = bodyFile(fileId).takeIf { it.exists() }?.readText(Charsets.UTF_8)

    @Synchronized
    private fun saveIndex(list: List<CachedScript>) {
        dir.mkdirs()
        writeAtomic(index, MiniJson.stringify(list.map { it.toMap() }).toByteArray(Charsets.UTF_8))
    }

    private fun writeAtomic(f: File, bytes: ByteArray) {
        dir.mkdirs()
        val tmp = File(dir, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) { f.writeBytes(bytes); tmp.delete() } }
    }

    /** Grava (ou substitui) o texto baixado e os metadados. */
    @Synchronized
    fun put(space: String, projeto: String, arq: PainelArquivo, text: String, md5: String): CachedScript {
        val e = CachedScript(space, projeto, arq.id, arq.nome, md5, arq.alterado, now())
        writeAtomic(bodyFile(arq.id), text.toByteArray(Charsets.UTF_8))
        saveIndex(list().filterNot { it.fileId == arq.id } + e)
        return e
    }

    /** Marca (ou limpa) "Atualização disponível". */
    @Synchronized
    fun markRemote(fileId: String, remoteMd5: String) {
        val l = list()
        if (l.none { it.fileId == fileId }) return
        saveIndex(l.map { if (it.fileId == fileId) it.copy(novoMd5 = if (remoteMd5.equals(it.md5, true)) "" else remoteMd5) else it })
    }

    /** "Remover do celular": apaga só o cache local (nunca nada no painel). */
    @Synchronized
    fun remove(fileId: String) {
        bodyFile(fileId).delete()
        saveIndex(list().filterNot { it.fileId == fileId })
    }

    companion object {
        const val ID_PREFIX = "painel:"
    }
}

/** Fluxos de rede + cache (sem Android): baixar e verificar atualizações. */
class PainelSync(private val client: PainelClient?, private val store: PainelCacheStore) {

    /** Baixa (ou atualiza) um roteiro do painel e guarda no cache. */
    fun download(space: String, projeto: String, arq: PainelArquivo): CachedScript {
        val c = client ?: throw PainelException("Configure a chave do painel primeiro.")
        val bytes = c.baixar(arq.id, arq.md5)
        val text = PainelContract.decodeText(bytes)
        return store.put(space, projeto, arq, text, PainelContract.md5Hex(bytes))
    }

    data class Check(val entry: CachedScript, val state: UpdateState, val remote: PainelArquivo?)

    /**
     * Relista cada projeto do cache e compara o md5. Sem internet (ou sem chave): tudo OFFLINE e o cache continua valendo.
     */
    fun checkUpdates(): List<Check> {
        val entries = store.list()
        val out = ArrayList<Check>()
        for ((key, group) in entries.groupBy { it.space to it.projeto }) {
            val det: PainelProjetoDetalhe? = try {
                client?.projeto(key.first, key.second)
            } catch (e: PainelException) {
                if (e.offline || e.code == 0 || e.code >= 500 || e.code == 429) null else if (e.code == 404) PainelProjetoDetalhe(key.second, emptyList()) else throw e
            }
            for (en in group) {
                if (det == null) { out.add(Check(en, CacheLogic.compare(en.md5, null, online = false), null)); continue }
                val remote = det.roteiros.firstOrNull { it.id == en.fileId }
                val st = CacheLogic.compare(en.md5, remote?.md5, online = true)
                if (remote != null) store.markRemote(en.fileId, remote.md5)
                out.add(Check(store.get(en.fileId) ?: en, st, remote))
            }
        }
        return out
    }
}
