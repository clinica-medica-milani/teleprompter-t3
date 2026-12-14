package br.com.caetanomilani.telepromptert3.painel

import java.io.File

/**
 * Roteiro do Painel guardado no celular (cópia offline, somente leitura).
 * [versao] = versão baixada; [versaoPainel] = última versão vista na lista do Painel ("" = ainda não conferido).
 * v0.4.3: quando o roteiro sai da biblioteca do Painel (projeto aprovado ou apagado), a cópia é apagada na consulta
 * seguinte (ver [PainelCacheStore.applyRemote]); não existe mais cópia "fora do Painel".
 */
data class CachedScript(
    val id: String,
    val titulo: String,
    val espacoNome: String,
    val versao: String,
    val baixadoEm: Long,
    val atualizadoEm: String = "",
    val versaoPainel: String = "",
    /** Texto alterado neste celular (EDITAR TEXTO). Baixar de novo substitui pela versão do Painel. */
    val editado: Boolean = false,
) {
    /** O Painel tem uma versão diferente da baixada: a cópia do celular está velha. */
    val desatualizado: Boolean get() = BibliotecaLogic.versaoMudou(versao, versaoPainel)
    /** Id usado para abrir no teleprompter (separado dos textos avulsos). */
    val scriptId: String get() = PainelCacheStore.ID_PREFIX + id
    val linha: String get() = RoteiroResumo.linha(titulo, espacoNome)

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "titulo" to titulo, "espacoNome" to espacoNome, "versao" to versao, "baixadoEm" to baixadoEm,
        "atualizadoEm" to atualizadoEm, "versaoPainel" to versaoPainel, "editado" to editado,
    )

    companion object {
        fun fromMap(m: Map<String, Any?>): CachedScript? {
            val id = MiniJson.str(m, "id")
            if (id.isNotBlank()) return CachedScript(
                id, MiniJson.str(m, "titulo"), MiniJson.str(m, "espacoNome"), MiniJson.str(m, "versao"), MiniJson.long(m, "baixadoEm"),
                MiniJson.str(m, "atualizadoEm"), MiniJson.str(m, "versaoPainel"), m["editado"] == true,
            )
            // Cópia baixada pela v0.3.x (projeto/arquivo): abre enquanto não houver consulta; como não existe na
            // biblioteca nova, sai na primeira consulta com sucesso (igual a um roteiro que saiu do Painel).
            val antigo = MiniJson.str(m, "fileId"); if (antigo.isBlank()) return null
            return CachedScript(
                antigo, MiniJson.str(m, "nome").ifBlank { "Roteiro" }, MiniJson.str(m, "projeto"), MiniJson.str(m, "md5"),
                MiniJson.long(m, "baixadoEm"), MiniJson.str(m, "alterado"), "",
            )
        }
    }
}

/** Lógica pura da lista única: o que fica em cima, o que vai para "Baixados" e quais avisos/notificações dar. */
object BibliotecaLogic {

    enum class Estado {
        /** No Painel e ainda não baixado. */
        NAO_BAIXADO,
        /** Baixado, mas o Painel tem versão mais nova: volta para cima com aviso piscando. */
        DESATUALIZADO,
        /** Baixado e igual ao Painel (ou sem como conferir agora). */
        BAIXADO,
    }

    data class Linha(val id: String, val titulo: String, val equipe: String, val estado: Estado, val remoto: RoteiroResumo?, val local: CachedScript?) {
        val texto: String get() = RoteiroResumo.linha(titulo, equipe)
        val baixado: Boolean get() = local != null
    }

    data class Lista(val topo: List<Linha>, val baixados: List<Linha>)

    const val AVISO = "Roteiro atualizado no Painel — o baixado está velho, baixe a nova versão"
    /** Versão curta do [AVISO] para a barra fechada do índice (uma linha). */
    const val AVISO_CURTO = "Versão nova no Painel — baixe a nova versão"

    /** Versão diferente e conhecida dos dois lados. Versão em branco = não dá para afirmar que mudou. */
    fun versaoMudou(baixada: String, painel: String): Boolean =
        baixada.isNotBlank() && painel.isNotBlank() && !baixada.equals(painel, ignoreCase = true)

