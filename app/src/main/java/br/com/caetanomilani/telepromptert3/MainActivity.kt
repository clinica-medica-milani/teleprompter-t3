package br.com.caetanomilani.telepromptert3

import android.content.Intent
import android.graphics.Color as AColor
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.caetanomilani.telepromptert3.data.Script
import br.com.caetanomilani.telepromptert3.data.ScriptStore
import br.com.caetanomilani.telepromptert3.prompter.PrompterActivity
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.T3Theme
import br.com.caetanomilani.telepromptert3.ui.appVersion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tela inicial: biblioteca de textos avulsos guardados só no celular (offline). */
class MainActivity : ComponentActivity() {

    private data class Editing(val id: String?, val title: String, val body: String)

    private lateinit var store: ScriptStore
    private val scripts = mutableStateListOf<Script>()
    private var editing by mutableStateOf<Editing?>(null)
    private var deleting by mutableStateOf<Script?>(null)
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.BLACK), SystemBarStyle.dark(AColor.BLACK))
        super.onCreate(savedInstanceState)
        store = ScriptStore(this)
        scripts.addAll(store.ensureSample(this))
        setContent { T3Theme { if (editing != null) Editor() else Library() } }
    }

    override fun onResume() { super.onResume(); reload() }

    private fun reload() { scripts.clear(); scripts.addAll(store.load()) }

    /** Ignora botões e "mouse" do controle aqui (evita toques fantasmas e Voltar acidental). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val d = event.device
        val fromController = d != null && !d.isVirtual &&
            (d.sources and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK)) != 0
        if (fromController && event.keyCode != KeyEvent.KEYCODE_POWER) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) || ev.isFromSource(InputDevice.SOURCE_MOUSE)) return true
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE)) return true
        return super.dispatchTouchEvent(ev)
    }

    private fun open(s: Script, mode: String) {
        startActivity(
            Intent(this, PrompterActivity::class.java)
                .putExtra(PrompterActivity.EXTRA_SCRIPT_ID, s.id)
                .putExtra(PrompterActivity.EXTRA_MODE, mode)
        )
    }

    @Composable
    private fun Library() {
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            Text("Teleprompter T3", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Versão " + appVersion(this@MainActivity) + " · textos salvos só neste celular", color = Dim, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Calibrar controle", Blue, Modifier.weight(1f), 15) {
                    startActivity(Intent(this@MainActivity, CalibrationActivity::class.java))
                }
                BigButton("Diagnóstico", Gray, Modifier.weight(1f), 15) {
                    startActivity(Intent(this@MainActivity, DiagnosticActivity::class.java))
                }
            }
            BigButton("+ Novo texto", Green, Modifier.fillMaxWidth(), 18) { editing = Editing(null, "", "") }
            Spacer(Modifier.height(10.dp))
            if (scripts.isEmpty()) Text("Nenhum texto ainda. Toque em \"+ Novo texto\".", color = Dim, fontSize = 16.sp)
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(scripts, key = { it.id }) { s ->
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp)
                            .background(Color(0xFF141414), RoundedCornerShape(14.dp)).padding(14.dp)
                    ) {
                        Text(s.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(s.body.replace('\n', ' ').take(140), color = Dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Atualizado em " + dateFmt.format(Date(s.updatedAt)), color = Color(0xFF808080), fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigButton("▶ Gravar", Green, Modifier.weight(1f), 17) { open(s, PrompterActivity.MODE_RECORD) }
                            BigButton("⚙ Configurações", Blue, Modifier.weight(1f), 15) { open(s, PrompterActivity.MODE_SETTINGS) }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigButton("✎ Editar", Gray, Modifier.weight(1f), 15) { editing = Editing(s.id, s.title, s.body) }
                            BigButton("🗑 Excluir", Red, Modifier.weight(1f), 15) { deleting = s }
                        }
                    }
                }
            }
        }
        deleting?.let { s ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Excluir texto?") },
                text = { Text("\"" + s.title + "\" será apagado deste celular.") },
                confirmButton = { TextButton(onClick = { store.delete(s.id); deleting = null; reload() }) { Text("Excluir", color = Color(0xFFFF8A80)) } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
            )
        }
    }

    @Composable
    private fun Editor() {
        val e = editing ?: return
        var title by remember(e) { mutableStateOf(e.title) }
        var body by remember(e) { mutableStateOf(e.body) }
        BackHandler { editing = null }
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            Text(if (e.id == null) "Novo texto" else "Editar texto", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Título") }, singleLine = true,
                textStyle = TextStyle(fontSize = 18.sp, color = Color.White), modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = body, onValueChange = { body = it }, label = { Text("Texto (cole ou digite; linhas com TAKE/CENA/CORTE/BLOCO ficam destacadas)") },
                textStyle = TextStyle(fontSize = 17.sp, color = Color.White), modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Cancelar", Gray, Modifier.weight(1f)) { editing = null }
                BigButton("Salvar", Green, Modifier.weight(1f)) {
                    store.upsert(e.id, title.trim(), body); editing = null; reload()
                }
            }
            Text("Dica: se o teclado não aparecer com o controle ligado, desligue o controle ao editar.", color = Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
