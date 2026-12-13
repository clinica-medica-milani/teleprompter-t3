package br.com.caetanomilani.telepromptert3.core

/**
 * "Voltar ao início do take": recebe as posições Y (px, topo da linha no StaticLayout) dos marcadores
 * TAKE/CORTE/CENA/BLOCO e a posição atual (o que está na linha guia) e devolve para onde rolar.
 */
object TakeNav {
    /** Folga (dp) dentro da qual "já estou no começo deste take" → volta para o take anterior. */
    const val NEAR_DP = 24f

    fun takeStartTarget(takeTops: List<Float>, offset: Float, nearPx: Float): Float {
        val sorted = takeTops.sorted()
        val idx = sorted.indexOfLast { it <= offset + 0.5f }
        if (idx < 0) return 0f // nenhum marcador acima: início do roteiro
        if (offset - sorted[idx] > nearPx) return sorted[idx]
        return if (idx > 0) sorted[idx - 1] else 0f
    }
}

/**
 * Gesto do botão B ("Voltar ao início"):
 * - toque curto → início do take atual;
 * - segurar ≥ [longMs] OU dois toques em até [doubleMs] → início do roteiro inteiro.
 */
class RestartGesture(private val longMs: Long = 600L, private val doubleMs: Long = 400L) {
    enum class Result { NONE, TAKE_START, SCRIPT_START }

    private var downAt = -1L
    private var longFired = false
    private var lastShortUpAt = NEVER

    val longPressMs: Long get() = longMs

    fun down(t: Long) { downAt = t; longFired = false }

    /** Chamado ~[longMs] depois do down (botão ainda segurado). */
    fun checkLong(t: Long): Result {
        if (downAt >= 0 && !longFired && t - downAt >= longMs) {
            longFired = true; lastShortUpAt = NEVER
            return Result.SCRIPT_START
        }
        return Result.NONE
    }

    fun up(t: Long): Result {
        if (downAt < 0) return Result.NONE
        val held = t - downAt
        downAt = -1
        if (longFired) { longFired = false; return Result.NONE }
        if (held >= longMs) { lastShortUpAt = NEVER; return Result.SCRIPT_START }
        return if (t - lastShortUpAt <= doubleMs) { lastShortUpAt = NEVER; Result.SCRIPT_START }
        else { lastShortUpAt = t; Result.TAKE_START }
    }

    private companion object { const val NEVER = Long.MIN_VALUE / 4 }
}
