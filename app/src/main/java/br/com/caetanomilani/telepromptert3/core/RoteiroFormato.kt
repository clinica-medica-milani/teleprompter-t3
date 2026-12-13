package br.com.caetanomilani.telepromptert3.core

import java.text.Normalizer

/**
 * Leitura do roteiro para o teleprompter (v0.4.0).
 *
 * FORMATO NOVO (biblioteca do Painel):
 * ```
 * STORY
 * <narração ou "-">
 * CORTE
 * PRÉ-VÍDEO
 * <narração ou "-">
 * CORTE
 * VÍDEO
 * <take 1> //
 * <take 2> //
 * CORTE
 * PÓS-VÍDEO
 * <narração ou "-">
 * ```
 * - Cabeçalhos (STORY, PRÉ-VÍDEO, VÍDEO, PÓS-VÍDEO) viram rótulos discretos; CORTE vira um separador visível.
 *   Aceita variações sem acento, em qualquer caixa, com ":" ou hífen/espaço ("pre video", "Pós-Vídeo:").
 * - No VÍDEO, cada trecho terminado em "//" é um take. O "//" NÃO aparece: vira um rótulo discreto "Take N"
 *   no começo de cada take e um espaço visível entre um take e outro.
 * - Seção cuja narração é só "-" (sem texto ainda) aparece normalmente, com um traço discreto "—"; nada de erro.
 * - É formato novo quando a PRIMEIRA linha com texto é um desses cabeçalhos. Qualquer outro texto (formato antigo,
 *   textos avulsos) aparece como sempre, com o destaque das linhas TAKE/CORTE/CENA/BLOCO.
 *
 * Função pura (sem Android): devolve o texto exibido + trechos a estilizar + inícios para "Voltar ao início do take".
 */
object RoteiroFormato {

    enum class Tipo { SECAO, CORTE, TAKE, VAZIO, MARCADOR_ANTIGO }

    /** Trecho [inicio, fim) do texto exibido. */
    data class Trecho(val inicio: Int, val fim: Int, val tipo: Tipo)

    data class Resultado(
        val texto: String,
        val trechos: List<Trecho>,
        /** Caracteres onde começam seção, corte e take (alvos do botão B "início do take"). */
        val inicios: List<Int>,
        val formatoNovo: Boolean,
    )

    /** Nome exibido de cada seção. */
    const val STORY = "STORY"
    const val PRE_VIDEO = "PRÉ-VÍDEO"
    const val VIDEO = "VÍDEO"
    const val POS_VIDEO = "PÓS-VÍDEO"
    const val CORTE_ROTULO = "─── CORTE ───"
    const val VAZIO_ROTULO = "—"
    fun rotuloTake(n: Int) = "Take " + n

    /**
     * Mesma comparação do Painel (functions/shared/teleprompter.js, tpTitulo + pjPlain): sem acento, sem caixa, e
     * tudo que não é letra ou dígito é ignorado ("Pré-Vídeo:", "PRE VIDEO", "--- CORTE ---" valem; "PRE 2 VIDEO" não).
     */
    private fun chave(linha: String): String =
        Normalizer.normalize(linha, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }

    /** Nome canônico da seção se a linha (inteira) for um cabeçalho; senão null. */
    fun secao(linha: String): String? {
        val t = linha.trim()
        if (t.isEmpty()) return null
        return when (chave(t)) {
            "STORY" -> STORY
            "PREVIDEO" -> PRE_VIDEO
            "VIDEO" -> VIDEO
            "POSVIDEO" -> POS_VIDEO
            else -> null
        }
    }

    /** A linha (inteira) é um CORTE? Aceita "CORTE", "corte", "Corte:", "--- CORTE ---". */
    fun isCorte(linha: String): Boolean {
        val t = linha.trim()
        return t.isNotEmpty() && chave(t) == "CORTE"
    }

    /** "-" sozinho (ou "—"/"–") = seção ainda sem texto. */
    fun isVazio(linha: String): Boolean = linha.trim().let { it == "-" || it == "—" || it == "–" }

    fun isFormatoNovo(texto: String): Boolean {
        val primeira = TakeParser.normalize(texto).lineSequence().firstOrNull { it.isNotBlank() } ?: return false
        return secao(primeira) != null
    }

