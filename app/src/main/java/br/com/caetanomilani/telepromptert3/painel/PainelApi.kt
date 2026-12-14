package br.com.caetanomilani.telepromptert3.painel

import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Fase 3 — conexão SOMENTE-LEITURA com o painel (https://painel.caetanomilani.com.br/api/agente/v1/).
 * Tudo aqui é Kotlin puro (sem Android), testável na JVM com um transporte falso.
 * Só GET; nunca chama a rota "guia" (ela grava "lido" no servidor) nem POST/PATCH/PUT/DELETE.
 */
object PainelContract {
    const val BASE = "https://painel.caetanomilani.com.br/api/agente/v1/"
    /** Mesmo formato conferido no servidor. */
    val KEY_REGEX = Regex("^pa_[A-Za-z0-9_-]{20,80}$")
    const val CONNECT_TIMEOUT_MS = 15_000
    const val READ_TIMEOUT_MS = 30_000

    /** Remove espaços e quebras de linha (comuns ao colar). */
    fun cleanKey(raw: String): String = raw.filterNot { it.isWhitespace() }

    fun isValidKey(key: String): Boolean = KEY_REGEX.matches(key)

    /** Nunca mostra a chave inteira: só "pa_xxxx…". */
    fun maskKey(key: String): String = if (key.length <= 7) "pa_…" else key.take(7) + "…"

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

/**
 * Um roteiro da biblioteca do Painel (v0.4.0, `GET teleprompter`). [versao] é um hash do conteúdo:
 * mudou a versão = o texto mudou no Painel. Campos ausentes viram "" / 0.
 */
data class RoteiroResumo(
    val id: String,
    val titulo: String,
    val espacoNome: String = "",
    val clienteNome: String = "",
    val versao: String = "",
    val atualizadoEm: String = "",
    val tamanho: Long = 0,
) {
    /** Nome da equipe/parceiro para mostrar: espacoNome, senão clienteNome. */
    val equipe: String get() = espacoNome.ifBlank { clienteNome }
    /** "<titulo> · <espacoNome>" (ex.: "Jejum e insulina · Cuco"). */
    val linha: String get() = RoteiroResumo.linha(titulo, equipe)

    companion object {
        fun linha(titulo: String, equipe: String): String =
            titulo.ifBlank { "Roteiro sem título" } + (if (equipe.isNotBlank()) " · " + equipe else "")
    }
}

/** Resposta de `GET teleprompter`: os roteiros + (se o Painel já publicou o aviso imediato) a configuração do push. */
data class Biblioteca(val roteiros: List<RoteiroResumo>, val push: PushConfig? = null)

/** Conteúdo de um roteiro (`GET teleprompter/<id>`). */
data class RoteiroConteudo(val id: String, val texto: String, val versao: String, val titulo: String = "", val espacoNome: String = "")

class PainelException(message: String, val code: Int = 0, val offline: Boolean = false) : Exception(message)

// ---------------- Leitura tolerante das respostas ----------------

object PainelParser {
    private fun parse(body: String): Any? = try {
        MiniJson.parse(body)
    } catch (e: Exception) {
        throw PainelException("Resposta inesperada do painel (não é JSON).")
    }

    private fun obj(body: String): Map<String, Any?> =
        MiniJson.asObject(parse(body)) ?: throw PainelException("Resposta inesperada do painel.")

    /**
     * Lista de roteiros: aceita {"roteiros":[…]}, {"itens":[…]}, {"items":[…]} ou um array puro. Itens sem id são ignorados.
     * v0.4.3: o objeto pode trazer também "push" (configuração do aviso imediato); inválida ou ausente = null.
     */
    fun parseBiblioteca(body: String): Biblioteca {
        val root = parse(body)
        var push: PushConfig? = null
        val arr: List<Any?> = when (root) {
            is List<*> -> MiniJson.asList(root)
            is Map<*, *> -> {
                val o = MiniJson.asObject(root)!!
                push = PushConfig.fromMap(MiniJson.asObject(o["push"]))
                val k = listOf("roteiros", "itens", "items", "teleprompter", "teleprompters").firstOrNull { o[it] is List<*> }
                    ?: throw PainelException("Resposta inesperada do painel (sem a lista de roteiros).")
                MiniJson.asList(o[k])
            }
            else -> throw PainelException("Resposta inesperada do painel (sem a lista de roteiros).")
        }
        val vistos = HashSet<String>()
        val roteiros = arr.mapNotNull { MiniJson.asObject(it) }.map { r ->
            RoteiroResumo(
                MiniJson.str(r, "id").trim(), MiniJson.str(r, "titulo").trim(), MiniJson.str(r, "espacoNome").trim(),
                MiniJson.str(r, "clienteNome").trim(), MiniJson.str(r, "versao").trim(), MiniJson.str(r, "atualizadoEm").trim(),
                MiniJson.long(r, "tamanho"),
            )
        }.filter { it.id.isNotEmpty() && vistos.add(it.id) }
        return Biblioteca(roteiros, push)
    }

    /** Só a lista de roteiros (usado também para reler a lista guardada no celular). */
    fun parseLista(body: String): List<RoteiroResumo> = parseBiblioteca(body).roteiros

    /** Conteúdo: aceita o objeto direto ou embrulhado em {"roteiro": {…}}. Sem "texto" = erro (não grava vazio). */
    fun parseRoteiro(body: String, idPedido: String): RoteiroConteudo {
        var o = obj(body)
        MiniJson.asObject(o["roteiro"])?.let { o = it }
        val texto = o["texto"] as? String ?: throw PainelException("O painel não mandou o texto deste roteiro.")
        val id = MiniJson.str(o, "id").trim().ifEmpty { idPedido }
        if (id != idPedido) throw PainelException("O painel respondeu com outro roteiro. Tente de novo.")
        return RoteiroConteudo(
            id, PainelContract.decodeText(texto.toByteArray(Charsets.UTF_8)), MiniJson.str(o, "versao").trim(),
            MiniJson.str(o, "titulo").trim(), MiniJson.str(o, "espacoNome").trim(),
        )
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

    /** Biblioteca: todos os roteiros acessíveis à chave + configuração do push (também usado pelo "Testar conexão"). */
    fun biblioteca(): Biblioteca = PainelParser.parseBiblioteca(getOk("teleprompter").text())

    /** Texto de um roteiro. */
    fun roteiro(id: String): RoteiroConteudo {
        if (!isValidId(id)) throw PainelException("Id de roteiro inválido.")
        return PainelParser.parseRoteiro(getOk("teleprompter/" + PainelContract.enc(id)).text(), id)
    }

    companion object {
        private val ID_REGEX = Regex("^[A-Za-z0-9_.:-]{1,200}$")
        fun isValidId(id: String): Boolean = ID_REGEX.matches(id) && !id.contains("..")
    }
}