    /** [remoto] null = sem lista do Painel agora (sem internet/sem chave): vale o que ficou guardado na cópia. */
    fun estado(remoto: RoteiroResumo?, local: CachedScript?): Estado = when {
        local == null -> Estado.NAO_BAIXADO
        remoto == null -> if (local.desatualizado) Estado.DESATUALIZADO else Estado.BAIXADO
        versaoMudou(local.versao, remoto.versao) -> Estado.DESATUALIZADO
        else -> Estado.BAIXADO
    }

    /**
     * Monta a lista única.
     * @param remotos lista do Painel (ordem do Painel) ou null quando não há como consultar (sem internet/sem chave):
     *   aí vale o que ficou guardado da última consulta.
     * Em cima: desatualizados (primeiro) e não baixados. Em "Baixados": os em dia.
     * Com a lista do Painel, cópia que não está nela não aparece (ela saiu do Painel e é apagada na consulta).
     */
    fun montar(remotos: List<RoteiroResumo>?, locais: List<CachedScript>): Lista {
        val porId = locais.associateBy { it.id }
        val linhas = ArrayList<Linha>()
        if (remotos != null) remotos.forEach { r ->
            val l = porId[r.id]
            linhas.add(Linha(r.id, r.titulo.ifBlank { l?.titulo ?: "" }, r.equipe.ifBlank { l?.espacoNome ?: "" }, estado(r, l), r, l))
        } else locais.sortedByDescending { it.baixadoEm }.forEach { l ->
            linhas.add(Linha(l.id, l.titulo, l.espacoNome, estado(null, l), null, l))
        }
        val topo = linhas.filter { it.estado == Estado.DESATUALIZADO } + linhas.filter { it.estado == Estado.NAO_BAIXADO }
        val baixados = linhas.filter { it.estado == Estado.BAIXADO }
        return Lista(topo, baixados)
    }

    /**
     * Roteiros NOVOS ainda não baixados (estão na lista do Painel e não no celular): enquanto houver algum, o ícone ☁
     * da tela inicial pisca. [remotos] null (nunca consultado / sem chave) = 0.
     */
    fun novosParaBaixar(remotos: List<RoteiroResumo>?, locais: List<CachedScript>): Int {
        if (remotos == null) return 0
        val ids = locais.map { it.id }.toSet()
        return remotos.count { it.id !in ids }
    }

    /** Cópias que SAÍRAM da biblioteca do Painel (projeto aprovado ou apagado): não estão na lista recebida agora. */
    fun sairam(remotos: List<RoteiroResumo>, locais: List<CachedScript>): List<CachedScript> {
        val ids = remotos.map { it.id }.toSet()
        return locais.filter { it.id !in ids }
    }

    // ---------------- Notificações ----------------

    enum class Tipo { ATUALIZADO, NOVO }

    data class Aviso(val id: String, val tipo: Tipo, val titulo: String, val equipe: String, val versao: String) {
        val texto: String get() = (if (tipo == Tipo.ATUALIZADO) "Roteiro atualizado: " else "Roteiro novo: ") + RoteiroResumo.linha(titulo, equipe)
    }

    /**
     * Estado guardado entre consultas: ids já vistos na lista (para "novo") e versão já avisada por id
     * (para não repetir a mesma notificação a cada hora).
     */
    data class Memoria(val vistos: Set<String>, val avisados: Map<String, String>, val iniciada: Boolean) {
        fun toMap(): Map<String, Any?> = linkedMapOf("vistos" to vistos.toList(), "avisados" to avisados, "iniciada" to iniciada)

        companion object {
            val VAZIA = Memoria(emptySet(), emptyMap(), false)
            fun fromMap(m: Map<String, Any?>?): Memoria {
                if (m == null) return VAZIA
                return Memoria(
                    MiniJson.asList(m["vistos"]).mapNotNull { it as? String }.toSet(),
                    MiniJson.asObject(m["avisados"])?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap() ?: emptyMap(),
                    m["iniciada"] == true,
                )
            }
        }
    }