    fun ler(texto: String): Resultado {
        val norm = TakeParser.normalize(texto)
        return if (isFormatoNovo(norm)) lerNovo(norm) else lerAntigo(norm)
    }

    /** Formato antigo: texto como está; só destaca linhas TAKE/CORTE/CENA/BLOCO (comportamento até a v0.3.6). */
    private fun lerAntigo(norm: String): Resultado {
        val r = TakeParser.markerLineRanges(norm)
        return Resultado(norm, r.map { Trecho(it.first, it.last + 1, Tipo.MARCADOR_ANTIGO) }, r.map { it.first }, false)
    }

    private class Builder {
        val sb = StringBuilder()
        val trechos = ArrayList<Trecho>()
        val inicios = ArrayList<Int>()

        /** Garante que o próximo texto comece numa linha nova, com [vazias] linhas em branco antes (se já houver texto). */
        fun novaLinha(vazias: Int = 0) {
            if (sb.isEmpty()) return
            while (sb.endsWith("\n\n")) sb.setLength(sb.length - 1)
            if (!sb.endsWith("\n")) sb.append('\n')
            repeat(vazias) { sb.append('\n') }
        }

        fun linha(t: String, tipo: Tipo? = null, inicio: Boolean = false) {
            val a = sb.length
            sb.append(t)
            if (tipo != null) trechos.add(Trecho(a, sb.length, tipo))
            if (inicio) inicios.add(a)
            sb.append('\n')
        }
    }

    private fun lerNovo(norm: String): Resultado {
        val b = Builder()
        var secaoAtual: String? = null
        val corpo = ArrayList<String>()

        fun fecharSecao() {
            val s = secaoAtual
            // remove linhas em branco nas pontas
            while (corpo.isNotEmpty() && corpo.first().isBlank()) corpo.removeAt(0)
            while (corpo.isNotEmpty() && corpo.last().isBlank()) corpo.removeAt(corpo.size - 1)
            if (corpo.isEmpty() || (corpo.size == 1 && isVazio(corpo[0]))) {
                if (s != null) b.linha(VAZIO_ROTULO, Tipo.VAZIO)
            } else if (s == VIDEO && corpo.any { it.trimEnd().endsWith("//") }) {
                escreverTakes(b, corpo)
            } else {
                corpo.forEach { b.linha(it.trimEnd()) }
            }
            corpo.clear()
        }

        for (linha in norm.split('\n')) {
            val sec = secao(linha)
            when {
                sec != null -> {
                    fecharSecao()
                    b.novaLinha(1)
                    b.linha(sec, Tipo.SECAO, inicio = true)
                    secaoAtual = sec
                }
                isCorte(linha) -> {
                    fecharSecao()
                    b.novaLinha(1)
                    b.linha(CORTE_ROTULO, Tipo.CORTE, inicio = true)
                    secaoAtual = null
                }
                else -> corpo.add(linha)
            }
        }
        fecharSecao()
        val texto = b.sb.toString().trimEnd('\n')
        val trechos = b.trechos.filter { it.fim <= texto.length }
        return Resultado(texto, trechos, b.inicios.filter { it <= texto.length }, true)
    }

    /** Takes do VÍDEO: cada trecho até um "//" no fim da linha. O "//" vira rótulo "Take N" + espaço entre takes. */
    private fun escreverTakes(b: Builder, corpo: List<String>) {
        val takes = ArrayList<List<String>>()
        var atual = ArrayList<String>()
        for (l in corpo) {
            val t = l.trimEnd()
            if (t.endsWith("//")) {
                val semMarca = t.removeSuffix("//").trimEnd()
                if (semMarca.isNotBlank()) atual.add(semMarca)
                takes.add(atual); atual = ArrayList()
            } else atual.add(t)
        }
        takes.add(atual) // texto depois do último "//" (se houver)
        var n = 0
        for (tk in takes) {
            val linhas = tk.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
            if (linhas.isEmpty()) continue
            n++
            if (n > 1) b.novaLinha(1) // espaço visível entre takes
            b.linha(rotuloTake(n), Tipo.TAKE, inicio = true)
            linhas.forEach { b.linha(it) }
        }
    }
}
