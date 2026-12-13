package br.com.caetanomilani.telepromptert3

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color as AColor
import android.graphics.drawable.ColorDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

data class LogEntry(val id: Long, val time: String, val title: String, val detail: String)
data class DeviceInfo(val id: Int, val name: String, val vidPid: String, val sources: String, val keyboard: String)

/** Ferramenta auxiliar (da v0.1.0): mostra o que cada botão do controle envia ao Android. */
class DiagnosticActivity : ComponentActivity(), InputManager.InputDeviceListener {

    private val events = mutableStateListOf<LogEntry>()
    private val devices = mutableStateListOf<DeviceInfo>()
    private var last by mutableStateOf<LogEntry?>(null)
    private var axesLive by mutableStateOf("")
    private var mouseLive by mutableStateOf("")
    private var backAllowed by mutableStateOf(false)

    private var seq = 0L
    private val axisState = HashMap<String, Int>()
    private lateinit var inputManager: InputManager
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val axes = listOf(
        MotionEvent.AXIS_X to "AXIS_X",
        MotionEvent.AXIS_Y to "AXIS_Y",
        MotionEvent.AXIS_HAT_X to "AXIS_HAT_X",
        MotionEvent.AXIS_HAT_Y to "AXIS_HAT_Y",
        MotionEvent.AXIS_Z to "AXIS_Z",
        MotionEvent.AXIS_RZ to "AXIS_RZ",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.setBackgroundDrawable(ColorDrawable(AColor.BLACK))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        inputManager = getSystemService(InputManager::class.java)
        refreshDevices()
        setContent { DiagnosticScreen() }
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        refreshDevices()
        hideSystemBars()
    }

