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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import br.com.caetanomilani.telepromptert3.painel.CachedScript
import br.com.caetanomilani.telepromptert3.painel.KeyVault
import br.com.caetanomilani.telepromptert3.painel.Painel
import br.com.caetanomilani.telepromptert3.painel.PainelArquivo
import br.com.caetanomilani.telepromptert3.painel.PainelClient
import br.com.caetanomilani.telepromptert3.painel.PainelContract
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelPrefs
import br.com.caetanomilani.telepromptert3.painel.PainelProjeto
import br.com.caetanomilani.telepromptert3.painel.PainelSync
import br.com.caetanomilani.telepromptert3.painel.ProjetoFiltro
import br.com.caetanomilani.telepromptert3.painel.UrlTransport
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Blue
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
import br.com.caetanomilani.telepromptert3.ui.Red
import br.com.caetanomilani.telepromptert3.ui.T3Theme
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Painel (somente leitura): chave do agente (cifrada no Android Keystore), testar conexão e
 * escolher espaço → projeto → teleprompter*.txt → Baixar (vai para o cache offline).
 * Toda a rede roda fora da thread principal.
 */
class PainelActivity : ComponentActivity() {

    private sealed class Step {
        object Home : Step()
        data class Projects(val space: String) : Step()
        data class Files(val space: String, val projeto: String) : Step()
    }

    private lateinit var vault: KeyVault
    private lateinit var pp: PainelPrefs
    private val io: ExecutorService = Executors.newSingleThreadExecutor()

