package dev.kreader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

val Accent = Color(0xFFF58B4C)
val Ink = Color(0xFFEDE3D3)
val InkDim = Color(0xFF9A9A9F)
val Page = Color(0xFF202228)
val Surface = Color(0xFF2B2D35)

private val colors = darkColorScheme(
    primary = Accent,
    onPrimary = Page,
    background = Page,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    surfaceVariant = Surface,
    onSurfaceVariant = InkDim,
    error = Color(0xFFFF8A80),
)

private val typography = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 28.sp, color = Ink),
    titleMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 20.sp, color = Ink),
    bodyLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 17.sp, color = Ink),
    bodyMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 15.sp, color = Ink),
)

@Composable
fun KReaderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