    /**
     * O que notificar depois de uma lista do Painel:
     * - ATUALIZADO: roteiro baixado cuja versão no Painel mudou e que ainda não foi avisado nessa versão;
     * - NOVO: roteiro que nunca apareceu na lista antes. Na PRIMEIRA consulta nada é "novo" (só memoriza),
     *   para não notificar a biblioteca inteira de uma vez.
     */
    fun avisos(remotos: List<RoteiroResumo>, locais: List<CachedScript>, mem: Memoria): Pair<List<Aviso>, Memoria> {
        val porId = locais.associateBy { it.id }
        val out = ArrayList<Aviso>()
        val avisados = HashMap(mem.avisados)
        for (r in remotos) {
            val l = porId[r.id]
            if (l != null) {
                if (versaoMudou(l.versao, r.versao) && avisados[r.id] != r.versao) {
                    out.add(Aviso(r.id, Tipo.ATUALIZADO, r.titulo.ifBlank { l.titulo }, r.equipe.ifBlank { l.espacoNome }, r.versao))
                    avisados[r.id] = r.versao
                }
            } else if (mem.iniciada && r.id !in mem.vistos) {
                out.add(Aviso(r.id, Tipo.NOVO, r.titulo, r.equipe, r.versao))
            }
        }
        // Esquece avisos de roteiros que não estão mais na lista.
        val ids = remotos.map { it.id }.toSet()
        val nova = Memoria(mem.vistos.filter { it in ids }.toSet() + ids, avisados.filterKeys { it in ids }, true)
        return out to nova
    }
}

/**
 * Cópias offline em arquivos privados do app: <dir>/index.json (metadados) + <dir>/<id>.txt (texto)
 * + <dir>/lista.json (última lista do Painel, para mostrar sem internet) + <dir>/avisos.json (memória das notificações).
 * Separado dos textos avulsos (scripts.json), que não são tocados.
 */
class PainelCacheStore(private val dir: File, private val now: () -> Long = { System.currentTimeMillis() }) {

    private val index = File(dir, "index.json")
    private val listaFile = File(dir, "lista.json")
    private val avisosFile = File(dir, "avisos.json")

    private fun bodyFile(id: String) = File(dir, safe(id) + ".txt")
    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    @Synchronized
    fun list(): List<CachedScript> = try {
        if (!index.exists()) emptyList()
        else MiniJson.asList(MiniJson.parse(index.readText(Charsets.UTF_8)))
            .mapNotNull { MiniJson.asObject(it)?.let(CachedScript::fromMap) }
            .sortedByDescending { it.baixadoEm }
    } catch (_: Exception) { emptyList() }

    fun get(id: String): CachedScript? = list().firstOrNull { it.id == id }

    fun readText(id: String): String? = bodyFile(id).takeIf { it.exists() }?.readText(Charsets.UTF_8)

    @Synchronized
    private fun saveIndex(list: List<CachedScript>) = writeAtomic(index, MiniJson.stringify(list.map { it.toMap() }))

