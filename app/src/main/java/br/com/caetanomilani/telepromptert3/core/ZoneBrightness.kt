package br.com.caetanomilani.telepromptert3.core

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Brilho do texto por faixa em relação à linha guia de leitura (cálculo puro, testado em unidade).
 *
 * As faixas ficam FIXAS NA TELA (a linha guia não rola): o texto passa por elas.
 *  - "já lido": acima da faixa ativa;
 *  - "linha de leitura": faixa ativa (~1,8 linha) em torno da linha guia;
 *  - "ainda não lido": abaixo da faixa ativa.
 * Entre as faixas há uma transição suave ("feather") para não criar degrau visível.
 */
object ZoneBrightness {
    const val ACTIVE_MIN = 40; const val ACTIVE_MAX = 100; const val ACTIVE_DEFAULT = 100
    const val UPCOMING_MIN = 15; const val UPCOMING_MAX = 100; const val UPCOMING_DEFAULT = 55
    const val READ_MIN = 10; const val READ_MAX = 100; const val READ_DEFAULT = 30

    /** Quanto da faixa ativa fica acima da linha guia (em alturas de linha). O texto "senta" logo abaixo da guia. */
    const val BAND_ABOVE_LINES = 0.6f
    /** Quanto da faixa ativa fica abaixo da linha guia (em alturas de linha). Total ≈ 1,8 linha. */
    const val BAND_BELOW_LINES = 1.2f
    /** Largura de cada transição suave (em alturas de linha). */
    const val FEATHER_LINES = 0.35f

    fun clampActive(v: Int) = v.coerceIn(ACTIVE_MIN, ACTIVE_MAX)
    fun clampUpcoming(v: Int) = v.coerceIn(UPCOMING_MIN, UPCOMING_MAX)
    fun clampRead(v: Int) = v.coerceIn(READ_MIN, READ_MAX)

    /** Porcentagem (0..100) → alfa (0..255). */
    fun alpha(pct: Int): Int = (pct.coerceIn(0, 100) * 255f / 100f).roundToInt()

    /** Sem efeito quando as 3 faixas estão em 100% (pula a camada extra de desenho). */
    fun isNeutral(active: Int, upcoming: Int, read: Int) = active >= 100 && upcoming >= 100 && read >= 100

    /** Limites da faixa em pixels de TELA: [lido→transição, início ativo, fim ativo, transição→não lido]. */
    data class Band(val readEnd: Float, val activeTop: Float, val activeBottom: Float, val upcomingStart: Float)

    fun band(guideY: Float, lineHeightPx: Float): Band {
        val lh = max(1f, lineHeightPx)
        val top = guideY - BAND_ABOVE_LINES * lh
        val bottom = guideY + BAND_BELOW_LINES * lh
        val f = FEATHER_LINES * lh
        return Band(top - f, top, bottom, bottom + f)
    }

    /** Opacidade (0..100) do texto numa altura de tela y. */
    fun pctAt(y: Float, guideY: Float, lineHeightPx: Float, active: Int, upcoming: Int, read: Int): Float {
        val b = band(guideY, lineHeightPx)
        return when {
            y <= b.readEnd -> read.toFloat()
            y < b.activeTop -> lerp(read.toFloat(), active.toFloat(), (y - b.readEnd) / (b.activeTop - b.readEnd))
            y <= b.activeBottom -> active.toFloat()
            y < b.upcomingStart -> lerp(active.toFloat(), upcoming.toFloat(), (y - b.activeBottom) / (b.upcomingStart - b.activeBottom))
            else -> upcoming.toFloat()
        }
    }

    /**
     * Paradas (0..1, crescentes) e alfas para um LinearGradient vertical de 0 até [heightPx],
     * em coordenadas de tela. Usado como máscara (DST_IN) sobre o texto.
     */
    fun gradientStops(heightPx: Float, guideY: Float, lineHeightPx: Float, active: Int, upcoming: Int, read: Int): Pair<FloatArray, IntArray> {
        val h = max(1f, heightPx)
        val b = band(guideY, lineHeightPx)
        val pos = floatArrayOf(0f, b.readEnd / h, b.activeTop / h, b.activeBottom / h, b.upcomingStart / h, 1f)
        for (i in pos.indices) pos[i] = pos[i].coerceIn(0f, 1f)
        for (i in 1 until pos.size) if (pos[i] < pos[i - 1]) pos[i] = pos[i - 1]
        val a = intArrayOf(alpha(read), alpha(read), alpha(active), alpha(active), alpha(upcoming), alpha(upcoming))
        return pos to a
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)
}
