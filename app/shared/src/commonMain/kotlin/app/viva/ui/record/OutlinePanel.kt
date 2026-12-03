package app.viva.ui.record

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.viva.model.OutlineSection
import app.viva.ui.common.BorderWidth
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaShapes

private enum class SectionState { Current, Done, Ahead }

/**
 * The topic outline while recording. The part the student is talking about is yellow and scrolls into
 * view; parts already covered get a check. Tapping a part moves the cursor there.
 */
@Composable
fun OutlinePanel(state: OutlineUiState, onSection: (Int) -> Unit, modifier: Modifier = Modifier) {
    val progress = state.progress
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Eyebrow("YOUR OUTLINE")
            if (state.notice == null) {
                Tag("Following what you say", TagStyle.Info)
            } else {
                Tag("Tap the part you are on", TagStyle.Attention)
            }
        }
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = VivaColors.Muted)
        }
        state.sections.forEachIndexed { index, section ->
            val sectionState = when {
                index == progress.current -> SectionState.Current
                index in progress.reached -> SectionState.Done
                else -> SectionState.Ahead
            }
            OutlineRow(number = index + 1, section = section, state = sectionState, onClick = { onSection(index) })
        }
    }
}

@Composable
private fun OutlineRow(number: Int, section: OutlineSection, state: SectionState, onClick: () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(state) { if (state == SectionState.Current) requester.bringIntoView() }
    val background by animateColorAsState(if (state == SectionState.Current) VivaColors.Yellow else VivaColors.Paper)
    val border by animateColorAsState(if (state == SectionState.Current) VivaColors.Ink else VivaColors.Line)
    val textColor = if (state == SectionState.Done) VivaColors.Muted else VivaColors.Ink

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .background(background, VivaShapes.Medium)
            .border(BorderWidth, border, VivaShapes.Medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NumberBadge(number, state)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(section.heading, style = MaterialTheme.typography.titleSmall, color = textColor)
            if (state != SectionState.Done) {
                section.prompts.forEach { prompt ->
                    Text("• $prompt", style = MaterialTheme.typography.bodyMedium, color = textColor)
                }
            }
        }
    }
}

@Composable
private fun NumberBadge(number: Int, state: SectionState) {
    val (fill, content) = when (state) {
        SectionState.Current -> VivaColors.Ink to VivaColors.Yellow
        SectionState.Done -> VivaColors.Blue to VivaColors.Paper
        SectionState.Ahead -> VivaColors.Paper to VivaColors.Muted
    }
    Box(
        Modifier
            .size(28.dp)
            .background(fill, CircleShape)
            .border(1.5.dp, if (state == SectionState.Ahead) VivaColors.Line else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (state == SectionState.Done) "✓" else number.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )
    }
}
