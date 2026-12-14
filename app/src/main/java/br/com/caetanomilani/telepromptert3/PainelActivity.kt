package br.com.caetanomilani.telepromptert3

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
import br.com.caetanomilani.telepromptert3.painel.PainelPush
import br.com.caetanomilani.telepromptert3.painel.Sincronia
import br.com.caetanomilani.telepromptert3.ui.ArtButton
import androidx.compose.foundation.layout.width
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.T3Theme
import br.com.caetanomilani.telepromptert3.ui.UpdateWarning
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
    /** Menu da engrenagem ⚙ (Testar conexão / Trocar chave / Apagar chave). */
    private var menuOpen by mutableStateOf(false)
    /** Aviso imediato (push) já ligado neste celular? Mostrado no menu ⚙. */
    private var pushLigado by mutableStateOf(false)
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
        // v0.4.3: atualização SEMPRE automática — ao abrir, ao voltar para a frente e a cada 2 min com a tela aberta
        // (o ⟳ fica só de reserva). Qualquer consulta/baixa (worker de 15 min, push, tela inicial) recarrega a lista.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) { autoRefresh(); delay(Sincronia.APP_ABERTO_MS) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { Painel.mudou.collect { reloadFromDisk() } }
        }
    }

    /** Relê a última lista guardada e as cópias (depois de qualquer consulta ou baixa, de qualquer lugar do app). */
    private fun reloadFromDisk() {
        refreshKeyState()
        remotos = if (hasKey) Painel.cacheStore(this).loadLista() else null
        rebuildList()
        pushLigado = PainelPush.ligado(this)
    }

    /** Consulta automática e silenciosa (só com chave; no máximo a cada 30 s). */
    private fun autoRefresh() {
        if (!hasKey || busy) return
        val ctx = applicationContext
        io.execute {
            val r = try { Painel.consultarSeFaz(ctx) } catch (_: Exception) { null }
            val e = r?.erro
            if (e != null && !e.offline) runOnUiThread { error((e.message ?: "Falha ao consultar o painel.") + " Os roteiros já baixados continuam no celular.") }
        }
    }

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

    /** "Testar conexão" e ⟳ (reserva): a mesma consulta (GET teleprompter), com mensagem. */
    private fun refresh(quiet: Boolean) {
        val ctx = applicationContext
        bg({ Painel.consultarENotificar(ctx) }) { r ->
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
        bg({ Painel.baixar(ctx, l.id, l.remoto) }) { c ->
            rebuildList()
            info("Baixado ✓ \"" + c.linha + "\" está no celular (em \"Baixados\") e funciona sem internet.")
        }
    }

    // ---------------- Tela ----------------

    /**
     * v0.4.2: tela ENXUTA, só para ver a relação e baixar. Barra: Voltar · título · ⟳ (reserva: a lista já se atualiza
     * sozinha) · ⚙ (menu com Testar conexão / Trocar chave / Apagar chave). Cada roteiro = uma linha (nome inteiro ·
     * equipe) + o botão-arte BAIXAR (v0.4.3).
     * Sem chave salva (ou "Trocar chave"), o campo da chave aparece direto no topo.
     */
    @Composable
    private fun Screen() {
        BackHandler { finish() }
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { finish() }) { Text("‹ Voltar", color = Amber, fontSize = 15.sp) }
                Text("Roteiros do Painel", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                if (busy) CircularProgressIndicator(Modifier.padding(horizontal = 6.dp).size(20.dp), strokeWidth = 2.dp)
                if (hasKey) {
                    TinyIcon("⟳", "Atualizar a lista agora (ela já se atualiza sozinha)") { refresh(quiet = false) }
                    Box {
                        TinyIcon("⚙", "Chave do Painel: testar, trocar ou apagar") { menuOpen = true }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Chave salva: " + maskedKey, color = Dim, fontSize = 13.sp) }, onClick = {}, enabled = false)
                            DropdownMenuItem(text = {
                                Text(if (pushLigado) "Aviso imediato do Painel: ligado" else "Aviso imediato: aguardando o Painel (o app confere sozinho a cada 15 min)",
                                    color = Dim, fontSize = 12.sp)
                            }, onClick = {}, enabled = false)
                            DropdownMenuItem(text = { Text("Testar conexão") }, onClick = { menuOpen = false; refresh(quiet = false) })
                            DropdownMenuItem(text = { Text("Trocar chave") }, onClick = { menuOpen = false; editingKey = true; message = "" })
                            DropdownMenuItem(text = { Text("Apagar chave", color = Color(0xFFFF8A80)) }, onClick = { menuOpen = false; confirmDelete = true })
                        }
                    }
                }
            }
            if (message.isNotBlank()) {
                Text(message, color = if (messageIsError) Color(0xFFFF8A80) else Color(0xFFA5D6A7), fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp)).padding(8.dp))
            }
            Home()
        }
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar a chave?") },
            text = { Text("A chave sai deste celular. Os roteiros já baixados continuam disponíveis offline.") },
            confirmButton = { TextButton(onClick = {
                PainelPush.desligar(this)
                vault.clear(); pp.clearAll(); Painel.cacheStore(this).forgetRemote(); RoteirosWorker.cancelar(this)
                remotos = null; refreshKeyState(); rebuildList(); confirmDelete = false; info("Chave apagada deste celular.")
            }) { Text("Apagar", color = Color(0xFFFF8A80)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }

    /** Ícone pequeno da barra (área de toque de 48 dp). */
    @Composable
    private fun TinyIcon(symbol: String, description: String, onClick: () -> Unit) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClickLabel = description) { onClick() }
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) { Text(symbol, color = Color.White, fontSize = 22.sp) }
    }

    @Composable
    private fun Home() {
        LazyColumn(Modifier.fillMaxSize()) {
            if (!hasKey || editingKey) item(key = "chave") { KeyCard() }
            val l = lista
            if (hasKey && !editingKey) {
                if (l.topo.isEmpty()) item(key = "vazio_topo") {
                    Text(
                        if (remotos == null) "Buscando os roteiros do Painel…"
                        else "Nada novo para baixar.",
                        color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                items(l.topo, key = { "t_" + it.id }) { r -> Linha(r, baixado = false) }
            }
            if (l.baixados.isNotEmpty() && !editingKey) {
                item(key = "hdr_baixados") { BaixadosDivider() }
                items(l.baixados, key = { "b_" + it.id }) { r -> Linha(r, baixado = true) }
            }
            item(key = "rodape") {
                Text(
                    "Somente leitura: o app só consulta e baixa. A lista se atualiza sozinha. Para gravar, use a tela inicial. Roteiro aprovado ou apagado no Painel some daqui e do celular na atualização seguinte.",
                    color = Color(0xFF707070), fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }

    /** Campo da chave: aparece direto quando não há chave salva, ou em "Trocar chave". */
    @Composable
    private fun KeyCard() {
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Color(0xFF141414), RoundedCornerShape(14.dp)).padding(14.dp)) {
            var raw by remember { mutableStateOf("") }
            Text("Chave do agente", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
        }
    }

    /** Linha cinza com o título "Baixados". */
    @Composable
    private fun BaixadosDivider() {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF444444)))
            Text("Baixados", color = Color(0xFF8A8A8A), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp).semantics { heading() })
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF444444)))
        }
    }

    /**
     * Um roteiro = uma linha: nome inteiro · equipe (quebra em mais linhas se precisar) + botão-arte BAIXAR (v0.4.3,
     * colorido, no estilo das outras artes). Em cima (a baixar): texto branco e botão grande. Em Baixados: cinza,
     * menor, e o BAIXAR (baixar de novo) menor e apagado. Versão nova: aviso piscando compacto embaixo.
     */
    @Composable
    private fun Linha(r: BibliotecaLogic.Linha, baixado: Boolean) {
        val velho = r.estado == BibliotecaLogic.Estado.DESATUALIZADO
        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.texto,
                    color = if (baixado) Color(0xFF8A8A8A) else Color.White,
                    fontSize = if (baixado) 13.sp else 15.sp,
                    fontWeight = if (baixado) FontWeight.Normal else FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp, horizontal = 2.dp),
                )
                ArtButton(R.drawable.btn_baixar,
                    (if (velho) "Baixar a nova versão de " else if (baixado) "Baixar de novo " else "Baixar ") + r.texto,
                    Modifier.padding(start = 8.dp, top = 3.dp, bottom = 3.dp).width(if (baixado) 96.dp else 128.dp),
                    aspect = 2f, discreto = baixado) { download(r) }
            }
            if (velho) UpdateWarning(Modifier.padding(bottom = 4.dp), text = BibliotecaLogic.AVISO_CURTO, fontSize = 12, compact = true)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E1E1E)))
        }
    }
}
