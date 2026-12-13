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
import androidx.compose.ui.Alignment
import br.com.caetanomilani.telepromptert3.data.Script
import br.com.caetanomilani.telepromptert3.painel.CachedScript
import br.com.caetanomilani.telepromptert3.painel.Painel
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelSync
import br.com.caetanomilani.telepromptert3.painel.UpdateState
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import br.com.caetanomilani.telepromptert3.data.ScriptStore
import br.com.caetanomilani.telepromptert3.prompter.PrompterActivity
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.GuideOverlay
import br.com.caetanomilani.telepromptert3.ui.HelpButton
import br.com.caetanomilani.telepromptert3.ui.T3Theme
import br.com.caetanomilani.telepromptert3.data.Prefs
import androidx.compose.foundation.layout.Box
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
    /** Guia (?) aberto por cima da tela inicial. */
    private var guideOpen by mutableStateOf(false)
    // Roteiros do painel (cache offline, somente leitura) — separados dos textos avulsos.
    private val painelItems = mutableStateListOf<CachedScript>()
    private var removingPainel by mutableStateOf<CachedScript?>(null)
    private var painelBusy by mutableStateOf(false)
    private var painelMsg by mutableStateOf("")
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.BLACK), SystemBarStyle.dark(AColor.BLACK))
        super.onCreate(savedInstanceState)
        store = ScriptStore(this)
        scripts.addAll(store.ensureSample(this))
        setContent {
            T3Theme {
                Box(Modifier.fillMaxSize()) {
                    if (editing != null) Editor() else Library()
                    if (guideOpen) {
                        BackHandler { guideOpen = false } // Voltar do Android só fecha o Guia
                        val b = remember { Prefs(this@MainActivity).loadBindings() }
                        GuideOverlay(b) { guideOpen = false }
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); reload() }

    private fun reload() {
        scripts.clear(); scripts.addAll(store.load())
        painelItems.clear(); painelItems.addAll(Painel.cacheStore(this).list())
    }

    override fun onDestroy() { io.shutdownNow(); super.onDestroy() }

    /** Relista os projetos no painel e compara o md5 de cada roteiro baixado. Sem internet: usa o cache. */
    private fun checkUpdates() {
        if (painelBusy) return
        painelBusy = true; painelMsg = "Verificando atualizações no painel…"
        val ctx = applicationContext
        io.execute {
            val msg = try {
                val client = Painel.client(ctx)
                if (client == null) "Sem chave do painel: usando as cópias salvas no celular."
                else {
                    val r = PainelSync(client, Painel.cacheStore(ctx)).checkUpdates()
                    val changed = r.count { it.state == UpdateState.CHANGED }
                    val offline = r.count { it.state == UpdateState.OFFLINE }
                    val missing = r.count { it.state == UpdateState.MISSING }
                    when {
                        r.isEmpty() -> "Nenhum roteiro do painel no celular."
                        offline == r.size -> "Sem internet (ou painel fora do ar): usando as cópias salvas no celular."
                        else -> (if (changed > 0) "" + changed + " com atualização disponível." else "Tudo em dia ✓") +
                            (if (missing > 0) " " + missing + " não aparece(m) mais no painel (a cópia do celular continua)." else "") +
                            (if (offline > 0) " " + offline + " sem resposta do painel." else "")
                    }
                }
            } catch (e: PainelException) { e.message ?: "Falha ao consultar o painel." } catch (e: Exception) { "Falha ao consultar o painel." }
            runOnUiThread { painelBusy = false; painelMsg = msg; reload() }
        }
    }

    /** Atualizar: baixa de novo do painel e substitui o cache. */
    private fun updateFromPainel(c: CachedScript) {
        if (painelBusy) return
        painelBusy = true; painelMsg = "Atualizando \"" + c.nome + "\"…"
        val ctx = applicationContext
        io.execute {
            val msg = try {
                val client = Painel.client(ctx) ?: throw PainelException("Configure a chave do painel primeiro.")
                val det = client.projeto(c.space, c.projeto)
                val arq = det.roteiros.firstOrNull { it.id == c.fileId } ?: throw PainelException("Este arquivo não aparece mais no projeto do painel. A cópia do celular continua.")
                PainelSync(client, Painel.cacheStore(ctx)).download(c.space, c.projeto, arq)
                "Atualizado ✓ \"" + c.nome + "\""
            } catch (e: PainelException) { e.message ?: "Falha ao atualizar." } catch (e: Exception) { "Falha ao atualizar." }
            runOnUiThread { painelBusy = false; painelMsg = msg; reload() }
        }
    }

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

    private fun open(s: Script, mode: String) = openId(s.id, mode)

    private fun openId(id: String, mode: String) {
        startActivity(
            Intent(this, PrompterActivity::class.java)
                .putExtra(PrompterActivity.EXTRA_SCRIPT_ID, id)
                .putExtra(PrompterActivity.EXTRA_MODE, mode)
        )
    }

    @Composable
    private fun Library() {
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Teleprompter T3", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                HelpButton(size = 36.dp) { guideOpen = true }
            }
            Text("Versão " + appVersion(this@MainActivity) + " · textos e roteiros salvos neste celular (funcionam offline)", color = Dim, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Calibrar controle", Blue, Modifier.weight(1f), 15) {
                    startActivity(Intent(this@MainActivity, CalibrationActivity::class.java))
                }
                BigButton("Diagnóstico", Gray, Modifier.weight(1f), 15) {
                    startActivity(Intent(this@MainActivity, DiagnosticActivity::class.java))
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("+ Novo texto", Green, Modifier.weight(1f), 17) { editing = Editing(null, "", "") }
                BigButton("Painel (somente leitura)", Color(0xFF4527A0), Modifier.weight(1f), 15) {
                    startActivity(Intent(this@MainActivity, PainelActivity::class.java))
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (painelItems.isNotEmpty()) {
                    item(key = "hdr_painel") {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Do painel", color = Amber, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            BigButton(if (painelBusy) "Verificando…" else "Verificar atualizações", Blue, Modifier, 14) { checkUpdates() }
                        }
                        if (painelMsg.isNotBlank()) Text(painelMsg, color = Color(0xFFA5D6A7), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(painelItems, key = { "p_" + it.fileId }) { c -> PainelCard(c) }
                    item(key = "hdr_avulsos") {
                        Text("Textos avulsos (offline)", color = Amber, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                    }
                }
                if (scripts.isEmpty()) item(key = "vazio") { Text("Nenhum texto ainda. Toque em \"+ Novo texto\".", color = Dim, fontSize = 16.sp) }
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
        removingPainel?.let { c ->
            AlertDialog(
                onDismissRequest = { removingPainel = null },
                title = { Text("Remover do celular?") },
                text = { Text("\"" + c.nome + "\" sai só deste celular. Nada é apagado no painel; dá para baixar de novo depois.") },
                confirmButton = { TextButton(onClick = { Painel.cacheStore(this).remove(c.fileId); removingPainel = null; reload() }) { Text("Remover", color = Color(0xFFFF8A80)) } },
                dismissButton = { TextButton(onClick = { removingPainel = null }) { Text("Cancelar") } },
            )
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

    /** Cartão de um roteiro do painel: somente leitura (sem Editar), selo "offline". */
    @Composable
    private fun PainelCard(c: CachedScript) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 5.dp)
                .background(Color(0xFF14121C), RoundedCornerShape(14.dp)).padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge("offline", Color(0xFF2E7D32))
                if (c.updateAvailable) Badge("Atualização disponível", Color(0xFFB26A00))
            }
            Text(c.nome, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Text(c.projeto, color = Dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Baixado em " + dateFmt.format(Date(c.baixadoEm)) + " · somente leitura", color = Color(0xFF808080), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("▶ Gravar", Green, Modifier.weight(1f), 17) { openId(c.scriptId, PrompterActivity.MODE_RECORD) }
                BigButton("⚙ Configurações", Blue, Modifier.weight(1f), 15) { openId(c.scriptId, PrompterActivity.MODE_SETTINGS) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (c.updateAvailable) BigButton("⬇ Atualizar", Color(0xFFB26A00), Modifier.weight(1f), 15) { updateFromPainel(c) }
                BigButton("Remover do celular", Red, Modifier.weight(1f), 14) { removingPainel = c }
            }
        }
    }

    @Composable
    private fun Badge(text: String, color: Color) {
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 6.dp).background(color, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp))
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
