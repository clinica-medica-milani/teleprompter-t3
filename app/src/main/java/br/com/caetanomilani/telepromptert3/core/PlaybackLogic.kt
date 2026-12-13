package br.com.caetanomilani.telepromptert3.core

/**
 * Regra do Play/Pausa (botão OK do controle ou toque):
 * - parado no INÍCIO do roteiro → contagem regressiva (se ativa) e depois rola;
 * - parado no MEIO do roteiro → volta a rolar NA HORA, sem 3-2-1;
 * - rodando ou durante a contagem → pausa (cancelar a contagem também volta para pausado).
 */
object PlaybackLogic {
    enum class State { PAUSED, COUNTING, PLAYING }
    enum class Next { START_COUNTDOWN, START_NOW, PAUSE }

    /** Tolerância (px) para considerar "no início do roteiro". */
    const val START_EPS_PX = 1f

    fun isAtStart(offset: Float): Boolean = offset <= START_EPS_PX

    /** Ao dar Play no fim do texto, recomeça do início. */
    fun startOffset(offset: Float, maxOffset: Float): Float =
        if (maxOffset > 0f && offset >= maxOffset) 0f else offset

    fun onPlayPause(state: State, offset: Float, countdownSec: Int): Next = when (state) {
        State.PLAYING, State.COUNTING -> Next.PAUSE
        State.PAUSED -> if (countdownSec > 0 && isAtStart(offset)) Next.START_COUNTDOWN else Next.START_NOW
    }
}
