package app.viva.ui.result

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.AnalogyCheck
import app.viva.model.Evidence
import app.viva.model.Mapping
import app.viva.model.Segment
import app.viva.model.Verdict
import app.viva.playback.formatMs
import app.viva.student.NumberedPoint
import app.viva.ui.common.Callout
import app.viva.ui.common.ContentMaxWidth
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PillTabs
import app.viva.ui.common.PlayIcon
import app.viva.ui.common.ProgressRing
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.label
import app.viva.ui.common.tagStyle

@Composable
fun ResultScreen(viewModel: ResultViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    VivaScaffold(title = "Your result", onBack = onBack) { padding ->
        when {
            state.isLoading -> LoadingBox(Modifier.padding(padding))

            state.error != null -> Box(Modifier.padding(padding).padding(24.dp)) {
                ErrorCard(state.error.orEmpty(), actionLabel = "Try again", onAction = viewModel::load)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val width = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
                if (state.isDemo) item { DemoBanner(width) }
                item { ScoreHeader(state.scorePercent, state.summary, width) }
                item {
                    PillTabs(
                        options = listOf("Feedback", "Transcript"),
                        selected = state.tab.ordinal,
                        onSelect = { viewModel.onTabSelected(ResultTab.entries[it]) },
                        modifier = width.padding(top = 8.dp),
                    )
                }
                state.playbackError?.let { item { ErrorCard(it, width) } }
                when (state.tab) {
                    ResultTab.FEEDBACK -> feedbackItems(state, viewModel, width)
                    ResultTab.TRANSCRIPT -> transcriptItems(state.segments, width)
                }
            }
        }
    }
}

private fun LazyListScope.feedbackItems(state: ResultUiState, viewModel: ResultViewModel, width: Modifier) {
    items(state.cards, key = { it.result.keyPointId }) { card ->
        PointCard(card, playing = state.playing, onPlay = viewModel::onPlay, modifier = width)
    }
    items(state.analogies) { analogy ->
        AnalogyCard(analogy, state.playing?.quote == analogy.quote, { viewModel.onPlayAnalogy(analogy) }, width)
    }
    state.followUpQuestion?.let { question -> item { FollowUpCard(question, width) } }
}

private fun LazyListScope.transcriptItems(segments: List<Segment>, width: Modifier) {
    if (segments.any { it.lowConfidence }) {
        item {
            Text(
                "Grey lines were hard to hear and may contain mistakes.",
                style = MaterialTheme.typography.bodySmall,
                color = VivaColors.Muted,
                modifier = width,
            )
        }
    }
    items(segments, key = { it.id }) { segment ->
        Column(width) {
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    formatMs(segment.startMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = VivaColors.Blue,
                    modifier = Modifier.width(48.dp).padding(top = 3.dp),
                )
                Text(
                    segment.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontStyle = if (segment.lowConfidence) FontStyle.Italic else FontStyle.Normal,
                    color = if (segment.lowConfidence) VivaColors.Muted else VivaColors.Ink,
                )
            }
            HorizontalDivider(color = VivaColors.Line)
        }
    }
}

/** Black strip with a yellow highlight, so the prepared result is never mistaken for a real one. */
@Composable
private fun DemoBanner(modifier: Modifier) {
    Column(
        modifier.background(VivaColors.Ink, VivaShapes.Medium).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Demo mode", style = MaterialTheme.typography.labelLarge, color = VivaColors.Yellow)
        Text(
            "Showing a prepared result. Connect a server for live grading.",
            style = MaterialTheme.typography.bodyMedium,
            color = VivaColors.Paper,
        )
    }
}

@Composable
private fun ScoreHeader(scorePercent: Int, summary: String, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        ProgressRing(progress = scorePercent / 100f, size = 120.dp) {
            Text("$scorePercent%", style = MaterialTheme.typography.headlineMedium, color = VivaColors.Blue)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("SUMMARY")
            Text(summary, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PointCard(card: NumberedPoint, playing: Evidence?, onPlay: (Evidence) -> Unit, modifier: Modifier) {
    val verdict = card.result.effectiveVerdict
    VivaCard(
        modifier = modifier,
        borderColor = when (verdict) {
            Verdict.INCORRECT -> VivaColors.Ink
            Verdict.PARTIAL -> VivaColors.Yellow
            else -> VivaColors.Line
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Point ${card.number}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Tag(verdict.label(), verdict.tagStyle())
        }
        Text(card.result.feedback, style = MaterialTheme.typography.bodyLarge)
        card.result.evidence.forEach { evidence ->
            QuoteRow(evidence.quote, evidence.startMs, isPlaying = playing == evidence) { onPlay(evidence) }
        }
    }
}

@Composable
private fun AnalogyCard(analogy: AnalogyCheck, isPlaying: Boolean, onPlay: () -> Unit, modifier: Modifier) {
    Callout(modifier) {
        Eyebrow("YOUR COMPARISON")
        QuoteRow(analogy.quote, analogy.startMs, isPlaying, onPlay)
        analogy.mappings.forEach { MappingRow(it) }
        analogy.breaksDownAt?.let {
            Text("Where it breaks down", style = MaterialTheme.typography.titleSmall)
            Text(it, style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
        }
        analogy.revealedMisconception?.takeIf { analogy.breakMatters }?.let { Tag("Watch out: $it", TagStyle.Strong) }
    }
}

@Composable
private fun MappingRow(mapping: Mapping) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 2.dp)) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (mapping.correct) VivaColors.Paper else VivaColors.Yellow, VivaShapes.Small)
                .border(2.dp, VivaColors.Ink, VivaShapes.Small),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (mapping.correct) "✓" else "✗", style = MaterialTheme.typography.labelMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${mapping.analogyElement} → ${mapping.conceptElement}", style = MaterialTheme.typography.bodyLarge)
            mapping.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VivaColors.Muted) }
        }
    }
}

@Composable
private fun FollowUpCard(question: String, modifier: Modifier) {
    Column(
        modifier.background(VivaColors.Blue, VivaShapes.Large).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Eyebrow("THINK ABOUT THIS NEXT", color = VivaColors.Yellow)
        Text(question, style = MaterialTheme.typography.titleMedium, color = VivaColors.Paper)
    }
}

/** The student's own words with a button that plays them from the recording. */
@Composable
private fun QuoteRow(quote: String, startMs: Long, isPlaying: Boolean, onPlay: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(VivaColors.Mist, VivaShapes.Medium)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "“$quote”",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            modifier = Modifier.weight(1f),
        )
        val foreground = if (isPlaying) VivaColors.Paper else VivaColors.Blue
        Row(
            modifier = Modifier
                .background(if (isPlaying) VivaColors.Blue else VivaColors.Paper, VivaShapes.Pill)
                .border(2.dp, VivaColors.Blue, VivaShapes.Pill)
                .clickable(onClick = onPlay)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlayIcon(playing = isPlaying, color = foreground)
            Text(
                if (isPlaying) "Stop" else formatMs(startMs),
                style = MaterialTheme.typography.labelMedium,
                color = foreground,
            )
        }
    }
}
