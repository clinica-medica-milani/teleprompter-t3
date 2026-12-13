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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Botão com a arte da v0.4.0 (cada arte já traz o rótulo escrito: GRAVAR, TELEPROMPTER…).
 * Proporção 3:2, nunca menor que 48 dp de altura; o leitor de tela lê [description].
 */
@Composable
fun ArtButton(@DrawableRes res: Int, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Image(
        painter = painterResource(res),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .heightIn(min = 48.dp)
            .aspectRatio(1.5f)
            .clip(shape)
            .border(1.dp, Color(0xFF2A3A55), shape)
            .clickable(role = Role.Button, onClickLabel = description) { onClick() }
            .semantics { contentDescription = description; role = Role.Button },
    )
}
