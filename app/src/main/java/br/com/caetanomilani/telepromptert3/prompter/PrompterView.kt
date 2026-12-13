package br.com.caetanomilani.telepromptert3.prompter

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import br.com.caetanomilani.telepromptert3.core.GuideDrag
import br.com.caetanomilani.telepromptert3.core.GuideMath
import br.com.caetanomilani.telepromptert3.core.MirrorGesture
import br.com.caetanomilani.telepromptert3.core.OneFingerDrag
import br.com.caetanomilani.telepromptert3.core.PinchMath
import br.com.caetanomilani.telepromptert3.core.PlaybackLogic
import br.com.caetanomilani.telepromptert3.core.TakeNav
import br.com.caetanomilani.telepromptert3.core.SpeedMath
import br.com.caetanomilani.telepromptert3.core.RoteiroFormato
import br.com.caetanomilani.telepromptert3.core.ZoneBrightness
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * Tela do texto rolante. Mede o texto uma única vez (StaticLayout) e só redesenha a cada quadro,
 * rolando pelo tempo real decorrido (Choreographer) — liso em 120 Hz e mesma velocidade em 60 Hz.
 * O espelhamento é feito na GPU pela Activity (scaleX/scaleY desta View).
 */
class PrompterView(context: Context) : View(context), Choreographer.FrameCallback {

    interface Listener {
        fun onActiveChanged(active: Boolean)
        fun onReachedEnd()
        fun onTap()
        /** Linha guia sendo arrastada com o dedo (porcentagem já limitada 5–95%). */
        fun onGuideDragging(pct: Int)
        /** Soltou o dedo depois de arrastar a linha guia. */
        fun onGuideDragged(pct: Int)
        /** Pinça vertical (2 dedos) mudou a letra (já limitada 24–96 sp). */
        fun onPinchFont(sp: Int)
        /** Pinça horizontal (2 dedos) mudou a margem lateral (já limitada 0–35%). */
        fun onPinchMargin(pct: Int)
        /** Soltou os dedos depois de uma pinça que travou num eixo (salvar como padrão). */
        fun onPinchEnd(axis: PinchMath.Axis)
        /** Gesto direcional de espelho (1 dedo, fora da linha guia): define o estado, não alterna. */
        fun onMirrorGesture(kind: MirrorGesture.Kind)
        /** Segurou ~350 ms parado fora da guia: modo "Mover texto" (pausar o Play e mostrar o selo). */
        fun onManualScrollStart()
    }

