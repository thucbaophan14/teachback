package app.viva.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.viva.model.Verdict

private val VivaColors = lightColorScheme(
    primary = Color(0xFF1F5F8B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8F5),
    onPrimaryContainer = Color(0xFF0B2A40),
    secondary = Color(0xFF4D6170),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFFE6ECF1),
    error = Color(0xFFB3261E),
)

/** Amber used for the countdown once the warning time is reached. */
val WarningColor = Color(0xFFB26A00)

@Composable
fun VivaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = VivaColors, content = content)
}

private val CoveredColor = Color(0xFF2E7D32)
private val MissingColor = Color(0xFF5F6368)
private val IncorrectColor = Color(0xFFC62828)
private val NeedsReviewColor = Color(0xFF1565C0)

fun Verdict.color(): Color = when (this) {
    Verdict.COVERED -> CoveredColor
    Verdict.PARTIAL -> WarningColor
    Verdict.MISSING -> MissingColor
    Verdict.INCORRECT -> IncorrectColor
    Verdict.NEEDS_REVIEW -> NeedsReviewColor
}

fun Verdict.label(): String = when (this) {
    Verdict.COVERED -> "Covered"
    Verdict.PARTIAL -> "Partly covered"
    Verdict.MISSING -> "Missing"
    Verdict.INCORRECT -> "Not correct"
    Verdict.NEEDS_REVIEW -> "Teacher will check"
}
