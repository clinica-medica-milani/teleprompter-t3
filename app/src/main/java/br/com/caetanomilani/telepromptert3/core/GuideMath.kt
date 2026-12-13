package br.com.caetanomilani.telepromptert3.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** Linha guia arrastada com o dedo: limites, conversão de posição e salvamento. */
object GuideMath {
    const val MIN_PCT = 15
    const val MAX_PCT = 60
    /** Faixa de captura ao redor da linha guia (dp). */
    const val GRAB_DP = 32f
    /** Movimento mínimo (dp) para virar arraste (abaixo disso é toque simples). */
    const val SLOP_DP = 10f

    fun clampPct(p: Int): Int = p.coerceIn(MIN_PCT, MAX_PCT)

    fun pctFromY(y: Float, height: Float): Int =
        if (height <= 0f) MIN_PCT else clampPct((y / height * 100f).roundToInt())

    fun isNearGuide(y: Float, guideY: Float, grabPx: Float): Boolean = abs(y - guideY) <= grabPx

    fun isDrag(dy: Float, slopPx: Float): Boolean = abs(dy) > slopPx

    /** Fim do arraste: limita e grava NA HORA (persist = commit síncrono). */
    fun finishDrag(pct: Int, persist: (Int) -> Unit): Int {
        val p = clampPct(pct)
        persist(p)
        return p
    }
}
