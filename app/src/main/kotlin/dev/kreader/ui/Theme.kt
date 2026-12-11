package dev.kreader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kreader.data.ColorTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

/** The colours of the chosen [ColorTheme]. Read from composition, so a change repaints everything. */
class Palette(val accent: Color, val page: Color, val surface: Color, val ink: Color) {
    companion object {
        var theme by mutableStateOf(ColorTheme.EMBER)

        fun of(t: ColorTheme) = when (t) {
            ColorTheme.EMBER -> Palette(Color(0xFFF58B4C), Color(0xFF202228), Color(0xFF2B2D35), Color(0xFFEDE3D3))
            ColorTheme.OCEAN -> Palette(Color(0xFF5CC8F0), Color(0xFF16202B), Color(0xFF212E3C), Color(0xFFDCE9F2))
            ColorTheme.FOREST -> Palette(Color(0xFF8FD18A), Color(0xFF1A211C), Color(0xFF263028), Color(0xFFE0EAD9))
            ColorTheme.ROSE -> Palette(Color(0xFFF28DB2), Color(0xFF241B22), Color(0xFF33262F), Color(0xFFF3E3EA))
            ColorTheme.BLACK -> Palette(Color(0xFFF58B4C), Color(0xFF000000), Color(0xFF14141A), Color(0xFFEDE3D3))
        }
    }
}

val Accent: Color get() = Palette.of(Palette.theme).accent
val Ink: Color get() = Palette.of(Palette.theme).ink
val InkDim = Color(0xFF9A9A9F)
val Page: Color get() = Palette.of(Palette.theme).page
val Surface: Color get() = Palette.of(Palette.theme).surface

private fun colors() = darkColorScheme(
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

private fun typography() = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 28.sp, color = Ink),
    titleMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 20.sp, color = Ink),
    bodyLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 17.sp, color = Ink),
    bodyMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 15.sp, color = Ink),
)

@Composable
fun KReaderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors(), typography = typography(), content = content)
}
