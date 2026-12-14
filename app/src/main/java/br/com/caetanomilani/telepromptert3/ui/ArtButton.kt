package br.com.caetanomilani.telepromptert3.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Botão com a arte da v0.4.0 (cada arte já traz o rótulo escrito: GRAVAR, TELEPROMPTER, BAIXAR…).
 * Proporção [aspect] (3:2; a BAIXAR é 2:1), nunca menor que 48 dp de altura; o leitor de tela lê [description].
 * [discreto] = cinza e meio apagado (ex.: "baixar de novo" na seção Baixados).
 */
@Composable
fun ArtButton(
    @DrawableRes res: Int, description: String, modifier: Modifier = Modifier,
    aspect: Float = 1.5f, discreto: Boolean = false, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Image(
        painter = painterResource(res),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = if (discreto) 0.55f else 1f,
        colorFilter = if (discreto) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .aspectRatio(aspect)
            .clip(shape)
            .border(1.dp, Color(0xFF2A3A55), shape)
            .clickable(role = Role.Button, onClickLabel = description) { onClick() }
            .semantics { contentDescription = description; role = Role.Button },
    )
}
