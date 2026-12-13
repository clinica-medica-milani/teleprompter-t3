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
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.caetanomilani.telepromptert3.painel.BibliotecaLogic
import br.com.caetanomilani.telepromptert3.painel.KeyVault
import br.com.caetanomilani.telepromptert3.painel.RoteirosWorker
import br.com.caetanomilani.telepromptert3.painel.RoteiroResumo
import br.com.caetanomilani.telepromptert3.painel.Painel
import br.com.caetanomilani.telepromptert3.painel.PainelContract
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelPrefs
import br.com.caetanomilani.telepromptert3.painel.PainelSync
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.T3Theme
import br.com.caetanomilani.telepromptert3.ui.UpdateWarning
import br.com.caetanomilani.telepromptert3.prompter.PrompterActivity
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Roteiros do Painel (somente leitura, v0.4.0): chave do agente (cifrada no Android Keystore), testar conexão e a
 * LISTA ÚNICA da biblioteca do Painel — uma linha por roteiro "<título> · <equipe>".
 * Em cima: desatualizados (aviso piscando) e não baixados. Abaixo da linha cinza "Baixados": os que já estão no celular.
 * Toda a rede roda fora da thread principal.
 */
class PainelActivity : ComponentActivity() {

    private lateinit var vault: KeyVault
    private lateinit var pp: PainelPrefs
    private val io: ExecutorService = Executors.newSingleThreadExecutor()

