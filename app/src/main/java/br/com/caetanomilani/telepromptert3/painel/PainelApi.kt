package br.com.caetanomilani.telepromptert3.painel

import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer

/**
 * Fase 3 — conexão SOMENTE-LEITURA com o painel (https://painel.caetanomilani.com.br/api/agente/v1/).
 * Tudo aqui é Kotlin puro (sem Android), testável na JVM com um transporte falso.
 * Só GET; nunca chama a rota "guia" (ela grava "lido" no servidor) nem POST/PATCH/PUT/DELETE.
 */
object PainelContract {
    const val BASE = "https://painel.caetanomilani.com.br/api/agente/v1/"
    /** Mesmo formato conferido no servidor. */
    val KEY_REGEX = Regex("^pa_[A-Za-z0-9_-]{20,80}$")
    /** Fatia máxima aceita pelo servidor no download por Range. */
    const val MAX_SLICE = 16 * 1024 * 1024
    const val CONNECT_TIMEOUT_MS = 15_000
    const val READ_TIMEOUT_MS = 30_000

    /** Remove espaços e quebras de linha (comuns ao colar). */
    fun cleanKey(raw: String): String = raw.filterNot { it.isWhitespace() }

    fun isValidKey(key: String): Boolean = KEY_REGEX.matches(key)

    /** Nunca mostra a chave inteira: só "pa_xxxx…". */
    fun maskKey(key: String): String = if (key.length <= 7) "pa_…" else key.take(7) + "…"

    private val roteiroPrefix = Regex("^\\s*roteiro_\\d+\\s*-\\s*", RegexOption.IGNORE_CASE)

    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    /**
     * Arquivo de teleprompter: tirando o prefixo "roteiro_N - " e a extensão, o nome contém "teleprompter"
     * (sem diferenciar maiúsculas/acentos) E é .txt (ou text/plain).
     */
    fun isTeleprompterFile(nome: String, tipo: String): Boolean {
        val isTxt = nome.trim().lowercase().endsWith(".txt") || tipo.trim().lowercase().startsWith("text/plain")
        if (!isTxt) return false
        var base = nome.trim().replace(roteiroPrefix, "")
        val dot = base.lastIndexOf('.')
        if (dot > 0) base = base.substring(0, dot)
        return fold(base).contains("teleprompter")
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { String.format("%02x", it.toInt() and 0xff) }

    /** Bytes → texto do roteiro: UTF-8, sem BOM, quebras de linha \n. */
    fun decodeText(bytes: ByteArray): String {
        var s = String(bytes, Charsets.UTF_8)
        if (s.startsWith("﻿")) s = s.substring(1)
        return s.replace("\r\n", "\n").replace('\r', '\n')
    }
}

// ---------------- Modelos ----------------

/** [nomesEspacos]: id do espaço → nome do parceiro (Cuco, Rochinha…), quando o painel conseguiu ler (v0.3.6). */
data class PainelEu(val agente: String, val nome: String, val spaces: List<String>, val nomesEspacos: Map<String, String> = emptyMap())

/**
 * [aprovado] e [temCru] vêm da lista do painel desde 13/12/2026; null = campo ausente (API antiga).
 */
data class PainelProjeto(
    val nome: String, val numero: String, val data: String, val tema: String, val tipo: String,
    val aprovado: Boolean? = null, val temCru: Boolean? = null,
)

data class PainelArquivo(
    val id: String, val nome: String, val tipo: String, val tamanho: Long,
    val md5: String, val alterado: String, val numero: String,
)

data class PainelProjetoDetalhe(val nome: String, val roteiros: List<PainelArquivo>) {
    val teleprompters: List<PainelArquivo> get() = roteiros.filter { PainelContract.isTeleprompterFile(it.nome, it.tipo) }
}

class PainelException(message: String, val code: Int = 0, val offline: Boolean = false) : Exception(message)

// ---------------- Leitura tolerante das respostas ----------------

object PainelParser {
    private fun obj(body: String): Map<String, Any?> = try {
        MiniJson.parseObject(body)
    } catch (e: Exception) {
        throw PainelException("Resposta inesperada do painel (não é JSON).")
    }

