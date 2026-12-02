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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Flat card with a 2 px border. Clickable when [onClick] is set. */
@Composable
fun VivaCard(
    modifier: Modifier = Modifier,
    borderColor: Color = VivaColors.Line,
    background: Color = VivaColors.Paper,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(background, VivaShapes.Medium)
            .border(BorderWidth, borderColor, VivaShapes.Medium)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** A note with a black border and a yellow dot on its top edge. */
@Composable
fun Callout(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(BorderWidth, VivaColors.Ink, VivaShapes.Medium)
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
        Box(
            Modifier
                .offset(x = 20.dp, y = (-11).dp)
                .size(22.dp)
                .background(VivaColors.Yellow, CircleShape)
                .border(BorderWidth, VivaColors.Ink, CircleShape),
        )
    }
}

/** A problem the user can act on: yellow, with an optional button such as "Try again". */
@Composable
fun ErrorCard(message: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: () -> Unit = {}) {
    VivaCard(modifier = modifier, borderColor = VivaColors.Yellow, background = VivaColors.Yellow) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
        if (actionLabel != null) SecondaryButton(actionLabel, onClick = onAction)
    }
}

enum class TagStyle { Ok, Attention, Strong, Quiet, Info }

/** Small status label. */
@Composable
fun Tag(text: String, style: TagStyle, modifier: Modifier = Modifier) {
    val (background, border, foreground) = when (style) {
        TagStyle.Ok -> Triple(VivaColors.Paper, VivaColors.Blue, VivaColors.Blue)
        TagStyle.Attention -> Triple(VivaColors.Yellow, VivaColors.Yellow, VivaColors.Ink)
        TagStyle.Strong -> Triple(VivaColors.Ink, VivaColors.Ink, VivaColors.Yellow)
        TagStyle.Quiet -> Triple(VivaColors.Paper, VivaColors.Line, VivaColors.Muted)
        TagStyle.Info -> Triple(VivaColors.Mist, VivaColors.Mist, VivaColors.Blue)
    }
    Text(
        text,
        modifier = modifier
            .background(background, VivaShapes.Small)
            .border(1.5.dp, border, VivaShapes.Small)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium,
        color = foreground,
    )
}
