package br.com.caetanomilani.telepromptert3.painel

/**
 * JSON mínimo em Kotlin puro (sem org.json), para ler as respostas do painel e gravar o índice do cache
 * — testável na JVM. Objetos viram Map<String, Any?> (ordem preservada), listas viram List<Any?>,
 * números viram Long (inteiros) ou Double.
 */
object MiniJson {

    class ParseException(msg: String) : Exception(msg)

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.ws()
        val v = p.value()
        p.ws()
        if (!p.end()) throw ParseException("Texto sobrando no JSON (posição " + p.i + ")")
        return v
    }

    fun parseObject(text: String): Map<String, Any?> =
        asObject(parse(text)) ?: throw ParseException("Era esperado um objeto JSON")

    @Suppress("UNCHECKED_CAST")
    fun asObject(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>
    fun asList(v: Any?): List<Any?> = (v as? List<*>)?.toList() ?: emptyList()

    fun str(o: Map<String, Any?>?, k: String): String = when (val v = o?.get(k)) {
        null -> ""
        is String -> v
        is Long -> v.toString()
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        is Boolean -> v.toString()
        else -> ""
    }

    fun long(o: Map<String, Any?>?, k: String): Long = when (val v = o?.get(k)) {
        is Long -> v
        is Double -> v.toLong()
        is String -> v.trim().toLongOrNull() ?: 0L
        else -> 0L
    }

    fun bool(o: Map<String, Any?>?, k: String): Boolean = o?.get(k) == true

    // ---------------- Escrita ----------------

    fun stringify(v: Any?): String = StringBuilder().also { write(it, v) }.toString()

    private fun write(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is String -> quote(sb, v)
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v)
            is Number -> { val d = v.toDouble(); if (d.isFinite()) sb.append(d) else sb.append("null") }
            is Map<*, *> -> {
                sb.append('{'); var first = true
                for ((k, x) in v) { if (!first) sb.append(','); first = false; quote(sb, k.toString()); sb.append(':'); write(sb, x) }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('['); var first = true
                for (x in v) { if (!first) sb.append(','); first = false; write(sb, x) }
                sb.append(']')
            }
            else -> quote(sb, v.toString())
        }
    }

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append(String.format("\\u%04x", c.code))
            else -> sb.append(c)
        }
        sb.append('"')
    }

    // ---------------- Leitura ----------------

    private class Parser(val s: String) {
        var i = 0
        fun end() = i >= s.length
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun fail(m: String): Nothing = throw ParseException(m + " (posição " + i + ")")

        fun value(): Any? {
            if (end()) fail("JSON incompleto")
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> string()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) number() else fail("Caractere inesperado '" + c + "'")
            }
        }

        fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) fail("Valor inválido")
            i += word.length; return v
        }

        fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++; ws()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                ws(); if (end() || s[i] != '"') fail("Chave esperada")
                val k = string(); ws()
                if (end() || s[i] != ':') fail("':' esperado")
                i++; ws()
                m[k] = value(); ws()
                if (end()) fail("Objeto incompleto")
                when (s[i]) { ',' -> i++; '}' -> { i++; return m }; else -> fail("',' ou '}' esperado") }
            }
        }

        fun arr(): List<Any?> {
            val l = ArrayList<Any?>()
            i++; ws()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                ws(); l.add(value()); ws()
                if (end()) fail("Lista incompleta")
                when (s[i]) { ',' -> i++; ']' -> { i++; return l }; else -> fail("',' ou ']' esperado") }
            }
        }

        fun string(): String {
            val sb = StringBuilder()
            i++ // aspas de abertura
            while (true) {
                if (end()) fail("Texto sem fim")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (end()) fail("Escape incompleto")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("Escape \\u incompleto")
                                sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: fail("Escape \\u inválido"))
                                i += 4
                            }
                            else -> fail("Escape inválido '\\" + e + "'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        fun number(): Any {
            val st = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            val t = s.substring(st, i)
            return if (t.any { it == '.' || it == 'e' || it == 'E' }) t.toDoubleOrNull() ?: fail("Número inválido")
            else t.toLongOrNull() ?: t.toDoubleOrNull() ?: fail("Número inválido")
        }
    }
}