    private var hasKey by mutableStateOf(false)
    private var maskedKey by mutableStateOf("")
    private var editingKey by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var message by mutableStateOf("")
    private var messageIsError by mutableStateOf(false)
    private var confirmDelete by mutableStateOf(false)
    /** Última lista do Painel (null = nunca consultada / sem chave). */
    private var remotos: List<RoteiroResumo>? = null
    private var lista by mutableStateOf(BibliotecaLogic.Lista(emptyList(), emptyList()))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.BLACK), SystemBarStyle.dark(AColor.BLACK))
        super.onCreate(savedInstanceState)
        vault = KeyVault(this)
        pp = PainelPrefs(this)
        refreshKeyState()
        remotos = if (hasKey) Painel.cacheStore(this).loadLista() else null
        rebuildList()
        setContent { T3Theme { Screen() } }
        if (hasKey) refresh(quiet = true)
    }

    override fun onResume() { super.onResume(); rebuildList() }

    override fun onDestroy() { io.shutdownNow(); super.onDestroy() }

    /** Ignora botões e "mouse" do controle aqui (evita toques fantasmas). */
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

    private fun refreshKeyState() {
        val k = vault.load()
        hasKey = k != null
        maskedKey = k?.let { PainelContract.maskKey(it) } ?: ""
        if (k == null && vault.hasKey()) {
            // Cifrado ilegível (ex.: app reinstalado): limpa para pedir a chave de novo.
            vault.clear()
        }
    }

    private fun rebuildList() { lista = BibliotecaLogic.montar(remotos, Painel.cacheStore(this).list()) }

    private fun info(m: String) { message = m; messageIsError = false }
    private fun error(m: String) { message = m; messageIsError = true }

    /** Roda [work] fora da thread principal; [done] volta na thread da tela. */
    private fun <T> bg(work: () -> T, done: (T) -> Unit) {
        if (busy) return
        if (!hasKey) { error("Configure a chave do painel primeiro."); return }
        busy = true; info("Consultando o painel…")
        io.execute {
            val r = try { Result.success(work()) } catch (e: Exception) { Result.failure(e) }
            runOnUiThread {
                busy = false
                r.onSuccess { message = ""; done(it) }
                r.onFailure { e -> error((e as? PainelException)?.message ?: "Falha inesperada: " + (e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    private fun saveKey(raw: String): Boolean {
        val k = PainelContract.cleanKey(raw)
        if (!PainelContract.isValidKey(k)) {
            error("Formato inválido. A chave começa com pa_ e tem de 23 a 83 caracteres (letras, números, _ ou -).")
            return false
        }
        try { vault.save(k) } catch (e: Exception) { error("Não foi possível guardar a chave com segurança neste celular."); return false }
        editingKey = false
        refreshKeyState()
        // Chave nova: esquece a lista/avisos da chave anterior (as cópias baixadas ficam).
        Painel.cacheStore(this).forgetRemote(); remotos = null; rebuildList()
        RoteirosWorker.agendar(this)
        refresh(quiet = false)
        return true
    }

    /** "Testar conexão" e "Atualizar lista": a mesma consulta (GET teleprompter). */
    private fun refresh(quiet: Boolean) {
        val ctx = applicationContext
        bg({ PainelSync(Painel.client(ctx), Painel.cacheStore(ctx)).consultar() }) { r ->
            val e = r.erro
            if (r.remotos != null) {
                remotos = r.remotos
                rebuildList()
                if (!quiet) info("Conectado ✓ " + r.remotos.size + (if (r.remotos.size == 1) " roteiro disponível" else " roteiros disponíveis") + " no Painel.")
            } else if (e != null) {
                rebuildList()
                error((e.message ?: "Falha ao consultar o painel.") + (if (e.offline) "" else " Os roteiros já baixados continuam no celular."))
            }
        }
    }

    private fun download(l: BibliotecaLogic.Linha) {
        val ctx = applicationContext
        bg({ PainelSync(Painel.client(ctx), Painel.cacheStore(ctx)).download(l.id, l.remoto) }) { c ->
            rebuildList()
            info("Baixado ✓ \"" + c.linha + "\" está no celular (em \"Baixados\") e funciona sem internet.")
        }
    }

    private fun gravar(l: BibliotecaLogic.Linha) {
        val c = l.local ?: return
        startActivity(Intent(this, PrompterActivity::class.java)
            .putExtra(PrompterActivity.EXTRA_SCRIPT_ID, c.scriptId)
            .putExtra(PrompterActivity.EXTRA_MODE, PrompterActivity.MODE_RECORD))
    }

    // ---------------- Tela ----------------

    @Composable
    private fun Screen() {
        BackHandler { finish() }
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { finish() }) { Text("‹ Voltar", color = Amber, fontSize = 16.sp) }
                Text("Roteiros do Painel", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                if (busy) CircularProgressIndicator(Modifier.padding(start = 8.dp).height(22.dp), strokeWidth = 2.dp)
            }
            if (message.isNotBlank()) {
                Text(message, color = if (messageIsError) Color(0xFFFF8A80) else Color(0xFFA5D6A7), fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp)).padding(10.dp))
            }
            Home()
        }
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar a chave?") },
            text = { Text("A chave sai deste celular. Os roteiros já baixados continuam disponíveis offline.") },
            confirmButton = { TextButton(onClick = {
                vault.clear(); pp.clearAll(); Painel.cacheStore(this).forgetRemote(); RoteirosWorker.cancelar(this)
                remotos = null; refreshKeyState(); rebuildList(); confirmDelete = false; info("Chave apagada deste celular.")
            }) { Text("Apagar", color = Color(0xFFFF8A80)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }

    @Composable
    private fun Home() {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "chave") {
                Card {
                    Text("Chave do agente", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (!hasKey || editingKey) {
                        var raw by remember { mutableStateOf("") }
                        Text("Cole a chave somente-leitura do agente (começa com pa_). Ela fica cifrada neste celular e nunca é mostrada inteira.", color = Dim, fontSize = 13.sp)
                        OutlinedTextField(
                            value = raw, onValueChange = { raw = it }, singleLine = true,
                            label = { Text("Chave pa_…") }, visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                            textStyle = TextStyle(fontSize = 16.sp, color = Color.White), modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (editingKey) BigButton("Cancelar", Gray, Modifier.weight(1f), 15) { editingKey = false; message = "" }
                            BigButton("Salvar e testar", Green, Modifier.weight(1f), 15) { if (saveKey(raw)) raw = "" }
                        }
                        Text("Onde obter: no painel, Configurações → Agente IA → no agente do teleprompter, toque em \"Gerar chave\", copie a chave pa_… (ela aparece uma vez só) e cole aqui.", color = Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        Text("Chave salva: " + maskedKey, color = Dim, fontSize = 14.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BigButton("Testar conexão", Blue, Modifier.weight(1.2f), 14) { refresh(quiet = false) }
                            BigButton("Trocar chave", Gray, Modifier.weight(1f), 14) { editingKey = true; message = "" }
                            BigButton("Apagar chave", Red, Modifier.weight(1f), 14) { confirmDelete = true }
                        }
                    }
                }
            }
            val l = lista
            if (hasKey && !editingKey) {
                item(key = "hdr_lista") {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Para baixar", color = Amber, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).semantics { heading() })
                        BigButton(if (busy) "Consultando…" else "Atualizar lista", Blue, Modifier, 14) { refresh(quiet = false) }
                    }
                }
                if (l.topo.isEmpty()) item(key = "vazio_topo") {
                    Text(
                        if (remotos == null) "Toque em \"Atualizar lista\" para ver os roteiros do Painel."
                        else "Nada novo para baixar. Os roteiros que você já baixou estão em \"Baixados\".",
                        color = Dim, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            items(if (hasKey && !editingKey) l.topo else emptyList(), key = { "t_" + it.id }) { r -> TopRow(r) }
            if (l.baixados.isNotEmpty() && !editingKey) {
                item(key = "hdr_baixados") { BaixadosDivider() }
                items(l.baixados, key = { "b_" + it.id }) { r -> BaixadoRow(r) }
            }
            item(key = "rodape") {
                Text(
                    "Somente leitura: o app só consulta e baixa (GET). Nada é alterado no painel. Roteiro aprovado ou apagado no Painel sai da lista, mas a cópia baixada continua no celular.",
                    color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }

    /** Linha cinza com o título "Baixados". */
    @Composable
    private fun BaixadosDivider() {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF555555)))
            Text("Baixados", color = Color(0xFF9E9E9E), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp).semantics { heading() })
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF555555)))
        }
    }

    /** Em cima: não baixado (Baixar) ou desatualizado (aviso piscando + Baixar nova versão). */
    @Composable
    private fun TopRow(r: BibliotecaLogic.Linha) {
        val velho = r.estado == BibliotecaLogic.Estado.DESATUALIZADO
        Card {
            Text(r.texto, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (velho) UpdateWarning(Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(if (velho) "⬇ Baixar nova versão" else "⬇ Baixar", Green, Modifier.weight(1.4f), 15) { download(r) }
                if (velho) BigButton("▶ Gravar a velha", Gray, Modifier.weight(1f), 13) { gravar(r) }
            }
        }
    }

    /** Baixados (em dia ou que saíram do Painel): Gravar e Baixar de novo. */
    @Composable
    private fun BaixadoRow(r: BibliotecaLogic.Linha) {
        val fora = r.estado == BibliotecaLogic.Estado.FORA_DO_PAINEL
        Card {
            Text(r.texto, color = Color(0xFFD0D0D0), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (fora) Text(BibliotecaLogic.FORA, color = Color(0xFF9E9E9E), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("▶ Gravar", Green, Modifier.weight(1f), 15) { gravar(r) }
                if (!fora && hasKey) BigButton("Baixar de novo", Gray, Modifier.weight(1f), 14) { download(r) }
            }
        }
    }

    @Composable
    private fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
        var m = Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Color(0xFF141414), RoundedCornerShape(14.dp))
        if (onClick != null) m = m.clickable { onClick() }
        Column(m.padding(14.dp)) { content() }
        Spacer(Modifier.height(0.dp))
    }
}
