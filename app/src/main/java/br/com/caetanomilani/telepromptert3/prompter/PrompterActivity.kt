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
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import br.com.caetanomilani.telepromptert3.core.SpeedControl
import br.com.caetanomilani.telepromptert3.core.ZoneBrightness
import br.com.caetanomilani.telepromptert3.data.OrientationMode
import br.com.caetanomilani.telepromptert3.data.Prefs
import br.com.caetanomilani.telepromptert3.data.PrompterSettings
import br.com.caetanomilani.telepromptert3.data.ScriptStore
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.ChoiceRow
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.T3Theme

class PrompterActivity : ComponentActivity(), PrompterView.Listener {

    companion object {
        const val EXTRA_SCRIPT_ID = "scriptId"
        /** "record" = tela limpa de gravação · "settings" = ajustes + prévia ao vivo. */
        const val EXTRA_MODE = "mode"
        const val MODE_RECORD = "record"
        const val MODE_SETTINGS = "settings"
        const val JUMP_DP = 120f
        const val REPEAT_FIRST_MS = 350L
        const val REPEAT_MS = 180L
    }

    private lateinit var prefs: Prefs
    private lateinit var prompter: PrompterView
    private var bindings = BindingMap.defaults()
    private var settings by mutableStateOf(PrompterSettings())
    /** true = modo Gravar (sem painel; só texto, linha guia e botão "Sair"). */
    private var recordMode = true
    private var active by mutableStateOf(false)
    private var title by mutableStateOf("")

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
        settings = prefs.loadSettings()
        bindings = prefs.loadBindings()
        recordMode = intent.getStringExtra(EXTRA_MODE) != MODE_SETTINGS

        keepScreenOn()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.setBackgroundDrawable(ColorDrawable(AColor.BLACK))
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val script = intent.getStringExtra(EXTRA_SCRIPT_ID)?.let { ScriptStore(this).get(it) }
        title = script?.title ?: "Texto"
        prompter = PrompterView(this).apply {
            listener = this@PrompterActivity
            keepScreenOn = true
            setScript(script?.body ?: "Texto não encontrado. Volte à biblioteca e escolha um texto.")
        }
        applySettings(settings)
        setContent { T3Theme { Screen() } }
        hideSystemBars()
        hideMousePointer()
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
        prefs.saveSettings(s)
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

    private fun play() { prompter.play(settings.countdown) }

    private fun togglePlay() {
        if (prompter.isActive) { prompter.pause(); prompter.showHud("Pausado") }
        else play()
    }

    private fun statusHud() {
        prompter.showHud((if (prompter.isActive) "Rodando" else "Pausado") + " · Velocidade " + settings.speed, 1800)
    }

    private fun perform(action: PrompterAction) {
        when (action) {
            PrompterAction.PLAY_PAUSE -> togglePlay()
            PrompterAction.SPEED_UP, PrompterAction.SPEED_DOWN -> {
                // Vira a nova velocidade padrão na hora (persistida já, antes de qualquer outra coisa).
                val next = SpeedControl.adjust(settings.speed, action == PrompterAction.SPEED_UP) { prefs.saveSpeedNow(it) }
                update { it.copy(speed = next) }
                prompter.showHud("Velocidade " + next + " · salva")
            }
            PrompterAction.FORWARD -> { prompter.jumpDp(JUMP_DP); prompter.showHud("Avançar ▸") }
            PrompterAction.BACKWARD -> { prompter.jumpDp(-JUMP_DP); prompter.showHud("◂ Voltar") }
            PrompterAction.RESTART -> { prompter.restart(); prompter.showHud("Início") }
            // No modo Gravar não abre painel nenhum: mostra só um aviso rápido de status.
            PrompterAction.TOGGLE_PANEL -> statusHud()
        }
    }

    private fun startPress(action: PrompterAction, source: String) {
        stopRepeat()
        perform(action)
        if (action.repeatable) {
            repeatAction = action; repeatSource = source
            handler.postDelayed(repeatRunnable, REPEAT_FIRST_MS)
        }
    }

    private fun endPress(source: String) { if (repeatSource == source) stopRepeat() }

