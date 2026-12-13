package br.com.caetanomilani.telepromptert3.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.caetanomilani.telepromptert3.core.Animacoes
import br.com.caetanomilani.telepromptert3.painel.BibliotecaLogic

val WarnOrange = Color(0xFFFF6D00)

fun animacoesDoSistema(ctx: Context): Boolean = Animacoes.ligadas(
    try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE) } catch (_: Exception) { null }
)

/**
 * Aviso piscando "Roteiro atualizado no Painel — o baixado está velho, baixe a nova versão".
 * Fundo laranja que pulsa, borda amarela, texto branco; pisca devagar (≈1 vez por segundo, nunca rápido demais).
 * Leitor de tela: lê o aviso inteiro (contentDescription + região "viva").
 * Com "Remover animações" ligado no Android, fica parado (estático), com a mesma cor e texto.
 */
@Composable
fun UpdateWarning(
    modifier: Modifier = Modifier, text: String = BibliotecaLogic.AVISO, fontSize: Int = 14,
    /** Uma linha só (barra fechada do índice); o leitor de tela continua lendo o aviso completo. */
    compact: Boolean = false,
) {
    val ctx = LocalContext.current
    val animar = remember { animacoesDoSistema(ctx) }
    val a = if (animar) {
        val t = rememberInfiniteTransition(label = "aviso")
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "alpha").value
    } else 0.6f
    Box(
        modifier.fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "Atenção: " + BibliotecaLogic.AVISO; liveRegion = LiveRegionMode.Polite }
            // Pisca o FUNDO (o texto branco fica sempre legível).
            .background(lerp(Color(0xFF3A1A00), Color(0xFFB34700), a), RoundedCornerShape(10.dp))
            .border(2.dp, Amber, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = if (compact) 3.dp else 8.dp)
    ) {
        Text("⚠ " + text, color = Color.White, fontSize = fontSize.sp, fontWeight = FontWeight.Bold,
            maxLines = if (compact) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
    }
}
