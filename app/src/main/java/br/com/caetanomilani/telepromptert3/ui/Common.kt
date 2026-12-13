package br.com.caetanomilani.telepromptert3.ui

import android.app.Activity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Amber = Color(0xFFFFD54F)
val Green = Color(0xFF2E7D32)
val Blue = Color(0xFF1565C0)
val Gray = Color(0xFF333333)
val Red = Color(0xFFC62828)
val Dim = Color(0xFFB0B0B0)

@Composable
fun T3Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color.Black, surface = Color(0xFF121212), primary = Amber, onPrimary = Color.Black,
            secondary = Color(0xFF80D8FF), onBackground = Color.White, onSurface = Color.White,
        ),
        content = content,
    )
}

@Composable
fun BigButton(label: String, color: Color, modifier: Modifier = Modifier, fontSize: Int = 16, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        shape = RoundedCornerShape(12.dp)
    ) { Text(label, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (v, label) ->
            BigButton(label, if (v == selected) Color(0xFF00695C) else Gray, Modifier.weight(1f), fontSize = 14) { onSelect(v) }
        }
    }
}

fun appVersion(a: Activity): String = try {
    a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?"
} catch (_: Exception) { "?" }