    private var step by mutableStateOf<Step>(Step.Home)
    private var hasKey by mutableStateOf(false)
    private var maskedKey by mutableStateOf("")
    private var editingKey by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var message by mutableStateOf("")
    private var messageIsError by mutableStateOf(false)
    private val spaces = mutableStateListOf<String>()
    private val projetos = mutableStateListOf<PainelProjeto>()
    private val arquivos = mutableStateListOf<PainelArquivo>()
    private var outrosRoteiros by mutableStateOf(0)
    private val cached = mutableStateListOf<CachedScript>()
    private var confirmDelete by mutableStateOf(false)
    private var nicknameFor by mutableStateOf<String?>(null)
    /** Muda quando um apelido é salvo (redesenha os rótulos dos espaços). */
    private var nickVersion by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.BLACK), SystemBarStyle.dark(AColor.BLACK))
        super.onCreate(savedInstanceState)
        vault = KeyVault(this)
        pp = PainelPrefs(this)
        refreshKeyState()
        spaces.addAll(pp.spaces())
        reloadCache()
        setContent { T3Theme { Screen() } }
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

    private fun reloadCache() { cached.clear(); cached.addAll(Painel.cacheStore(this).list()) }

    private fun info(m: String) { message = m; messageIsError = false }
    private fun error(m: String) { message = m; messageIsError = true }

    /** Roda [work] fora da thread principal com o cliente do painel; [done] volta na thread da tela. */
    private fun <T> bg(work: (PainelClient) -> T, done: (T) -> Unit) {
        if (busy) return
        val key = vault.load()
        if (key == null) { error("Configure a chave do painel primeiro."); return }
        busy = true; info("Consultando o painel…")
        io.execute {
            val r = try { Result.success(work(PainelClient(key, UrlTransport()))) } catch (e: Exception) { Result.failure(e) }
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
        testConnection()
        return true
    }

    private fun testConnection() = bg({ it.eu() }) { eu ->
        pp.saveSpaces(eu.spaces); pp.saveAgentName(eu.nome.ifBlank { eu.agente }); pp.saveRealNames(eu.nomesEspacos)
        spaces.clear(); spaces.addAll(eu.spaces)
        nickVersion++ // redesenha os nomes dos parceiros
        info("Conectado ✓ Agente: " + (eu.nome.ifBlank { eu.agente }) + " · " + eu.spaces.size + (if (eu.spaces.size == 1) " parceiro" else " parceiros"))
    }

    private fun openSpace(space: String) = bg({ it.projetos(space) }) { l ->
        // Só projetos EM DESENVOLVIMENTO (vídeo, sem aprovação e sem vídeo cru): ver ProjetoFiltro.
        val f = ProjetoFiltro.filtrar(l)
        projetos.clear(); projetos.addAll(f)
        step = Step.Projects(space)
        if (f.isEmpty()) info(ProjetoFiltro.VAZIO)
    }

    private fun openProject(space: String, nome: String) = bg({ it.projeto(space, nome) }) { d ->
        arquivos.clear(); arquivos.addAll(d.teleprompters)
        outrosRoteiros = d.roteiros.size - d.teleprompters.size
        step = Step.Files(space, nome)
        if (d.teleprompters.isEmpty()) info("Nenhum arquivo de teleprompter (teleprompter*.txt) nos roteiros deste projeto.")
    }

    private fun download(space: String, projeto: String, a: PainelArquivo) = bg({ c ->
        PainelSync(c, Painel.cacheStore(this)).download(space, projeto, a)
    }) { e ->
        reloadCache()
        info("Baixado ✓ \"" + e.nome + "\" está no celular (seção \"Do painel\" da lista) e funciona sem internet.")
    }

    // ---------------- Tela ----------------

    @Composable
    private fun Screen() {
        BackHandler { goBack() }
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { goBack() }) { Text("‹ Voltar", color = Amber, fontSize = 16.sp) }
                Text("Painel (somente leitura)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                if (busy) CircularProgressIndicator(Modifier.padding(start = 8.dp).height(22.dp), strokeWidth = 2.dp)
            }
            if (message.isNotBlank()) {
                Text(message, color = if (messageIsError) Color(0xFFFF8A80) else Color(0xFFA5D6A7), fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Color(0xFF1A1A1A), RoundedCornerShape(10.dp)).padding(10.dp))
            }
            when (val s = step) {
                Step.Home -> Home()
                is Step.Projects -> Projects(s.space)
                is Step.Files -> Files(s.space, s.projeto)
            }
        }
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar a chave?") },
            text = { Text("A chave sai deste celular. Os roteiros já baixados continuam disponíveis offline.") },
            confirmButton = { TextButton(onClick = {
                vault.clear(); pp.clearAll(); spaces.clear(); refreshKeyState(); confirmDelete = false; info("Chave apagada deste celular.")
            }) { Text("Apagar", color = Color(0xFFFF8A80)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
        nicknameFor?.let { sp ->
            var nick by remember(sp) { mutableStateOf(pp.nickname(sp)) }
            AlertDialog(
                onDismissRequest = { nicknameFor = null },
                title = { Text("Apelido do parceiro") },
                text = {
                    OutlinedTextField(value = nick, onValueChange = { nick = it.take(40) }, singleLine = true, label = { Text("Vazio = usa o nome do painel") })
                },
                confirmButton = { TextButton(onClick = { pp.saveNickname(sp, nick); nicknameFor = null; nickVersion++ }) { Text("Salvar") } },
                dismissButton = { TextButton(onClick = { nicknameFor = null }) { Text("Cancelar") } },
            )
        }
    }

    private fun goBack() {
        message = ""
        when (val s = step) {
            Step.Home -> finish()
            is Step.Projects -> step = Step.Home
            is Step.Files -> step = Step.Projects(s.space)
        }
    }

    @Composable
    private fun Home() {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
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
                        Text("Onde obter: no painel, Configurações → Agente IA → no agente do teleprompter, toque em \"Gerar chave\", escolha o(s) espaço(s), copie a chave pa_… (ela aparece uma vez só) e cole aqui.", color = Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        Text("Chave salva: " + maskedKey + (pp.agentName().takeIf { it.isNotBlank() }?.let { " · agente " + it } ?: ""), color = Dim, fontSize = 14.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BigButton("Testar conexão", Blue, Modifier.weight(1.2f), 14) { testConnection() }
                            BigButton("Trocar chave", Gray, Modifier.weight(1f), 14) { editingKey = true; message = "" }
                            BigButton("Apagar chave", Red, Modifier.weight(1f), 14) { confirmDelete = true }
                        }
                    }
                }
            }
            if (hasKey && !editingKey) {
                item { Section("Parceiros" + if (spaces.isEmpty()) " (toque em Testar conexão)" else "") }
                items(spaces.filter { it.isNotBlank() }, key = { it }) { sp ->
                    Card {
                        Text(nickVersion.let { pp.label(sp) }, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("id " + PainelPrefs.shortId(sp), color = Color(0xFF808080), fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigButton("Abrir projetos", Green, Modifier.weight(1.4f), 15) { openSpace(sp) }
                            BigButton("Apelido", Gray, Modifier.weight(1f), 14) { nicknameFor = sp }
                        }
                    }
                }
            }
            item {
                Text(
                    "Somente leitura: o app só consulta e baixa (GET). Nada é alterado no painel. Roteiros baixados: " + cached.size + ".",
                    color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }

    @Composable
    private fun Projects(space: String) {
        Section("Projetos em desenvolvimento · " + pp.label(space))
        if (projetos.isEmpty() && !busy) Text(ProjetoFiltro.VAZIO, color = Dim, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(projetos, key = { it.nome }) { p ->
                Card(onClick = { openProject(space, p.nome) }) {
                    Text(p.nome, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = listOf(p.data, p.tema, if (p.tipo == "imagem") "imagem" else if (p.tipo == "video") "vídeo" else "").filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, color = Dim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Toque para ver os roteiros de teleprompter", color = Color(0xFF808080), fontSize = 12.sp)
                }
            }
        }
    }

    @Composable
    private fun Files(space: String, projeto: String) {
        Section("Teleprompter · " + projeto)
        LazyColumn(Modifier.fillMaxSize()) {
            items(arquivos, key = { it.id }) { a ->
                val local = cached.firstOrNull { it.fileId == a.id }
                val same = local != null && (a.md5.isBlank() || local.md5.equals(a.md5, ignoreCase = true))
                Card {
                    Text(a.nome, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(
                        listOf(if (a.tamanho > 0) (a.tamanho / 1024.0).let { String.format("%.1f KB", it) } else "", a.alterado.take(16).replace('T', ' '))
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        color = Dim, fontSize = 13.sp
                    )
                    Text(
                        when { local == null -> "Ainda não está no celular"; same -> "✓ Já está no celular (igual ao painel)"; else -> "Atualização disponível" },
                        color = if (local != null && !same) Amber else Color(0xFFA5D6A7), fontSize = 13.sp
                    )
                    BigButton(
                        when { local == null -> "⬇ Baixar"; same -> "Baixar de novo"; else -> "⬇ Atualizar" },
                        if (local != null && same) Gray else Green, Modifier.fillMaxWidth().padding(top = 8.dp), 15
                    ) { download(space, projeto, a) }
                }
            }
            if (outrosRoteiros > 0) item {
                Text(
                    "" + outrosRoteiros + " outro(s) arquivo(s) de roteiro não aparecem aqui: só entram arquivos .txt com \"teleprompter\" no nome.",
                    color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }

    @Composable
    private fun Section(t: String) {
        Text(t, color = Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

    @Composable
    private fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
        var m = Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Color(0xFF141414), RoundedCornerShape(14.dp))
        if (onClick != null) m = m.clickable { onClick() }
        Column(m.padding(14.dp)) { content() }
        Spacer(Modifier.height(0.dp))
    }
}