    override fun onPause() {
        inputManager.unregisterInputDeviceListener(this)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    // ---------------- Captura de teclas ----------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) logKey(event)
        if (backAllowed && code == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        return true // consome tudo: nada escapa para o Android durante o diagnóstico
    }

    private fun logKey(e: KeyEvent) {
        if (e.repeatCount > 0 && e.repeatCount % 10 != 0) return
        val name = KeyEvent.keyCodeToString(e.keyCode)
        val act = if (e.action == KeyEvent.ACTION_DOWN) "APERTOU" else "SOLTOU"
        val dev = e.device?.name ?: "desconhecido"
        addLog(
            "$name ($act)",
            "keyCode=${e.keyCode} scanCode=${e.scanCode} repeat=${e.repeatCount} source=${sourcesToString(e.source)} deviceId=${e.deviceId} dispositivo=\"$dev\""
        )
    }

    // ---------------- Joystick / mouse ----------------

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) || ev.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            handleJoystick(ev); return true
        }
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE) || ev.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE) ||
            ev.isFromSource(InputDevice.SOURCE_TOUCHPAD)
        ) {
            handleMouseGeneric(ev); return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean = true

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // Clique vindo do "mouse" do controle: registra e NÃO deixa apertar botões da tela.
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE)) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> addLog("MOUSE clique (APERTOU)", mouseDetail(ev))
                MotionEvent.ACTION_UP -> addLog("MOUSE clique (SOLTOU)", mouseDetail(ev))
            }
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun mouseDetail(ev: MotionEvent): String {
        val dev = ev.device?.name ?: "desconhecido"
        return "x=${ev.x.toInt()} y=${ev.y.toInt()} buttonState=${ev.buttonState} source=${sourcesToString(ev.source)} deviceId=${ev.deviceId} dispositivo=\"$dev\""
    }

    private fun handleMouseGeneric(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_BUTTON_PRESS -> addLog("MOUSE botão ${mouseButtonName(ev.actionButton)} (APERTOU)", mouseDetail(ev))
            MotionEvent.ACTION_BUTTON_RELEASE -> addLog("MOUSE botão ${mouseButtonName(ev.actionButton)} (SOLTOU)", mouseDetail(ev))
            MotionEvent.ACTION_SCROLL -> addLog(
                "MOUSE rolagem",
                "vscroll=%.2f hscroll=%.2f ".format(ev.getAxisValue(MotionEvent.AXIS_VSCROLL), ev.getAxisValue(MotionEvent.AXIS_HSCROLL)) + mouseDetail(ev)
            )
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> {
                if (mouseLive.isEmpty()) addLog("MOUSE ponteiro movendo", mouseDetail(ev))
                mouseLive = "Mouse: x=${ev.x.toInt()} y=${ev.y.toInt()}"
            }
        }
    }

    private fun mouseButtonName(b: Int) = when (b) {
        MotionEvent.BUTTON_PRIMARY -> "PRIMÁRIO"
        MotionEvent.BUTTON_SECONDARY -> "SECUNDÁRIO"
        MotionEvent.BUTTON_TERTIARY -> "MEIO"
        MotionEvent.BUTTON_BACK -> "VOLTAR"
        MotionEvent.BUTTON_FORWARD -> "AVANÇAR"
        else -> "código $b"
    }

    private fun handleJoystick(ev: MotionEvent) {
        if (ev.actionMasked != MotionEvent.ACTION_MOVE) return
        val live = StringBuilder()
        val devName = ev.device?.name ?: "desconhecido"
        for ((axis, label) in axes) {
            val v = ev.getAxisValue(axis)
            val vs = "%+.2f".format(v)
            if (abs(v) > 0.05f) live.append("$label=$vs  ")
            val range = ev.device?.getMotionRange(axis, ev.source)
            val dz = max(range?.flat ?: 0f, 0.3f)
            val dir = if (v > dz) 1 else if (v < -dz) -1 else 0
            val key = "${ev.deviceId}:$axis"
            val prev = axisState[key] ?: 0
            if (dir != prev) {
                axisState[key] = dir
                if (dir != 0) {
                    val dzs = "%.2f".format(dz)
                    addLog(
                        "JOYSTICK $label → ${dirLabel(axis, dir)}",
                        "valor=$vs zonaMorta=$dzs source=${sourcesToString(ev.source)} deviceId=${ev.deviceId} dispositivo=\"$devName\""
                    )
                }
            }
        }
        axesLive = live.toString().trim()
    }

    private fun dirLabel(axis: Int, dir: Int): String = when (axis) {
        MotionEvent.AXIS_Y, MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_RZ -> if (dir < 0) "CIMA" else "BAIXO"
        else -> if (dir < 0) "ESQUERDA" else "DIREITA"
    }

    // ---------------- Dispositivos ----------------

    override fun onInputDeviceAdded(deviceId: Int) {
        refreshDevices()
        val n = InputDevice.getDevice(deviceId)?.name ?: "?"
        addLog("CONECTOU: $n", "deviceId=$deviceId")
    }

    override fun onInputDeviceRemoved(deviceId: Int) {
        refreshDevices()
        addLog("DESCONECTOU", "deviceId=$deviceId")
    }

    override fun onInputDeviceChanged(deviceId: Int) = refreshDevices()

    private fun refreshDevices() {
        val list = mutableListOf<DeviceInfo>()
        val wanted = listOf(
            InputDevice.SOURCE_KEYBOARD, InputDevice.SOURCE_GAMEPAD, InputDevice.SOURCE_JOYSTICK,
            InputDevice.SOURCE_MOUSE, InputDevice.SOURCE_DPAD, InputDevice.SOURCE_MOUSE_RELATIVE
        )
        for (id in InputDevice.getDeviceIds()) {
            val d = InputDevice.getDevice(id) ?: continue
            if (d.isVirtual) continue
            val external = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) d.isExternal else true
            if (!external) continue
            if (wanted.none { (d.sources and it) == it }) continue
            val kb = when (d.keyboardType) {
                InputDevice.KEYBOARD_TYPE_ALPHABETIC -> "teclado alfabético"
                InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC -> "teclas não alfabéticas"
                else -> "sem teclado"
            }
            list.add(DeviceInfo(id, d.name, "%04x:%04x".format(d.vendorId, d.productId), sourcesToString(d.sources), kb))
        }
        devices.clear(); devices.addAll(list)
    }

    private fun sourcesToString(src: Int): String {
        val names = listOf(
            InputDevice.SOURCE_KEYBOARD to "KEYBOARD", InputDevice.SOURCE_DPAD to "DPAD",
            InputDevice.SOURCE_GAMEPAD to "GAMEPAD", InputDevice.SOURCE_JOYSTICK to "JOYSTICK",
            InputDevice.SOURCE_MOUSE to "MOUSE", InputDevice.SOURCE_MOUSE_RELATIVE to "MOUSE_RELATIVE",
            InputDevice.SOURCE_TOUCHSCREEN to "TOUCHSCREEN", InputDevice.SOURCE_TOUCHPAD to "TOUCHPAD",
            InputDevice.SOURCE_STYLUS to "STYLUS", InputDevice.SOURCE_TRACKBALL to "TRACKBALL",
            InputDevice.SOURCE_ROTARY_ENCODER to "ROTARY", InputDevice.SOURCE_HDMI to "HDMI",
        ).filter { (src and it.first) == it.first }.joinToString("|") { it.second }
        return "%s(0x%08x)".format(names.ifEmpty { "?" }, src)
    }

    // ---------------- Log e relatório ----------------

    private fun addLog(title: String, detail: String) {
        val e = LogEntry(++seq, timeFmt.format(Date()), title, detail)
        last = e
        events.add(0, e)
        while (events.size > 100) events.removeAt(events.size - 1)
    }

    private fun buildReport(): String = buildString {
        val v = appVersion()
        val now = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        appendLine("RELATÓRIO — Teleprompter T3 · Diagnóstico do Controle (v$v)")
        appendLine("Gerado em: $now")
        appendLine("Celular: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")")
        appendLine("Android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")")
        appendLine()
        appendLine("DISPOSITIVOS CONECTADOS (" + devices.size + "):")
        if (devices.isEmpty()) appendLine("  nenhum controle externo")
        devices.forEach { appendLine("  - " + it.name + " | id=" + it.id + " | vid:pid=" + it.vidPid + " | " + it.keyboard + " | " + it.sources) }
        appendLine()
        appendLine("EVENTOS (" + events.size + ", mais antigo primeiro):")
        events.asReversed().forEach { appendLine("  " + it.time + "  " + it.title + "  —  " + it.detail) }
    }

    private fun appVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (_: Exception) { "?" }

    private fun copyReport() {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Relatório Teleprompter T3", buildReport()))
        Toast.makeText(this, "Relatório copiado!", Toast.LENGTH_SHORT).show()
    }

    private fun onExitButton() {
        if (backAllowed) {
            finish()
        } else {
            backAllowed = true
            Toast.makeText(this, "Voltar liberado. Aperte Voltar ou toque de novo para voltar.", Toast.LENGTH_LONG).show()
        }
    }

    // ---------------- Tela ----------------

    @Composable
    private fun DiagnosticScreen() {
        val white = Color.White
        val dim = Color(0xFFB0B0B0)
        val version = appVersion()
        Column(
            Modifier.fillMaxSize().background(Color.Black)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("Teleprompter T3 · Diagnóstico do Controle (v$version)", color = white, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                if (backAllowed) "Voltar LIBERADO: aperte Voltar ou toque em \"Voltar agora\"."
                else "Conecte o controle Desview pelo Bluetooth e aperte cada botão nas chaves KEY e GAME. Controles: " + devices.size,
                color = if (backAllowed) Color(0xFFFFC107) else dim, fontSize = 13.sp
            )
            Spacer(Modifier.height(6.dp))
            Column(
                Modifier.fillMaxWidth().border(2.dp, Color(0xFF4CAF50), RoundedCornerShape(10.dp)).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("ÚLTIMO BOTÃO / EIXO", color = dim, fontSize = 11.sp)
                Text(last?.title ?: "— aperte um botão —", color = white, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                last?.let { Text(it.detail, color = dim, fontSize = 11.sp, textAlign = TextAlign.Center, fontFamily = FontFamily.Monospace) }
                if (axesLive.isNotEmpty()) Text("Ao vivo: $axesLive", color = Color(0xFF80D8FF), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                if (mouseLive.isNotEmpty()) Text(mouseLive, color = Color(0xFF80D8FF), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                item { Text("Dispositivos conectados (" + devices.size + ")", color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                if (devices.isEmpty()) item { Text("Nenhum controle externo conectado.", color = dim, fontSize = 12.sp) }
                items(devices, key = { "d" + it.id }) {
                    Text("• " + it.name + "  [" + it.vidPid + "]  id=" + it.id + "  " + it.keyboard + "\n   " + it.sources, color = dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("Histórico (" + events.size + "/100) — mais recente no topo", color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                items(events, key = { it.id }) {
                    Column(Modifier.padding(vertical = 3.dp)) {
                        Text(it.time + "  " + it.title, color = white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(it.detail, color = dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Copiar relatório", Color(0xFF1565C0), Modifier.weight(1f)) { copyReport() }
                BigButton("Limpar", Color(0xFF424242), Modifier.weight(1f)) {
                    events.clear(); last = null; axesLive = ""; mouseLive = ""; axisState.clear()
                }
                BigButton(if (backAllowed) "Voltar agora" else "Permitir Voltar", Color(0xFFC62828), Modifier.weight(1f)) { onExitButton() }
            }
        }
    }

    @Composable
    private fun BigButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
        Button(
            onClick = onClick, modifier = modifier.height(64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
            shape = RoundedCornerShape(10.dp)
        ) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
    }
}
