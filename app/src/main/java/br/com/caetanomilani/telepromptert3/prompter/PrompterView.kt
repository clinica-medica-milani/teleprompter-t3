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
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import br.com.caetanomilani.telepromptert3.core.SpeedMath
import br.com.caetanomilani.telepromptert3.core.TakeParser
import br.com.caetanomilani.telepromptert3.core.ZoneBrightness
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
        color = 0xFFEDEDED.toInt(); textAlign = Paint.Align.CENTER; textSize = 18f * density; typeface = Typeface.DEFAULT_BOLD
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

    var isPlaying = false; private set
    private var counting = false
    private var countdownEndNanos = 0L
    private var lastFrameNanos = 0L
    private var frameScheduled = false
    private var hudText: String? = null
    private var hudUntilMs = 0L

    val isActive: Boolean get() = isPlaying || counting
    val progress: Float get() = SpeedMath.progress(offsetPx, maxOffset())

    init { isClickable = true; setBackgroundColor(Color.BLACK); keepScreenOn = true }

    // ---------------- Configuração ----------------

    fun setScript(text: String) {
        rawText = TakeParser.normalize(text)
        val s = SpannableString(rawText)
        for (r in TakeParser.markerLineRanges(rawText)) {
            s.setSpan(ForegroundColorSpan(0xFFFFD54F.toInt()), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(StyleSpan(Typeface.BOLD), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        spanned = s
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
        val charPos = if (keepPosition && old != null && old.lineCount > 0)
            old.getLineStart(old.getLineForVertical(offsetPx.toInt())) else 0
        val w = (width - 2 * marginPx()).toInt()
        if (w <= 0) { layout = null; invalidate(); return }
        textPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSp.toFloat(), dm)
        val l = StaticLayout.Builder.obtain(spanned, 0, spanned.length, textPaint, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(false)
            .build()
        layout = l
        offsetPx = if (keepPosition && l.lineCount > 0) l.getLineTop(l.getLineForOffset(charPos.coerceAtMost(spanned.length))).toFloat()
        else 0f
        offsetPx = offsetPx.coerceIn(0f, maxOffset())
        invalidate()
    }

    // ---------------- Controle ----------------

    fun play(countdownSec: Int) {
        if (isActive) return
        if (offsetPx >= maxOffset() && maxOffset() > 0f) offsetPx = 0f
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

    fun jumpDp(dp: Float) { offsetPx = SpeedMath.jump(offsetPx, dp * density, maxOffset()); invalidate() }

    fun showHud(text: String, durationMs: Long = 1200) {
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
            val tw = hudPaint.measureText(t)
            val pad = 14f * density
            val top = 18f * density
            hudRect.set(width / 2f - tw / 2f - pad, top, width / 2f + tw / 2f + pad, top + hudPaint.textSize + pad * 1.4f)
            canvas.drawRoundRect(hudRect, 12f * density, 12f * density, hudBg)
            canvas.drawText(t, width / 2f, hudRect.centerY() - (hudPaint.descent() + hudPaint.ascent()) / 2f, hudPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) { performClick(); listener?.onTap() }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