    fun parseEu(body: String): PainelEu {
        val o = obj(body)
        val nomes = LinkedHashMap<String, String>()
        MiniJson.asList(o["espacos"]).mapNotNull { MiniJson.asObject(it) }.forEach { e ->
            val id = MiniJson.str(e, "id").trim(); val n = MiniJson.str(e, "nome").trim()
            if (id.isNotEmpty() && n.isNotEmpty()) nomes[id] = n
        }
        return PainelEu(
            MiniJson.str(o, "agente"), MiniJson.str(o, "nome"),
            MiniJson.asList(o["spaces"]).mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } },
            nomes,
        )
    }

    fun parseProjetos(body: String): List<PainelProjeto> =
        MiniJson.asList(obj(body)["projetos"]).mapNotNull { MiniJson.asObject(it) }.map { p ->
            PainelProjeto(
                MiniJson.str(p, "nome"), MiniJson.str(p, "numero"), MiniJson.str(p, "data"), MiniJson.str(p, "tema"), MiniJson.str(p, "tipo"),
                aprovado = p["aprovado"] as? Boolean, temCru = p["temCru"] as? Boolean,
            )
        }.filter { it.nome.isNotBlank() }

    fun parseProjeto(body: String): PainelProjetoDetalhe {
        val p = MiniJson.asObject(obj(body)["projeto"])
        val arqs = MiniJson.asObject(p?.get("arquivos"))
        val rots = MiniJson.asList(arqs?.get("roteiros")).mapNotNull { MiniJson.asObject(it) }.map { f ->
            PainelArquivo(
                MiniJson.str(f, "id"), MiniJson.str(f, "nome"), MiniJson.str(f, "tipo"), MiniJson.long(f, "tamanho"),
                MiniJson.str(f, "md5"), MiniJson.str(f, "alterado"), MiniJson.str(f, "numero"),
            )
        }.filter { it.id.isNotBlank() }
        return PainelProjetoDetalhe(MiniJson.str(p, "nome"), rots)
    }

    /** Mensagem para o usuário: a do servidor ({"error": "..."}) ou uma explicação pelo código HTTP. */
    fun errorMessage(code: Int, body: String): String {
        val server = try { MiniJson.str(MiniJson.asObject(MiniJson.parse(body)), "error") } catch (_: Exception) { "" }
        if (server.isNotBlank()) return server
        return when (code) {
            401 -> "Chave inválida ou revogada."
            403 -> "Acesso negado pelo painel para esta chave."
            404 -> "Não encontrado no painel."
            429 -> "Muitas consultas seguidas. Aguarde um pouco e tente de novo."
            in 500..599 -> "O painel está com problema agora (" + code + "). Tente de novo em alguns minutos."
            else -> "O painel respondeu com erro " + code + "."
        }
    }
}

// ---------------- Transporte (injetável) ----------------

class HttpResponse(val code: Int, headers: Map<String, String>, val body: ByteArray) {
    /** Cabeçalhos com nome em minúsculas. */
    val headers: Map<String, String> = headers.mapKeys { it.key.lowercase() }
    fun header(name: String): String? = headers[name.lowercase()]
    fun text(): String = String(body, Charsets.UTF_8)
}

/** Faz UMA requisição. O cliente só pede GET; a implementação real recusa qualquer outro método. */
fun interface HttpTransport {
    fun execute(method: String, url: String, headers: Map<String, String>): HttpResponse
}

// ---------------- Cliente ----------------

