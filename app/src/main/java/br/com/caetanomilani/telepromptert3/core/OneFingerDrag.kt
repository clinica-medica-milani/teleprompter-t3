package br.com.caetanomilani.telepromptert3.core

import kotlin.math.abs

/**
 * Gesto de 1 dedo que começou FORA da faixa da linha guia (Gravar e prévia de Configurações). Sem Android.
 *
 *  - ARRASTE DIRETO (o dedo passa do touchSlop antes de ~350 ms): os 4 espelhos direcionais idempotentes
 *    da v0.3.1 ([MirrorGesture]: → H normal, ← H ligado, ↓ V normal, ↑ V ligado), em rawX/rawY.
 *  - "CARREGAR O DEDO" (segurar parado ~350 ms, sem sair do touchSlop) e depois arrastar: MOVER TEXTO —
 *    o texto (letreiro) segue fisicamente o dedo na vertical até soltar, limitado a 0..maxOffset
 *    (com espelho V ligado, scaleY = -1, o sentido local inverte). O espelho é cancelado.
 *  - Segurar ~350 ms e soltar sem arrastar: nada (nem toque/Play-Pausa, nem espelho).
 *
 * PENDING → (passou do slop antes do tempo) DIRECT  |  PENDING → (completou o tempo parado) HOLD_SCROLL
 */
class OneFingerDrag(
    private val startRawX: Float,
    private val startRawY: Float,
    private val startTimeMs: Long,
    private val slopPx: Float,
    mirrorThresholdPx: Float,
    /** Espelho vertical ligado (scaleY = -1) no momento do toque. */
    private val mirrorV: Boolean,
    private val holdMs: Long = HOLD_MS,
) {
    enum class Mode { PENDING, DIRECT, HOLD_SCROLL, CANCELLED }

    sealed class Event {
        object None : Event()
        /** Completou ~350 ms parado: vibração leve, selo "Mover texto", cancelar espelho e pausar o Play. */
        object HoldStarted : Event()
        data class ScrollTo(val offset: Float) : Event()
        data class Mirror(val kind: MirrorGesture.Kind) : Event()
    }

    var mode: Mode = Mode.PENDING; private set
    private val mirror = MirrorGesture.Tracker(startRawX, startRawY, mirrorThresholdPx, startedOnGuide = false)
    private var lastRawY = startRawY
    private var baseRawY = startRawY
    private var baseOffset = 0f

    /** O gesto nunca deve virar toque simples (Play/Pausa) ao soltar. */
    val suppressesTap: Boolean get() = mode == Mode.DIRECT || mode == Mode.HOLD_SCROLL

    private fun withinSlop(rawX: Float, rawY: Float) =
        abs(rawX - startRawX) <= slopPx && abs(rawY - startRawY) <= slopPx

    private fun startHold(currentOffset: Float, maxOffset: Float): Event {
        mode = Mode.HOLD_SCROLL
        mirror.cancel()
        baseRawY = lastRawY
        baseOffset = currentOffset.coerceIn(0f, maxOf(0f, maxOffset))
        return Event.HoldStarted
    }

    /** Chamado pelo cronômetro de ~350 ms (e também a cada movimento, caso o cronômetro atrase). */
    fun checkHold(nowMs: Long, currentOffset: Float, maxOffset: Float): Event =
        if (mode == Mode.PENDING && nowMs - startTimeMs >= holdMs) startHold(currentOffset, maxOffset) else Event.None

    /** Movimento do dedo (coordenadas FÍSICAS). */
    fun move(rawX: Float, rawY: Float, nowMs: Long, currentOffset: Float, maxOffset: Float): Event {
        when (mode) {
            Mode.CANCELLED -> return Event.None
            Mode.PENDING -> {
                if (withinSlop(rawX, rawY)) {
                    lastRawY = rawY
                    return checkHold(nowMs, currentOffset, maxOffset)
                }
                // Saiu do slop: se já tinha completado o tempo parado, é "carregar"; senão é arraste direto.
                if (nowMs - startTimeMs >= holdMs) { startHold(currentOffset, maxOffset); return Event.HoldStarted }
                mode = Mode.DIRECT
                return mirror.move(rawX, rawY).toEvent()
            }
            Mode.DIRECT -> return mirror.move(rawX, rawY).toEvent()
            Mode.HOLD_SCROLL -> return Event.ScrollTo(scrollOffset(baseOffset, rawY - baseRawY, mirrorV, maxOffset))
        }
    }

    /** Soltou o dedo: arraste direto ainda pode disparar o espelho; segurar e soltar não faz nada. */
    fun up(rawX: Float, rawY: Float, nowMs: Long): Event = when (mode) {
        Mode.PENDING -> {
            if (nowMs - startTimeMs >= holdMs) { mode = Mode.HOLD_SCROLL; mirror.cancel() } // segurou e soltou: nada
            else if (!withinSlop(rawX, rawY)) mode = Mode.DIRECT
            if (mode == Mode.DIRECT) mirror.up(rawX, rawY).toEvent() else Event.None
        }
        Mode.DIRECT -> mirror.up(rawX, rawY).toEvent()
        else -> Event.None
    }

    /** 2º dedo (pinça) ou cancelamento: para tudo; o texto fica onde está. */
    fun cancel() { mode = Mode.CANCELLED; mirror.cancel() }

    private fun MirrorGesture.Kind.toEvent(): Event = if (this == MirrorGesture.Kind.NONE) Event.None else Event.Mirror(this)

    companion object {
        /** Tempo parado para "carregar o dedo" e mover o texto. */
        const val HOLD_MS = 350L

        /**
         * Mover texto: o texto segue FISICAMENTE o dedo. Sem espelho V, dedo para cima (ΔrawY < 0) avança o
         * texto (offset cresce); com espelho V (scaleY = -1) o sentido local inverte. Limitado a 0..maxOffset.
         */
        fun scrollOffset(baseOffset: Float, dRawY: Float, mirrorV: Boolean, maxOffset: Float): Float =
            (baseOffset + if (mirrorV) dRawY else -dRawY).coerceIn(0f, maxOf(0f, maxOffset))
    }
}
