package br.com.caetanomilani.telepromptert3.prompter

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.ViewGroup
import android.widget.FrameLayout
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import br.com.caetanomilani.telepromptert3.CalibrationActivity
import br.com.caetanomilani.telepromptert3.controller.AxisTracker
import br.com.caetanomilani.telepromptert3.controller.Axes
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.PrompterAction
import br.com.caetanomilani.telepromptert3.core.ConfigRoteiro
import br.com.caetanomilani.telepromptert3.core.GuideMath
import br.com.caetanomilani.telepromptert3.core.MirrorGesture
import br.com.caetanomilani.telepromptert3.core.PinchMath
import br.com.caetanomilani.telepromptert3.core.ScreenNav
import br.com.caetanomilani.telepromptert3.core.SplitMath
import br.com.caetanomilani.telepromptert3.core.PlaybackLogic
import br.com.caetanomilani.telepromptert3.core.RestartGesture
import br.com.caetanomilani.telepromptert3.core.SpeedControl
import br.com.caetanomilani.telepromptert3.core.ZoneBrightness
import br.com.caetanomilani.telepromptert3.data.OrientationMode
import br.com.caetanomilani.telepromptert3.data.Prefs
import br.com.caetanomilani.telepromptert3.data.PrompterSettings
import br.com.caetanomilani.telepromptert3.data.ScriptStore
import br.com.caetanomilani.telepromptert3.painel.Painel
import br.com.caetanomilani.telepromptert3.painel.PainelCacheStore
import br.com.caetanomilani.telepromptert3.ui.UpdateWarning
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.ChoiceRow
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.GuideOverlay
import br.com.caetanomilani.telepromptert3.ui.HelpButton
import br.com.caetanomilani.telepromptert3.ui.T3Theme

class PrompterActivity : ComponentActivity(), PrompterView.Listener {

    companion object {
        const val EXTRA_SCRIPT_ID = "scriptId"
        /** "record" = tela limpa de gravação · "settings" = ajustes + prévia ao vivo. */
        const val EXTRA_MODE = "mode"
        const val MODE_RECORD = "record"
        const val MODE_SETTINGS = "settings"
        /** Abre as Configurações da configuração PADRÃO (sem roteiro; prévia com texto de exemplo). */
        const val EXTRA_DEFAULTS = "defaults"
        const val JUMP_DP = 120f
        const val REPEAT_FIRST_MS = 350L
        const val REPEAT_MS = 180L
        /** Selo de ~1 s: centralizado no topo, ABAIXO da linha dos botões ⚙ / Sair em Gravar. */
        const val HUD_TOP_RECORD_DP = 76f
        const val HUD_TOP_SETTINGS_DP = 12f
    }

    private lateinit var prefs: Prefs
    /** Configuração PADRÃO x ajuste deste roteiro (v0.4.0, ver core/ConfigRoteiro). */
    private lateinit var cfg: ConfigRoteiro
    /** Id do roteiro cujas configurações são editadas aqui; null = editando a configuração PADRÃO. */
    private var cfgId: String? = null
    private var defaultsMode = false
    /** Este roteiro já tem configuração própria (não segue mais o padrão)? */
    private var adjusted by mutableStateOf(false)
    private lateinit var prompter: PrompterView
    private var bindings = BindingMap.defaults()
    private var settings by mutableStateOf(PrompterSettings())
    /** Gravar ↔ Configurações na MESMA Activity (roteiro e posição preservados) e de onde veio. */
    private var nav by mutableStateOf(ScreenNav.initial(openSettings = false))
    private val recordMode: Boolean get() = nav.screen == ScreenNav.Screen.RECORD
    private var active by mutableStateOf(false)
    private var title by mutableStateOf("")
    /** Roteiro do Painel cuja cópia está velha (o Painel tem versão nova): mostra o aviso piscando. */
    private var outdated by mutableStateOf(false)
    /** Altura (ou largura, deitado) da prévia ao vivo na tela de Configurações: 30–70%, padrão 60%. */
    private var splitPct by mutableStateOf(SplitMath.DEFAULT_PCT)
    /** Guia (?) aberto por cima das Configurações: o texto fica pausado e o controle é ignorado. */
    private var guideOpen by mutableStateOf(false)

