package br.com.caetanomilani.telepromptert3.core

/**
 * Identifica linhas de marcação do roteiro (TAKE, CORTE, CENA, BLOCO) para destaque sutil.
 * Regra: a linha começa com a palavra em MAIÚSCULAS (ex.: "TAKE 1", "CENA:"), ou com a palavra
 * em qualquer caixa seguida de número (ex.: "Take 2", "bloco 3"). Assim "Cena bonita..." não é destacada.
 */
object TakeParser {
    private val upper = Regex("^\\s*[\\[(#*\\-–—]*\\s*(TAKE|CORTE|CENA|BLOCO)(?![\\p{L}\\p{N}])")
    private val numbered = Regex("^\\s*[\\[(#*\\-–—]*\\s*(?i:take|corte|cena|bloco)\\s*\\d")

    fun normalize(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n')

    fun isMarkerLine(line: String): Boolean = upper.containsMatchIn(line) || numbered.containsMatchIn(line)

    /** Intervalos [início, fim) de caracteres das linhas de marcação dentro do texto normalizado. */
    fun markerLineRanges(text: String): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = 0
        while (start <= text.length) {
            val nl = text.indexOf('\n', start)
            val end = if (nl < 0) text.length else nl
            if (end > start && isMarkerLine(text.substring(start, end))) out.add(start until end)
            if (nl < 0) break
            start = nl + 1
        }
        return out
    }
}
