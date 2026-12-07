package app.viva.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    /** A taller button with bigger text, for the one main action of a screen. */
    large: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.heightIn(min = if (large) 72.dp else 50.dp),
        shape = VivaShapes.Small,
        colors = ButtonDefaults.buttonColors(
            containerColor = VivaColors.Blue,
            contentColor = VivaColors.Paper,
            disabledContainerColor = VivaColors.Line,
            disabledContentColor = VivaColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (loading) {
            SmallSpinner(VivaColors.Muted)
        } else {
            Text(
                text,
                style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Yellow call to action for use on a blue background. */
@Composable
fun YellowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        shape = VivaShapes.Small,
        colors = ButtonDefaults.buttonColors(containerColor = VivaColors.Yellow, contentColor = VivaColors.Ink),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 50.dp),
        shape = VivaShapes.Small,
        border = BorderStroke(BorderWidth, if (enabled) VivaColors.Ink else VivaColors.Line),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = VivaColors.Ink,
            disabledContentColor = VivaColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Pill-shaped toggle buttons; the selected one is filled blue. */
@Composable
fun PillTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selected
            Text(
                option,
                modifier = Modifier
                    .background(if (isSelected) VivaColors.Blue else VivaColors.Paper, VivaShapes.Pill)
                    .border(BorderWidth, VivaColors.Blue, VivaShapes.Pill)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) VivaColors.Paper else VivaColors.Blue,
            )
        }
    }
}

/** Play triangle, or a stop square while playing. Drawn, because ▶ renders as an emoji on some systems. */
@Composable
fun PlayIcon(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(10.dp)) {
        if (playing) {
            drawRect(color)
        } else {
            val triangle = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, size.height / 2)
                lineTo(0f, size.height)
                close()
            }
            drawPath(triangle, color)
        }
    }
}

/** A loudspeaker with two sound waves, or with a stop square beside it while it is reading. */
@Composable
fun SpeakerIcon(speaking: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val speaker = Path().apply {
            moveTo(0f, h * 0.36f)
            lineTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.48f, h * 0.12f)
            lineTo(w * 0.48f, h * 0.88f)
            lineTo(w * 0.22f, h * 0.64f)
            lineTo(0f, h * 0.64f)
            close()
        }
        drawPath(speaker, color)
        if (speaking) {
            drawRect(
                color,
                topLeft = Offset(w * 0.64f, h * 0.34f),
                size = Size(w * 0.32f, h * 0.32f),
            )
        } else {
            val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
            listOf(0.22f, 0.4f).forEach { radius ->
                drawArc(
                    color,
                    startAngle = -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * (0.48f - radius), h * (0.5f - radius)),
                    size = Size(w * radius * 2, h * radius * 2),
                    style = stroke,
                )
            }
        }
    }
}

@Composable
fun SmallSpinner(color: Color = VivaColors.Blue) =
    CircularProgressIndicator(Modifier.size(18.dp), color = color, strokeWidth = 2.dp, trackColor = Color.Transparent)