    // Botão B: toque curto = início do take · segurar / toque duplo = início do roteiro
    private val restartGesture = RestartGesture()
    private var restartSource: String? = null
    private val restartLongRunnable = Runnable {
        applyRestart(restartGesture.checkLong(SystemClock.uptimeMillis()))
    }

    private val handler = Handler(Looper.getMainLooper())
    private val axisTracker = AxisTracker()
    private var repeatAction: PrompterAction? = null
    private var repeatSource: String? = null
    private val repeatRunnable = object : Runnable {
        override fun run() {
            val a = repeatAction ?: return
            perform(a)
            handler.postDelayed(this, REPEAT_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        cfg = prefs.configs()
        defaultsMode = intent.getBooleanExtra(EXTRA_DEFAULTS, false)
        cfgId = if (defaultsMode) null else intent.getStringExtra(EXTRA_SCRIPT_ID)
        settings = cfg.efetiva(cfgId)
        adjusted = cfg.ajustado(cfgId)
        bindings = prefs.loadBindings()
        nav = ScreenNav.initial(openSettings = defaultsMode || intent.getStringExtra(EXTRA_MODE) == MODE_SETTINGS)

        keepScreenOn()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.setBackgroundDrawable(ColorDrawable(AColor.BLACK))
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val (scriptTitle, scriptBody) =
            if (defaultsMode) "Configuração PADRÃO (texto de exemplo)" to ScriptStore.SAMPLE_BODY
            else loadScript(intent.getStringExtra(EXTRA_SCRIPT_ID))
        title = scriptTitle
        splitPct = prefs.loadPreviewSplit()
        prompter = PrompterView(this).apply {
            listener = this@PrompterActivity
            keepScreenOn = true
            setScript(scriptBody)
        }
        prompter.setHudTopDp(if (recordMode) HUD_TOP_RECORD_DP else HUD_TOP_SETTINGS_DP)
        applySettings(settings)
        setContent { T3Theme { Screen() } }
        hideSystemBars()
        hideMousePointer()
    }

    /** Texto avulso (scripts.json) ou roteiro do painel guardado no cache offline ("painel:<fileId>"). */
    private fun loadScript(id: String?): Pair<String, String> {
        val missing = "Texto não encontrado. Volte à biblioteca e escolha um texto."
        if (id == null) return "Texto" to missing
        if (id.startsWith(PainelCacheStore.ID_PREFIX)) {
            val fileId = id.removePrefix(PainelCacheStore.ID_PREFIX)
            val store = Painel.cacheStore(this)
            val meta = store.get(fileId)
            val body = store.readText(fileId)
            outdated = meta?.desatualizado == true
            return (meta?.linha ?: "Roteiro do painel") to (body ?: missing)
        }
        val sc = ScriptStore(this).get(id)
        return (sc?.title ?: "Texto") to (sc?.body ?: missing)
    }

    override fun onResume() {
        super.onResume()
        bindings = prefs.loadBindings()
        keepScreenOn()
        applyBrightness(settings)
        hideSystemBars()
        hideMousePointer()
    }

    override fun onPause() {
        stopRepeat()
        cancelRestartPress()
        prompter.pause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideSystemBars()
    }

    /**
     * Tela SEMPRE acesa enquanto esta tela estiver aberta — em espera, pausada ou rodando.
     * Nunca é removida ao pausar; só em [exitScreen] (botão Sair).
     */
    private fun keepScreenOn() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.keepScreenOn = true
        if (::prompter.isInitialized) prompter.keepScreenOn = true
    }

    private fun exitScreen() {
        prompter.pause()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.keepScreenOn = false
        prompter.keepScreenOn = false
        finish()
    }

    private fun hideSystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun hideMousePointer() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val icon = PointerIcon.getSystemIcon(this, PointerIcon.TYPE_NULL)
            window.decorView.pointerIcon = icon
            if (::prompter.isInitialized) prompter.pointerIcon = icon
        }
    }

    // ---------------- Ajustes ----------------

    private fun update(block: (PrompterSettings) -> PrompterSettings) {
        val s = block(settings).sanitized()
        settings = s
        applySettings(s)
        cfg.salvar(cfgId, s) // roteiro: passa a ter configuração própria · padrão: muda só os não ajustados
        if (cfgId != null) adjusted = true
    }

    private fun applySettings(s: PrompterSettings) {
        prompter.setFontSp(s.fontSp)
        prompter.setMarginPct(s.marginPct)
        prompter.setSpeedLevel(s.speed)
        prompter.setGuide(s.guideOn, s.guidePct)
        prompter.setZones(s.zoneActive, s.zoneUpcoming, s.zoneRead)
        prompter.scaleX = if (s.mirrorH) -1f else 1f
        prompter.scaleY = if (s.mirrorV) -1f else 1f
        applyBrightness(s)
        applyOrientation()
    }

    /** Brilho fixo salvo aplicado na janela (igual em pausa e rodando). Reforça também a flag de tela acesa. */
    private fun applyBrightness(s: PrompterSettings) {
        window.attributes = window.attributes.apply {
            screenBrightness = if (s.brightnessSystem) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else s.brightness / 100f
            flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
    }

    private fun baseOrientation(): Int = when (settings.orientation) {
        OrientationMode.FREE -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun applyOrientation() {
        val wanted = if (active && settings.lockOnPlay) ActivityInfo.SCREEN_ORIENTATION_LOCKED else baseOrientation()
        if (requestedOrientation != wanted) requestedOrientation = wanted
    }

    // ---------------- Ações ----------------

    /**
     * Play/Pausa. 3-2-1 só no início do roteiro; retomar no meio é imediato; OK durante a contagem cancela.
     */
    private fun togglePlay() {
        when (prompter.playPause(settings.countdown)) {
            PlaybackLogic.Next.PAUSE -> prompter.showHud("⏸ Pausado")
            PlaybackLogic.Next.START_NOW -> prompter.showHud("▶ Rodando")
            PlaybackLogic.Next.START_COUNTDOWN -> Unit // a própria contagem na tela confirma
        }
    }

    private fun statusHud() {
        prompter.showHud((if (prompter.isActive) "▶ Rodando" else "⏸ Pausado") + " · Vel. " + settings.speed)
    }

    /** Engrenagem ⚙ / Select em Gravar: pausa e abre a tela completa de Configurações (mesmo roteiro e ponto). */
    private fun openSettingsFromRecord() {
        if (!recordMode) return
        stopRepeat(); cancelRestartPress()
        prompter.pause() // a posição (offsetPx) fica exatamente onde estava
        nav = ScreenNav.openSettings(nav)
        prompter.setHudTopDp(HUD_TOP_SETTINGS_DP)
    }

    private fun openGuide() {
        stopRepeat(); cancelRestartPress()
        prompter.pause()
        guideOpen = true
    }

    private fun closeGuide() { guideOpen = false; hideSystemBars() }

    /** Sair / Voltar: volta para Gravar (se veio de lá) ou fecha para a tela inicial. */
    private fun handleExit(e: ScreenNav.Exit) {
        when (e) {
            is ScreenNav.Exit.GoTo -> {
                stopRepeat(); cancelRestartPress()
                prompter.pause() // volta pausado, pronto para Play, no mesmo ponto
                nav = e.state
                prompter.setHudTopDp(if (recordMode) HUD_TOP_RECORD_DP else HUD_TOP_SETTINGS_DP)
                hideSystemBars()
            }
            ScreenNav.Exit.Finish -> exitScreen()
            ScreenNav.Exit.Stay -> Unit
        }
    }

    private fun restartWhole() { prompter.restart(); prompter.showHud("Início do roteiro") }

    private fun applyRestart(r: RestartGesture.Result) {
        when (r) {
            RestartGesture.Result.TAKE_START -> {
                prompter.goToTakeStart()
                prompter.showHud(if (prompter.isAtStart) "Início do roteiro" else "Início do take")
            }
            RestartGesture.Result.SCRIPT_START -> restartWhole()
            RestartGesture.Result.NONE -> Unit
        }
    }

    private fun cancelRestartPress() {
        handler.removeCallbacks(restartLongRunnable)
        restartSource = null
    }

    private fun perform(action: PrompterAction) {
        when (action) {
            PrompterAction.PLAY_PAUSE -> togglePlay()
            PrompterAction.SPEED_UP, PrompterAction.SPEED_DOWN -> {
                // Vira a nova velocidade padrão na hora (persistida já, antes de qualquer outra coisa).
                val next = SpeedControl.adjust(settings.speed, action == PrompterAction.SPEED_UP) { cfg.salvar(cfgId, settings.copy(speed = it), now = true) }
                update { it.copy(speed = next) }
                prompter.showHud("Vel. " + next)
            }
            PrompterAction.FORWARD -> { prompter.jumpDp(JUMP_DP); prompter.showHud("Avançar ▸") }
            PrompterAction.BACKWARD -> { prompter.jumpDp(-JUMP_DP); prompter.showHud("◂ Voltar") }
            // Pelo botão da tela (sem gesto): volta ao início do roteiro inteiro.
            PrompterAction.RESTART -> restartWhole()
            PrompterAction.TOGGLE_PANEL -> when (ScreenNav.select(nav)) {
                ScreenNav.SelectAction.OPEN_SETTINGS -> openSettingsFromRecord()
                ScreenNav.SelectAction.BACK_TO_RECORD -> handleExit(ScreenNav.exit(nav))
                ScreenNav.SelectAction.STATUS_HUD -> statusHud()
            }
        }
    }

    private fun startPress(action: PrompterAction, source: String) {
        stopRepeat()
        if (action == PrompterAction.RESTART) {
            // Decide no soltar (curto/duplo) ou após 600 ms segurando (longo).
            cancelRestartPress()
            restartSource = source
            restartGesture.down(SystemClock.uptimeMillis())
            handler.postDelayed(restartLongRunnable, restartGesture.longPressMs)
            return
        }
        perform(action)
        if (action.repeatable) {
            repeatAction = action; repeatSource = source
            handler.postDelayed(repeatRunnable, REPEAT_FIRST_MS)
        }
    }

    private fun endPress(source: String) {
        if (restartSource == source) {
            handler.removeCallbacks(restartLongRunnable)
            restartSource = null
            applyRestart(restartGesture.up(SystemClock.uptimeMillis()))
            return
        }
        if (repeatSource == source) stopRepeat()
    }

    private fun stopRepeat() {
        handler.removeCallbacks(repeatRunnable); repeatAction = null; repeatSource = null
    }

    override fun onActiveChanged(active: Boolean) {
        this.active = active
        applyOrientation()
    }

    override fun onReachedEnd() { prompter.showHud("Fim do texto", 2000) }

    /** Toque simples: no modo Gravar abre/fecha as Configurações por cima; na tela de Configurações testa a prévia. */
    override fun onTap() {
        when (ScreenNav.tap(nav)) { ScreenNav.TapAction.PLAY_PAUSE -> togglePlay() } // mesma regra do OK
    }

    override fun onGuideDragging(pct: Int) { prompter.showHud("Linha guia " + pct + "%") }

    override fun onGuideDragged(pct: Int) {
        val p = GuideMath.finishDrag(pct) { cfg.salvar(cfgId, settings.copy(guidePct = it), now = true) } // commit síncrono
        update { it.copy(guidePct = p) } // mantém o slider sincronizado
        prompter.showHud("Linha guia " + p + "%")
    }

    /** Pinça vertical: letra ao vivo (o slider acompanha) e selo "Letra 52". */
    override fun onPinchFont(sp: Int) {
        update { it.copy(fontSp = PinchMath.clampFont(sp)) }
        prompter.showHud("Letra " + settings.fontSp)
    }

    /** Pinça horizontal: margem ao vivo e selo "Margem 12%". */
    override fun onPinchMargin(pct: Int) {
        update { it.copy(marginPct = PinchMath.clampMargin(pct)) }
        prompter.showHud("Margem " + settings.marginPct + "%")
    }

    /** Gesto direcional de espelho: define (não alterna), salva na hora e o selo aparece mesmo sem mudança. */
    override fun onMirrorGesture(kind: MirrorGesture.Kind) {
        val (h, v) = MirrorGesture.apply(kind, settings.mirrorH, settings.mirrorV)
        cfg.salvar(cfgId, settings.copy(mirrorH = h, mirrorV = v), now = true) // commit síncrono
        update { it.copy(mirrorH = h, mirrorV = v) } // os switches das Configurações acompanham
        prompter.showHud(kind.hud)
    }

    /** Segurou ~350 ms fora da guia: "Mover texto" — pausa o Play para posicionar com precisão. */
    override fun onManualScrollStart() {
        if (prompter.isActive) prompter.pause()
        prompter.showHud("Mover texto")
    }

    /** Soltou os dedos: grava na hora (commit síncrono) como novo padrão. */
    override fun onPinchEnd(axis: PinchMath.Axis) {
        when (axis) {
            PinchMath.Axis.VERTICAL -> { cfg.salvar(cfgId, settings, now = true); prompter.showHud("Letra " + settings.fontSp) }
            PinchMath.Axis.HORIZONTAL -> { cfg.salvar(cfgId, settings, now = true); prompter.showHud("Margem " + settings.marginPct + "%") }
            PinchMath.Axis.NONE -> Unit
        }
    }

    // ---------------- Controle Bluetooth ----------------

    /**
     * O controle é tratado AQUI, antes de super.dispatchKeyEvent: nenhum botão da tela (Compose) recebe
     * BUTTON_A/DPAD_CENTER, então o OK nunca "clica" em Sair. Cada botão dispara uma única vez no
     * ACTION_DOWN (repeatCount == 0); o ACTION_UP também é consumido.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(event)
        val d = event.device
        // Gesto/botão Voltar do próprio celular: nas Configurações volta para a tela de origem; em Gravar é ignorado.
        if (code == KeyEvent.KEYCODE_BACK && (d == null || d.isVirtual)) {
            // Com o Guia aberto, Voltar só fecha o Guia (continua na mesma tela).
            if (event.action == KeyEvent.ACTION_UP) { if (guideOpen) closeGuide() else handleExit(ScreenNav.back(nav)) }
            return true
        }
        if (guideOpen) return true // Guia aberto: botões do controle não mexem no texto escondido atrás
        val src = "K" + code + ":" + event.scanCode
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                bindings.actionForKeyOrFallback(code, event.scanCode)?.let { startPress(it, src) }
            }
            KeyEvent.ACTION_UP -> endPress(src)
        }
        return true // consome tudo (Voltar do controle, botões, setas, volume, mídia)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) || ev.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            if (ev.actionMasked == MotionEvent.ACTION_MOVE && !guideOpen) {
                for (axis in Axes.SUPPORTED) {
                    val ch = axisTracker.update(axis, ev.getAxisValue(axis)) ?: continue
                    val src = "A" + axis
                    if (ch.previous != 0) endPress(src)
                    if (ch.current != 0) bindings.actionForAxis(axis, ch.current)?.let { startPress(it, src) }
                }
            }
            return true
        }
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE) || ev.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE) ||
            ev.isFromSource(InputDevice.SOURCE_TOUCHPAD)) return true
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE) || ev.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) return true
        return super.dispatchTouchEvent(ev)
    }

    // ---------------- Tela ----------------

    @Composable
    private fun Screen() {
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (recordMode) {
                PrompterHost(Modifier.fillMaxSize())
                // Tela limpa: só a engrenagem (esquerda) e o Sair (direita); o selo fica centralizado abaixo deles.
                CornerButton("⚙", Modifier.align(Alignment.TopStart)) { openSettingsFromRecord() }
                CornerButton("Sair", Modifier.align(Alignment.TopEnd)) { handleExit(ScreenNav.exit(nav)) }
                // Cópia velha: aviso embaixo, só com o texto PARADO (some enquanto roda para não atrapalhar a leitura).
                if (outdated && !active) UpdateWarning(
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
                    fontSize = 15,
                )
            } else {
                SettingsScreen(landscape)
            }
            if (guideOpen) GuideOverlay(bindings) { closeGuide() }
        }
    }

    /**
     * Tela de Configurações (v0.3.0): barra de ações fina (1 linha) + prévia ao vivo com contorno
     * (60% por padrão) + divisória arrastável (30–70%, salva sozinha) + painel de ajustes rolável.
     */
    @Composable
    private fun SettingsScreen(landscape: Boolean) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            ActionBar()
            if (outdated) UpdateWarning(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), fontSize = 13)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val totalPx = with(LocalDensity.current) { (if (landscape) maxWidth else maxHeight).toPx() }
                val previewW = splitPct / 100f
                if (landscape) {
                    Row(Modifier.fillMaxSize()) {
                        Preview(Modifier.weight(previewW).fillMaxHeight())
                        SplitHandle(vertical = true, totalPx = totalPx)
                        Panel(Modifier.weight(1f - previewW).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Preview(Modifier.fillMaxWidth().weight(previewW))
                        SplitHandle(vertical = false, totalPx = totalPx)
                        Panel(Modifier.fillMaxWidth().weight(1f - previewW))
                    }
                }
            }
        }
    }

    /** Barra de ações compacta (~38 dp): Sair · Testar prévia · Início do roteiro. */
    @Composable
    private fun ActionBar() {
        Row(
            Modifier.fillMaxWidth().height(38.dp).background(Color(0xFF101010)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallAction(if (nav.origin == ScreenNav.Origin.RECORD) "‹ Sair" else "✕ Sair", Color(0xFFFF8A80)) { handleExit(ScreenNav.exit(nav)) }
            SmallAction(if (active) "⏸ Pausar" else "▶ Testar prévia", Color(0xFFA5D6A7)) { togglePlay() }
            SmallAction("⏮ Início do roteiro", Color.White) { perform(PrompterAction.RESTART) }
            Text(title, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 6.dp))
            HelpButton(Modifier.padding(horizontal = 6.dp), size = 30.dp) { openGuide() }
        }
    }

    @Composable
    private fun SmallAction(label: String, color: Color, onClick: () -> Unit) {
        Box(
            Modifier.fillMaxHeight()
                .focusProperties { canFocus = false } // o controle nunca "clica" aqui
                .clickable { onClick() }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }

    /** Prévia ao vivo com contorno bem visível e rótulo pequeno. Gestos (arraste da guia, pinça) funcionam aqui. */
    @Composable
    private fun Preview(modifier: Modifier) {
        Box(
            modifier.padding(6.dp)
                .border(2.5.dp, Amber, RoundedCornerShape(12.dp))
                .padding(2.5.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            PrompterHost(Modifier.fillMaxSize())
            Text(
                "Prévia ao vivo", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    .background(Amber.copy(alpha = 0.85f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }

    /** Divisória arrastável (alvo de toque de 28 dp) entre prévia e ajustes; salva ao soltar. */
    @Composable
    private fun SplitHandle(vertical: Boolean, totalPx: Float) {
        var startPct by remember { mutableStateOf(splitPct) }
        var acc by remember { mutableStateOf(0f) }
        val drag = Modifier.pointerInput(vertical, totalPx) {
            val onStart: (androidx.compose.ui.geometry.Offset) -> Unit = { startPct = splitPct; acc = 0f }
            val onEnd: () -> Unit = { prefs.savePreviewSplitNow(splitPct) }
            if (vertical) detectHorizontalDragGestures(onDragStart = onStart, onDragEnd = onEnd, onDragCancel = onEnd) { ch, d ->
                ch.consume(); acc += d; splitPct = SplitMath.fromDrag(startPct, acc, totalPx)
            } else detectVerticalDragGestures(onDragStart = onStart, onDragEnd = onEnd, onDragCancel = onEnd) { ch, d ->
                ch.consume(); acc += d; splitPct = SplitMath.fromDrag(startPct, acc, totalPx)
            }
        }
        val box = if (vertical) Modifier.width(28.dp).fillMaxHeight() else Modifier.height(28.dp).fillMaxWidth()
        val pill = if (vertical) Modifier.width(5.dp).height(56.dp) else Modifier.width(56.dp).height(5.dp)
        Box(box.then(drag), contentAlignment = Alignment.Center) {
            Box(pill.background(Color(0xFF9E9E9E), RoundedCornerShape(3.dp)))
        }
    }

    /**
     * A View do texto é UMA só (mesmo roteiro e posição) e passa de Gravar para a prévia e de volta.
     * Cada AndroidView recebe um FrameLayout novo; a View é tirada do contêiner anterior antes de entrar,
     * então nunca há "child already has a parent", seja qual for a ordem de descarte do Compose.
     */
    @Composable
    private fun PrompterHost(modifier: Modifier) {
        AndroidView(
            factory = { ctx ->
                (prompter.parent as? ViewGroup)?.removeView(prompter)
                FrameLayout(ctx).apply {
                    setBackgroundColor(AColor.BLACK)
                    addView(prompter, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            },
            modifier = modifier,
        )
    }

    /** Botões discretos de Gravar (⚙ e Sair): mesmo estilo, nos cantos superiores. */
    @Composable
    private fun CornerButton(label: String, modifier: Modifier, onClick: () -> Unit) {
        Box(
            modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)
                .background(Color(0x33FFFFFF), RoundedCornerShape(20.dp))
                // Nunca focável por controle/teclado: BUTTON_A / DPAD_CENTER jamais "clicam" aqui.
                .focusProperties { canFocus = false }
                .clickable { onClick() }
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) { Text(label, color = Color(0x99FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }

    /** De onde vem esta configuração: PADRÃO, roteiro seguindo o padrão ou roteiro com configuração própria. */
    @Composable
    private fun ConfigOrigin() {
        val (txt, cor) = when {
            defaultsMode -> "Configuração PADRÃO: vale para todo roteiro novo e para os que nunca foram ajustados." to Amber
            adjusted -> "Este roteiro tem configuração própria (não muda quando o padrão muda)." to Color(0xFF80D8FF)
            else -> "Este roteiro segue o PADRÃO. Ao ajustar qualquer item, ele passa a ter configuração própria." to Dim
        }
        Text(txt, color = cor, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        if (!defaultsMode && adjusted) {
            BigButton("↺ Voltar ao padrão", Gray, Modifier.fillMaxWidth().padding(top = 6.dp), 15) {
                cfgId?.let { cfg.voltarAoPadrao(it) }
                adjusted = false
                settings = cfg.efetiva(null)
                applySettings(settings)
                prompter.showHud("Padrão")
            }
        }
    }

    @Composable
    private fun Panel(modifier: Modifier) {
        val s = settings
        Column(
            modifier.background(Color(0xF0101010), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                ConfigOrigin()
                SliderRow("Tamanho da letra", "" + s.fontSp + " sp", s.fontSp, 24, 96) { v -> update { it.copy(fontSp = v) } }
                SliderRow("Margens laterais (largura útil)", "" + s.marginPct + "% de cada lado", s.marginPct, 0, 35) { v -> update { it.copy(marginPct = v) } }
                SliderRow("Velocidade", "" + s.speed, s.speed, 1, 100) { v -> update { it.copy(speed = v) } }
                SwitchRow("Espelho horizontal (vidro do T3)", s.mirrorH) { v -> update { it.copy(mirrorH = v) } }
                SwitchRow("Espelho vertical", s.mirrorV) { v -> update { it.copy(mirrorV = v) } }
                SwitchRow("Linha guia de leitura", s.guideOn) { v -> update { it.copy(guideOn = v) } }
                SliderRow("Posição da linha guia", "" + s.guidePct + "% da altura", s.guidePct, GuideMath.MIN_PCT, GuideMath.MAX_PCT) { v -> update { it.copy(guidePct = v) } }
                Label("Brilho do texto por faixa (em relação à linha guia)")
                SliderRow("Brilho na linha de leitura", "" + s.zoneActive + "%", s.zoneActive, ZoneBrightness.ACTIVE_MIN, ZoneBrightness.ACTIVE_MAX) { v -> update { it.copy(zoneActive = v) } }
                SliderRow("Brilho do texto ainda não lido", "" + s.zoneUpcoming + "%", s.zoneUpcoming, ZoneBrightness.UPCOMING_MIN, ZoneBrightness.UPCOMING_MAX) { v -> update { it.copy(zoneUpcoming = v) } }
                SliderRow("Brilho do texto já lido", "" + s.zoneRead + "%", s.zoneRead, ZoneBrightness.READ_MIN, ZoneBrightness.READ_MAX) { v -> update { it.copy(zoneRead = v) } }
                Label("Contagem regressiva")
                ChoiceRow(listOf(0 to "Sem", 3 to "3s", 5 to "5s"), s.countdown) { v -> update { it.copy(countdown = v) } }
                Spacer(Modifier.height(6.dp))
                SwitchRow("Brilho do sistema (automático)", s.brightnessSystem) { v -> update { it.copy(brightnessSystem = v) } }
                if (s.brightnessSystem) Text("Dica: com o brilho automático do celular, a tela pode escurecer sozinha em ambiente com pouca luz. Desligue para usar um brilho fixo na gravação.", color = Amber, fontSize = 12.sp)
                if (!s.brightnessSystem) SliderRow("Brilho da tela", "" + s.brightness + "%", s.brightness, 10, 100) { v -> update { it.copy(brightness = v) } }
                Label("Orientação")
                ChoiceRow(OrientationMode.values().map { it to it.label }, s.orientation) { v -> update { it.copy(orientation = v) } }
                SwitchRow("Travar rotação ao gravar", s.lockOnPlay) { v -> update { it.copy(lockOnPlay = v) } }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BigButton("Calibrar controle", Blue, Modifier.weight(1f), 14) {
                        prompter.pause(); startActivity(Intent(this@PrompterActivity, CalibrationActivity::class.java))
                    }
                    BigButton(ScreenNav.bottomExitLabel(nav), Red, Modifier.weight(1f), 14) { handleExit(ScreenNav.exit(nav)) }
                }
            }
        }
    }

    @Composable
    private fun Label(text: String) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    }

    @Composable
    private fun SliderRow(label: String, valueText: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(valueText, color = Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = value.toFloat(),
                onValueChange = { v -> val i = Math.round(v); if (i != value) onChange(i) },
                valueRange = min.toFloat()..max.toFloat(),
            )
        }
    }

    @Composable
    private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}
