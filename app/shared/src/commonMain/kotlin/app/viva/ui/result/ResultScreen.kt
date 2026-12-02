package app.viva.ui.result

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.AnalogyCheck
import app.viva.model.Evidence
import app.viva.model.Segment
import app.viva.playback.formatMs
import app.viva.student.NumberedPoint
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.color
import app.viva.ui.common.label

@Composable
fun ResultScreen(viewModel: ResultViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    VivaScaffold(title = "Your result", onBack = onBack) { padding ->
        when {
            state.isLoading -> LoadingBox(Modifier.padding(padding))

            state.error != null -> Box(Modifier.padding(padding).padding(16.dp)) {
                ErrorCard(state.error.orEmpty(), actionLabel = "Try again", onAction = viewModel::load)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isDemo) item { DemoBanner() }
                item { ScoreHeader(state.scorePercent, state.summary) }
                item {
                    PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
                        Tab(
                            selected = state.tab == ResultTab.FEEDBACK,
                            onClick = { viewModel.onTabSelected(ResultTab.FEEDBACK) },
                            text = { Text("Feedback") },
                        )
                        Tab(
                            selected = state.tab == ResultTab.TRANSCRIPT,
                            onClick = { viewModel.onTabSelected(ResultTab.TRANSCRIPT) },
                            text = { Text("Transcript") },
                        )
                    }
                }
                state.playbackError?.let { item { ErrorCard(it) } }
                when (state.tab) {
                    ResultTab.FEEDBACK -> feedbackItems(state, viewModel)
                    ResultTab.TRANSCRIPT -> transcriptItems(state.segments)
                }
            }
        }
    }
}

private fun LazyListScope.feedbackItems(state: ResultUiState, viewModel: ResultViewModel) {
    items(state.cards, key = { it.result.keyPointId }) { card ->
        PointCard(card, playing = state.playing, onPlay = viewModel::onPlay)
    }
    items(state.analogies) { analogy ->
        AnalogyCard(analogy, isPlaying = state.playing?.quote == analogy.quote) { viewModel.onPlayAnalogy(analogy) }
    }
    state.followUpQuestion?.let { question ->
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Think about this next", style = MaterialTheme.typography.titleSmall)
                    Text(question, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun LazyListScope.transcriptItems(segments: List<Segment>) {
    if (segments.any { it.lowConfidence }) {
        item {
            Text(
                "Lighter lines were hard to hear and may contain mistakes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    items(segments, key = { it.id }) { segment ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                formatMs(segment.startMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(44.dp),
            )
            Text(
                segment.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (segment.lowConfidence) 0.45f else 1f),
            )
        }
    }
}

@Composable
private fun DemoBanner() {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Text(
            "Demo mode: showing a prepared result. Connect a server for live grading.",
            modifier = Modifier.padding(12.dp),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun ScoreHeader(scorePercent: Int, summary: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        ScoreRing(scorePercent)
        Text(summary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ScoreRing(scorePercent: Int) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val progress = MaterialTheme.colorScheme.primary
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
            drawArc(
                progress,
                startAngle = -90f,
                sweepAngle = 360f * scorePercent / 100f,
                useCenter = false,
                style = stroke,
            )
        }
        Text("$scorePercent%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PointCard(card: NumberedPoint, playing: Evidence?, onPlay: (Evidence) -> Unit) {
    val verdict = card.result.effectiveVerdict
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = verdict.color().copy(alpha = 0.08f)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Point ${card.number} · ${verdict.label()}",
                style = MaterialTheme.typography.titleSmall,
                color = verdict.color(),
            )
            Text(card.result.feedback, style = MaterialTheme.typography.bodyLarge)
            card.result.evidence.forEach { evidence ->
                QuoteRow(evidence.quote, evidence.startMs, isPlaying = playing == evidence) { onPlay(evidence) }
            }
        }
    }
}

@Composable
private fun AnalogyCard(analogy: AnalogyCheck, isPlaying: Boolean, onPlay: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your comparison", style = MaterialTheme.typography.titleSmall)
            QuoteRow(analogy.quote, analogy.startMs, isPlaying, onPlay)
            analogy.mappings.forEach { mapping ->
                val colors = MaterialTheme.colorScheme
                val markColor = if (mapping.correct) colors.primary else colors.error
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (mapping.correct) "✓" else "✗",
                        color = markColor,
                        fontWeight = FontWeight.Bold,
                    )
                    Column {
                        Text("${mapping.analogyElement} → ${mapping.conceptElement}")
                        mapping.note?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            analogy.breaksDownAt?.let { Text("Where it breaks down: $it", style = MaterialTheme.typography.bodyMedium) }
            analogy.revealedMisconception?.takeIf { analogy.breakMatters }?.let {
                Text("Watch out: $it", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun QuoteRow(quote: String, startMs: Long, isPlaying: Boolean, onPlay: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("“$quote”", fontStyle = FontStyle.Italic, modifier = Modifier.weight(1f))
        TextButton(onClick = onPlay) { Text(if (isPlaying) "■ Stop" else "▶ ${formatMs(startMs)}") }
    }
}
