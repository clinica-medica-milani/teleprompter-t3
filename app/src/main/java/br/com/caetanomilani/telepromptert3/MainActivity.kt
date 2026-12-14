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
import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import br.com.caetanomilani.telepromptert3.ui.ArtButton
import br.com.caetanomilani.telepromptert3.core.Acordeao
import br.com.caetanomilani.telepromptert3.core.Indice
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.stateDescription
import br.com.caetanomilani.telepromptert3.data.Script
import br.com.caetanomilani.telepromptert3.painel.CachedScript
import br.com.caetanomilani.telepromptert3.painel.Painel
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.Sincronia
import br.com.caetanomilani.telepromptert3.ui.animacoesDoSistema
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import br.com.caetanomilani.telepromptert3.painel.BibliotecaLogic
import br.com.caetanomilani.telepromptert3.painel.KeyVault
import br.com.caetanomilani.telepromptert3.painel.PainelPrefs
import br.com.caetanomilani.telepromptert3.ui.UpdateWarning
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import br.com.caetanomilani.telepromptert3.data.ScriptStore
import br.com.caetanomilani.telepromptert3.prompter.PrompterActivity
import br.com.caetanomilani.telepromptert3.ui.Amber
import br.com.caetanomilani.telepromptert3.ui.BigButton
import br.com.caetanomilani.telepromptert3.ui.Dim
import br.com.caetanomilani.telepromptert3.ui.Gray
import br.com.caetanomilani.telepromptert3.ui.Green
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

    /** [painelId] != null = cópia de um roteiro do Painel (título fixo; só o texto deste celular muda). */
    private data class Editing(val id: String?, val painelId: String?, val title: String, val body: String)

    private lateinit var store: ScriptStore
    /** Seções do índice: Do Painel · Meus textos · Gravados (core/Indice). */
    private var secoes by mutableStateOf(Indice.Secoes(emptyList(), emptyList(), emptyList()))
    private var temPainel by mutableStateOf(false)
    private var editing by mutableStateOf<Editing?>(null)
    private var deleting by mutableStateOf<Script?>(null)
    /** Guia (?) aberto por cima da tela inicial. */
    private var guideOpen by mutableStateOf(false)
    private var removingPainel by mutableStateOf<CachedScript?>(null)
    /** Ids de roteiros com configuração própria (selo "config. própria" x "segue o padrão"). */
    private var ajustados by mutableStateOf<Set<String>>(emptySet())
    /** Índice: id do único roteiro aberto (null = todos fechados). Ver core/Acordeao. */
    private var aberto by mutableStateOf<String?>(null)
    private var painelBusy by mutableStateOf(false)
    /** Roteiros novos no Painel ainda não baixados: o ☁ pisca enquanto for > 0. */
    private var novosPainel by mutableStateOf(0)
    private var painelMsg by mutableStateOf("")
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
    /** Explicação antes de pedir a permissão de notificações (Android 13+). */
    private var askNotif by mutableStateOf(false)
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        painelMsg = if (ok) "Notificações ligadas ✓ Você será avisado quando um roteiro mudar no Painel."
        else "Sem notificações: os avisos de roteiro atualizado continuam aparecendo dentro do app."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.BLACK), SystemBarStyle.dark(AColor.BLACK))
        super.onCreate(savedInstanceState)
        store = ScriptStore(this)
        store.ensureSample(this)
        // v0.4.3: atualização SEMPRE automática (o usuário nunca precisa tocar em nada): consulta o Painel ao abrir,
        // ao voltar para a frente e a cada 2 min com a tela aberta; com o app fechado, o worker de 15 min (T3App) e o
        // push. Qualquer consulta/baixa, de onde vier, recarrega a lista.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) { autoCheck(); delay(Sincronia.APP_ABERTO_MS) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { Painel.mudou.collect { reload() } }
        }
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

    override fun onResume() {
        super.onResume(); reload()
        if (KeyVault(this).hasKey()) maybeAskNotifications()
    }

    private fun maybeAskNotifications() {
        if (Build.VERSION.SDK_INT < 33 || PainelPrefs(this).notifAsked()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        askNotif = true
    }

    /** Recarrega textos, cópias do Painel e Gravados e monta as seções (core/Indice). */
    private fun reload() {
        val textos = store.load()
        val l = Painel.cacheStore(this).list()
        val p = Prefs(this)
        val cfg = p.configs()
        val ids = textos.map { it.id } + l.map { it.scriptId }
        val g = p.loadGravados()
        val limpo = Indice.limpar(g, ids)
        if (limpo != g) p.saveGravados(limpo) // roteiro apagado: esquece a marca
        secoes = Indice.montar(l, textos, limpo)
        temPainel = l.isNotEmpty()
        novosPainel = if (KeyVault(this).hasKey()) BibliotecaLogic.novosParaBaixar(Painel.cacheStore(this).loadLista(), l) else 0
        ajustados = ids.filter { cfg.ajustado(it) }.toSet()
        aberto = Acordeao.validar(aberto, ids) // apagado: fecha
    }

    override fun onDestroy() { io.shutdownNow(); super.onDestroy() }

    /**
     * Consulta automática e silenciosa da lista do Painel (só com chave; no máximo a cada 30 s): marca as cópias
     * desatualizadas, apaga as que saíram do Painel e notifica roteiro novo/atualizado. A tela recarrega pelo
     * [Painel.mudou]. Sem internet: nada muda, valem as cópias salvas.
     */
    private fun autoCheck() {
        val ctx = applicationContext
        io.execute { try { Painel.consultarSeFaz(ctx) } catch (_: Exception) { } }
    }

    /** Baixar nova versão: baixa de novo do painel e substitui a cópia. */
    private fun updateFromPainel(c: CachedScript) {
        if (painelBusy) return
        painelBusy = true; painelMsg = "Baixando a nova versão de \"" + c.titulo + "\"…"
        val ctx = applicationContext
        io.execute {
            val msg = try {
                Painel.baixar(ctx, c.id, Painel.cacheStore(ctx).loadLista()?.firstOrNull { it.id == c.id })
                "Atualizado ✓ \"" + c.linha + "\""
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

    private fun openId(id: String, mode: String) {
        startActivity(
            Intent(this, PrompterActivity::class.java)
                .putExtra(PrompterActivity.EXTRA_SCRIPT_ID, id)
                .putExtra(PrompterActivity.EXTRA_MODE, mode)
        )
    }

    /** TELEPROMPTER da barra: configuração PADRÃO (vale para roteiros novos e os nunca ajustados). */
    private fun openDefaults() {
        startActivity(Intent(this, PrompterActivity::class.java).putExtra(PrompterActivity.EXTRA_DEFAULTS, true))
    }

    /**
     * Tela principal (v0.4.0):
     * - barra superior FIXA: título + ícones pequenos (Painel ☁, Diagnóstico 🔧, Guia ?) e 3 botões-arte
     *   CALIBRAR CONTROLE · + NOVO TEXTO · TELEPROMPTER (configuração padrão);
     * - lista rolável: roteiros baixados do Painel e textos criados à mão, cada um com 4 botões-arte em grade 2x2:
     *   GRAVAR · TELEPROMPTER (configuração deste roteiro) / EDITAR TEXTO · APAGAR (com confirmação).
     */
    @Composable
    private fun Library() {
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp, vertical = 8.dp)) {
            // ---- Barra superior fixa (em paisagem, tudo numa linha só, para sobrar altura para a lista) ----
            val icons: @Composable () -> Unit = {
                CloudIcon(novosPainel) { startActivity(Intent(this@MainActivity, PainelActivity::class.java)) }
                SmallIcon("🔧", "Diagnóstico do controle") { startActivity(Intent(this@MainActivity, DiagnosticActivity::class.java)) }
                HelpButton(Modifier.padding(start = 6.dp), size = 40.dp) { guideOpen = true }
            }
            val arts: @Composable (Modifier) -> Unit = { m ->
                Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArtButton(R.drawable.btn_calibrar_controle, "Calibrar controle", Modifier.weight(1f)) {
                        startActivity(Intent(this@MainActivity, CalibrationActivity::class.java))
                    }
                    ArtButton(R.drawable.btn_novo_texto, "Novo texto: criar um roteiro à mão", Modifier.weight(1f)) { editing = Editing(null, null, "", "") }
                    ArtButton(R.drawable.btn_teleprompter, "Teleprompter: configuração padrão", Modifier.weight(1f)) { openDefaults() }
                }
            }
            val titulo: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    Text("Teleprompter T3", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("Versão " + appVersion(this@MainActivity), color = Dim, fontSize = 12.sp)
                }
            }
            if (landscape) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    titulo(Modifier.padding(end = 10.dp))
                    arts(Modifier.weight(1f).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 300.dp))
                    icons()
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    titulo(Modifier.weight(1f))
                    icons()
                }
                arts(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 480.dp))
            }
            if (painelMsg.isNotBlank()) Text(painelMsg, color = Color(0xFFA5D6A7), fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF333333)))

            // ---- Lista rolável ----
            val sec = secoes
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (temPainel) {
                    item(key = "hdr_painel") {
                        Text("Do Painel", color = Amber, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp).semantics { heading() })
                    }
                    items(sec.doPainel, key = { "p_" + it.id }) { c -> PainelItem(landscape, c, gravado = false) }
                }
                item(key = "hdr_avulsos") {
                    Text("Meus textos", color = Amber, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp).semantics { heading() })
                }
                if (sec.meusTextos.isEmpty()) item(key = "vazio") { Text("Nenhum texto na lista. Toque em \"+ NOVO TEXTO\".", color = Dim, fontSize = 15.sp) }
                items(sec.meusTextos, key = { it.id }) { s -> TextoItem(landscape, s, gravado = false) }
                if (sec.gravados.isNotEmpty()) {
                    item(key = "hdr_gravados") { GrayDivider("Gravados") }
                    items(sec.gravados, key = { "g_" + it.id }) { g ->
                        when (g) {
                            is Indice.Item.DoPainel -> PainelItem(landscape, g.c, gravado = true)
                            is Indice.Item.Texto -> TextoItem(landscape, g.s, gravado = true)
                        }
                    }
                }
            }
        }
        removingPainel?.let { c ->
            AlertDialog(
                onDismissRequest = { removingPainel = null },
                title = { Text("Apagar do celular?") },
                text = { Text("\"" + c.linha + "\" sai só deste celular, junto com a configuração dele. Nada é apagado no Painel; dá para baixar de novo depois.") },
                confirmButton = { TextButton(onClick = {
                    Painel.cacheStore(this).remove(c.id); Prefs(this).configs().esquecer(c.scriptId); removingPainel = null; reload()
                }) { Text("Apagar", color = Color(0xFFFF8A80)) } },
                dismissButton = { TextButton(onClick = { removingPainel = null }) { Text("Cancelar") } },
            )
        }
        if (askNotif) AlertDialog(
            onDismissRequest = { askNotif = false; PainelPrefs(this).setNotifAsked() },
            title = { Text("Avisos de roteiro atualizado") },
            text = { Text("Quer receber um aviso no celular quando um roteiro do Painel mudar (ou quando chegar um roteiro novo)? Assim você não grava com o texto velho. Na próxima tela, o Android vai pedir a sua permissão.") },
            confirmButton = { TextButton(onClick = {
                askNotif = false; PainelPrefs(this).setNotifAsked()
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }) { Text("Continuar") } },
            dismissButton = { TextButton(onClick = { askNotif = false; PainelPrefs(this).setNotifAsked() }) { Text("Agora não") } },
        )
        deleting?.let { s ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Apagar texto?") },
                text = { Text("\"" + s.title + "\" e a configuração dele serão apagados deste celular.") },
                confirmButton = { TextButton(onClick = { store.delete(s.id); Prefs(this).configs().esquecer(s.id); deleting = null; reload() }) { Text("Apagar", color = Color(0xFFFF8A80)) } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
            )
        }
    }

    @Composable
    private fun PainelItem(landscape: Boolean, c: CachedScript, gravado: Boolean) = RoteiroCard(
        landscape, c.linha, "Baixado em " + dateFmt.format(Date(c.baixadoEm)), c.scriptId,
        badges = listOfNotNull(if (c.editado) "editado" to Color(0xFF6D4C41) else null),
        gravado = gravado,
        outdated = c.desatualizado,
        onUpdate = { updateFromPainel(c) },
        onEdit = { editing = Editing(c.id, c.id, c.linha, Painel.cacheStore(this@MainActivity).readText(c.id) ?: "") },
        onDelete = { removingPainel = c },
    )

    @Composable
    private fun TextoItem(landscape: Boolean, s: Script, gravado: Boolean) = RoteiroCard(
        landscape, s.title, "Atualizado em " + dateFmt.format(Date(s.updatedAt)), s.id,
        badges = emptyList(), gravado = gravado, preview = s.body.replace('\n', ' ').take(140),
        onEdit = { editing = Editing(s.id, null, s.title, s.body) },
        onDelete = { deleting = s },
    )

    /** "Já gravei" / "Voltar para a lista": guarda na hora e recalcula as seções. */
    private fun setGravado(id: String, valor: Boolean) {
        val p = Prefs(this)
        p.saveGravados(if (valor) Indice.marcarGravado(p.loadGravados(), id, System.currentTimeMillis()) else Indice.voltarParaLista(p.loadGravados(), id))
        aberto = null
        reload()
    }

    /** Linha cinza com título (seção "Gravados"). */
    @Composable
    private fun GrayDivider(t: String) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF555555)))
            Text(t, color = Color(0xFF9E9E9E), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp).semantics { heading() })
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF555555)))
        }
    }

    /**
     * Ícone ☁ (Roteiros do Painel). v0.4.3: com roteiro NOVO ainda não baixado, ele PISCA (fundo laranja que pulsa,
     * devagar) e mostra quantos são; para de piscar quando não houver mais nenhum para baixar.
     * Com "Remover animações" ligado no Android, fica aceso parado.
     */
    @Composable
    private fun CloudIcon(novos: Int, onClick: () -> Unit) {
        val desc = if (novos > 0) "Roteiros do Painel: " + novos + (if (novos == 1) " roteiro novo para baixar" else " roteiros novos para baixar") else "Roteiros do Painel"
        if (novos <= 0) { SmallIcon("☁", desc, onClick); return }
        val animar = remember { animacoesDoSistema(this) }
        val a = if (animar) rememberInfiniteTransition(label = "nuvem")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "pisca").value else 1f
        Box(
            Modifier.padding(start = 4.dp).size(48.dp).clip(RoundedCornerShape(12.dp))
                .background(lerp(Color(0xFF3A1A00), Color(0xFFFF6D00), a))
                .border(2.dp, Amber, RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = desc) { onClick() }
                .semantics { contentDescription = desc },
            contentAlignment = Alignment.Center,
        ) {
            Text("☁", fontSize = 22.sp, color = Color.White)
            Text(if (novos > 9) "9+" else novos.toString(), color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).background(Amber, RoundedCornerShape(8.dp)).padding(horizontal = 4.dp))
        }
    }

    /** Ícone pequeno (48 dp de área de toque) da barra superior. */
    @Composable
    private fun SmallIcon(symbol: String, description: String, onClick: () -> Unit) {
        Box(
            Modifier.padding(start = 4.dp).size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1C1C28))
                .clickable(role = Role.Button, onClickLabel = description) { onClick() }
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) { Text(symbol, fontSize = 22.sp, color = Color.White) }
    }

    /**
     * Um roteiro no índice (v0.4.1): BARRA RETRÁTIL. Fechada = uma linha compacta com título · equipe e os selos de
     * aviso (e, se a cópia estiver velha, a faixa piscando logo abaixo). Tocar abre (barra AMARELA) e mostra os
     * detalhes + os 4 botões-arte em grade 2x2; tocar de novo fecha; abrir outro fecha este (core/Acordeao).
     * Em paisagem, os botões ficam à direita dos detalhes.
     */
    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun RoteiroCard(
        landscape: Boolean, title: String, sub: String, scriptId: String, badges: List<Pair<String, Color>>,
        gravado: Boolean = false, preview: String = "", outdated: Boolean = false, onUpdate: (() -> Unit)? = null,
        onEdit: () -> Unit, onDelete: () -> Unit,
    ) {
        val open = Acordeao.estaAberto(aberto, scriptId)
        // Ao abrir: a lista rola até o roteiro aberto caber inteiro (barra + detalhes + botões), se couber na tela.
        val bring = remember { BringIntoViewRequester() }
        LaunchedEffect(open) { if (open) { delay(120); bring.bringIntoView() } }
        val own = ajustados.contains(scriptId)
        val shape = RoundedCornerShape(12.dp)
        Column(
            Modifier.fillMaxWidth().bringIntoViewRequester(bring).padding(vertical = 3.dp)
                .background(if (outdated) Color(0xFF1E1408) else if (gravado) Color(0xFF0E0E0E) else Color(0xFF14121C), shape)
                .then(if (open) Modifier.border(2.dp, Amber, shape) else Modifier)
        ) {
            // ---- Barra (sempre visível) ----
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
                    .background(if (open) Amber else Color.Transparent)
                    .clickable(role = Role.Button, onClickLabel = if (open) "fechar" else "abrir") { aberto = Acordeao.tocar(aberto, scriptId) }
                    .semantics {
                        stateDescription = if (open) "aberto" else "fechado"
                        if (open) collapse { aberto = null; true } else expand { aberto = scriptId; true }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Gravados (v0.4.3): ✔ verde = "validado, já gravei".
                if (gravado) Text("✔", color = if (open) Color(0xFF1B5E20) else Color(0xFF43A047), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 8.dp).semantics { contentDescription = "Validado, já gravei" })
                // Nome INTEIRO (quebra em mais linhas se precisar) · equipe — igual à linha da tela do Painel.
                Text(title, color = if (open) Color.Black else if (gravado) Color(0xFF9A9A9A) else Color.White,
                    fontSize = if (gravado) 15.sp else 17.sp, fontWeight = if (gravado) FontWeight.SemiBold else FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp))
                badges.forEach { (t, c) -> Badge(t, c, Modifier.padding(start = 6.dp)) }
                Text(if (open) "▴" else "▾", color = if (open) Color.Black else Dim, fontSize = 20.sp, modifier = Modifier.padding(start = 8.dp))
            }
            if (outdated) UpdateWarning(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp, top = if (open) 6.dp else 0.dp),
                text = if (open) BibliotecaLogic.AVISO else BibliotecaLogic.AVISO_CURTO, fontSize = 13, compact = !open)
            // ---- Conteúdo (só aberto) ----
            if (open) {
                val info: @Composable () -> Unit = {
                    Badge(if (own) "config. própria" else "segue o padrão", if (own) Color(0xFF00695C) else Color(0xFF333333))
                    if (preview.isNotBlank()) Text(preview, color = Dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    Text(sub, color = Color(0xFF808080), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    if (outdated && onUpdate != null) BigButton("⬇ Baixar nova versão", Color(0xFFB34700), Modifier.fillMaxWidth().padding(top = 6.dp), 15) { onUpdate() }
                    if (landscape) GravadoButton(scriptId, gravado)
                }
                val grid: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArtButton(R.drawable.btn_gravar, "Gravar: " + title, Modifier.weight(1f)) { openId(scriptId, PrompterActivity.MODE_RECORD) }
                            ArtButton(R.drawable.btn_teleprompter, "Teleprompter: configuração deste roteiro", Modifier.weight(1f)) { openId(scriptId, PrompterActivity.MODE_SETTINGS) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArtButton(R.drawable.btn_editar_texto, "Editar texto: " + title, Modifier.weight(1f)) { onEdit() }
                            ArtButton(R.drawable.btn_apagar, "Apagar: " + title, Modifier.weight(1f)) { onDelete() }
                        }
                    }
                }
                val pad = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
                if (landscape) {
                    Row(pad, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) { info() }
                        grid(Modifier.width(240.dp))
                    }
                } else {
                    Column(pad) {
                        info()
                        grid(Modifier.fillMaxWidth().padding(top = 8.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 420.dp))
                        GravadoButton(scriptId, gravado)
                    }
                }
            }
        }
    }

    /** Botão de texto abaixo da grade: "Já gravei" (vai para Gravados) ou "Voltar para a lista" (desfaz). */
    @Composable
    private fun GravadoButton(scriptId: String, gravado: Boolean) {
        BigButton(if (gravado) "↩ Voltar para a lista" else "✓ Já gravei", Color(0xFF2A2A2A),
            Modifier.fillMaxWidth().padding(top = 8.dp), 15) { setGravado(scriptId, !gravado) }
    }

    @Composable
    private fun Badge(text: String, color: Color, modifier: Modifier = Modifier.padding(end = 6.dp)) {
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = modifier.background(color, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp))
    }

    @Composable
    private fun Editor() {
        val e = editing ?: return
        val fromPainel = e.painelId != null
        var title by remember(e) { mutableStateOf(e.title) }
        var body by remember(e) { mutableStateOf(e.body) }
        BackHandler { editing = null }
        Column(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            Text(if (e.id == null) "Novo texto" else "Editar texto", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Título") }, singleLine = true, readOnly = fromPainel,
                textStyle = TextStyle(fontSize = 18.sp, color = if (fromPainel) Dim else Color.White), modifier = Modifier.fillMaxWidth()
            )
            if (fromPainel) Text("Roteiro do Painel: a edição vale só neste celular (nada muda no Painel). \"Baixar nova versão\" ou \"Baixar de novo\" substitui o texto pelo do Painel.", color = Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = body, onValueChange = { body = it }, label = { Text("Texto (cole ou digite; STORY / VÍDEO / CORTE / takes com // e linhas TAKE/CENA/BLOCO ficam destacadas)") },
                textStyle = TextStyle(fontSize = 17.sp, color = Color.White), modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Cancelar", Gray, Modifier.weight(1f)) { editing = null }
                BigButton("Salvar", Green, Modifier.weight(1f)) {
                    if (fromPainel) Painel.cacheStore(this@MainActivity).updateText(e.painelId!!, body)
                    else store.upsert(e.id, title.trim(), body)
                    editing = null; reload()
                }
            }
            Text("Dica: se o teclado não aparecer com o controle ligado, desligue o controle ao editar.", color = Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
