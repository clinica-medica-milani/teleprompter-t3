package br.com.caetanomilani.telepromptert3.core

/**
 * Máquina de estado pura do arraste da linha guia com 1 dedo (sem Android).
 *
 * IDLE → (toque na faixa da guia) GRABBED → (passou o touchSlop) DRAGGING → (soltou/cancelou) IDLE.
 * Em DRAGGING, TODO movimento atualiza a posição até soltar (correção da v0.3.2: antes a guia andava 1 quadro e congelava).
 * A guia segue o deslocamento do dedo desde o toque (sem pulo ao encostar a ±32 dp dela).
 * As coordenadas Y são as LOCAIS da View de texto — as mesmas em que a guia é desenhada — então com o
 * espelho vertical (scaleY = -1) o Android já entrega o Y invertido e a guia acompanha o dedo na tela.
 */
class GuideDrag(private val grabPx: Float, private val slopPx: Float) {

    enum class State { IDLE, GRABBED, DRAGGING }

    var state: State = State.IDLE; private set
    /** Posição atual (%) durante o arraste. */
    var pct: Int = GuideMath.MIN_PCT; private set
    private var downY = 0f
    private var startGuideY = 0f

    val isGrabbed: Boolean get() = state != State.IDLE
    val isDragging: Boolean get() = state == State.DRAGGING

    /** Dedo encostou. Devolve true se pegou a guia (o gesto passa a ser dela). */
    fun down(y: Float, guideY: Float, guidePct: Int, guideOn: Boolean, height: Float): Boolean {
        state = if (guideOn && height > 0f && GuideMath.isNearGuide(y, guideY, grabPx)) State.GRABBED else State.IDLE
        downY = y; startGuideY = guideY; pct = GuideMath.clampPct(guidePct)
        return state == State.GRABBED
    }

    /**
     * Movimento do dedo. Devolve a nova porcentagem quando ela MUDA durante o arraste; null caso contrário
     * (ainda abaixo do touchSlop, sem mudança, ou o gesto não é da guia).
     */
    fun move(y: Float, height: Float): Int? {
        if (state == State.IDLE) return null
        if (state == State.GRABBED) {
            if (!GuideMath.isDrag(y - downY, slopPx)) return null
            state = State.DRAGGING
        }
        val p = GuideMath.pctFromY(startGuideY + (y - downY), height)
        if (p == pct) return null
        pct = p
        return p
    }

    /** Soltou o dedo (ou entrou um 2º dedo / cancelou). Devolve a posição final a salvar se houve arraste. */
    fun finish(): Int? {
        val wasDragging = state == State.DRAGGING
        state = State.IDLE
        return if (wasDragging) pct else null
    }
}
