package br.com.caetanomilani.telepromptert3.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.core.AppGuide

private val SphereLight = Color(0xFF82C4FF)
private val SphereMid = Color(0xFF1E88E5)
private val SphereDeep = Color(0xFF0B3D91)
private val GuideAccent = Color(0xFF64B5F6)

/**
 * Botão "?" do Guia: pequena esfera azul com brilho especular no topo, borda clara sutil e sombra leve.
 * NUNCA focável (o controle Desview T3 jamais seleciona/clica nele); toque com ripple.
 */
@Composable
fun HelpButton(modifier: Modifier = Modifier, size: Dp = 34.dp, onClick: (() -> Unit)?) {
    Box(
        modifier
            .size(size)
            .shadow(5.dp, CircleShape, clip = false, ambientColor = SphereDeep, spotColor = SphereDeep)
            .clip(CircleShape)
            .drawBehind {
                val w = this.size.width
                val h = this.size.height
                // corpo da esfera: luz vindo de cima-esquerda
                drawCircle(Brush.radialGradient(listOf(SphereLight, SphereMid, SphereDeep), center = Offset(w * 0.38f, h * 0.30f), radius = w * 0.78f))
                // sombreado suave na parte de baixo (volume)
                drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0x55001A40)), center = Offset(w * 0.5f, h * 0.35f), radius = w * 0.62f))
                // brilho especular no topo
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xCCFFFFFF), Color(0x00FFFFFF)), center = Offset(w * 0.40f, h * 0.24f), radius = w * 0.30f),
                    radius = w * 0.30f, center = Offset(w * 0.40f, h * 0.24f),
                )
                // borda clara sutil
                drawCircle(Color(0x8CFFFFFF), radius = w / 2f - 0.75.dp.toPx(), style = Stroke(width = 1.5.dp.toPx()))
            }
            .focusProperties { canFocus = false }
            .semantics { contentDescription = "Guia" }
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text("?", color = Color.White, fontSize = (size.value * 0.56f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

/**
 * Guia completo por CIMA da tela atual (mesma janela: o controle continua sendo tratado pela tela de baixo,
 * que o ignora enquanto o guia está aberto). Rolável, com "Fechar"; toques não passam para o texto.
 */
@Composable
fun GuideOverlay(bindings: BindingMap, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize()
            .background(Color(0xE6000000))
            .pointerInput(Unit) { detectTapGestures { } } // absorve toques: nada chega ao texto atrás
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxSize()
                .background(Color(0xFF121821), RoundedCornerShape(18.dp))
                .border(1.dp, Color(0x332196F3), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HelpButton(size = 28.dp, onClick = null)
                Text(
                    "Guia do Teleprompter T3", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp).verticalScroll(rememberScrollState())) {
                AppGuide.sections(bindings).forEach { sec ->
                    Text(
                        sec.title, color = GuideAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                    )
                    sec.items.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.padding(top = 7.dp).size(6.dp).background(GuideAccent, CircleShape))
                            Text(item, color = Color(0xFFE6E6E6), fontSize = 14.5.sp, lineHeight = 20.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Button(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp).focusProperties { canFocus = false },
                colors = ButtonDefaults.buttonColors(containerColor = SphereMid, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Fechar", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