    var listener: Listener? = null
    private val dm = resources.displayMetrics
    private val density = dm.density
    private val choreographer = Choreographer.getInstance()

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
        textSize = 150f * density
    }
    private val countRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FFFFFF; style = Paint.Style.STROKE; strokeWidth = 4f * density
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x38FFFFFF; strokeWidth = 1.5f * density }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFD54F.toInt(); style = Paint.Style.FILL }
    private val hudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD91C1C1C.toInt() }
    private val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEDEDED.toInt(); textAlign = Paint.Align.CENTER; textSize = 16f * density; typeface = Typeface.DEFAULT_BOLD
    }
    private val progressPaint = Paint().apply { color = 0x40FFFFFF }
    /** Máscara de brilho por faixa (em coordenadas de TELA, fixa na linha guia). Recriada só quando mudam altura/guia/letra/brilhos. */
    private val zoneMaskPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private var zoneKey = ""
    private var zoneActive = ZoneBrightness.ACTIVE_DEFAULT
    private var zoneUpcoming = ZoneBrightness.UPCOMING_DEFAULT
    private var zoneRead = ZoneBrightness.READ_DEFAULT
    private val markerPath = Path()
    private val hudRect = RectF()

    private var rawText = ""
    private var spanned: CharSequence = ""
    private var layout: StaticLayout? = null
    private var fontSp = 48
    private var marginPct = 10
    private var guideOn = true
    private var guidePct = 35
    private var speedLevel = 30
    private var offsetPx = 0f
    /**
     * Âncora da posição para re-medições (troca Gravar ↔ prévia, letra, margem): caractere do início da linha
     * + fração dentro da linha. Só é recalculada se o texto se moveu desde a última re-medição, então idas e
     * voltas não acumulam erro e, com a mesma largura/letra, a posição (offsetPx) volta exatamente igual.
     */
    private var anchorChar = 0
    private var anchorFrac = 0f
    private var anchorOffset = Float.NaN

    var isPlaying = false; private set
    private var counting = false
    private var countdownEndNanos = 0L
    private var lastFrameNanos = 0L
    private var frameScheduled = false
    private var hudText: String? = null
    private var hudUntilMs = 0L
    /** Topo do selo (dp). Ele é CENTRALIZADO na horizontal: com ou sem espelho H nunca encosta nos botões dos cantos. */
    private var hudTopDp = 76f

    /** Início (caractere) de cada linha TAKE/CORTE/CENA/BLOCO e o topo Y real dela no StaticLayout. */
    private var markerStarts: List<Int> = emptyList()
    private var takeTops: List<Float> = emptyList()

    // Arraste da linha guia com o dedo
    private val touchSlop = max(ViewConfiguration.get(context).scaledTouchSlop.toFloat(), GuideMath.SLOP_DP * density)
    private var downX = 0f
    private var downY = 0f
    /** Arraste da linha guia (máquina de estado pura em core/GuideDrag). */
    private val guideDrag = GuideDrag(GuideMath.GRAB_DP * density, touchSlop)
    /** Pinça em andamento (2 dedos) e "gesto consumido": nada vira toque até todos os dedos saírem. */
    private var pinch: PinchMath.Session? = null
    private var gestureConsumed = false
    /** 1 dedo fora da guia (coordenadas FÍSICAS): arraste direto = 4 espelhos · segurar ~350 ms + arrastar = mover texto. */
    private var oneFinger: OneFingerDrag? = null
    private val holdRunnable = Runnable { handleDrag(oneFinger?.checkHold(SystemClock.uptimeMillis(), offsetPx, maxOffset())) }

    val isActive: Boolean get() = isPlaying || counting
    val progress: Float get() = SpeedMath.progress(offsetPx, maxOffset())

    init {
        isClickable = true
        // Nunca recebe foco de teclado/controle: o controle é tratado só na Activity.
        isFocusable = false
        setBackgroundColor(Color.BLACK); keepScreenOn = true
    }

    // ---------------- Configuração ----------------

    fun setScript(text: String) {
        // v0.4.0: formato novo (STORY / PRÉ-VÍDEO / VÍDEO / PÓS-VÍDEO, CORTE, takes "//") ou antigo — ver core/RoteiroFormato.
        val r = RoteiroFormato.ler(text)
        rawText = r.texto
        val s = SpannableString(rawText)
        fun span(t: RoteiroFormato.Trecho, what: Any) = s.setSpan(what, t.inicio, t.fim, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        for (t in r.trechos) {
            if (t.fim <= t.inicio || t.fim > rawText.length) continue
            when (t.tipo) {
                RoteiroFormato.Tipo.MARCADOR_ANTIGO -> { span(t, ForegroundColorSpan(0xFFFFD54F.toInt())); span(t, StyleSpan(Typeface.BOLD)) }
                // Cabeçalho de seção: discreto (menor, âmbar apagado).
                RoteiroFormato.Tipo.SECAO -> { span(t, ForegroundColorSpan(0xFFC9A93A.toInt())); span(t, StyleSpan(Typeface.BOLD)); span(t, RelativeSizeSpan(0.55f)) }
                // CORTE: separador bem visível, centralizado.
                RoteiroFormato.Tipo.CORTE -> {
                    span(t, ForegroundColorSpan(0xFFFF8A65.toInt())); span(t, StyleSpan(Typeface.BOLD)); span(t, RelativeSizeSpan(0.6f))
                    // Parágrafo precisa terminar logo após a quebra de linha (ou no fim do texto).
                    val fimPar = if (t.fim < rawText.length && rawText[t.fim] == '\n') t.fim + 1 else t.fim
                    s.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), t.inicio, fimPar, Spanned.SPAN_PARAGRAPH)
                }
                // Rótulo "Take N" no lugar do "//": pequeno e cinza.
                RoteiroFormato.Tipo.TAKE -> { span(t, ForegroundColorSpan(0xFF9E9E9E.toInt())); span(t, RelativeSizeSpan(0.5f)) }
                RoteiroFormato.Tipo.VAZIO -> { span(t, ForegroundColorSpan(0xFF707070.toInt())); span(t, RelativeSizeSpan(0.6f)) }
            }
        }
        spanned = s
        markerStarts = r.inicios
        offsetPx = 0f
        rebuild(keepPosition = false)
    }

    fun setFontSp(sp: Int) { if (sp != fontSp) { fontSp = sp; rebuild(true) } }
    fun setMarginPct(p: Int) { if (p != marginPct) { marginPct = p; rebuild(true) } }
    fun setGuide(on: Boolean, pct: Int) { guideOn = on; guidePct = pct; invalidate() }
    fun setSpeedLevel(level: Int) { speedLevel = level }
    fun setZones(active: Int, upcoming: Int, read: Int) {
        if (active != zoneActive || upcoming != zoneUpcoming || read != zoneRead) {
            zoneActive = active; zoneUpcoming = upcoming; zoneRead = read; invalidate()
        }
    }
    val speed: Int get() = speedLevel
    val guidePercent: Int get() = guidePct
    fun setHudTopDp(dp: Float) { if (dp != hudTopDp) { hudTopDp = dp; invalidate() } }

    private fun lineHeightPx(): Float = textPaint.fontSpacing * 1.18f

    /** Atualiza o shader da máscara apenas quando algo relevante mudou (nunca por quadro de rolagem). */
    private fun ensureZoneShader(gy: Float) {
        val lh = lineHeightPx()
        val key = "" + height + "|" + gy + "|" + lh + "|" + zoneActive + "|" + zoneUpcoming + "|" + zoneRead
        if (key == zoneKey) return
        zoneKey = key
        val (pos, alphas) = ZoneBrightness.gradientStops(height.toFloat(), gy, lh, zoneActive, zoneUpcoming, zoneRead)
        val colors = IntArray(alphas.size) { Color.argb(alphas[it], 255, 255, 255) }
        zoneMaskPaint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), colors, pos, Shader.TileMode.CLAMP)
    }

    private fun marginPx(): Float = width * marginPct / 100f
    private fun guideY(): Float = height * guidePct / 100f
    private fun maxOffset(): Float = (layout?.height ?: 0).toFloat()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild(keepPosition = true)
    }

    /** Recria a medição do texto — só quando muda texto, letra, margem ou tamanho da tela. */
    private fun rebuild(keepPosition: Boolean) {
        val old = layout
        if (!keepPosition) { anchorChar = 0; anchorFrac = 0f }
        else if (old != null && old.lineCount > 0 && offsetPx != anchorOffset) {
            val line = old.getLineForVertical(offsetPx.toInt())
            val top = old.getLineTop(line).toFloat()
            val h = (old.getLineBottom(line) - old.getLineTop(line)).toFloat()
            anchorChar = old.getLineStart(line)
            anchorFrac = if (h > 0f) (offsetPx - top) / h else 0f
        }
        val w = (width - 2 * marginPx()).toInt()
        if (w <= 0) { layout = null; takeTops = emptyList(); invalidate(); return }
        textPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSp.toFloat(), dm)
        val l = StaticLayout.Builder.obtain(spanned, 0, spanned.length, textPaint, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(false)
            .build()
        layout = l
        takeTops = markerStarts.filter { it <= spanned.length }.map { l.getLineTop(l.getLineForOffset(it)).toFloat() }
        offsetPx = if (keepPosition && l.lineCount > 0) {
            val line = l.getLineForOffset(anchorChar.coerceAtMost(spanned.length))
            l.getLineTop(line) + anchorFrac * (l.getLineBottom(line) - l.getLineTop(line))
        } else 0f
        offsetPx = offsetPx.coerceIn(0f, maxOffset())
        anchorOffset = offsetPx
        invalidate()
    }

    // ---------------- Controle ----------------

    private fun state(): PlaybackLogic.State = when {
        counting -> PlaybackLogic.State.COUNTING
        isPlaying -> PlaybackLogic.State.PLAYING
        else -> PlaybackLogic.State.PAUSED
    }

    /**
     * Play/Pausa único (OK do controle, toque, botão de prévia). A contagem 3-2-1 só acontece
     * quando o texto está no INÍCIO do roteiro; retomar no meio volta a rolar na hora.
     */
    fun playPause(countdownSec: Int): PlaybackLogic.Next {
        val st = state()
        if (st == PlaybackLogic.State.PAUSED) offsetPx = PlaybackLogic.startOffset(offsetPx, maxOffset())
        val next = PlaybackLogic.onPlayPause(st, offsetPx, countdownSec)
        when (next) {
            PlaybackLogic.Next.PAUSE -> pause()
            PlaybackLogic.Next.START_COUNTDOWN -> start(countdownSec)
            PlaybackLogic.Next.START_NOW -> start(0)
        }
        return next
    }

    /** Começa a rolar (respeitando a regra da contagem só no início). */
    fun play(countdownSec: Int) { if (!isActive) playPause(countdownSec) }

    private fun start(countdownSec: Int) {
        if (isActive) return
        if (countdownSec > 0) {
            counting = true
            countdownEndNanos = System.nanoTime() + countdownSec * 1_000_000_000L
        } else {
            isPlaying = true
        }
        lastFrameNanos = 0L
        listener?.onActiveChanged(true)
        schedule()
    }

    fun pause() {
        if (!isActive) return
        isPlaying = false; counting = false; lastFrameNanos = 0L
        listener?.onActiveChanged(false)
        invalidate()
    }

    fun restart() { pause(); offsetPx = 0f; invalidate() }

    /** true se o texto está no início do roteiro (o próximo Play faz 3-2-1, se ativo). */
    val isAtStart: Boolean get() = PlaybackLogic.isAtStart(offsetPx)

    /** Pausa e coloca o início do take atual (ou anterior, se já estiver nele) exatamente na linha guia. */
    fun goToTakeStart() {
        pause()
        offsetPx = TakeNav.takeStartTarget(takeTops, offsetPx, TakeNav.NEAR_DP * density).coerceIn(0f, maxOffset())
        invalidate()
    }

    fun jumpDp(dp: Float) { offsetPx = SpeedMath.jump(offsetPx, dp * density, maxOffset()); invalidate() }

    fun showHud(text: String, durationMs: Long = 1000) {
        hudText = text; hudUntilMs = SystemClock.uptimeMillis() + durationMs
        invalidate(); schedule()
    }

    private fun schedule() {
        if (!frameScheduled) { frameScheduled = true; choreographer.postFrameCallback(this) }
    }

    override fun doFrame(frameTimeNanos: Long) {
        frameScheduled = false
        var again = false
        if (counting) {
            if (frameTimeNanos >= countdownEndNanos) {
                counting = false; isPlaying = true; lastFrameNanos = frameTimeNanos
            }
            again = true
        } else if (isPlaying) {
            val dt = if (lastFrameNanos == 0L) 0f else (frameTimeNanos - lastFrameNanos) / 1_000_000_000f
            lastFrameNanos = frameTimeNanos
            offsetPx = SpeedMath.advance(offsetPx, SpeedMath.pxPerSecond(speedLevel, density), dt, maxOffset())
            if (offsetPx >= maxOffset()) {
                isPlaying = false
                listener?.onActiveChanged(false)
                listener?.onReachedEnd()
            } else again = true
        }
        if (hudText != null) {
            if (SystemClock.uptimeMillis() >= hudUntilMs) hudText = null else again = true
        }
        invalidate()
        if (again) schedule()
    }

    override fun onDetachedFromWindow() {
        choreographer.removeFrameCallback(this); frameScheduled = false
        super.onDetachedFromWindow()
    }

    // ---------------- Desenho ----------------

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val gy = guideY()
        layout?.let {
            val zoned = !ZoneBrightness.isNeutral(zoneActive, zoneUpcoming, zoneRead) && height > 0
            val layer = if (zoned) canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null) else -1
            canvas.save()
            canvas.translate(marginPx(), gy - offsetPx)
            it.draw(canvas)
            canvas.restore()
            if (zoned) {
                // Máscara desenhada DEPOIS de desfazer o translate: fica presa à tela/linha guia, não ao texto.
                // O espelho H/V é aplicado na View inteira (scaleX/scaleY), então a faixa e a guia viram juntas.
                ensureZoneShader(gy)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), zoneMaskPaint)
                canvas.restoreToCount(layer)
            }
        }
        if (guideOn) {
            canvas.drawLine(0f, gy, width.toFloat(), gy, guidePaint)
            val s = 14f * density
            markerPath.reset()
            markerPath.moveTo(0f, gy - s); markerPath.lineTo(s * 1.3f, gy); markerPath.lineTo(0f, gy + s); markerPath.close()
            markerPath.moveTo(width.toFloat(), gy - s); markerPath.lineTo(width - s * 1.3f, gy); markerPath.lineTo(width.toFloat(), gy + s); markerPath.close()
            canvas.drawPath(markerPath, markerPaint)
        }
        val max = maxOffset()
        if (max > 0f) canvas.drawRect(0f, height - 3f * density, width * (offsetPx / max), height.toFloat(), progressPaint)
        if (counting) {
            val remaining = max(1, ceil((countdownEndNanos - System.nanoTime()) / 1_000_000_000.0).toInt())
            val cx = width / 2f; val cy = height / 2f
            canvas.drawColor(0xB3000000.toInt())
            canvas.drawCircle(cx, cy, 110f * density, countRing)
            canvas.drawText(remaining.toString(), cx, cy - (countPaint.descent() + countPaint.ascent()) / 2f, countPaint)
        }
        hudText?.let { t ->
            // Selo compacto centralizado no topo, abaixo da linha dos botões ⚙/Sair; desenhado DENTRO da View (espelhado com o texto).
            val tw = hudPaint.measureText(t)
            val padX = 12f * density
            val padY = 8f * density
            val top = hudTopDp * density
            val w = tw + 2 * padX
            val left = (width - w) / 2f
            hudRect.set(left, top, left + w, top + hudPaint.textSize + 2 * padY)
            canvas.drawRoundRect(hudRect, 10f * density, 10f * density, hudBg)
            canvas.drawText(t, hudRect.centerX(), hudRect.centerY() - (hudPaint.descent() + hudPaint.ascent()) / 2f, hudPaint)
        }
    }

    private fun spanX(e: MotionEvent): Float = abs(e.getX(0) - e.getX(1))
    private fun spanY(e: MotionEvent): Float = abs(e.getY(0) - e.getY(1))

    private fun startPinch(e: MotionEvent) {
        // Um arraste da linha guia em andamento termina (e é salvo) antes da pinça começar.
        guideDrag.finish()?.let { listener?.onGuideDragged(it) }
        gestureConsumed = true
        oneFinger?.cancel(); removeCallbacks(holdRunnable) // 2º dedo: espelho/mover texto param aqui (o texto fica onde está)
        pinch = PinchMath.Session(
            fontSp, marginPct, spanX(e), spanY(e),
            lockPx = PinchMath.LOCK_DP * density,
            pxPerSp = PinchMath.DP_PER_SP * density,
            pxPerPct = PinchMath.DP_PER_MARGIN_PCT * density,
        )
    }

    private fun endPinch() {
        val p = pinch ?: return
        pinch = null
        if (p.axis != PinchMath.Axis.NONE) listener?.onPinchEnd(p.axis)
    }

    private fun handleDrag(e: OneFingerDrag.Event?) {
        when (e) {
            null, OneFingerDrag.Event.None -> Unit
            OneFingerDrag.Event.HoldStarted -> {
                gestureConsumed = true
                removeCallbacks(holdRunnable)
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) // "carregou" o dedo
                listener?.onManualScrollStart()
            }
            is OneFingerDrag.Event.ScrollTo -> {
                gestureConsumed = true
                if (e.offset != offsetPx) { offsetPx = e.offset; invalidate() }
            }
            is OneFingerDrag.Event.Mirror -> {
                gestureConsumed = true // virou gesto de espelho: nunca conta como toque
                listener?.onMirrorGesture(e.kind)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // event.x/y são LOCAIS da View: o Android aplica a inversa de scaleX/scaleY (espelho) ao despachar,
        // então batem com o desenho da guia. Para o espelho por gesto usa-se rawX/rawY (tela física).
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                gestureConsumed = false; pinch = null
                val onGuide = guideDrag.down(event.y, guideY(), guidePct, guideOn, height.toFloat())
                // Espelho: medido em rawX/rawY (físico); se começou na faixa da guia, nunca dispara.
                // Fora da faixa da guia: trava de eixo em rawX/rawY (vertical = rolar texto, horizontal = Espelho H).
                removeCallbacks(holdRunnable)
                oneFinger = if (onGuide) null else OneFingerDrag(
                    event.rawX, event.rawY, event.eventTime, touchSlop, MirrorGesture.THRESHOLD_DP * density, mirrorV = scaleY < 0f,
                )
                if (oneFinger != null) postDelayed(holdRunnable, OneFingerDrag.HOLD_MS)
                // Pede ao pai (Compose) para não roubar o gesto: arraste e pinça são desta View.
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2 && pinch == null) startPinch(event)
            }
            MotionEvent.ACTION_MOVE -> {
                val p = pinch
                if (p != null) {
                    if (event.pointerCount >= 2 && p.update(spanX(event), spanY(event))) {
                        when (p.axis) {
                            PinchMath.Axis.VERTICAL -> listener?.onPinchFont(p.font)
                            PinchMath.Axis.HORIZONTAL -> listener?.onPinchMargin(p.margin)
                            PinchMath.Axis.NONE -> Unit
                        }
                    }
                } else if (guideDrag.isGrabbed) {
                    // O gesto é da guia: cada MOVE atualiza até soltar (não depende de gestureConsumed).
                    val pct = guideDrag.move(event.y, height.toFloat())
                    if (guideDrag.isDragging) gestureConsumed = true
                    if (pct != null) { guidePct = pct; invalidate(); listener?.onGuideDragging(pct) }
                } else {
                    if (!gestureConsumed && (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop)) {
                        gestureConsumed = true // arraste comum: não vira toque
                    }
                    val f = oneFinger
                    handleDrag(f?.move(event.rawX, event.rawY, event.eventTime, offsetPx, maxOffset()))
                    if (f != null && f.mode != OneFingerDrag.Mode.PENDING) removeCallbacks(holdRunnable)
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // Saiu um dos dedos: a pinça termina aqui (o gesto continua consumido até o último dedo sair).
                if (event.pointerCount <= 2) endPinch()
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(holdRunnable)
                val f = oneFinger
                if (pinch == null && !guideDrag.isGrabbed && f != null) {
                    handleDrag(f.up(event.rawX, event.rawY, event.eventTime))
                    if (f.suppressesTap) gestureConsumed = true // segurou e soltou: sem Play/Pausa
                }
                oneFinger = null
                endPinch()
                val dragged = guideDrag.finish()
                if (dragged != null) listener?.onGuideDragged(dragged)
                else if (!gestureConsumed && abs(event.x - downX) <= touchSlop && abs(event.y - downY) <= touchSlop) { performClick(); listener?.onTap() }
                gestureConsumed = false
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(holdRunnable); oneFinger?.cancel(); oneFinger = null
                endPinch()
                guideDrag.finish()?.let { listener?.onGuideDragged(it) }
                gestureConsumed = false
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
