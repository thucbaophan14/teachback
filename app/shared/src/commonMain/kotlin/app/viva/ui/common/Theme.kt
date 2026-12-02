package app.viva.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import viva.app.shared.generated.resources.Res
import viva.app.shared.generated.resources.lexend

/** The Viva palette: blue and yellow accents on black and white, flat, with clear 2 px borders. */
object VivaColors {
    val Blue = Color(0xFF2864D2)
    val Yellow = Color(0xFFFFD800)
    val Ink = Color(0xFF000000)
    val Paper = Color(0xFFFFFFFF)
    val Mist = Color(0xFFEEF3FC)
    val Line = Color(0xFFD5DDEB)
    val Muted = Color(0xFF535B6B)
}

/** Corner radii: tags and buttons, cards, large panels. */
object VivaShapes {
    val Small = RoundedCornerShape(6.dp)
    val Medium = RoundedCornerShape(10.dp)
    val Large = RoundedCornerShape(14.dp)
    val Pill = RoundedCornerShape(percent = 50)
}

/** Border width used by cards, buttons and tags. */
val BorderWidth = 2.dp

private val ColorScheme = lightColorScheme(
    primary = VivaColors.Blue,
    onPrimary = VivaColors.Paper,
    primaryContainer = VivaColors.Mist,
    onPrimaryContainer = VivaColors.Ink,
    secondary = VivaColors.Yellow,
    onSecondary = VivaColors.Ink,
    background = VivaColors.Paper,
    onBackground = VivaColors.Ink,
    surface = VivaColors.Paper,
    onSurface = VivaColors.Ink,
    surfaceVariant = VivaColors.Mist,
    onSurfaceVariant = VivaColors.Muted,
    surfaceContainer = VivaColors.Paper,
    surfaceContainerHigh = VivaColors.Paper,
    surfaceContainerHighest = VivaColors.Mist,
    outline = VivaColors.Line,
    outlineVariant = VivaColors.Line,
    error = VivaColors.Ink,
    errorContainer = VivaColors.Yellow,
    onErrorContainer = VivaColors.Ink,
)

@Composable
private fun lexend(): FontFamily = FontFamily(
    Font(Res.font.lexend, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(Res.font.lexend, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

@Composable
private fun typography(): Typography {
    val family = lexend()
    fun style(size: Int, weight: FontWeight = FontWeight.Normal, lineHeight: Double = 1.4, spacing: Double = 0.0) =
        TextStyle(
            fontFamily = family,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = (size * lineHeight).sp,
            letterSpacing = spacing.em,
        )
    return Typography(
        displayLarge = style(56, FontWeight.SemiBold, 1.0, -0.02),
        displayMedium = style(44, FontWeight.SemiBold, 1.1, -0.015),
        headlineLarge = style(34, FontWeight.SemiBold, 1.15, -0.015),
        headlineMedium = style(28, FontWeight.SemiBold, 1.2),
        headlineSmall = style(24, FontWeight.SemiBold, 1.25),
        titleLarge = style(21, FontWeight.SemiBold, 1.3),
        titleMedium = style(18, FontWeight.SemiBold, 1.3),
        titleSmall = style(16, FontWeight.SemiBold, 1.3),
        bodyLarge = style(17, lineHeight = 1.55),
        bodyMedium = style(15, lineHeight = 1.5),
        bodySmall = style(13, lineHeight = 1.4),
        labelLarge = style(15, FontWeight.SemiBold),
        labelMedium = style(13, FontWeight.SemiBold),
        labelSmall = style(14, FontWeight.SemiBold, spacing = 0.04),
    )
}

@Composable
fun VivaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme,
        typography = typography(),
        shapes = Shapes(small = VivaShapes.Small, medium = VivaShapes.Medium, large = VivaShapes.Large),
        content = content,
    )
}
