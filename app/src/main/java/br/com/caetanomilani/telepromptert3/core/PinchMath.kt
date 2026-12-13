package br.com.caetanomilani.telepromptert3.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pinça com 2 dedos direto na tela do texto (Gravar e prévia de Configurações).
 *  - VERTICAL: afastar os dedos na vertical AUMENTA a letra; aproximar DIMINUI (24–96 sp).
 *  - HORIZONTAL: afastar na horizontal DIMINUI a margem (texto mais largo); aproximar AUMENTA (0–35%).
 * O eixo é decidido UMA vez, depois que os dedos andam um limiar; travado, nunca mistura letra com margem
 * até soltar os dedos.
 */
object PinchMath {
    const val FONT_MIN = 24
    const val FONT_MAX = 96
    const val MARGIN_MIN = 0
    const val MARGIN_MAX = 35
    /** Movimento mínimo (dp) da distância entre os dedos para decidir o eixo. */
    const val LOCK_DP = 14f
    /** Quanto (dp) a distância vertical entre os dedos precisa mudar para 1 sp de letra. */
    const val DP_PER_SP = 5f
    /** Quanto (dp) a distância horizontal precisa mudar para 1 ponto percentual de margem. */
    const val DP_PER_MARGIN_PCT = 7f

    enum class Axis { NONE, VERTICAL, HORIZONTAL }

    /** Decide o eixo pela razão |Δspan_y| × |Δspan_x|; abaixo do limiar ainda não decide (NONE). */
    fun classify(dSpanX: Float, dSpanY: Float, thresholdPx: Float): Axis {
        val ax = abs(dSpanX); val ay = abs(dSpanY)
        if (max(ax, ay) < thresholdPx) return Axis.NONE
        return if (ay >= ax) Axis.VERTICAL else Axis.HORIZONTAL
    }

    fun clampFont(sp: Int): Int = sp.coerceIn(FONT_MIN, FONT_MAX)
    fun clampMargin(pct: Int): Int = pct.coerceIn(MARGIN_MIN, MARGIN_MAX)

    /** Afastar (dSpanY > 0) aumenta a letra. */
    fun applyFont(startSp: Int, dSpanY: Float, pxPerSp: Float): Int =
        clampFont(startSp + if (pxPerSp <= 0f) 0 else (dSpanY / pxPerSp).roundToInt())

    /** Afastar (dSpanX > 0) diminui a margem (texto mais largo). */
    fun applyMargin(startPct: Int, dSpanX: Float, pxPerPct: Float): Int =
        clampMargin(startPct - if (pxPerPct <= 0f) 0 else (dSpanX / pxPerPct).roundToInt())

    /**
     * Uma pinça (do 2º dedo encostar até soltar). O ponto de partida dos deltas é a distância
     * entre os dedos NO MOMENTO da trava (sem "pulo" ao decidir o eixo).
     */
    class Session(
        private val startFont: Int,
        private val startMargin: Int,
        private val startSpanX: Float,
        private val startSpanY: Float,
        private val lockPx: Float,
        private val pxPerSp: Float,
        private val pxPerPct: Float,
    ) {
        var axis: Axis = Axis.NONE; private set
        var font: Int = clampFont(startFont); private set
        var margin: Int = clampMargin(startMargin); private set
        private var baseX = startSpanX
        private var baseY = startSpanY

        /** Atualiza com as distâncias atuais entre os dedos; devolve true se letra/margem mudou. */
        fun update(spanX: Float, spanY: Float): Boolean {
            if (axis == Axis.NONE) {
                axis = classify(spanX - startSpanX, spanY - startSpanY, lockPx)
                if (axis == Axis.NONE) return false
                baseX = spanX; baseY = spanY
                return false
            }
            return when (axis) {
                Axis.VERTICAL -> { val f = applyFont(startFont, spanY - baseY, pxPerSp); val ch = f != font; font = f; ch }
                Axis.HORIZONTAL -> { val m = applyMargin(startMargin, spanX - baseX, pxPerPct); val ch = m != margin; margin = m; ch }
                Axis.NONE -> false
            }
        }
    }
}

/** Divisória arrastável entre a prévia ao vivo e o painel de ajustes (porcentagem da prévia). */
object SplitMath {
    const val DEFAULT_PCT = 60
    const val MIN_PCT = 30
    const val MAX_PCT = 70

    fun clampPct(p: Int): Int = p.coerceIn(MIN_PCT, MAX_PCT)

    /** Nova porcentagem a partir da posição no início do arraste e do deslocamento do dedo. */
    fun fromDrag(startPct: Int, deltaPx: Float, totalPx: Float): Int =
        if (totalPx <= 0f) clampPct(startPct) else clampPct((startPct + deltaPx / totalPx * 100f).roundToInt())
}