    private fun writeAtomic(f: File, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        dir.mkdirs()
        val tmp = File(dir, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) { f.writeBytes(bytes); tmp.delete() } }
    }

    /** Grava (ou substitui) o texto baixado e os metadados. Depois de baixar, a cópia está em dia. */
    @Synchronized
    fun put(r: RoteiroResumo?, c: RoteiroConteudo): CachedScript {
        val antigo = get(c.id)
        val versao = c.versao.ifBlank { r?.versao ?: "" }.ifBlank { PainelContract.md5Hex(c.texto.toByteArray(Charsets.UTF_8)) }
        val e = CachedScript(
            c.id, c.titulo.ifBlank { r?.titulo ?: antigo?.titulo ?: "" }, c.espacoNome.ifBlank { r?.equipe ?: antigo?.espacoNome ?: "" },
            versao, now(), r?.atualizadoEm ?: "", versaoPainel = versao,
        )
        writeAtomic(bodyFile(c.id), c.texto)
        saveIndex(list().filterNot { it.id == c.id } + e)
        return e
    }

    /**
     * Atualiza nas cópias o que a lista do Painel diz (versão atual, nome) e APAGA do celular as cópias que saíram do
     * Painel (projeto aprovado ou apagado: já foram gravadas; assim não fica roteiro velho). Devolve as apagadas.
     */
    @Synchronized
    fun applyRemote(remotos: List<RoteiroResumo>): List<CachedScript> {
        val porId = remotos.associateBy { it.id }
        val l = list()
        if (l.isEmpty()) return emptyList()
        val sairam = BibliotecaLogic.sairam(remotos, l)
        sairam.forEach { bodyFile(it.id).delete() }
        saveIndex(l.filter { it.id in porId }.map { c ->
            val r = porId.getValue(c.id)
            c.copy(versaoPainel = r.versao, titulo = r.titulo.ifBlank { c.titulo }, espacoNome = r.equipe.ifBlank { c.espacoNome })
        })
        return sairam
    }

    /** EDITAR TEXTO numa cópia do Painel: muda só o texto deste celular (nada vai para o Painel). */
    @Synchronized
    fun updateText(id: String, text: String): Boolean {
        val l = list()
        if (l.none { it.id == id }) return false
        writeAtomic(bodyFile(id), text)
        saveIndex(l.map { if (it.id == id) it.copy(editado = true) else it })
        return true
    }

    /** "Remover do celular": apaga só a cópia local (nunca nada no painel). */
    @Synchronized
    fun remove(id: String) {
        bodyFile(id).delete()
        saveIndex(list().filterNot { it.id == id })
    }

    // Última lista do Painel (para mostrar a lista sem internet).
    @Synchronized
    fun saveLista(l: List<RoteiroResumo>) = writeAtomic(listaFile, MiniJson.stringify(l.map {
        linkedMapOf("id" to it.id, "titulo" to it.titulo, "espacoNome" to it.espacoNome, "clienteNome" to it.clienteNome,
            "versao" to it.versao, "atualizadoEm" to it.atualizadoEm, "tamanho" to it.tamanho)
    }))

    @Synchronized
    fun loadLista(): List<RoteiroResumo>? = try {
        if (!listaFile.exists()) null else PainelParser.parseLista(listaFile.readText(Charsets.UTF_8))
    } catch (_: Exception) { null }

    @Synchronized
    fun loadMemoria(): BibliotecaLogic.Memoria = try {
        if (!avisosFile.exists()) BibliotecaLogic.Memoria.VAZIA
        else BibliotecaLogic.Memoria.fromMap(MiniJson.asObject(MiniJson.parse(avisosFile.readText(Charsets.UTF_8))))
    } catch (_: Exception) { BibliotecaLogic.Memoria.VAZIA }

    @Synchronized
    fun saveMemoria(m: BibliotecaLogic.Memoria) = writeAtomic(avisosFile, MiniJson.stringify(m.toMap()))

    /** Ao apagar a chave: esquece a lista e a memória de avisos (as cópias baixadas ficam). */
    @Synchronized
    fun forgetRemote() { listaFile.delete(); avisosFile.delete() }

    companion object {
        const val ID_PREFIX = "painel:"
    }
}

/** Fluxos de rede + cópias (sem Android): consultar a lista e baixar. */
class PainelSync(private val client: PainelClient?, private val store: PainelCacheStore) {

    /**
     * Resultado de uma consulta à lista. [remotos] null = não deu para consultar (ver [erro]); vale o guardado.
     * [removidos] = cópias apagadas porque saíram do Painel; [push] = configuração do aviso imediato (null = Painel sem push).
     */
    data class Consulta(
        val remotos: List<RoteiroResumo>?, val erro: PainelException?, val avisos: List<BibliotecaLogic.Aviso>,
        val removidos: List<CachedScript> = emptyList(), val push: PushConfig? = null,
    ) {
        val offline: Boolean get() = remotos == null
    }

    /**
     * Busca a lista do Painel, guarda para uso offline, marca nas cópias a versão nova, apaga as cópias que saíram
     * do Painel e calcula as notificações (atualizado / novo) sem repetir.
     */
    fun consultar(): Consulta {
        val c = client ?: return Consulta(null, PainelException("Configure a chave do painel primeiro."), emptyList())
        val b = try { c.biblioteca() } catch (e: PainelException) { return Consulta(null, e, emptyList()) }
        val remotos = b.roteiros
        store.saveLista(remotos)
        val removidos = store.applyRemote(remotos)
        val (avisos, mem) = BibliotecaLogic.avisos(remotos, store.list(), store.loadMemoria())
        store.saveMemoria(mem)
        return Consulta(remotos, null, avisos, removidos, b.push)
    }

    /** Baixa (ou baixa de novo) um roteiro e guarda a cópia. */
    fun download(id: String, resumo: RoteiroResumo? = null): CachedScript {
        val c = client ?: throw PainelException("Configure a chave do painel primeiro.")
        return store.put(resumo, c.roteiro(id))
    }
}
