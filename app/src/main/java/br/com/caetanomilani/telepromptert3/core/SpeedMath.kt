package br.com.caetanomilani.telepromptert3.core

import kotlin.math.max
import kotlin.math.pow

/** Cálculos puros de velocidade e progresso (testados em unidade). */
object SpeedMath {
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 100
    const val MIN_DPS = 8f
    const val MAX_DPS = 420f
    /** Maior passo de tempo aceito por quadro (evita "pulo" depois de travadas ou ao voltar do segundo plano). */
    const val MAX_DT_SEC = 0.1f

    /** Escala 1..100 mapeada de forma suave (curva) para dp por segundo. */
    fun dpPerSecond(level: Int): Float {
        val t = (level.coerceIn(MIN_LEVEL, MAX_LEVEL) - MIN_LEVEL) / (MAX_LEVEL - MIN_LEVEL).toFloat()
        return MIN_DPS + (MAX_DPS - MIN_DPS) * t.pow(1.7f)
    }

    fun pxPerSecond(level: Int, density: Float): Float = dpPerSecond(level) * density

    /** Avança pelo tempo real decorrido: mesma velocidade aparente em 60 Hz ou 120 Hz. */
    fun advance(offset: Float, pxPerSec: Float, dtSec: Float, maxOffset: Float): Float {
        val dt = dtSec.coerceIn(0f, MAX_DT_SEC)
        return (offset + pxPerSec * dt).coerceIn(0f, max(0f, maxOffset))
    }

    fun jump(offset: Float, deltaPx: Float, maxOffset: Float): Float =
        (offset + deltaPx).coerceIn(0f, max(0f, maxOffset))

    fun progress(offset: Float, maxOffset: Float): Float =
        if (maxOffset <= 0f) 0f else (offset / maxOffset).coerceIn(0f, 1f)

    fun nextLevel(level: Int, delta: Int): Int = (level + delta).coerceIn(MIN_LEVEL, MAX_LEVEL)
}