    private fun stopRepeat() {
        handler.removeCallbacks(repeatRunnable); repeatAction = null; repeatSource = null
    }

    override fun onActiveChanged(active: Boolean) {
        this.active = active
        applyOrientation()
    }

    override fun onReachedEnd() { prompter.showHud("Fim do texto", 2000) }

    /** Toque na tela = Play/Pausa (nunca abre ajustes). */
    override fun onTap() { togglePlay() }

    // ---------------- Controle Bluetooth ----------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(event)
        // Em Configurações, o gesto/botão Voltar do próprio celular volta à lista (no modo Gravar, só o botão "Sair").
        val d = event.device
        if (!recordMode && code == KeyEvent.KEYCODE_BACK && (d == null || d.isVirtual)) {
            if (event.action == KeyEvent.ACTION_UP) exitScreen()
            return true
        }
        val src = "K" + code + ":" + event.scanCode
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                bindings.actionForKey(code, event.scanCode)?.let { startPress(it, src) }
            }
            KeyEvent.ACTION_UP -> endPress(src)
        }
        return true // consome tudo (Voltar, botões, setas, volume, mídia) — a saída é pelo botão "Sair da gravação"
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) || ev.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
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
                AndroidView(factory = { prompter }, modifier = Modifier.fillMaxSize())
                ExitButton(Modifier.align(Alignment.TopEnd))
            } else if (landscape) {
                Row(Modifier.fillMaxSize()) {
                    AndroidView(factory = { prompter }, modifier = Modifier.weight(0.45f).fillMaxHeight())
                    Panel(Modifier.weight(0.55f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    AndroidView(factory = { prompter }, modifier = Modifier.fillMaxWidth().weight(0.4f))
                    Panel(Modifier.fillMaxWidth().weight(0.6f))
                }
            }
        }
    }

    /** Único controle visível no modo Gravar: discreto, no canto superior, fácil de tocar. */
    @Composable
    private fun ExitButton(modifier: Modifier) {
        Box(
            modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)
                .background(Color(0x33FFFFFF), RoundedCornerShape(20.dp))
                .clickable { exitScreen() }
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) { Text("Sair", color = Color(0x99FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }

    @Composable
    private fun Panel(modifier: Modifier) {
        val s = settings
        Column(
            modifier.background(Color(0xF0101010), RoundedCornerShape(16.dp))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
        ) {
            Text("Configurações · " + title, color = Dim, fontSize = 13.sp, maxLines = 1)
            Text("A prévia acima mostra cada ajuste ao vivo. Tudo é salvo automaticamente.", color = Dim, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BigButton(if (active) "Pausar prévia" else "▶ Testar prévia", if (active) Gray else Green, Modifier.weight(1.3f), 16) { togglePlay() }
                BigButton("Início", Gray, Modifier.weight(1f)) { perform(PrompterAction.RESTART) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SliderRow("Tamanho da letra", "" + s.fontSp + " sp", s.fontSp, 24, 96) { v -> update { it.copy(fontSp = v) } }
                SliderRow("Margens laterais (largura útil)", "" + s.marginPct + "% de cada lado", s.marginPct, 0, 35) { v -> update { it.copy(marginPct = v) } }
                SliderRow("Velocidade", "" + s.speed, s.speed, 1, 100) { v -> update { it.copy(speed = v) } }
                SwitchRow("Espelho horizontal (vidro do T3)", s.mirrorH) { v -> update { it.copy(mirrorH = v) } }
                SwitchRow("Espelho vertical", s.mirrorV) { v -> update { it.copy(mirrorV = v) } }
                SwitchRow("Linha guia de leitura", s.guideOn) { v -> update { it.copy(guideOn = v) } }
                SliderRow("Posição da linha guia", "" + s.guidePct + "% da altura", s.guidePct, 15, 60) { v -> update { it.copy(guidePct = v) } }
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
                    BigButton("Voltar à lista", Red, Modifier.weight(1f), 14) { exitScreen() }
                }
                Text(
                    "Controle: OK = Play/Pausa · ↑/↓ = velocidade (vira o novo padrão) · →/← = avançar/voltar · B = início · Select = status rápido",
                    color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                )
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