class PainelClient(
    private val key: String,
    private val transport: HttpTransport,
    base: String = PainelContract.BASE,
) {
    val base: String

    init {
        val u = try { URI(base) } catch (_: Exception) { null }
        require(u != null && u.scheme == "https" && !u.host.isNullOrBlank() && base.endsWith("/")) { "Base do painel precisa ser HTTPS." }
        require(base == PainelContract.BASE) { "Base do painel não permitida." }
        this.base = base
    }

    /** Única porta de saída: só GET, só caminhos relativos à base, nunca a rota "guia". */
    fun request(method: String, path: String, extraHeaders: Map<String, String> = emptyMap()): HttpResponse {
        if (method != "GET") throw PainelException("O app só lê do painel (somente GET).")
        if (path.startsWith("/") || path.contains("..") || path.contains("://")) throw PainelException("Caminho inválido.")
        val first = path.substringBefore('?').substringBefore('/')
        if (first == "guia") throw PainelException("A rota guia não é usada pelo app.")
        val url = base + path
        if (!url.startsWith(PainelContract.BASE)) throw PainelException("Endereço fora do painel.")
        val h = LinkedHashMap<String, String>()
        h.putAll(extraHeaders)
        h["Authorization"] = "Bearer " + key
        h["Accept"] = "application/json, application/octet-stream"
        return transport.execute("GET", url, h)
    }

    private fun getOk(path: String, extra: Map<String, String> = emptyMap()): HttpResponse {
        val r = request("GET", path, extra)
        if (r.code !in 200..299) throw PainelException(PainelParser.errorMessage(r.code, r.text()), r.code)
        return r
    }

    fun eu(): PainelEu = PainelParser.parseEu(getOk("eu").text())

    fun projetos(space: String): List<PainelProjeto> =
        PainelParser.parseProjetos(getOk("projetos?space=" + PainelContract.enc(space)).text())

    fun projeto(space: String, nome: String): PainelProjetoDetalhe =
        PainelParser.parseProjeto(getOk("projetos/" + PainelContract.enc(nome) + "?space=" + PainelContract.enc(space)).text())

    /**
     * Baixa o arquivo em fatias (Range) até o fim, junta e confere o MD5 (cabeçalho X-File-MD5 e o md5 da listagem).
     */
    fun baixar(fileId: String, expectedMd5: String = "", slice: Int = PainelContract.MAX_SLICE): ByteArray {
        if (!Regex("^[A-Za-z0-9_-]{10,100}$").matches(fileId)) throw PainelException("Id de arquivo inválido.")
        val sz = slice.coerceIn(1, PainelContract.MAX_SLICE)
        val out = java.io.ByteArrayOutputStream()
        var offset = 0L
        var total = -1L
        var headerMd5 = ""
        var guard = 0
        while (true) {
            if (++guard > 10_000) throw PainelException("Download não terminou.")
            val end = offset + sz - 1
            val r = getOk("arquivos/" + PainelContract.enc(fileId) + "/baixar", mapOf("Range" to "bytes=" + offset + "-" + end))
            r.header("X-File-MD5")?.trim()?.takeIf { it.isNotEmpty() }?.let { headerMd5 = it.lowercase() }
            if (r.code == 200) {
                // Arquivo inteiro numa resposta só.
                out.reset(); out.write(r.body)
                break
            }
            if (r.code != 206) throw PainelException("Resposta inesperada no download (" + r.code + ").", r.code)
            val cr = parseContentRange(r.header("Content-Range")) ?: throw PainelException("Download sem Content-Range.")
            if (cr.first != offset) throw PainelException("Fatia fora de ordem no download.")
            if (r.body.size.toLong() != cr.second - cr.first + 1) throw PainelException("Fatia incompleta no download. Tente de novo.")
            total = cr.third
            out.write(r.body)
            offset = cr.second + 1
            if (offset >= total) break
        }
        val bytes = out.toByteArray()
        if (total >= 0 && bytes.size.toLong() != total) throw PainelException("Download incompleto. Tente de novo.")
        val local = PainelContract.md5Hex(bytes)
        if (headerMd5.isNotEmpty() && headerMd5 != local) throw PainelException("O arquivo chegou corrompido (MD5 diferente). Tente de novo.")
        if (expectedMd5.isNotBlank() && expectedMd5.lowercase() != local) throw PainelException("O arquivo mudou durante o download (MD5 diferente). Liste de novo e baixe outra vez.")
        return bytes
    }

    companion object {
        /** "bytes a-b/total" → (a, b, total). */
        fun parseContentRange(v: String?): Triple<Long, Long, Long>? {
            val m = Regex("^\\s*bytes\\s+(\\d+)-(\\d+)/(\\d+)\\s*$", RegexOption.IGNORE_CASE).find(v ?: return null) ?: return null
            val a = m.groupValues[1].toLongOrNull() ?: return null
            val b = m.groupValues[2].toLongOrNull() ?: return null
            val t = m.groupValues[3].toLongOrNull() ?: return null
            return if (b >= a && t > b) Triple(a, b, t) else null
        }
    }
}
