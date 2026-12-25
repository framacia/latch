package app.latch.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.latch.R

/** Painted door, brass hardware, ticket stock. */
object Ink {
    val Pine = Color(0xFF0F1C16)
    val Moss = Color(0xFF1A2C23)
    val Fern = Color(0xFF2B4538)
    val Strap = Color(0xFF3D5E4D)
    val Lichen = Color(0xFFB4CBA4)
    val Brass = Color(0xFFD9A94A)
    val BrassLight = Color(0xFFF0D596)
    val BrassDark = Color(0xFF9C7328)
    val Brick = Color(0xFFE5806C)
    val BrickDeep = Color(0xFFB4402F)
    val Stock = Color(0xFFF0E9D3)
    val StockShade = Color(0xFFD8CFB4)
    val OnStock = Color(0xFF1E2620)
    val OnStockMuted = Color(0xFF666A57)
    val Text = Color(0xFFECEFE4)
    val Muted = Color(0xFF9DB0A3)
}

val Serif = FontFamily(Font(R.font.young_serif))
val Sans = FontFamily(
    Font(R.font.schibsted_400, FontWeight.Normal),
    Font(R.font.schibsted_500, FontWeight.Medium),
    Font(R.font.schibsted_700, FontWeight.Bold),
)

private fun serif(size: Int, line: Int) = TextStyle(fontFamily = Serif, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.01).em)
private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type = Typography(
    displayLarge = serif(68, 72),
    displayMedium = serif(44, 48),
    headlineLarge = serif(34, 40),
    headlineMedium = serif(26, 32),
    titleLarge = serif(21, 28),
    titleMedium = sans(17, 24, FontWeight.Medium),
    bodyLarge = sans(17, 25),
    bodyMedium = sans(15, 22),
    bodySmall = sans(13, 18),
    labelLarge = sans(16, 20, FontWeight.Bold),
    labelMedium = sans(13, 16, FontWeight.Medium),
)

private val Scheme = darkColorScheme(
    primary = Ink.Lichen, onPrimary = Ink.Pine,
    primaryContainer = Ink.Fern, onPrimaryContainer = Ink.Text,
    secondary = Ink.Brass, onSecondary = Ink.Pine,
    secondaryContainer = Ink.Fern, onSecondaryContainer = Ink.Text,
    tertiary = Ink.Brass, onTertiary = Ink.Pine, tertiaryContainer = Ink.Fern, onTertiaryContainer = Ink.Text,
    background = Ink.Pine, onBackground = Ink.Text,
    surface = Ink.Pine, onSurface = Ink.Text,
    surfaceVariant = Ink.Moss, onSurfaceVariant = Ink.Muted,
    surfaceContainerLowest = Ink.Pine, surfaceContainerLow = Ink.Moss, surfaceContainer = Ink.Moss,
    surfaceContainerHigh = Ink.Moss, surfaceContainerHighest = Ink.Fern,
    outline = Ink.Muted, outlineVariant = Ink.Fern,
    error = Ink.Brick, onError = Ink.Pine,
)

/** Looks up what the phone calls an app and its icon. Swapped for a fake in tests. */
interface AppNames {
    fun label(pkg: String): String
    fun bitmap(pkg: String): ImageBitmap?
}

val LocalAppNames = staticCompositionLocalOf<AppNames> { error("No AppNames provided") }

@Composable
fun LatchTheme(names: AppNames, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, shapes = MaterialTheme.shapes.copy(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp))) {
        CompositionLocalProvider(LocalAppNames provides names, LocalContentColor provides Ink.Text, content = content)
    }
}
