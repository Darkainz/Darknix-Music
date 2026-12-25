package org.darknix.music.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

internal object Palette {
    val background = Color(0xFF0E0E12)
    val surface = Color(0xFF1B1B22)
    val surfaceHigh = Color(0xFF2C2C37)
    val accent = Color(0xFFB69CFF)
    val onAccent = Color(0xFF14101F)
    val focus = Color(0xFFFFD54F)
    val text = Color(0xFFF2F1F6)
    val textDim = Color(0xFFA9A7B5)
    val error = Color(0xFFFF8A80)
}

internal object Type {
    val title = TextStyle(color = Palette.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    val heading = TextStyle(color = Palette.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(color = Palette.text, fontSize = 17.sp)
    val detail = TextStyle(color = Palette.textDim, fontSize = 14.sp)
}

@Composable
internal fun Label(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = style.color,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
) = BasicText(
    text = text,
    modifier = modifier,
    style = style.copy(color = color, textAlign = align),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)
