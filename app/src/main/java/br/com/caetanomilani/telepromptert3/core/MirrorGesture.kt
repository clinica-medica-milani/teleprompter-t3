package br.com.caetanomilani.telepromptert3.core

import kotlin.math.abs

/**
 * Gesto DIRECIONAL e IDEMPOTENTE (não é alternância) para o espelho, medido SÓ em coordenadas
 * físicas da tela (MotionEvent.rawX/rawY) — as coordenadas locais da View invertem com scaleX/scaleY = -1.
 *  - esquerda → direita (ΔrawX > 0) = Espelho H DESLIGADO · direita → esquerda (ΔrawX < 0) = H LIGADO
 *  - cima → baixo (ΔrawY > 0) = Espelho V DESLIGADO · baixo → cima (ΔrawY < 0) = V LIGADO
 * Repetir o mesmo sentido mantém o estado; só muda no sentido contrário.
 * Deslocamento firme (~52 dp) e eixo dominante (1,5×); diagonal é rejeitada. Um disparo por gesto.
 * Arraste que começa na faixa da linha guia é da linha guia (nunca aciona espelho).
 */
object MirrorGesture {
    const val THRESHOLD_DP = 52f
    const val DOMINANCE = 1.5f

    enum class Kind(val hud: String) {
        NONE(""),
        H_OFF("Espelho H: Normal"),
        H_ON("Espelho H: Ligado"),
        V_OFF("Espelho V: Normal"),
        V_ON("Espelho V: Ligado"),
    }

    /** Classifica o deslocamento físico (raw) desde o toque inicial. */
    fun classify(dRawX: Float, dRawY: Float, thresholdPx: Float, startedOnGuide: Boolean = false): Kind {
        if (startedOnGuide) return Kind.NONE
        val ax = abs(dRawX); val ay = abs(dRawY)
        return when {
            ax >= thresholdPx && ax > DOMINANCE * ay -> if (dRawX > 0f) Kind.H_OFF else Kind.H_ON
            ay >= thresholdPx && ay > DOMINANCE * ax -> if (dRawY > 0f) Kind.V_OFF else Kind.V_ON
            else -> Kind.NONE
        }
    }

    /** Novo estado (espelhoH, espelhoV): idempotente — define, não inverte. */
    fun apply(kind: Kind, mirrorH: Boolean, mirrorV: Boolean): Pair<Boolean, Boolean> = when (kind) {
        Kind.H_ON -> true to mirrorV
        Kind.H_OFF -> false to mirrorV
        Kind.V_ON -> mirrorH to true
        Kind.V_OFF -> mirrorH to false
        Kind.NONE -> mirrorH to mirrorV
    }

    /** Um gesto de 1 dedo (do toque até soltar). Dispara no máximo uma vez; cancela se entrar um 2º dedo. */
    class Tracker(
        private val startRawX: Float,
        private val startRawY: Float,
        private val thresholdPx: Float,
        private val startedOnGuide: Boolean,
    ) {
        var fired: Kind = Kind.NONE; private set
        var cancelled = false; private set
        val done: Boolean get() = cancelled || fired != Kind.NONE

        /** Movimento (raw): devolve o gesto na PRIMEIRA vez que ele se define; depois sempre NONE. */
        fun move(rawX: Float, rawY: Float): Kind {
            if (done) return Kind.NONE
            val k = classify(rawX - startRawX, rawY - startRawY, thresholdPx, startedOnGuide)
            if (k != Kind.NONE) fired = k
            return k
        }

        /** Soltou o dedo: última chance de disparar (se ainda não disparou). */
        fun up(rawX: Float, rawY: Float): Kind = move(rawX, rawY)

        /** 2º dedo entrou (pinça) ou gesto cancelado: não dispara mais. */
        fun cancel() { cancelled = true }
    }
}
