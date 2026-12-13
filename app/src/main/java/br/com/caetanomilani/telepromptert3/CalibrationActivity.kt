package br.com.caetanomilani.telepromptert3

import android.content.Intent
import android.graphics.Color as AColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.caetanomilani.telepromptert3.controller.Axes
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.ControllerBinding
import br.com.caetanomilani.telepromptert3.controller.PrompterAction
import br.com.caetanomilani.telepromptert3.data.Prefs
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.T3Theme

/** Tela "Calibrar controle": aprende botões e direções do joystick para cada ação. */
class CalibrationActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private var bindings = BindingMap.defaults()
    private var snapshot by mutableStateOf<Map<PrompterAction, ControllerBinding?>>(emptyMap())
    private var listening by mutableStateOf<PrompterAction?>(null)
    private var message by mutableStateOf("Toque numa ação e depois aperte o botão (ou mova o joystick) que deseja usar.")
    private var lastInput by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.BLACK), SystemBarStyle.dark(AColor.BLACK))
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(ColorDrawable(AColor.BLACK))
        prefs = Prefs(this)
        bindings = prefs.loadBindings()
        snapshot = bindings.snapshot()
        setContent { T3Theme { Screen() } }
    }

    private fun isExternal(e: KeyEvent): Boolean {
        val d = e.device ?: return false
        if (d.isVirtual) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) d.isExternal else
            (d.sources and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK)) != 0
    }

    private fun capture(binding: ControllerBinding) {
        val action = listening ?: return
        val lost = bindings.assign(action, binding)
        prefs.saveBindings(bindings)
        snapshot = bindings.snapshot()
        listening = null
        message = "Salvo: " + action.label + " ← " + binding.describe() +
            (if (lost != null) "\nEsse botão estava em \"" + lost.label + "\", que ficou sem botão." else "")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(event)
        val ext = isExternal(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (ext) lastInput = ControllerBinding.KeyBinding(code, event.scanCode).describe()
            if (listening != null) {
                if (!ext && code == KeyEvent.KEYCODE_BACK) { listening = null; message = "Escuta cancelada."; return true }
                capture(ControllerBinding.KeyBinding(code, event.scanCode))
                return true
            }
        }
        if (listening != null || ext) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) || ev.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
                for (axis in Axes.SUPPORTED) {
                    val b = ControllerBinding.fromAxisValue(axis, ev.getAxisValue(axis)) ?: continue
                    lastInput = b.describe()
                    if (listening != null) { capture(b); break }
                }
            }
            return true
        }
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE) || ev.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) return true
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE) || ev.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) return true
        return super.dispatchTouchEvent(ev)
    }

    @Composable
    private fun Screen() {
        Column(
            Modifier.fillMaxSize().background(Color.Black)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)
        ) {
            Text("Calibrar controle", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val l = listening
            Column(
                Modifier.fillMaxWidth()
                    .border(2.dp, if (l != null) Amber else Color(0xFF424242), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                if (l != null) {
                    Text("Aperte o botão ou mova o joystick para:", color = Amber, fontSize = 16.sp)
                    Text(l.label, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text(message, color = Color.White, fontSize = 16.sp)
                }
                if (lastInput.isNotEmpty()) Text("Último recebido: " + lastInput, color = Dim, fontSize = 13.sp)
            }
            Text(
                "Como funciona na gravação:\n" +
                    "• OK: 1º toque inicia (3-2-1 só no começo do roteiro); toque de novo pausa; outro toque continua de onde parou, sem contagem.\n" +
                    "• B: toque curto = volta ao início do take atual (TAKE / CORTE / CENA / BLOCO); se já estiver no começo dele, vai para o anterior.\n" +
                    "• B segurado (~0,6 s) ou dois toques rápidos = volta ao início do roteiro inteiro.\n" +
                    "• Select: abre / fecha as Configurações por cima do texto, sem perder o ponto.\n" +
                    "• Se o gatilho OK não pausar, toque em \"Play / Pausa\" abaixo e aperte o gatilho para gravá-lo.",
                color = Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(PrompterAction.values().toList(), key = { it.name }) { a ->
                    val b = snapshot[a]
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            .background(if (listening == a) Color(0xFF3E2F00) else Color(0xFF151515), RoundedCornerShape(12.dp))
                            .clickable { listening = if (listening == a) null else a }
                            .padding(14.dp)
                    ) {
                        Text(a.label, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(b?.describe() ?: "— sem botão —", color = if (b == null) Color(0xFFFF8A80) else Amber, fontSize = 15.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (listening != null) {
                    BigButton("Cancelar escuta", Gray, Modifier.weight(1f), 14) { listening = null; message = "Escuta cancelada." }
                } else {
                    BigButton("Restaurar padrão Desview T3", Red, Modifier.weight(1f), 14) {
                        bindings = prefs.resetBindings(); snapshot = bindings.snapshot()
                        message = "Padrão Desview T3 restaurado."
                    }
                }
                BigButton("Diagnóstico", Blue, Modifier.weight(1f), 14) {
                    listening = null
                    startActivity(Intent(this@CalibrationActivity, DiagnosticActivity::class.java))
                }
                BigButton("Voltar", Gray, Modifier.weight(1f), 14) { finish() }
            }
        }
    }
}
